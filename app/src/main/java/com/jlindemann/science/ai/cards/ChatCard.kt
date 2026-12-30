package com.jlindemann.science.ai.cards

import com.jlindemann.science.ai.compose.readStoredName
import com.jlindemann.science.ai.compose.storedName

/** A visual an answer can carry alongside its text. */
enum class ChatCardKind {
    ELECTRON_SHELL, CRYSTAL_STRUCTURE, EMISSION_SPECTRUM, POISSON_BAND,
    NFPA_DIAMOND, IONIZATION_SERIES, ISOTOPE_DECAY, ABUNDANCE,

    /** A field across a period, group or series, as a line (roadmap 2.3). */
    TREND_LINE,

    /** A field over the whole table, as a mini periodic table shaded by value (roadmap 2.3). */
    HEAT_MAP
}

data class ChatCard(
    val kind: ChatCardKind,
    val elementKey: String,
    val title: String,
    val args: Map<String, String> = emptyMap()
)

object ChatCardCodec {

    private const val FIELD = ''
    private const val PAIR = ''

    /** Between cards. */
    private const val CARD = '\u001D'

    private const val PLACE = AnswerLayout.PLACE_ARG + "="

    /** Both spellings of every kind, for [kindOf]. */
    private val KINDS = ChatCardKind.values().flatMap { listOf(it.storedName() to it, it.name to it) }.toMap()

    fun encode(card: ChatCard?): String? {
        if (card == null) return null
        val args = card.args.entries.joinToString(PAIR.toString()) { "${it.key}=${it.value}" }
        return listOf(card.kind.storedName(), sanitise(card.elementKey), sanitise(card.title), args)
            .joinToString(FIELD.toString())
    }

    fun decode(encoded: String?): ChatCard? {
        if (encoded.isNullOrBlank()) return null
        val parts = encoded.split(FIELD)
        if (parts.size < 3) return null
        val kind = readStoredName<ChatCardKind>(parts[0]) ?: return null
        val key = parts[1].takeIf { it.isNotBlank() } ?: return null
        val args = parts.getOrNull(3)
            ?.takeIf { it.isNotBlank() }
            ?.split(PAIR)
            ?.mapNotNull { pair ->
                val at = pair.indexOf('=')
                if (at <= 0) null else pair.substring(0, at) to pair.substring(at + 1)
            }
            ?.toMap()
            .orEmpty()
        return ChatCard(kind, key, parts[2], args)
    }

    /**
     * Cards one after another. What reads only one, as earlier versions do, reads the first: the pair
     * separator in front of the card separator ends its last argument.
     */
    fun encodeAll(cards: List<ChatCard>): String? =
        if (cards.isEmpty()) null else cards.joinToString("$PAIR$CARD") { encode(it)!! }

    /** The cards of a message, from the form of one or of several; those that are unknown are left out. */
    fun decodeAll(encoded: String?): List<ChatCard> =
        if (encoded.isNullOrBlank()) emptyList() else encoded.split(CARD).mapNotNull { decode(it) }

    /**
     * The card kind alone, without decoding the rest.
     *
     * `getItemViewType` is called for every visible row on every layout pass, so it should not pay
     * for a full decode just to choose a view type.
     */
    fun kindOf(encoded: String?): ChatCardKind? {
        if (encoded.isNullOrBlank()) return null
        val end = encoded.indexOf(FIELD)
        val name = if (end < 0) encoded else encoded.substring(0, end)
        return KINDS[name]
    }

    /** Whether an answer with these cards is laid out in pieces: it has several, or one with a place in its text. */
    fun isLaidOut(encoded: String?): Boolean =
        encoded != null && (CARD in encoded || "$FIELD$PLACE" in encoded || "$PAIR$PLACE" in encoded)

    /** Strip the delimiters so a value can never corrupt the encoding. */
    private fun sanitise(value: String): String = value.filterNot { it == FIELD || it == PAIR || it == CARD }
}
