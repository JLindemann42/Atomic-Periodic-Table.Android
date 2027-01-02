package com.jlindemann.science.ai.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** The same cases as the web's formula.test.mjs, Windows' FormulaTextTest and iOS' ElementTests. */
class FormulaTextTest {

    @Test
    fun `a formula has its counts lowered and its charges raised`() {
        for ((plain, printed) in listOf(
            "H2SO4" to "H₂SO₄",
            "Fe2(SO4)3" to "Fe₂(SO₄)₃",
            "C12H22O11" to "C₁₂H₂₂O₁₁",
            "K4[Fe(CN)6]" to "K₄[Fe(CN)₆]",
            "CuSO4·5H2O" to "CuSO₄·5H₂O",
            "4Fe + 3O2 → 2Fe2O3" to "4Fe + 3O₂ → 2Fe₂O₃",
            "SO4^2-" to "SO₄²⁻",
            "NH4^+" to "NH₄⁺",
            "Topaz (Al2(F,OH)2SiO4)" to "Topaz (Al₂(F,OH)₂SiO₄)",
            "Gypsum (CaSO4 2H2O)" to "Gypsum (CaSO₄ 2H₂O)",
            "NaCl" to "NaCl",
            "" to "",
        )) assertEquals(printed, FormulaText.format(plain))
    }

    @Test
    fun `formulas are found in running text`() {
        for ((plain, printed) in listOf(
            "The molar mass of **H2SO4** is 98.08 g/mol." to "The molar mass of **H₂SO₄** is 98.08 g/mol.",
            "M(Ca(OH)2) = 74.09 g/mol" to "M(Ca(OH)₂) = 74.09 g/mol",
            "4Fe + 3O2 → 2Fe2O3" to "4Fe + 3O₂ → 2Fe₂O₃",
            "(NH4)2SO4, O2 and O3" to "(NH₄)₂SO₄, O₂ and O₃",
            "Quartz (SiO2)" to "Quartz (SiO₂)",
            "SO4^2- and Fe^3+" to "SO₄²⁻ and Fe³⁺",
            "4f^14 6s^2" to "4f¹⁴ 6s²",
        )) assertEquals(printed, FormulaText.inText(plain))
    }

    @Test
    fun `what only looks like a formula is left alone`() {
        for (text in listOf(
            "K2 L8 M18 N2", "K2 L8 M18 N18 O2 P0", "U235 and C14", "vitamin B12", "P6_3/mmc", "Fm-3m", "Zn2+", "SO42-", "pH7.4",
            "UN1049", "https://example.com/H2O", "?formula=H2O", "Element 26, 2024", "H₂O",
        )) assertEquals(text, FormulaText.inText(text))
    }
}
