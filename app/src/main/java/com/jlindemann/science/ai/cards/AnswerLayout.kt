package com.jlindemann.science.ai.cards

import com.jlindemann.science.ai.chat.ElementTile

/** A stretch of an answer, and the visuals that stand after it: drawn in a row when there are several. */
data class AnswerPiece(val text: String, val tiles: List<ElementTile>, val cards: List<ChatCard>)

/**
 * Where the visuals of an answer stand.
 *
 * An answer about several things has several cards. Each has the place in the text it belongs after,
 * as its argument `at` (in UTF-16 units); those in one place are drawn in a row. A card without one
 * stands after the whole text, as every card did before.
 */
object AnswerLayout {

    /** The argument of a card that holds its place. */
    const val PLACE_ARG = "at"

    /** [text] cut where its visuals stand, in order. Without any it is one piece. */
    fun layOut(text: String, cards: List<ChatCard>, tiles: List<ElementTile> = emptyList()): List<AnswerPiece> {
        val placedTiles = tiles.groupBy { (it.at ?: text.length).coerceAtMost(text.length) }
        val placedCards = cards.groupBy { (it.place() ?: text.length).coerceAtMost(text.length) }
        val pieces = ArrayList<AnswerPiece>()
        var from = 0
        for (at in (placedTiles.keys + placedCards.keys).sorted()) {
            pieces.add(AnswerPiece(text.substring(from, at).trim(), placedTiles[at].orEmpty(), placedCards[at].orEmpty()))
            from = at
        }
        val rest = text.substring(from).trim()
        if (rest.isNotEmpty() || pieces.isEmpty()) pieces.add(AnswerPiece(rest, emptyList(), emptyList()))
        return pieces
    }
}

/** This card after the first [at] characters of the text. */
fun ChatCard.at(at: Int): ChatCard = copy(args = args + (AnswerLayout.PLACE_ARG to at.toString()))

/** The place of this card in the text, or null after all of it. */
fun ChatCard.place(): Int? = args[AnswerLayout.PLACE_ARG]?.toIntOrNull()?.takeIf { it >= 0 }

/** An answer put together from others, whose cards keep their places. */
class AnswerAssembly {

    private val builder = StringBuilder()
    private val placed = ArrayList<ChatCard>()
    private val placedTiles = ArrayList<ElementTile>()

    val text: String get() = builder.toString()
    val cards: List<ChatCard> get() = placed
    val tiles: List<ElementTile> get() = placedTiles

    /**
     * Adds [body] as a paragraph of its own.
     *
     * @param heading how much of the body is the heading it was given here. Its own headings after that
     * are lines in bold, so that they read as below it.
     */
    fun add(body: String, cards: List<ChatCard>, tile: ElementTile? = null, heading: Int? = null) {
        if (builder.isNotEmpty()) builder.append("\n\n")
        var from = 0
        fun copy(to: Int) {
            val piece = body.substring(from, to)
            val kept = if (heading == null) piece.length else (heading - from).coerceIn(0, piece.length)
            builder.append(piece, 0, kept).append(HEADING.replace(piece.substring(kept)) { "**${it.groupValues[1]}**" })
            from = to
        }
        for ((card, at) in cards.map { it to (it.place() ?: body.length).coerceAtMost(body.length) }.sortedBy { it.second }) {
            copy(at)
            if (placed.none { isSame(it, card) }) placed.add(card.at(builder.length))
        }
        copy(body.length)
        if (tile != null) placedTiles.add(tile.copy(at = builder.length))
    }

    private fun isSame(a: ChatCard, b: ChatCard): Boolean =
        a.kind == b.kind && a.elementKey == b.elementKey && a.args["field"] == b.args["field"] && a.args["keys"] == b.args["keys"]

    private companion object {
        val HEADING = Regex("^### (.+)$", RegexOption.MULTILINE)
    }
}
