package com.jlindemann.science.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The favorite bar in the account document. The Windows app's test of the same name has the same cases. */
class FavoriteBarDocumentTest {

    private fun choice(at: Long, vararg keys: String) = FavoriteBarChoice(keys.toList(), at)

    @Test
    fun `reads what the website writes, and writes it back the same`() {
        val field = mapOf("keys" to listOf("Phase", "MohsHardness"), "updatedAt" to 1_760_000_000_000L)
        val read = FavoriteBarDocument.fromField(field)!!
        assertEquals(choice(1_760_000_000_000L, "Phase", "MohsHardness"), read)
        assertEquals(field, FavoriteBarDocument.toField(read))
    }

    @Test
    fun `anything of another shape is no choice`() {
        assertNull(FavoriteBarDocument.fromField(null))
        assertNull(FavoriteBarDocument.fromField("Phase"))
        assertNull(FavoriteBarDocument.fromField(mapOf("updatedAt" to 5L)))
    }

    @Test
    fun `a double time, a repeated key and a key that is no text are put right`() {
        assertEquals(
            choice(5, "Phase", "FromNewerVersion"),
            FavoriteBarDocument.fromField(mapOf("keys" to listOf("Phase", 3L, "Phase", "", "FromNewerVersion"), "updatedAt" to 5.0)),
        )
        assertEquals(0L, FavoriteBarDocument.fromField(mapOf("keys" to emptyList<String>()))!!.updatedAt)
    }

    @Test
    fun `the newer edit wins whole, and the cloud's on a tie`() {
        val older = choice(1, "Phase", "ElementDensity")
        val newer = choice(2, "ElementBlock")
        assertEquals(newer, FavoriteBarDocument.merge(newer, older))
        assertEquals(newer, FavoriteBarDocument.merge(older, newer))
        assertEquals(choice(1, "ElementBlock"), FavoriteBarDocument.merge(older, choice(1, "ElementBlock")))
    }

    @Test
    fun `an emptied bar is a choice, no bar is not`() {
        assertEquals(choice(3), FavoriteBarDocument.merge(choice(3), choice(2, "Phase")))
        assertEquals(choice(2, "Phase"), FavoriteBarDocument.merge(null, choice(2, "Phase")))
        assertEquals(choice(0, "Phase"), FavoriteBarDocument.merge(choice(0, "Phase"), null))
        assertNull(FavoriteBarDocument.merge(null, null))
    }
}
