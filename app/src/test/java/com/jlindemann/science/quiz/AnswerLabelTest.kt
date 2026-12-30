package com.jlindemann.science.quiz

import org.junit.Assert.assertEquals
import org.junit.Test

class AnswerLabelTest {

    @Test
    fun `negative numbers keep their minus sign`() {
        assertEquals("-38.83 (°C)", normalizeLabel("-38.83 (°C)"))
        assertEquals("Br2: -7.2 (°C)", normalizeLabel("Br2: -7.2 (°C)"))
    }

    @Test
    fun `ranges keep their hyphen`() {
        assertEquals("160-350 (MPa)", normalizeLabel("160-350 (MPa)"))
        assertEquals("1961-1971", normalizeLabel("1961-1971"))
    }

    @Test
    fun `spellings of the same group become one`() {
        assertEquals("Post Transition Metal", normalizeLabel("Post-transition Metals"))
        assertEquals("Post Transition Metal", normalizeLabel("Post-Transition Metal"))
    }

    @Test
    fun `a missing value becomes empty`() {
        assertEquals("", normalizeLabel("---"))
    }
}
