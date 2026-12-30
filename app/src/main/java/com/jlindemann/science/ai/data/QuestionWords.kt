package com.jlindemann.science.ai.data

import com.jlindemann.science.ai.nlu.Lexicon
import com.jlindemann.science.ai.retrieval.TextMatching

/**
 * What a question asks, as a set of its meaningful words, so that "What's the difference between ionic
 * and covalent bonds?" and "ionic vs covalent bond" are one question. The web's `questionWords` and
 * the Windows app's `QuestionWords` must read alike.
 */
internal object QuestionWords {

    /**
     * Words a question can be asked with or without, dropped before two questions are compared. "Why"
     * and "how" stay, and so does "it": "what is its density" asks about the element before, not what
     * density is.
     */
    private val FILLERS = (
        "s re t a an the of is are was were be do does did to in on at for and or what whats which who " +
        "whom when where can could would should will shall may might must i me my you your we our there " +
        "here so then as by with from into about tell explain describe please mean means meaning meant " +
        "definition define exactly actually simply basically simple word words term terms give some any " +
        "know want hey ok have has"
        ).split(' ').toHashSet()

    /** Wordings that ask the same. */
    private val SAME = mapOf(
        "dont" to "don", "doesnt" to "doesn", "isnt" to "isn", "aluminum" to "aluminium",
        "sulphur" to "sulfur", "cesium" to "caesium", "colour" to "color", "colored" to "color",
        "coloured" to "color", "gases" to "gas", "batteries" to "battery", "different" to "difference",
        "differ" to "difference", "differs" to "difference", "vs" to "difference", "versus" to "difference",
        "compare" to "difference", "compared" to "difference", "skillnad" to "difference",
        "skillnaden" to "difference", "comparison" to "difference", "distinguish" to "difference",
        "distinction" to "difference", "differentiate" to "difference", "calculated" to "calculate",
        "find" to "calculate", "determine" to "calculate", "compute" to "calculate", "work" to "calculate",
        "figure" to "calculate"
    )

    /**
     * The words of [language] a listed question is compared without, null for English. "Why", "how
     * many" and "it" say too much to drop: "how many elements are there" is not "what is an element".
     */
    fun stopwords(language: String): Set<String>? {
        if (language == "en") return null
        val kept = (Lexicon.WHY_WORDS + Lexicon.ANAPHORS + Lexicon.COUNT).flatMap { it.split(' ') }.toHashSet()
        return Lexicon.STOPWORDS[language].orEmpty().filterNot { it in kept }.toHashSet()
    }

    /** The question split into words, folded. */
    fun split(text: String): List<String> = TextMatching.splitQueryTokens(TextMatching.normalizeForLookup(text))

    /** @param stopwords the language's own, or null for English, whose plurals are read as singulars */
    fun of(words: List<String>, stopwords: Set<String>?): Set<String> {
        val out = HashSet<String>()
        for (word in words) {
            if (word in FILLERS || stopwords?.contains(word) == true) continue
            out.add(SAME[word] ?: if (stopwords == null) singular(word) else word)
        }
        if ("difference" in out) out.removeAll(setOf("between", "mellan", "how"))
        if ("calculate" in out) out.removeAll(setOf("how", "out"))
        return out
    }

    private fun singular(word: String): String {
        val one = if (word.length > 3 && word.endsWith('s') && !word.endsWith("ss")) word.dropLast(1) else word
        val read = one.replace("isation", "ization")
        return SAME[read] ?: read
    }
}
