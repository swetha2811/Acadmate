package com.example.acadmate.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        // Re-schedule all alarms via WorkManager (needs network access)
        val request = OneTimeWorkRequestBuilder<ScheduleAlarmsWorker>().build()
        WorkManager.getInstance(context).enqueue(request)
    }
}
