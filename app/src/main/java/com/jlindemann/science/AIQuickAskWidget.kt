package com.jlindemann.science

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.jlindemann.science.widgets.WidgetLayout
import com.jlindemann.science.widgets.WidgetSize

/**
 * AI Quick Ask Widget.
 * A pill-shaped search bar for quick access to the AI.
 */
class AIQuickAskWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            val views = WidgetLayout.forEverySize(context, appWidgetManager, id, DEFAULT_SIZE) { draw(context, it) }
            appWidgetManager.updateAppWidget(id, views)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle
    ) = onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))

    internal fun draw(context: Context, size: WidgetSize) = RemoteViews(context.packageName, R.layout.ai_quick_ask_widget).apply {
        // The words need the room more than the second drawing does.
        val isNarrow = size.width < 190 * context.resources.configuration.fontScale
        setViewVisibility(R.id.widget_search_icon, if (isNarrow) View.GONE else View.VISIBLE)
        setOnClickPendingIntent(R.id.widget_container, WidgetLayout.open(context, "ask", "OPEN_AI_CHAT"))
    }

    private companion object {
        val DEFAULT_SIZE = WidgetSize(300, 60)
    }
}
