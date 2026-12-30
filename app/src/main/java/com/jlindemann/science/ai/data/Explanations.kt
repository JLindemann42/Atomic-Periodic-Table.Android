package com.jlindemann.science.ai.data

import com.jlindemann.science.ai.cards.ChatCardKind
import com.jlindemann.science.ai.core.Filter
import com.jlindemann.science.ai.retrieval.TextMatching

/** Which way a trend explanation reads the table (roadmap 2.4). */
enum class ExplanationScope { GROUP, PERIOD, TABLE }

/** What an explanation is shown with, drawn from the app's own data when it is shown. */
sealed class ExplanationCard {
    /** A field across a set - a line - or, with no filter, the whole table - a heat map (roadmap 2.3). */
    data class Trend(val fieldId: String, val filter: Filter?) : ExplanationCard()

    /** One element's successive ionization energies. */
    data class Ionization(val elementKey: String) : ExplanationCard()

    /** One element's card of a kind the chat already draws: its shells, crystal, isotopes, hazards or spectrum. */
    data class Picture(val kind: ChatCardKind, val elementKey: String) : ExplanationCard()
}

/**
 * One reviewed explanation of a mechanism (roadmap 2.4).
 *
 * @property fieldId and [scope] say which trend question it answers; null for one reached by its
 *   [topics] alone
 * @property topics trigger phrases, folded; each is a list of parts that must all appear
 * @property language the language [text] is in - English where the reader's language has no row
 * @property about the element the text is about, which the chat offers to open
 * @property next the keys of the explanations to read after this one
 * @property row the reference-table row that defines the same term, by canonical key: the answer is
 *   that row, with this before it
 * @property questions the questions it answers, in the reader's language
 * @property englishQuestions the same in English, for a reader of another language
 */
data class Explanation(
    val key: String,
    val fieldId: String?,
    val scope: ExplanationScope?,
    val card: ExplanationCard?,
    val text: String,
    val language: String,
    val topics: List<List<String>>,
    val about: String? = null,
    val next: List<String> = emptyList(),
    val row: String? = null,
    val questions: List<String> = emptyList(),
    val englishQuestions: List<String> = emptyList()
)

/**
 * The explanations for one language, from the shared data's `explanations.tsv` (what each explains
 * and the card it is shown with) and `explanations_<lang>.tsv` (the words), with English filling any
 * row a language does not have yet.
 */
class Explanations(val all: List<Explanation>, language: String = "en") {

    private val byKey = all.associateBy { it.key }
    private val stopwords = QuestionWords.stopwords(language)

    private class Asked(val explanation: Explanation, val english: Boolean, val words: Set<String>)

    /** The reader's own wordings and the English ones, each read by its own language's rules. */
    private val asked: List<Asked> = all.flatMap { e ->
        e.questions.map { Asked(e, stopwords == null, QuestionWords.of(QuestionWords.split(it), stopwords)) } +
            e.englishQuestions.map { Asked(e, true, QuestionWords.of(QuestionWords.split(it), null)) }
    }.filter { it.words.isNotEmpty() }

    /**
     * The explanation that lists [message] as one of its questions, word order, fillers and plurals
     * aside; null when none does.
     */
    fun forQuestion(message: String): Explanation? {
        if (asked.isEmpty()) return null
        val words = QuestionWords.split(message)
        if (words.isEmpty() || words.size > MAX_QUESTION_WORDS) return null
        val english = QuestionWords.of(words, null)
        val own = if (stopwords == null) english else QuestionWords.of(words, stopwords)
        return asked.firstOrNull { it.words == if (it.english) english else own }?.explanation
    }

    /** Whether the reader's own language lists [message] as a question, not only English for it. */
    fun listsInOwnWords(message: String): Boolean {
        if (asked.isEmpty()) return false
        val words = QuestionWords.split(message)
        if (words.isEmpty() || words.size > MAX_QUESTION_WORDS) return false
        val own = QuestionWords.of(words, stopwords)
        return asked.any { (stopwords == null || !it.english) && it.words == own }
    }

    /** What to ask after [key]: the first question of each explanation it names, in the reader's language. */
    fun nextQuestions(key: String): List<String> =
        byKey(key)?.next.orEmpty().mapNotNull { byKey(it)?.questions?.firstOrNull() }

    fun byKey(key: String): Explanation? = byKey[key]

    /**
     * The explanation whose trigger phrase [normalized] contains, the most specific first: the one
     * whose parts are longest in total. "Why is fluorine the most electronegative" names fluorine
     * and electronegativity, and the fluorine explanation is a closer answer than the group trend.
     */
    fun forTopic(normalized: String): Explanation? = all
        .mapNotNull { explanation ->
            explanation.topics
                .filter { parts -> parts.all { normalized.contains(it) } }
                .maxOfOrNull { parts -> parts.sumOf { it.length } }
                ?.let { explanation to it }
        }
        .maxByOrNull { it.second }?.first

    /** The trend explanation for [fieldId] in [scope], or the first for that field when no scope was said. */
    fun forTrend(fieldId: String, scope: ExplanationScope?): Explanation? {
        val family = FAMILY[fieldId] ?: fieldId
        val candidates = all.filter { it.fieldId == family }
        return candidates.firstOrNull { it.scope == scope } ?: candidates.firstOrNull().takeIf { scope == null }
    }

