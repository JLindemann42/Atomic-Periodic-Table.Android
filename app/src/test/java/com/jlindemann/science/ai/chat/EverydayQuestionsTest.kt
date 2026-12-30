package com.jlindemann.science.ai.chat

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/**
 * Everyday questions the engine misread or left unanswered. The website and Windows are held to the same rows
 * (`tests/ai/ai.test.mjs`, `EverydayQuestionsTest`).
 */
class EverydayQuestionsTest {

    @Before fun setUp() = assumeTrue(ChatFixture.available)

    @Test fun areAnswered() {
        val rows = listOf(
            "which elements boil below 0 °C" to "11",
            "which elements boil below 0 degrees celsius" to "11",
            "which elements have a density below 0.5" to "11",
            "elements in period 4" to "Potassium",
            "elements in group 17" to "Fluorine",
            "elements in group 17 and period 4" to "Bromine",
            "lightest element" to "Hydrogen",
            "Fe₂O₃ molar mass" to "159.69",
            "how many moles in 10 g of NaCl" to "0.17",
            "what is the ph of 0.001 M NaOH" to "0.001 M solution",
            "100 km to miles" to "62.14 mi",
            "how many kilometers are in 5 miles" to "8.047 km",
            "which alkali metal is the most reactive" to "Caesium",
            "what is the most reactive element" to "Fluorine",
            "show me gold" to "79",
            "what is a covalent bond" to "covalent bond",
            "what's the difference between ionic and covalent bonds" to "ionic",
            "how do i balance an equation" to "both sides",
            "what is H2SO4" to "98.07",
            "is AgCl soluble in water" to "insoluble",
            "how many electrons does Fe3+ have" to "23 electrons",
            "what is the mass of 2 moles of water" to "**2 mol** of H2O has a mass of **36.03 g**, at 18.01 g/mol.\n**2 mol** contains",
            "how many atoms are in 12 g of carbon" to "6.02 × 10²³",
            "is helium a noble gas" to "Yes.",
            "is iron a noble gas" to "No.",
            "what is 25% of 80" to "= 20",
            "is tin denser than tungsten" to "No",
            "what is the most abundant element in the earth's crust" to "Oxygen"
        )
        for ((message, expected) in rows) {
            val reply = ChatFixture.chat(1).ask(message)
            assertNotEquals(message, ReplySource.DECLINED, reply.source)
            assertTrue("$message -> ${reply.text}", reply.text.contains(expected))
        }
    }

    @Test fun aWordAloneIsUnderstood() {
        for (message in listOf("hi", "help", "vem är du"))
            assertEquals(message, ReplySource.PERSONALITY, ChatFixture.chat(1).ask(message).source)
    }

    @Test fun whatHasNoAnswerIsStillDeclined() {
        for (message in listOf("what is element 119", "most reactive transition metal"))
            assertEquals(message, ReplySource.DECLINED, ChatFixture.chat(1).ask(message).source)
    }

    /** Asked in a chat in that language: the explanation in that language, with no note that it is only in English. */
    @Test fun anExplanationIsGivenInTheLanguageThatListsTheQuestion() {
        val rows = listOf(
            Triple("sv", "Vad är en atom?", "En **atom** är den minsta delen av ett g"),
            Triple("af", "Wat is 'n atoom?", "'n **Atoom** is die kleinste deeltjie va"),
            Triple("de", "Was ist Natriumhydrogencarbonat?", "**Natron** ist Natriumhydrogencarbonat,"),
            Triple("de", "Was ist Calciumcarbonat?", "**Calciumcarbonat, CaCO₃** (100,09 g/mol"),
            Triple("es", "¿Qué es un átomo?", "Un **átomo** es la partícula más pequeña"),
            Triple("fil", "Le Chatelier's principle", "**Le Chatelier’s principle**: kapag gina"),
            Triple("fr", "Qu'est-ce qu'un atome ?", "Un **atome** est la plus petite particul"),
            Triple("hi", "परमाणु क्या है?", "**परमाणु** किसी तत्व का सबसे छोटा कण है"),
            Triple("it", "Che cos'è un atomo?", "Un **atomo** è la più piccola particella"),
            Triple("pt", "O que é um átomo?", "Um **átomo** é a menor partícula de um e"),
            Triple("ur", "ایٹم کیا ہے؟", "**ایٹم** کسی عنصر کا سب سے چھوٹا ذرہ ہے"),
            Triple("zh", "什么是原子？", "**原子**是仍然属于某种元素的最小粒子。")
        )
        for ((language, message, expected) in rows) {
            val text = ChatFixture.chat(1, language).ask(message).text
            assertTrue("$message -> $text", text.contains(expected))
            val note = ChatFixture.strings(language).get(com.jlindemann.science.R.string.ai_dataset_english_note)
            assertFalse("$message -> $text", text.contains(note))
        }
    }

    @Test fun phosphorusIsNoPlural() =
        assertEquals(listOf("phosphorus", "electron"), GuideAnswers.tokens("Phosphorus electrons"))
}
