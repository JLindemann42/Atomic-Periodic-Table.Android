package com.jlindemann.science.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WideScreenTest {

    @Test
    fun `the rail is for everything wider than a phone upright`() {
        assertFalse(WideScreen.usesRail(411))
        assertTrue(WideScreen.usesRail(640)) // a small phone on its side
        assertTrue(WideScreen.usesRail(673)) // a foldable, open
    }

    @Test
    fun `a list has as many columns as there is room for`() {
        assertEquals(1, WideScreen.columns(320))
        assertEquals(1, WideScreen.columns(673))
        assertEquals(2, WideScreen.columns(914))
        assertEquals(3, WideScreen.columns(1280))
        assertEquals(3, WideScreen.columns(2560))
    }

    @Test
    fun `a page is centred once the window is wider than it`() {
        assertEquals(0, WideScreen.pageSide(411))
        assertEquals(0, WideScreen.pageSide(840))
        assertEquals(220, WideScreen.pageSide(1280))
    }

    @Test
    fun `the table fits a tablet on its side and keeps its size where that would be too small`() {
        assertEquals(1f, WideScreen.tableScale(411))
        assertEquals(1f, WideScreen.tableScale(834))
        assertEquals(1200f / 1772, WideScreen.tableScale(1200))
        assertEquals(1f, WideScreen.tableScale(2000))
    }
}
