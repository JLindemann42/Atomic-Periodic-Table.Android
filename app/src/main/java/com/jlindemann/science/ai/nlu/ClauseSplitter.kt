package com.jlindemann.science.ai.nlu

import com.jlindemann.science.ai.retrieval.TextMatching

/**
 * Splits a message that asks several things at once.
 *
 * "What is the density of gold and how does it compare to lead" is two questions sharing a
 * subject. Answering only the second, which is what happened before, silently drops half of
 * what was asked.
 *
 * The difficulty is not finding "and" — it is knowing when *not* to split on it. The word joins
 * two clauses in the example above, but joins two elements in "compare gold and silver", two
 * bounds in "between 1000 and 2000 kelvin", and two aspects in "reactivity, density and
 * applications". Splitting any of those would break a question that currently works, so the
 * rule is deliberately narrow: the tail must read as a question in its own right.
 *
 * Two strengths of cut. [sentences] takes only what is a question of its own beyond doubt — a new
 * sentence, or "and what is" — and [clauses] also what "and" merely seems to join, which the caller
 * tries only where the question cannot be answered whole.
 */
object ClauseSplitter {

    /**
     * Conjunctions that can join two independent questions.
     *
     * Sentence boundaries are included because two questions are often just two sentences —
     * "Tell me about hydrogen. Furthermore, what is the density of iron" was answered as a
     * two-element density comparison because nothing here matched it at all.
     */
    private val CONJUNCTIONS = listOf(
        ". ", "? ", "! ",
        " and ", " and, ", " also ", " plus ",
        " och ", " samt ", " und ", " sowie ", " y ", " e ", " et ", " en ",
        " और ", " اور ", " 和 ", " 并且 ",
        // Filipino joins two questions with "at". Chinese joins them with 以及, which — unlike the
        // bare 和 — never joins two nouns, so it is safe without spaces in a script that has none.
        " at ", "以及", "还有"
    )

    /**
     * Openers that make a clause a question rather than a continuation.
     * "…and how does it compare" splits; "…and silver" does not.
     */
    private val CLAUSE_OPENERS = listOf(
        "how", "what", "which", "why", "when", "where", "who", "is", "are", "does", "do",
        "can", "tell me", "show me", "list", "give me",
        "hur", "vad", "vilka", "vilket", "varfor", "ar", "visa", "beratta",
        "wie", "was", "welche", "warum", "ist", "sind", "zeige",
        "como", "que", "cual", "por que", "es", "muestra",
        "comment", "quel", "quelle", "pourquoi", "est", "montre",
        "come", "cosa", "quale", "perche", "quanto",
        "hoe", "wat", "watter", "paano", "ano", "alin",
        "कैसे", "क्या", "कौन", "کیسے", "کیا", "如何", "什么", "哪个",
        // The elided Italian and Portuguese interrogative. Only "quale" was listed, and every
        // second clause is written "qual è …" / "qual é …".
        "qual",
        // Hindi writes its possessive as one word, so a second clause opens with the pronoun and
        // puts the interrogative at the end: "…और इसका गलनांक क्या है". Chinese does the same with
        // 它的. Neither could be reached by a leading question word or by a property linker.
        "इसका", "इसकी", "इनका", "इनकी", "उसका", "उसकी",
        "它的", "它们的"
    )

    /** Constructs where a conjunction is part of the phrase and must not be split. */
    private val PROTECTED = listOf("between", "from", "compare", "difference between", "vs", "versus")

    /** Shortest a clause can be and still carry a question. */
    private const val MIN_CLAUSE = 8

    /**
     * The same, for Chinese.
     *
     * Measured in characters, and a Han character carries roughly what a whole word does — 它的熔点
     * 是多少 is a complete question in seven characters. The Latin floor rejected every Chinese
     * second clause before it was ever examined.
     */
    private const val MIN_CLAUSE_HAN = 4

    private fun minClause(text: String): Int = if (isHan(text)) MIN_CLAUSE_HAN else MIN_CLAUSE

