package com.jlindemann.science.utils

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import androidx.core.app.AlarmManagerCompat
import com.jlindemann.science.activities.tools.StreakReminderReceiver
import java.text.SimpleDateFormat
import java.util.*

/**
 * Lightweight streak tracker compatible with API 24+.
 *
 * Notes:
 * - Uses java.util.Calendar + SimpleDateFormat (no java.time) for broad API compatibility.
 * - Schedules a single alarm for the evening after the last day played when streak >= 3, see
 *   [reminderAt].
 * - Uses defensive error handling; callers should still validate where appropriate.
 *
 * Additions:
 * - setCurrentStreak(ctx, value) was added so external sync code (ProgressSyncManager) can update
 *   the local streak when a larger streak comes from the cloud. This method preserves/increases
 *   best streak and schedules/cancels reminders the same way recordPlay does.
 */
object StreakManager {
    private const val PREFS = "streak_prefs"
    private const val KEY_LAST_PLAY = "last_play_date" // ISO yyyy-MM-dd
    private const val KEY_STREAK = "current_streak"
    private const val KEY_BEST = "best_streak"
    private const val KEY_REMINDER_SCHEDULED = "reminder_scheduled"
    private const val REMINDER_THRESHOLD = 3
    private const val REMINDER_HOUR = 20
    private const val REMINDER_ACTION = "com.jlindemann.science.STREAK_REMINDER"

