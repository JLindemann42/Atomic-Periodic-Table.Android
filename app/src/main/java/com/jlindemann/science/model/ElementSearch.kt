package com.jlindemann.science.model

import java.text.Normalizer
import java.util.Locale

/** The element search's filter and order, as on the website and Windows. */
object ElementSearch {
    /** The orders, as SearchPreferences saves them. */
    const val BY_NUMBER = 0
    const val BY_ELECTRONEGATIVITY = 1
    const val BY_NAME = 2

    /**
     * The elements with [query] in their name, or as their symbol or number, in the order [sort]. English names
     * count only when nothing else matches. An empty query lists them all.
     *
     * @param names alphabetical order in the app's language: Å after Z in Swedish
     */
    fun find(elements: List<Element>, query: String, sort: Int, names: Comparator<in String>): List<Element> {
        val typed = fold(query)
        val found = elements.filter { fold(it.element).contains(typed) || fold(it.short) == typed || it.number.toString() == typed }
            .ifEmpty { elements.filter { it.elementKey.contains(typed) } }
        return when (sort) {
            // Those without a value (0) come last.
            BY_ELECTRONEGATIVITY -> found.sortedWith(compareBy({ it.electro == 0.0 }, { it.electro }, { it.number }))
            BY_NAME -> found.sortedWith { a, b -> names.compare(a.element, b.element) }
            else -> found.sortedBy { it.number }
        }
    }

    /** Case and Latin accents do not count, so "jarn" finds Järn. In other scripts the marks are part of the spelling. */
    private fun fold(text: String): String =
        Normalizer.normalize(text.trim(), Normalizer.Form.NFD).replace(LATIN_ACCENTS, "").lowercase(Locale.ROOT)

    private val LATIN_ACCENTS = Regex("[\\u0300-\\u036F]")
}
