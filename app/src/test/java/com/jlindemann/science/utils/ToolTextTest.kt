package com.jlindemann.science.utils

import com.jlindemann.science.model.UnitCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The same cases as the website's `tests/tools/chem.test.mjs` and Windows' `ToolTextTest`: the calculators write alike everywhere. */
class ToolTextTest {

    @Test
    fun resultsHaveEightDigitsAtMost() {
        for ((value, text) in listOf(
            0.0 to "0", 1000.0 to "1000", 0.6213711922373341 to "0.62137119", 1.0000000001 to "1", 1.5e-7 to "1.5E-7",
            0.00012345 to "0.00012345", 1e15 to "1E15", 123456789012.0 to "123456790000", -40.0 to "-40",
            Double.NaN to "—"
        )) assertEquals(text, ToolText.shown(value))
        assertEquals("—", ToolText.shown(null))
    }

    @Test
    fun aCommaIsADecimalPoint() {
        assertEquals(22.4, ToolText.typed("22,4")!!, 0.0)
        assertEquals(22.4, ToolText.typed(" 22.4 ")!!, 0.0)
        assertEquals(1000.0, ToolText.typed("1e3")!!, 0.0)
        assertNull(ToolText.typed(""))
        assertNull(ToolText.typed("-"))
    }

    @Test
    fun aConversionShowsItsFormula() {
        assertEquals("1 Kilometer = 0.62137119 Mile", ToolText.unitFormula("Length", "Kilometer", "Mile") { it })
        assertEquals("°C = (°F − 32) × 5/9", ToolText.unitFormula("Temperature", "Fahrenheit", "Celsius") { it })
        assertEquals("1 Kelvin = 1 Kelvin", ToolText.unitFormula("Temperature", "Kelvin", "Kelvin") { it })
    }

    /** The formula used to name the inverse: metre to kilometre said "divide with 0.001". */
    @Test
    fun theFormulaGivesTheResultTheToolShows() {
        UnitCatalog.categories.filterKeys { it != UnitCatalog.TEMPERATURE }.forEach { (category, units) ->
            for (from in units) for (to in units) {
                val formula = ToolText.unitFormula(category, from.name, to.name) { "u" }
                val one = formula.removePrefix("1 u = ").removeSuffix(" u").toDouble()
                assertEquals("$category: $formula", 1.0, 7 * one / UnitCatalog.convert(category, from.name, to.name, 7.0)!!, 1e-6)
            }
        }
    }

    @Test
    fun aSavedGasCalculationCanBeReadBack() {
        val saved = ToolText.parseGasSummary("P=1 atm, V=22.4 L, T=273 K")
        assertNotNull(saved)
        assertEquals('n', saved!!.target)
        assertEquals("22.4" to "L", saved.given['V'])
        assertEquals("22,4" to "L", ToolText.parseGasSummary("P=1 atm, V=22,4 L, T=273 K")!!.given['V'])
        assertNull(ToolText.parseGasSummary("P=1 atm, V=22.4 L"))
    }

    @Test
    fun aLabelLosesItsSymbolAndColon() {
        assertEquals("Pressure", ToolText.label("Pressure (P):"))
        assertEquals("压力", ToolText.label("压力（P）："))
        assertEquals("Favoriter", ToolText.label("Favoriter:"))
    }
}
