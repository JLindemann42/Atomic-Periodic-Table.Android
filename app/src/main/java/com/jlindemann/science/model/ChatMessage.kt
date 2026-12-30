package com.jlindemann.science.model

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

@Parcelize
data class ChatMessage(
    val id: String = "",
    val text: String = "",
    val isFromUser: Boolean = true,
    val timestamp: Long = System.currentTimeMillis(),
    /**
     * Tappable actions offered alongside the message, encoded by
     * `ChatActionCodec` — normally the sources an answer was drawn from.
     *
     * A string rather than a typed list so `@Parcelize` needs no custom writers, and
     * trailing-and-defaulted so every existing positional constructor call still compiles.
     * Stored with the chat, in the form the website and the Windows app use, so an answer keeps its
     * buttons on every platform.
     */
    val actions: String? = null,
    /**
     * The visual cards of this answer, each with its place in the text, encoded by
     * [com.jlindemann.science.ai.cards.ChatCardCodec].
     *
     * A string for the same reasons as [actions]: `@Parcelize` needs no custom writer, the field is
     * trailing and defaulted so every positional constructor call still compiles, and an older build
     * — or a restored session — decodes an unknown card to null and simply shows the text.
     *
     * It holds a *reference* to what to draw, not the data, so a 42-isotope chart costs about thirty
     * bytes here rather than two kilobytes through a Parcel and into Firestore.
     */
    val cards: String? = null,
    /**
     * A quiz step drawn as a card with tappable answers, from
     * [com.jlindemann.science.ai.chat.RichReplyCodec]. Not stored, on any platform: a
     * restored chat shows the text, which says the same.
     */
    val quiz: String? = null,
    /** The element tiles of an overview, or of several, from [com.jlindemann.science.ai.chat.RichReplyCodec]. */
    val tile: String? = null
) : Parcelable
