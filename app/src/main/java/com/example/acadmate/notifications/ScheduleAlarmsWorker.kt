package com.example.acadmate.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.acadmate.AcadMateApp
import com.example.acadmate.network.DeadlineItem
import com.example.acadmate.network.RetrofitClient

class ScheduleAlarmsWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val session = (applicationContext as AcadMateApp).sessionManager
        if (!session.isLoggedIn()) return Result.success()

        return try {
            // Schedule class reminders & attendance prompts for every slot
            val semId = session.getCurrentSemesterId().coerceAtLeast(0)
            val slotsResp = RetrofitClient.api.listClassSlots(semesterId = semId)
            if (slotsResp.success) {
                slotsResp.data?.forEach { slot ->
                    NotificationScheduler.scheduleClassReminder(applicationContext, slot)
                    NotificationScheduler.scheduleAttendancePrompt(applicationContext, slot)
                }
            }

            // Schedule deadline alerts from dashboard summary
            val dashResp = RetrofitClient.api.getDashboardSummary(semId)
            if (dashResp.success) {
                dashResp.data?.upcomingDeadlines?.forEach { deadline ->
                    NotificationScheduler.scheduleDeadlineAlert(applicationContext, deadline)
                }
            }

            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
