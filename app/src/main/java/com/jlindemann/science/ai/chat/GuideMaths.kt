package com.jlindemann.science.ai.chat

import com.jlindemann.science.R
import com.jlindemann.science.ai.core.StringProvider
import java.math.BigDecimal
import java.math.MathContext
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * Maths, as the mathematics guides ask it (as the web panel does, `ai-guides.js`): arithmetic in the order of
 * operations, powers, roots, fractions as decimals, rounding, substitution and equations in one unknown
 * ("Solve 5x = 35"). Only a message that is nothing but the sum is taken: "2 + 2", "What is 3/4 as a decimal?";
 * anything with words or other letters in it is left to the rest of Ask Atomic.
 */
object GuideMaths {

    private val PERCENT_OF = Regex(
        "^ (?:what is |what's |whats |calculate |work out |how much is |find )?(\\d+(?:[.,]\\d+)?) ?" +
            "(?:%|percent|per cent|procent|prozent|por ciento|pour cent|per cento|por cento|persent|porsiyento) " +
            "(?:of|av|von|de|di|van|ng) (\\d+(?:[.,]\\d+)?) $"
    )
    private const val SUBSCRIPTS = "₀₁₂₃₄₅₆₇₈₉"
    private const val SUPERSCRIPTS = "⁰¹²³⁴⁵⁶⁷⁸⁹"

    /** Subscript and superscript digits as digits: how the formulas in the guides are typed elsewhere. */
    fun plainDigits(text: String): String = buildString(text.length) {
        for (c in text) {
            val sub = SUBSCRIPTS.indexOf(c)
            val sup = SUPERSCRIPTS.indexOf(c)
            append(
                when {
                    sub >= 0 -> '0' + sub
                    sup >= 0 -> '0' + sup
                    else -> c
                }
            )
        }
    }

    /** Subscript digits as digits and arrows as "->", so "Balance Fe + O₂ → Fe₂O₃" reads as it is typed. */
    fun plainFormula(text: String): String = buildString(text.length) {
        for (c in text) {
            val sub = SUBSCRIPTS.indexOf(c)
            append(if (sub >= 0) '0' + sub else c)
        }
    }.replace(Regex("\\s*[→⟶⇒]\\s*"), " -> ")

