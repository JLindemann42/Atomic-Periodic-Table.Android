package com.jlindemann.science.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The merge is the one place in the app where a bug destroys user data irrecoverably, and it has to
 * agree exactly with the Windows implementation - a disagreement would not show up as an error, it
 * would show up as a number that flips back and forth depending on which device synced last.
 */
class ProgressMergeTest {

    // ---- The three properties everything else rests on ------------------------------------------

    private val a = ProgressSnapshot(
        xp = 1200,
        streak = 4,
        streakLastPlay = "2026-08-20",
        achievements = listOf(
            AchievementProgress(1, progress = 5, maxProgress = 10, title = "Explorer"),
            AchievementProgress(3, progress = 1, maxProgress = 50),
        ),
        statistics = mapOf(1 to 40L, 2 to 3L),
        notes = "<h>hydrogen note</h>",
        androidTier = "pro",
        ultimate = false,
    )

    private val b = ProgressSnapshot(
        xp = 900,
        streak = 7,
        streakLastPlay = "2026-08-18",
        achievements = listOf(
            AchievementProgress(1, progress = 9, maxProgress = 10),
            AchievementProgress(2, progress = 2, maxProgress = 8, title = "Chemist"),
        ),
        statistics = mapOf(1 to 12L, 3 to 99L),
        notes = "<h>a much longer hydrogen note</h><he>helium</he>",
        windowsTier = "pro+",
        ultimate = true,
    )

    @Test
    fun `merge is commutative for everything but platform tiers`() {
        val ab = ProgressMerge.merge(a, b)
        val ba = ProgressMerge.merge(b, a)

        assertEquals(ab.xp, ba.xp)
        assertEquals(ab.level, ba.level)
        assertEquals(ab.streak, ba.streak)
        assertEquals(ab.streakLastPlay, ba.streakLastPlay)
        assertEquals(ab.achievements, ba.achievements)
        assertEquals(ab.statistics, ba.statistics)
        assertEquals(ab.notes, ba.notes)
        assertEquals(ab.ultimate, ba.ultimate)
    }

    @Test
    fun `merge is idempotent`() {
        val once = ProgressMerge.merge(a, b)
        val twice = ProgressMerge.merge(once, once)
        assertEquals(once, twice)
    }

    @Test
    fun `merging with an empty snapshot changes nothing that matters`() {
        val merged = ProgressMerge.merge(a, ProgressSnapshot.EMPTY)

        assertEquals(a.xp, merged.xp)
        assertEquals(a.streak, merged.streak)
        assertEquals(a.streakLastPlay, merged.streakLastPlay)
        assertEquals(a.statistics, merged.statistics)
        assertEquals(a.achievements.map { it.id }, merged.achievements.map { it.id })
    }

    // ---- Counters ------------------------------------------------------------------------------

    @Test
    fun `counters take the maximum`() {
        val merged = ProgressMerge.merge(a, b)
        assertEquals(1200L, merged.xp)
    }

    @Test
    fun `what was earned on both devices since they last agreed is added`() {
        assertEquals(180L, ProgressMerge.mergeCounter(130, 150, 100))
        // Nothing new here, or nothing new there.
        assertEquals(150L, ProgressMerge.mergeCounter(100, 150, 100))
        assertEquals(130L, ProgressMerge.mergeCounter(130, 100, 100))
        // Never synced: the account may have any of it already.
        assertEquals(150L, ProgressMerge.mergeCounter(130, 150, null))
        // A baseline from before this device was reset never subtracts.
        assertEquals(150L, ProgressMerge.mergeCounter(20, 150, 100))
        // An account whose number went backwards is lifted again, not added to twice.
        assertEquals(130L, ProgressMerge.mergeCounter(130, 40, 100))
    }