    private fun isHan(text: String): Boolean =
        text.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }

    /**
     * Words a second clause can open with that carry no meaning of their own.
     *
     * Stripped before judging the tail, so the marker neither hides the question behind it nor gets
     * mistaken for part of it. Discourse markers first, then the bare conjunctions that survive a
     * sentence-boundary split ("…of gold? and what about silver").
     */
    private val LEADING_CONNECTIVES: List<String> =
        Lexicon.DISCOURSE_MARKERS + listOf("and", "also", "plus", "och", "und", "y", "et", "e", "please", "then")

    /**
     * Linkers that tie a property to an element, in the languages the app ships.
     *
     * Their presence is what makes a tail with no question word still a question: "densitet av väte"
     * and "the density of iron" are complete asks. Matching a linker is a far cheaper test than
     * running the field and element resolvers, and it keeps this object pure — it is called from
     * `AiEngine` and from tests as `ClauseSplitter.split(query)`, with no resolvers to hand.
     */
    private val PROPERTY_LINKERS = listOf(
        "of", "for", "in",
        "av", "för", "for", "hos",
        "von", "des", "der", "vom",
        "de", "del", "de la", "du", "des",
        "di", "dell", "do", "da",
        "ng", "ka", "ki", "का", "की", "کا", "کی", "的"
    )

    /** What ends a question. After it anything may follow: "The density of gold? And silver?" */
    private val QUESTION_ENDS = listOf("? ", "؟ ", "？")

    private val SENTENCE_ENDS = listOf(". ", "! ", "; ", "\n", "۔ ", "। ", "。", "！", "；")

    /**
     * Words that open a question of its own wherever they stand, where "is" and "que" may go on with
     * the one before.
     */
    private val QUESTION_OPENERS = listOf(
        "how", "what", "why", "tell me", "show", "list", "give me", "explain", "describe", "define",
        "compare", "convert", "calculate", "balance",
        "hur", "vad", "varfor", "visa", "beratta", "forklara", "jamfor",
        "wie", "was", "warum", "zeig", "zeige", "erklare", "vergleiche",
        "como", "cual", "por que", "muestra", "explica", "compara",
        "comment", "quel", "quelle", "quels", "quelles", "pourquoi", "montre", "explique",
        "cosa", "qual e", "perche", "mostra", "spiega", "qual", "quais", "mostre",
        "hoe", "wat", "watter", "hoekom", "waarom", "wys",
        "paano", "ano ang", "bakit", "ipakita",
        "कैसे", "क्यों", "کیسے", "کیوں", "如何", "为什么", "什么", "怎么"
    )

    /**
     * These open a question after "and", but after a comma they may as well go on about what was said:
     * "gold, which is".
     */
    private val RELATIVE_OPENERS = listOf(
        "which", "when", "where", "who", "vilka", "vilket", "vilken", "nar", "var", "vem",
        "welche", "welcher", "welches", "wann", "wo", "wer", "cuando", "donde", "quien",
        "quand", "qui", "quando", "dove", "chi", "quale", "quali", "onde", "quem",
        "wanneer", "kailan", "sino", "alin"
    )

    private val FIRM_MARKS = (QUESTION_ENDS + SENTENCE_ENDS + listOf(", ", "，") + CONJUNCTIONS).distinct()

    /** The dash or number in front of an item of a list. */
    private val LIST_MARK = Regex("^(?:[-–•*]|[0-9]{1,2}[.)])\\s+")

    /** The questions in [query] in order, or null when it is one. */
    fun split(query: String): List<String>? = sentences(query).flatMap { clauses(it) }.takeIf { it.size > 1 }

    /** The parts that are questions of their own beyond doubt: sentences, and what follows "and what is". */
    fun sentences(query: String): List<String> = cutAll(query, firm = true)

    /** The parts of a sentence that "and" seems to join: "tell me about gold and the density of silver". */
    fun clauses(query: String): List<String> = cutAll(query, firm = false)

    /** Whether [text] puts a question or asks for something, rather than telling something. */
    fun asks(text: String): Boolean {
        val normalized = TextMatching.normalizeForLookup(text.trim())
        return endsWithAny(normalized, "?？؟") || opens(normalized) || Lexicon.DEFINITION_FRAMES.any { it in normalized }
    }

    private fun opens(normalized: String): Boolean =
        opensWith(normalized, CLAUSE_OPENERS) || opensWith(normalized, QUESTION_OPENERS) || opensWith(normalized, RELATIVE_OPENERS)

    /**
     * Whether [normalized] begins with one of [openers]. Chinese writes no space after the opener, so
     * requiring one meant 它的熔点是多少 — a complete second question — never counted as opening one.
     */
    private fun opensWith(normalized: String, openers: List<String>): Boolean = openers.any {
        normalized.startsWith(it) && (normalized.length == it.length || normalized[it.length] == ' ' || isHan(it))
    }

    private fun endsWithAny(text: String, marks: String): Boolean = text.isNotEmpty() && text.last() in marks

    private fun cutAll(query: String, firm: Boolean): List<String> {
        val parts = ArrayList<String>()
        var rest = LIST_MARK.replace(query.trim(), "")
        while (true) {
            val (head, tail) = cutOnce(rest, firm) ?: break
            parts.add(head)
            rest = tail
        }
        parts.add(rest)
        return parts.filter { it.isNotBlank() }
    }

    /** What stands before and after the first place where a new question begins, or null. */
    private fun cutOnce(query: String, firm: Boolean): Pair<String, String>? {
        // The clauses are cut from the original text so they keep their capitalisation, which the
        // formula parser and element resolver both rely on.
        val text = aligned(query)
        val least = minClause(query)
        for ((mark, at) in occurrences(text, if (firm) FIRM_MARKS else CONJUNCTIONS)) {
            val asked = mark in QUESTION_ENDS
            val head = query.substring(0, if (asked) at + 1 else at).trim()
            val tail = query.substring(at + mark.length).trim()
            val floor = if (asked || mark == "\n") 2 else least
            if (head.length < floor || tail.length < floor) continue

            val (asksFor, stripped) = withoutConnectives(LIST_MARK.replace(tail, ""))
            if (asksFor.isBlank()) continue

            val normalized = TextMatching.normalizeForLookup(asksFor)
            val begins = if (firm) startsAQuestion(mark, head, tail, normalized, stripped) else joinsAQuestion(head, normalized, stripped)
            if (begins) return head to asksFor
        }
        return null
    }

    private fun startsAQuestion(mark: String, head: String, tail: String, normalized: String, stripped: Boolean): Boolean {
        if (mark in QUESTION_ENDS) return true
        // A line that only wraps goes on with the one before.
        if (mark == "\n") return opens(normalized) || LIST_MARK.containsMatchIn(tail) || endsWithAny(head, ".:;!。：！")
        if (mark in SENTENCE_ENDS) return opens(normalized) || isHan(normalized) || readsAsAsk(normalized, stripped)
        if (!asks(head)) return false
        val comma = mark == ", " || mark == "，"
        return opensWith(normalized, QUESTION_OPENERS) || (!comma && opensWith(normalized, RELATIVE_OPENERS))
    }

    private fun joinsAQuestion(head: String, normalized: String, stripped: Boolean): Boolean {
        // A protecting construct only matters when it reaches across the conjunction, which means it
        // opened in the head: "compare gold and silver" and "between 1000 and 2000" must stay whole.
        // The same word in the tail is a new clause of its own — "…and how does it compare to lead" is
        // a second question, not a protected phrase.
        val before = TextMatching.normalizeForLookup(head)
        if (PROTECTED.any { TextMatching.containsWord(before, it) }) return false
        // A tail that names both a property and an element is a question whatever it opens with:
        // "densitet av väte" and "the density of iron" are complete asks with no question word.
        return opensWith(normalized, CLAUSE_OPENERS) || readsAsAsk(normalized, stripped)
    }

    /**
     * "additionally, how dense is it" without its first word, and whether there was one. A discourse
     * marker introduces a second question without being one, so it neither hides the question behind it
     * nor becomes part of it.
     */
    private fun withoutConnectives(text: String): Pair<String, Boolean> {
        var rest = text
        var stripped = false
        while (true) {
            val end = rest.indexOfFirst { it == ' ' || it == ',' }.let { if (it < 0) rest.length else it }
            val first = TextMatching.normalizeForLookup(rest.take(end)).trim(',')
            if (first !in LEADING_CONNECTIVES) return rest to stripped
            rest = rest.substring(end).trimStart(' ', ',')
            stripped = true
        }
    }

    /**
     * [text] as the lookups read it, letter for letter, so that a place in it is the same place in the
     * text. Normalising it whole can change its length: "außerdem" folds to "ausserdem".
     */
    private fun aligned(text: String): String = buildString(text.length) {
        for (c in text) {
            // Half of an emoji cannot be normalised on its own.
            val normalized = if (c.isSurrogate()) "" else TextMatching.normalizeForLookup(c.toString())
            append(if (normalized.length == 1) normalized[0] else c)
        }
    }

    /**
     * Every place a mark stands in the text, earliest first.
     *
     * *Every* place, not the first per mark. Italian and Portuguese normalise their copula "è"/"é" to
     * the same letter as their conjunction "e", so "qual è il numero atomico del ferro **e** qual è il
     * suo punto di fusione" contains " e " twice — and the first one is four characters in, below the
     * minimum clause length.
     */
    private fun occurrences(text: String, marks: List<String>): List<Pair<String, Int>> {
        val found = ArrayList<Pair<String, Int>>()
        for (mark in marks) {
            var at = text.indexOf(mark)
            while (at >= 0) {
                found.add(mark to at)
                at = text.indexOf(mark, at + 1)
            }
        }
        return found.sortedBy { it.second }
    }

    /**
     * Whether a clause with no question word still reads as an ask.
     *
     * Requires a property linker and something on both sides of it, which is the shape of
     * "densitet av väte" and "the density of iron". A bare continuation — "…and silver" — has no
     * linker and stays joined, which is what the protected-construct rules depend on. A stripped
     * marker is itself strong evidence of a second question, so [lenient] takes any two words:
     * "…och dessutom dess densitet".
     */
    private fun readsAsAsk(normalized: String, lenient: Boolean): Boolean {
        val tokens = TextMatching.splitQueryTokens(normalized)
        if (lenient) return tokens.size >= 2
        if (tokens.size < 3) return false
        val linkerAt = tokens.indexOfFirst { it in PROPERTY_LINKERS }
        return linkerAt > 0 && linkerAt < tokens.size - 1
    }
}