    // Use a stable pattern and Locale.US to avoid locale-dependent formats
    private val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * Call when the user has completed at least one play today.
     * Returns the new streak length.
     */
    fun recordPlay(ctx: Context): Int {
        val p = prefs(ctx)
        val todayS = todayString()

        val lastS = p.getString(KEY_LAST_PLAY, null)
        var streak = p.getInt(KEY_STREAK, 0)
        var best = p.getInt(KEY_BEST, 0)

        if (lastS == todayS) {
            // already recorded today
            return streak
        }

        if (lastS != null) {
            try {
                val lastDate = formatter.parse(lastS)
                val lastCal = Calendar.getInstance().apply { time = lastDate!! }
                val todayCal = Calendar.getInstance()
                // advance last by 1 day and compare year/day-of-year
                lastCal.add(Calendar.DAY_OF_YEAR, 1)
                val consecutive = lastCal.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR) &&
                        lastCal.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR)

                if (consecutive) {
                    // consecutive day
                    streak = streak + 1
                } else {
                    // not consecutive -> reset
                    streak = 1
                }
            } catch (e: Exception) {
                // parse error -> reset
                streak = 1
            }
        } else {
            // first recorded day
            streak = 1
        }

        if (streak > best) best = streak

        p.edit()
            .putString(KEY_LAST_PLAY, todayS)
            .putInt(KEY_STREAK, streak)
            .putInt(KEY_BEST, best)
            .apply()

        // If we reach or exceed 3 days, schedule the reminder; otherwise cancel
        if (streak >= 3) {
            scheduleReminder(ctx)
        } else {
            cancelReminder(ctx)
        }

        return streak
    }

    /**
     * Return the current local streak (days).
     * This method validates the streak freshness and returns 0 if the streak has expired.
     */
    fun getCurrentStreak(ctx: Context): Int {
        val p = prefs(ctx)
        val streak = p.getInt(KEY_STREAK, 0)
        
        // If no streak, return 0
        if (streak <= 0) return 0
        
        // Validate freshness
        val lastPlayS = p.getString(KEY_LAST_PLAY, null) ?: return 0
        
        try {
            val lastDate = formatter.parse(lastPlayS)
            val lastCal = Calendar.getInstance().apply { time = lastDate!! }
            val todayCal = Calendar.getInstance()
            
            val daysDiff = calculateDaysDifference(lastCal, todayCal)
            
            // If more than 1 day has passed, streak is broken. What is stored stays until the next
            // play or sync: played elsewhere in between, the sync joins these days to it.
            return if (daysDiff > 1) 0 else streak
        } catch (e: Exception) {
            // On error, assume streak is broken
            return 0
        }
    }

    /**
     * The streak and the day it was last extended as stored, lapsed or not, for the sync to merge.
     */
    fun getStored(ctx: Context): Pair<Int, String?> =
        prefs(ctx).getInt(KEY_STREAK, 0) to getLastPlayDate(ctx)

    /**
     * Return the best streak seen locally.
     */
    fun getBestStreak(ctx: Context): Int {
        return prefs(ctx).getInt(KEY_BEST, 0)
    }

    /**
     * Get the last play date as ISO string (yyyy-MM-dd), or null if not set.
     */
    fun getLastPlayDate(ctx: Context): String? {
        return prefs(ctx).getString(KEY_LAST_PLAY, null)
    }

    /**
     * Reset the streak locally (clears last play and current streak, leaves best as-is).
     */
    fun resetStreak(ctx: Context) {
        val p = prefs(ctx)
        p.edit().remove(KEY_STREAK).remove(KEY_LAST_PLAY).apply()
        cancelReminder(ctx)
    }

    fun setCurrentStreak(ctx: Context, streakValue: Int) {
        try {
            val p = prefs(ctx)
            val current = p.getInt(KEY_STREAK, 0)
            val best = p.getInt(KEY_BEST, 0)
            var newBest = best
            var newStreak = streakValue.coerceAtLeast(0)

            // Validate streak freshness: if last play was more than 1 day ago, reset to 0
            if (newStreak > 0) {
                val lastPlayS = p.getString(KEY_LAST_PLAY, null)
                if (lastPlayS != null) {
                    try {
                        val lastDate = formatter.parse(lastPlayS)
                        val lastCal = Calendar.getInstance().apply { time = lastDate!! }
                        val todayCal = Calendar.getInstance()
                        
                        // Calculate days difference
                        val daysDiff = calculateDaysDifference(lastCal, todayCal)
                        
                        // If more than 1 day has passed since last play, streak is broken
                        if (daysDiff > 1) {
                            newStreak = 0
                        }
                    } catch (e: Exception) {
                        // If we can't parse the date, assume streak is broken to be safe
                        newStreak = 0
                    }
                } else {
                    // No last play date recorded, so we can't validate - assume broken
                    newStreak = 0
                }
            }

            if (newStreak > newBest) {
                newBest = newStreak
            }

            p.edit()
                .putInt(KEY_STREAK, newStreak)
                .putInt(KEY_BEST, newBest)
                .apply()

            // If streak >= 3 schedule reminder; otherwise cancel
            if (newStreak >= 3) {
                scheduleReminder(ctx)
            } else {
                cancelReminder(ctx)
            }
        } catch (t: Throwable) {
            // swallow errors to avoid crashing callers
            t.printStackTrace()
        }
    }


    /** Take a merged streak and its day as they are; [getCurrentStreak] tells whether it still stands. */
    fun setCurrentStreakWithDate(ctx: Context, streakValue: Int, lastPlayDate: String?) {
        val p = prefs(ctx)
        val streak = if (lastPlayDate == null) 0 else streakValue.coerceAtLeast(0)
        p.edit()
            .putInt(KEY_STREAK, streak)
            .putInt(KEY_BEST, maxOf(p.getInt(KEY_BEST, 0), streak))
            .putString(KEY_LAST_PLAY, lastPlayDate)
            .apply()
        scheduleReminder(ctx)
    }

    /**
     * Calculate the number of days between two Calendar instances.
     * Returns 0 if same day, 1 if next day, etc.
     */
    private fun calculateDaysDifference(from: Calendar, to: Calendar): Int {
        val fromYear = from.get(Calendar.YEAR)
        val fromDay = from.get(Calendar.DAY_OF_YEAR)
        val toYear = to.get(Calendar.YEAR)
        val toDay = to.get(Calendar.DAY_OF_YEAR)
        
        if (fromYear == toYear) {
            return toDay - fromDay
        } else {
            // Different years - calculate total days
            var days = from.getActualMaximum(Calendar.DAY_OF_YEAR) - fromDay
            for (year in (fromYear + 1) until toYear) {
                val cal = Calendar.getInstance()
                cal.set(Calendar.YEAR, year)
                days += cal.getActualMaximum(Calendar.DAY_OF_YEAR)
            }
            days += toDay
            return days
        }
    }

    private fun todayString(): String {
        val cal = Calendar.getInstance()
        return formatter.format(cal.time)
    }

    private fun reminderPendingIntent(ctx: Context): PendingIntent {
        val intent = Intent(ctx.applicationContext, StreakReminderReceiver::class.java).apply {
            action = REMINDER_ACTION
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(
            ctx.applicationContext,
            0,
            intent,
            flags
        )
    }

    /**
     * When to remind the player to keep their streak, or null when there is nothing to remind of.
     *
     * The evening after the last day played, wherever that was: on that day itself the streak is
     * safe, and a day later it is gone. The same as `StreakMath.ReminderAt` on Windows.
     */
    fun reminderAt(streak: Int, lastPlay: String?, now: Calendar): Long? {
        if (streak < REMINDER_THRESHOLD) return null
        val day = try {
            lastPlay?.let { formatter.parse(it) }
        } catch (e: Exception) {
            null
        } ?: return null
        val at = (now.clone() as Calendar).apply {
            time = day
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, REMINDER_HOUR)
        }
        return at.timeInMillis.takeIf { it > now.timeInMillis }
    }

    /** Set the reminder for the streak as stored, in place of any earlier one, or cancel it. */
    fun scheduleReminder(ctx: Context) {
        try {
            val (streak, lastPlay) = getStored(ctx)
            val triggerAt = reminderAt(streak, lastPlay, Calendar.getInstance()) ?: return cancelReminder(ctx)
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = reminderPendingIntent(ctx)
            // Not an exact alarm: from Android 12 that takes a permission the app does not have, and
            // without it the call throws, so no reminder ever came.
            AlarmManagerCompat.setAndAllowWhileIdle(am, AlarmManager.RTC_WAKEUP, triggerAt, pi)
            prefs(ctx).edit().putBoolean(KEY_REMINDER_SCHEDULED, true).apply()
        } catch (t: Throwable) {
            // don't crash the app for scheduling failures
            t.printStackTrace()
        }
    }

    /** Whether today already counts, on this device or as of the last sync. */
    fun playedToday(ctx: Context): Boolean = getLastPlayDate(ctx) == todayString()

    /**
     * Cancel any scheduled reminder.
     */
    fun cancelReminder(ctx: Context) {
        try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = reminderPendingIntent(ctx)
            am.cancel(pi)
            prefs(ctx).edit().putBoolean(KEY_REMINDER_SCHEDULED, false).apply()
        } catch (t: Throwable) {
            t.printStackTrace()
        }
    }

    /**
     * Return whether a reminder has been scheduled (local flag).
     */
    fun isReminderScheduled(ctx: Context): Boolean {
        return prefs(ctx).getBoolean(KEY_REMINDER_SCHEDULED, false)
    }
}