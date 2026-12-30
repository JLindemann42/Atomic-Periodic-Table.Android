package com.jlindemann.science.ai

import com.jlindemann.science.model.ChatMessage
import com.jlindemann.science.model.ChatSession
import java.util.UUID

/**
 * `users/{uid}.chats`, the conversations shared with the website and the Windows app: how they are read and how one
 * is written back. Platform-free, so it can be tested without Firestore.
 *
 * - `actions` and `cards` are the source buttons and the visual, encoded as `ChatActionCodec` and `ChatCardCodec` do.
 * - Nothing another platform wrote is lost by a save here: a chat and its messages start from what the cloud holds, and
 *   only the fields this app knows are set.
 * - A message added on another device while the chat was open here stays in it.
 */
object ChatHistoryDocument {

    /** How many conversations are kept, newest first, on every platform. */
    const val MAX_SESSIONS = 20

    fun read(chats: List<Map<String, Any?>>?): List<ChatSession> =
        chats.orEmpty().map(::session).sortedByDescending { it.timestamp }

    /** The chats to store after saving [session] into [existing]. */
    fun withSession(existing: List<Map<String, Any?>>?, session: ChatSession): List<Map<String, Any?>> {
        val stored = existing.orEmpty()
        val old = stored.firstOrNull { it["id"] == session.id }.orEmpty()
        val chat = old + mapOf(
            "id" to session.id,
            "title" to session.title,
            "timestamp" to session.timestamp,
            "language" to session.language,
            "messages" to messages(messagesOf(old), session.messages)
        )
        return (stored.filter { it["id"] != session.id } + chat)
            .sortedByDescending { long(it["timestamp"]) }
            .take(MAX_SESSIONS)
    }

    private fun messages(cloud: List<Map<String, Any?>>, local: List<ChatMessage>): List<Map<String, Any?>> {
        val byId = cloud.associateBy { it["id"] as? String }
        val mine = local.map { message ->
            val fields = byId[message.id].orEmpty() + mapOf(
                "id" to message.id,
                "text" to message.text,
                "isFromUser" to message.isFromUser,
                "timestamp" to message.timestamp
            )
            fields.with("actions", message.actions).with("cards", message.cards)
        }
        val ids = local.map { it.id }.toSet()
        val others = cloud.filter { (it["id"] as? String) !in ids }
        return if (others.isEmpty()) mine else (mine + others).sortedBy { long(it["timestamp"]) }
    }

    /** Only when there is something to say: a message without buttons has no empty field for them. */
    private fun Map<String, Any?>.with(key: String, value: String?): Map<String, Any?> =
        if (value.isNullOrEmpty()) this - key else this + (key to value)

    private fun session(data: Map<String, Any?>): ChatSession = ChatSession(
        id = data["id"] as? String ?: "",
        title = data["title"] as? String ?: "",
        timestamp = long(data["timestamp"]),
        messages = messagesOf(data).map {
            ChatMessage(
                id = it["id"] as? String ?: UUID.randomUUID().toString(),
                text = it["text"] as? String ?: "",
                isFromUser = it["isFromUser"] as? Boolean ?: true,
                timestamp = long(it["timestamp"]),
                actions = (it["actions"] as? String)?.takeIf(String::isNotEmpty),
                cards = (it["cards"] as? String)?.takeIf(String::isNotEmpty)
            )
        },
        language = data["language"] as? String ?: "en"
    )

    @Suppress("UNCHECKED_CAST")
    private fun messagesOf(chat: Map<String, Any?>): List<Map<String, Any?>> =
        (chat["messages"] as? List<*>)?.filterIsInstance<Map<*, *>>()?.map { it as Map<String, Any?> }.orEmpty()

    private fun long(value: Any?): Long = (value as? Number)?.toLong() ?: 0L
}
