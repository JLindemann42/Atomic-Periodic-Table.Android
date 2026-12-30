package com.jlindemann.science.ai.chat

import com.jlindemann.science.ai.cards.AnswerLayout
import com.jlindemann.science.ai.cards.ChatCard
import com.jlindemann.science.ai.cards.ChatCardCodec
import com.jlindemann.science.ai.cards.ChatCardKind
import com.jlindemann.science.ai.cards.at
import com.jlindemann.science.ai.cards.place
import com.jlindemann.science.ai.compose.storedName
import com.jlindemann.science.ai.corpus.QuestionCorpus
import com.jlindemann.science.ai.nlu.ClauseSplitter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Several things asked for in one message: `corpus/several.tsv` of the shared data, which every
 * platform passes, and what the cards of such an answer are stored and laid out by. Mirrors the web's
 * `tests/ai/several.test.mjs` and the Windows `SeveralQuestionsTest.cs`.
 */
class SeveralQuestionsTest {

    @Test
    fun severalThingsInOneMessageAreAllAnsweredWithTheCardsWhereTheyBelong() {
        assumeTrue("corpus not reachable", QuestionCorpus.available)
        val failures = ArrayList<String>()
        var chat: ChatOrchestrator? = null
        var last = ""
        var rows = 0
        for (line in QuestionCorpus.read("corpus", "several")!!.lines()) {
            if (line.isBlank() || line[0] == '#' || line.startsWith("id\t")) continue
            val cells = line.split('\t')
            val (id, session, language, query, says) = cells
            if (chat == null || session.isEmpty() || session != last) chat = ChatFixture.chat(1, language)
            last = session

            val reply = chat.ask(query.replace("\\n", "\n"))
            val places = AnswerLayout.layOut(reply.text, reply.cards).filter { it.cards.isNotEmpty() }
                .joinToString(" | ") { piece -> piece.cards.joinToString(" ") { "${it.kind.storedName()}:${it.elementKey}" } }
            if (places != cells[5]) failures.add("$id: cards $places, expected ${cells[5]}")
            val tiles = reply.tiles.joinToString(" ") { it.key }
            if (tiles != cells[6]) failures.add("$id: tiles $tiles, expected ${cells[6]}")
            var from = 0
            for (said in says.split(" | ")) {
                val at = reply.text.indexOf(said, from)
                if (at < 0) failures.add("$id: \"$said\" is missing from: ${reply.text.take(400)}") else from = at + said.length
            }
            rows++
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
        assertTrue(rows > 60)
    }

    @Test
    fun aCardStandsAfterTheSectionItBelongsTo() {
        val reply = ChatFixture.chat().ask("show the electron shell and crystal structure of iron and copper")
        val pieces = AnswerLayout.layOut(reply.text, reply.cards)
        assertEquals(listOf(2, 2, 0), pieces.map { it.cards.size })
        assertTrue(pieces[0].text, "### Electron Shell\n" in pieces[0].text)
        assertTrue(pieces[1].text, pieces[1].text.startsWith("### Crystal Structure\n"))
        assertTrue(pieces[2].text, pieces[2].text.startsWith("### Sources"))
        assertSame(reply.cards[0], reply.card)
    }

    @Test
    fun cardsAreStoredInOneTextWhichEarlierVersionsReadTheFirstCardOf() {
        val shell = ChatCard(ChatCardKind.ELECTRON_SHELL, "gold", "Gold").at(12)
        val trend = ChatCard(ChatCardKind.TREND_LINE, "fluorine", "Trend", mapOf("field" to "density", "keys" to "a,b"))
        val encoded = ChatCardCodec.encodeAll(listOf(shell, trend))

        val decoded = ChatCardCodec.decodeAll(encoded)
        assertEquals(listOf(shell, trend), decoded)
        assertEquals(12, decoded[0].place())
        assertNull(decoded[1].place())
        assertEquals("gold", ChatCardCodec.decode(encoded)!!.elementKey)
        assertEquals(ChatCardKind.ELECTRON_SHELL, ChatCardCodec.kindOf(encoded))
        assertEquals(listOf(trend), ChatCardCodec.decodeAll(ChatCardCodec.encode(trend)))
        assertEquals(emptyList<ChatCard>(), ChatCardCodec.decodeAll(null))
        assertNull(ChatCardCodec.encodeAll(emptyList()))

        assertTrue(ChatCardCodec.isLaidOut(encoded))
        assertTrue(ChatCardCodec.isLaidOut(ChatCardCodec.encode(shell)))
        assertTrue(ChatCardCodec.isLaidOut(ChatCardCodec.encode(trend.at(3))))
        assertFalse(ChatCardCodec.isLaidOut(ChatCardCodec.encode(trend)))
        assertFalse(ChatCardCodec.isLaidOut(null))
    }

    @Test
    fun tilesAreStoredInOneText() {
        val gold = ElementTile("gold", 79, "Au", "Gold", "TRANSITION_METAL", "Transition metal", listOf("196.97 u", "Solid"), at = 40)
        val tin = gold.copy(key = "tin", at = 90, facts = emptyList())
        assertEquals(listOf(gold, tin), RichReplyCodec.decodeTiles(RichReplyCodec.encodeTiles(listOf(gold, tin))))
        assertEquals(listOf(gold.copy(at = null)), RichReplyCodec.decodeTiles(RichReplyCodec.encode(gold.copy(at = null))))
        assertEquals("gold", RichReplyCodec.decodeTile(RichReplyCodec.encodeTiles(listOf(gold, tin)))!!.key)
    }

    @Test
    fun aTextIsCutWhereItsCardsStand() {
        fun card(key: String, at: Int? = null) =
            ChatCard(ChatCardKind.ELECTRON_SHELL, key, key).let { if (at == null) it else it.at(at) }
        fun cut(text: String, vararg cards: ChatCard) = AnswerLayout.layOut(text, cards.toList())
            .joinToString(" / ") { "${it.text}[${it.cards.joinToString(",") { c -> c.elementKey }}]" }

        assertEquals("one\n\ntwo[]", cut("one\n\ntwo"))
        assertEquals("one\n\ntwo[a]", cut("one\n\ntwo", card("a")))
        assertEquals("one[b,a] / two[c]", cut("one\n\ntwo", card("b", 3), card("a", 3), card("c")))
        assertEquals("one[a]", cut("one", card("a", 99)))
    }

    @Test
    fun questionsAreToldApartAndOneQuestionStaysOne() {
        assertEquals(
            listOf("What is an ion?", "Why is gold yellow?", "silver?"),
            ClauseSplitter.split("What is an ion? Why is gold yellow? And silver?")
        )
        assertEquals(listOf("density of gold", "what is steel"), ClauseSplitter.split("1. density of gold\n2. what is steel"))
        assertEquals(
            listOf("what is an atom", "how heavy is gold", "show iron's isotopes"),
            ClauseSplitter.split("what is an atom, how heavy is gold and show iron's isotopes")
        )
        for (one in listOf(
            "compare gold and silver", "tell me about gold and silver", "gold, which is dense",
            "elements that melt between 1000 and 2000 K", "what is 2.5 kg in pounds", "density of gold.",
            "why is gold yellow?", "😀 gold"
        )) assertNull(one, ClauseSplitter.split(one))
    }
}
