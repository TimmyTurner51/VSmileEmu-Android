package com.vsmileemu.android.ui.rombrowser

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vsmileemu.android.data.model.Rom
import com.vsmileemu.android.ui.theme.Brand

@Composable
fun RomBrowserScreen(
    viewModel: RomBrowserViewModel,
    onRomSelected: (Rom) -> Unit,
    onSettingsClick: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    var search by rememberSaveable { mutableStateOf("") }
    val games = remember(state.roms, search) {
        state.roms.filter { it.displayName.contains(search.trim(), ignoreCase = true) }
    }
    val art: CartridgeArt = viewModel()
    var grid by rememberSaveable { mutableStateOf(true) }
    var selection by rememberSaveable { mutableStateOf<String?>(null) }
    var loaded by remember(state.roms) { mutableStateOf(false) }
    LaunchedEffect(state.roms) { art.load(state.roms); loaded = true }
    val notices = remember { SnackbarHostState() }
    LaunchedEffect(art.message) {
        art.message?.let { notices.showSnackbar(it); art.dismiss() }
    }
    ArtDialogs(art, state.roms, selection) { selection = null }
    Scaffold(snackbarHost = { SnackbarHost(notices) }) { padding ->
        LazyVerticalGrid(
            columns = if (grid) GridCells.Adaptive(142.dp) else GridCells.Fixed(1),
            modifier = Modifier.padding(padding).fillMaxSize().imePadding(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Brand(44.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("V.Smile", Modifier.weight(1f), fontWeight = FontWeight.Black,
                            fontSize = 23.sp, letterSpacing = (-.6).sp)
                        IconButton({ selection = "library" },
                            enabled = loaded && !state.isLoading && art.progress == null && state.roms.isNotEmpty()) {
                            Icon(Icons.Default.AddPhotoAlternate, "Download cartridge art")
                        }
                        IconButton(viewModel::loadRoms, enabled = !state.isLoading && art.progress == null) {
                            Icon(Icons.Default.Refresh, "Rescan library")
                        }
                        IconButton(onSettingsClick) { Icon(Icons.Default.Settings, "Settings") }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Game library", style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold, letterSpacing = (-.6).sp)
                        Spacer(Modifier.width(10.dp))
                        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(games.size.toString(), Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton({ grid = !grid }) {
                            Icon(if (grid) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                                if (grid) "List view" else "Cartridge view")
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    TextField(search, { search = it }, Modifier.fillMaxWidth(),
                        singleLine = true, shape = RoundedCornerShape(18.dp),
                        placeholder = { Text("Search games") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = {
                            if (search.isNotEmpty()) IconButton({ search = "" }) {
                                Icon(Icons.Default.Close, "Clear search")
                            }
                        },
                        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent))
                    Spacer(Modifier.height(12.dp))
                    art.progress?.let { status ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text(status, Modifier.weight(1f).padding(start = 10.dp))
                            TextButton({ art.cancel() }) { Text("Stop") }
                        }
                    }
                    when {
                        state.isLoading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        state.error != null -> {
                            Text(state.error!!, color = MaterialTheme.colorScheme.error)
                            Button(viewModel::loadRoms) { Text("Try again") }
                        }
                        else -> {
                            if (!state.hasBios) {
                                Text("No BIOS found. Add bios/vsmile_bios.bin and rescan if games won’t start.",
                                    Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.error)
                            }
                            if (games.isEmpty()) {
                                Text(if (state.roms.isEmpty()) "Add uncompressed .bin files to the roms folder, then tap refresh."
                                    else "No games match your search.", Modifier.padding(vertical = 20.dp))
                            }
                        }
                    }
                }
            }
            if (state.error == null) {
                items(games, key = { it.uri.toString() }) { rom ->
                    GameTile(rom, grid, art.covers[rom.uri],
                        play = { onRomSelected(rom) },
                        edit = { if (art.progress == null) selection = rom.uri.toString() })
                }
            }
        }
    }
}

@Composable
private fun GameTile(rom: Rom, grid: Boolean, cover: Cover?, play: () -> Unit, edit: () -> Unit) {
    val title = gameTitle(rom.displayName)
    val region = rom.displayName.removePrefix(title).trim().replace(") (", " · ").trim('(', ')')
    val details = listOfNotNull(region.ifBlank { null }, if (!grid) rom.fileSizeFormatted else null,
        if (rom.hasSaveData) "Save found" else null).joinToString("  ·  ")
    val shape = RoundedCornerShape(18.dp)
    val label: @Composable () -> Unit = {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 19.sp,
            maxLines = 4, overflow = TextOverflow.Ellipsis)
        if (details.isNotEmpty()) Text(details, color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    val menu: @Composable () -> Unit = {
        IconButton(onClick = edit, modifier = Modifier.width(if (grid) 30.dp else 48.dp)) {
            Icon(Icons.Default.MoreVert, "Cartridge art for " + rom.displayName,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
    val tile = Modifier.fillMaxWidth().clip(shape).clickable(onClick = play, onClickLabel = "Play " + title)
    if (grid) {
        Column(tile.padding(vertical = 6.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .58f)).padding(10.dp),
                contentAlignment = Alignment.Center) {
                Cartridge(cover, title, Modifier.fillMaxSize())
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(start = 3.dp, top = 8.dp, bottom = 4.dp)) { label() }
                menu()
            }
        }
    } else {
        Row(tile.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Cartridge(cover, title, Modifier.size(74.dp))
            Column(Modifier.weight(1f).padding(start = 13.dp)) { label() }
            menu()
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun Cartridge(cover: Cover?, title: String, modifier: Modifier) {
    if (cover != null) {
        AsyncImage(cover.image, cover.scan?.let { "Cartridge · " + it.region } ?: "Custom cartridge",
            modifier, contentScale = ContentScale.Fit)
        return
    }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            fun rect(c: Color, x: Float, y: Float, width: Float, height: Float, r: Float) {
                drawRoundRect(c, Offset(w*x, w*y), Size(w*width, w*height), CornerRadius(w*r))
            }
            // Blank, unbranded label and the scalloped top edge of a classic Smartridge.
            rect(Color(0xff8773b8), .12f, .77f, .76f, .16f, .01f)
            rect(Color(0xff695396), .12f, .77f, .76f, .065f, .005f)
            val shell = Path().apply {
                moveTo(.06f*w, .815f*w)
                lineTo(.06f*w, .21f*w)
                cubicTo(.06f*w, .09f*w, .17f*w, .025f*w, .3f*w, .07f*w)
                cubicTo(.38f*w, .105f*w, .42f*w, .05f*w, .5f*w, .05f*w)
                cubicTo(.58f*w, .05f*w, .62f*w, .105f*w, .7f*w, .07f*w)
                cubicTo(.83f*w, .025f*w, .94f*w, .09f*w, .94f*w, .21f*w)
                lineTo(.94f*w, .815f*w)
                close()
            }
            drawPath(shell, Brush.verticalGradient(listOf(Color(0xffafa0d2), Color(0xff8673b7))))
            drawPath(shell, Color.White.copy(.28f), style = androidx.compose.ui.graphics.drawscope.Stroke(w*.008f))
            rect(Color(0xff655491), .097f, .16f, .806f, .47f, .04f)
            rect(Color(0xffe9e2d7), .105f, .168f, .79f, .45f, .035f)
            rect(Color(0xff75619f), .115f, .666f, .77f, .14f, .035f)
            rect(Color(0xff9785be), .12f, .674f, .76f, .14f, .03f)
        }
        Text(if (maxWidth < 90.dp) title.take(2).uppercase() else title.substringBefore(" - "),
            Modifier.fillMaxWidth(.72f).offset(y = maxWidth * -.106f), textAlign = TextAlign.Center,
            fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 16.sp, maxLines = 3,
            overflow = TextOverflow.Ellipsis, color = Color(0xff372956))
    }
}
