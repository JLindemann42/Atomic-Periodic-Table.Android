package com.jlindemann.science

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.jlindemann.science.activities.GuideActivity
import com.jlindemann.science.ai.AIPersonality
import com.jlindemann.science.learn.LearnContent
import com.jlindemann.science.learn.LearnEntry
import com.jlindemann.science.learn.LearnEntryState
import com.jlindemann.science.learn.LearnProgress
import com.jlindemann.science.learn.LearnStore
import com.jlindemann.science.learn.LearnSubject
import com.jlindemann.science.util.XpManager
import com.jlindemann.science.utils.ElementDataLoader
import com.jlindemann.science.utils.EntitlementManager
import com.jlindemann.science.utils.FlashcardCatalog
import com.jlindemann.science.utils.FlashcardCatalog.CategorySpec
import com.jlindemann.science.utils.OfflineMode
import com.jlindemann.science.utils.PlayedGames
import com.jlindemann.science.utils.StreakManager
import com.jlindemann.science.widgets.DailyWidget
import com.jlindemann.science.widgets.WidgetLayout
import com.jlindemann.science.widgets.WidgetSize
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Learn Widget.
 * The streak with the week it runs through, and the games to play next. A tall one also has the guides to go on with, and
 * a small one the streak alone.
 */
class LearnWidget : DailyWidget<LearnWidget.Learning>() {

    /**
     * @property games what to play next, the first of them with the Play button
     * @property guides what to read, starting with the guide that was left unfinished
     * @property texts in the app's language, which need not be the launcher's
     */
    class Learning(
        val streak: Int, val playedToday: Boolean, val games: List<CategorySpec>, val guides: List<LearnEntry>,
        val percentOf: (LearnEntry) -> Int, val texts: Context
    )

    override val defaultSize = WidgetSize(300, 180)

    override fun today(context: Context): Learning {
        val progress = LearnProgress(context)
        val unlocked = FlashcardCatalog.unlockedCategories(XpManager.getCurrentLevel(context), EntitlementManager.isProPlus(context))
        return Learning(
            StreakManager.getCurrentStreak(context), StreakManager.playedToday(context),
            nextGames(unlocked, PlayedGames.snapshot(context)),
            guides(LearnStore.content(context), progress.snapshot()), progress::percent,
            AIPersonality.getLocalizedContext(context, ElementDataLoader.getAppLanguage(context))
        )
    }

    override fun draw(context: Context, content: Learning, size: WidgetSize): RemoteViews {
        val fontScale = context.resources.configuration.fontScale
        val parts = Parts.of(size, fontScale)
        val texts = content.texts
        val streak = content.streak
        val play = WidgetLayout.play(context, content.games.first().key)

        if (parts.isCompact) return RemoteViews(context.packageName, R.layout.learn_widget_compact).apply {
            setTextViewText(
                R.id.widget_title,
                if (streak > 0) texts.resources.getQuantityString(R.plurals.widget_streak_days, streak, streak)
                else texts.getString(R.string.widget_streak_start)
            )
            setTextViewText(
                R.id.widget_streak_detail,
                texts.getString(if (content.playedToday) R.string.widget_streak_done else R.string.widget_tap_to_play)
            )
            show(R.id.widget_streak_detail, size.height >= COMPACT_DETAIL_FROM * fontScale)
            setOnClickPendingIntent(R.id.widget_container, play)
        }

        return RemoteViews(context.packageName, R.layout.learn_widget).apply {
            setTextViewText(
                R.id.widget_title,
                if (streak > 0) texts.resources.getQuantityString(R.plurals.widget_streak_title, streak, streak)
                else texts.getString(R.string.widget_streak_start)
            )
            setTextViewText(
                R.id.widget_streak_detail,
                when {
                    content.playedToday -> texts.getString(R.string.widget_streak_done)
                    streak > 0 -> texts.getString(R.string.widget_streak_next, streak + 1)
                    else -> texts.getString(R.string.widget_tap_to_play)
                }
            )
            setTextViewText(R.id.widget_play_text, texts.getString(R.string.widget_play))
            setOnClickPendingIntent(R.id.widget_play, play)
            setOnClickPendingIntent(R.id.widget_container, WidgetLayout.openAfresh(context, "learn", "OPEN_LEARN"))

            show(R.id.widget_week, parts.hasWeek)
            if (parts.hasWeek) bindWeek(this, content)

            show(R.id.widget_games, parts.hasGames)
            GAMES.forEachIndexed { index, view ->
                val game = content.games.getOrNull(index)
                show(view, game != null)
                if (game != null) {
                    setTextViewText(view, texts.getString(game.labelRes))
                    setOnClickPendingIntent(view, WidgetLayout.play(context, game.key))
                }
            }

            val guides = content.guides.take(parts.guides)
            show(R.id.widget_guides, guides.isNotEmpty())
            removeAllViews(R.id.widget_guides)
            for (guide in guides) addView(R.id.widget_guides, RemoteViews(context.packageName, R.layout.learn_widget_row).apply {
                val percent = content.percentOf(guide)
                setTextViewText(R.id.widget_row_title, guide.title)
                setTextViewText(
                    R.id.widget_row_minutes,
                    if (percent in 1..99) context.getString(R.string.learn_progress_percent, percent)
                    else context.getString(R.string.learn_min_read, guide.minutes)
                )
                setOnClickPendingIntent(R.id.widget_row, WidgetLayout.openAfresh(context, "guide/${guide.id}", "OPEN_LEARN") {
                    putExtra(GuideActivity.EXTRA_ENTRY_ID, guide.id)
                })
            })
        }
    }

