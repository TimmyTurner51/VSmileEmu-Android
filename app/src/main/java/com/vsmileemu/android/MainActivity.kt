package com.vsmileemu.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.vsmileemu.android.data.preferences.AppPreferences
import com.vsmileemu.android.data.repository.RomRepository
import com.vsmileemu.android.ui.rombrowser.RomBrowserScreen
import com.vsmileemu.android.ui.rombrowser.RomBrowserViewModel
import com.vsmileemu.android.ui.setup.SetupWizardScreen
import com.vsmileemu.android.ui.theme.VSmileEmulatorTheme
import com.vsmileemu.android.util.CrashHandler
import com.vsmileemu.android.util.copyToClipboard
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    
    private lateinit var appPreferences: AppPreferences
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        enableEdgeToEdge()
        appPreferences = AppPreferences(this)
        val crashLog = CrashHandler.getLastCrash(this)

        setContent {
            VSmileEmulatorTheme {
                var showCrashDialog by remember { mutableStateOf(crashLog != null) }
                var currentCrashLog by remember { mutableStateOf(crashLog) }
                
                // Show crash dialog if there was a previous crash
                if (showCrashDialog && currentCrashLog != null) {
                    CrashReportDialog(
                        crashLog = currentCrashLog!!,
                        onDismiss = {
                            showCrashDialog = false
                            CrashHandler.clearLastCrash(this@MainActivity)
                        },
                        onCopy = {
                            copyToClipboard(currentCrashLog!!)
                        }
                    )
                }
                
                val setupCompleted by appPreferences.setupCompleted.collectAsStateWithLifecycle(false)
                var showSettings by remember { mutableStateOf(false) }
                
                if (!setupCompleted) {
                    // Show setup wizard for first-time users
                    SetupWizardScreen()
                } else if (showSettings) {
                    // Handle back button to return to ROM list
                    BackHandler {
                        showSettings = false
                    }
                    
                    // Show settings screen
                    val storageUri by appPreferences.storageUri.collectAsStateWithLifecycle(null)
                    val showFps by appPreferences.showFps.collectAsStateWithLifecycle(false)
                    val config by appPreferences.emulatorConfig.collectAsStateWithLifecycle(
                        com.vsmileemu.android.data.model.EmulatorConfig()
                    )
                    
                    com.vsmileemu.android.ui.settings.AppSettingsScreen(
                        currentStoragePath = storageUri?.lastPathSegment?.substringAfter(':'),
                        timing = config.videoTiming,
                        onTiming = { lifecycleScope.launch { appPreferences.setVideoTiming(it) } },
                        showFps = showFps,
                        onBack = { showSettings = false },
                        onChangeStorageLocation = {
                            lifecycleScope.launch {
                                appPreferences.setSetupCompleted(false)
                                showSettings = false
                            }
                        },
                        onToggleFps = { enabled ->
                            lifecycleScope.launch {
                                appPreferences.setShowFps(enabled)
                            }
                        }
                    )
                } else {
                    // Show main app (ROM browser)
                    val viewModel = androidx.lifecycle.viewmodel.compose.viewModel<RomBrowserViewModel> {
                        RomBrowserViewModel(RomRepository(applicationContext), AppPreferences(applicationContext))
                    }
                    val folder by appPreferences.storageUri.collectAsStateWithLifecycle(null)
                    LaunchedEffect(folder) { if (folder != null) viewModel.loadRoms() }
                    
                    RomBrowserScreen(
                        viewModel = viewModel,
                        onRomSelected = { rom ->
                            // Launch emulation activity
                            val intent = Intent(this@MainActivity, EmulationActivity::class.java)
                            intent.putExtra("ROM_URI", rom.uri.toString())
                            intent.putExtra("ROM_NAME", rom.fileName)
                            startActivity(intent)
                        },
                        onSettingsClick = {
                            showSettings = true
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun CrashReportDialog(
    crashLog: String,
    onDismiss: () -> Unit,
    onCopy: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("App Crashed Previously")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
            ) {
                Text("The app crashed. Here's the crash log:")
                Spacer(modifier = Modifier.height(8.dp))
                
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = crashLog,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCopy) {
                Text("Copy to Clipboard")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Dismiss")
            }
        }
    )
}
