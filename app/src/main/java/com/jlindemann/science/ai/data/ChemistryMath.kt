package com.jlindemann.science.ai.data

/** One element's share of a compound's mass. */
data class CompositionPart(val symbol: String, val count: Int, val massContribution: Double, val percent: Double)

/** A parsed chemical formula with its molar mass and per-element breakdown. */
data class FormulaResult(
    val formula: String,
    val molarMass: Double,
    val parts: List<CompositionPart>
)

/**
 * Chemistry the element data implies but does not store: formula masses, neutron counts and
 * mole conversions.
 *
 * These were questions the agent could not answer at all — "the molar mass of H2SO4" retrieved
 * the dictionary definition of molar mass rather than computing a number, and "2 moles of carbon
 * into atoms" was answered as an element comparison.
 */
object ChemistryMath {

    /** Avogadro's number, particles per mole. */
    const val AVOGADRO = 6.02214076e23

    /**
     * A quantity in moles, in every spelling the twelve shipped languages use.
     *
     * Shared by the planner and the executor because they both have to read it and they must agree:
     * when only the planner knew the Italian "2 moli" and the Chinese "2摩尔", the query was planned
     * as a mole conversion and then executed to nothing, which the user sees as a shrug.
     *
     * The Han and Indic forms carry no word boundary after them, because those scripts write none.
     */
    val MOLE_QUANTITY = Regex("""([\d.]+)\s*(?:mol(?:e|es|i|s)?\b|मोल|مول|摩尔)""")

    /** `H2SO4`, `Fe2(SO4)3`, `CuSO4·5H2O` — element symbol, optional count, optional groups. */
    private val TOKEN = Regex("""([A-Z][a-z]?)(\d*)|\(|\)(\d*)|·(\d*)""")

    /** Subscript digits users paste from formatted text, e.g. H₂SO₄. */
    private const val SUBSCRIPTS = "₀₁₂₃₄₅₆₇₈₉"

    /**
     * Parse a formula and compute its molar mass from the element table.
     *
     * @param atomicMassOf supplies the atomic mass for a symbol, or null when unknown
     * @return the result, or null when the formula is unparseable or names an unknown element
     */
    fun parseFormula(raw: String, atomicMassOf: (String) -> Double?): FormulaResult? {
        val formula = normalise(raw)
        strictParse(formula, atomicMassOf)?.let { return it }

        // Users type formulas in lower case far more often than not — "h2so4" rather than
        // "H2SO4" — so recover the capitalisation before giving up. Only for candidates that
        // contain a digit, though: element symbols tile ordinary words alarmingly well, and
        // without this guard "percentage" parses as P-Er-Ce-N-Ta-Ge and weighs 605.93 g/mol.
        if (formula.none { it.isDigit() }) return null
        return recapitalise(formula, atomicMassOf)?.let { strictParse(it, atomicMassOf) }
    }

    /**
     * Restore standard capitalisation of a case-insensitive formula.
     *
     * Walks left to right taking the longest symbol that the caller recognises, so "h2so4"
     * resolves H, S, O rather than stalling on "Hs" or "So".
     */
    private fun recapitalise(formula: String, atomicMassOf: (String) -> Double?): String? {
        if (formula.isEmpty()) return null
        val out = StringBuilder(formula.length)
        var i = 0
        while (i < formula.length) {
            val c = formula[i]
            when {
                c.isDigit() || c == '(' || c == ')' || c == '·' -> { out.append(c); i++ }
                c.isLetter() -> {
                    val two = if (i + 1 < formula.length && formula[i + 1].isLetter()) {
                        formula.substring(i, i + 2).lowercase()
                            .replaceFirstChar { it.uppercase() }
                    } else null
                    val one = c.uppercase()
                    when {
                        two != null && atomicMassOf(two) != null -> { out.append(two); i += 2 }
                        atomicMassOf(one) != null -> { out.append(one); i++ }
                        else -> return null
                    }
                }
                else -> return null
            }
        }
        return out.toString()
    }

