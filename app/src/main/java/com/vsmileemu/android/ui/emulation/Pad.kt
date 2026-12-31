package com.vsmileemu.android.ui.emulation

import com.vsmileemu.android.controller.ColorButtonLayout
import com.vsmileemu.android.native_bridge.ControllerInput
import kotlin.math.hypot
import kotlin.math.roundToInt

// Positions in each 176 × 292 logical panel. Hit testing and drawing share these coordinates.
internal enum class Key(val led: Int = 0) {
    STICK, HELP, EXIT, ABC, ENTER, RED(8), YELLOW(4), BLUE(2), GREEN(1)
}
internal data class Cap(val key: Key, val x: Float, val y: Float, val radius: Float)
internal data class Contact(val x: Float, val y: Float)

internal fun caps(layout: ColorButtonLayout, stick: Boolean): List<Cap> {
    if (stick) return listOf(
        Cap(Key.HELP, 36f, 76f, 20f), Cap(Key.EXIT, 88f, 64f, 22f),
        Cap(Key.ABC, 140f, 76f, 20f), Cap(Key.STICK, 88f, 187f, 71f)
    )
    val positions = when (layout) {
        ColorButtonLayout.CLASSIC -> listOf(24 to 108, 62 to 74, 114 to 74, 152 to 108)
        ColorButtonLayout.HORIZONTAL -> listOf(25 to 91, 67 to 91, 109 to 91, 151 to 91)
        ColorButtonLayout.GRID -> listOf(61 to 54, 115 to 54, 61 to 104, 115 to 104)
        ColorButtonLayout.DIAMOND -> listOf(88 to 38, 139 to 86, 88 to 134, 37 to 86)
    }
    val keys = listOf(Key.RED, Key.YELLOW, Key.BLUE, Key.GREEN)
    return positions.mapIndexed { i, (x, y) ->
        Cap(keys[i], x.toFloat(), y.toFloat(), if (layout == ColorButtonLayout.HORIZONTAL) 18f else 20f)
    } + if (layout == ColorButtonLayout.DIAMOND) Cap(Key.ENTER, 88f, 216f, 49f)
        else Cap(Key.ENTER, 88f, 194f, 59f)
}

internal fun List<Cap>.hit(point: Contact): Cap? {
    val nearest = minByOrNull { hypot(it.x - point.x, it.y - point.y) - it.radius } ?: return null
    return nearest.takeIf { hypot(it.x - point.x, it.y - point.y) <= it.radius + 6f }
}

internal fun inputFor(keys: Set<Key>, dx: Float, dy: Float): ControllerInput {
    fun axis(delta: Float) = if (kotlin.math.abs(delta) < 9f) 0
        else (delta / 8f).roundToInt().coerceIn(-5, 5)
    return ControllerInput(
        enter = Key.ENTER in keys, help = Key.HELP in keys, back = Key.EXIT in keys,
        abc = Key.ABC in keys, red = Key.RED in keys, yellow = Key.YELLOW in keys,
        blue = Key.BLUE in keys, green = Key.GREEN in keys,
        joystickX = axis(dx), joystickY = axis(-dy)
    )
}
