package com.jlindemann.science.sync

import android.annotation.SuppressLint
import android.content.Context

/** The numbers every device adds to, at one moment. */
data class SyncedCounters(val xp: Long, val gamesCompleted: Int)

/**
 * A write that was sent and may not have been confirmed: what this device had when it was made, and
 * what it left the account at.
 */
data class SyncAttempt(val local: SyncedCounters, val merged: SyncedCounters)

/**
 * What this device and an account last agreed on, kept per account. What has been earned here since
 * is what the next sync adds to the account's; see [ProgressMerge.mergeCounter].
 */
object SyncBaseline {

    private const val PREFS = "sync_baseline"
    private const val UID = "uid"
    private const val ATTEMPT_UID = "attempt_uid"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun synced(context: Context, uid: String): SyncedCounters? = read(context, UID, uid, "")

    fun attempt(context: Context, uid: String): SyncAttempt? {
        val local = read(context, ATTEMPT_UID, uid, "attempt_local_") ?: return null
        val merged = read(context, ATTEMPT_UID, uid, "attempt_merged_") ?: return null
        return SyncAttempt(local, merged)
    }

    /**
     * Before the write goes out. On disk before then, since a sync runs as the app goes to the
     * background, where the process may be gone before the answer comes.
     */
    @SuppressLint("ApplySharedPref")
    fun begin(context: Context, uid: String, attempt: SyncAttempt) {
        prefs(context).edit().putString(ATTEMPT_UID, uid)
            .putLong("attempt_local_xp", attempt.local.xp).putInt("attempt_local_games", attempt.local.gamesCompleted)
            .putLong("attempt_merged_xp", attempt.merged.xp).putInt("attempt_merged_games", attempt.merged.gamesCompleted)
            .commit()
    }

    /** The write arrived, and local progress has been moved to it. */
    fun complete(context: Context, uid: String, synced: SyncedCounters) {
        prefs(context).edit().putString(UID, uid)
            .putLong("xp", synced.xp).putInt("games", synced.gamesCompleted)
            .remove(ATTEMPT_UID)
            .apply()
    }

    private fun read(context: Context, owner: String, uid: String, prefix: String): SyncedCounters? {
        val prefs = prefs(context)
        if (prefs.getString(owner, null) != uid) return null
        return SyncedCounters(prefs.getLong(prefix + "xp", 0L), prefs.getInt(prefix + "games", 0))
    }
}
