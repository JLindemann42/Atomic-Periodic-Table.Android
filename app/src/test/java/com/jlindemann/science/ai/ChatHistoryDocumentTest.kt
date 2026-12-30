package com.jlindemann.science.ai

import com.jlindemann.science.ai.cards.ChatCard
import com.jlindemann.science.ai.cards.ChatCardCodec
import com.jlindemann.science.ai.cards.ChatCardKind
import com.jlindemann.science.ai.compose.ChatAction
import com.jlindemann.science.ai.compose.ChatActionCodec
import com.jlindemann.science.ai.data.DeepLinkTarget
import com.jlindemann.science.model.ChatMessage
import com.jlindemann.science.model.ChatSession
import org.junit.Assert.*
import org.junit.Test

/** The chats shared with the website and the Windows app. */
class ChatHistoryDocumentTest {

    private val action = ChatAction("Open Iron", DeepLinkTarget.ELEMENT_INFO, mapOf("key" to "iron"))
    private val card = ChatCard(ChatCardKind.NFPA_DIAMOND, "iron", "Iron")

    private fun message(id: String, at: Long, extra: Map<String, Any?> = emptyMap()): Map<String, Any?> =
        mapOf("id" to id, "text" to "text $id", "isFromUser" to false, "timestamp" to at) + extra

    @Suppress("UNCHECKED_CAST")
    private fun messagesOf(chat: Map<String, Any?>) = chat["messages"] as List<Map<String, Any?>>

    /** The names are the ones Windows and the website write; this app's own spelling is read too. */
    @Test fun namesAreSharedAndBothSpellingsAreRead() {
        assertEquals("Open Iron\u001FElementInfo\u001Fkey=iron", ChatActionCodec.encode(listOf(action)))
        assertEquals(listOf(action), ChatActionCodec.decode("Open Iron\u001FElementInfo\u001Fkey=iron"))
        assertEquals(listOf(action), ChatActionCodec.decode("Open Iron\u001FELEMENT_INFO\u001Fkey=iron"))
        for (target in DeepLinkTarget.values()) {
            val one = listOf(ChatAction("x", target))
            assertEquals(one, ChatActionCodec.decode(ChatActionCodec.encode(one)))
        }
        for (name in listOf("NfpaDiamond", "NFPA_DIAMOND")) {
            assertEquals(ChatCardKind.NFPA_DIAMOND, ChatCardCodec.kindOf("$name\u001Firon\u001FIron\u001F"))
            assertEquals(card, ChatCardCodec.decode("$name\u001Firon\u001FIron\u001F"))
        }
    }

    @Test fun buttonsAndCardsAreStoredAndComeBack() {
        val answer = ChatMessage("a", "text", false, 2, ChatActionCodec.encode(listOf(action)), ChatCardCodec.encode(card))
        val chats = ChatHistoryDocument.withSession(null, ChatSession("c", "t", 5, listOf(ChatMessage("q", "?", true, 1), answer), "sv"))
        assertFalse("no empty field", messagesOf(chats[0])[0].containsKey("actions"))
        val read = ChatHistoryDocument.read(chats).single()
        assertEquals(answer, read.messages[1])
        assertEquals("sv", read.language)
    }

    @Test fun whatAnotherPlatformWroteIsKept() {
        val cloud = listOf(
            mapOf("id" to "c", "title" to "old", "timestamp" to 1L, "language" to "en", "pinned" to true, "messages" to
                listOf(message("a", 1, mapOf("extras" to "web")), message("web", 3))),
            mapOf("id" to "other", "timestamp" to 2L, "messages" to listOf(message("z", 2, mapOf("cards" to "x"))))
        )
        val session = ChatSession("c", "new", 9, listOf(ChatMessage("a", "text a", false, 1), ChatMessage("b", "b", true, 4)))
        val saved = ChatHistoryDocument.withSession(cloud, session)
        assertEquals(listOf("c", "other"), saved.map { it["id"] })
        assertEquals("new", saved[0]["title"])
        assertEquals(true, saved[0]["pinned"])
        assertEquals("the message added on the website stays", listOf("a", "web", "b"), messagesOf(saved[0]).map { it["id"] })
        assertEquals("web", messagesOf(saved[0])[0]["extras"])
        assertEquals(cloud[1], saved[1])
    }

    @Test fun theTwentyNewestAreKept() {
        val cloud = (1..20).map { mapOf<String, Any?>("id" to "$it", "timestamp" to it.toLong(), "messages" to emptyList<Any>()) }
        val saved = ChatHistoryDocument.withSession(cloud, ChatSession("new", "t", 50, emptyList()))
        assertEquals(20, saved.size)
        assertEquals("new", saved[0]["id"])
        assertFalse(saved.any { it["id"] == "1" })
    }
}
