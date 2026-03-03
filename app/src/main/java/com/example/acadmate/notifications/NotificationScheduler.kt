package com.example.acadmate.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.acadmate.network.ClassSlot
import com.example.acadmate.network.DeadlineItem
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object NotificationScheduler {

    // ── Intent extras ──────────────────────────────────────────────────────
    const val EXTRA_TYPE        = "notification_type"
    const val EXTRA_TITLE       = "notification_title"
    const val EXTRA_MESSAGE     = "notification_message"
    const val EXTRA_CHANNEL     = "channel_id"
    const val EXTRA_SLOT_ID     = "slot_id"
    const val EXTRA_DAY         = "slot_day"
    const val EXTRA_START_TIME  = "slot_start_time"
    const val EXTRA_END_TIME    = "slot_end_time"
    const val EXTRA_SUBJECT     = "subject_name"

    // ── Notification types ─────────────────────────────────────────────────
    const val TYPE_CLASS_REMINDER    = "class_reminder"
    const val TYPE_ATTENDANCE_PROMPT = "attendance_prompt"
    const val TYPE_DEADLINE_ALERT    = "deadline_alert"
    const val TYPE_LOW_ATTENDANCE    = "low_attendance"

    // ── Request-code offsets (slot.id * 10 + offset) ───────────────────────
    private const val OFFSET_REMINDER = 0
    private const val OFFSET_PROMPT   = 1
    private const val OFFSET_DEADLINE = 2   // Uses deadline.id * 10 + 2

    // ───────────────────────────────────────────────────────────────────────
    // Public API
    // ───────────────────────────────────────────────────────────────────────

    /** Schedule an exact weekly alarm 10 min before a class starts. */
    fun scheduleClassReminder(context: Context, slot: ClassSlot) {
        val (hour, minute) = parseTime(slot.startTime) ?: return
        val triggerMillis = nextOccurrenceMillis(slot.day, hour, minute - 10)

        val intent = buildIntent(context).apply {
            putExtra(EXTRA_TYPE, TYPE_CLASS_REMINDER)
            putExtra(EXTRA_TITLE, "Class starting in 10 minutes")
            putExtra(EXTRA_MESSAGE, "${slot.subjectName} · ${slot.room.ifBlank { slot.mode }}")
            putExtra(EXTRA_CHANNEL, com.example.acadmate.AcadMateApp.CHANNEL_CLASS_REMINDERS)
            putExtra(EXTRA_SLOT_ID, slot.id)
            putExtra(EXTRA_DAY, slot.day)
            putExtra(EXTRA_START_TIME, slot.startTime)
            putExtra(EXTRA_SUBJECT, slot.subjectName)
        }

        scheduleExact(context, triggerMillis,
            requestCode(slot.id, OFFSET_REMINDER), intent)
    }

    /** Schedule an exact alarm at class end time: "Mark your attendance" */
    fun scheduleAttendancePrompt(context: Context, slot: ClassSlot) {
        val (hour, minute) = parseTime(slot.endTime) ?: return
        val triggerMillis = nextOccurrenceMillis(slot.day, hour, minute)

        val intent = buildIntent(context).apply {
            putExtra(EXTRA_TYPE, TYPE_ATTENDANCE_PROMPT)
            putExtra(EXTRA_TITLE, "Class ended · Mark attendance")
            putExtra(EXTRA_MESSAGE, "${slot.subjectName} just ended. Tap to mark your attendance.")
            putExtra(EXTRA_CHANNEL, com.example.acadmate.AcadMateApp.CHANNEL_ATTENDANCE_PROMPT)
            putExtra(EXTRA_SLOT_ID, slot.id)
            putExtra(EXTRA_DAY, slot.day)
            putExtra(EXTRA_END_TIME, slot.endTime)
            putExtra(EXTRA_SUBJECT, slot.subjectName)
        }

        scheduleExact(context, triggerMillis,
            requestCode(slot.id, OFFSET_PROMPT), intent)
    }

    /** Schedule a one-time alarm 1 day before a deadline. */
    fun scheduleDeadlineAlert(context: Context, deadline: DeadlineItem) {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val dueCalendar = try {
            Calendar.getInstance().apply { time = sdf.parse(deadline.dueDate)!! }
        } catch (e: Exception) { return }

        dueCalendar.add(Calendar.DAY_OF_YEAR, -1)
        dueCalendar.set(Calendar.HOUR_OF_DAY, 9)
        dueCalendar.set(Calendar.MINUTE, 0)
        dueCalendar.set(Calendar.SECOND, 0)

        if (dueCalendar.timeInMillis <= System.currentTimeMillis()) return // already past

        val intent = buildIntent(context).apply {
            putExtra(EXTRA_TYPE, TYPE_DEADLINE_ALERT)
            putExtra(EXTRA_TITLE, "Deadline tomorrow: ${deadline.title}")
            putExtra(EXTRA_MESSAGE, "${deadline.subjectName} · Due tomorrow")
            putExtra(EXTRA_CHANNEL, com.example.acadmate.AcadMateApp.CHANNEL_DEADLINE_ALERTS)
        }

        scheduleExact(context, dueCalendar.timeInMillis,
            requestCode(deadline.id, OFFSET_DEADLINE), intent)
    }

    /** Cancel all alarms for a specific class slot. */
    fun cancelSlotAlarms(context: Context, slotId: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        listOf(OFFSET_REMINDER, OFFSET_PROMPT).forEach { offset ->
            val pi = PendingIntent.getBroadcast(
                context, requestCode(slotId, offset),
                buildIntent(context),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            pi?.let { am.cancel(it) }
        }
    }

    /** Reschedule a recurring alarm for the following week (called from AlarmReceiver). */
    fun rescheduleNextWeek(context: Context, intent: Intent) {
        val type    = intent.getStringExtra(EXTRA_TYPE) ?: return
        val slotId  = intent.getIntExtra(EXTRA_SLOT_ID, -1)
        val day     = intent.getStringExtra(EXTRA_DAY) ?: return

        val timeKey = if (type == TYPE_CLASS_REMINDER) EXTRA_START_TIME else EXTRA_END_TIME
        val timeStr = intent.getStringExtra(timeKey) ?: return
        val (hour, minute) = parseTime(timeStr) ?: return

        val offset = if (type == TYPE_CLASS_REMINDER) -10 else 0
        val nextMillis = nextOccurrenceMillis(day, hour, minute + offset, weeksAhead = 1)

        scheduleExact(context, nextMillis, requestCode(slotId, if (type == TYPE_CLASS_REMINDER) OFFSET_REMINDER else OFFSET_PROMPT), intent)
    }

    // ───────────────────────────────────────────────────────────────────────
    // Private helpers
    // ───────────────────────────────────────────────────────────────────────

    private fun buildIntent(context: Context) =
        Intent(context, AlarmReceiver::class.java)

    private fun scheduleExact(context: Context, triggerMs: Long, reqCode: Int, intent: Intent) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            context, reqCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
            // Fallback to inexact
            am.set(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        }
    }

    private fun nextOccurrenceMillis(
        dayName: String, hour: Int, minute: Int, weeksAhead: Int = 0
    ): Long {
        val targetDow = dayNameToCalendarDay(dayName)

        // Normalise hour/minute overflow (e.g. -10 min offset on 08:05 → 07:55)
        var h = hour
        var m = minute
        while (m < 0)  { m += 60; h-- }
        while (m >= 60){ m -= 60; h++ }

        val now = Calendar.getInstance()

        // Roll forward day-by-day from today until we land on the correct day-of-week.
        // This avoids Calendar.set(DAY_OF_WEEK) which can jump backwards in some locales.
        val candidate = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, h)
            set(Calendar.MINUTE, m)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        var daysAdded = 0
        while (candidate.get(Calendar.DAY_OF_WEEK) != targetDow && daysAdded < 7) {
            candidate.add(Calendar.DAY_OF_MONTH, 1)
            daysAdded++
        }

        if (weeksAhead > 0) {
            candidate.add(Calendar.WEEK_OF_YEAR, weeksAhead)
        } else if (!candidate.after(now)) {
            candidate.add(Calendar.WEEK_OF_YEAR, 1)
        }

        return candidate.timeInMillis
    }

    private fun parseTime(time: String): Pair<Int, Int>? {
        return try {
            val parts = time.split(":")
            Pair(parts[0].toInt(), parts[1].toInt())
        } catch (e: Exception) { null }
    }

    private fun requestCode(id: Int, offset: Int) = id * 10 + offset

    private fun dayNameToCalendarDay(name: String): Int = when (name) {
        "Monday"    -> Calendar.MONDAY
        "Tuesday"   -> Calendar.TUESDAY
        "Wednesday" -> Calendar.WEDNESDAY
        "Thursday"  -> Calendar.THURSDAY
        "Friday"    -> Calendar.FRIDAY
        "Saturday"  -> Calendar.SATURDAY
        "Sunday"    -> Calendar.SUNDAY
        else        -> Calendar.MONDAY
    }
}
