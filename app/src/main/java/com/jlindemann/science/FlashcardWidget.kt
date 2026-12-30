package com.jlindemann.science

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import com.jlindemann.science.ai.AIPersonality
import com.jlindemann.science.utils.ElementDataLoader
import com.jlindemann.science.utils.FlashcardCatalog
import com.jlindemann.science.utils.StreakManager
import com.jlindemann.science.widgets.DailyWidget
import com.jlindemann.science.widgets.FlashcardDeck
import com.jlindemann.science.widgets.WidgetCard
import com.jlindemann.science.widgets.WidgetLayout
import com.jlindemann.science.widgets.WidgetSize

/**
 * Flashcards Widget.
 * A flashcard that is played on the home screen: a tap on an option answers it, and the next tap brings another card.
 */
class FlashcardWidget : DailyWidget<FlashcardWidget.Play>() {

    /** @property texts in the app's language, which need not be the launcher's */
    class Play(val card: WidgetCard, val streak: Int, val texts: Context)

    override val defaultSize = WidgetSize(300, 180)

    override fun today(context: Context): Play? {
        val texts = AIPersonality.getLocalizedContext(context, ElementDataLoader.getAppLanguage(context))
        return FlashcardDeck.current(context)?.let { Play(it, StreakManager.getCurrentStreak(context), texts) }
    }

    /** Without the answer, for someone who has not played it. */
    override fun preview(context: Context): RemoteViews? =
        load(context)?.let { draw(context, Play(it.card.copy(picked = null), it.streak, it.texts), defaultSize) }

    override fun onReceive(context: Context, intent: Intent) {
        val play: (Int) -> Unit = when (intent.action) {
            ACTION_ANSWER -> { number -> FlashcardDeck.answer(context, number, intent.getIntExtra(EXTRA_OPTION, -1)) }
            ACTION_NEXT -> { number -> FlashcardDeck.next(context, number) }
            else -> return super.onReceive(context, intent)
        }
        inBackground {
            play(intent.getIntExtra(EXTRA_CARD, -1))
            updatePlaced(context)
            // An answer can have added a day to the streak.
            if (intent.action == ACTION_ANSWER) LearnWidget().updatePlaced(context)
        }
    }

    override fun draw(context: Context, content: Play, size: WidgetSize): RemoteViews {
        val card = content.card
        val texts = content.texts
        val options = card.question.alternatives
        val fontScale = context.resources.configuration.fontScale
        val game = FlashcardCatalog.levelBoxes.flatMap { it.categories }.firstOrNull { it.key == card.question.category }
        val layout = when (Shape.of(size, options, fontScale)) {
            Shape.ROW -> R.layout.flashcard_widget
            Shape.GRID -> R.layout.flashcard_widget_grid
            Shape.STACK -> R.layout.flashcard_widget_stacked
        }
        return RemoteViews(context.packageName, layout).apply {
            show(R.id.widget_card_header, size.height >= HEADER_FROM * fontScale)
            // The whole widget leads on once the card is answered, so a low one can do without its button.
            show(R.id.widget_card_footer, size.height >= FOOTER_FROM * fontScale)
            setTextViewText(R.id.widget_title, texts.getString(game?.labelRes ?: R.string.flashcards_title))
            show(R.id.widget_card_streak, content.streak > 0)
            setTextViewText(
                R.id.widget_card_streak_days,
                texts.resources.getQuantityString(R.plurals.widget_streak_days, content.streak, content.streak)
            )
            setTextViewText(R.id.widget_question, card.question.question)
            OPTIONS.forEachIndexed { index, view ->
                show(view, index < options.size)
                if (index < options.size) bindOption(context, this, view, content, index)
            }
            show(R.id.widget_options_rest, options.size > 2)
            setTextViewText(R.id.widget_card_status, status(content))
            setTextViewText(
                R.id.widget_card_button, texts.getString(if (card.isAnswered) R.string.widget_next_card else R.string.widget_play_round)
            )

            val next = tap(context, ACTION_NEXT, card.number)
            val practice = WidgetLayout.openAfresh(context, "flashcards", "OPEN_FLASHCARDS") { putExtra("show_flashcard_results", true) }
            val round = if (game == null) practice else WidgetLayout.play(context, game.key)
            setOnClickPendingIntent(R.id.widget_card_button, if (card.isAnswered) next else round)
            setOnClickPendingIntent(R.id.widget_container, if (card.isAnswered) next else practice)
        }
    }

