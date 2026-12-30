package com.jlindemann.science.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class UnitFormulaTest {

    /** The formula used to name the inverse: metre to kilometre said "divide with 0.001". */
    @Test
    fun theDivisorGivesTheResultTheToolShows() {
        UnitCatalog.categories.filterKeys { it != UnitCatalog.TEMPERATURE }.forEach { (category, units) ->
            for (from in units) for (to in units) {
                val formula = UnitCatalog.linearFormula(category, from.name, to.name)
                assertNotNull("$category: ${from.name} to ${to.name}", formula)
                val expected = UnitCatalog.convert(category, from.name, to.name, 7.0)!!
                val actual = 7.0 / formula!!.substringAfterLast("÷ ").toDouble()
                assertEquals("$category: $formula", 1.0, actual / expected, 1e-9)
            }
        }
    }

    @Test
    fun fahrenheitToCelsiusMultipliesWithFiveNinths() {
        assertEquals("(°F − 32) × 5/9", UnitCatalog.temperatureFormula("Fahrenheit", "Celsius"))
        assertEquals(100.0, UnitCatalog.convertTemperature("Fahrenheit", "Celsius", 212.0), 1e-9)
    }
}
