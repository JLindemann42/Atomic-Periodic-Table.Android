package com.jlindemann.science.sync

import com.jlindemann.science.util.XpManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Combines local and cloud progress.
 *
 * **This is the one place in the app where a bug destroys user data irrecoverably**, so it is pure,
 * it has no Android imports, and it is unit tested. Every counter below is monotonic - a merge can
 * only ever move one forward - which is what makes it safe to run on every launch and safe to run
 * twice. The streak is the exception, since a streak can end: see [mergeStreak].
 *
 * The rules match the Windows app's `ProgressMerge.Merge` and the website's `sync.js` exactly. A disagreement would not show up
 * as an error; it would show up as a number that flips back and forth depending on which device
 * synced last.
 */
object ProgressMerge {

    /** @param synced what this device and this account last agreed on, or null before their first sync. */
    fun merge(local: ProgressSnapshot, cloud: ProgressSnapshot, synced: SyncedCounters? = null): ProgressSnapshot {
        val mergedXp = mergeCounter(local.xp, cloud.xp, synced?.xp)
        val (streak, streakLastPlay) = mergeStreak(
            local.streak, local.streakLastPlay, cloud.streak, cloud.streakLastPlay
        )

        return ProgressSnapshot(
            xp = mergedXp,

            // Derived from the merged XP rather than max(local, cloud). Taking the larger stored
            // level could keep a level its own XP no longer supports, and both platforms compute it
            // from the same curve.
            level = XpManager.getLevel(mergedXp.toInt()),

            streak = streak,
            streakLastPlay = streakLastPlay,
            achievements = mergeAchievements(local.achievements, cloud.achievements),
            statistics = mergeStatistics(local.statistics, cloud.statistics),
            notes = NotesCodec.merge(local.notes, cloud.notes),

            // Each platform is the authority on its own tier, so the local value wins for Android
            // and the cloud value is simply carried for Windows. Taking a maximum across them would
            // let a PRO+ PC silently unlock a phone that has paid for nothing - which is what the
            // Ultimate product is for, and it says so explicitly rather than by leaking through a
            // merge.
            androidTier = local.androidTier ?: cloud.androidTier,
            windowsTier = cloud.windowsTier ?: local.windowsTier,
            webTier = cloud.webTier ?: local.webTier,
            iosTier = cloud.iosTier ?: local.iosTier,

            // Ultimate is bought once and honoured everywhere, so it only ever grants.
            ultimate = local.ultimate || cloud.ultimate,

            study = mergeStudy(local.study, cloud.study),
            learn = com.jlindemann.science.learn.LearnEntryState.merge(local.learn, cloud.learn),
            gamesPlayed = com.jlindemann.science.utils.PlayedGames.merge(local.gamesPlayed, cloud.gamesPlayed),
            gamesCompleted = mergeCounter(
                local.gamesCompleted.toLong(), cloud.gamesCompleted.toLong(), synced?.gamesCompleted?.toLong()
            ).toInt(),
            // The better score of each exam, so a retake elsewhere cannot undo a pass.
            examScores = (local.examScores.keys + cloud.examScores.keys).associateWith {
                maxOf(local.examScores[it] ?: 0, cloud.examScores[it] ?: 0)
            },
        )
    }

    /**
     * One number that every device adds to: what was earned here since the last sync goes on top of
     * the account's.
     *
     * The larger number alone loses progress: 50 XP earned on the PC and 30 on this phone since they
     * last agreed came out as 50. Without a last sync to measure from there is no telling which of
     * it the account already has, so then the larger number does stand.
     */
    fun mergeCounter(local: Long, cloud: Long, synced: Long?): Long {
        val largest = maxOf(local, cloud)
        return if (synced == null) largest else maxOf(largest, cloud + maxOf(0L, local - synced))
    }

