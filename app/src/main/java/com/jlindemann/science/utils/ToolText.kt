package com.jlindemann.science.utils

import com.jlindemann.science.model.UnitCatalog
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs

/**
 * How the calculators write numbers, formulas and saved calculations. The website's `chem.js` and Windows' `ToolText`
 * follow the same rules with the same cases in their tests, so the same input reads the same everywhere.
 */
object ToolText {

    /** What stands where a result would, when there is none. */
    const val NONE = "—"

    /** A typed number. A comma or a point is a decimal separator in every language. */
    fun typed(text: CharSequence?): Double? =
        text?.trim()?.toString()?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it.isFinite() }

    /** Up to eight significant digits, as 1.5E-7 when very large or small. */
    fun shown(value: Double?): String {
        if (value == null || !value.isFinite()) return NONE
        if (value == 0.0) return "0"
        val rounded = BigDecimal(value).round(MathContext(8, RoundingMode.HALF_UP)).stripTrailingZeros()
        if (abs(value) in 1e-4..<1e12) return rounded.toPlainString()
        val digits = BigDecimal(rounded.unscaledValue(), rounded.precision() - 1)
        return "${digits.toPlainString()}E${rounded.precision() - rounded.scale() - 1}"
    }

    /** A mass in g/mol, or a percentage, with at most this many decimals. */
    fun decimals(value: Double, count: Int): String =
        BigDecimal(value).setScale(count, RoundingMode.HALF_UP)
            .let { if (it.signum() == 0) "0" else it.stripTrailingZeros().toPlainString() }

    /** "1 Kilometer = 0.62137119 Mile", or a temperature's formula. [name] gives a unit's name as it is shown. */
    fun unitFormula(category: String, from: String, to: String, name: (String) -> String): String =
        UnitCatalog.temperatureFormula(from, to).ifEmpty {
            "1 ${name(from)} = ${shown(UnitCatalog.convert(category, from, to, 1.0))} ${name(to)}"
        }

    /** A saved gas calculation read back: the given values with their units by symbol, and the symbol that was solved for. */
    data class GasSummary(val target: Char, val given: Map<Char, Pair<String, String>>)

    private val GAS_PART = Regex("""([PVnT])\s*=\s*(\S+)\s+(\S+)""")

    /** Reads "P=1 atm, V=22.4 L, T=273 K", or null when it does not hold three of the four. */
    fun parseGasSummary(summary: String): GasSummary? {
        val given = summary.split(Regex(""",\s+""")).mapNotNull { GAS_PART.matchEntire(it.trim())?.destructured }
            .associate { (symbol, value, unit) -> symbol.single() to (value to unit) }
        return "PVnT".filter { it !in given }.singleOrNull()?.let { GasSummary(it, given) }
    }

    private val LABEL_END = Regex("""\s*[(（][^)）]*[)）]|\s*[:：]\s*$""")

    /** "Pressure (P):" as "Pressure": texts that were written to stand in front of a field. */
    fun label(text: String): String = LABEL_END.replace(text, "").trim()
}
