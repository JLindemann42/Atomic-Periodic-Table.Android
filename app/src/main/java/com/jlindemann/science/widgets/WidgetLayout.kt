package com.jlindemann.science.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.SizeF
import android.widget.RemoteViews
import androidx.core.os.BundleCompat
import com.jlindemann.science.activities.MainActivity

/** The room a widget has, in dp. */
data class WidgetSize(val width: Int, val height: Int) {

    /**
     * How many lines of [textSp] fit once [chromeSp] of other text and [chromeDp] of padding and gaps are taken off the
     * height. A TextView only puts its ellipsis at maxLines, so without this a long text is cut through a line.
     */
    fun linesOf(textSp: Float, chromeDp: Int, chromeSp: Int, fontScale: Float): Int =
        ((height - chromeDp - chromeSp * fontScale) / (textSp * LINE_HEIGHT * fontScale)).toInt().coerceAtLeast(1)

    companion object {
        /** A line's height as a share of its text size. Generous, because Devanagari and Urdu are taller than Latin. */
        private const val LINE_HEIGHT = 1.3f
    }
}

object WidgetLayout {
    /** What RemoteViews takes at most. */
    private const val MOST_SIZES = 16

    /**
     * The widget drawn for every size it can have. The launcher picks among them without asking the app: when the
     * device is turned or unfolded from Android 12, and only between portrait and landscape before.
     */
    fun forEverySize(
        context: Context, manager: AppWidgetManager, widgetId: Int, default: WidgetSize, draw: (WidgetSize) -> RemoteViews
    ): RemoteViews {
        val options = manager.getAppWidgetOptions(widgetId)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val sizes = BundleCompat.getParcelableArrayList(options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
                .orEmpty().filter { it.width > 0 && it.height > 0 }.distinct().take(MOST_SIZES)
            if (sizes.isEmpty()) return draw(default)
            return RemoteViews(sizes.associateWith { draw(WidgetSize(it.width.toInt(), it.height.toInt())) })
        }
        fun size(width: String, height: String) = WidgetSize(
            options.getInt(width).takeIf { it > 0 } ?: default.width,
            options.getInt(height).takeIf { it > 0 } ?: default.height
        )
        // Portrait has the narrowest cells and the tallest.
        val portrait = size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        val landscape = size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
        return if (portrait == landscape) draw(portrait) else RemoteViews(draw(landscape), draw(portrait))
    }

    /**
     * Opens the app from a widget.
     *
     * [target] sets the tap apart from every other widget's. Intents that differ only in their extras are the same to
     * Android, so two widgets could end up sharing one, with the question of whichever was drawn last.
     */
    fun open(context: Context, target: String, action: String, fill: Intent.() -> Unit = {}): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(action)
            .setData(Uri.parse("atomic-widget:$target"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .apply(fill)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** As [open], but closes the game or guide that an earlier tap left open, which Back would otherwise lead to. */
    fun openAfresh(context: Context, target: String, action: String, fill: Intent.() -> Unit = {}): PendingIntent =
        open(context, target, action) { addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP).fill() }

    /** Starts one of the games, by its key in FlashcardCatalog. */
    fun play(context: Context, game: String): PendingIntent =
        openAfresh(context, "game/$game", "OPEN_GAME") { putExtra("category", game) }
}
