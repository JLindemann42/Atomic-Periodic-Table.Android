package com.jlindemann.science.utils

import com.jlindemann.science.util.XpManager

/**
 * The stretch of levels leading up to the next XP bonus.
 *
 * [stops] are the levels to mark, ending at the bonus level. [position] is how far along them the
 * user is, counted in stops: 1.5 is halfway between the second stop and the third.
 */
data class BonusTrack(val stops: List<Int>, val position: Float) {

    val bonusLevel: Int get() = stops.last()

    companion object {
        private const val STOPS = 4

        /** The levels that each add [REWARD_PERCENT] to the XP a game gives, with PRO+. */
        val REWARD_LEVELS = listOf(10, 15, 20, 30, 40)
        const val REWARD_PERCENT = 5

        /** The bonus at [xp] in percent: 5 once one reward level is reached, 10 after two, and so on. 0 without PRO+. */
        fun percentFor(xp: Int, hasProPlus: Boolean): Int {
            if (!hasProPlus) return 0
            val level = XpManager.getLevel(xp)
            return REWARD_LEVELS.count { it <= level } * REWARD_PERCENT
        }

        /** [amount] of XP with [percent] added, rounded half up as on Windows and the website. */
        fun withBonus(amount: Int, percent: Int): Int =
            if (amount <= 0) 0 else (amount * (100 + percent) + 50) / 100

        /** The track for [xp], or null when no reward level is left to reach. */
        fun forXp(xp: Int): BonusTrack? {
            val level = XpManager.getLevel(xp)
            val bonusLevel = REWARD_LEVELS.filter { it > level }.minOrNull() ?: return null

            // Starts at the current level, but close to the bonus it stays put, so the last levels
            // fill up instead of the track shrinking to a single gap.
            val gaps = STOPS - 1
            val start = minOf(level, bonusLevel - gaps).coerceAtLeast(1)
            val stops = (0..gaps).map { start + (bonusLevel - start) * it / gaps }.distinct()

            val passed = stops.indexOfLast { it <= level }
            val from = XpManager.getXpForLevel(stops[passed])
            val to = XpManager.getXpForLevel(stops[passed + 1])
            return BonusTrack(stops, passed + (xp - from).toFloat() / (to - from))
        }
    }
}
