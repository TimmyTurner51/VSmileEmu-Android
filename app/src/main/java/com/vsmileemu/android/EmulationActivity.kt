package com.vsmileemu.android

import android.graphics.Bitmap
import android.hardware.input.InputManager
import android.net.Uri
import android.os.Bundle
import android.view.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.vsmileemu.android.audio.AudioManager
import com.vsmileemu.android.controller.*
import com.vsmileemu.android.core.EmulatorCore
import com.vsmileemu.android.data.model.VideoTiming
import com.vsmileemu.android.data.preferences.AppPreferences
import com.vsmileemu.android.native_bridge.ControllerInput
import com.vsmileemu.android.ui.emulation.VirtualController
import com.vsmileemu.android.ui.settings.TabbedSettingsScreen
import com.vsmileemu.android.ui.theme.VSmileEmulatorTheme
import com.vsmileemu.android.util.StorageHelper
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt

class EmulationActivity : ComponentActivity() {
    companion object {
        // JNI owns a single console. Never let two activities share its lifetime.
        private val console = Mutex()
    }

    enum class PixelScale(val displayName: String, val scaleFraction: Float) {
        SMALL("50%", .5f), MEDIUM("75%", .75f), LARGE("90%", .9f), FIT_SCREEN("Fit", 1f)
    }

    private lateinit var inputManager: InputManager
    private lateinit var prefs: AppPreferences
    private val menu = MutableStateFlow(false)
    private val _externalControllerConnected = MutableStateFlow(false)
    private var controllerMappingByKey = ControllerAction.entries.associateBy { it.defaultKeyCode }
    private var hardwareControllerInput = ControllerInput.EMPTY
    private var virtualControllerInput = ControllerInput.EMPTY
    private var pending = ControllerInput.EMPTY
    private var error by mutableStateOf<String?>(null)
    private var lights by mutableIntStateOf(0)
    private var fps by mutableFloatStateOf(0f)
    private var image by mutableStateOf<ImageBitmap?>(null)

