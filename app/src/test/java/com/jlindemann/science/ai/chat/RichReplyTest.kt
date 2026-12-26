package com.jlindemann.science.ai.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The quiz card and element tile a reply carries, and their string form on a ChatMessage. */
class RichReplyTest {

    private val asking = QuizView(
        lead = "A quiz of **5 questions**.", verdict = QuizVerdict.WRONG, verdictText = "Not quite: **Na**.",
        gainedXp = 0, index = 1, total = 5, question = "Which is a halogen?", options = listOf("F", "Na", "Ar"),
        answer = "F", correct = 1, xp = 10, summary = null, answered = 1
    )

    @Test
    fun aQuizViewSurvivesTheCodec() {
        assertEquals(asking, RichReplyCodec.decodeQuiz(RichReplyCodec.encode(asking)))
        val done = asking.copy(question = null, options = emptyList(), summary = "That's the quiz", answered = 5)
        assertEquals(done, RichReplyCodec.decodeQuiz(RichReplyCodec.encode(done)))
        assertTrue(asking.asking)
        assertTrue(done.finished)
        assertFalse(done.asking)
    }

    @Test
    fun aTileSurvivesTheCodec() {
        val tile = ElementTile("gold", 79, "Au", "Gold", "TRANSITION_METAL", "Transition metal", listOf("196.97 u", "Solid"))
        assertEquals(tile, RichReplyCodec.decodeTile(RichReplyCodec.encode(tile)))
    }

    @Test
    fun malformedValuesDecodeToNull() {
        assertNull(RichReplyCodec.decodeQuiz(null))
        assertNull(RichReplyCodec.decodeQuiz("nonsense"))
        assertNull(RichReplyCodec.decodeTile("T\u001Fgold"))
    }

    @Test
    fun aRunCarriesItsCardFromStartToScore() {
        org.junit.Assume.assumeTrue(ChatFixture.available)
        val chat = ChatFixture.chat(11)
        var reply = chat.ask("give me 3 quiz questions")
        val first = reply.quiz
        assertNotNull(reply.text, first)
        assertTrue(first!!.asking)
        assertEquals(0, first.index)
        assertEquals(chat.quizRun!!.current.correctAnswer, first.answer)
        assertTrue(first.options.contains(first.answer))

        repeat(3) {
            val question = reply.quiz!!
            reply = chat.ask(question.answer!!)
            assertEquals(QuizVerdict.RIGHT, reply.quiz!!.verdict)
            assertTrue(reply.quiz!!.gainedXp > 0)
        }
        val end = reply.quiz!!
        assertTrue(end.finished)
        assertEquals(3, end.correct)
        assertEquals(3, end.answered)
    }

    @Test
    fun anOverviewCarriesItsTile() {
        org.junit.Assume.assumeTrue(ChatFixture.available)
        val tile = ChatFixture.chat(12).ask("tell me about gold").tile
        assertNotNull(tile)
        assertEquals(79, tile!!.atomicNumber)
        assertEquals("Au", tile.symbol)
    }
}
