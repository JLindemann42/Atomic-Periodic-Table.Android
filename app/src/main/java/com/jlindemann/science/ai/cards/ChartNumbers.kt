package com.jlindemann.science.ai.cards

import com.jlindemann.science.ai.data.UnitConverter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** How a chart writes a value. */
object ChartNumbers {

    /**
     * Two decimals at most, and three figures for what two decimals would round away: helium's
     * density is 0.000178, not 0.
     */
    fun format(value: Double): String {
        val size = abs(value)
        if (size == 0.0 || size >= 0.01) return UnitConverter.formatValue(value)
        if (size >= 1e-4) {
            val decimals = 2 - floor(log10(size)).toInt()
            return String.format(Locale.ROOT, "%.${decimals}f", value).trimEnd('0')
        }
        val exponent = floor(log10(size)).toInt()
        return "${UnitConverter.formatValue(value / 10.0.pow(exponent))} × ${DecadeLabels.sciLabel(exponent)}"
    }
}