    private val inputDeviceListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) {
            updateExternalControllerState()
        }

        override fun onInputDeviceRemoved(deviceId: Int) {
            updateExternalControllerState()
        }

        override fun onInputDeviceChanged(deviceId: Int) {
            updateExternalControllerState()
        }
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val rom = intent.getStringExtra("ROM_URI") ?: return finish()
        val name = intent.getStringExtra("ROM_NAME") ?: "Cartridge"
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        prefs = AppPreferences(this)
        inputManager = getSystemService(InputManager::class.java)
        inputManager.registerInputDeviceListener(inputDeviceListener, null)
        updateExternalControllerState()
        lifecycleScope.launch {
            prefs.controllerMappings.collect { mapping ->
                controllerMappingByKey = mapping.entries.associate { it.value to it.key }
            }
        }
        setContent {
            VSmileEmulatorTheme(darkTheme = true) { Player(name) }
        }
        lifecycleScope.launch {
            try {
                load(Uri.parse(rom))
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                error = failure.message ?: "Check the cartridge file and try again."
            }
        }
    }

    private suspend fun load(uri: Uri) {
        val folder = prefs.storageUri.first() ?: error("Choose a library folder in Settings.")
        val storage = StorageHelper(this)
        val (bios, rom) = withContext(Dispatchers.IO) {
            val bios = storage.getBiosUri(folder)?.let {
                storage.readFile(it)?.takeIf { bytes -> bytes.size == 2 * 1024 * 1024 }
                    ?: error("The system BIOS must be a readable 2 MiB file.")
            }
            val rom = storage.readFile(uri)?.takeIf { it.isNotEmpty() }
                ?: error("Choose an uncompressed cartridge file up to 8 MiB.")
            bios to rom
        }
        val pal = prefs.emulatorConfig.first().videoTiming == VideoTiming.PAL
        console.withLock {
            val core = EmulatorCore()
            val audio = AudioManager()
            try {
                withContext(Dispatchers.Default) {
                    check(core.initialize(bios, rom, pal)) { "Check the BIOS and cartridge files." }
                    core.pressOnButton(true)
                    core.runFrame()
                    core.getAudioSamples() // Drain the power-on frame before starting playback.
                    core.pressOnButton(false)
                }
                audio.initialize()
                repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    combine(menu, prefs.audioEnabled) { paused, sound -> paused to sound }
                        .distinctUntilChanged().collectLatest { (paused, sound) ->
                            if (!paused) {
                                if (sound) audio.start()
                                try {
                                    play(core, if (sound) audio else null, pal)
                                } finally {
                                    audio.stop()
                                }
                            }
                        }
                }
            } finally {
                audio.release()
                core.destroy()
            }
        }
    }

    // All native calls are serialized. Only the UI thread publishes frames or samples input.
    private suspend fun play(core: EmulatorCore, audio: AudioManager?, pal: Boolean) {
        val period = if (pal) 20_000_000L else 16_666_667L
        val resampler = AudioResampler(targetFramesPerVideoFrame = if (pal) 960 else 800)
        val pixels = ByteBuffer.allocateDirect(320 * 240 * 2)
        val frames = Array(3) { Bitmap.createBitmap(320, 240, Bitmap.Config.RGB_565) }
        var index = 0
        var count = 0
        var start = System.nanoTime()
        var deadline = start
        while (currentCoroutineContext().isActive) {
            val held = combineInputs(virtualControllerInput, hardwareControllerInput)
            val input = combineInputs(pending, held)
            pending = ControllerInput.EMPTY
            lights = withContext(Dispatchers.Default) {
                with(input) {
                    core.sendInput(enter, help, back, abc, red, yellow, blue, green, joystickX, joystickY)
                }
                core.runFrame()
                val samples = core.getAudioSamples()
                if (audio != null && samples != null) {
                    resampler.produceChunks(resampler.resample(samples)).forEach(audio::writeSamples)
                }
                check(core.render(pixels)) { "The console returned an invalid frame." }
                core.lights()
            }
            pixels.rewind()
            val frame = frames[index]
            frame.copyPixelsFromBuffer(pixels)
            image = frame.asImageBitmap()
            index = (index + 1) % frames.size
            count++
            val now = System.nanoTime()
            if (now - start >= 1_000_000_000L) {
                fps = count * 1_000_000_000f / (now - start)
                start = now
                count = 0
            }
            deadline += period
            if (deadline < now - period) deadline = now
            delay((deadline - now + 500_000L) / 1_000_000L)
        }
    }

    private fun resetInput() {
        virtualControllerInput = ControllerInput.EMPTY
        hardwareControllerInput = ControllerInput.EMPTY
        pending = ControllerInput.EMPTY
    }

    override fun onPause() {
        resetInput()
        super.onPause()
    }

    override fun onDestroy() {
        if (::inputManager.isInitialized) inputManager.unregisterInputDeviceListener(inputDeviceListener)
        super.onDestroy()
    }

    private fun updateHardwareInput(transform: (ControllerInput) -> ControllerInput) {
        hardwareControllerInput = transform(hardwareControllerInput)
        sendCombinedInput()
    }

    private fun sendCombinedInput() {
        // Preserve even a tap that starts and ends between two frames.
        pending = combineInputs(pending, combineInputs(virtualControllerInput, hardwareControllerInput))
    }

    private fun combineInputs(virtual: ControllerInput, hardware: ControllerInput): ControllerInput {
        return ControllerInput(
            enter = virtual.enter || hardware.enter,
            help = virtual.help || hardware.help,
            back = virtual.back || hardware.back,
            abc = virtual.abc || hardware.abc,
            red = virtual.red || hardware.red,
            yellow = virtual.yellow || hardware.yellow,
            blue = virtual.blue || hardware.blue,
            green = virtual.green || hardware.green,
            joystickX = if (hardware.joystickX != 0) hardware.joystickX else virtual.joystickX,
            joystickY = if (hardware.joystickY != 0) hardware.joystickY else virtual.joystickY
        )
    }

    private fun isControllerSource(source: Int): Boolean {
        return source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD ||
            source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK ||
            source and InputDevice.SOURCE_DPAD == InputDevice.SOURCE_DPAD
    }

    private fun handleControllerKey(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            return false
        }
        val pressed = event.action == KeyEvent.ACTION_DOWN
        updateExternalControllerState()
        val mappedAction = controllerMappingByKey[event.keyCode]
        if (mappedAction != null) {
            return handleMappedAction(mappedAction, pressed)
        }
        return when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                updateHardwareInput { current ->
                    val newX = if (pressed) -5 else if (current.joystickX == -5) 0 else current.joystickX
                    current.copy(joystickX = newX)
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                updateHardwareInput { current ->
                    val newX = if (pressed) 5 else if (current.joystickX == 5) 0 else current.joystickX
                    current.copy(joystickX = newX)
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_UP -> {
                updateHardwareInput { current ->
                    val newY = if (pressed) 5 else if (current.joystickY == 5) 0 else current.joystickY
                    current.copy(joystickY = newY)
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                updateHardwareInput { current ->
                    val newY = if (pressed) -5 else if (current.joystickY == -5) 0 else current.joystickY
                    current.copy(joystickY = newY)
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_BUTTON_MODE -> {
                handleMappedAction(ControllerAction.ENTER, pressed)
            }
            else -> false
        }
    }

    private fun handleControllerMotion(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_MOVE) return false
        updateExternalControllerState()

        val horizontal = resolveAxis(event, MotionEvent.AXIS_X, MotionEvent.AXIS_HAT_X)
        val vertical = -resolveAxis(event, MotionEvent.AXIS_Y, MotionEvent.AXIS_HAT_Y)

        updateHardwareInput { it.copy(joystickX = horizontal, joystickY = vertical) }
        return true
    }

    private fun handleMappedAction(action: ControllerAction, pressed: Boolean): Boolean {
        when (action) {
            ControllerAction.ENTER -> updateHardwareInput { it.copy(enter = pressed) }
            ControllerAction.BACK -> updateHardwareInput { it.copy(back = pressed) }
            ControllerAction.HELP -> updateHardwareInput { it.copy(help = pressed) }
            ControllerAction.ABC -> updateHardwareInput { it.copy(abc = pressed) }
            ControllerAction.RED -> updateHardwareInput { it.copy(red = pressed) }
            ControllerAction.YELLOW -> updateHardwareInput { it.copy(yellow = pressed) }
            ControllerAction.BLUE -> updateHardwareInput { it.copy(blue = pressed) }
            ControllerAction.GREEN -> updateHardwareInput { it.copy(green = pressed) }
        }
        return true
    }

    private fun resolveAxis(event: MotionEvent, primaryAxis: Int, hatAxis: Int): Int {
        val primary = getCenteredAxisValue(event, primaryAxis)
        if (abs(primary) > 0.2f) {
            return (primary * 5f).roundToInt().coerceIn(-5, 5)
        }
        val hat = getCenteredAxisValue(event, hatAxis)
        return when {
            hat > 0.5f -> 5
            hat < -0.5f -> -5
            else -> 0
        }
    }

    private fun getCenteredAxisValue(event: MotionEvent, axis: Int): Float {
        val device = event.device ?: return 0f
        val range = device.getMotionRange(axis, event.source) ?: return 0f
        val value = event.getAxisValue(axis)
        return if (abs(value) > range.flat) value else 0f
    }

    private fun updateExternalControllerState() {
        val connected = InputDevice.getDeviceIds().any { deviceId ->
            val device = InputDevice.getDevice(deviceId)
            device != null && isGameController(device)
        }
        _externalControllerConnected.value = connected
        if (!connected && hardwareControllerInput != ControllerInput.EMPTY) {
            hardwareControllerInput = ControllerInput.EMPTY
            pending = ControllerInput.EMPTY
        }
    }

    private fun isGameController(device: InputDevice?): Boolean {
        if (device == null || device.isVirtual) return false
        val sources = device.sources
        val hasGamepad = sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD
        val hasJoystick = sources and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK
        val hasDpad = sources and InputDevice.SOURCE_DPAD == InputDevice.SOURCE_DPAD
        return hasGamepad || hasJoystick || hasDpad
    }
    

    private fun gameKey(event: KeyEvent): Boolean =
        !menu.value && isControllerSource(event.source) && handleControllerKey(event)

    // Fallback when no Compose child has focus.
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        gameKey(event) || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        gameKey(event) || super.onKeyUp(keyCode, event)

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
        (!menu.value && isControllerSource(event.source) && handleControllerMotion(event)) ||
            super.dispatchGenericMotionEvent(event)

    @Composable
    private fun Screen(scale: PixelScale, controls: Boolean, smooth: Boolean) {
        val bitmap = image
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (bitmap == null) {
                CircularProgressIndicator()
            } else {
                val width = if (controls) minOf(maxWidth * .588f, maxHeight * (4f / 3f))
                    else minOf(maxWidth, maxHeight * (4f / 3f))
                Image(bitmap, "Game screen",
                    Modifier.width(width * scale.scaleFraction).aspectRatio(4f / 3f),
                    contentScale = ContentScale.FillBounds, filterQuality = if (smooth) FilterQuality.Low else FilterQuality.None)
            }
        }
    }

    @Composable
    private fun Player(name: String) {
        val paused by menu.collectAsState()
        val show by prefs.showFps.collectAsState(false)
        val smooth by prefs.smoothPixels.collectAsState(false)
        val audio by prefs.audioEnabled.collectAsState(true)
        val size by prefs.pixelScale.collectAsState("FIT_SCREEN")
        val scale = PixelScale.entries.find { it.name == size } ?: PixelScale.FIT_SCREEN
        val hide by prefs.hideVirtualControllerWhenExternal.collectAsState(false)
        val connected by _externalControllerConnected.collectAsState()
        val layout by prefs.controllerLayout.collectAsState(ColorButtonLayout.CLASSIC)
        val anchor by prefs.controllerAnchor.collectAsState(ColorButtonAnchor.RIGHT)
        val mapping by prefs.controllerMappings.collectAsState(emptyMap())
        val controls = !hide || !connected
        val scope = rememberCoroutineScope()
        BackHandler { resetInput(); menu.value = !paused }

        Box(Modifier.fillMaxSize()
            .onPreviewKeyEvent { gameKey(it.nativeKeyEvent) }
            .background(Brush.verticalGradient(
            listOf(Color(0xff231841), Color(0xff100d1d))))) {
            if (paused) {
                TabbedSettingsScreen(
                    show, audio, scale, hide, connected, layout, anchor, mapping,
                    { scope.launch { prefs.setShowFps(it) } },
                    { scope.launch { prefs.setAudioEnabled(it) } },
                    { scope.launch { prefs.setPixelScale(it.name) } },
                    { scope.launch { prefs.setHideVirtualControllerWhenExternal(it) } },
                    { scope.launch { prefs.setControllerLayout(it) } },
                    { scope.launch { prefs.setControllerAnchor(it) } },
                    { action, key -> scope.launch { prefs.setControllerMapping(action, key) } },
                    { scope.launch { prefs.resetControllerMappings() } },
                    smoothPixels = smooth,
                    onToggleSmooth = { scope.launch { prefs.setSmoothPixels(it) } },
                    onExit = { finish() }, onBack = { menu.value = false }
                )
            } else {
                Screen(scale, controls, smooth)
                if (controls) {
                    VirtualController(
                        onInputChange = { virtualControllerInput = it; sendCombinedInput() },
                        modifier = Modifier.fillMaxSize().padding(top = 46.dp, bottom = 12.dp),
                        colorLayout = layout, colorAnchor = anchor, lights = lights
                    )
                }
                if (show) {
                    Text("%.1f FPS".format(fps), color = Color.White, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(12.dp).background(Color.Black.copy(.6f),
                            RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 4.dp))
                }
                IconButton({ resetInput(); menu.value = true }, Modifier.align(Alignment.TopEnd)
                    .padding(end = 10.dp).background(Color.Black.copy(.42f), RoundedCornerShape(24.dp))) {
                    Icon(Icons.Default.Pause, "Pause and open settings", tint = Color.White)
                }
            }
            error?.let { message ->
                AlertDialog(onDismissRequest = { finish() }, title = { Text("Cannot open game") },
                    text = { Text("$name\n\n$message") },
                    confirmButton = { TextButton({ finish() }) { Text("Back to library") } })
            }
        }
    }
}

