package com.jlindemann.science.ai.core

import com.jlindemann.science.ai.cards.AnswerAssembly
import com.jlindemann.science.ai.cards.ChatCard
import com.jlindemann.science.ai.compose.AnswerComposer
import com.jlindemann.science.ai.compose.ChatAction
import com.jlindemann.science.ai.compose.ComposedAnswer
import com.jlindemann.science.ai.data.DatasetIndex
import com.jlindemann.science.ai.data.KnowledgeStore
import com.jlindemann.science.ai.data.LocalizedView
import com.jlindemann.science.ai.exec.QueryExecutor
import com.jlindemann.science.ai.nlu.ClauseSplitter
import com.jlindemann.science.ai.nlu.FieldResolver
import com.jlindemann.science.ai.nlu.Lexicon
import com.jlindemann.science.ai.nlu.QueryPlanner
import com.jlindemann.science.ai.nlu.QuestionParts
import com.jlindemann.science.ai.retrieval.EntityResolver
import com.jlindemann.science.ai.retrieval.HybridRetriever

/**
 * An answer without its sources section, so that several can stand over one.
 *
 * @property cards its visuals, each with its place in the text ([com.jlindemann.science.ai.cards.AnswerLayout])
 * @property about the elements it names, for what is asked next
 */
internal class AnswerBody(
    val text: String,
    val cards: List<ChatCard>,
    val about: List<String>,
    val actions: List<ChatAction>,
    val citations: List<Citation>
)

/**
 * Plans, executes and composes an answer from the app's own data.
 *
 * The engine runs *before* the existing intent handlers and answers only when its plan clears the
 * planner's confidence threshold. Anything it does not claim returns null, and the caller falls
 * through to the previous behaviour unchanged — so this adds capability without putting the
 * existing answers at risk.
 *
 * What it adds that the keyword router could not express:
 *  - filtering, ranking and aggregating across all 118 elements in one question
 *  - unit conversion and addressing a specific slot of a banked field
 *  - follow-ups that inherit the element or property from the previous turn
 *  - saying plainly that the app has no value, instead of printing a sentinel
 */
