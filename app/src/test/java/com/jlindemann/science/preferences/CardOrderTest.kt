package com.jlindemann.science.preferences

import org.junit.Assert.assertEquals
import org.junit.Test

class CardOrderTest {

    private val standard = CardOrder.CARDS.map { it.id }

    @Test
    fun `nothing saved is the standard order`() {
        assertEquals(standard, CardOrder.resolve(emptyList()))
    }

    @Test
    fun `saved cards come first and the rest keep their order`() {
        assertEquals(
            listOf("others", "nuclear") + standard.filter { it != "others" && it != "nuclear" },
            CardOrder.resolve(listOf("others", "nuclear")),
        )
    }

    @Test
    fun `unknown and repeated ids are left out`() {
        assertEquals(
            listOf("grid") + standard.filter { it != "grid" },
            CardOrder.resolve(listOf("grid", "", "retired", "grid")),
        )
    }
}
