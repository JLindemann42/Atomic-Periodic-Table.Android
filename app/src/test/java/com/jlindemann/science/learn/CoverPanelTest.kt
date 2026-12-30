package com.jlindemann.science.learn

import org.junit.Assert.assertEquals
import org.junit.Test

/** The illustration a guide's header cuts out of the guide's cover. The same cases as the Windows app's CoverPanelTest. */
class CoverPanelTest {

    /** A tinted cover with filled rectangles on it, each its left, top, right, bottom and shade of grey. */
    private fun cover(vararg parts: List<Int>): IntArray {
        val pixels = IntArray(WIDTH * HEIGHT) { grey(210) }
        for ((left, top, right, bottom, shade) in parts) {
            for (y in top until bottom) pixels.fill(grey(shade), y * WIDTH + left, y * WIDTH + right)
        }
        return pixels
    }

    private fun grey(shade: Int): Int = (0xFF shl 24) or (shade shl 16) or (shade shl 8) or shade

    @Test
    fun `the panel is found where it is, with a drawing on it and white elsewhere on the cover`() {
        val cover = cover(listOf(330, 171, 767, 429, 255), listOf(400, 200, 700, 400, 90), listOf(60, 500, 200, 540, 255))
        assertEquals(CoverPanel.Box(330, 171, 437, 258), CoverPanel.find(cover, WIDTH, HEIGHT))
    }

    @Test
    fun `a cover without a panel where one belongs is cut at the usual place`() {
        val usual = CoverPanel.usual(WIDTH, HEIGHT)
        assertEquals(usual, CoverPanel.find(cover(), WIDTH, HEIGHT))
        assertEquals(usual, CoverPanel.find(cover(listOf(0, 0, WIDTH, HEIGHT, 255)), WIDTH, HEIGHT))
        assertEquals(usual, CoverPanel.find(cover(listOf(20, 186, 380, 400, 255)), WIDTH, HEIGHT))
    }

    private companion object {
        const val WIDTH = 800
        const val HEIGHT = 600
    }
}
