package com.vsmileemu.android.ui.settings

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vsmileemu.android.ui.rombrowser.CartridgeArt
import com.vsmileemu.android.ui.rombrowser.ProviderDialog
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vsmileemu.android.data.model.VideoTiming

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsScreen(
    currentStoragePath: String?,
    showFps: Boolean,
    timing: VideoTiming,
    onTiming: (VideoTiming) -> Unit,
    onBack: () -> Unit,
    onChangeStorageLocation: () -> Unit,
    onToggleFps: (Boolean) -> Unit
) {
    val art: CartridgeArt = viewModel()
    var editProvider by rememberSaveable { mutableStateOf(false) }
    if (editProvider) ProviderDialog(art) { editProvider = false }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Settings") }, navigationIcon = {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Library") }
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Library folder", style = MaterialTheme.typography.titleLarge)
            Text(currentStoragePath ?: "No folder selected")
            OutlinedButton(onChangeStorageLocation) { Text("Change folder") }
            HorizontalDivider()
            Text("Cartridge art", style = MaterialTheme.typography.titleLarge)
            Text(art.provider?.host ?: "Local photos only", color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton({ editProvider = true }, enabled = art.progress == null) { Text("Cover provider") }
            HorizontalDivider()
            Text("Video timing", style = MaterialTheme.typography.titleLarge)
            Text("Choose the console timing for the next game.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VideoTiming.entries.forEach { mode ->
                    FilterChip(mode == timing, { onTiming(mode) },
                        { Text(if (mode == VideoTiming.PAL) "PAL · 50 Hz" else "NTSC · 60 Hz") })
                }
            }
            SettingSwitch("Show frame rate", showFps, onToggleFps)
            HorizontalDivider()
            Text("Pause a game to adjust audio, screen size, touch controls and gamepad mappings.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
