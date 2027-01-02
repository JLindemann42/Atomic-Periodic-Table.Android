package com.jlindemann.science.ai.data

import com.jlindemann.science.ai.cards.Superscripts

/**
 * Chemical formulas as they are printed: counts lowered (H₂SO₄), charges raised (SO₄²⁻). The same
 * rules as the web's `formula.js`, Windows' `FormulaText` and iOS' `ElementFormat`, with the same
 * cases in each one's tests.
 *
 * Only for what is shown: what is typed, saved, synced or copied stays plain.
 */
object FormulaText {

    /** A count after a symbol or a bracket; the number in front of a compound stays full size. */
    val COUNT = Regex("""(?<=[A-Za-z)\]])[0-9]+""")

    private const val ELEMENT =
        "(?:A[cglmrstu]|B[aehikr]?|C[adeflmnorsu]?|D[bsy]|E[rsu]|F[elmr]?|G[ade]|H[efgos]?|I[nr]?|Kr?|" +
            "L[airuv]|M[cdgnot]|N[abdehiop]?|O[gs]?|P[abdmortu]?|R[abefghnu]|S[bcegimnr]?|T[abcehilms]|" +
            "U|V|W|Xe|Yb?|Z[nr])"
    private const val UNIT = "$ELEMENT[0-9]{0,2}"
    private const val INNER = """[(\[](?:$UNIT)+[)\]][0-9]{0,2}"""
    private const val GROUP = """[(\[](?:$UNIT|$INNER)+[)\]][0-9]{0,2}"""

    /** Two digits before a sign are a count and a charge run together, "SO42-": which is which is not known here. */
    private const val COMPOUND = """(?:$UNIT|$GROUP){2,}(?:(?<![0-9]{2})|(?![+\-−]))"""

    /**
     * One element with a number is as often a nuclide or a code ("U235", "B12"), so only the
     * molecules; and not the electron shells "M18 N2".
     */
    private const val MOLECULE = """(?<![K-Q][0-9]{1,2} )(?:[HNOF]2|O3|Cl2|Br2|I2|P4|S8)(?![+\-−])"""

    private val FORMULA = Regex(
        """(?<![A-Za-z0-9_./#\\@=&?%`-])[0-9]{0,3}(?:$COMPOUND|$MOLECULE)(?![A-Za-z0-9_`]|\.[0-9])"""
    )

    /**
     * A formula or an equation: "Fe2(SO4)3" as "Fe₂(SO₄)₃", "SO4^2-" as "SO₄²⁻". The charges go
     * first, as their digits are then no longer counts.
     */
    fun format(formula: String): String = lower(Superscripts.raise(formula))

    /** The formulas in running text: "H2SO4 weighs 98.08 g" as "H₂SO₄ weighs 98.08 g". The rest is left as it is. */
    fun inText(text: String): String = FORMULA.replace(Superscripts.raise(text)) { lower(it.value) }

    private fun lower(text: String): String =
        COUNT.replace(text) { count -> count.value.map { '₀' + (it - '0') }.joinToString("") }
}
