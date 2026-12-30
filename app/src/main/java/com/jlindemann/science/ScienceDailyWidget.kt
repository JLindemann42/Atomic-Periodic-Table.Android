package com.jlindemann.science

import android.content.Context
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.jlindemann.science.ai.AIPersonality
import com.jlindemann.science.utils.ElementDataLoader
import com.jlindemann.science.widgets.DailyWidget
import com.jlindemann.science.widgets.WidgetLayout
import com.jlindemann.science.widgets.WidgetSize

/**
 * Science Daily Fact Widget.
 * One science fact a day, which a tap asks Ask Atomic about.
 */
class ScienceDailyWidget : DailyWidget<ScienceDailyWidget.Fact>() {

    /** In the app's language, which need not be the launcher's. */
    class Fact(val title: String, val text: String, val ask: String)

    override val defaultSize = WidgetSize(300, 150)

    override fun today(context: Context): Fact {
        val language = ElementDataLoader.getAppLanguage(context)
        val texts = AIPersonality.getLocalizedContext(context, language)
        return Fact(
            texts.getString(R.string.science_daily_title),
            AIPersonality.getDailyFact(context, language),
            texts.getString(R.string.widget_ask_science_ai)
        )
    }

    override fun draw(context: Context, content: Fact, size: WidgetSize): RemoteViews {
        val fontScale = context.resources.configuration.fontScale
        // The whole widget is the button, so in a low one the fact can have its room.
        val hasButton = size.height >= BUTTON_FROM * fontScale
        val hasTitle = size.height >= TITLE_FROM * fontScale
        val chromeDp = PADDING + (if (hasTitle) TITLE_GAP else 0) + (if (hasButton) BUTTON_CHROME else 0)
        val chromeSp = (if (hasTitle) SMALL_LINE else 0) + (if (hasButton) SMALL_LINE else 0)
        val textSp = when {
            size.height >= 200 && size.width >= 220 -> 18f
            size.height >= 130 -> 16f
            else -> 14f
        }
        return RemoteViews(context.packageName, R.layout.science_daily_widget).apply {
            setTextViewText(R.id.widget_title, content.title)
            setTextViewText(R.id.widget_fact_text, content.text)
            setTextViewText(R.id.widget_ask_ai, content.ask)
            setTextViewTextSize(R.id.widget_fact_text, TypedValue.COMPLEX_UNIT_SP, textSp)
            setInt(R.id.widget_fact_text, "setMaxLines", size.linesOf(textSp, chromeDp, chromeSp, fontScale))
            setViewVisibility(R.id.widget_title, if (hasTitle) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.widget_ask_ai, if (hasButton) View.VISIBLE else View.GONE)
            setOnClickPendingIntent(R.id.widget_container, WidgetLayout.open(context, "fact", "OPEN_AI_CHAT") {
                putExtra("initial_query", content.text)
            })
        }
    }

    private companion object {
        /** science_daily_widget.xml: the padding and the gap under the title, and the button's padding and gap, in dp. */
        const val PADDING = 2 * 14
        const val TITLE_GAP = 6
        const val BUTTON_CHROME = 2 * 7 + 8

        /** The title's line, and the button's, in sp. */
        const val SMALL_LINE = 15

        const val TITLE_FROM = 80
        const val BUTTON_FROM = 120
    }
}
