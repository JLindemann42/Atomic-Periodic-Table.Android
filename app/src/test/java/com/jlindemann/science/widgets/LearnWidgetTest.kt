package com.jlindemann.science.widgets

import com.jlindemann.science.LearnWidget
import com.jlindemann.science.LearnWidget.Parts
import com.jlindemann.science.learn.LearnContent
import com.jlindemann.science.learn.LearnEntry
import com.jlindemann.science.learn.LearnEntryState
import com.jlindemann.science.learn.LearnSection
import com.jlindemann.science.utils.FlashcardCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LearnWidgetTest {

    private fun entry(id: String, subject: String, published: Long, kind: String = LearnEntry.GUIDE) = LearnEntry(
        id, kind, subject, null, id, id.take(2), 5, List(4) { LearnSection("$it", emptyList()) }, published = published
    )

    private val content = LearnContent(
        listOf(
            entry("news", "chemistry", 9, LearnEntry.ARTICLE), entry("atoms", "chemistry", 3),
            entry("bonds", "chemistry", 4), entry("start", LearnEntry.INTRODUCTION, 1), entry("forces", "physics", 2)
        )
    )

    private fun guides(vararg states: Pair<String, LearnEntryState>, from: LearnContent = content) =
        LearnWidget.guides(from, mapOf(*states)).map { it.id }

    @Test
    fun `someone new gets the first guide of the first subject`() = assertEquals(listOf("start"), guides())

    @Test
    fun `a guide left unfinished comes first, with the rest of its subject after it`() =
        assertEquals(listOf("bonds", "atoms"), guides("bonds" to LearnEntryState(2, false, 50)))

    @Test
    fun `a finished guide leads on to the next one`() =
        assertEquals(listOf("bonds"), guides("atoms" to LearnEntryState(0, true, 50)))

    @Test
    fun `articles are left once every guide is read`() =
        assertEquals(listOf("news"), guides(*content.guides.map { it.id to LearnEntryState(0, true, 50) }.toTypedArray()))

    @Test
    fun `nothing fetched is nothing to read`() = assertEquals(emptyList<String>(), guides(from = LearnContent(emptyList())))

    private fun week(streak: Int, playedToday: Boolean) =
        (5 downTo 0).joinToString("") { if (LearnWidget.isPlayed(it, streak, playedToday)) "x" else "-" }

    @Test
    fun `the week marks the days of the streak`() {
        assertEquals("xxxxx-", week(5, false))
        assertEquals("-xxxxx", week(5, true))
        assertEquals("----x-", week(1, false))
        assertEquals("xxxxxx", week(40, true))
        assertEquals("------", week(0, false))
    }

    @Test
    fun `the games are those not played yet, and then those played longest ago`() {
        val unlocked = FlashcardCatalog.unlockedCategories(1, false)
        fun games(vararg played: Pair<String, Long>) = LearnWidget.nextGames(unlocked, mapOf(*played)).map { it.key }
        assertEquals(listOf("element_symbols", "element_names"), games())
        assertEquals(listOf("element_names", "element_classifications"), games("element_symbols" to 9L))
        val all = unlocked.mapIndexed { index, game -> game.key to 100L - index }.toTypedArray()
        assertEquals(FlashcardCatalog.nextGame(1, false, mapOf(*all)).key, games(*all).first())
    }

    @Test
    fun `parts give way as the widget gets lower`() {
        assertTrue(Parts.of(WidgetSize(150, 60), 1f).isCompact)
        assertTrue(Parts.of(WidgetSize(330, 60), 1f).isCompact)
        assertEquals(Parts(false, hasWeek = true, hasGames = false, guides = 0), Parts.of(WidgetSize(330, 150), 1f))
        assertEquals(Parts(false, hasWeek = true, hasGames = true, guides = 0), Parts.of(WidgetSize(300, 180), 1f))
        assertEquals(4, Parts.of(WidgetSize(330, 420), 1f).guides)
    }
}
