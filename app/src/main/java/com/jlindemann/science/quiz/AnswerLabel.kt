package com.jlindemann.science.quiz

// Only a hyphen between words. Before a digit it is a minus sign ("-38.83 (°C)") or a range ("160-350 (MPa)").
private val WORD_HYPHEN = Regex("-(?!\\d)")

/** One spelling for answers that the data writes in several ways. Gives "" for a missing value ("---"). */
internal fun normalizeLabel(label: String): String {
    return label.trim()
        .replace(WORD_HYPHEN, " ")
        .replace(Regex("\\bmetals\\b", RegexOption.IGNORE_CASE), "Metal")
        .replace(Regex("\\bmetal\\b", RegexOption.IGNORE_CASE), "Metal")
        .replace(Regex("\\s+"), " ")
        .trim()
        .split(" ")
        .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
}