    @Test
    fun `games and exam scores merge and a second sync adds nothing`() {
        val local = ProgressSnapshot(xp = 130, gamesCompleted = 6, examScores = mapOf("exam_5" to 80, "exam_15" to 40))
        val cloud = ProgressSnapshot(xp = 150, gamesCompleted = 9, examScores = mapOf("exam_5" to 55, "exam_25" to 70))
        val once = ProgressMerge.merge(local, cloud, SyncedCounters(100, 5))
        assertEquals(180L, once.xp)
        assertEquals(10, once.gamesCompleted)
        assertEquals(mapOf("exam_5" to 80, "exam_15" to 40, "exam_25" to 70), once.examScores)
        assertEquals(once, ProgressMerge.merge(once, once, SyncedCounters(once.xp, once.gamesCompleted)))
    }

    @Test
    fun `a write whose answer never came is not counted twice`() {
        val synced = SyncedCounters(100, 5)
        val attempt = SyncAttempt(local = SyncedCounters(130, 6), merged = SyncedCounters(180, 10))
        // It arrived, and 20 XP were earned here after it.
        val arrived = ProgressSnapshot(xp = 180, gamesCompleted = 10)
        assertEquals(SyncedCounters(130, 6), ProgressMerge.baseline(synced, attempt, arrived))
        val local = ProgressSnapshot(xp = 150, gamesCompleted = 6)
        assertEquals(200L, ProgressMerge.merge(local, arrived, ProgressMerge.baseline(synced, attempt, arrived)).xp)
        // It did not, so all of it is still to be added.
        val before = ProgressSnapshot(xp = 150, gamesCompleted = 9)
        assertEquals(synced, ProgressMerge.baseline(synced, attempt, before))
        assertEquals(200L, ProgressMerge.merge(local, before, ProgressMerge.baseline(synced, attempt, before)).xp)
    }

    @Test
    fun `exam scores read back from the document`() {
        val raw = mapOf("exam_5" to 80L, "exam_15" to "x", "exam_25" to 400L)
        assertEquals(mapOf("exam_5" to 80), ProgressDocument.readExamScores(raw))
        assertTrue(ProgressDocument.readExamScores(null).isEmpty())
    }

    @Test
    fun `level is derived from merged xp not from the stored levels`() {
        // A stored level that its own XP no longer supports must not survive the merge.
        val inflated = ProgressSnapshot(xp = 0, level = 80)
        val merged = ProgressMerge.merge(inflated, ProgressSnapshot(xp = 0, level = 0))
        assertEquals(1, merged.level)
    }

    // ---- Streak: the same table is checked on Windows, which must agree on it --------------------

    @Test
    fun `streaks are joined where their days meet`() {
        fun check(a: Int, dayA: String?, b: Int, dayB: String?, expected: Int, day: String?) {
            assertEquals(expected to day, ProgressMerge.mergeStreak(a, dayA, b, dayB))
            assertEquals(expected to day, ProgressMerge.mergeStreak(b, dayB, a, dayA))
        }
        // Ended long ago on one device: the new streak does not bring the old one back.
        check(10, "2026-11-20", 1, "2026-12-27", 1, "2026-12-27")
        // The runs overlap (12-18 August and 17-20 August): one run of nine days.
        check(7, "2026-08-18", 4, "2026-08-20", 9, "2026-08-20")
        // Played on the PC up to yesterday and here today.
        check(5, "2026-12-26", 1, "2026-12-27", 6, "2026-12-27")
        // A day missed between them.
        check(5, "2026-12-25", 1, "2026-12-27", 1, "2026-12-27")
        check(3, "2026-12-27", 8, "2026-12-27", 8, "2026-12-27")
        check(2, "2026-12-30", 3, "2027-01-02", 5, "2027-01-02")
        // Over the night the clocks change.
        check(2, "2026-03-28", 2, "2026-03-30", 4, "2026-03-30")
        check(0, null, 8, "2026-12-27", 8, "2026-12-27")
        check(0, null, 0, null, 0, null)
    }

    @Test
    fun `a streak carries on from platform to platform`() {
        // Five days on the phone, then the PC, the website and the phone, each a game before it has synced.
        val days = listOf("2026-12-30", "2026-12-31", "2027-01-01")
        var account = 5 to ("2026-12-29" as String?)
        days.forEachIndexed { i, day ->
            account = ProgressMerge.mergeStreak(1, day, account.first, account.second)
            assertEquals(6 + i to day, account)
        }
    }

