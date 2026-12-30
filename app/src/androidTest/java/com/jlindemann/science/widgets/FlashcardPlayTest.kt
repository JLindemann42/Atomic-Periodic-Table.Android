package com.jlindemann.science.widgets

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.jlindemann.science.util.XpManager
import com.jlindemann.science.utils.StreakManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Plays cards as taps on the widget do. */
class FlashcardPlayTest {

    private val app: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun newDeck() {
        app.getSharedPreferences("flashcard_widget", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun card() = FlashcardDeck.current(app)!!
    private fun WidgetCard.right() = question.alternatives.indexOf(question.correctAnswer)

    @Test
    fun aRightAnswerGivesItsXpOnce() {
        val card = card()
        val before = XpManager.getXp(app)
        val expected = XpManager.withBonus(app, card.question.baseXp)
        repeat(3) { FlashcardDeck.answer(app, card.number, card.right()) }
        assertEquals(before + expected, XpManager.getXp(app))
        assertTrue(card().isRight)
        assertEquals(expected, card().gainedXp)
        assertTrue(StreakManager.playedToday(app))
    }

    @Test
    fun aWrongAnswerGivesNothingAndStands() {
        val card = card()
        val before = XpManager.getXp(app)
        FlashcardDeck.answer(app, card.number, (card.right() + 1) % card.question.alternatives.size)
        FlashcardDeck.answer(app, card.number, card.right())
        assertEquals(before, XpManager.getXp(app))
        assertTrue(card().isAnswered)
        assertFalse(card().isRight)
    }

    @Test
    fun theNextCardComesOnlyAfterAnAnswerAndTheDeckNeverRunsOut() {
        val first = card()
        FlashcardDeck.next(app, first.number)
        assertEquals(first, card())
        repeat(30) {
            val card = card()
            assertFalse(card.isAnswered)
            FlashcardDeck.answer(app, card.number, card.right())
            FlashcardDeck.next(app, card.number)
            // A second tap that was on its way does not skip a card.
            FlashcardDeck.next(app, card.number)
            assertEquals(card.number + 1, card().number)
        }
        assertNotEquals(first.question, card().question)
    }
}
