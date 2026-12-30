package com.jlindemann.science.ai.cards

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Round values for an axis: 0, 20, 40 rather than 3, 21, 39. */
object ChartTicks {

    /** At most [most] round values from [low] to [high], evenly spaced. */
    fun linear(low: Double, high: Double, most: Int = 5): List<Double> {
        if (high <= low || most < 1) return listOf(low)
        val rough = (high - low) / most
        val magnitude = 10.0.pow(floor(log10(rough)))
        val step = listOf(1.0, 2.0, 5.0, 10.0).map { it * magnitude }.first { it >= rough * (1 - 1e-9) }
        val first = ceil(low / step - 1e-9).toLong()
        val last = floor(high / step + 1e-9).toLong()
        return (first..last).map { it * step }
    }

    /** Whole numbers only, for electrons and masses. */
    fun whole(low: Int, high: Int, most: Int = 5): List<Int> =
        linear(low.toDouble(), high.toDouble(), most).filter { it == floor(it) }.map { it.toInt() }

    /**
     * Powers of ten from [low] to [high], every other one when there are more than [most]. A span
     * that holds fewer than two is given 1, 2 and 5 of each.
     */
    fun log(low: Double, high: Double, most: Int = 5): List<Double> {
        if (low <= 0 || high <= low) return listOf(high)
        val decades = (ceil(log10(low) - 1e-9).toInt()..floor(log10(high) + 1e-9).toInt()).toList()
        if (decades.size >= 2) {
            val step = ceil(decades.size / most.toDouble()).toInt().coerceAtLeast(1)
            return decades.filterIndexed { i, _ -> i % step == 0 }.map { 10.0.pow(it) }
        }
        return (floor(log10(low)).toInt()..ceil(log10(high)).toInt())
            .flatMap { d -> listOf(1.0, 2.0, 5.0).map { it * 10.0.pow(d) } }
            .filter { it in low..high }
            .ifEmpty { listOf(low, high) }
    }
}