class AiEngine(
    private val store: KnowledgeStore,
    private val datasets: DatasetIndex,
    private val localized: LocalizedView?,
    private val strings: StringProvider,
    entities: EntityResolver,
    retriever: HybridRetriever?,
    /**
     * What the user may be told. Defaulted to full access so tests and any existing construction
     * site are unaffected; the app supplies the real entitlements.
     */
    private val entitlements: Entitlements = Entitlements.FULL,
    /**
     * Which visuals may be attached. The app passes the user's offline setting through here, so the
     * chat withholds the emission spectrum image exactly where the element screen already does.
     */
    private val cardPolicy: com.jlindemann.science.ai.cards.ChatCardPolicy =
        com.jlindemann.science.ai.cards.ChatCardPolicy.DEFAULT,
    /** The reviewed explanations for this language (roadmap 2.4); none, for a test that does not need them. */
    private val explanations: com.jlindemann.science.ai.data.Explanations = com.jlindemann.science.ai.data.Explanations.EMPTY
) {

    private val planner = QueryPlanner(store, datasets, entities, FieldResolver(strings), retriever, explanations)
    private val executor = QueryExecutor(store, datasets, localized, strings, entitlements, explanations)
    private val composer = AnswerComposer(store, localized, strings, cardPolicy)
    private val questionParts = QuestionParts(planner)

    /**
     * The plan behind the most recent answer, or null when the engine deferred.
     *
     * The plan is otherwise discarded inside [answer], which leaves the caller unable to say *what*
     * the engine understood — the difference between "the engine claimed 80% of questions" and
     * "the engine claimed 80% of questions and they were nearly all property lookups". Read by the
     * chat panel for analytics, so it stays a plain property here and this package keeps no
     * dependency on Firebase.
     */
    var lastPlan: QueryPlan? = null
        private set

    /**
     * Why the most recent [answer] returned null, or null when it answered. Telemetry only: a
     * reason, never the question (roadmap 0.7).
     */
    var lastDecline: DeclineReason? = null
        private set

    /**
     * Answer a question, or return null to defer.
     *
     * @param state carries the conversation's focus so follow-ups resolve; updated on success
     */
    fun answer(query: String, state: DialogueState): ComposedAnswer? {
        lastPlan = null
        lastDecline = null
        if (query.isBlank()) return null.also { lastDecline = DeclineReason.NO_MATCH }

        val body = (if (isListed(query)) null else several(ClauseSplitter.sentences(query), state))
            ?: body(query, state) ?: return null
        return ComposedAnswer(body.text + sourcesFor(body.citations), body.actions, body.cards)
    }

    /** The sources section of an answer put together from several. */
    internal fun sourcesFor(citations: List<Citation>): String = composer.citationsFor(citations)

    /**
     * The answer to one sentence, that may ask for several things, without its sources: those stand
     * once under everything that is said together.
     */
    internal fun body(query: String, state: DialogueState): AnswerBody? {
        lastPlan = null
        lastDecline = null

        // A question with an answer of its own is not split in two: "difference between fission and fusion".
        val listed = isListed(query)
        val plan = planner.plan(query, state)
        val claimed = plan.intent != Intent.UNKNOWN && plan.confidence >= planner.threshold

        // Whether the question asks for more than its plan comes first. The whole query often plans to
        // something — "the density of gold and the melting point of iron" plans as a comparison — so
        // answering the plan first would answer half the question and never notice the rest.
        if (!listed && (claimed || plan.intent == Intent.UNKNOWN)) {
            partPlans(query, plan, state)?.let { run(it, state) }?.let { return it }
        }
        if (!listed) several(ClauseSplitter.clauses(query), state)?.let { return it }

        if (!claimed) {
            lastDecline = if (plan.intent == Intent.UNKNOWN) plan.declined ?: DeclineReason.NO_MATCH else DeclineReason.LOW_CONFIDENCE
            return null
        }
        return run(listOf(plan), state) ?: null.also { lastDecline = DeclineReason.NO_RESULT }
    }

    /** The plans [query] needs, or null when [plan] is enough. */
    private fun partPlans(query: String, plan: QueryPlan, state: DialogueState): List<QueryPlan>? {
        val parts = questionParts.of(query, plan, state)
        if (parts != null || (plan.intent != Intent.PROPERTY_LOOKUP && plan.intent != Intent.UNKNOWN) ||
            state.lastPlan?.intent != Intent.TREND
        ) return parts
        // "The trend of electronegativity in group 17 and ionization energy in period 3": the second is a trend too.
        val trend = planner.plan("${Lexicon.TREND_WORDS[0]} $query", state)
        return if (trend.intent == Intent.TREND && trend.filters.isNotEmpty() && planner.entities.resolveAll(query, 1).isEmpty())
            listOf(trend) else null
    }

    /**
     * What [plans] say, one after another; null unless each of them says something. All or nothing: a
     * partial answer would be worse than the one it replaced.
     */
    private fun run(plans: List<QueryPlan>, state: DialogueState): AnswerBody? {
        val scratch = state.copyOf()
        val said = AnswerAssembly()
        val alone = plans.size == 1
        var only: List<ChatCard>? = null
        val citations = ArrayList<Citation>()
        val actions = ArrayList<ChatAction>()
        for (plan in plans) {
            val result = executor.execute(plan) ?: return null
            // Bodies only, so the merged answer carries one sources section rather than one after every part.
            val composed = composer.composeBody(result, plan)
            if (composed.text.isBlank()) return null
            said.add(composed.text, composed.cards)
            // On its own a card stands after everything that is said, the sources too.
            if (alone && composed.cards.size == 1) only = composed.cards
            citations.addAll(result.citations)
            actions.addAll(composed.actions)
            scratch.noteAnswer(plan, resultKeys(result))
        }

        val about = plans.flatMap { it.elementKeys }.distinct()
        if (!alone) {
            // What comes next is about all of it: "which is denser?" after two elements, "and silver?"
            // after two values.
            val values = plans.filter { it.intent == Intent.PROPERTY_LOOKUP }
            if (about.size == 1 && values.isNotEmpty())
                scratch.noteAnswer(values[0].copy(fieldIds = values.flatMap { it.fieldIds }.distinct()), about)
            scratch.noteTogether(about)
        }
        state.adopt(scratch)
        lastPlan = plans.last()

        val sources = merged(citations)
        return AnswerBody(
            said.text, only ?: said.cards, about, actions.distinctBy { it.label },
            if (alone) sources.take(AnswerComposer.MAX_CITATIONS) else sources
        )
    }

    /**
     * The answers to [parts] together, or null unless all of them have one.
     *
     * Each is planned in turn against a scratch state, so the second inherits the subject of the first
     * — "…and how does **it** compare to lead" resolves through exactly the same slot-inheritance that
     * makes a follow-up turn work.
     */
    private fun several(parts: List<String>, state: DialogueState): AnswerBody? {
        if (parts.size < 2) return null
        val scratch = state.copyOf()
        val said = AnswerAssembly()
        val bodies = parts.map { part ->
            (body(part, scratch) ?: return null).also { said.add(it.text, it.cards) }
        }
        val about = bodies.flatMap { it.about }.distinct()
        scratch.noteTogether(about)
        state.adopt(scratch)
        return AnswerBody(
            said.text, said.cards, about,
            bodies.flatMap { it.actions }.distinctBy { it.label },
            merged(bodies.flatMap { it.citations })
        )
    }

    /** Plan without executing. Exposed so tests can assert planning separately from rendering. */
    fun plan(query: String, state: DialogueState): QueryPlan = planner.plan(query, state)

    /**
     * The plan [answer] would answer [query] with, or null where it would decline - without
     * answering, and against a copy of [state], so asking changes nothing. Used to offer only the
     * follow-up chips the engine can answer (roadmap 2.1).
     */
    fun wouldAnswer(query: String, state: DialogueState): QueryPlan? =
        planner.plan(query, state.copyOf())
            .takeIf { it.intent != Intent.UNKNOWN && it.confidence >= planner.threshold }

    /** Whether an explanation lists [query] as one of its questions. */
    fun isListed(query: String): Boolean = planner.listedPlan(query) != null

    /** The questions to offer after the explanation [key]. */
    fun nextQuestions(key: String): List<String> = explanations.nextQuestions(key)

    /**
     * Run an intent directly against a known element, bypassing query parsing.
     *
     * Used when the conversation already establishes what is being asked — a "yes" to a suggested
     * follow-up, or one answer falling back to another — so there is no natural-language question
     * to plan from.
     */
    fun answerFor(intent: Intent, elementKey: String): ComposedAnswer? {
        val plan = QueryPlan(
            intent = intent,
            entities = listOf(EntityRef.Element(elementKey)),
            fieldIds = if (intent == Intent.CATEGORY_LOOKUP) emptyList() else emptyList(),
            limit = if (intent == Intent.ISOTOPES) DEFAULT_ISOTOPES else 1,
            confidence = 1.0
        )
        val result = executor.execute(plan) ?: return null
        lastPlan = plan
        return composer.compose(result, plan)
    }

    /**
     * One field of one element, rendered exactly as a real lookup would render it — same units,
     * same citation, same entitlement gate. Used by "tell me more", which chooses the field and
     * has no question to plan from. Composing the sentence by hand instead would be a second
     * renderer to keep in step, and would hand out the PRO-gated fields on its list.
     */
    fun fieldAnswerFor(elementKey: String, fieldId: String): ComposedAnswer? {
        val element = store.element(elementKey) ?: return null
        if (element.value(fieldId).isMissing) return null
        val plan = QueryPlan(
            intent = Intent.PROPERTY_LOOKUP,
            entities = listOf(EntityRef.Element(elementKey)),
            fieldIds = listOf(fieldId),
            confidence = 1.0
        )
        val result = executor.execute(plan) ?: return null
        lastPlan = plan
        return composer.compose(result, plan)
    }

    /** Every populated field of one family, for one element. */
    fun categoryAnswerFor(
        elementKey: String,
        category: com.jlindemann.science.ai.data.FieldCategory
    ): ComposedAnswer? {
        val element = store.element(elementKey) ?: return null
        val populated = com.jlindemann.science.ai.data.FieldRegistry.byCategory(category)
            .filter { !element.value(it.id).isMissing }
            .map { it.id }
        if (populated.isEmpty()) return null
        val plan = QueryPlan(
            intent = Intent.CATEGORY_LOOKUP,
            entities = listOf(EntityRef.Element(elementKey)),
            fieldIds = populated,
            confidence = 1.0
        )
        val result = executor.execute(plan) ?: return null
        lastPlan = plan
        return composer.compose(result, plan)
    }

    internal companion object {
        private const val DEFAULT_ISOTOPES = 8

        /** [citations] without the ones that say the same. */
        fun merged(citations: List<Citation>): List<Citation> = citations.distinctBy { it.label to it.source }
    }

    private fun resultKeys(result: ExecutionResult): List<String> = when (result) {
        is ExecutionResult.Property -> listOf(result.element.key)
        is ExecutionResult.Comparison -> result.elements.map { it.key }
        is ExecutionResult.ElementList -> result.results.map { it.element.key }
        is ExecutionResult.Trend -> result.points.map { it.element.key }
        is ExecutionResult.Explanation -> result.trend?.points?.map { it.element.key } ?: listOfNotNull((result.about ?: result.ionization)?.key)
        is ExecutionResult.IonConfiguration -> listOf(result.element.key)
        is ExecutionResult.IonElectrons -> listOf(result.element.key)
        is ExecutionResult.Aggregate -> result.contributors.map { it.element.key }
        is ExecutionResult.Isotopes -> listOf(result.element.key)
        is ExecutionResult.Safety -> listOf(result.element.key)
        is ExecutionResult.EmissionSpectrum -> result.elements.map { it.key }
        is ExecutionResult.Comparative -> listOf(result.winner.key, result.loser.key)
        is ExecutionResult.Neighbour -> listOf(result.to.key)
        is ExecutionResult.Nuclide -> listOf(result.element.key)
        is ExecutionResult.IsotopeComparison ->
            listOf(result.left.element.key, result.right.element.key).distinct()
        is ExecutionResult.NoData -> listOfNotNull(result.element?.key)
        // A withheld answer still establishes what the conversation is about, so a follow-up such
        // as "and its density?" resolves against the element the user just asked about.
        is ExecutionResult.Locked -> listOfNotNull(result.element?.key)
        is ExecutionResult.Decay -> listOf(result.element.key)
        // A conversion, a balanced equation and a solution calculation are about a number or a
        // compound, not about an element, so none of them establishes a subject for "and its
        // density?" to inherit.
        is ExecutionResult.Formula, is ExecutionResult.MoleConversion,
        is ExecutionResult.UnitConversion, is ExecutionResult.BalancedEquation,
        is ExecutionResult.SolutionCalc, is ExecutionResult.GasLaw, is ExecutionResult.Ph,
        is ExecutionResult.EmpiricalFormula, is ExecutionResult.Stoichiometry,
        is ExecutionResult.Dataset, is ExecutionResult.Empty -> emptyList()
    }
}
