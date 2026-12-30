package com.jlindemann.science.preferences

import com.jlindemann.science.sync.FavoriteBarChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteBarTest {

    @Test
    fun `the settings page has every property once`() {
        val grouped = FavoriteBar.GROUPS.flatMap { it.second }
        assertEquals(35, FavoriteBar.PROPERTIES.size)
        assertEquals(FavoriteBar.PROPERTIES.map { it.key }.sorted(), grouped.sorted())
        assertTrue(FavoriteBar.DEFAULTS.all { FavoriteBar.property(it) != null })
    }

    @Test
    fun `only the hardnesses need PRO`() {
        assertEquals(
            listOf("MohsHardness", "VickersHardness", "BrinellHardness"),
            FavoriteBar.PROPERTIES.filter { it.pro }.map { it.key },
        )
    }

    @Test
    fun `a choice is kept in the shared order, with a newer version's keys after it`() {
        assertEquals(
            listOf("ElementDensity", "Phase", "FromNewerVersion"),
            FavoriteBar.arrange(listOf("FromNewerVersion", "Phase", "ElementDensity", "FromNewerVersion")),
        )
    }

    @Test
    fun `old preferences that were never set are no choice`() {
        assertNull(FavoriteBar.fromLegacy { null })
        // The unit was shared with nothing that was shown
        assertNull(FavoriteBar.fromLegacy { if (it == "Degree") 1 else null })
    }

    @Test
    fun `old preferences become the same bar, undated`() {
        val old = mapOf("Phase" to 0, "Density" to 1, "Boiling" to 1, "Degree" to 1, "Radioactive" to 1)
        assertEquals(
            FavoriteBarChoice(
                listOf("ElementAtomicWeight", "ElementDensity", "ElementElectronegativity", "BoilingPointCelsius", "Radioactive"), 0L,
            ),
            FavoriteBar.fromLegacy(old::get),
        )
    }

    @Test
    fun `an old temperature without a unit was in Kelvin`() {
        assertTrue("MeltingPointKelvin" in FavoriteBar.fromLegacy(mapOf("Melting" to 1)::get)!!.keys)
    }
}