    /**
     * Element symbol to atom count, without needing atomic masses.
     *
     * Split out of [parseFormula] because the balancer wants the counts and nothing else. Routing
     * it through the mass path instead would make one element missing an atomic mass fatal to a
     * perfectly balanceable equation — the counts are all the stoichiometry needs, and whether the
     * app happens to know what a nuclide weighs is beside the point.
     *
     * @param isKnownSymbol decides which symbols exist, so this file keeps no dependency on the
     *   element table. Pass `{ store.bySymbol(it) != null }`.
     * @return counts in first-seen order, or null when the string is not a formula
     */
    fun elementCounts(raw: String, isKnownSymbol: (String) -> Boolean): Map<String, Int>? {
        val formula = normalise(stripStateAnnotation(raw))
        countAtomsWithHydrates(formula)?.let { counts ->
            if (counts.keys.all(isKnownSymbol)) return counts
        }
        // Same digit gate as parseFormula: without it "percentage" parses as P-Er-Ce-N-Ta-Ge.
        if (formula.none { it.isDigit() }) return null
        val fixed = recapitalise(formula) { symbol -> if (isKnownSymbol(symbol)) 1.0 else null }
            ?: return null
        return countAtomsWithHydrates(fixed)?.takeIf { counts -> counts.keys.all(isKnownSymbol) }
    }

    /**
     * Split a formula on the hydrate separator and apply each segment's leading multiplier.
     *
     * The separator used to be deleted before parsing, which turned `CuSO4·5H2O` into `CuSO45H2O`:
     * the sulfate's `O4` and the hydrate's `5` fused into a single `O45`, so copper(II) sulfate
     * pentahydrate came back with 46 oxygens instead of 9 and about six times its real molar mass.
     * Windows fixed this first; see its porting notes, D9.
     */
    private fun countAtomsWithHydrates(formula: String): LinkedHashMap<String, Int>? =
        // More atoms than an Int holds is not a formula anybody means, and a count that has wrapped
        // round is a wrong answer that looks like a right one.
        try { countSegments(formula) } catch (_: ArithmeticException) { null }

    private fun countSegments(formula: String): LinkedHashMap<String, Int>? {
        if ('·' !in formula) return countAtoms(formula)

        val total = LinkedHashMap<String, Int>()
        for (segment in formula.split('·')) {
            if (segment.isEmpty()) return null
            // A leading integer multiplies the whole segment: the 5 in "5H2O".
            val (multiplier, consumed) = readNumber(segment, 0)
            val body = segment.substring(consumed)
            if (body.isEmpty()) return null
            val counts = countAtoms(body) ?: return null
            for ((symbol, n) in counts) total.merge(symbol, Math.multiplyExact(n, multiplier ?: 1), Math::addExact)
        }
        return total.takeIf { it.isNotEmpty() }
    }

    /**
     * Drop a phase annotation from a species token: `H2O(l)`, `NaCl (aq)`, `O2(g)`.
     *
     * Only the four state symbols, matched whole — `(OH)` and `(SO4)` are structure, not state,
     * and stripping those would change what the formula means.
     */
    fun stripStateAnnotation(raw: String): String =
        STATE_ANNOTATION.replace(raw.trim(), "").trim()

    private val STATE_ANNOTATION = Regex("""\s*\((?:s|l|g|aq)\)\s*$""", RegexOption.IGNORE_CASE)

    /**
     * Walk a normalised formula, resolving groups and multipliers.
     *
     * @return counts in first-seen order, or null when the string does not parse. Symbols are not
     *   validated here; the callers differ on what they accept.
     */
    private fun countAtoms(formula: String): LinkedHashMap<String, Int>? {
        // A formula may open with a group: (NH4)2SO4, [Co(NH3)6]Cl3.
        if (formula.isEmpty() || !(formula.first().isUpperCase() || formula.first() == '(')) return null

        val counts = LinkedHashMap<String, Int>()
        // Multipliers for the enclosing groups, innermost last.
        val stack = ArrayDeque<LinkedHashMap<String, Int>>()
        var current = counts
        var index = 0
        var sawElement = false

        while (index < formula.length) {
            val c = formula[index]
            when {
                c == '(' -> {
                    stack.addLast(current)
                    current = LinkedHashMap()
                    index++
                }
                c == ')' -> {
                    if (stack.isEmpty()) return null
                    index++
                    val multiplier = readNumber(formula, index).also { index += it.second }.first ?: 1
                    val parent = stack.removeLast()
                    for ((symbol, n) in current) parent.merge(symbol, Math.multiplyExact(n, multiplier), Math::addExact)
                    current = parent
                }
                c.isUpperCase() -> {
                    var symbol = c.toString()
                    index++
                    if (index < formula.length && formula[index].isLowerCase()) {
                        symbol += formula[index]; index++
                    }
                    val count = readNumber(formula, index).also { index += it.second }.first ?: 1
                    current.merge(symbol, count, Math::addExact)
                    sawElement = true
                }
                else -> return null
            }
        }
        if (!sawElement || stack.isNotEmpty()) return null
        return counts
    }

