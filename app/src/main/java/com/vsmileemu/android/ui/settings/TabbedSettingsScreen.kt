package com.vsmileemu.android.ui.settings

import android.view.KeyEvent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vsmileemu.android.EmulationActivity
import com.vsmileemu.android.controller.ColorButtonAnchor
import com.vsmileemu.android.controller.ColorButtonLayout
import com.vsmileemu.android.controller.ControllerAction
import com.vsmileemu.android.controller.ControllerKeyOption
import com.vsmileemu.android.controller.controllerKeyOptions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabbedSettingsScreen(
    showFps: Boolean,
    audioEnabled: Boolean,
    pixelScale: EmulationActivity.PixelScale,
    hideControllerWhenExternal: Boolean,
    controllerConnected: Boolean,
    controllerLayout: ColorButtonLayout,
    controllerAnchor: ColorButtonAnchor,
    controllerMappings: Map<ControllerAction, Int>,
    onToggleFps: (Boolean) -> Unit,
    onToggleAudio: (Boolean) -> Unit,
    onChangeScale: (EmulationActivity.PixelScale) -> Unit,
    onToggleHideController: (Boolean) -> Unit,
    onChangeControllerLayout: (ColorButtonLayout) -> Unit,
    onChangeControllerAnchor: (ColorButtonAnchor) -> Unit,
    onUpdateControllerMapping: (ControllerAction, Int) -> Unit,
    onResetControllerMappings: () -> Unit,
    smoothPixels: Boolean,
    onToggleSmooth: (Boolean) -> Unit,
    onExit: () -> Unit,
    onBack: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    Scaffold(topBar = {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onBack) { Text("Resume") }
            Spacer(Modifier.weight(1f))
            listOf("Game", "Controls").forEachIndexed { index, label ->
                FilterChip(tab == index, { tab = index }, { Text(label) },
                    modifier = Modifier.padding(horizontal = 4.dp))
            }
            Spacer(Modifier.weight(1f))
            TextButton(onExit) { Text("Exit to library") }
        }
    }) { padding ->
        Box(Modifier.padding(padding)) {
            if (tab == 0) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Display size", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EmulationActivity.PixelScale.entries.forEach {
                            FilterChip(it == pixelScale, { onChangeScale(it) }, { Text(it.displayName) })
                        }
                    }
                    SettingSwitch("Game audio", audioEnabled, onToggleAudio)
                    SettingSwitch("Smooth pixels", smoothPixels, onToggleSmooth)
                    SettingSwitch("Show frame rate", showFps, onToggleFps)
                }
            } else {
                ControllerSettings(hideControllerWhenExternal, controllerConnected,
                    controllerLayout, controllerAnchor, controllerMappings, controllerKeyOptions,
                    onToggleHideController, onChangeControllerLayout, onChangeControllerAnchor,
                    onUpdateControllerMapping, onResetControllerMappings)
            }
        }
    }
}

@Composable
internal fun SettingSwitch(title: String, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(enabled, onChange)
    }
}

@Composable
fun ControllerSettings(
    hideControllerWhenExternal: Boolean,
    controllerConnected: Boolean,
    currentLayout: ColorButtonLayout,
    currentAnchor: ColorButtonAnchor,
    mappings: Map<ControllerAction, Int>,
    availableKeys: List<ControllerKeyOption>,
    onToggleHideController: (Boolean) -> Unit,
    onChangeLayout: (ColorButtonLayout) -> Unit,
    onChangeAnchor: (ColorButtonAnchor) -> Unit,
    onUpdateMapping: (ControllerAction, Int) -> Unit,
    onResetMappings: () -> Unit
) {
    val scrollState = rememberScrollState()
    val keyLabelMap = remember(availableKeys) {
        availableKeys.associate { it.keyCode to it.label }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            "Controller Settings",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Hide Virtual Controller",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            "Automatically hide when a gamepad is connected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = hideControllerWhenExternal,
                        onCheckedChange = onToggleHideController
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    if (controllerConnected) "External controller detected"
                    else "No external controller connected",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (controllerConnected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Virtual Controller Layout",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    "Left swaps the two grips. Center moves the colored keys onto the game screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ColorButtonLayout.entries.forEach { layout ->
                        FilterChip(
                            selected = currentLayout == layout,
                            onClick = { onChangeLayout(layout) },
                            label = { Text(layout.displayName) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "Action side",
                    style = MaterialTheme.typography.titleMedium
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ColorButtonAnchor.entries.forEach { anchor ->
                        FilterChip(
                            selected = currentAnchor == anchor,
                            onClick = { onChangeAnchor(anchor) },
                            label = { Text(anchor.displayName) }
                        )
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    "Controller Mapping",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    "Tap an action to assign a different hardware button.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                ControllerAction.entries.forEach { action ->
                    var expanded by remember { mutableStateOf(false) }
                    val currentKey = mappings[action] ?: action.defaultKeyCode
                    val currentLabel = keyLabelMap[currentKey]
                        ?: KeyEvent.keyCodeToString(currentKey).removePrefix("KEYCODE_")

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(action.displayName, style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    currentLabel,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Box {
                                    OutlinedButton(onClick = { expanded = true }) {
                                        Text("Change")
                                    }
                                    DropdownMenu(
                                        expanded = expanded,
                                        onDismissRequest = { expanded = false }
                                    ) {
                                        availableKeys.forEach { option ->
                                            DropdownMenuItem(
                                                text = { Text(option.label) },
                                                onClick = {
                                                    expanded = false
                                                    onUpdateMapping(action, option.keyCode)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = onResetMappings) {
                    Text("Reset to defaults")
                }
            }
        }
    }
}