    @Test
    fun `a malformed day never wins`() {
        // String comparison would order "not-a-date" after every real day, and that value would
        // then be written back to both devices.
        assertEquals("2026-08-20", ProgressMerge.mergeStreak(1, "2026-08-20", 9, "not-a-date").second)
        assertEquals("2026-08-20", ProgressMerge.mergeStreak(9, "not-a-date", 1, "2026-08-20").second)
        assertNull(ProgressMerge.mergeStreak(9, "not-a-date", 0, null).second)
    }

    @Test
    fun `an impossible day is not a day`() {
        assertNull(ProgressMerge.parseDay("2026-13-45"))
        assertNull(ProgressMerge.parseDay(""))
        assertNull(ProgressMerge.parseDay(null))
    }

    // ---- Achievements --------------------------------------------------------------------------

    @Test
    fun `achievements union by id and take the higher progress`() {
        val merged = ProgressMerge.merge(a, b).achievements.associateBy { it.id }

        assertEquals(setOf(1, 2, 3), merged.keys)
        assertEquals(9, merged.getValue(1).progress)
        assertEquals(2, merged.getValue(2).progress)
        assertEquals(1, merged.getValue(3).progress)
    }

    @Test
    fun `an achievement only one side knows is kept never reset`() {
        val merged = ProgressMerge.merge(a, b).associateAchievements()
        assertEquals(2, merged.getValue(2).progress) // only in b
        assertEquals(1, merged.getValue(3).progress) // only in a
    }

    @Test
    fun `a blank title does not erase the other side's`() {
        val merged = ProgressMerge.merge(a, b).associateAchievements()
        assertEquals("Explorer", merged.getValue(1).title)
        assertEquals("Chemist", merged.getValue(2).title)
    }

    @Test
    fun `the larger ceiling wins`() {
        // A platform that has raised an achievement's target must not have it clamped back by one
        // that has not.
        val raised = ProgressSnapshot(achievements = listOf(AchievementProgress(1, 0, 100)))
        val old = ProgressSnapshot(achievements = listOf(AchievementProgress(1, 0, 10)))
        assertEquals(100, ProgressMerge.merge(raised, old).achievements.single().maxProgress)
    }

    @Test
    fun `achievements come back sorted by id`() {
        val ids = ProgressMerge.merge(a, b).achievements.map { it.id }
        assertEquals(ids.sorted(), ids)
    }

    // ---- Statistics ----------------------------------------------------------------------------

    @Test
    fun `statistics union by id and take the higher progress`() {
        val merged = ProgressMerge.merge(a, b).statistics
        assertEquals(40L, merged[1])
        assertEquals(3L, merged[2])
        assertEquals(99L, merged[3])
    }

    // ---- Entitlements --------------------------------------------------------------------------

    @Test
    fun `this platform is the authority on its own tier`() {
        val local = ProgressSnapshot(androidTier = "pro")
        val cloud = ProgressSnapshot(androidTier = "free", windowsTier = "pro+")
        val merged = ProgressMerge.merge(local, cloud)

        assertEquals("pro", merged.androidTier)
        assertEquals("pro+", merged.windowsTier)
    }

    @Test
    fun `the iOS tier is carried from the account and unlocks nothing here`() {
        val merged = ProgressMerge.merge(
            ProgressSnapshot(androidTier = "free", iosTier = "pro"),
            ProgressSnapshot(iosTier = "pro+"),
        )
        assertEquals("pro+", merged.iosTier)
        assertEquals("free", merged.androidTier)
        assertEquals("pro", ProgressMerge.merge(ProgressSnapshot(iosTier = "pro"), ProgressSnapshot()).iosTier)
    }

    @Test
    fun `a pro plus PC does not unlock the phone`() {
        // Taking a maximum across platforms would let a paid-for PC silently unlock a phone that
        // has paid nothing. That is what Ultimate is for, and it says so explicitly.
        val merged = ProgressMerge.merge(
            ProgressSnapshot(androidTier = "free"),
            ProgressSnapshot(windowsTier = "pro+"),
        )
        assertEquals("free", merged.androidTier)
    }