private class AudioResampler(
    private val inputSampleRate: Int = 281_250,
    private val outputSampleRate: Int = 48_000,
    private var targetFramesPerVideoFrame: Int = 800  // 48kHz / 60fps
) {
    private var leftover = ShortArray(0)

    fun resample(input: ShortArray): ShortArray {
        if (input.isEmpty()) return ShortArray(0)
        val framesIn = input.size / 2
        if (framesIn <= 0) return ShortArray(0)

        val framesOut = ((framesIn.toLong() * outputSampleRate + inputSampleRate / 2) / inputSampleRate)
            .toInt()
            .coerceAtLeast(1)
        val output = ShortArray(framesOut * 2)

        val step = inputSampleRate.toDouble() / outputSampleRate.toDouble()
        var position = 0.0
        var outIndex = 0
        for (frame in 0 until framesOut) {
            val index = position.toInt().coerceIn(0, framesIn - 1)
            val frac = position - index
            val nextIndex = if (index + 1 < framesIn) index + 1 else index
            val base = index * 2
            val nextBase = nextIndex * 2
            output[outIndex++] = interpolate(input[base], input[nextBase], frac)
            output[outIndex++] = interpolate(input[base + 1], input[nextBase + 1], frac)
            position += step
        }
        return output
    }

    fun produceChunks(resampled: ShortArray): List<ShortArray> {
        if (resampled.isEmpty()) return emptyList()

        val combined = ShortArray(leftover.size + resampled.size)
        leftover.copyInto(combined, 0, 0, leftover.size)
        resampled.copyInto(combined, leftover.size, 0, resampled.size)

        val chunks = mutableListOf<ShortArray>()
        var offset = 0
        val chunkSamples = targetFramesPerVideoFrame * 2

        while (offset + chunkSamples <= combined.size) {
            val chunk = ShortArray(chunkSamples)
            combined.copyInto(chunk, 0, offset, offset + chunkSamples)
            chunks.add(chunk)
            offset += chunkSamples
        }

        val remainingSamples = combined.size - offset
        leftover = if (remainingSamples > 0) {
            ShortArray(remainingSamples).also { combined.copyInto(it, 0, offset, combined.size) }
        } else ShortArray(0)

        return chunks
    }

    private fun interpolate(a: Short, b: Short, fraction: Double): Short {
        if (fraction <= 0.0) return a
        if (fraction >= 1.0) return b
        val aInt = a.toInt()
        val bInt = b.toInt()
        val value = aInt + (bInt - aInt) * fraction
        return value.roundToInt().coerceIn(-32768, 32767).toShort()
    }
}
