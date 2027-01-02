package com.jlindemann.science.utils

import android.content.Context
import android.widget.Toast
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FirebaseFirestore
import com.jlindemann.science.R
import com.jlindemann.science.preferences.offlinePreference
import com.jlindemann.science.sync.AutoSync
import com.jlindemann.science.sync.FavoritesSyncManager

/**
 * The Offline Mode switch in Settings. While it is on, the app does not use the network at all.
 *
 * Everything that would use it asks here first:
 * - pictures, in [OfflineGlideModule]: only what Glide has kept is shown;
 * - the account document, in the sync managers: Firestore is not even created, because creating it
 *   makes Firebase Auth renew its token in the background;
 * - Learn's posts, analytics, Google Play's billing and review, and signing in.
 *
 * Links open in the browser, which is another app and the user's own choice.
 */
object OfflineMode {

    private var app: Context? = null

    /** Firestore on its way down. A new one must not be made before it has let go of its files. */
    private var closing: Task<Void>? = null

    /** Called once, before anything else in the app runs. */
    fun init(context: Context) {
        app = context.applicationContext
    }

    val isOn: Boolean
        get() = isChosen || closing?.isComplete == false

    private val isChosen: Boolean
        get() = app?.let { offlinePreference(it).getValue() == 1 } ?: false

    /** What the switch in Settings does. On the main thread. */
    fun set(on: Boolean) {
        val context = app ?: return
        offlinePreference(context).setValue(if (on) 1 else 0)
        AnalyticsHelper.updateAnalyticsCollection(context)
        if (on) disconnect() else whenClosed { AutoSync.syncNow(context, force = true) }
    }

    /**
     * Tells the user why nothing happens when they tap something that needs the network.
     *
     * @return true when offline mode is on, and the caller should stop
     */
    fun blocks(context: Context): Boolean {
        if (!isOn) return false
        Toast.makeText(context, R.string.offline_mode_on, Toast.LENGTH_LONG).show()
        return true
    }

    /** Writes that have not arrived are kept by Firestore, and go out when it is next used. */
    private fun disconnect() {
        if (closing?.isComplete == false) return
        val firestore = runCatching { FirebaseFirestore.getInstance() }.getOrNull() ?: return
        // Cutting the connection first makes the reads under way fail, instead of never answering.
        closing = firestore.disableNetwork().continueWithTask { firestore.terminate() }
        // A write under way does never answer, and must not hold up the next sync.
        AutoSync.abandon()
        FavoritesSyncManager.abandon()
    }

    private fun whenClosed(action: () -> Unit) {
        val task = closing
        if (task == null) action() else task.addOnCompleteListener { if (!isChosen) action() }
    }
}
