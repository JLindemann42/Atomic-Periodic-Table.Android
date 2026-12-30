package com.jlindemann.science.widgets

import android.content.Context
import android.content.SharedPreferences
import com.jlindemann.science.ai.core.AndroidStrings
import com.jlindemann.science.ai.data.AssetElementSource
import com.jlindemann.science.ai.data.KnowledgeStore
import com.jlindemann.science.quiz.GeneratorContext
import com.jlindemann.science.quiz.NameGenerator
import com.jlindemann.science.quiz.QuestionGenerators
import com.jlindemann.science.quiz.QuizQuestion
import com.jlindemann.science.study.StudyStore
import com.jlindemann.science.util.XpManager
import com.jlindemann.science.utils.ElementDataLoader
import com.jlindemann.science.utils.EntitlementManager
import com.jlindemann.science.utils.FlashcardCatalog
import com.jlindemann.science.utils.StreakManager
import org.json.JSONArray
import org.json.JSONObject

/**
 * A card on the home screen.
 *
 * @property number tells it from the card before, so that a late tap does not count for the next one
 * @property picked the option that was tapped, or null while it is unanswered
 * @property gainedXp what the answer gave
 */
data class WidgetCard(val number: Int, val question: QuizQuestion, val picked: Int? = null, val gainedXp: Int = 0) {
    val isAnswered: Boolean get() = picked != null
    val isRight: Boolean get() = picked != null && question.alternatives.getOrNull(picked) == question.correctAnswer
}

/**
 * The cards of the Flashcards widget: one at a time, the same on every widget. Some are made ahead and kept, because
 * reading the element data takes longer than a tap should.
 *
 * They count as the questions of a quiz in the chat do: XP with the user's bonus, no lives lost and no time limit.
 * As in the games, a day with an answer counts for the streak.
 */
object FlashcardDeck {

    private const val PREFS = "flashcard_widget"
    private const val KEY_LANGUAGE = "language"
    private const val KEY_NUMBER = "number"
    private const val KEY_PICKED = "picked"
    private const val KEY_XP = "xp"
    private const val KEY_CARDS = "cards"
    private const val BATCH = 12

    /** The games whose answers fit on a button: names, symbols and small numbers. */
    private val GENERATORS = NameGenerator.all + listOfNotNull(
        QuestionGenerators.forCategory("element_classifications"),
        QuestionGenerators.forCategory("odd_one_out_series"),
        QuestionGenerators.forCategory("periodic_period"),
        QuestionGenerators.forCategory("periodic_group"),
        QuestionGenerators.forCategory("valence_electrons")
    )

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The card to show, or null when none can be made. Not on the main thread. */
    @Synchronized
    fun current(context: Context): WidgetCard? {
        val prefs = prefs(context)
        val language = ElementDataLoader.getAppLanguage(context)
        val kept = read(prefs)
        if (kept.isEmpty() || prefs.getString(KEY_LANGUAGE, null) != language) {
            val made = make(context, language).ifEmpty { return null }
            put(prefs, made, prefs.getInt(KEY_NUMBER, 0) + 1, language)
            return WidgetCard(prefs.getInt(KEY_NUMBER, 0), made.first())
        }
        val picked = prefs.getInt(KEY_PICKED, -1).takeIf { it >= 0 }
        return WidgetCard(prefs.getInt(KEY_NUMBER, 0), kept.first(), picked, prefs.getInt(KEY_XP, 0))
    }

    /** Answer card [number] with its [option]. Does nothing when it is not the card shown, or was answered already. */
    @Synchronized
    fun answer(context: Context, number: Int, option: Int) {
        val card = current(context) ?: return
        if (card.number != number || card.isAnswered || option !in card.question.alternatives.indices) return
        val question = card.question
        val answered = card.copy(picked = option)
        val gained = if (answered.isRight) XpManager.withBonus(context, question.baseXp) else 0
        // First, so that being stopped halfway cannot give the XP twice.
        prefs(context).edit().putInt(KEY_PICKED, option).putInt(KEY_XP, gained).commit()
        XpManager.addXp(context, gained)
        StreakManager.recordPlay(context)
        StudyStore.record(context, question.category, question.subjectKey, answered.isRight)
    }

    /** Go on from card [number], once it is answered. */
    @Synchronized
    fun next(context: Context, number: Int) {
        val card = current(context) ?: return
        if (card.number != number || !card.isAnswered) return
        val prefs = prefs(context)
        val language = ElementDataLoader.getAppLanguage(context)
        val left = read(prefs).drop(1).ifEmpty { make(context, language) }
        if (left.isNotEmpty()) put(prefs, left, number + 1, language)
    }

    private fun make(context: Context, language: String): List<QuizQuestion> {
        val source = AssetElementSource(context.assets)
        val store = KnowledgeStore.get(source) ?: return emptyList()
        val strings = AndroidStrings(context, language)
        return cards(
            GeneratorContext(store, KnowledgeStore.overlay(source, language), strings, "easy"),
            XpManager.getCurrentLevel(context), EntitlementManager.isProPlus(context), BATCH
        )
    }

    /** [count] cards from the games that someone at [level] has unlocked, as evenly from each as it goes. */
    internal fun cards(context: GeneratorContext, level: Int, hasProPlus: Boolean, count: Int): List<QuizQuestion> {
        val unlocked = FlashcardCatalog.unlockedCategories(level, hasProPlus).map { it.key }
        val games = GENERATORS.filter { it.categoryKey in unlocked }
        if (games.isEmpty()) return emptyList()
        val each = (count + games.size - 1) / games.size
        return games.flatMap { game -> game.generate(context, each).map { it.copy(category = game.categoryKey) } }
            .filter { it.correctAnswer in it.alternatives }
            .shuffled(context.random).take(count)
    }

    private fun put(prefs: SharedPreferences, cards: List<QuizQuestion>, number: Int, language: String) {
        prefs.edit().putString(KEY_LANGUAGE, language).putString(KEY_CARDS, encode(cards)).putInt(KEY_NUMBER, number)
            .remove(KEY_PICKED).remove(KEY_XP).commit()
    }

    private fun read(prefs: SharedPreferences): List<QuizQuestion> =
        runCatching { decode(prefs.getString(KEY_CARDS, null) ?: return emptyList()) }.getOrDefault(emptyList())

    private fun encode(cards: List<QuizQuestion>): String = JSONArray(cards.map { card ->
        JSONObject().put("question", card.question).put("answer", card.correctAnswer)
            .put("options", JSONArray(card.alternatives)).put("xp", card.baseXp)
            .putOpt("category", card.category).putOpt("subject", card.subjectKey)
    }).toString()

    private fun decode(text: String): List<QuizQuestion> {
        val cards = JSONArray(text)
        return (0 until cards.length()).map { cards.getJSONObject(it) }.map { card ->
            val options = card.getJSONArray("options")
            QuizQuestion(
                card.getString("question"), card.getString("answer"), (0 until options.length()).map(options::getString),
                card.getInt("xp"), card.optString("subject").ifEmpty { null }, card.optString("category").ifEmpty { null }
            )
        }
    }
}
