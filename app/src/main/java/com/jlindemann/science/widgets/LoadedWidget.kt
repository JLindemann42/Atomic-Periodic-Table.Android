package com.jlindemann.science.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** A widget whose content takes reading files, which is done off the main thread. */
abstract class LoadedWidget<Content : Any> : AppWidgetProvider() {

    /** About what the launcher gives it when it is placed, and what the picker's preview is drawn for. */
    protected abstract val defaultSize: WidgetSize

    /** What to show, or null when it cannot be read. Not on the main thread. */
    internal abstract fun load(context: Context): Content?

    internal abstract fun draw(context: Context, content: Content, size: WidgetSize): RemoteViews

    /** The widget as it is now, for the picker. Not on the main thread. */
    open fun preview(context: Context): RemoteViews? = load(context)?.let { draw(context, it, defaultSize) }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_LOCALE_CHANGED) inBackground { updatePlaced(context) }
        else super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) = inBackground {
        update(context, appWidgetManager, appWidgetIds)
        WidgetPreviews.publish(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle
    ) = inBackground { update(context, appWidgetManager, intArrayOf(appWidgetId)) }

    protected fun placed(context: Context): IntArray =
        AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, javaClass)) ?: IntArray(0)

    /** Draws every one that is on a home screen again. Not on the main thread. */
    fun updatePlaced(context: Context) {
        val ids = placed(context)
        if (ids.isNotEmpty()) update(context, AppWidgetManager.getInstance(context), ids)
    }

    private fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
        // When it cannot be read, what the widget shows already is better than an error.
        val content = load(context) ?: return
        for (id in ids) {
            manager.updateAppWidget(id, WidgetLayout.forEverySize(context, manager, id, defaultSize) { draw(context, content, it) })
        }
    }

    /** For a broadcast: the process may be stopped as soon as onReceive returns, unless it is told to wait. */
    protected fun inBackground(work: () -> Unit) {
        val pending: PendingResult? = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                work()
            } catch (e: Exception) {
                Log.w("LoadedWidget", "${this@LoadedWidget.javaClass.simpleName} was not updated", e)
            } finally {
                pending?.finish()
            }
        }
    }
}
