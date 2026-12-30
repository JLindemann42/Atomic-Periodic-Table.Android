package com.jlindemann.science.ai.cards

/** Powers written with a caret, raised as the other apps raise them. */
object Superscripts {

    private const val PLAIN = "0123456789+-−"
    private const val RAISED = "⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁻"

    /** The sign after the digits is a charge, "Fe^2+"; one followed by a digit is a range or a minus. */
    private val POWER = Regex("""\^([+\-−]?[0-9]+(?:[+\-−](?![0-9]))?|[+\-−])""")

    /** "3d^10 4s^2" as "3d¹⁰ 4s²", "SO4^2-" as "SO4²⁻". */
    fun raise(text: String): String = POWER.replace(text) { match ->
        match.groupValues[1].map { RAISED[PLAIN.indexOf(it)] }.joinToString("")
    }
}
