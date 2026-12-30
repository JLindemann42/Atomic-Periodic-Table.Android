package com.jlindemann.science.model

import org.junit.Assert.assertEquals
import org.junit.Test

class UnitNamesTest {

    @Test
    fun everyCategoryAndUnitHasANameToShow() {
        assertEquals(UnitCatalog.categories.keys, UnitNames.CATEGORIES.keys)
        assertEquals(UnitCatalog.categories.values.flatten().map { it.name }.toSet(), UnitNames.UNITS.keys)
        assertEquals(UnitNames.UNITS.size, UnitNames.UNITS.values.toSet().size)
    }

    @Test
    fun ionsArePrintedAsInABook() {
        assertEquals("SO₄²⁻", SolubilityData.label("SO4^2-"))
        assertEquals("NH₄⁺", SolubilityData.label("NH4^+"))
        assertEquals("CH₃CO₂⁻", SolubilityData.label("CH3CO2^-"))
        assertEquals("Fe³⁺", SolubilityData.label("Fe^3+"))
    }
}
