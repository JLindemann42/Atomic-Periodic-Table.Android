package com.jlindemann.science.widgets

import com.jlindemann.science.ElementOfTheDayWidget.Shape
import com.jlindemann.science.ElementQuickNavWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetSizeTest {

    @Test
    fun `lines fill the height that is left and never fall to none`() {
        assertEquals(5, WidgetSize(200, 200).linesOf(16f, chromeDp = 60, chromeSp = 30, fontScale = 1f))
        assertEquals(1, WidgetSize(200, 40).linesOf(16f, chromeDp = 60, chromeSp = 30, fontScale = 1f))
    }

    @Test
    fun `larger text gets fewer lines`() {
        val size = WidgetSize(300, 260)
        assertTrue(size.linesOf(13f, 90, 30, fontScale = 2f) < size.linesOf(13f, 90, 30, fontScale = 1f) / 2 + 1)
    }

    @Test
    fun `element of the day has a layout for each shape`() {
        assertEquals(Shape.COMPACT, Shape.of(WidgetSize(150, 60)))
        assertEquals(Shape.COMPACT, Shape.of(WidgetSize(330, 60)))
        assertEquals(Shape.SQUARE, Shape.of(WidgetSize(150, 150)))
        assertEquals(Shape.SQUARE, Shape.of(WidgetSize(180, 220)))
        assertEquals(Shape.WIDE, Shape.of(WidgetSize(330, 130)))
        assertEquals(Shape.LARGE, Shape.of(WidgetSize(240, 220)))
        assertEquals(Shape.COMPACT, Shape.of(WidgetSize(150, 130), fontScale = 1.5f))
    }

    @Test
    fun `shortcuts stand in a row when the widget is low, and lose their names when it is small`() {
        assertTrue(ElementQuickNavWidget.isRow(WidgetSize(330, 90)))
        assertFalse(ElementQuickNavWidget.isRow(WidgetSize(160, 160)))
        assertTrue(ElementQuickNavWidget.hasNames(WidgetSize(160, 160), fontScale = 1f))
        assertFalse(ElementQuickNavWidget.hasNames(WidgetSize(160, 110), fontScale = 1f))
        assertFalse(ElementQuickNavWidget.hasNames(WidgetSize(330, 50), fontScale = 1f))
    }
}
