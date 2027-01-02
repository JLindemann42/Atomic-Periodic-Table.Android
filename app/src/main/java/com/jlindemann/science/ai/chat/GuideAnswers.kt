package com.jlindemann.science.ai.chat

import com.google.gson.JsonParser
import com.jlindemann.science.learn.LearnBlock
import com.jlindemann.science.learn.LearnEntry
import org.jsoup.Jsoup
import java.text.Normalizer

/**
 * One question a guide asks its reader, with its answer.
 *
 * @property kind [ASK] for a question the guide suggests asking Ask Atomic, answered from
 *   `assets/learn/guide_answers.json`; [QUIZ] for one of its multiple choice questions, answered by the right option
 * @property entryId the guide's [LearnEntry.id], for the chip that opens it
 */
data class GuideQuestion(val kind: String, val question: String, val answer: String, val entryId: String, val title: String) {
    companion object {
        const val ASK = "ask"
        const val QUIZ = "quiz"
    }
}

/**
 * Ask Atomic and the guides: the questions the guides put to their readers, answered (as the web panel does,
 * `ai-guides.js`).
 *
 * - What a guide suggests asking under its "Ask Atomic" heading is answered from the curated answers, and its
 *   "Check yourself" questions with the right option of their answer key.
 * - A question matches only when it says the same thing: nearly the same words, and never other elements or other
 *   numbers, so "How many valence electrons does nitrogen have?" is not answered with oxygen's.
 *
 * The guides are in English, so their answers are too; what Ask Atomic says around them is translated.
 * Platform-free, so the corpus harness can hold it.
 */
class GuideAnswers(questions: List<GuideQuestion>) {

    private class Indexed(
        val question: GuideQuestion, val words: Set<String>, val elements: Set<String>, val numbers: Set<String>, val refersBack: Boolean
    )

    private val index = questions.map { question ->
        val words = tokens(question.question)
        Indexed(
            question, words.toSet(), words.filter { it in ELEMENTS }.toSet(), words.filter { it.any(Char::isDigit) }.toSet(),
            REFERS_BACK.containsMatchIn(question.question)
        )
    }

    val size: Int get() = index.size

    /** The guide question [message] asks, if any: Dice overlap of the meaningful words, with the same elements and numbers. */
    fun match(message: String): GuideQuestion? {
        val words = tokens(message)
        if (words.isEmpty()) return null
        val set = words.toSet()
        val elements = set.filter { it in ELEMENTS }.toSet()
        val numbers = set.filter { it.any(Char::isDigit) }.toSet()
        val refersBack = REFERS_BACK.containsMatchIn(message)
        var best: GuideQuestion? = null
        var bestScore = 0.0
        for (entry in index) {
            if (elements != entry.elements || numbers != entry.numbers) continue
            if (refersBack && !entry.refersBack) continue
            // "What is an acid and a base" is not "Is ammonia an acid or a base?".
            if (set.size < 3 && elements.isEmpty() && entry.words.size > set.size) continue
            val both = set.count { it in entry.words }
            val score = 2.0 * both / (set.size + entry.words.size) + if (entry.question.kind == GuideQuestion.ASK) 0.001 else 0.0
            if (score > bestScore) {
                best = entry.question
                bestScore = score
            }
        }
        return best.takeIf { bestScore >= THRESHOLD }
    }