    private fun strictParse(formula: String, atomicMassOf: (String) -> Double?): FormulaResult? {
        val counts = countAtomsWithHydrates(formula) ?: return null

        var total = 0.0
        val masses = LinkedHashMap<String, Double>()
        for ((symbol, count) in counts) {
            val mass = atomicMassOf(symbol) ?: return null
            val contribution = mass * count
            masses[symbol] = contribution
            total += contribution
        }
        if (total <= 0.0) return null

        return FormulaResult(
            formula = formula,
            molarMass = total,
            parts = counts.map { (symbol, count) ->
                val contribution = masses.getValue(symbol)
                CompositionPart(symbol, count, contribution, contribution / total * 100.0)
            }
        )
    }

    /**
     * The molar mass calculator's input: compounds joined by "+", each with an optional leading
     * multiplier, e.g. `2H2O + CO2`. The same reading as the website and the Windows app.
     *
     * @return the elements merged across all compounds, largest share of the mass first, or null
     *   while something cannot be read - a bracket still open, or a symbol no element has. A total
     *   that quietly leaves part of the input out would be a wrong answer that looks like a right one.
     */
    fun compoundMass(input: String, atomicMassOf: (String) -> Double?): FormulaResult? {
        val counts = LinkedHashMap<String, Int>()
        for (piece in input.split('+')) {
            val text = piece.trim()
            if (text.isEmpty()) continue
            // Characters [normalise] would drop: "H2,O" is not water.
            if (text.any { !it.isLetterOrDigit() && !it.isWhitespace() && it !in FORMULA_MARKS && it !in SUBSCRIPTS }) return null
            try {
                val (multiplier, consumed) = readNumber(text, 0)
                val found = elementCounts(text.substring(consumed)) { atomicMassOf(it) != null } ?: return null
                for ((symbol, n) in found) counts.merge(symbol, Math.multiplyExact(n, multiplier ?: 1), Math::addExact)
            } catch (_: ArithmeticException) {
                return null
            }
        }
        val total = counts.entries.sumOf { (symbol, n) -> atomicMassOf(symbol)!! * n }
        if (total <= 0.0) return null
        val parts = counts.map { (symbol, n) ->
            val contribution = atomicMassOf(symbol)!! * n
            CompositionPart(symbol, n, contribution, contribution / total * 100.0)
        }
        return FormulaResult(input.trim(), total, parts.sortedByDescending { it.massContribution })
    }

    /** What a formula is written with besides letters and digits. */
    private const val FORMULA_MARKS = "()[]·•*"

    /** Neutrons in a specific nuclide: mass number minus proton count. */
    fun neutronsIn(massNumber: Int, atomicNumber: Int): Int? =
        (massNumber - atomicNumber).takeIf { it >= 0 }

    /** Particles in a given number of moles. */
    fun molesToParticles(moles: Double): Double = moles * AVOGADRO

    /** Moles represented by a given number of particles. */
    fun particlesToMoles(particles: Double): Double = particles / AVOGADRO

    /** Moles in a mass of a substance of known molar mass. */
    fun massToMoles(grams: Double, molarMass: Double): Double? =
        if (molarMass > 0) grams / molarMass else null

    /**
     * Weighted mean atomic mass from isotope masses and their fractional abundances.
     * Abundances may be given as percentages or fractions; both are normalised.
     */
    fun averageAtomicMass(massesAndAbundances: List<Pair<Double, Double>>): Double? {
        if (massesAndAbundances.isEmpty()) return null
        val totalWeight = massesAndAbundances.sumOf { it.second }
        if (totalWeight <= 0) return null
        return massesAndAbundances.sumOf { it.first * it.second } / totalWeight
    }

    /**
     * Uppercase-normalised formula with subscripts and spaces folded out. The hydrate separator is
     * kept as `·`; [countAtomsWithHydrates] says why deleting it corrupts the formula.
     */
    private fun normalise(raw: String): String = buildString {
        for (c in raw.trim()) {
            when {
                c in SUBSCRIPTS -> append(SUBSCRIPTS.indexOf(c))
                c == '·' || c == '•' || c == '*' -> append('·')
                // A complex's square brackets group just as round ones do.
                c == '[' -> append('(')
                c == ']' -> append(')')
                c.isLetterOrDigit() || c == '(' || c == ')' -> append(c)
            }
        }
    }

    /**
     * Reads digits at [from]; returns the value (null when absent) and how many chars consumed.
     *
     * @throws ArithmeticException for more than an Int holds, which must not be taken for "no number"
     */
    private fun readNumber(text: String, from: Int): Pair<Int?, Int> {
        var i = from
        while (i < text.length && text[i].isDigit()) i++
        if (i == from) return null to 0
        val value = text.substring(from, i).toIntOrNull() ?: throw ArithmeticException("count too large")
        return value to (i - from)
    }
}
