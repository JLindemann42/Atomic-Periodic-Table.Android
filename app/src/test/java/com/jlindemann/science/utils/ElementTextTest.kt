package com.jlindemann.science.utils

import com.jlindemann.science.ai.data.TestAssets
import org.junit.Assert.assertEquals
import org.junit.Test

class ElementTextTest {

    @Test
    fun aMissingValueIsNeverTheWordNull() {
        assertEquals("---", ElementText.of(null))
        assertEquals("---", ElementText.of("null"))
        // As JSONObject.NULL, which is an object whose text is "null".
        assertEquals("---", ElementText.of(object { override fun toString() = "null" }))
        assertEquals("", ElementText.of("null", absent = ""))
    }

    @Test
    fun aValueIsLeftAsItIs() {
        assertEquals("Body-centered cubic (bcc)", ElementText.of("Body-centered cubic (bcc)"))
        assertEquals("112", ElementText.of(112))
        assertEquals("", ElementText.of(""))
    }

    @Test
    fun aYearIsShownOnlyWithItsValue() {
        assertEquals("China (2025)", ElementText.withYear("China", "2025"))
        assertEquals("China", ElementText.withYear("China", "---"))
        assertEquals("---", ElementText.withYear("---", "---"))
        assertEquals("---", ElementText.withYear("---", "2025"))
    }
}
