package com.example.acadmate.notifications

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.acadmate.AcadMateApp
import com.example.acadmate.MainActivity
import com.example.acadmate.R

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val type    = intent.getStringExtra(NotificationScheduler.EXTRA_TYPE)    ?: return
        val title   = intent.getStringExtra(NotificationScheduler.EXTRA_TITLE)   ?: "AcadMate"
        val message = intent.getStringExtra(NotificationScheduler.EXTRA_MESSAGE) ?: ""
        val channel = intent.getStringExtra(NotificationScheduler.EXTRA_CHANNEL)
            ?: AcadMateApp.CHANNEL_CLASS_REMINDERS

        showNotification(context, type, title, message, channel)

        // Re-schedule weekly alarms for the following week
        when (type) {
            NotificationScheduler.TYPE_CLASS_REMINDER,
            NotificationScheduler.TYPE_ATTENDANCE_PROMPT -> {
                NotificationScheduler.rescheduleNextWeek(context, intent)
            }
        }
    }

    // ───────────────────────────────────────────────────────────────────────

    private fun showNotification(
        context: Context,
        type: String,
        title: String,
        message: String,
        channelId: String
    ) {
        val notifId = when (type) {
            NotificationScheduler.TYPE_CLASS_REMINDER    -> 1001
            NotificationScheduler.TYPE_ATTENDANCE_PROMPT -> 1002
            NotificationScheduler.TYPE_DEADLINE_ALERT    -> 1003
            NotificationScheduler.TYPE_LOW_ATTENDANCE    -> 1004
            else -> 1000
        } + (System.currentTimeMillis() % 1000).toInt() // unique per alarm fire

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val tapPi = PendingIntent.getActivity(
            context, notifId, tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val iconRes = when (type) {
            NotificationScheduler.TYPE_CLASS_REMINDER    -> R.drawable.ic_notification_class
            NotificationScheduler.TYPE_DEADLINE_ALERT    -> R.drawable.ic_notification_deadline
            NotificationScheduler.TYPE_ATTENDANCE_PROMPT -> R.drawable.ic_notification_attendance
            else                                         -> R.drawable.ic_notification_class
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(iconRes)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(tapPi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(notifId, notification)
    }
}
