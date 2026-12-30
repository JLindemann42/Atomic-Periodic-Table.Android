package com.jlindemann.science.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.util.Log
import com.jlindemann.science.ElementOfTheDayWidget
import com.jlindemann.science.FlashcardWidget
import com.jlindemann.science.LearnWidget
import com.jlindemann.science.ScienceDailyWidget
import com.jlindemann.science.utils.ElementDataLoader
import java.time.LocalDate

/**
 * Shows the widgets in the widget picker with today's element and fact, the user's own guide and a card, from Android 15. Until this has run, on
 * Android 12 to 14, and for the widgets whose content never changes, the picker draws their previewLayout.
 */
object WidgetPreviews {

    /** Not on the main thread. Does nothing when the picker is up to date: Android allows only a few changes an hour. */
    @Synchronized
    fun publish(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val manager = AppWidgetManager.getInstance(context) ?: return
        val published = context.getSharedPreferences("widget_previews", Context.MODE_PRIVATE)
        // An update of the app can have changed the layouts, which a preview refers to.
        val updated = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        val now = "${LocalDate.now()} ${ElementDataLoader.getAppLanguage(context)} $updated"

        for (widget in listOf(ElementOfTheDayWidget(), ScienceDailyWidget(), LearnWidget(), FlashcardWidget())) {
            val name = widget.javaClass.simpleName
            if (published.getString(name, null) == now) continue
            try {
                val preview = widget.preview(context) ?: continue
                val isShown = manager.setWidgetPreview(
                    ComponentName(context, widget.javaClass), AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, preview
                )
                if (isShown) published.edit().putString(name, now).apply()
            } catch (e: Exception) {
                Log.w("WidgetPreviews", "The picker keeps its earlier preview of $name", e)
            }
        }
    }
}
