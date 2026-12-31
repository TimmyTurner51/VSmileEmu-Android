package com.vsmileemu.android.ui.rombrowser

import org.junit.Assert.*
import org.junit.Test

class CoverProviderTest {
    private val scan = Scan("Game #4 / A & B?", "USA", "test.png")

    @Test fun directoryAndFileTemplateAgree() {
        val folder = CoverProvider.parse(" https://example.org/images ")!!
        val template = CoverProvider.parse("https://example.org/images/{file}")!!
        assertEquals("https://example.org/images/test.png", folder.imageUrl(scan).toString())
        assertEquals(template.cacheId(scan), folder.cacheId(scan))
        assertNotEquals(folder.cacheId(scan), CoverProvider.parse("https://other.example")!!.cacheId(scan))
    }

    @Test fun titleEscapesReservedCharactersAsOnePathSegment() {
        val template = CoverProvider.parse("https://example.org/images/{title}.jpg")!!
        assertEquals("https://example.org/images/Game%20%234%20%2F%20A%20%26%20B%3F.jpg",
            template.imageUrl(scan).toString())
    }

    @Test fun invalidProvidersCannotBeUsed() {
        listOf("", "http://example.org", "file:///stuff", "https://", "https://example.org/../x",
            "https://user:pass@example.org", "https://{file}.example.org/cover",
            "https://example.org/f?token=x", "https://example.org/a#frag",
            "https://example.org/{bad}", "https://example.org/{title}/{file}",
            "https://example.org:65536", "https://example.org\\@elsewhere").forEach {
            assertNull(it, CoverProvider.parse(it))
        }
    }
}
