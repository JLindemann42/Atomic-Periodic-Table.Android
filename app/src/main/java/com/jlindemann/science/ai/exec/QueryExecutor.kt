package com.jlindemann.science.ai.exec

import com.jlindemann.science.ai.core.Aggregation
import com.jlindemann.science.ai.core.Citation
import com.jlindemann.science.ai.core.EntityRef
import com.jlindemann.science.ai.core.ExecutionResult
import com.jlindemann.science.ai.core.Filter
import com.jlindemann.science.ai.core.Intent
import com.jlindemann.science.ai.core.QueryPlan
import com.jlindemann.science.ai.core.StringProvider
import com.jlindemann.science.ai.core.ValuedElement
import com.jlindemann.science.ai.data.DatasetIndex
import com.jlindemann.science.ai.data.ElementRecord
import com.jlindemann.science.ai.data.FieldRegistry
import com.jlindemann.science.ai.data.KnowledgeStore
import com.jlindemann.science.ai.data.LocalizedView
import com.jlindemann.science.ai.data.Quantity
import com.jlindemann.science.ai.data.UnitConverter
import com.jlindemann.science.ai.nlu.QuantityScanner

/**
 * Runs a [QueryPlan] against the index.
 *
 * Two rules run through everything here:
 *
 *  - **Absent data is reported, never guessed.** An element with no value for the requested field
 *    yields [ExecutionResult.NoData] carrying the field's coverage, so the answer can say how
 *    sparse the data is instead of printing a sentinel or drifting to another topic.
 *  - **Aggregates always disclose what they missed.** A mean over the halogens states how many
 *    of them actually had a value, rather than quietly averaging whatever was present.
 */
