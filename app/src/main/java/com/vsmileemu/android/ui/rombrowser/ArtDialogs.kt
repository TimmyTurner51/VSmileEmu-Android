package com.vsmileemu.android.ui.rombrowser

import android.net.Uri
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vsmileemu.android.data.model.Rom

@Composable
internal fun ArtDialogs(art: CartridgeArt, roms: List<Rom>, selection: String?, close: () -> Unit) {
    var importing by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { image: Uri? ->
        val game = roms.find { it.uri.toString() == importing }
        if (image != null && game != null) art.customize(game, image)
        importing = null
    }
    if (selection == null) return
    val game = roms.find { it.uri.toString() == selection }
    if (game == null && selection != "library") return
    var browse by rememberSaveable(selection) { mutableStateOf(false) }
    var alternate by rememberSaveable(selection) { mutableStateOf(false) }
    var editing by rememberSaveable(selection) { mutableStateOf(false) }
    if (editing) {
        ProviderDialog(art) { editing = false }
        return
    }
    val provider = art.provider
    val missing = roms.filter { art.covers[it.uri] == null }
    val matches = (game?.let { listOf(it) } ?: missing).mapNotNull { rom ->
        art.match(rom)?.let { rom to it }
    }
    val batch = matches.filter { alternate || !it.second.otherRegion }
        .map { Download(it.first, it.second.scan) }
    val current = game?.let { art.covers[it.uri] }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (browse) "Choose a cartridge" else "Cartridge art") },
        text = {
            if (browse && game != null) {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(art.catalog.scans) { scan ->
                        TextButton({ art.download(listOf(Download(game, scan))); close() }) {
                            Text(scan.name + " · " + scan.region, Modifier.fillMaxWidth())
                        }
                    }
                }
            } else Column(Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (game != null) {
                    Text(game.displayName, style = MaterialTheme.typography.titleMedium)
                    if (current != null) {
                        Text(current.scan?.let { it.name + " · " + it.region } ?: "Your photo")
                        TextButton({ art.customize(game, null); close() }) { Text("Remove image") }
                    } else if (provider != null) {
                        Text(matches.firstOrNull()?.second?.scan?.let {
                            "Match · " + it.name + " · " + it.region
                        } ?: "No matching cartridge front.")
                    }
                    OutlinedButton({
                        importing = game.uri.toString()
                        picker.launch("image/*")
                        close()
                    }, Modifier.fillMaxWidth()) { Text("Use my photo") }
                    if (provider != null && !provider.usesTitle) TextButton({ browse = true }) { Text("Browse available scans") }
                } else if (provider != null) {
                    val count = matches.size
                    val total = missing.size
                    Text(if (total == 0) "Every game has an image."
                        else "$count of $total missing images have a title match.")
                    if (count < total) Text("Use the menu on a cartridge to choose a scan or add your own photo.")
                }
                if (provider != null && matches.any { it.second.otherRegion } && current == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(alternate, { alternate = it })
                        Text("Include scans from other regions")
                    }
                }
                if (provider == null) {
                    Text("No online provider configured. Add one for downloads, or use the menu on any game to choose a photo.")
                } else {
                    val data = if (provider.usesTitle) "game titles" else "catalog image IDs"
                    Text("Downloads send $data to " + provider.host + ". ROMs stay on your device. Use only images you have permission to download.",
                        style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton({ editing = true }, Modifier.fillMaxWidth()) {
                    Text(if (provider == null) "Add cover provider" else "Change cover provider")
                }
            }
        },
        confirmButton = {
            if (provider != null && !browse && current == null && batch.isNotEmpty()) {
                Button({ art.download(batch); close() }) { Text("Download (" + batch.size + ")") }
            }
        },
        dismissButton = { TextButton({ if (browse) browse = false else close() }) {
            Text(if (browse) "Back" else "Close")
        } }
    )
}

@Composable
internal fun ProviderDialog(art: CartridgeArt, close: () -> Unit) {
    var input by rememberSaveable { mutableStateOf(art.provider?.template.orEmpty()) }
    val parsed = remember(input) { CoverProvider.parse(input) }
    val invalid = input.isNotBlank() && parsed == null
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Cover provider") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Paste a trusted HTTPS image folder or URL template. Leave it empty to turn downloads off.")
                OutlinedTextField(
                    value = input, onValueChange = { input = it },
                    label = { Text("Provider URL") },
                    placeholder = { Text("https://…/covers/") },
                    isError = invalid, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )
                if (invalid) Text("Use HTTPS without credentials, query, or fragment. Use at most one placeholder in the path.",
                    color = MaterialTheme.colorScheme.error)
                if (input.isNotEmpty()) TextButton({ input = "" }) { Text("Clear URL") }
                Text("A folder uses the catalog filename, shown as {file}. For images named by game, end your URL with /{title}.png or /{title}.jpg.",
                    style = MaterialTheme.typography.bodyMedium)
                Text("Saving makes no request. Choose downloads from the photo icon in your library.",
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button({ art.saveProvider(parsed); close() }, enabled = !invalid && art.progress == null) { Text("Save") }
        },
        dismissButton = { TextButton(close) { Text("Cancel") } }
    )
}
