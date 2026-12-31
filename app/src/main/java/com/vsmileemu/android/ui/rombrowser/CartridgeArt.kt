package com.vsmileemu.android.ui.rombrowser

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vsmileemu.android.data.model.Rom
import kotlinx.coroutines.*
import java.io.File
import java.io.InputStream
import com.vsmileemu.android.BuildConfig
import java.util.UUID
import javax.net.ssl.HttpsURLConnection

internal data class Cover(val image: File, val scan: Scan?)
internal data class Download(val rom: Rom, val scan: Scan)

internal class CartridgeArt(private val app: Application) : AndroidViewModel(app) {
    private val dir = File(app.noBackupFilesDir, "cartridges")
    val catalog = CartridgeCatalog(app.assets.open("cartridges.tsv").bufferedReader().use { it.readLines() })
    private val prefs = app.getSharedPreferences("cover_provider", 0)
    private val personalDefault = if (BuildConfig.DEBUG) runCatching {
        app.assets.open("personal-provider").bufferedReader().use { it.readText().trim() }
    }.getOrNull() else null
    var provider by mutableStateOf(CoverProvider.parse(prefs.getString("url", personalDefault).orEmpty()))
        private set

    fun saveProvider(value: CoverProvider?) {
        prefs.edit().putString("url", value?.template.orEmpty()).apply()
        provider = value
    }

    fun match(rom: Rom): Match? {
        if (provider?.usesTitle == true) {
            val name = gameTitle(rom.displayName)
            if (name.isBlank() || name == "." || name == "..") return null
            return Match(Scan(name, "Title", ""), false)
        }
        return catalog.match(rom.displayName)
    }

    val covers = mutableStateMapOf<Uri, Cover>()
    var progress by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    private var job: Job? = null

    private fun ref(rom: Rom) = File(dir, UUID.nameUUIDFromBytes(rom.uri.toString().toByteArray()).toString() + ".ref")

    suspend fun load(roms: List<Rom>) {
        val saved = withContext(Dispatchers.IO) {
            roms.mapNotNull { rom ->
                val link = ref(rom)
                if (!link.isFile) return@mapNotNull null
                val record = runCatching { link.readText() }.getOrNull() ?: return@mapNotNull null
                val id = record.substringBefore('|')
                val legacy = catalog.scans.find { it.file == id }
                if (legacy == null && !id.matches(Regex("""(own|net)-[a-f0-9-]{36}"""))) return@mapNotNull null
                val scan = if (id.startsWith("net-")) {
                    catalog.scans.find { it.file == record.substringAfter('|') }
                        ?: Scan(gameTitle(rom.displayName), "Title", "")
                } else legacy
                val file = File(dir, id)
                if (file.isFile) rom.uri to Cover(file, scan) else null
            }
        }
        covers.putAll(saved)
    }

    // The user chooses whether the server sees catalog IDs or game titles.
    private fun fetch(source: CoverProvider, scan: Scan, image: File) {
        if (image.isFile) return
        val connection = source.imageUrl(scan)
            .openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10000
            connection.readTimeout = 15000
            connection.setRequestProperty("User-Agent", "VSmileEmu-Android/0.3 (cartridge library)")
            check(connection.responseCode == 200)
            connection.inputStream.use { thumbnail(it, image) }
        } finally {
            connection.disconnect()
        }
    }

    private fun thumbnail(input: InputStream, output: File) {
        val source = File.createTempFile("scan", ".tmp", dir)
        val temp = File.createTempFile("thumb", ".tmp", dir)
        try {
            source.outputStream().use { out ->
                val bytes = ByteArray(32768)
                var total = 0
                while (true) {
                    val count = input.read(bytes)
                    if (count < 0) break
                    total += count
                    require(total <= 16 * 1024 * 1024)
                    out.write(bytes, 0, count)
                }
            }
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(source.path, options)
            val longest = maxOf(options.outWidth, options.outHeight)
            require(longest in 1..16384)
            options.inSampleSize = 1
            while (longest / options.inSampleSize > 1024) options.inSampleSize *= 2
            options.inJustDecodeBounds = false
            val bitmap = checkNotNull(BitmapFactory.decodeFile(source.path, options))
            try {
                temp.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            } finally {
                bitmap.recycle()
            }
            check(temp.renameTo(output))
        } finally {
            source.delete()
            temp.delete()
        }
    }

    private suspend fun update(rom: Rom, scan: Scan? = null, uri: Uri? = null) {
        val old = covers[rom.uri]
        val file = withContext(Dispatchers.IO) {
            dir.mkdirs()
            val link = ref(rom)
            val image = when {
                scan != null -> {
                    val source = checkNotNull(provider)
                    File(dir, source.cacheId(scan)).also { fetch(source, scan, it) }
                }
                uri != null -> File(dir, "own-" + UUID.randomUUID()).also { dest ->
                    checkNotNull(app.contentResolver.openInputStream(uri)).use { thumbnail(it, dest) }
                }
                else -> null
            }
            ensureActive()
            if (image != null) {
                val temp = File.createTempFile("ref", ".tmp", dir)
                try {
                    temp.writeText(image.name + if (scan == null) "" else "|" + scan.file)
                    check(temp.renameTo(link))
                } finally {
                    temp.delete()
                }
            } else check(!link.exists() || link.delete())
            if (old != null && old.image != image && dir.listFiles().orEmpty().none {
                    it.extension == "ref" && it.readText().substringBefore("|") == old.image.name
                }) old.image.delete()
            image
        }
        if (file == null) covers.remove(rom.uri) else covers[rom.uri] = Cover(file, scan)
    }

    fun download(requests: List<Download>) {
        if (progress != null || requests.isEmpty()) return
        job = viewModelScope.launch {
            var saved = 0
            val total = requests.size
            try {
                for ((index, request) in requests.withIndex()) {
                    progress = "Fetching cartridge ${index + 1} of $total"
                    try {
                        update(request.rom, request.scan)
                        saved++
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        // One missing scan must not interrupt other downloads.
                    }
                    if (index < total - 1) delay(400)
                }
                message = if (saved == total) "Cartridge art saved for $saved of $total."
                    else "Saved $saved of $total. Check the connection and retry missing scans."
            } finally {
                progress = null
            }
        }
    }

    fun customize(rom: Rom, uri: Uri?) {
        if (progress != null) return
        job = viewModelScope.launch {
            progress = "Updating cartridge…"
            try {
                update(rom, uri = uri)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                message = "Could not update cartridge. Choose a PNG or JPEG under 16 MB."
            } finally {
                progress = null
            }
        }
    }

    fun cancel() = job?.cancel()
    fun dismiss() { message = null }
}
