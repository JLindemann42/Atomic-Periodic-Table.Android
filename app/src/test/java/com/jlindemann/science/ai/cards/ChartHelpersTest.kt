package com.jlindemann.science.ai.cards

import com.jlindemann.science.ai.chat.ChatFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The parts of the chat's charts that can be wrong without a screen: axes, signs and powers. */
class ChartHelpersTest {

    @Test
    fun aLinearAxisHasRoundValuesInsideItsRange() {
        assertEquals(listOf(0.0, 20.0, 40.0, 60.0, 80.0, 100.0), ChartTicks.linear(0.0, 100.0))
        assertEquals(listOf(10, 15, 20), ChartTicks.whole(8, 22))
        assertEquals(listOf(7), ChartTicks.whole(7, 7))
    }

    @Test
    fun aWholeAxisNeverRepeatsANumber() {
        for (high in 2..120) {
            val ticks = ChartTicks.whole(1, high)
            assertEquals(ticks.distinct(), ticks)
            assertTrue("$high: $ticks", ticks.isNotEmpty() && ticks.all { it in 1..high })
        }
    }

    @Test
    fun aLogAxisHasPowersOfTenAndNeverTooMany() {
        assertEquals(listOf(10.0, 100.0, 1000.0), ChartTicks.log(5.1, 1648.0).map { Math.rint(it) })
        assertTrue(ChartTicks.log(1e-9, 1e12).size <= 5)
        // Less than two whole decades: finer steps, so the axis is not left without values.
        assertTrue(ChartTicks.log(12.0, 90.0).size >= 2)
        assertTrue(ChartTicks.log(3.0, 4.0).isNotEmpty())
    }

    @Test
    fun aSmallValueIsNotRoundedAway() {
        assertEquals("0.000178", ChartNumbers.format(0.00017846))
        assertEquals("0.002", ChartNumbers.format(0.002))
        assertEquals("8.96", ChartNumbers.format(8.96))
        assertEquals("281", ChartNumbers.format(281.0))
        assertEquals("0", ChartNumbers.format(0.0))
        assertEquals("3.2 × 10⁻⁷", ChartNumbers.format(3.2e-7))
    }

    @Test
    fun powersAreRaised() {
        assertEquals("[Xe] 4f¹⁴ 5d¹⁰ 6s¹", Superscripts.raise("[Xe] 4f^14 5d^10 6s^1"))
        assertEquals("5.8 × 10⁴", Superscripts.raise("5.8 × 10^4"))
        assertEquals("10⁻³", Superscripts.raise("10^-3"))
        assertEquals("SO4²⁻", Superscripts.raise("SO4^2-"))
        assertEquals("no power here", Superscripts.raise("no power here"))
    }

    @Test
    fun everyDecayInTheDataHasASignInTheLegend() {
        assumeTrue(ChatFixture.available)
        for (element in ChatFixture.service.store.elements) {
            val series = IsotopeSeriesReducer.of(element) ?: continue
            val legend = DecayMark.present(series)
            assertEquals(legend.distinct().sorted(), legend)
            assertTrue(element.key, series.points.all { DecayMark.of(it.decayGroup) in legend })
        }
    }
}