    /**
     * What to measure this device's progress from.
     *
     * A sync that was cut off before its answer came may still have arrived. The account is then at
     * or past what that write left it at, and adding the same progress again would count it twice.
     */
    fun baseline(synced: SyncedCounters?, attempt: SyncAttempt?, cloud: ProgressSnapshot): SyncedCounters? {
        val arrived = attempt != null && cloud.xp >= attempt.merged.xp &&
            cloud.gamesCompleted >= attempt.merged.gamesCompleted
        return if (arrived) attempt!!.local else synced
    }

    /**
     * Two devices' streaks as one, and the day it was last extended.
     *
     * A streak is the run of days up to its last play. Where the two runs overlap or follow on from
     * each other they are one run, and otherwise the later one stands alone. The larger number must
     * not simply win, as it used to: a 10 day streak that ended in November came back the next time
     * a game was played in December, because the old length was paired with the new day.
     */
    fun mergeStreak(streakA: Int, dayA: String?, streakB: Int, dayB: String?): Pair<Int, String?> {
        val a = parseDay(dayA)
        val b = parseDay(dayB)
        if (a == null || b == null) {
            return if (a != null) maxOf(0, streakA) to dayA else if (b != null) maxOf(0, streakB) to dayB else 0 to null
        }
        // Rounded, since a day is an hour shorter or longer when the clocks change.
        val gap = kotlin.math.abs(((a.time - b.time) / DAY_MS).roundToInt())
        val (late, early) = if (a >= b) streakA to streakB else streakB to streakA
        val joined = if (early > 0 && gap <= late) maxOf(late, early + gap) else late
        return maxOf(0, joined) to if (a >= b) dayA else dayB
    }

    private const val DAY_MS = 86_400_000.0

    /**
     * Per card, the later review wins; on a tie the one with more reps, then the cloud's. Cards
     * are never deleted, so a card on either side is kept (shared data `sync/study.md`).
     */
    fun mergeStudy(
        local: Map<String, com.jlindemann.science.study.CardState>,
        cloud: Map<String, com.jlindemann.science.study.CardState>
    ): Map<String, com.jlindemann.science.study.CardState> =
        (local.keys + cloud.keys).associateWith { key ->
            com.jlindemann.science.study.StudyDeck.newer(local[key], cloud[key])!!
        }

    /** Null for anything that is not a real `yyyy-MM-dd` day. */
    fun parseDay(day: String?): Date? {
        if (day.isNullOrBlank()) return null
        return try {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(day)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Per id, the higher progress; the union of ids.
     *
     * An achievement present on one side and absent on the other is *kept*, never treated as a
     * reset. Absence means "that device has not heard of it", which happens whenever one platform
     * ships an achievement before the other.
     */
    private fun mergeAchievements(
        local: List<AchievementProgress>,
        cloud: List<AchievementProgress>,
    ): List<AchievementProgress> {
        val merged = LinkedHashMap<Int, AchievementProgress>()

        for (achievement in local + cloud) {
            val existing = merged[achievement.id]
            merged[achievement.id] = if (existing == null) {
                achievement
            } else {
                existing.copy(
                    progress = maxOf(existing.progress, achievement.progress),
                    // The larger ceiling wins: a platform that has raised an achievement's target
                    // must not have it clamped back by one that has not.
                    maxProgress = maxOf(existing.maxProgress, achievement.maxProgress),
                    // Whichever side has one. A blank title from a platform that does not send them
                    // must not erase the other's.
                    title = if (existing.title.isNotEmpty()) existing.title else achievement.title,
                )
            }
        }

        return merged.values.sortedBy { it.id }
    }

    private fun mergeStatistics(
        local: Map<Int, Long>,
        cloud: Map<Int, Long>,
    ): Map<Int, Long> {
        val merged = LinkedHashMap(local)
        for ((id, value) in cloud) {
            val existing = merged[id]
            merged[id] = if (existing == null) value else maxOf(existing, value)
        }
        return merged
    }
}
