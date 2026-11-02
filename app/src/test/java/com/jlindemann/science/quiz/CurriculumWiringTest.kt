package com.jlindemann.science.quiz

import com.jlindemann.science.utils.FlashcardCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the join between the curriculum and the generators.
 *
 * A category key that exists in one but not the other fails silently at runtime: an unregistered
 * key falls through to the legacy `when`, whose `else` branch quietly serves element-symbol
 * questions, so a typo would ship as "the game works but asks the wrong thing".
 */
class CurriculumWiringTest {

    private val catalogKeys =
        FlashcardCatalog.levelBoxes.flatMap { it.categories }.map { it.key }

    @Test
    fun `every generator is reachable from a level box`() {
        val unreachable = QuestionGenerators.keys - catalogKeys.toSet()
        assertTrue("generators no level box offers: $unreachable", unreachable.isEmpty())
    }

    @Test
    fun `category keys are unique across the curriculum`() {
        assertEquals(catalogKeys.size, catalogKeys.distinct().size)
    }

    @Test
    fun `the next game is the first unlocked one not played yet`() {
        val free = FlashcardCatalog.unlockedCategories(level = 0, hasProPlus = false)
        assertEquals(free[0], FlashcardCatalog.nextGame(0, false, emptyMap()))
        assertEquals(free[1], FlashcardCatalog.nextGame(0, false, mapOf(free[0].key to 100L)))
        // Out of order too: a game played by way of shuffle does not get suggested again.
        assertEquals(free[0], FlashcardCatalog.nextGame(0, false, mapOf(free[1].key to 100L)))
    }

    @Test
    fun `the next game skips what is locked`() {
        val allFree = FlashcardCatalog.levelBoxes.first().categories.filter { !it.isPro }
        val played = allFree.associate { it.key to 100L }
        // A PRO+ game of the same box is next only for someone with PRO+.
        val proGame = FlashcardCatalog.levelBoxes.first().categories.first { it.isPro }
        assertEquals(proGame, FlashcardCatalog.nextGame(0, true, played))
        assertTrue(FlashcardCatalog.nextGame(0, false, played) in allFree)
    }

    @Test
    fun `once everything has been played the next game is the one played longest ago`() {
        val free = FlashcardCatalog.unlockedCategories(level = 0, hasProPlus = false)
        val played = free.mapIndexed { index, game -> game.key to 1000L - index }.toMap()
        assertEquals(free.last(), FlashcardCatalog.nextGame(0, false, played))
    }

    @Test
    fun `unlocked categories follow the level and PRO+`() {
        val starter = FlashcardCatalog.levelBoxes.first().categories
        val free = FlashcardCatalog.unlockedCategories(level = 4, hasProPlus = false)
        assertEquals(starter.filter { !it.isPro }, free)

        val paid = FlashcardCatalog.unlockedCategories(level = 4, hasProPlus = true)
        assertEquals(starter, paid)

        val nextBox = FlashcardCatalog.levelBoxes[1]
        val levelFive = FlashcardCatalog.unlockedCategories(level = nextBox.range.first, hasProPlus = false)
        assertTrue(nextBox.categories.filter { !it.isPro }.all { it in levelFive })
    }

    @Test
    fun `categories ranking PRO fields stay PRO+`() {
        val specs = FlashcardCatalog.levelBoxes.flatMap { it.categories }
        for (key in QuestionGenerators.proFieldKeys) {
            val spec = specs.first { it.key == key }
            assertTrue("$key ranks Tier.PRO data and must be gated", spec.isPro)
        }
    }

    @Test
    fun `every exam covers the boxes above it and nothing below`() {
        for (exam in FlashcardCatalog.exams) {
            val covered = FlashcardCatalog.categoriesForExam(exam).map { it.key }
            assertEquals("an exam must not repeat a category", covered.size, covered.distinct().size)
            assertTrue(covered.isNotEmpty())
            // The box the exam sits under is included; the one after it is not.
            val nextBox = FlashcardCatalog.levelBoxes.firstOrNull { it.range.first > exam.unlockLevel }
            if (nextBox != null) {
                assertTrue(
                    "exam ${exam.key} leaked a category from level ${nextBox.range.first}",
                    nextBox.categories.none { it.key in covered }
                )
            }
        }
    }

    @Test
    fun `exam length grows with the ground it covers`() {
        val lengths = FlashcardCatalog.exams.map {
            FlashcardCatalog.examQuestionCount(it, "hard")
        }
        assertEquals(lengths.sorted(), lengths)
        assertTrue("the first exam should keep its original length", lengths.first() == 30)
        assertTrue("exams should not become unplayably long", lengths.last() <= 60)
    }

    @Test
    fun `every level box offers at least one free category`() {
        for (box in FlashcardCatalog.levelBoxes) {
            assertTrue(
                "level ${box.range.first} is entirely PRO+",
                box.categories.any { !it.isPro }
            )
        }
    }
}
