package com.jlindemann.science.activities.tools

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresPermission
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.jlindemann.science.R
import com.jlindemann.science.sync.AutoSync
import com.jlindemann.science.utils.StreakManager
import java.util.*

class StreakReminderReceiver : BroadcastReceiver() {
    companion object {
        private const val CHANNEL_ID = "streak_reminder_channel"
        private const val NOTIF_ID = 9101

        /** A receiver has about ten seconds in all. */
        private const val SYNC_BUDGET_MS = 7_000L
    }

    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    override fun onReceive(context: Context, intent: Intent?) {
        if (!AutoSync.canSync(context)) {
            remind(context)
            return
        }
        // Today may have been played on the PC or the website, so ask the account before saying
        // that the streak is about to end. Offline, or if it takes too long, go by what is here.
        val pending = goAsync()
        val handler = Handler(Looper.getMainLooper())
        var done = false
        val finish = Runnable {
            if (!done) {
                done = true
                remind(context)
                pending.finish()
            }
        }
        handler.postDelayed(finish, SYNC_BUDGET_MS)
        AutoSync.syncNow(context, force = true) { handler.post(finish) }
    }

    /** Remind the user to "save their streak", unless there is none to save or today already counts. */
    private fun remind(context: Context) {
        val streak = StreakManager.getCurrentStreak(context)
        if (streak < 3 || StreakManager.playedToday(context)) {
            StreakManager.scheduleReminder(context)
            return
        }

        createChannelIfNeeded(context)

        val title = context.getString(R.string.streak_notification_title, streak)
        val body = context.getString(R.string.streak_notification_body, streak)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.icon_notification) // replace with a small app icon if available
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)

        with(NotificationManagerCompat.from(context)) {
            notify(NOTIF_ID + (Date().time % 1000).toInt(), builder.build())
        }
    }

    private fun createChannelIfNeeded(ctx: Context) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Streak reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Reminders to play and save your streak"
                }
                nm.createNotificationChannel(channel)
            }
        }
    }
}