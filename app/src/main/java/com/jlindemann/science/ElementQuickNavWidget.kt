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
 * Element Quick Nav Widget.
 * Four shortcuts, as a square or, where the widget is wide and low, in a row.
 */
class ElementQuickNavWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            val views = WidgetLayout.forEverySize(context, appWidgetManager, id, DEFAULT_SIZE) { draw(context, it) }
            appWidgetManager.updateAppWidget(id, views)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle
    ) = onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))

    internal fun draw(context: Context, size: WidgetSize): RemoteViews {
        val isRow = isRow(size)
        val layout = if (isRow) R.layout.element_quick_nav_widget_row else R.layout.element_quick_nav_widget
        val hasNames = hasNames(size, context.resources.configuration.fontScale)
        return RemoteViews(context.packageName, layout).apply {
            for (shortcut in SHORTCUTS) {
                setViewVisibility(shortcut.label, if (hasNames) View.VISIBLE else View.GONE)
                // Read out in place of a name that is not shown.
                setContentDescription(shortcut.tile, context.getString(shortcut.name))
                setOnClickPendingIntent(shortcut.tile, WidgetLayout.open(context, "nav", shortcut.action))
            }
        }
    }

    private class Shortcut(val tile: Int, val label: Int, val name: Int, val action: String)

    companion object {
        private val DEFAULT_SIZE = WidgetSize(160, 160)

        /** A tile's drawing, its padding and its margins, in dp, and the line of its name, in sp. */
        private const val TILE_CHROME = 28 + 8 + 6 + 4
        private const val NAME_LINE = 17
        private const val NAME_WIDTH = 50

        private val SHORTCUTS = listOf(
            Shortcut(R.id.nav_table, R.id.nav_table_label, R.string.widget_nav_table, "OPEN_TABLE"),
            Shortcut(R.id.nav_quiz, R.id.nav_quiz_label, R.string.widget_nav_quiz, "OPEN_QUIZ"),
            Shortcut(R.id.nav_ai, R.id.nav_ai_label, R.string.widget_nav_ai, "OPEN_AI_CHAT"),
            Shortcut(R.id.nav_molar, R.id.nav_molar_label, R.string.widget_nav_molar, "OPEN_MOLAR_MASS")
        )

        internal fun isRow(size: WidgetSize) = size.height < 100 || size.width > size.height * 2

        internal fun hasNames(size: WidgetSize, fontScale: Float) =
            size.height / (if (isRow(size)) 1 else 2) >= TILE_CHROME + NAME_LINE * fontScale &&
                size.width / (if (isRow(size)) 4 else 2) >= NAME_WIDTH * fontScale
    }
}