    private fun RemoteViews.show(view: Int, isShown: Boolean) = setViewVisibility(view, if (isShown) View.VISIBLE else View.GONE)

    private fun bindWeek(views: RemoteViews, content: Learning) {
        val names = SimpleDateFormat("EEE", content.texts.resources.configuration.locales[0])
        DAYS.forEachIndexed { index, (circle, name) ->
            val daysAgo = DAYS.lastIndex - index
            val day = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -daysAgo) }
            views.setTextViewText(name, if (daysAgo == 0) content.texts.getString(R.string.widget_today) else names.format(day.time))
            views.setImageViewResource(
                circle,
                when {
                    isPlayed(daysAgo, content.streak, content.playedToday) -> R.drawable.ic_widget_day_played
                    daysAgo == 0 -> R.drawable.ic_widget_day_today
                    else -> R.drawable.ic_widget_day_missed
                }
            )
        }
    }

    /** What there is room for besides the title and the Play button. */
    data class Parts(val isCompact: Boolean, val hasWeek: Boolean, val hasGames: Boolean, val guides: Int) {
        companion object {
            // learn_widget.xml, each part with its margins: the first number is dp, and the other sp.
            private const val PADDING = 24
            private const val TITLE = 42
            private const val WEEK = 37
            private const val DAY_NAME = 15
            private const val GAMES = 52
            private const val GUIDES = 4
            private const val GUIDE = 20
            private const val GUIDE_NAME = 18
            private const val NARROW = 220
            private const val MOST_GUIDES = 4

            fun of(size: WidgetSize, fontScale: Float): Parts {
                var left = size.height - PADDING - maxOf(40f, TITLE * fontScale)
                if (left < 0 || size.width < NARROW * fontScale.coerceAtMost(1.3f)) return Parts(true, false, false, 0)
                fun fits(room: Float) = (left >= room).also { if (it) left -= room }
                val hasWeek = fits(WEEK + DAY_NAME * fontScale)
                val hasGames = hasWeek && fits(GAMES.toFloat())
                val guides = if (hasGames) ((left - GUIDES) / (GUIDE + GUIDE_NAME * fontScale)).toInt().coerceIn(0, MOST_GUIDES) else 0
                return Parts(false, hasWeek, hasGames, guides)
            }
        }
    }

    // The guides are on the homepage, and the app may not be opened for weeks.

    override fun onEnabled(context: Context) {
        val daily = PeriodicWorkRequestBuilder<Refresh>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(REFRESH, ExistingPeriodicWorkPolicy.KEEP, daily)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WorkManager.getInstance(context).cancelUniqueWork(REFRESH)
    }

    class Refresh(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
        override suspend fun doWork(): Result {
            // Tomorrow's run looks again.
            if (OfflineMode.isOn) return Result.success()
            if (!LearnStore.refresh(applicationContext)) return Result.retry()
            LearnWidget().updatePlaced(applicationContext)
            return Result.success()
        }
    }

    internal companion object {
        private const val REFRESH = "learn_widget_refresh"

        /** Two lines, in sp. */
        private const val COMPACT_DETAIL_FROM = 40

        private val GAMES = listOf(R.id.widget_game_1, R.id.widget_game_2)

        /** The circle and the name of each day of the week, today last. */
        private val DAYS = listOf(
            R.id.widget_day_1 to R.id.widget_day_name_1, R.id.widget_day_2 to R.id.widget_day_name_2,
            R.id.widget_day_3 to R.id.widget_day_name_3, R.id.widget_day_4 to R.id.widget_day_name_4,
            R.id.widget_day_5 to R.id.widget_day_name_5, R.id.widget_day_6 to R.id.widget_day_name_6
        )

        /** Whether the day is one of the streak's, which ends today or, when nothing was played yet, yesterday. */
        fun isPlayed(daysAgo: Int, streak: Int, playedToday: Boolean): Boolean {
            val last = if (playedToday) 0 else 1
            return daysAgo in last until last + streak
        }

        /** As [FlashcardCatalog.nextGame], but two: those not played yet, in order, and then those played longest ago. */
        fun nextGames(unlocked: List<CategorySpec>, played: Map<String, Long>): List<CategorySpec> =
            unlocked.sortedBy { played[it.key] ?: 0L }.take(GAMES.size)

        /** The guide left unfinished and what comes after it in its subject, or once every guide is read the articles. */
        fun guides(content: LearnContent, states: Map<String, LearnEntryState>): List<LearnEntry> {
            val isFinished = { entry: LearnEntry -> states[entry.id]?.finished == true }
            val started = content.guides.filter { it.id in states && !isFinished(it) }.maxByOrNull { states.getValue(it.id).opened }
            val subject = started?.subject ?: content.currentSubject(LearnSubject.ALL.map { it.key }, states)
                ?: return content.articles.sortedBy(isFinished)
            val unread = content.shelf(subject, Int.MAX_VALUE, isFinished).filterNot(isFinished)
            return (listOfNotNull(started) + unread).distinct()
        }
    }
}
