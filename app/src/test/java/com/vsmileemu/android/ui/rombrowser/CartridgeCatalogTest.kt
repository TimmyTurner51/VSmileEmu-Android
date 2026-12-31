package com.vsmileemu.android.ui.rombrowser

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CartridgeCatalogTest {
    private val catalog = CartridgeCatalog(File("src/main/assets/cartridges.tsv").readLines())

    @Test fun titleVariantsMatchWithoutLosingSequels() {
        val cases = listOf(
            "Alphabet Park Adventure (USA)",
            "Batman - Gotham City Rescue (USA, United Kingdom)",
            "Cars - Rev It Up in Radiator Springs (USA)",
            "Disney-Pixar Toy Story 2 - Operation Rescue Woody! (USA)",
            "Scooby-Doo! - Funland Frenzy (USA)",
            "Zayzoo - An Earth Adventure (USA) (Rev 3)"
        )
        cases.forEach { assertEquals(it, false, catalog.match(it)?.otherRegion) }
        assertEquals(6, cases.map { catalog.match(it)?.scan }.distinct().size)
        assertNull(catalog.match("Cars 2 (USA)"))
        assertNull(catalog.match("My own unknown game"))
    }

    @Test fun regionMismatchIsExplicit() {
        val uk = "Toy Story 2 - Operation - Rescue Woody! (Europe) (En-GB)"
        assertEquals("Toy Story 2 - Operation - Rescue Woody!", gameTitle(uk))
        assertTrue(catalog.match(uk)!!.otherRegion)
        assertEquals("North America", catalog.match(uk)!!.scan.region)
    }

    @Test fun ambiguousResultsNeedManualSelection() {
        val records = listOf("Demo\tUnited States\tfirst.png", "Demo\tUnited Kingdom\tsecond.png")
        val test = CartridgeCatalog(records)
        assertNull(test.match("Demo"))
        assertEquals("second.png", test.match("Demo (UK)")?.scan?.file)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unsafeFileNamesAreRejected() {
        CartridgeCatalog(listOf("Test\tUnited States\t../file.png"))
    }
}
