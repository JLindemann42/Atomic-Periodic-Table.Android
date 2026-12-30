package com.jlindemann.science.utils

import com.jlindemann.science.util.XpManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BonusTrackTest {

    @Test
    fun theBonusFollowsFromTheLevelAndThePlan() {
        assertEquals(0, BonusTrack.percentFor(0, hasProPlus = true))
        val level10 = XpManager.getXpForLevel(10)
        assertEquals(0, BonusTrack.percentFor(level10 - 1, hasProPlus = true))
        assertEquals(5, BonusTrack.percentFor(level10, hasProPlus = true))
        assertEquals(10, BonusTrack.percentFor(XpManager.getXpForLevel(15), hasProPlus = true))
        assertEquals(25, BonusTrack.percentFor(XpManager.getXpForLevel(40), hasProPlus = true))
    }

    @Test
    fun everyBonusIsForProPlus() {
        BonusTrack.REWARD_LEVELS.forEach {
            assertEquals(0, BonusTrack.percentFor(XpManager.getXpForLevel(it), hasProPlus = false))
        }
    }

    /** The same numbers as in the Windows and website tests. */
    @Test
    fun theBonusRoundsHalfUp() {
        assertEquals(11, BonusTrack.withBonus(10, 5))
        assertEquals(32, BonusTrack.withBonus(30, 5))
        assertEquals(12, BonusTrack.withBonus(10, 15))
        assertEquals(105, BonusTrack.withBonus(100, 5))
        assertEquals(10, BonusTrack.withBonus(10, 0))
        assertEquals(0, BonusTrack.withBonus(0, 25))
    }

    @Test
    fun everyRewardLevelOpensABoxInTheList() {
        assertEquals(BonusTrack.REWARD_LEVELS, FlashcardCatalog.levelBoxes.map { it.range.first }.filter { it in BonusTrack.REWARD_LEVELS })
    }

    @Test
    fun startsAtTheCurrentLevel() {
        val track = BonusTrack.forXp(720)!!
        assertEquals(listOf(7, 8, 9, 10), track.stops)
        assertEquals(90f / 135f, track.position, 0.001f)
    }

    @Test
    fun keepsItsLengthCloseToTheBonus() {
        val track = BonusTrack.forXp(975)!!
        assertEquals(listOf(7, 8, 9, 10), track.stops)
        assertEquals(2.5f, track.position, 0.001f)
    }

    @Test
    fun spreadsStopsOverALongStretch() {
        val track = BonusTrack.forXp(0)!!
        assertEquals(listOf(1, 4, 7, 10), track.stops)
        assertEquals(0f, track.position, 0.001f)
    }

    @Test
    fun movesOnOnceABonusIsReached() {
        assertEquals(15, BonusTrack.forXp(XpManager.getXpForLevel(10))!!.bonusLevel)
    }

    @Test
    fun endsAfterTheLastBonus() {
        assertNull(BonusTrack.forXp(XpManager.getXpForLevel(40)))
    }
}
