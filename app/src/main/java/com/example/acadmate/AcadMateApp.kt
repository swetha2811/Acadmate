package com.example.acadmate

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.acadmate.network.RetrofitClient
import com.example.acadmate.session.SessionManager

class AcadMateApp : Application() {

    lateinit var sessionManager: SessionManager
        private set

    override fun onCreate() {
        super.onCreate()
        sessionManager = SessionManager(applicationContext)
        RetrofitClient.init(sessionManager)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)

            nm.createNotificationChannel(NotificationChannel(
                CHANNEL_CLASS_REMINDERS,
                "Class Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Reminder 10 minutes before class starts" })

            nm.createNotificationChannel(NotificationChannel(
                CHANNEL_ATTENDANCE_PROMPT,
                "Attendance Prompts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Mark attendance after class ends" })

            nm.createNotificationChannel(NotificationChannel(
                CHANNEL_DEADLINE_ALERTS,
                "Deadline Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Upcoming assignment and exam deadlines" })

            nm.createNotificationChannel(NotificationChannel(
                CHANNEL_ATTENDANCE_WARNING,
                "Attendance Warnings",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Low attendance warnings" })
        }
    }

    companion object {
        const val CHANNEL_CLASS_REMINDERS   = "class_reminders"
        const val CHANNEL_ATTENDANCE_PROMPT = "attendance_prompts"
        const val CHANNEL_DEADLINE_ALERTS   = "deadline_alerts"
        const val CHANNEL_ATTENDANCE_WARNING = "attendance_warnings"

        fun from(context: android.content.Context): AcadMateApp =
            context.applicationContext as AcadMateApp
    }
}