    private fun RemoteViews.show(view: Int, isShown: Boolean) = setViewVisibility(view, if (isShown) View.VISIBLE else View.GONE)

    private fun status(content: Play): String {
        val card = content.card
        val texts = content.texts
        return when {
            !card.isAnswered -> texts.getString(R.string.widget_answer_here)
            card.isRight -> "${texts.getString(R.string.correct)}  ${texts.getString(R.string.result_xp_gained, card.gainedXp)}"
            else -> texts.getString(R.string.wrong)
        }
    }

    /** The right option is marked whatever was picked, and the one picked when it was wrong. */
    private fun bindOption(context: Context, views: RemoteViews, view: Int, content: Play, index: Int) {
        val card = content.card
        val text = card.question.alternatives[index]
        val isRight = card.isAnswered && text == card.question.correctAnswer
        val isWrong = card.picked == index && !isRight
        // The space keeps the mark on the option's own line.
        views.setTextViewText(view, if (isRight) "✓\u00A0$text" else if (isWrong) "✗\u00A0$text" else text)
        views.setInt(
            view, "setBackgroundResource",
            if (isRight) R.drawable.bg_widget_option_right else if (isWrong) R.drawable.bg_widget_option_wrong
            else R.drawable.bg_widget_option
        )
        // A mark is only a sign to look at.
        views.setContentDescription(
            view,
            if (isRight) content.texts.getString(R.string.correct_answer, text)
            else if (isWrong) "$text, ${content.texts.getString(R.string.wrong)}" else text
        )
        views.setOnClickPendingIntent(
            view, if (card.isAnswered) tap(context, ACTION_NEXT, card.number) else tap(context, ACTION_ANSWER, card.number, index)
        )
    }

    /** The address is what tells one card's and option's tap from another's: Android does not look at the extras. */
    private fun tap(context: Context, action: String, card: Int, option: Int = -1): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, FlashcardWidget::class.java).setAction(action).setData(Uri.parse("atomic-widget:card/$card/$option"))
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            .putExtra(EXTRA_CARD, card).putExtra(EXTRA_OPTION, option),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** How the options stand: beside each other when they are as short as a symbol, and otherwise by the widget's room. */
    enum class Shape {
        ROW, GRID, STACK;

        companion object {
            /** A bold letter and an option's padding, in the widest that a short answer is. */
            private const val LETTER = 11
            private const val OPTION_CHROME = 22
            private const val MARK = 2

            fun of(size: WidgetSize, options: List<String>, fontScale: Float = 1f): Shape {
                val longest = options.maxOf { it.length } + MARK
                val width = (size.width - 24) / options.size
                return when {
                    size.height < 260 && width >= OPTION_CHROME + longest * LETTER * fontScale -> ROW
                    size.height >= 210 && size.width < 260 -> STACK
                    else -> GRID
                }
            }
        }
    }

    internal companion object {
        const val ACTION_ANSWER = "com.jlindemann.science.WIDGET_ANSWER"
        const val ACTION_NEXT = "com.jlindemann.science.WIDGET_NEXT_CARD"
        const val EXTRA_CARD = "card"
        const val EXTRA_OPTION = "option"

        private const val HEADER_FROM = 140
        private const val FOOTER_FROM = 165

        private val OPTIONS = listOf(R.id.widget_option_1, R.id.widget_option_2, R.id.widget_option_3, R.id.widget_option_4)
    }
}
