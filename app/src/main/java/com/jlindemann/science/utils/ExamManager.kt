package com.jlindemann.science.utils

import android.content.Context

/** Best result per exam test, so the flashcard screen can show progress and a pass mark. */
object ExamManager {

    private const val PREFS = "exam_prefs"

    /** Best percentage of correct answers, or -1 when the exam has never been finished. */
    fun getBestScorePercent(context: Context, examKey: String): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(key(examKey), -1)

    fun isPassed(context: Context, examKey: String): Boolean =
        getBestScorePercent(context, examKey) >= FlashcardCatalog.EXAM_PASS_PERCENT

    /** Records a finished exam. Only an improvement is stored, so a bad retake cannot undo a pass. */
    fun recordResult(context: Context, examKey: String, correct: Int, total: Int) {
        if (total <= 0) return
        recordPercent(context, examKey, (correct * 100) / total)
    }

    /** The exams finished here or on another device, by exam key. Synced as `examScores`. */
    fun snapshot(context: Context): Map<String, Int> =
        FlashcardCatalog.exams.associate { it.key to getBestScorePercent(context, it.key) }.filterValues { it >= 0 }

    fun mergeFrom(context: Context, scores: Map<String, Int>) {
        for ((examKey, percent) in scores) recordPercent(context, examKey, percent)
    }

    private fun recordPercent(context: Context, examKey: String, percent: Int) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (percent > prefs.getInt(key(examKey), -1)) {
            prefs.edit().putInt(key(examKey), percent).apply()
        }
    }

    private fun key(examKey: String) = "best_score_$examKey"
}