    @Test
    fun `ultimate only ever grants`() {
        assertTrue(
            ProgressMerge.merge(
                ProgressSnapshot(ultimate = false),
                ProgressSnapshot(ultimate = true),
            ).ultimate
        )
        assertTrue(
            ProgressMerge.merge(
                ProgressSnapshot(ultimate = true),
                ProgressSnapshot(ultimate = false),
            ).ultimate
        )
    }

    // ---- Notes ---------------------------------------------------------------------------------

    @Test
    fun `notes merge per element with the longer note winning`() {
        val merged = NotesCodec.parse(ProgressMerge.merge(a, b).notes)
        assertEquals("a much longer hydrogen note", merged["h"])
        assertEquals("helium", merged["he"])
    }

    @Test
    fun `notes an element only one side has are kept`() {
        val merged = NotesCodec.merge("<h>one</h>", "<he>two</he>")
        assertEquals(mapOf("h" to "one", "he" to "two"), NotesCodec.parse(merged))
    }

    @Test
    fun `notes are emitted sorted so the blob is stable`() {
        // Two devices holding identical notes must produce byte-identical blobs; the merge rule
        // compares lengths and an unstable ordering would make that comparison meaningless.
        val one = NotesCodec.format(mapOf("he" to "b", "h" to "a"))
        val two = NotesCodec.format(mapOf("h" to "a", "he" to "b"))
        assertEquals(one, two)
        assertEquals("<h>a</h><he>b</he>", one)
    }

    @Test
    fun `notes survive newlines`() {
        val blob = "<h>line one\nline two</h>"
        assertEquals("line one\nline two", NotesCodec.parse(blob)["h"])
    }

    // ---- Study cards (roadmap 2.6) ---------------------------------------------------------------

    @Test
    fun studyCardsKeepTheLaterReviewPerCard() {
        val t = 1_700_000_000_000L
        val early = com.jlindemann.science.study.Fsrs.review(null, 3, t)
        val late = com.jlindemann.science.study.Fsrs.review(early, 1, t + 5 * 86_400_000L)
        val local = ProgressSnapshot(study = mapOf("periodic_group:gold" to late, "periodic_period:iron" to early))
        val cloud = ProgressSnapshot(study = mapOf("periodic_group:gold" to early, "valence_electrons:neon" to early))

        val merged = ProgressMerge.merge(local, cloud).study
        assertEquals(setOf("periodic_group:gold", "periodic_period:iron", "valence_electrons:neon"), merged.keys)
        assertEquals(late, merged["periodic_group:gold"])
        // Either direction gives the same cards.
        assertEquals(merged, ProgressMerge.merge(cloud, local).study)
    }

    @Test
    fun studyCardsRoundTripTheWireFormat() {
        val card = com.jlindemann.science.study.Fsrs.review(null, 3, 1_700_000_000_000L)
        val wire = ProgressDocument.studyMap(mapOf("periodic_group:gold" to card))
        assertEquals(mapOf("periodic_group:gold" to card), ProgressDocument.readStudy(wire))
        // Firestore returns whole numbers as Long and a missing field as nothing: a malformed card is dropped.
        val broken = mapOf("cards" to mapOf("periodic_group:iron" to mapOf("s" to 1.0, "d" to 5L)))
        assertTrue(ProgressDocument.readStudy(broken).isEmpty())
    }

    // ---- Reading on the Learn tab ----------------------------------------------------------------

    private fun reading(section: Int, finished: Boolean, opened: Long) =
        com.jlindemann.science.learn.LearnEntryState(section, finished, opened)

    @Test
    fun readingKeepsThePlaceFromTheDeviceThatOpenedItLast() {
        val local = mapOf("guide" to reading(section = 1, finished = false, opened = 200))
        val cloud = mapOf("guide" to reading(section = 3, finished = false, opened = 100))
        val merged = ProgressMerge.merge(ProgressSnapshot(learn = local), ProgressSnapshot(learn = cloud)).learn
        // Going back a section on purpose is not undone by an older, further place elsewhere.
        assertEquals(reading(1, false, 200), merged["guide"])
    }

