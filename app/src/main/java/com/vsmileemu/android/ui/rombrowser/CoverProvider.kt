package com.vsmileemu.android.ui.rombrowser

import java.net.URI
import java.net.URLEncoder
import java.net.URL
import java.util.UUID

/** A directory of catalog IDs, or a user-supplied path template. No query credentials. */
internal class CoverProvider private constructor(val template: String, val host: String) {
    val usesTitle = template.contains("{title}")

    fun imageUrl(scan: Scan): URL {
        val value = if (usesTitle) scan.name else scan.file
        require(value.isNotBlank() && value != "." && value != "..")
        val path = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
        return URI(template.replace(if (usesTitle) "{title}" else "{file}", path)).toURL()
    }

    fun cacheId(scan: Scan): String =
        "net-" + UUID.nameUUIDFromBytes(imageUrl(scan).toString().toByteArray())

    companion object {
        fun parse(text: String): CoverProvider? {
            val input = text.trim()
            if (input.isEmpty() || input.length > 2048 || '\\' in input) return null
            val template = if ('{' in input) input else input.trimEnd('/') + "/{file}"
            val token = listOf("{file}", "{title}").singleOrNull { it in template } ?: return null
            val index = template.indexOf(token)
            if (index != template.lastIndexOf(token)) return null
            val uri = runCatching { URI(template.replace(token, "image")) }.getOrNull()
                ?: return null
            if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank() ||
                uri.userInfo != null || uri.rawQuery != null || uri.rawFragment != null ||
                (uri.port != -1 && uri.port !in 1..65535) ||
                index <= template.indexOf('/', 8) || uri.rawPath.isEmpty() ||
                uri.normalize() != uri || uri.rawPath.split('/').any { it == ".." }) return null
            return CoverProvider(template, uri.host)
        }
    }
}