    companion object {
        val EMPTY = Explanations(emptyList())

        /** Longest question compared with the listed ones: a pasted paragraph is none of them. */
        private const val MAX_QUESTION_WORDS = 20

        /**
         * Fields a question may name for the one an explanation is written about: "radius" resolves
         * whichever radius matches best, and every radius shrinks across a period for the same reason.
         */
        private val FAMILY = mapOf(
            "atomic_radius_empirical" to "atomic_radius", "covalent_radius" to "atomic_radius",
            "van_der_waals_radius" to "atomic_radius", "electronegativity_allen" to "electronegativity"
        )

        /**
         * Builds the set for [language] from the spec and the two text files. A spec row with no text
         * in either is left out, so a half-written file never shows an empty answer.
         */
        fun parse(spec: String?, texts: String?, english: String?, language: String): Explanations {
            val local = rows(texts)
            val fallback = rows(english)
            val entries = specRows(spec).mapNotNull { specRow ->
                val key = specRow.key
                val row = local[key]?.takeIf { it.text.isNotBlank() }
                val text = row?.text ?: fallback[key]?.text ?: return@mapNotNull null
                // The reader's own trigger phrases, and the English ones too: "noble gas" is how a
                // Filipino question names the family as often as not.
                val topics = (local[key]?.topics.orEmpty() + fallback[key]?.topics.orEmpty()).distinct()
                val english = fallback[key]?.questions.orEmpty()
                Explanation(
                    key, specRow.fieldId, specRow.scope, specRow.card, text, if (row != null) language else "en", topics,
                    about = specRow.about, next = specRow.next, row = specRow.row,
                    questions = if (language == "en") english else row?.questions.orEmpty(),
                    englishQuestions = if (language == "en") emptyList() else english
                )
            }
            return Explanations(entries, language)
        }

        private class SpecRow(
            val key: String, val fieldId: String?, val scope: ExplanationScope?, val card: ExplanationCard?,
            val about: String?, val next: List<String>, val row: String?
        )

        private class TextRow(val topics: List<List<String>>, val text: String, val questions: List<String>)

        private fun list(cell: String?, separator: Char): List<String> =
            cell.orEmpty().split(separator).map { it.trim() }.filter { it.isNotEmpty() }

        private fun specRows(text: String?): List<SpecRow> = lines(text).mapNotNull { cells ->
            val key = cells.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            SpecRow(
                key,
                cells.getOrNull(1)?.takeIf { it.isNotBlank() },
                cells.getOrNull(2)?.takeIf { it.isNotBlank() }?.let { runCatching { ExplanationScope.valueOf(it.uppercase()) }.getOrNull() },
                cells.getOrNull(3)?.let(::card),
                cells.getOrNull(4)?.trim()?.takeIf { it.isNotEmpty() },
                list(cells.getOrNull(5), ','),
                cells.getOrNull(6)?.trim()?.takeIf { it.isNotEmpty() }
            )
        }

        /** key to (topics, text, questions) from one language's file; a line break in the text is written \n. */
        private fun rows(text: String?): Map<String, TextRow> = lines(text).associate { cells ->
            val topics = cells.getOrNull(2).orEmpty().split('|').map { it.trim() }.filter { it.isNotEmpty() }
                .map { phrase -> phrase.split('+').map { TextMatching.normalizeForLookup(it.trim()) }.filter { it.isNotEmpty() } }
            cells[0] to TextRow(topics, cells.getOrNull(3).orEmpty().trim().replace("\\n", "\n"), list(cells.getOrNull(4), '|'))
        }

        /** The data rows of a TSV file: no comments, no header, no blank lines. */
        private fun lines(text: String?): List<List<String>> = text.orEmpty().lines()
            .map { it.trimEnd('\r') }
            .filter { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("key\t") }
            .map { it.split('\t') }

        /**
         * `trend:<field>:group=1`, `trend:<field>:table`, `ionization:<element>`, or one element's card:
         * `shells:`, `crystal:`, `isotopes:`, `hazard:`, `emission:<element>`.
         */
        private fun card(spec: String): ExplanationCard? {
            val parts = spec.trim().split(':')
            val picture = when (parts.firstOrNull()) {
                "shells" -> ChatCardKind.ELECTRON_SHELL
                "crystal" -> ChatCardKind.CRYSTAL_STRUCTURE
                "isotopes" -> ChatCardKind.ISOTOPE_DECAY
                "hazard" -> ChatCardKind.NFPA_DIAMOND
                "emission" -> ChatCardKind.EMISSION_SPECTRUM
                else -> null
            }
            if (picture != null) return parts.getOrNull(1)?.let { ExplanationCard.Picture(picture, it) }
            return when (parts.firstOrNull()) {
                "ionization" -> parts.getOrNull(1)?.let { ExplanationCard.Ionization(it) }
                "trend" -> {
                    val fieldId = parts.getOrNull(1) ?: return null
                    val scope = parts.getOrNull(2) ?: return null
                    if (scope == "table") return ExplanationCard.Trend(fieldId, null)
                    val (kind, value) = scope.split('=').takeIf { it.size == 2 } ?: return null
                    val filter = when (kind) {
                        "group" -> value.toIntOrNull()?.let { Filter.InGroup(it) }
                        "period" -> value.toIntOrNull()?.let { Filter.InPeriod(it) }
                        "series" -> runCatching { SeriesId.valueOf(value.uppercase()) }.getOrNull()?.let { Filter.InSeries(setOf(it)) }
                        else -> null
                    } ?: return null
                    ExplanationCard.Trend(fieldId, filter)
                }
                else -> null
            }
        }
    }
}
