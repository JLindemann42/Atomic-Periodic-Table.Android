package com.jlindemann.science.ai.chat

/**
 * The structured parts of a reply that the chat draws as graphics rather than as text, as the web
 * panel does (`ai.js`: `options`, `card`): a quiz question with tappable answers, the verdict on the
 * last pick with its XP, the score at the end of a run, and the element tile of an overview.
 *
 * The reply's text still says all of it, so a host that draws none of this — the widget, the share
 * image, a chat restored from history — loses nothing but the pictures.
 */

/** How the last pick in a quiz run was judged. */
enum class QuizVerdict { RIGHT, WRONG }

/**
 * One step of a quiz run, as the chat draws it.
 *
 * @property lead what is said before the question: the run's intro, or empty
 * @property verdict how the previous pick was judged, or null on the first question
 * @property verdictText that judgement in words, "✨ Right! **+10 XP**."
 * @property gainedXp the XP the previous pick earned
 * @property index the question shown, from 0; equal to [total] once the run is over
 * @property question the question, or null once the run is over
 * @property options the answers to pick from; empty once the run is over
 * @property answer the right option, revealed only after the pick
 * @property correct right answers so far
 * @property xp XP earned so far in this run
 * @property summary the closing line once the run is over ("That's the quiz: 4 of 5 right"), else null
 * @property answered how many questions were answered, which is less than [total] for a stopped run
 */
data class QuizView(
    val lead: String,
    val verdict: QuizVerdict?,
    val verdictText: String?,
    val gainedXp: Int,
    val index: Int,
    val total: Int,
    val question: String?,
    val options: List<String>,
    val answer: String?,
    val correct: Int,
    val xp: Int,
    val summary: String?,
    val answered: Int
) {
    val finished: Boolean get() = summary != null
    val asking: Boolean get() = !finished && question != null && options.isNotEmpty()
}

/**
 * The element an overview is about, as the periodic-table tile the web panel puts beside it.
 *
 * @property series the [com.jlindemann.science.ai.data.SeriesId] name, which picks the tile colour
 * @property facts short lines under the name: "Atomic number 79 · 196.97 u · Solid"
 */
data class ElementTile(
    val key: String,
    val atomicNumber: Int,
    val symbol: String,
    val name: String,
    val series: String,
    val seriesLabel: String,
    val facts: List<String>,
    /** Where it stands in an answer to several questions (see [com.jlindemann.science.ai.cards.AnswerLayout]); null with the whole text. */
    val at: Int? = null
)

/**
 * String forms of [QuizView] and [ElementTile] for [com.jlindemann.science.model.ChatMessage], in
 * the style of `ChatCardCodec`: control characters between fields, so `@Parcelize` needs no writer
 * and a malformed value decodes to null rather than throwing.
 */
object RichReplyCodec {

    private const val FIELD = '\u001F'
    private const val LIST = '\u001D'
    private const val NEXT = '\u001E'

    private fun clean(s: String?): String = s.orEmpty().filter { it != FIELD && it != LIST && it != '\u001E' }

    fun encode(view: QuizView?): String? {
        view ?: return null
        return listOf(
            "Q",
            clean(view.lead),
            view.verdict?.name.orEmpty(),
            clean(view.verdictText),
            view.gainedXp.toString(),
            view.index.toString(),
            view.total.toString(),
            clean(view.question),
            view.options.joinToString(LIST.toString()) { clean(it) },
            clean(view.answer),
            view.correct.toString(),
            view.xp.toString(),
            if (view.summary == null) "" else "1" + clean(view.summary),
            view.answered.toString()
        ).joinToString(FIELD.toString())
    }

    fun decodeQuiz(encoded: String?): QuizView? {
        if (encoded.isNullOrBlank()) return null
        val p = encoded.split(FIELD)
        if (p.size < 14 || p[0] != "Q") return null
        return runCatching {
            QuizView(
                lead = p[1],
                verdict = p[2].takeIf { it.isNotEmpty() }?.let { QuizVerdict.valueOf(it) },
                verdictText = p[3].takeIf { it.isNotEmpty() },
                gainedXp = p[4].toInt(),
                index = p[5].toInt(),
                total = p[6].toInt(),
                question = p[7].takeIf { it.isNotEmpty() },
                options = if (p[8].isEmpty()) emptyList() else p[8].split(LIST),
                answer = p[9].takeIf { it.isNotEmpty() },
                correct = p[10].toInt(),
                xp = p[11].toInt(),
                summary = p[12].takeIf { it.startsWith("1") }?.substring(1),
                answered = p[13].toInt()
            )
        }.getOrNull()
    }

    fun encode(tile: ElementTile?): String? {
        tile ?: return null
        return listOfNotNull(
            "T", clean(tile.key), tile.atomicNumber.toString(), clean(tile.symbol), clean(tile.name),
            clean(tile.series), clean(tile.seriesLabel), tile.facts.joinToString(LIST.toString()) { clean(it) }, tile.at?.toString()
        ).joinToString(FIELD.toString())
    }

    /** Tiles one after another. What reads only one, as earlier versions do, reads the first. */
    fun encodeTiles(tiles: List<ElementTile>): String? =
        if (tiles.isEmpty()) null else tiles.joinToString("$FIELD$NEXT") { encode(it)!! }

    /** The tiles of a message, from the form of one or of several. */
    fun decodeTiles(encoded: String?): List<ElementTile> =
        if (encoded.isNullOrBlank()) emptyList() else encoded.split(NEXT).mapNotNull { decodeTile(it) }

    fun decodeTile(encoded: String?): ElementTile? {
        if (encoded.isNullOrBlank()) return null
        val p = encoded.split(FIELD)
        if (p.size < 8 || p[0] != "T") return null
        return runCatching {
            ElementTile(
                p[1], p[2].toInt(), p[3], p[4], p[5], p[6],
                if (p[7].isEmpty()) emptyList() else p[7].split(LIST), p.getOrNull(8)?.toIntOrNull()
            )
        }.getOrNull()
    }
}
