package com.jlindemann.science.widgets

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import com.jlindemann.science.AIQuickAskWidget
import com.jlindemann.science.ElementOfTheDayWidget
import com.jlindemann.science.ElementQuickNavWidget
import com.jlindemann.science.FlashcardWidget
import com.jlindemann.science.LearnWidget
import com.jlindemann.science.ScienceDailyWidget
import com.jlindemann.science.learn.LearnEntry
import com.jlindemann.science.quiz.QuizQuestion
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Draws every widget as a launcher does, in the sizes that launchers give, and checks that no text is cut. The pictures
 * are left in the app's files/widgets, also for `previewImage`: `adb exec-out run-as com.jlindemann.science cat …`.
 */
class WidgetRenderTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app: Context = instrumentation.targetContext
    private val problems = mutableListOf<String>()

    private val sizes = listOf(
        WidgetSize(130, 48), WidgetSize(330, 60), WidgetSize(130, 72), WidgetSize(110, 110), WidgetSize(180, 120), WidgetSize(160, 130), WidgetSize(170, 170),
        WidgetSize(330, 110), WidgetSize(330, 150), WidgetSize(180, 220), WidgetSize(330, 220), WidgetSize(330, 420)
    )

    @Test
    fun noTextIsCut() {
        for ((look, night, fontScale) in listOf(Triple("light", false, 1f), Triple("dark", true, 1f), Triple("largetext", false, 1.5f))) {
            val context = app.createConfigurationContext(Configuration(app.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    (if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
                this.fontScale = fontScale
            })
            val element = ElementOfTheDayWidget()
            val fact = ScienceDailyWidget()
            val nav = ElementQuickNavWidget()
            val ask = AIQuickAskWidget()
            // The longest name, and texts that no widget has room for.
            val longest = ElementOfTheDayWidget.DayElement(
                "rutherfordium", "Element of the Day", "Rf", "Rutherfordium", "104", "Transition Metals", LONG, "Read more"
            )
            val longFact = ScienceDailyWidget.Fact("Science Daily Fact", LONG, "Ask Science AI")
            val learn = LearnWidget()
            val flashcard = FlashcardWidget()
            val guides = List(5) { LearnEntry("$it", LearnEntry.GUIDE, "chemistry", title = LONG.take(if (it == 0) 200 else 60), tile = "Ru", minutes = 12, sections = emptyList()) }
            val games = com.jlindemann.science.utils.FlashcardCatalog.levelBoxes[0].categories
            fun learning(streak: Int, today: Boolean, all: List<LearnEntry> = guides) = LearnWidget.Learning(streak, today, games, all, { 40 }, context)
            val learnings = mapOf("streak" to learning(5, false), "played" to learning(128, true), "new" to learning(0, false, emptyList()))
            val question = QuizQuestion(
                "Which of these is not a post-transition metal or an alkaline earth metal?", "Rutherfordium",
                listOf("Protactinium", "Rutherfordium", "Alkaline Earth Metal", "Praseodymium"), 20, category = "odd_one_out_series"
            )
            val sodium = QuizQuestion("What is the symbol for sodium?", "Na", listOf("So", "Na", "S", "Sd"), 10, category = "element_symbols")
            for (size in sizes) {
                val name = "$look-${size.width}x${size.height}"
                render(context, "element-$name", size, element.draw(context, longest, size))
                // Its minResizeHeight.
                if (size.height >= 70) render(context, "fact-$name", size, fact.draw(context, longFact, size))
                render(context, "nav-$name", size, nav.draw(context, size))
                for ((state, learning) in learnings) render(context, "learn-$state-$name", size, learn.draw(context, learning, size))
                // Its minResizeWidth and about its minResizeHeight.
                if (size.width >= 180 && size.height >= 110) for (picked in listOf(null, 1, 2)) {
                    for ((kind, asked) in listOf("card" to question, "short" to sodium)) {
                        val play = FlashcardWidget.Play(WidgetCard(1, asked, picked, if (picked == 1) 20 else 0), 5, context)
                        render(context, "$kind-$picked-$name", size, flashcard.draw(context, play, size))
                    }
                }
                if (size.height <= 110) {
                    render(context, "ask-$name", size, ask.draw(context, size))
                }
            }
            if (look == "light") {
                element.today(context)!!.let { render(context, "preview-element", WidgetSize(170, 170), element.draw(context, it, WidgetSize(170, 170))) }
                render(context, "preview-fact", WidgetSize(300, 150), fact.draw(context, fact.today(context), WidgetSize(300, 150)))
                render(context, "preview-learn", WidgetSize(300, 180), learn.draw(context, learnings.getValue("streak"), WidgetSize(300, 180)))
                render(context, "preview-flashcard", WidgetSize(300, 180), flashcard.draw(context, FlashcardWidget.Play(WidgetCard(1, sodium), 5, context), WidgetSize(300, 180)))
                render(context, "preview-nav", WidgetSize(170, 170), nav.draw(context, WidgetSize(170, 170)))
                render(context, "preview-ask", WidgetSize(300, 60), ask.draw(context, WidgetSize(300, 60)))
            }
        }
        assertTrue(problems.joinToString("\n", "\n"), problems.isEmpty())
    }

    private fun render(context: Context, name: String, size: WidgetSize, views: RemoteViews) = instrumentation.runOnMainSync {
        val density = context.resources.displayMetrics.density
        val width = (size.width * density).toInt()
        val height = (size.height * density).toInt()
        val host = FrameLayout(context)
        val view = views.apply(context, host)
        host.addView(view)
        // Twice, because a text only settles on its own size once it knows its box.
        repeat(2) {
            host.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
            )
            host.layout(0, 0, width, height)
        }
        check(name, host, host)
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        host.draw(Canvas(picture))
        val folder = File(app.filesDir, "widgets").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun check(name: String, view: View, host: ViewGroup) {
        if (view.visibility != View.VISIBLE) return
        val at = android.graphics.Rect(0, 0, view.width, view.height).also { host.offsetDescendantRectToMyCoords(view, it) }
        if (view !== host && (at.bottom > host.height || at.right > host.width || at.top < 0 || at.left < 0)) {
            problems += "$name: ${describe(view)} is outside the widget, $at"
        }
        if (view is TextView && view.text.isNotEmpty()) {
            val room = view.height - view.compoundPaddingTop - view.compoundPaddingBottom
            val text = view.layout ?: return
            if (text.height > room + 1) problems += "$name: ${describe(view)} needs ${text.height} and has $room"
        }
        if (view is ViewGroup) for (i in 0 until view.childCount) check(name, view.getChildAt(i), host)
    }

    private fun describe(view: View) =
        if (view.id == View.NO_ID) view.javaClass.simpleName else view.resources.getResourceEntryName(view.id)

    private companion object {
        val LONG = "Rutherfordium is a synthetic chemical element, named after the physicist Ernest Rutherford. ".repeat(12).trim()
    }
}
