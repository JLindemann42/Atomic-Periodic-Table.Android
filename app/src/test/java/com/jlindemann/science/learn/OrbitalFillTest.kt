package com.jlindemann.science.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbitalFillTest {

    @Test
    fun `oxygen pairs one 2p orbital and leaves two unpaired`() {
        assertEquals(
            listOf(Subshell("1s", listOf(2)), Subshell("2s", listOf(2)), Subshell("2p", listOf(2, 1, 1))),
            OrbitalFill.parse("1s2 2s2 2p4")
        )
    }

    @Test
    fun `a half-filled subshell has one electron in every orbital`() {
        assertEquals(listOf(1, 1, 1, 1, 1), OrbitalFill.parse("3d5").single().boxes)
    }

    @Test
    fun `a partly filled subshell leaves the last orbitals empty`() {
        assertEquals(listOf(1, 1, 0), OrbitalFill.parse("2p2").single().boxes)
    }

    @Test
    fun `an impossible subshell is left out`() {
        assertTrue(OrbitalFill.parse("2p7").isEmpty())
    }

    @Test
    fun `electrons arrive singly in every orbital before any pairs`() {
        assertEquals(
            listOf(0 to 1, 1 to 1, 2 to 1, 0 to 2),
            OrbitalFill.parse("2p4").single().fillOrder()
        )
    }

    @Test
    fun `an empty orbital never receives an electron`() {
        assertEquals(listOf(0 to 1, 1 to 1), OrbitalFill.parse("2p2").single().fillOrder())
    }

    @Test
    fun `a full subshell takes one step per electron and ends with every orbital paired`() {
        val steps = OrbitalFill.parse("3d10").single().fillOrder()
        assertEquals(10, steps.size)
        assertEquals(List(5) { it to 2 }, steps.takeLast(5))
    }

    @Test
    fun `format writes the electron counts as superscripts`() {
        assertEquals("1s² 2s² 3d¹⁰", OrbitalFill.format("1s2 2s2 3d10"))
    }
}
