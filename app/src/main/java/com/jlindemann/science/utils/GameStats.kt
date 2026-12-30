package com.jlindemann.science.utils

import android.content.Context

/** How many Learning Games were played to the end, and the difficulty they are played at. */
object GameStats {

    private const val PREFS = "game_stats"
    private const val COMPLETED = "completed_quizzes"
    private const val DIFFICULTY = "difficulty"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Synced as `gamesCompleted`, so this counts the games finished on every device. */
    fun completed(context: Context): Int = prefs(context).getInt(COMPLETED, 0)

    fun setCompleted(context: Context, games: Int) = prefs(context).edit().putInt(COMPLETED, games).apply()

    fun recordCompleted(context: Context) = setCompleted(context, completed(context) + 1)

    /** "easy", "medium" or "hard": the last one picked, which Learn's own games are started at too. */
    fun difficulty(context: Context): String = prefs(context).getString(DIFFICULTY, null) ?: "easy"

    fun setDifficulty(context: Context, difficulty: String) =
        prefs(context).edit().putString(DIFFICULTY, difficulty).apply()
}
