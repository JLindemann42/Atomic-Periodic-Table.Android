package com.jlindemann.science.ai

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.jlindemann.science.auth.AuthManager
import com.jlindemann.science.model.ChatSession
import com.jlindemann.science.utils.OfflineMode
import java.util.UUID

/** Loads and saves the signed-in user's chats; [ChatHistoryDocument] says what is stored. */
object ChatHistoryManager {
    private const val TAG = "ChatHistoryManager"
    private val db get() = FirebaseFirestore.getInstance()

    private fun getUserDocument(uid: String) =
        db.collection("users").document(uid)

    fun saveChatSession(session: ChatSession, onComplete: (Boolean, String?) -> Unit) {
        val uid = AuthManager.getUid()?.takeUnless { OfflineMode.isOn } ?: return onComplete(false, null)
        val docRef = getUserDocument(uid)

        val sessionId = session.id.ifEmpty { UUID.randomUUID().toString() }

        // Load the chats, set this one in them, and save them back.
        docRef.get().addOnSuccessListener { snap ->
            // Turned on since the read.
            if (OfflineMode.isOn) return@addOnSuccessListener onComplete(false, null)
            @Suppress("UNCHECKED_CAST")
            val chats = ChatHistoryDocument.withSession(
                snap.get("chats") as? List<Map<String, Any?>>, session.copy(id = sessionId)
            )

            docRef.update("chats", chats)
                .addOnSuccessListener { onComplete(true, sessionId) }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Error updating chats in user doc", e)
                    onComplete(false, null)
                }
        }.addOnFailureListener { e ->
            Log.e(TAG, "Error fetching user doc for chat save", e)
            onComplete(false, null)
        }
    }

    fun loadChatHistory(onLoaded: (List<ChatSession>) -> Unit) {
        val uid = AuthManager.getUid()?.takeUnless { OfflineMode.isOn } ?: return onLoaded(emptyList())
        getUserDocument(uid).get()
            .addOnSuccessListener { snap ->
                @Suppress("UNCHECKED_CAST")
                onLoaded(ChatHistoryDocument.read(snap.get("chats") as? List<Map<String, Any?>>))
            }
            .addOnFailureListener { e ->
                if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    Log.w(TAG, "Permission denied loading chat history")
                } else {
                    Log.e(TAG, "Error loading chat history", e)
                }
                onLoaded(emptyList())
            }
    }

    fun loadLatestChatSession(onLoaded: (ChatSession?) -> Unit) {
        loadChatHistory { history ->
            onLoaded(history.firstOrNull())
        }
    }
}