    companion object {

        /** The answers file in the app's assets. */
        const val ASSET = "learn/guide_answers.json"

        /** What a curated answer says when the engine answers that question from its own data. */
        private const val ENGINE = "@engine"

        private const val THRESHOLD = 0.72

        /** "What is its density?" asks about what the chat is on, and is not "What is density?". */
        private val REFERS_BACK = Regex("\\b(?:it|its|they|them|their)\\b", RegexOption.IGNORE_CASE)

        /**
         * The questions the [guides] ask: those they suggest for Ask Atomic that [curated] answers, and their quiz
         * questions. A suggested question without an answer is left to the rest of Ask Atomic.
         */
        fun build(guides: List<LearnEntry>, curated: Map<String, String>): GuideAnswers {
            val answers = curated.mapKeys { key(it.key) }
            val questions = ArrayList<GuideQuestion>()
            for (guide in guides.filter { it.isGuide }) {
                for (block in guide.sections.flatMap { it.blocks }) {
                    when (block.type) {
                        LearnBlock.ASK -> for (question in block.options.orEmpty()) {
                            val answer = answers[key(question)] ?: continue
                            if (answer != ENGINE) questions.add(GuideQuestion(GuideQuestion.ASK, question, answer, guide.id, guide.title))
                        }
                        LearnBlock.QUIZ -> {
                            val right = block.options?.getOrNull(block.correct ?: -1) ?: continue
                            val question = text(block.question ?: continue)
                            if (question.isNotEmpty()) questions.add(GuideQuestion(GuideQuestion.QUIZ, question, text(right), guide.id, guide.title))
                        }
                    }
                }
            }
            return GuideAnswers(questions)
        }

        /** The curated answers, by question, from the file at [ASSET]. Keys starting with `_` are notes. */
        fun curated(json: String): Map<String, String> =
            JsonParser.parseString(json).asJsonObject.entrySet()
                .filter { !it.key.startsWith("_") && it.value.isJsonPrimitive }
                .associate { it.key to it.value.asString }

        private fun text(html: String): String = Jsoup.parse(html).text().trim()

        /** How a question is looked up in the curated answers: case, quotes and spacing aside. */
        private fun key(question: String): String = question.lowercase()
            .replace(Regex("[’‘]"), "'").replace(Regex("[“”\"]"), "").replace(Regex("\\s+"), " ").trim()

        /** The meaningful words, plurals as singulars and -ing as the word, on both sides alike. */
        fun tokens(text: String): List<String> {
            val plain = Normalizer.normalize(GuideMaths.plainDigits(text.lowercase()), Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
                .replace(Regex("[’‘`´]"), "'")
                .replace(Regex("'s\\b"), "")
                .replace("'", "")
            return plain.split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { it.isNotEmpty() && it !in STOP }
                .map { word ->
                    when {
                        // "Phosphorus" is no plural.
                        word in ELEMENTS -> word
                        word.length > 6 && word.endsWith("ing") -> word.dropLast(3)
                        word.length > 4 && Regex("[^s]s$").containsMatchIn(word) -> word.dropLast(1)
                        else -> word
                    }
                }
        }

        // "Why" and "how" stay: "Why must equations be balanced?" is not "Which equation is balanced?".
        private val STOP = ("a an the of is are was were be do does did to in on at for and or it its this that these " +
            "those what which who whom when where can could would should will shall may might must i me my you your we " +
            "our they their there here so than then as by with from into about tell explain please one mean means " +
            "meaning meant definition define").split(' ').toSet()

        private val ELEMENTS = ("hydrogen helium lithium beryllium boron carbon nitrogen oxygen fluorine neon sodium " +
            "magnesium aluminium aluminum silicon phosphorus sulfur sulphur chlorine argon potassium calcium scandium " +
            "titanium vanadium chromium manganese iron cobalt nickel copper zinc gallium germanium arsenic selenium " +
            "bromine krypton rubidium strontium yttrium zirconium niobium molybdenum technetium ruthenium rhodium " +
            "palladium silver cadmium indium tin antimony tellurium iodine xenon caesium cesium barium lanthanum cerium " +
            "praseodymium neodymium promethium samarium europium gadolinium terbium dysprosium holmium erbium thulium " +
            "ytterbium lutetium hafnium tantalum tungsten rhenium osmium iridium platinum gold mercury thallium lead " +
            "bismuth polonium astatine radon francium radium actinium thorium protactinium uranium neptunium plutonium " +
            "americium curium berkelium californium einsteinium fermium mendelevium nobelium lawrencium rutherfordium " +
            "dubnium seaborgium bohrium hassium meitnerium darmstadtium roentgenium copernicium nihonium flerovium " +
            "moscovium livermorium tennessine oganesson").split(' ').toSet()
    }
}
