package com.jlindemann.science.quiz

import androidx.annotation.StringRes
import com.jlindemann.science.R
import com.jlindemann.science.ai.data.ElementRecord

/**
 * The games that only need an element's name, symbol and number, for a card outside `LearningGamesActivity`, which
 * asks them from its own lookup. Not in [QuestionGenerators], so that the game itself stays as it is.
 */
class NameGenerator private constructor(
    override val categoryKey: String,
    override val baseXp: Int,
    @StringRes private val question: Int,
    private val asked: GeneratorContext.(ElementRecord) -> String,
    private val answer: GeneratorContext.(ElementRecord) -> String
) : QuestionGenerator {

    override fun generate(ctx: GeneratorContext, count: Int): List<QuizQuestion> {
        val pool = ctx.store.elements.filter(ctx::inScope).shuffled(ctx.random).take(count)
        return pool.map { element ->
            val correct = ctx.answer(element)
            // Neighbours make a better question than elements from anywhere: He among H, Li and Be.
            val wrongs = ctx.store.elements
                .sortedBy { kotlin.math.abs(it.atomicNumber - element.atomicNumber) }
                .map { ctx.answer(it) }.filter { it != correct }.distinct()
                .take(NEIGHBOURS).shuffled(ctx.random).take(3)
            QuizQuestion(
                question = ctx.string(question, ctx.asked(element)),
                correctAnswer = correct,
                alternatives = (wrongs + correct).shuffled(ctx.random),
                baseXp = baseXp,
                subjectKey = element.key,
                category = categoryKey
            )
        }
    }

    companion object {
        private const val NEIGHBOURS = 12

        val all = listOf(
            NameGenerator("element_symbols", 10, R.string.question_element_symbol, { name(it) }, { it.symbol }),
            NameGenerator("element_names", 10, R.string.question_element_name, { it.symbol }, { name(it) }),
            NameGenerator("atomic_number", 20, R.string.question_atomic_number, { name(it) }, { it.atomicNumber.toString() })
        )
    }
}
