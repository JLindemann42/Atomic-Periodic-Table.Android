package com.jlindemann.science.utils

import org.json.JSONObject

/** Reads the element data's texts. Where a value is missing the data holds null, which `optString` writes as "null". */
object ElementText {

    /** What the pages write where there is no value. */
    const val ABSENT = "---"

    /** [value] as text, or [absent] where it is missing. Darmstadtium's lattice constants are the text "null". */
    fun of(value: Any?, absent: String = ABSENT): String =
        value?.toString()?.takeUnless { it == "null" } ?: absent

    /** [value] with the year of its figure, "China (2025)", or alone where either is missing. */
    fun withYear(value: String, year: String): String =
        if (value == ABSENT || year == ABSENT) value else "$value ($year)"

    fun of(json: JSONObject, key: String, absent: String = ABSENT): String = of(json.opt(key), absent)
}
