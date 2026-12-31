package com.vsmileemu.android.ui.setup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vsmileemu.android.ui.theme.Brand

@Composable
fun SetupWizardScreen(model: SetupViewModel = viewModel()) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
        it?.let(model::select)
    }
    Scaffold { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(26.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Brand(84.dp)
                Text("Set up V.Smile", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text("Choose the folder that contains your bios and roms folders, or pick an empty one to start a new library.")
                Card {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("bios / vsmile_bios.bin", color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold)
                        Text("Your 2 MiB system BIOS")
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                        Text("roms /", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Text("Uncompressed .bin game files")
                    }
                }
                Text("Missing folders will be created automatically.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                model.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button({ picker.launch(null) }, Modifier.fillMaxWidth().height(56.dp), enabled = !model.scanning) {
                    Icon(Icons.Default.FolderOpen, null)
                    Spacer(Modifier.width(10.dp))
                    Text(if (model.scanning) "Opening folder…" else "Choose library folder")
                }
            }
        }
    }
}
