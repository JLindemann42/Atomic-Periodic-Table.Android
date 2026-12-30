package com.jlindemann.science.widgets

import com.jlindemann.science.ai.core.StringProvider
import com.jlindemann.science.ai.data.KnowledgeStore
import com.jlindemann.science.ai.data.TestAssets
import com.jlindemann.science.quiz.GeneratorContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

class FlashcardDeckTest {

    private lateinit var store: KnowledgeStore

    private object Strings : StringProvider {
        override val language = "en"
        override fun array(id: Int) = emptyList<String>()
        override fun get(id: Int, vararg args: Any): String = if (args.isEmpty()) "s$id" else "$id:${args.joinToString()}"
    }

    @Before
    fun setUp() {
        assumeTrue(TestAssets.available())
        KnowledgeStore.clear()
        store = KnowledgeStore.build(TestAssets.elementTable())
    }

    private fun cards(level: Int, hasProPlus: Boolean = false, count: Int = 12, seed: Int = 5) =
        FlashcardDeck.cards(GeneratorContext(store, null, Strings, "easy", Random(seed)), level, hasProPlus, count)

    @Test
    fun `a card has its answer among distinct options that a widget has buttons for`() {
        for (seed in 1..50) for (card in cards(level = 50, hasProPlus = true, seed = seed)) {
            assertTrue(card.toString(), card.alternatives.size in 2..4)
            assertEquals(card.toString(), card.alternatives.size, card.alternatives.distinct().size)
            assertEquals(card.toString(), 1, card.alternatives.count { it == card.correctAnswer })
            assertTrue(card.toString(), card.baseXp > 0)
        }
    }

    @Test
    fun `cards come from the games that are unlocked`() {
        fun games(level: Int, hasProPlus: Boolean) =
            (1..20).flatMap { cards(level, hasProPlus, seed = it) }.mapNotNull { it.category }.toSet()
        assertEquals(setOf("element_symbols", "element_names", "element_classifications", "odd_one_out_series"), games(1, false))
        assertTrue("atomic_number" in games(5, false))
        assertTrue("periodic_group" !in games(50, false))
        assertTrue("periodic_group" in games(50, true))
    }

    @Test
    fun `a deck is as long as asked for`() = assertEquals(12, cards(level = 1).size)

    @Test
    fun `an answer counts as right only when it is the right one`() {
        val card = WidgetCard(1, cards(level = 1).first())
        val right = card.question.alternatives.indexOf(card.question.correctAnswer)
        assertTrue(!card.isAnswered && !card.isRight)
        assertTrue(card.copy(picked = right).isRight)
        val wrong = card.copy(picked = (right + 1) % card.question.alternatives.size)
        assertTrue(wrong.isAnswered && !wrong.isRight)
    }
}