    @Test
    fun readingStaysFinishedOnceFinishedAnywhere() {
        val local = mapOf("post-1" to reading(section = 0, finished = true, opened = 100))
        val cloud = mapOf("post-1" to reading(section = 2, finished = false, opened = 200))
        val merged = ProgressMerge.merge(ProgressSnapshot(learn = local), ProgressSnapshot(learn = cloud)).learn
        assertEquals(reading(2, true, 200), merged["post-1"])
    }

    @Test
    fun readingKeepsEntriesFromEitherSide() {
        val local = mapOf("a" to reading(1, false, 100))
        val cloud = mapOf("b" to reading(2, true, 200))
        val merged = ProgressMerge.merge(ProgressSnapshot(learn = local), ProgressSnapshot(learn = cloud)).learn
        assertEquals(local + cloud, merged)
    }

    @Test
    fun readingMergesTheSameInEitherDirectionAndAgain() {
        val local = mapOf(
            "tie" to reading(1, false, 100),
            "older" to reading(4, false, 100),
            "newer" to reading(1, true, 300),
        )
        val cloud = mapOf(
            "tie" to reading(3, true, 100),
            "older" to reading(2, false, 200),
            "newer" to reading(5, false, 200),
        )
        val merged = ProgressMerge.merge(ProgressSnapshot(learn = local), ProgressSnapshot(learn = cloud)).learn
        assertEquals(merged, ProgressMerge.merge(ProgressSnapshot(learn = cloud), ProgressSnapshot(learn = local)).learn)
        assertEquals(merged, ProgressMerge.merge(ProgressSnapshot(learn = merged), ProgressSnapshot(learn = cloud)).learn)
        assertEquals(reading(3, true, 100), merged["tie"])
    }

    @Test
    fun readingRoundTripsTheWireFormat() {
        val entries = mapOf("electron-configuration" to reading(2, false, 1_700_000_000_000L), "post-11011" to reading(0, true, 5L))
        assertEquals(entries, ProgressDocument.readLearn(ProgressDocument.learnMap(entries)))
        // A malformed entry is dropped, and a document from before this field reads as no reading at all.
        val broken = mapOf("entries" to mapOf("a" to mapOf("section" to 1L), "b" to "nonsense", "c" to mapOf("section" to -1L, "finished" to true, "opened" to 1L)))
        assertTrue(ProgressDocument.readLearn(broken).isEmpty())
        assertTrue(ProgressDocument.readLearn(null).isEmpty())
    }

    // ---- Played games ----------------------------------------------------------------------------

    @Test
    fun playedGamesKeepEachGamesLaterPlayFromEitherSide() {
        val local = mapOf("element_symbols" to 300L, "density" to 100L)
        val cloud = mapOf("element_symbols" to 200L, "appearance" to 50L)
        val merged = ProgressMerge.merge(ProgressSnapshot(gamesPlayed = local), ProgressSnapshot(gamesPlayed = cloud)).gamesPlayed
        assertEquals(mapOf("element_symbols" to 300L, "density" to 100L, "appearance" to 50L), merged)
        assertEquals(merged, ProgressMerge.merge(ProgressSnapshot(gamesPlayed = cloud), ProgressSnapshot(gamesPlayed = local)).gamesPlayed)
        assertEquals(merged, ProgressMerge.merge(ProgressSnapshot(gamesPlayed = merged), ProgressSnapshot(gamesPlayed = cloud)).gamesPlayed)
    }

    @Test
    fun playedGamesReadBackFromTheDocument() {
        val raw = mapOf("element_symbols" to 300L, "density" to "not a time", 5 to 1L)
        assertEquals(mapOf("element_symbols" to 300L), ProgressDocument.readGamesPlayed(raw))
        assertTrue(ProgressDocument.readGamesPlayed(null).isEmpty())
    }

    private fun ProgressSnapshot.associateAchievements() = achievements.associateBy { it.id }
}