class QueryExecutor(
    private val store: KnowledgeStore,
    private val datasets: DatasetIndex,
    private val localized: LocalizedView?,
    private val strings: StringProvider,
    /**
     * What the user may be told. Defaulted to full access so existing callers and tests are
     * unaffected; the app supplies the real entitlements.
     */
    private val entitlements: com.jlindemann.science.ai.core.Entitlements =
        com.jlindemann.science.ai.core.Entitlements.FULL,
    /** The reviewed explanations for this language (roadmap 2.4). */
    private val explanations: com.jlindemann.science.ai.data.Explanations =
        com.jlindemann.science.ai.data.Explanations.EMPTY
) {

    /**
     * Refuse a plan whose answer is behind a paywall, before any value is read.
     *
     * Enforced here rather than in the composer because a gated field leaks in more shapes than a
     * sentence: "which element has the highest Young's modulus" is a ranking over the whole gated
     * column, and an average over it is the column summarised. Returning [ExecutionResult.Locked]
     * from one place covers every intent at once.
     *
     * A category lookup is the deliberate exception — see [category], which drops the gated fields
     * and answers with the free ones rather than locking the whole family.
     */
    private fun gate(plan: QueryPlan): ExecutionResult? {
        if (plan.intent == Intent.CATEGORY_LOOKUP) return null
        val fields = plan.fieldIds + listOfNotNull(plan.sortField)
        val tier = entitlements.blockingTier(fields) ?: return null
        return ExecutionResult.Locked(
            tier = tier,
            fieldIds = fields.filterNot { entitlements.allowsField(it) }.distinct(),
            element = plan.elementKeys.firstOrNull()?.let { store.element(it) }
        )
    }

    fun execute(plan: QueryPlan): ExecutionResult? = gate(plan) ?: when (plan.intent) {
        Intent.PROPERTY_LOOKUP -> property(plan)
        Intent.CATEGORY_LOOKUP -> category(plan)
        Intent.ISOTOPES -> isotopes(plan)
        Intent.SAFETY ->
            if (!entitlements.allows(com.jlindemann.science.ai.data.Tier.PRO)) {
                // The hazard ratings are behind PRO on the element screen; reading them aloud here
                // would be the same data by another route.
                ExecutionResult.Locked(
                    tier = com.jlindemann.science.ai.data.Tier.PRO,
                    fieldIds = listOf("nfpa_health", "nfpa_flammability", "nfpa_instability"),
                    element = plan.elementKeys.firstOrNull()?.let { store.element(it) }
                )
            } else safety(plan)
        Intent.EMISSION_SPECTRUM -> emissionSpectrum(plan)
        Intent.FORMULA_MASS ->
            if (!entitlements.allows(com.jlindemann.science.ai.data.Tier.PRO_PLUS)) {
                ExecutionResult.Locked(
                    tier = com.jlindemann.science.ai.data.Tier.PRO_PLUS,
                    fieldIds = emptyList(),
                    element = null
                )
            } else formulaMass(plan)
        Intent.NUCLIDE_COUNT -> nuclide(plan)
        Intent.ISOTOPE_COMPARISON -> isotopeComparison(plan)
        Intent.COMPARATIVE -> comparative(plan)
        Intent.NEIGHBOUR -> neighbour(plan)
        Intent.MOLE_CONVERSION -> moleConversion(plan)
        // Free, and deliberately so: unit conversion is already free in the engine as a target unit
        // on any property lookup, and free in `UnitConversionActivity`. Gating it here would take
        // away something the app already gives.
        Intent.UNIT_CONVERT -> unitConvert(plan)
        // Balancing is compound analysis, which the chat already gates at PRO+ for molar mass.
        // Shipping one free beside the other locked would make the paywall look arbitrary.
        Intent.BALANCE_EQUATION ->
            if (!entitlements.allows(com.jlindemann.science.ai.data.Tier.PRO_PLUS)) {
                ExecutionResult.Locked(
                    tier = com.jlindemann.science.ai.data.Tier.PRO_PLUS,
                    fieldIds = emptyList(),
                    element = null
                )
            } else balanceEquation(plan)
        // Same gate, same reasoning: every branch but a bare dilution needs a compound molar mass.
        // A split gate would be more generous and would produce the confusing experience of one
        // solution question answering and the next one locking.
        Intent.SOLUTION_CALC ->
            if (!entitlements.allows(com.jlindemann.science.ai.data.Tier.PRO_PLUS)) {
                ExecutionResult.Locked(
                    tier = com.jlindemann.science.ai.data.Tier.PRO_PLUS,
                    fieldIds = emptyList(),
                    element = null
                )
            } else solutionCalc(plan)
        // Free: the isotope intent is ungated, the Table of Nuclides screen is free, and every
        // input here is data the user can already read. Gating arithmetic over free data would be
        // a new paywall rather than a mirror of an existing one.
        Intent.DECAY_CALC -> decay(plan)
        // PRO+, as the other calculators are (roadmap 2.8).
        Intent.GAS_LAW, Intent.PH_CALC, Intent.ION_CONFIG, Intent.EMPIRICAL_FORMULA, Intent.STOICHIOMETRY ->
            // How many electrons an ion has is its charge read off, not the configuration worked out.
            if (plan.intent == Intent.ION_CONFIG && plan.literal?.endsWith(":electrons") == true) ionElectrons(plan)
            else if (!entitlements.allows(com.jlindemann.science.ai.data.Tier.PRO_PLUS)) {
                ExecutionResult.Locked(tier = com.jlindemann.science.ai.data.Tier.PRO_PLUS, fieldIds = emptyList(), element = null)
            } else when (plan.intent) {
                Intent.GAS_LAW -> gasLaw(plan)
                Intent.PH_CALC -> ph(plan)
                Intent.EMPIRICAL_FORMULA -> empirical(plan)
                Intent.STOICHIOMETRY -> stoichiometry(plan)
                else -> ionConfig(plan)
            }
        Intent.COMPARISON -> comparison(plan)
        Intent.SUPERLATIVE, Intent.FILTER_LIST -> elementList(plan)
        Intent.AGGREGATE -> aggregate(plan)
        Intent.DATASET_LOOKUP -> dataset(plan)
        Intent.TREND -> trend(plan)
        Intent.EXPLANATION -> explanation(plan)
        Intent.UNKNOWN -> null
    }

    // ---- Property ----------------------------------------------------------------------

    private fun property(plan: QueryPlan): ExecutionResult? {
        val element = plan.elementKeys.firstOrNull()?.let { store.element(it) } ?: return null
        val fieldId = plan.primaryField ?: return null
        val spec = FieldRegistry.byId[fieldId] ?: return null

        // Banked fields such as ionization energy address a specific slot.
        val slotted = plan.fieldOrdinal?.let { "$fieldId#$it" }
        val value = slotted?.let { element.values[it] } ?: element.value(fieldId)

        if (value.isMissing) {
            return ExecutionResult.NoData(fieldId, element, store.coverageOf(fieldId))
        }

        val quantity = value.asQuantity()?.let { q ->
            plan.targetUnit?.let { store.quantityIn(element, fieldId, it) ?: convert(q, it) } ?: q
        }
        val ranking = quantity?.let { rankOf(element, fieldId, it) }
        return ExecutionResult.Property(
            element = element,
            fieldId = fieldId,
            quantity = quantity,
            display = render(value, quantity, plan.targetUnit, element, fieldId),
            citations = listOf(citation(spec.id, element)),
            rank = ranking?.first,
            rankedOutOf = ranking?.second ?: 0
        )
    }

    /**
     * Where an element sits among all elements that have a value for a field, 1 being highest.
     *
     * A bare figure carries little meaning on its own — 19.3 g/cm³ says nothing unless you
     * already know the range. Only computed for numeric fields where ordering is meaningful:
     * ranking atomic numbers or CAS registry numbers would be noise.
     */
    private fun rankOf(
        element: ElementRecord,
        fieldId: String,
        quantity: com.jlindemann.science.ai.data.Quantity
    ): Pair<Int, Int>? {
        val spec = FieldRegistry.byId[fieldId] ?: return null
        if (spec.kind != com.jlindemann.science.ai.data.FieldKind.NUMERIC) return null
        if (fieldId in UNRANKABLE_FIELDS) return null
        val values = store.elements.mapNotNull { it.quantity(fieldId)?.mid }
        if (values.size < MIN_FOR_RANK) return null
        val rank = values.count { it > quantity.mid } + 1
        return rank to values.size
    }

    // ---- Category ----------------------------------------------------------------------

    /**
     * Every populated field of one family, for one element.
     *
     * Reuses the comparison result shape with a single element, so the composer renders it as a
     * labelled list without needing a separate branch.
     */
    private fun category(plan: QueryPlan): ExecutionResult? {
        val element = plan.elementKeys.firstOrNull()?.let { store.element(it) } ?: return null
        val values = LinkedHashMap<String, List<ValuedElement>>()
        var withheld = 0
        for (fieldId in plan.fieldIds) {
            // A family is answered with whatever the user is entitled to rather than locked whole:
            // "the mechanical properties of gold" holds both free and PRO fields, and withholding
            // the free ones because a gated one shares the family would be gating more than the app
            // does. The count is carried so the answer can say something was held back.
            if (!entitlements.allowsField(fieldId)) { withheld++; continue }
            val value = element.value(fieldId)
            if (value.isMissing) continue
            val quantity = store.quantityIn(element, fieldId, plan.targetUnit)
            values[fieldId] = listOf(
                ValuedElement(element, quantity, render(value, quantity, plan.targetUnit, element, fieldId))
            )
        }
        if (values.isEmpty()) {
            // Everything in this family was gated, so there is nothing free left to say.
            val tier = entitlements.blockingTier(plan.fieldIds)
            if (withheld > 0 && tier != null) {
                return ExecutionResult.Locked(tier, plan.fieldIds.filterNot { entitlements.allowsField(it) }, element)
            }
            return ExecutionResult.Empty(describeFilters(plan))
        }
        return ExecutionResult.Comparison(
            elements = listOf(element),
            fieldIds = values.keys.toList(),
            values = values,
            citations = listOf(citation(values.keys.first(), element))
        )
    }

    // ---- Comparatives and neighbours --------------------------------------------------------

    private fun comparative(plan: QueryPlan): ExecutionResult? {
        val elements = plan.elementKeys.mapNotNull { store.element(it) }
        if (elements.size < 2) return null
        val fieldId = plan.primaryField ?: return null
        val first = store.quantityIn(elements[0], fieldId, plan.targetUnit)
            ?: return ExecutionResult.NoData(fieldId, elements[0], store.coverageOf(fieldId))
        val second = store.quantityIn(elements[1], fieldId, plan.targetUnit)
            ?: return ExecutionResult.NoData(fieldId, elements[1], store.coverageOf(fieldId))

        // The subject of the question is the element named first; "is gold denser than lead"
        // holds when gold is on the winning side of the comparison the adjective describes.
        val firstWins = if (plan.sortDescending) first.mid > second.mid else first.mid < second.mid
        val winner = if (firstWins) elements[0] else elements[1]
        val loser = if (firstWins) elements[1] else elements[0]
        val winnerValue = if (firstWins) first else second
        val loserValue = if (firstWins) second else first

        return ExecutionResult.Comparative(
            winner = winner,
            loser = loser,
            fieldId = fieldId,
            winnerValue = winnerValue,
            loserValue = loserValue,
            claimHolds = if (plan.limit == 1) firstWins else null,
            ratio = if (plan.limit == 3 && loserValue.mid != 0.0) {
                winnerValue.mid / loserValue.mid
            } else null,
            citations = elements.map { citation(fieldId, it) }
        )
    }

    private fun neighbour(plan: QueryPlan): ExecutionResult? {
        val keys = plan.elementKeys
        if (keys.size < 2) return null
        val from = store.element(keys[0]) ?: return null
        val to = store.element(keys[1]) ?: return null
        return ExecutionResult.Neighbour(from, to, plan.limit > 0, listOf(citation("atomic_number", to)))
    }

    // ---- Calculations ---------------------------------------------------------------------

    private fun formulaMass(plan: QueryPlan): ExecutionResult? {
        val result = com.jlindemann.science.ai.data.ChemistryMath
            .parseFormula(plan.rawQuery) { symbol -> store.bySymbol(symbol)?.quantity("atomic_mass")?.value }
            ?: return null
        return ExecutionResult.Formula(
            result = result,
            wantsComposition = "composition" in plan.fieldIds,
            citations = result.parts.mapNotNull { part ->
                store.bySymbol(part.symbol)?.let { citation("atomic_mass", it) }
            }.take(3),
            focus = (plan.entities.firstOrNull() as? EntityRef.Element)?.let { store.element(it.key)?.symbol }
                ?.takeIf { symbol -> result.parts.any { it.symbol == symbol } }
        )
    }

    /**
     * Convert a number the user wrote into the unit they asked for.
     *
     * The query is re-scanned here rather than carried on the plan, the same way the mole branch
     * re-reads its own quantity — and for the same reason the scanner is shared: two readings of
     * "250 mL" that can disagree eventually will.
     */
    private fun unitConvert(plan: QueryPlan): ExecutionResult? {
        val source = QuantityScanner.scan(plan.rawQuery).firstOrNull() ?: return null
        val target = plan.targetUnit ?: return null
        val converted = UnitConverter.convertAcrossBridges(source.value, source.unit, target)
            ?: return null
        return ExecutionResult.UnitConversion(
            value = source.value,
            fromUnit = source.unit,
            converted = converted,
            toUnit = target,
            bridged = UnitConverter.isBridged(source.unit, target),
            citations = emptyList()
        )
    }

    /**
     * Balance an equation, or say why it cannot be balanced.
     *
     * A failure is returned as a result rather than as null. Declining here would drop the query
     * back to the legacy router, which answers it by mentioning that the app has a reaction
     * balancer — advice, where the user asked a question.
     */
    private fun balanceEquation(plan: QueryPlan): ExecutionResult {
        val balancer = com.jlindemann.science.ai.data.EquationBalancer

        /**
         * The chip under the answer.
         *
         * Named for the screen it actually opens: it used to read `balancer_title`, which is
         * "Chemical Reactions" — the older screen's title, and not where this chip goes.
         *
         * [equation] is what the solver read rather than what the user typed, so "balance this
         * reaction: Fe + O2 -> Fe2O3" opens the tool on the equation without the sentence around
         * it. Passing it at all is the point: the chip used to open an empty input box, asking the
         * user to retype the equation they had just been given the answer to.
         */
        fun citationsFor(equation: String?) = listOf(
            Citation(
                label = strings.get(com.jlindemann.science.R.string.balancer_tool_title),
                source = strings.get(com.jlindemann.science.R.string.balancer_tool_title),
                deepLink = com.jlindemann.science.ai.data.DeepLinkTarget.REACTION_BALANCER,
                args = equation
                    ?.let { mapOf(com.jlindemann.science.ai.compose.DeepLinkNavigator.ARG_EQUATION to it) }
                    .orEmpty(),
                fromTable = true
            )
        )

        fun failed(
            reason: com.jlindemann.science.ai.data.EquationBalancer.Reason,
            equation: String? = null,
            detail: String? = null
        ) = ExecutionResult.BalancedEquation(
            emptyList(), emptyList(), emptyList(), reason, citationsFor(equation), detail
        )

        val sides = when (
            val outcome = balancer.parse(plan.rawQuery) { store.bySymbol(it) != null }
        ) {
            is com.jlindemann.science.ai.data.EquationBalancer.ParseOutcome.Sides -> outcome
            // Read fine, just too long. Reporting this as a parse failure told the user their
            // equation was unreadable when the objection was its size.
            com.jlindemann.science.ai.data.EquationBalancer.ParseOutcome.TooManySpecies ->
                return failed(com.jlindemann.science.ai.data.EquationBalancer.Reason.TOO_LARGE)
            else ->
                return failed(com.jlindemann.science.ai.data.EquationBalancer.Reason.PARSE_FAILED)
        }

        val equation = sides.reactants.joinToString(" + ") { it.formula } +
            " -> " + sides.products.joinToString(" + ") { it.formula }

        return when (val result = balancer.balance(sides.reactants, sides.products)) {
            is com.jlindemann.science.ai.data.EquationBalancer.Result.Balanced ->
                ExecutionResult.BalancedEquation(
                    result.reactants, result.products, result.tally, null, citationsFor(equation)
                )
            is com.jlindemann.science.ai.data.EquationBalancer.Result.Failed ->
                failed(result.reason, equation, result.detail)
        }
    }

    /**
     * Work a solution problem: n = c·V, a mass from a concentration, or a dilution.
     *
     * The quantities are read back off the raw query in litres, moles and mol/L, so every branch
     * below is doing arithmetic in one system of units rather than remembering which input was
     * written in millilitres.
     */
    private fun solutionCalc(plan: QueryPlan): ExecutionResult? {
        val raw = plan.rawQuery
        val molarities = QuantityScanner.of(raw, com.jlindemann.science.ai.data.Dimension.MOLARITY)
            .mapNotNull { it.inUnit("M") }
        val volumes = QuantityScanner.of(raw, com.jlindemann.science.ai.data.Dimension.VOLUME)
            .mapNotNull { it.inUnit("L") }
        val amounts = QuantityScanner.of(raw, com.jlindemann.science.ai.data.Dimension.AMOUNT)
            .mapNotNull { it.inUnit("mol") }
        val grams = GRAMS.find(raw.lowercase())?.groupValues?.get(1)?.toDoubleOrNull()

        val compound = plan.literal
        val molarMass = compound?.let { formula ->
            com.jlindemann.science.ai.data.ChemistryMath.parseFormula(formula) { symbol ->
                store.bySymbol(symbol)?.quantity("atomic_mass")?.value
            }?.molarMass
        }
        val citations = compound?.let { formula ->
            com.jlindemann.science.ai.data.ChemistryMath.parseFormula(formula) { symbol ->
                store.bySymbol(symbol)?.quantity("atomic_mass")?.value
            }?.parts?.mapNotNull { part ->
                store.bySymbol(part.symbol)?.let { citation("atomic_mass", it) }
            }?.take(3)
        }.orEmpty()

        // Two concentrations is the shape of a dilution and of nothing else, so it is checked
        // before the single-solution branches rather than after.
        if (molarities.size >= 2) {
            val solved = com.jlindemann.science.ai.data.SolutionMath.dilution(
                c1 = molarities[0],
                v1 = volumes.getOrNull(0),
                c2 = molarities[1],
                v2 = volumes.getOrNull(1)
            ) ?: return null
            return ExecutionResult.SolutionCalc(
                kind = ExecutionResult.SolutionCalc.Kind.DILUTION,
                substance = compound, molarMass = molarMass,
                moles = null, molarity = null, litres = null, grams = null,
                dilution = solved, citations = citations
            )
        }

        val molesFromMass = if (grams != null && molarMass != null) {
            com.jlindemann.science.ai.data.SolutionMath.molesOf(grams, molarMass)
        } else null
        val moles = amounts.firstOrNull() ?: molesFromMass

        val completed = com.jlindemann.science.ai.data.SolutionMath.complete(
            moles = moles,
            molarity = molarities.firstOrNull(),
            litres = volumes.firstOrNull()
        ) ?: return null

        val mass = molarMass?.let {
            com.jlindemann.science.ai.data.SolutionMath.massOf(completed.first, it)
        }
        // What the question was missing is what it was asking for.
        val kind = when {
            grams == null && amounts.isEmpty() && molarMass != null ->
                ExecutionResult.SolutionCalc.Kind.MASS_NEEDED
            molarities.isEmpty() -> ExecutionResult.SolutionCalc.Kind.MOLARITY
            volumes.isEmpty() -> ExecutionResult.SolutionCalc.Kind.VOLUME
            else -> ExecutionResult.SolutionCalc.Kind.MOLES
        }

        return ExecutionResult.SolutionCalc(
            kind = kind,
            substance = compound,
            molarMass = molarMass,
            moles = completed.first,
            molarity = completed.second,
            litres = completed.third,
            grams = mass ?: grams,
            dilution = null,
            citations = citations
        )
    }

    /**
     * Decay arithmetic over a nuclide's half-life.
     *
     * The three ways this can have no number are kept apart. "Stable" is a positive statement —
     * nothing decays, so nothing is left to compute — while "not in the table" and "listed with an
     * unrecorded half-life" are two different gaps. Collapsing them into one "no data" would tell
     * a user the app knows nothing where in fact it knows the opposite.
     */
    private fun decay(plan: QueryPlan): ExecutionResult? {
        val element = plan.elementKeys.firstOrNull()?.let { store.element(it) } ?: return null
        val massNumber = plan.limit
        val citations = listOf(citation("common_neutrons", element))

        fun result(
            mode: ExecutionResult.Decay.Mode,
            halfLife: Double? = null,
            display: String = "",
            stable: Boolean = false,
            initial: Double? = null,
            final: Double? = null,
            amountUnit: String? = null,
            elapsed: Double? = null,
            elapsedUnit: String? = null,
            halfLivesElapsed: Double? = null,
            fraction: Double? = null
        ) = ExecutionResult.Decay(
            element, massNumber, halfLife, display, stable, mode,
            initial, final, amountUnit, elapsed, elapsedUnit, halfLivesElapsed, fraction, citations
        )

        // `nucleons` leads; `massNumber` is the same number when iso_A is present, and the rounded
        // atomic mass for the few slots without it.
        val isotope = element.isotopes.firstOrNull {
            it.nucleons == massNumber || it.massNumber == massNumber
        } ?: return result(ExecutionResult.Decay.Mode.NO_HALF_LIFE)

        if (isotope.stable) {
            return result(
                ExecutionResult.Decay.Mode.STABLE,
                display = isotope.halfLifeDisplay.orEmpty(),
                stable = true
            )
        }
        val halfLife = isotope.halfLifeSeconds
            ?: return result(
                ExecutionResult.Decay.Mode.NO_HALF_LIFE,
                display = isotope.halfLifeDisplay.orEmpty()
            )
        val display = isotope.halfLifeDisplay.orEmpty()

        val decayMath = com.jlindemann.science.ai.data.DecayMath
        val time = QuantityScanner.firstOf(plan.rawQuery, com.jlindemann.science.ai.data.Dimension.TIME)
        val masses = GRAMS.findAll(plan.rawQuery.lowercase())
            .mapNotNull { it.groupValues[1].toDoubleOrNull() }
            .toList()

        if (time != null) {
            val elapsedSeconds = time.inUnit("s") ?: return null
            val n = decayMath.halfLives(elapsedSeconds, halfLife) ?: return null
            val initial = masses.firstOrNull()
            return result(
                // With a starting amount the answer is how much is left; without one, all that
                // can honestly be said is how many half-lives went by and what fraction survives.
                if (initial != null) ExecutionResult.Decay.Mode.REMAINING
                else ExecutionResult.Decay.Mode.HALF_LIVES,
                halfLife = halfLife, display = display,
                initial = initial,
                final = initial?.let { decayMath.remaining(it, elapsedSeconds, halfLife) },
                amountUnit = if (initial != null) "g" else null,
                elapsed = elapsedSeconds,
                elapsedUnit = time.unit,
                halfLivesElapsed = n,
                fraction = decayMath.fractionRemaining(n)
            )
        }

        // No duration written, so the duration is the unknown: "how long until 1 g becomes 0.5 g".
        if (masses.size >= 2) {
            val elapsedSeconds = decayMath.elapsedFor(masses[0], masses[1], halfLife) ?: return null
            val n = decayMath.halfLives(elapsedSeconds, halfLife) ?: return null
            return result(
                ExecutionResult.Decay.Mode.ELAPSED,
                halfLife = halfLife, display = display,
                initial = masses[0], final = masses[1], amountUnit = "g",
                elapsed = elapsedSeconds, elapsedUnit = "s",
                halfLivesElapsed = n,
                fraction = masses[1] / masses[0]
            )
        }
        return null
    }

    private val GRAMS = Regex("""([\d.]+)\s*(?:g|gram|grams|gm|gramm|gramme|grammes)\b""")

    private fun nuclide(plan: QueryPlan): ExecutionResult? {
        val element = plan.elementKeys.firstOrNull()?.let { store.element(it) } ?: return null
        val massNumber = plan.limit
        val neutrons = com.jlindemann.science.ai.data.ChemistryMath
            .neutronsIn(massNumber, element.atomicNumber) ?: return null
        return ExecutionResult.Nuclide(
            element = element,
            massNumber = massNumber,
            protons = element.atomicNumber,
            neutrons = neutrons,
            citations = listOf(citation("atomic_number", element))
        )
    }

    private fun isotopeComparison(plan: QueryPlan): ExecutionResult? {
        val refs = plan.entities.filterIsInstance<EntityRef.Nuclide>()
        if (refs.size < 2) return null
        val left = nuclideFacts(refs[0]) ?: return null
        val right = nuclideFacts(refs[1]) ?: return null
        return ExecutionResult.IsotopeComparison(
            left, right,
            listOf(citation("common_neutrons", left.element), citation("common_neutrons", right.element))
                .distinctBy { it.source }
        )
    }

    /**
     * Everything known about one nuclide.
     *
     * Proton and neutron counts are always derivable from the element and the mass number; the
     * decay mode and half-life come from the isotope table when that nuclide is listed there.
     */
    private fun nuclideFacts(ref: EntityRef.Nuclide): ExecutionResult.NuclideFacts? {
        val element = store.element(ref.key) ?: return null
        val neutrons = com.jlindemann.science.ai.data.ChemistryMath
            .neutronsIn(ref.massNumber, element.atomicNumber) ?: return null
        return ExecutionResult.NuclideFacts(
            element = element,
            massNumber = ref.massNumber,
            protons = element.atomicNumber,
            neutrons = neutrons,
            isotope = element.isotopes.firstOrNull {
                it.nucleons == ref.massNumber || it.massNumber == ref.massNumber
            }
        )
    }

    private fun moleConversion(plan: QueryPlan): ExecutionResult? {
        val lowered = plan.rawQuery.lowercase()
        val element = plan.elementKeys.firstOrNull()?.let { store.element(it) }
        // The same pattern the planner matched on. Its own English-only copy meant an Italian,
        // Portuguese, Hindi, Urdu or Chinese mole question was planned correctly and then executed
        // to nothing at all.
        val moles = com.jlindemann.science.ai.data.ChemistryMath.MOLE_QUANTITY
            .find(lowered)?.groupValues?.get(1)?.toDoubleOrNull()
        if (moles == null) {
            // Mass to moles, which needs the substance's molar mass and so cannot be answered
            // without knowing what the substance is.
            val grams = Regex("""([\d.]+)\s*(?:g|gram|grams|gm|gramm|gramme|grammes)\b""")
                .find(lowered)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
            // A compound named in words carries its formula (roadmap 1.2): "10 g of sodium chloride"
            // is converted through NaCl's molar mass, not sodium's atomic mass.
            plan.literal?.let { formula ->
                val parsed = com.jlindemann.science.ai.data.ChemistryMath
                    .parseFormula(formula) { store.bySymbol(it)?.quantity("atomic_mass")?.value } ?: return null
                val converted = com.jlindemann.science.ai.data.ChemistryMath
                    .massToMoles(grams, parsed.molarMass) ?: return null
                return ExecutionResult.MoleConversion(
                    moles = converted,
                    particles = com.jlindemann.science.ai.data.ChemistryMath.molesToParticles(converted),
                    substance = parsed.formula,
                    toParticles = false,
                    grams = grams
                )
            }
            val molarMass = element?.quantity("atomic_mass")?.value ?: return null
            val converted = com.jlindemann.science.ai.data.ChemistryMath
                .massToMoles(grams, molarMass) ?: return null
            return ExecutionResult.MoleConversion(
                moles = converted,
                particles = com.jlindemann.science.ai.data.ChemistryMath.molesToParticles(converted),
                substance = element.let { displayName(it) },
                toParticles = false,
                grams = grams,
                citations = listOfNotNull(citation("atomic_mass", element))
            )
        }
        // Named, the substance has a molar mass, and that many moles of it a mass.
        val compound = plan.literal?.let { written ->
            com.jlindemann.science.ai.data.ChemistryMath.parseFormula(written) { store.bySymbol(it)?.quantity("atomic_mass")?.value }
        }
        val perMole = compound?.molarMass ?: element?.quantity("atomic_mass")?.value
        return ExecutionResult.MoleConversion(
            moles = moles,
            particles = com.jlindemann.science.ai.data.ChemistryMath.molesToParticles(moles),
            substance = compound?.formula ?: element?.let { displayName(it) },
            toParticles = true,
            citations = if (element != null && compound == null && perMole != null) listOf(citation("atomic_mass", element)) else emptyList(),
            mass = perMole?.let { moles * it },
            molarMass = perMole,
            massFirst = com.jlindemann.science.ai.retrieval.TextMatching.mentionsAny(
                com.jlindemann.science.ai.retrieval.TextMatching.normalizeForLookup(plan.rawQuery), com.jlindemann.science.ai.nlu.Lexicon.MASS_WORDS
            ),
            compound = compound != null
        )
    }

    // ---- Isotopes and safety ------------------------------------------------------------

    /** Isotopes, longest-lived first, with stable ones ahead of everything that decays. */
    private fun isotopes(plan: QueryPlan): ExecutionResult {
        val element = plan.elementKeys.firstOrNull()?.let { store.element(it) }
            ?: return ExecutionResult.Empty(emptyList())
        val all = element.isotopes
        if (all.isEmpty()) {
            return ExecutionResult.NoData("isotopes", element, store.elements.count { it.isotopes.isNotEmpty() })
        }
        val ordered = all.sortedWith(
            compareByDescending<com.jlindemann.science.ai.data.Isotope> { it.stable }
                .thenByDescending { it.halfLifeSeconds ?: 0.0 }
        )
        return ExecutionResult.Isotopes(
            element = element,
            shown = ordered.take(plan.limit),
            total = all.size,
            stableCount = all.count { it.stable },
            citations = listOf(citation("common_neutrons", element))
        )
    }

    private fun safety(plan: QueryPlan): ExecutionResult {
        val element = plan.elementKeys.firstOrNull()?.let { store.element(it) }
            ?: return ExecutionResult.Empty(emptyList())
        val nfpa = element.nfpa
        if (nfpa == null) {
            // Radioactivity is still a real hazard answer even with no NFPA diamond recorded.
            if (element.radioactive) {
                return ExecutionResult.Safety(
                    element, com.jlindemann.science.ai.data.Nfpa(null, null, null, null),
                    radioactive = true, citations = listOf(citation("radioactive", element))
                )
            }
            return ExecutionResult.NoData("nfpa_health", element, store.coverageOf("nfpa_health"))
        }
        return ExecutionResult.Safety(
            element, nfpa, element.radioactive, listOf(citation("nfpa_health", element))
        )
    }

    /**
     * The spectrum an element emits.
     *
     * Nothing is read from the element's fields, because there is nothing to read: the app ships a
     * rendered image per element and no spectral data. The citation points at the Emission Spectrum
     * table, which is where the same image lives in the rest of the app.
     */
    private fun emissionSpectrum(plan: QueryPlan): ExecutionResult {
        val elements = plan.elementKeys.mapNotNull { store.element(it) }
        if (elements.isEmpty()) return ExecutionResult.Empty(emptyList())
        val label = runCatching { strings.get(com.jlindemann.science.R.string.emission_spectrum_colon) }
            .getOrNull()?.replace(":", "")?.replace("：", "")?.trim()?.takeIf { it.isNotBlank() && !it.startsWith("str:") }
            ?: "Emission spectrum"
        return ExecutionResult.EmissionSpectrum(
            elements = elements,
            citations = elements.map { element ->
                Citation(
                    label = label,
                    source = displayName(element),
                    deepLink = com.jlindemann.science.ai.data.DeepLinkTarget.EMISSION,
                    args = mapOf("id" to element.symbol),
                    fromTable = true
                )
            }
        )
    }

    // ---- Comparison --------------------------------------------------------------------

    private fun comparison(plan: QueryPlan): ExecutionResult? {
        val elements = plan.elementKeys.mapNotNull { store.element(it) }
        if (elements.size < 2) return null

        val values = LinkedHashMap<String, List<ValuedElement>>()
        for (fieldId in plan.fieldIds) {
            values[fieldId] = elements.map { element ->
                val quantity = store.quantityIn(element, fieldId, plan.targetUnit)
                ValuedElement(
                    element,
                    quantity,
                    render(element.value(fieldId), quantity, plan.targetUnit, element, fieldId)
                )
            }
        }
        return ExecutionResult.Comparison(
            elements = elements,
            fieldIds = plan.fieldIds,
            values = values,
            citations = elements.map { citation(plan.fieldIds.firstOrNull() ?: "name", it) }
        )
    }

    // ---- Superlative and filtered list --------------------------------------------------

    private fun elementList(plan: QueryPlan): ExecutionResult {
        val candidates = plan.candidates(store)
        val fieldId = plan.sortField

        if (fieldId == null) {
            // A subset question with no property: just list what matched.
            return ExecutionResult.ElementList(
                results = candidates.map { ValuedElement(it, null, displayName(it)) },
                fieldId = null,
                matched = candidates.size,
                missing = 0,
                descending = plan.sortDescending,
                citations = emptyList()
            )
        }

        // How many elements were excluded purely because they have no value for this field.
        // A value comparison already drops them, so counting against the post-filter set would
        // always report zero and the answer could never disclose the gap.
        val subsetOnly = store.elements.filter { element ->
            plan.filters.filterNot { it is Filter.FieldCompare && it.fieldId == fieldId }
                .all { it.matches(element, store) }
        }
        val missing = subsetOnly.count { store.quantityIn(it, fieldId, plan.targetUnit) == null }

        val valued = candidates.mapNotNull { element ->
            val quantity = store.quantityIn(element, fieldId, plan.targetUnit) ?: return@mapNotNull null
            ValuedElement(
                element, quantity,
                render(element.value(fieldId), quantity, plan.targetUnit, element, fieldId)
            )
        }

        if (valued.isEmpty()) {
            return if (subsetOnly.isEmpty()) ExecutionResult.Empty(describeFilters(plan))
            else ExecutionResult.NoData(fieldId, null, store.coverageOf(fieldId))
        }

        val sorted = if (plan.sortDescending) valued.sortedByDescending { it.quantity!!.mid }
        else valued.sortedBy { it.quantity!!.mid }

        // "the third densest element" asks for one element, three down the ranking.
        val offset = ((plan.fieldOrdinal ?: 1) - 1).coerceAtLeast(0)
        val shown = sorted.drop(offset).take(plan.limit)
        if (shown.isEmpty()) return ExecutionResult.Empty(describeFilters(plan))

        return ExecutionResult.ElementList(
            results = shown,
            fieldId = fieldId,
            matched = candidates.size,
            missing = missing,
            descending = plan.sortDescending,
            citations = shown.map { citation(fieldId, it.element) },
            rankOffset = offset,
            // The next element down gives a superlative something to be measured against.
            runnerUp = if (plan.limit == 1) sorted.getOrNull(offset + 1) else null
        )
    }

    // ---- Aggregate ----------------------------------------------------------------------

    private fun aggregate(plan: QueryPlan): ExecutionResult {
        val explicit = plan.elementKeys.mapNotNull { store.element(it) }
        val candidates = if (explicit.size > 1) explicit else plan.candidates(store)

        if (plan.aggregation == Aggregation.COUNT) {
            return ExecutionResult.Aggregate(
                aggregation = Aggregation.COUNT,
                fieldId = plan.primaryField.orEmpty(),
                value = candidates.size.toDouble(),
                unit = null,
                contributors = candidates.map { ValuedElement(it, null, displayName(it)) },
                missing = 0,
                citations = emptyList()
            )
        }

        val fieldId = plan.primaryField ?: return ExecutionResult.Empty(describeFilters(plan))
        val valued = candidates.mapNotNull { element ->
            val quantity = store.quantityIn(element, fieldId, plan.targetUnit) ?: return@mapNotNull null
            ValuedElement(
                element, quantity,
                render(element.value(fieldId), quantity, plan.targetUnit, element, fieldId)
            )
        }
        if (valued.isEmpty()) return ExecutionResult.NoData(fieldId, null, store.coverageOf(fieldId))

        val numbers = valued.map { it.quantity!!.mid }.sorted()
        val value = when (plan.aggregation) {
            Aggregation.AVG -> numbers.average()
            Aggregation.SUM -> numbers.sum()
            Aggregation.MIN -> numbers.first()
            Aggregation.MAX -> numbers.last()
            Aggregation.MEDIAN ->
                if (numbers.size % 2 == 1) numbers[numbers.size / 2]
                else (numbers[numbers.size / 2 - 1] + numbers[numbers.size / 2]) / 2.0
            Aggregation.RANGE -> numbers.last() - numbers.first()
            else -> numbers.average()
        }

        return ExecutionResult.Aggregate(
            aggregation = plan.aggregation,
            fieldId = fieldId,
            value = value,
            unit = valued.first().quantity?.unit,
            contributors = valued,
            // Disclosed in the answer, so a partial mean is never presented as a complete one.
            missing = candidates.size - valued.size,
            citations = listOf(citation(fieldId, valued.first().element))
        )
    }

    // ---- Dataset ------------------------------------------------------------------------

    private fun dataset(plan: QueryPlan): ExecutionResult? {
        val ref = plan.entities.filterIsInstance<EntityRef.DatasetRow>().firstOrNull() ?: return null
        val row = datasets.row(ref.dataset, ref.id) ?: return null
        return ExecutionResult.Dataset(
            row = row,
            citations = listOf(
                Citation(row.title, ref.dataset, row.deepLink, mapOf("id" to row.id), fromTable = true)
            ),
            more = if (plan.literal == null) null else explanation(plan)
        )
    }

    // ---- Rendering helpers ----------------------------------------------------------------

    /** The element's name in the active language, falling back to its English key. */
    fun displayName(element: ElementRecord): String =
        localized?.name(element.key)?.takeIf { it.isNotBlank() }
            ?: element.key.replaceFirstChar { it.uppercase() }

    /**
     * How a value is shown. A value read straight from the data prints exactly as authored;
     * only a converted value is reformatted, so nothing is lost to rounding on a plain lookup.
     *
     * "Exactly as authored" is not enough on its own for the abundance reservoirs, which the JSON
     * stores as bare numbers — "gold's abundance in sea water is 0.011" says nothing without its
     * µg/l. Those fields opt in via [FieldSpec.surfaceUnit] and get their unit appended here,
     * which is the single funnel every property, category, comparison and superlative answer runs
     * through.
     */
    private fun render(
        value: com.jlindemann.science.ai.data.FieldValue,
        quantity: Quantity?,
        targetUnit: String?,
        element: com.jlindemann.science.ai.data.ElementRecord? = null,
        fieldId: String? = null
    ): String = when {
        targetUnit != null && quantity != null ->
            UnitConverter.formatValue(quantity.value) + (quantity.unit?.let { " $it" } ?: "")
        quantity != null -> withUnit(fieldId, quantity)
        // A prose field is served from the active language's table when it has one. The numeric
        // index is parsed from English, which is right for measured values and wrong for these.
        element != null && fieldId != null && translated(element, fieldId) != null ->
            translated(element, fieldId)!!
        value is com.jlindemann.science.ai.data.FieldValue.Text -> value.raw
        value is com.jlindemann.science.ai.data.FieldValue.Enum -> value.localized
        // "Trace" means present but unquantified. It used to render as `ai_abundance_relative`
        // — "(relative to H=10¹²)" — which is a unit note under a convention this app does not
        // even use, and read as "iron's abundance in the human body is (relative to H=10¹²)".
        value is com.jlindemann.science.ai.data.FieldValue.Trace ->
            strings.get(com.jlindemann.science.R.string.ai_value_trace)
        value is com.jlindemann.science.ai.data.FieldValue.Struct ->
            value.parts.entries.joinToString(", ") { "${it.key}: ${it.value.display}" }
        else -> ""
    }

    /** The authored value, with its unit added for the fields that do not store one. */
    private fun withUnit(fieldId: String?, quantity: Quantity): String {
        val spec = fieldId?.let { com.jlindemann.science.ai.data.FieldRegistry.byId[it] }
            ?: return quantity.display
        return spec.displayWithUnit(quantity) { strings.get(it) }
    }

    /**
     * The active language's value for a field marked [FieldSpec.localized], or null.
     *
     * Null covers three cases that all mean "use the English table": the field is not one of the
     * seven that differ between languages, the active language is English, or this language's file
     * left the value untranslated.
     */
    private fun translated(
        element: com.jlindemann.science.ai.data.ElementRecord,
        fieldId: String
    ): String? {
        if (com.jlindemann.science.ai.data.FieldRegistry.byId[fieldId]?.localized != true) return null
        return localized?.text(element.key, fieldId)
    }

    private fun convert(quantity: Quantity, targetUnit: String): Quantity =
        UnitConverter.convert(quantity, targetUnit) ?: quantity

    private fun citation(fieldId: String, element: ElementRecord): Citation {
        val spec = FieldRegistry.byId[fieldId]
        val label = spec?.let { runCatching { strings.get(it.labelRes) }.getOrNull() } ?: fieldId
        return Citation(
            label = label.replace(":", "").replace("：", "").trim(),
            source = displayName(element),
            deepLink = spec?.deepLink ?: com.jlindemann.science.ai.data.DeepLinkTarget.ELEMENT_INFO,
            args = mapOf("key" to element.key)
        )
    }

    /**
     * One field across the elements the filters leave, in atomic-number order (roadmap 2.3). Unlike a
     * list, nothing is ranked or cut: a trend is read left to right, and a missing value is a gap in
     * it rather than a reason to drop the rest.
     */
    private fun trend(plan: QueryPlan): ExecutionResult {
        val fieldId = plan.fieldIds.firstOrNull() ?: return ExecutionResult.Empty(describeFilters(plan))
        // The store's own order is not the table's; a trend is read in atomic-number order.
        val pool = plan.candidates(store).sortedBy { it.atomicNumber }
        val points = pool.mapNotNull { element ->
            val quantity = store.quantityIn(element, fieldId, plan.targetUnit) ?: return@mapNotNull null
            ValuedElement(element, quantity, render(element.value(fieldId), quantity, plan.targetUnit, element, fieldId))
        }
        if (points.isEmpty()) {
            return if (pool.isEmpty()) ExecutionResult.Empty(describeFilters(plan))
            else ExecutionResult.NoData(fieldId, null, store.coverageOf(fieldId))
        }
        return ExecutionResult.Trend(
            fieldId = fieldId,
            points = points,
            missing = pool.size - points.size,
            wholeTable = plan.filters.isEmpty(),
            citations = listOf(points.first(), points.last()).distinct().map { citation(fieldId, it.element) }
        )
    }

    /**
     * A reviewed explanation, with the data it explains computed now from the store (roadmap 2.4): the
     * trend it describes, or the element whose ionization series shows it. The text says why; the
     * card shows that it is so.
     */
    private fun explanation(plan: QueryPlan): ExecutionResult.Explanation? {
        val explanation = plan.literal?.let { explanations.byKey(it) } ?: return null
        // The text is free; a PRO field's values are not, so its card is left off for a free user.
        val trend = (explanation.card as? com.jlindemann.science.ai.data.ExplanationCard.Trend)
            ?.takeIf { entitlements.allowsField(it.fieldId) }
            ?.let { card ->
                trend(QueryPlan(intent = Intent.TREND, fieldIds = listOf(card.fieldId), filters = listOfNotNull(card.filter)))
                    as? ExecutionResult.Trend
            }
        val ionization = (explanation.card as? com.jlindemann.science.ai.data.ExplanationCard.Ionization)
            ?.let { store.element(it.elementKey) }
        return ExecutionResult.Explanation(
            key = explanation.key,
            text = explanation.text,
            language = explanation.language,
            trend = trend,
            ionization = ionization,
            citations = trend?.citations.orEmpty(),
            about = explanation.about?.let { store.element(it) },
            picture = (explanation.card as? com.jlindemann.science.ai.data.ExplanationCard.Picture)?.let { picture ->
                store.element(picture.elementKey)?.let { ExecutionResult.Explanation.Picture(picture.kind, it) }
            }
        )
    }

    /**
     * PV = nRT (roadmap 2.8). A mass with a compound counts as an amount; "at STP" fills in 1 atm and
     * 273.15 K where the question gives no pressure or temperature.
     */
    private fun gasLaw(plan: QueryPlan): ExecutionResult? {
        val raw = plan.rawQuery
        val atm = QuantityScanner.of(raw, com.jlindemann.science.ai.data.Dimension.PRESSURE).firstNotNullOfOrNull { it.inUnit("atm") }
        val litres = QuantityScanner.of(raw, com.jlindemann.science.ai.data.Dimension.VOLUME).firstNotNullOfOrNull { it.inUnit("L") }
        val kelvin = QuantityScanner.of(raw, com.jlindemann.science.ai.data.Dimension.TEMPERATURE).firstNotNullOfOrNull { it.inUnit("K") }
        val amount = QuantityScanner.of(raw, com.jlindemann.science.ai.data.Dimension.AMOUNT).firstNotNullOfOrNull { it.inUnit("mol") }
        val grams = GRAMS.find(raw.lowercase())?.groupValues?.get(1)?.toDoubleOrNull()
        val formula = plan.literal?.let { f ->
            com.jlindemann.science.ai.data.ChemistryMath.parseFormula(f) { store.bySymbol(it)?.quantity("atomic_mass")?.value }
        }
        val moles = amount ?: if (grams != null && formula != null) grams / formula.molarMass else null
        val stp = "stp" in plan.evidence
        val solution = com.jlindemann.science.ai.data.GasLaw.solve(
            atm = atm ?: if (stp) com.jlindemann.science.ai.data.GasLaw.STP_ATM else null,
            litres = litres,
            moles = moles,
            kelvin = kelvin ?: if (stp) com.jlindemann.science.ai.data.GasLaw.STP_KELVIN else null
        ) ?: return null
        val citations = formula?.parts?.mapNotNull { part -> store.bySymbol(part.symbol)?.let { citation("atomic_mass", it) } }?.take(3).orEmpty()
        return ExecutionResult.GasLaw(
            solution, formula?.formula, grams.takeIf { amount == null && formula != null }, formula?.molarMass,
            stp = stp && (atm == null || kelvin == null), citations = citations
        )
    }

    /** The pH of a strong acid or base (roadmap 2.8). The planner claims only strong ones. */
    private fun ph(plan: QueryPlan): ExecutionResult? {
        val formula = plan.literal ?: return null
        val molarity = QuantityScanner.of(plan.rawQuery, com.jlindemann.science.ai.data.Dimension.MOLARITY)
            .firstNotNullOfOrNull { it.inUnit("M") } ?: return null
        val (canonical, base) = com.jlindemann.science.ai.data.AcidBase.strong(formula, ::composition) ?: return null
        return ExecutionResult.Ph(com.jlindemann.science.ai.data.AcidBase.solve(canonical, base, molarity) ?: return null)
    }

    private fun atomicMass(symbol: String): Double? = store.bySymbol(symbol)?.quantity("atomic_mass")?.value

    private fun atomicMassCitations(symbols: Collection<String>): List<Citation> =
        symbols.mapNotNull { symbol -> store.bySymbol(symbol)?.let { citation("atomic_mass", it) } }.take(3)

    /** An empirical formula (roadmap 2.8); the literal is "C=40;H=6.7" or "formula:C6H12O6", then "|molar mass". */
    private fun empirical(plan: QueryPlan): ExecutionResult? {
        val parts = plan.literal?.split('|') ?: return null
        val molarMass = parts.getOrNull(1)?.toDoubleOrNull()
        val body = parts[0]
        val empirical = com.jlindemann.science.ai.data.Empirical
        val result = if (body.startsWith("formula:")) {
            val parsed = com.jlindemann.science.ai.data.ChemistryMath.parseFormula(body.removePrefix("formula:"), ::atomicMass) ?: return null
            val counts = LinkedHashMap<String, Int>()
            parsed.parts.forEach { counts[it.symbol] = (counts[it.symbol] ?: 0) + it.count }
            empirical.fromFormula(parsed.formula, counts, ::atomicMass)?.let { r ->
                if (molarMass == null) r else r.copy(molecular = empirical.molecular(r.counts, r.empiricalMass, molarMass))
            }
        } else {
            val masses = body.split(';').associate { entry ->
                val (symbol, value) = entry.split('=').takeIf { it.size == 2 } ?: return null
                symbol to (value.toDoubleOrNull() ?: return null)
            }
            empirical.fromMasses(masses, ::atomicMass, molarMass)
        } ?: return null
        return ExecutionResult.EmpiricalFormula(result, atomicMassCitations(result.counts.keys))
    }

    /** Amounts through a balanced equation (roadmap 2.8); the literal is "equation|H2=4 g;O2=40 g|H2O". */
    private fun stoichiometry(plan: QueryPlan): ExecutionResult? {
        val parts = plan.literal?.split('|')?.takeIf { it.size == 3 } ?: return null
        val balancer = com.jlindemann.science.ai.data.EquationBalancer
        val sides = balancer.parse(parts[0]) { store.bySymbol(it) != null }
            as? com.jlindemann.science.ai.data.EquationBalancer.ParseOutcome.Sides ?: return null
        val balanced = balancer.balance(sides.reactants, sides.products)
            as? com.jlindemann.science.ai.data.EquationBalancer.Result.Balanced ?: return null
        val lines = (balanced.reactants.map { it to true } + balanced.products.map { it to false }).map { (term, reactant) ->
            val mass = com.jlindemann.science.ai.data.ChemistryMath.parseFormula(term.formula, ::atomicMass)?.molarMass ?: return null
            com.jlindemann.science.ai.data.Stoichiometry.Line(term.formula, term.coefficient, mass, reactant)
        }
        val givens = parts[1].split(';').filter { it.isNotBlank() }.map { entry ->
            val (formula, amount) = entry.split('=').takeIf { it.size == 2 } ?: return null
            val (value, unit) = amount.split(' ').takeIf { it.size == 2 } ?: return null
            val index = lines.indexOfFirst { it.formula == formula }.takeIf { it >= 0 } ?: return null
            val number = value.toDoubleOrNull() ?: return null
            if (unit == "mol") com.jlindemann.science.ai.data.Stoichiometry.Given(index, number, null)
            else com.jlindemann.science.ai.data.Stoichiometry.Given(index, number / lines[index].molarMass, number)
        }
        val result = com.jlindemann.science.ai.data.Stoichiometry.solve(lines, givens) ?: return null
        val targets = parts[2].split(',').filter { it.isNotBlank() }.mapNotNull { f -> lines.indexOfFirst { it.formula == f }.takeIf { it >= 0 } }
        val symbols = sides.reactants.flatMap { it.counts.keys }.distinct()
        return ExecutionResult.Stoichiometry(result, targets, atomicMassCitations(symbols))
    }

    private fun composition(formula: String): Map<String, Int>? =
        com.jlindemann.science.ai.data.ChemistryMath.parseFormula(formula) { store.bySymbol(it)?.quantity("atomic_mass")?.value }
            ?.parts?.associate { it.symbol to it.count }

    /** An ion's electron configuration (roadmap 2.8); literal is "symbol:charge". */
    private fun ionConfig(plan: QueryPlan): ExecutionResult? {
        val (symbol, chargeText) = plan.literal?.split(':')?.takeIf { it.size == 2 } ?: return null
        val charge = chargeText.toIntOrNull()?.takeIf { it != 0 } ?: return null
        val element = store.bySymbol(symbol) ?: return null
        val outer = (element.value("electron_configuration") as? com.jlindemann.science.ai.data.FieldValue.Text)?.raw ?: return null
        val neutral = com.jlindemann.science.ai.data.IonConfig.ion(element.atomicNumber, outer, 0) ?: return null
        val ion = com.jlindemann.science.ai.data.IonConfig.ion(element.atomicNumber, outer, charge) ?: return null
        return ExecutionResult.IonConfiguration(element, charge, neutral, ion, listOf(citation("electron_configuration", element)))
    }

    /** How many electrons an ion has; the literal is "symbol:charge:electrons". */
    private fun ionElectrons(plan: QueryPlan): ExecutionResult? {
        val (symbol, written) = plan.literal!!.split(':')
        val charge = written.toIntOrNull() ?: return null
        val element = store.bySymbol(symbol) ?: return null
        val electrons = element.atomicNumber - charge
        if (electrons < 0) return null
        return ExecutionResult.IonElectrons(element, charge, electrons, listOf(citation("protons", element)))
    }

    private fun describeFilters(plan: QueryPlan): List<String> =
        plan.filters.map { it::class.simpleName ?: "filter" }

    private companion object {
        /** Fields where an ordering exists but means nothing to a reader. */
        val UNRANKABLE_FIELDS = setOf(
            "atomic_number", "protons", "electrons", "period", "group_number",
            "space_group_number", "year_discovered", "valence_electrons",
            "nfpa_health", "nfpa_flammability", "nfpa_instability", "common_neutrons"
        )

        /** Below this many recorded values a rank is more misleading than useful. */
        const val MIN_FOR_RANK = 20
    }
}
