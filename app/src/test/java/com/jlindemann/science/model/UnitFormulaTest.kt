package com.jlindemann.science.model

import org.junit.Assert.assertEquals
import org.junit.Test

class UnitFormulaTest {

    @Test
    fun fahrenheitToCelsiusMultipliesWithFiveNinths() {
        assertEquals("°C = (°F − 32) × 5/9", UnitCatalog.temperatureFormula("Fahrenheit", "Celsius"))
        assertEquals(100.0, UnitCatalog.convertTemperature("Fahrenheit", "Celsius", 212.0), 1e-9)
    }
}
