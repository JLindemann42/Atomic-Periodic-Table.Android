package com.jlindemann.science.ai.chat

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.jlindemann.science.ai.core.Intent
import com.jlindemann.science.ai.data.DeepLinkTarget
import com.jlindemann.science.learn.LearnBlock
import com.jlindemann.science.learn.LearnEntry
import com.jlindemann.science.learn.LearnSection
import com.jlindemann.science.learn.WordPressPosts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class GuideAnswersTest {

    private val curated: Map<String, String> by lazy {
        GuideAnswers.curated(File("src/main/assets/${GuideAnswers.ASSET}").readText())
    }

    private fun guide(id: String, title: String, vararg blocks: LearnBlock) =
        LearnEntry(id, LearnEntry.GUIDE, "chemistry", title = title, tile = "Gu", minutes = 1, sections = listOf(LearnSection(title, blocks.toList())))

    private val small by lazy {
        GuideAnswers.build(
            listOf(
                guide(
                    "post-1", "Valence electrons",
                    LearnBlock(LearnBlock.ASK, options = listOf("Why is fluorine so reactive?", "Not answered anywhere?")),
                    LearnBlock(LearnBlock.QUIZ, question = "<strong>How many valence electrons does oxygen have?</strong>", options = listOf("2", "<b>6</b>", "8"), correct = 1)
                )
            ),
            curated
        )
    }

    @Test
    fun `a suggested question is answered from the curated answers, and one without an answer is left alone`() {
        assertEquals(2, small.size)
        val found = small.match("why is fluorine so reactive")!!
        assertEquals(GuideQuestion.ASK, found.kind)
        assertEquals(curated["Why is fluorine so reactive?"], found.answer)
        assertNull(small.match("Not answered anywhere?"))
    }

    @Test
    fun `a quiz question is answered by its right option, and never for another element`() {
        val found = small.match("How many valence electrons does oxygen have?")!!
        assertEquals("6", found.answer)
        assertEquals("post-1", found.entryId)
        assertNull(small.match("How many valence electrons does nitrogen have?"))
        assertNull(small.match("How many electrons"))
    }

    @Test
    fun `the chat answers a guide's question with the guide a tap away`() {
        assumeTrue(ChatFixture.available)
        val reply = ChatFixture.chat(guides = small).ask("How many valence electrons does oxygen have?")
        assertEquals(ReplySource.GUIDE, reply.source)
        assertTrue(reply.text, reply.text.contains("Valence electrons") && reply.text.endsWith("**6**"))
        assertEquals(DeepLinkTarget.GUIDE, reply.actions.single().target)
        assertEquals("post-1", reply.actions.single().args["id"])
    }

    @Test
    fun `maths as the guides ask it`() {
        val strings = ChatFixture.strings()
        assumeTrue(ChatFixture.available)
        assertEquals("**2 + 3 × 4 = 14**", GuideMaths.answer("2 + 3 × 4", strings))
        assertEquals("**(2 + 3) × 4 = 20**", GuideMaths.answer("What is (2 + 3) × 4?", strings))
        assertEquals("**2³ = 8**", GuideMaths.answer("What is 2³?", strings))
        assertTrue(GuideMaths.answer("Solve 5x = 35", strings)!!.startsWith("**x = 7**"))
        assertTrue(GuideMaths.answer("Solve 2y + 3 = 11", strings)!!.startsWith("**y = 4**"))
        assertTrue(GuideMaths.answer("What is 3/4 as a decimal?", strings)!!.contains("**0.75**"))
        assertTrue(GuideMaths.answer("Round 12.47 to one decimal place", strings)!!.contains("**12.5**"))
        assertTrue(GuideMaths.answer("If y = 4, what is 3y?", strings)!!.contains("**12**"))
        assertTrue(GuideMaths.answer("What is the square root of 81?", strings)!!.contains("= 9**"))
        // Not sums: left to the rest of Ask Atomic.
        for (other in listOf("What is the density of gold?", "H2O", "79", "PV = nRT", "Balance Fe + O2 -> Fe2O3", "Mass of 2 mol of water")) {
            assertNull(other, GuideMaths.answer(other, strings))
        }
    }

    /** The guides as the homepage has them, saved by the web build next to this repository. */
    private val homepage: List<LearnEntry>? by lazy {
        val saved = File("../../Atomic-Periodic-Table.Web/data/learn-posts.json").takeIf { it.isFile } ?: return@lazy null
        val posts = JsonParser.parseString(saved.readText()).asJsonArray.map { element ->
            element.asJsonObject.also { post ->
                post.add("_embedded", JsonObject().apply { add("wp:term", JsonArray().apply { add(post.get("terms")) }) })
            }
        }
        WordPressPosts.parse(Gson().toJson(posts))
    }

    @Test
    fun `every question the guides ask is answered, those with an answer of their own as the guide answers them`() {
        assumeTrue(ChatFixture.available)
        val entries = homepage
        assumeTrue("The web repository is not next to this one", entries != null)
        val answers = GuideAnswers.build(entries!!, curated)
        val asked = entries.filter { it.isGuide }.flatMap { it.sections }.flatMap { it.blocks }
        val suggested = asked.filter { it.type == LearnBlock.ASK }.flatMap { it.options.orEmpty() }
        assertTrue(suggested.size > 80)
        val failures = ArrayList<String>()
        for (question in suggested) {
            val answer = curated.entries.firstOrNull { it.key.equals(question, ignoreCase = true) }?.value
            if (answer == null) {
                failures.add("no curated answer: $question")
                continue
            }
            val reply = ChatFixture.chat(guides = answers).ask(question)
            when {
                reply.source == ReplySource.DECLINED -> failures.add("declined: $question")
                answer != "@engine" && reply.text != answer -> failures.add("other answer: $question → ${reply.text.take(80)}")
            }
        }
        val quiz = asked.filter { it.type == LearnBlock.QUIZ }
        assertTrue(quiz.size > 100)
        val explained = ArrayList<String>()
        for (block in quiz) {
            val question = org.jsoup.Jsoup.parse(block.question!!).text()
            val right = org.jsoup.Jsoup.parse(block.options!![block.correct!!]).text()
            val reply = ChatFixture.chat(guides = answers).ask(question)
            // An explanation that lists the question says more than its right option.
            val listed = reply.plan?.takeIf { it.intent in listOf(Intent.EXPLANATION, Intent.DATASET_LOOKUP) }?.literal
            if (reply.source == ReplySource.ENGINE && listed != null) {
                explained.add("$question [$right] → $listed")
                continue
            }
            // A sum is worked out rather than quoted, and a question also suggested for Ask Atomic gets the
            // fuller answer; either way the guide answers it.
            val quoted = reply.text.startsWith(ChatFixture.strings().get(com.jlindemann.science.R.string.ai_guide_from, ""))
            if (reply.source != ReplySource.GUIDE || (quoted && !reply.text.endsWith("**$right**"))) {
                failures.add("quiz: $question → ${reply.source} ${reply.text.take(80)}")
            }
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
        assertTrue(explained.joinToString("\n"), explained.size < quiz.size / 4)
    }

    @Test
    fun `an element question is still the engine's`() {
        assumeTrue(ChatFixture.available)
        val reply = ChatFixture.chat(guides = small).ask("What is the density of gold?")
        assertNotEquals(ReplySource.GUIDE, reply.source)
    }

    @Test
    fun `a guide does not answer for another formula, or for something more general`() {
        val guides = GuideAnswers(listOf(
            GuideQuestion(GuideQuestion.ASK, "Is ammonia an acid or a base?", "A weak base.", "post-3", "Acids"),
            GuideQuestion(GuideQuestion.QUIZ, "What is the molar mass of CO₂?", "44.01 g/mol", "post-4", "Moles"),
            GuideQuestion(GuideQuestion.ASK, "How many electrons does Cl⁻ have?", "18", "post-2", "Ions"),
            GuideQuestion(GuideQuestion.ASK, "Which group is calcium in, and what else is in it?", "Group 2.", "post-5", "Groups")
        ))
        for (other in listOf("molar mass of H2O and CO2", "define molar mass", "what is an acid and a base", "how many electrons does Fe3+ have")) {
            assertNull(other, guides.match(other))
        }
        assertEquals("post-4", guides.match("molar mass of CO2")!!.entryId)
        assertEquals("post-5", guides.match("what group is calcium in")!!.entryId)
    }

    @Test
    fun `a guide does not answer for what the chat is on`() {
        val guides = GuideAnswers(listOf(
            GuideQuestion(GuideQuestion.ASK, "What is density?", "Mass per volume.", "post-1", "Water"),
            GuideQuestion(GuideQuestion.ASK, "Which group is calcium in, and what else is in it?", "Group 2.", "post-5", "Groups")
        ))
        assertEquals("post-5", guides.match("which group is calcium in and what else is in it")!!.entryId)
        assumeTrue(ChatFixture.available)
        val chat = ChatFixture.chat(guides = guides)
        assertEquals("Mass per volume.", chat.ask("What is density?").text)
        chat.ask("Tell me about gold")
        for (question in listOf("What is its density?", "I have a gold ring. What is its density? And how much does it melt at?")) {
            val reply = chat.ask(question)
            assertTrue(reply.text, reply.text.contains("Gold's Density is 19.3"))
        }
    }
}
