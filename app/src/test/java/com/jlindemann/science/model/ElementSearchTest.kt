package com.jlindemann.science.model

import com.jlindemann.science.ai.data.TestAssets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.Collator
import java.util.Locale

/** The search's results, over the shipped element tables. The same cases as Windows' ElementSearchTest. */
class ElementSearchTest {
    private fun elements(language: String): List<Element> {
        val names = TestAssets.elementTable(language)
        return ArrayList<Element>().also { ElementModel.getList(it) }
            .map { it.copy(element = names[it.elementKey]!!["element"] as String) }
    }

    private fun find(language: String, query: String, sort: Int = ElementSearch.BY_NUMBER) =
        ElementSearch.find(elements(language), query, sort, Collator.getInstance(Locale(language)))

    @Test
    fun findsByNameSymbolAndNumber() {
        for ((language, query, expected) in listOf(
            Triple("sv", "järn", "Fe"),
            Triple("sv", " jarn ", "Fe"),
            Triple("sv", "26", "Fe"),
            Triple("sv", "iron", "Fe"), // English, as nothing in Swedish matches
            Triple("en", "tung", "W"),
            Triple("en", "12", "Mg"), // not 112
            Triple("en", "xyz", ""),
        )) assertEquals(query, expected, find(language, query).joinToString(",") { it.short })
    }

    @Test
    fun aSymbolIsFoundAmongTheNamesThatHoldIt() {
        val symbols = find("en", "w").map { it.short }
        assertTrue("W" in symbols) // Tungsten has no w
        assertTrue("Lr" in symbols) // Lawrencium
    }

    @Test
    fun anEmptyQueryListsEveryElementInEveryOrder() {
        for (sort in 0..2) for (query in listOf("", "  ")) assertEquals(118, find("sv", query, sort).size)
        assertEquals((1..118).toList(), find("en", "").map { it.number })
    }

    @Test
    fun sortsByElectronegativityWithTheUnknownLast() {
        val found = find("en", "", ElementSearch.BY_ELECTRONEGATIVITY).map { it.electro }
        val known = found.takeWhile { it > 0 }
        assertEquals(known.sorted(), known)
        assertEquals(3.98, known.last(), 0.0)
        assertTrue(known.size < 118 && found.drop(known.size).all { it == 0.0 })
    }

    /** Å and Ä come after Z in Swedish, not beside A. */
    @Test
    fun sortsByNameAsTheLanguageDoes() {
        assertEquals("Actinium", find("en", "", ElementSearch.BY_NAME).first().element)
        val names = find("sv", "", ElementSearch.BY_NAME).map { it.element }
        assertEquals(names.sortedWith(Collator.getInstance(Locale("sv"))), names)
    }

    /** The list has its own copy of these; the element page shows the shared table's. */
    @Test
    fun theListHasTheSharedTablesValues() {
        val table = TestAssets.elementTable("en")
        for (element in elements("en")) {
            val shared = table[element.elementKey]!!
            assertEquals(element.elementKey, shared["element_electronegativty"].toString().toDoubleOrNull() ?: 0.0, element.electro, 0.0)
            assertEquals(element.elementKey, shared["element_atomic_number"].toString().toInt(), element.number)
            assertEquals(element.elementKey, shared["short"], element.short)
        }
    }
}
