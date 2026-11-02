package com.jlindemann.science.utils

import android.content.Context

/** Which Learning Games have been played and when, by category key: kept here and synced. */
object PlayedGames {

    private const val PREFS = "played_games"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun record(context: Context, category: String, now: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(category, now).apply()
    }

    fun snapshot(context: Context): Map<String, Long> =
        prefs(context).all.mapNotNull { (key, value) -> (value as? Long)?.let { key to it } }.toMap()

    /** Each game's later play. The same whichever side is passed first. */
    fun merge(a: Map<String, Long>, b: Map<String, Long>): Map<String, Long> =
        (a.keys + b.keys).associateWith { key -> maxOf(a[key] ?: 0L, b[key] ?: 0L) }

    /** Fold in plays from elsewhere (the cloud), against what is here now rather than what the sync read. */
    fun mergeFrom(context: Context, games: Map<String, Long>) {
        val editor = prefs(context).edit()
        for ((key, time) in merge(snapshot(context), games)) editor.putLong(key, time)
        editor.apply()
    }
}
