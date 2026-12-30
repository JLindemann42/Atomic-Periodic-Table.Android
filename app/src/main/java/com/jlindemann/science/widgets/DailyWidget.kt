package com.jlindemann.science.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import java.util.Calendar

/** A widget with something new each day, which it changes at midnight. */
abstract class DailyWidget<Content : Any> : LoadedWidget<Content>() {

    /** Today's content, or null when it cannot be read. Reads files, so not on the main thread. */
    internal abstract fun today(context: Context): Content?

    final override fun load(context: Context): Content? = today(context)

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_NEW_DAY, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                val ids = placed(context)
                if (ids.isNotEmpty()) onUpdate(context, AppWidgetManager.getInstance(context), ids)
            }
            else -> super.onReceive(context, intent)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        scheduleNextDay(context)
        super.onUpdate(context, appWidgetManager, appWidgetIds)
    }

    override fun onDisabled(context: Context) {
        alarms(context).cancel(newDay(context))
    }

    /**
     * Android no longer tells an app in the background that the date has changed, and updatePeriodMillis counts from when
     * the widget was placed. Not an exact alarm, which takes a permission, and it does not wake the device.
     */
    private fun scheduleNextDay(context: Context) {
        val midnight = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 1)
            set(Calendar.MILLISECOND, 0)
        }
        alarms(context).setWindow(AlarmManager.RTC, midnight.timeInMillis, ALARM_WINDOW, newDay(context))
    }

    private fun alarms(context: Context) = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun newDay(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, javaClass).setAction(ACTION_NEW_DAY),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private companion object {
        const val ACTION_NEW_DAY = "com.jlindemann.science.WIDGET_NEW_DAY"

        /** Ten minutes, the shortest that Android keeps to. */
        const val ALARM_WINDOW = 10 * 60 * 1000L
    }
}
