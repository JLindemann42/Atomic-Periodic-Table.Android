package com.jlindemann.science.learn

/**
 * Turns a written electron configuration into the boxes of an orbital diagram.
 *
 * @property label the subshell, such as `2p`
 * @property boxes the electrons in each of its orbitals, filled singly before pairing (Hund's rule)
 */
data class Subshell(val label: String, val boxes: List<Int>) {

    /**
     * The electrons of this subshell arriving one at a time: one in each orbital, and only then a
     * second in each that gets one. Each step is the orbital reached and how many it then holds.
     */
    fun fillOrder(): List<Pair<Int, Int>> = (1..2).flatMap { electrons ->
        boxes.indices.filter { boxes[it] >= electrons }.map { it to electrons }
    }
}

object OrbitalFill {

    private val ORBITALS = mapOf('s' to 1, 'p' to 3, 'd' to 5, 'f' to 7)
    private val TERM = Regex("(\\d+)([spdf])(\\d+)")
    private const val SUPERSCRIPTS = "⁰¹²³⁴⁵⁶⁷⁸⁹"

    /** `1s2 2s2 2p4` as its subshells. A term that is not a possible subshell is left out. */
    fun parse(config: String): List<Subshell> = TERM.findAll(config).mapNotNull { match ->
        val (shell, letter, count) = match.destructured
        val orbitals = ORBITALS.getValue(letter[0])
        val electrons = count.toInt()
        if (electrons > orbitals * 2) return@mapNotNull null
        val boxes = List(orbitals) { box ->
            (if (box < electrons) 1 else 0) + (if (box < electrons - orbitals) 1 else 0)
        }
        Subshell("$shell$letter", boxes)
    }.toList()

    /** `1s2 2s2 2p4` as it is written in text, `1s² 2s² 2p⁴`. */
    fun format(config: String): String = TERM.replace(config) { match ->
        val (shell, letter, count) = match.destructured
        shell + letter + count.map { SUPERSCRIPTS[it - '0'] }.joinToString("")
    }
}
