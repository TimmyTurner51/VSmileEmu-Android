package com.vsmileemu.android.ui.rombrowser

import java.text.Normalizer

internal data class Scan(val name: String, val region: String, val file: String)
internal data class Match(val scan: Scan, val otherRegion: Boolean)

private val tags = Regex("""\s*(?:\([^()]*\)|\[[^\[\]]*])\s*$""")
private val prefix = Regex("""^(?:disney pixar |disney s |disney |dreamworks |nick jr |nickelodeon |marvel |v smile |the )""")

internal fun gameTitle(name: String): String {
    var title = name.trim()
    while (true) {
        val shorter = title.replace(tags, "")
        if (shorter == title || shorter.isBlank()) return title
        title = shorter
    }
}

private fun titleKey(name: String): String {
    val words = Normalizer.normalize(gameTitle(name), Normalizer.Form.NFD)
        .lowercase().replace("&", " and ").replace(Regex("""\p{M}"""), "")
        .replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()
    return words.replace(prefix, "").replace(" ", "")
}

internal class CartridgeCatalog(lines: List<String>) {
    val scans = lines.map { line ->
        val (title, region, file) = line.split('\t')
        require(file.matches(Regex("""[a-zA-Z0-9_-]+\.(png|jpg|webp)""")))
        Scan(title, region, file)
    }
    private val byTitle = scans.groupBy { titleKey(it.name) }

    fun match(displayName: String): Match? {
        val candidates = byTitle[titleKey(displayName)] ?: return null
        val region = displayName.removePrefix(gameTitle(displayName)).lowercase()
        val us = region.contains("usa") || region.contains("united states") || region.contains("north america")
        val uk = region.contains("united kingdom") || region.contains("en-gb") || region.contains("(uk)")
        val aligned = candidates.filter {
            when (it.region) {
                "United States", "North America" -> us
                "United Kingdom" -> uk
                else -> region.contains(it.region.lowercase())
            }
        }
        return aligned.singleOrNull()?.let { Match(it, false) }
            ?: candidates.singleOrNull()?.let { Match(it, region.isNotBlank()) }
    }
}