    /** The answer to [message], when it is a sum; null for anything else. */
    fun answer(message: String, strings: StringProvider): String? {
        val locale = Locale.forLanguageTag(strings.language)
        var q = " " + message.lowercase().replace(Regex("[?!]"), " ").replace(Regex("\\s+"), " ").trim() + " "

        // Rounding: "Round 12.47 to one decimal place".
        Regex(" round (-?\\d+(?:[.,]\\d+)?) to (?:(\\d+|one|two|three|four) decimal places?|(?:the )?nearest whole number) ")
            .find(q)?.let { round ->
                val places = round.groupValues[2].let { WORDS[it] ?: it.toIntOrNull() ?: 0 }
                val value = number(round.groupValues[1])
                val scale = 10.0.pow(places)
                val rounded = (value * scale).roundToLong() / scale
                return strings.get(
                    R.string.ai_math_rounded, show(value, locale) ?: return null, places,
                    String.format(Locale.US, "%.${places}f", rounded)
                )
            }

        // "If y = 4, what is 3y?"
        Regex(" if ([a-z]) = (-?\\d+(?:[.,]\\d+)?)[, ]+(?:what is|find|calculate) (.+?) $").find(q)?.let { sub ->
            val letter = sub.groupValues[1]
            val given = number(sub.groupValues[2])
            val expression = sub.groupValues[3]
            return try {
                val value = evaluate(expression.replace(letter, "x").replace(Regex("=\\s*$"), ""), given)
                strings.get(
                    R.string.ai_math_substituted, letter, show(given, locale) ?: return null, expression.trim(),
                    show(value, locale) ?: return null
                )
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        // "25% of 80", "what is 15 percent of 200".
        PERCENT_OF.find(q)?.let { share ->
            val part = number(share.groupValues[1])
            val whole = number(share.groupValues[2])
            return show(part / 100 * whole, locale)?.let { "**${show(part, locale)}% × ${show(whole, locale)} = $it**" }
        }

        // Words for the signs.
        q = q.replace(Regex(" (?:to the power of|raised to(?: the power of)?) "), " ^ ")
            .replace(" squared ", " ^2 ").replace(" cubed ", " ^3 ")
            .replace(Regex(" (?:the )?square root of "), " √")
            .replace(Regex(" times | multiplied by "), " × ")
            .replace(Regex(" divided by | over "), " ÷ ")
            .replace(" plus ", " + ").replace(" minus ", " − ")
        val decimal = q.contains(" as a decimal ")
        q = q.replaceFirst(" as a decimal ", " ")
            .replace(Regex("\\.\\s*$"), "")
            .replaceFirst(Regex("^ (?:how (?:do|can) (?:i|you) solve|what is|what's|whats|calculate|work out|evaluate|how much is|solve(?: for x)?|find x in|find) "), " ")
            .replace(Regex(" =\\s*$"), " ")
            .trim()

        // An equation in one unknown (the letter is x, y, n or a, as the guides write them).
        val letters = q.filter { it in 'a'..'z' }.toSet()
        if ('=' in q && letters.size == 1 && letters.first() in "xyna" && q.any(Char::isDigit)) {
            val sides = q.split('=')
            if (sides.size != 2 || sides[1].isBlank()) return null
            val letter = letters.first().toString()
            val left = sides[0].replace(letter, "x")
            val right = sides[1].replace(letter, "x")
            return try {
                val f = { x: Double -> evaluate(left, x) - evaluate(right, x) }
                val f0 = f(0.0)
                val slope = f(1.0) - f0
                if (!slope.isFinite() || abs(slope) < 1e-12 || abs(f(2.0) - f0 - 2 * slope) > 1e-9) return null
                val x = -f0 / slope
                strings.get(
                    R.string.ai_math_solved, letter, show(x, locale) ?: return null,
                    "${sides[0].trim()} = ${sides[1].trim()}", show(evaluate(right, x), locale) ?: return null
                )
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        // Plain arithmetic: nothing but numbers and signs, and at least one sign (a bare number is not a question).
        if (letters.isNotEmpty() || q.none(Char::isDigit)) return null
        if (!Regex("[-+−×*·/÷^√⁰¹²³⁴⁵⁶⁷⁸⁹()]").containsMatchIn(q.removePrefix("-"))) return null
        if (!Regex("^[\\d\\s.,+\\-−–×*·/÷:^√⁰¹²³⁴⁵⁶⁷⁸⁹()]+$").matches(q)) return null
        return try {
            val value = evaluate(q)
            val result = show(value, locale) ?: return null
            val shown = q.replace(Regex("\\s+"), " ").replace('*', '×')
                .replace(Regex("\\s*\\^\\s*(-?\\d+)")) { power ->
                    power.groupValues[1].map { if (it == '-') '⁻' else SUPERSCRIPTS[it - '0'] }.joinToString("")
                }
            if (decimal) strings.get(R.string.ai_math_decimal, shown, result) else "**$shown = $result**"
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private val WORDS = mapOf("one" to 1, "two" to 2, "three" to 3, "four" to 4)

    private fun number(text: String): Double = text.replace(',', '.').toDouble()

    /** Ten significant digits, at most nine decimals, in the reader's way of writing numbers; null for no number. */
    private fun show(value: Double, locale: Locale): String? {
        if (!value.isFinite()) return null
        val rounded = BigDecimal(value).round(MathContext(10))
        val format = NumberFormat.getNumberInstance(locale).apply {
            maximumFractionDigits = 9
            isGroupingUsed = false
        }
        return format.format(rounded).replace(Regex("^-"), "−")
    }

    /**
     * Arithmetic with x standing for a number: + − × ÷, powers (^ or ²), √, brackets and "5x" for 5 × x.
     *
     * @throws IllegalArgumentException for anything that is not a sum
     */
    fun evaluate(source: String, x: Double? = null): Double {
        val s = source
            .replace(Regex("[⁰¹²³⁴⁵⁶⁷⁸⁹]+")) { "^" + plainDigits(it.value) }
            .replace(Regex("[−–]"), "-").replace(Regex("[×·*]"), "*").replace(Regex("[÷:]"), "/")
            .replace(Regex("\\s+"), "")
        return Sum(s, x).run()
    }

    private class Sum(private val s: String, private val x: Double?) {
        private var i = 0
        private fun peek(): Char? = s.getOrNull(i)

        fun run(): Double {
            val value = sum()
            require(i == s.length) { "rest" }
            return value
        }

        private fun primary(): Double {
            when (peek()) {
                '(' -> {
                    i++
                    val value = sum()
                    require(peek() == ')') { "bracket" }
                    i++
                    return value
                }
                '√' -> {
                    i++
                    return sqrt(power())
                }
                'x' -> {
                    i++
                    return x ?: throw IllegalArgumentException("x")
                }
            }
            val match = Regex("^\\d+(?:[.,]\\d+)?").find(s.substring(i)) ?: throw IllegalArgumentException("number")
            i += match.value.length
            return match.value.replace(',', '.').toDouble()
        }

        private fun power(): Double {
            val base = primary()
            if (peek() == '^') {
                i++
                return base.pow(unary())
            }
            return base
        }

        private fun unary(): Double = when (peek()) {
            '-' -> { i++; -unary() }
            '+' -> { i++; unary() }
            else -> power()
        }

        private fun product(): Double {
            var value = unary()
            while (true) {
                when (peek()) {
                    '*' -> { i++; value *= unary() }
                    '/' -> { i++; value /= unary() }
                    '(', 'x', '√' -> value *= unary()
                    else -> return value
                }
            }
        }

        private fun sum(): Double {
            var value = product()
            while (true) {
                when (peek()) {
                    '+' -> { i++; value += product() }
                    '-' -> { i++; value -= product() }
                    else -> return value
                }
            }
        }
    }
}
