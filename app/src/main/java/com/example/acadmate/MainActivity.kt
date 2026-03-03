package com.example.acadmate

import android.Manifest
import android.app.AlertDialog
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.acadmate.databinding.ActivityMainBinding
import com.example.acadmate.network.DashboardClass
import com.example.acadmate.network.DeadlineItem
import com.example.acadmate.network.AttendanceAlert
import com.example.acadmate.network.AttendanceSummary
import com.example.acadmate.network.RetrofitClient
import com.example.acadmate.notifications.ScheduleAlarmsWorker
import com.example.acadmate.session.SessionManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.snackbar.Snackbar
import com.google.gson.Gson
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var session: SessionManager
    private var lastTodayClasses: List<DashboardClass> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        session = SessionManager(this)

        // Dynamic greeting and avatar
        val name = session.getFullName()
        binding.tvDashGreeting.text = "Hello, $name!"
        binding.tvDashSubGreeting.text = "Happy Learning! \uD83D\uDCDA"
        binding.tvAvatarInitial.text = name.firstOrNull()?.uppercase() ?: "S"
        binding.avatarContainer.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        setupBottomNav()
        setupFab()
        loadDashboard()

        // Request POST_NOTIFICATIONS permission on Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }

        // Prompt user to allow exact alarms (Android 12+) if not granted
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = getSystemService(AlarmManager::class.java)
            if (!am.canScheduleExactAlarms()) {
                Snackbar.make(
                    binding.root,
                    "Enable 'Alarms & reminders' in Settings for accurate class notifications",
                    Snackbar.LENGTH_LONG
                ).setAction("Enable") {
                    startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:$packageName")))
                }.show()
            }
        }

        // Request battery optimization exemption so alarms survive on aggressive OEM ROMs
        // (OPPO, Xiaomi, Vivo etc. kill background apps by default, silencing notifications)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = getSystemService(PowerManager::class.java)
            if (pm != null && !pm.isIgnoringBatteryOptimizations(packageName)) {
                AlertDialog.Builder(this)
                    .setTitle("Keep Notifications Reliable")
                    .setMessage(
                        "AcadMate needs to run in the background to deliver class reminders " +
                        "and attendance prompts on time.\n\nTap 'Allow' to disable battery " +
                        "optimization for this app."
                    )
                    .setPositiveButton("Allow") { _, _ ->
                        startActivity(
                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:$packageName"))
                        )
                    }
                    .setNegativeButton("Not now", null)
                    .show()
            }
        }

        // Ensure class reminders & deadline alerts are scheduled (runs on every app open)
        WorkManager.getInstance(this).enqueueUniqueWork(
            "schedule_alarms",
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<ScheduleAlarmsWorker>().build()
        )
    }

    override fun onResume() {
        super.onResume()
        loadDashboard()
    }

    private fun setupFab() {
        binding.fab.setOnClickListener { showDashSheet() }
    }

    private fun showDashSheet() {
        val dialog = BottomSheetDialog(this)
        val v = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_dashboard_options, null)
        dialog.setContentView(v)

        v.findViewById<View>(R.id.btnDashTimetable).setOnClickListener {
            dialog.dismiss()
            startActivity(Intent(this, TimetableActivity::class.java).apply {
                putExtra("SHOW_ADD_DIALOG", true)
            })
        }
        v.findViewById<View>(R.id.btnDashSubjects).setOnClickListener {
            dialog.dismiss()
            startActivity(Intent(this, TimetableActivity::class.java).apply {
                putExtra("SHOW_ADD_SUBJECT", true)
            })
        }
        v.findViewById<View>(R.id.btnDashStudyTimer).setOnClickListener {
            dialog.dismiss()
            startActivity(Intent(this, StudyTimerActivity::class.java))
        }
        v.findViewById<View>(R.id.btnDashCgpa).setOnClickListener {
            dialog.dismiss()
            Snackbar.make(binding.root, "CGPA Calculator — Coming soon!", Snackbar.LENGTH_SHORT).show()
        }
        v.findViewById<View>(R.id.btnCloseDashSheet).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun setupBottomNav() {
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> true
                R.id.nav_timetable -> {
                    startActivity(Intent(this, TimetableActivity::class.java))
                    false
                }
                R.id.nav_subjects -> {
                    startActivity(Intent(this, SubjectsActivity::class.java))
                    false
                }
                R.id.nav_attendance -> {
                    startActivity(Intent(this, AttendanceActivity::class.java))
                    false
                }
                R.id.nav_settings -> {
                    startActivity(Intent(this, SettingsActivity::class.java))
                    false
                }
                else -> false
            }
        }
        binding.bottomNav.selectedItemId = R.id.nav_home
    }

    private fun loadDashboard() {
        lifecycleScope.launch {
            try {
                val semId = session.getCurrentSemesterId().coerceAtLeast(0)
                val resp = RetrofitClient.api.getDashboardSummary(semId, deviceTime())
                if (resp.success && resp.data != null) {
                    val data = resp.data
                    populateTodayClasses(data.todayClasses)
                    populateDeadlines(data.upcomingDeadlines)
                    populateAttendanceAlerts(data.attendanceAlerts)
                    populateSubjectCards(data.subjects)
                    val count = data.upcomingDeadlines.size
                    binding.tvDeadlineCount.text = "$count upcoming"
                }
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Failed to load dashboard", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun populateTodayClasses(classes: List<DashboardClass>) {
        lastTodayClasses = classes
        binding.listTodayClasses.removeAllViews()
        val sorted = classes.sortedBy { it.startTime }

        // Wire "View All" button
        binding.tvViewAllClasses.setOnClickListener {
            val intent = Intent(this, TodayClassesActivity::class.java)
            intent.putExtra("today_classes", Gson().toJson(sorted))
            startActivity(intent)
        }

        if (sorted.isEmpty()) {
            binding.tvEmptyTodayClasses.visibility = View.VISIBLE
            binding.listTodayClasses.visibility = View.GONE
        } else {
            binding.tvEmptyTodayClasses.visibility = View.GONE
            binding.listTodayClasses.visibility = View.VISIBLE
            val inflater = LayoutInflater.from(this)
            for (cls in sorted) {
                val card = inflater.inflate(R.layout.item_today_class_card, binding.listTodayClasses, false)
                card.findViewById<TextView>(R.id.tvClassSubjectName).text = cls.subjectName
                card.findViewById<TextView>(R.id.tvClassTime).text = "${cls.startTime} \u2013 ${cls.endTime}"
                card.findViewById<TextView>(R.id.tvClassRoom).text = cls.room.ifBlank { "\u2013" }
                // Compute class state from device-local time (server runs UTC, device may be IST)
                val classState = computeClassState(cls.startTime, cls.endTime)
                val accentColor = when (classState) {
                    "ongoing"   -> 0xFFF5A623.toInt()  // orange — in progress
                    "completed" -> 0xFF1DBBA0.toInt()  // teal — done
                    else        -> 0xFF9CA3AF.toInt()  // gray — upcoming
                }
                card.findViewById<View>(R.id.classCardAccent).setBackgroundColor(accentColor)
                card.setOnClickListener {
                    val intent = Intent(this, SubjectDetailActivity::class.java)
                    intent.putExtra("subject_id", cls.subjectId)
                    intent.putExtra("subject_name", cls.subjectName)
                    startActivity(intent)
                }
                binding.listTodayClasses.addView(card)
            }
        }
    }

    private fun populateDeadlines(deadlines: List<DeadlineItem>) {
        binding.listDeadlines.removeAllViews()
        val sorted = deadlines.sortedBy { it.dueDate }
        if (sorted.isEmpty()) {
            binding.tvEmptyDeadlines.visibility = View.VISIBLE
        } else {
            binding.tvEmptyDeadlines.visibility = View.GONE
            val inflater = LayoutInflater.from(this)
            for (dl in sorted) {
                val row = inflater.inflate(R.layout.item_deadline_row, binding.listDeadlines, false)
                row.findViewById<TextView>(R.id.tvDeadlineType).text = when (dl.type) {
                    "assignment" -> "ASSGN"
                    "practical"  -> "PRACT"
                    "exam"       -> "EXAM"
                    else         -> dl.type.uppercase()
                }
                row.findViewById<TextView>(R.id.tvDeadlineTitle).text = dl.title
                row.findViewById<TextView>(R.id.tvDeadlineSubject).text = dl.subjectName
                row.findViewById<TextView>(R.id.tvDeadlineDue).text = formatDate(dl.dueDate)
                // Show 'TOMORROW' badge if due tomorrow
                val tvTomorrow = row.findViewById<TextView>(R.id.tvDueTomorrow)
                if (dl.isTomorrow == 1) {
                    tvTomorrow.visibility = View.VISIBLE
                } else {
                    tvTomorrow.visibility = View.GONE
                }
                row.setOnClickListener {
                    val intent = Intent(this, SubjectDetailActivity::class.java)
                    intent.putExtra("subject_id", dl.subjectId)
                    intent.putExtra("subject_name", dl.subjectName)
                    startActivity(intent)
                }
                binding.listDeadlines.addView(row)
            }
        }
    }

    /** Returns device-local HH:MM for sending to server (avoids UTC timezone mismatch). */
    private fun deviceTime(): String {
        val c = Calendar.getInstance()
        return String.format(Locale.getDefault(), "%02d:%02d",
            c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
    }

    /** Compute class lifecycle state using device-local time. */
    private fun computeClassState(startTime: String, endTime: String): String {
        val cal = Calendar.getInstance()
        val now = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val start = parseMinForClass(startTime)
        val end   = parseMinForClass(endTime)
        return when {
            now < start -> "upcoming"
            now < end   -> "ongoing"
            else        -> "completed"
        }
    }

    private fun parseMinForClass(t: String): Int {
        val p = t.trim().split(":")
        return (p.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (p.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    private fun populateAttendanceAlerts(alerts: List<AttendanceAlert>) {
        if (alerts.isEmpty()) {
            binding.sectionAttendanceAlerts.visibility = View.GONE
        } else {
            binding.sectionAttendanceAlerts.visibility = View.VISIBLE
            binding.listAttendanceAlerts.removeAllViews()
            val inflater = LayoutInflater.from(this)
            for (alert in alerts) {
                val card = inflater.inflate(R.layout.item_attendance_alert_card, binding.listAttendanceAlerts, false)
                card.findViewById<TextView>(R.id.tvAlertSubjectName).text = alert.subjectName
                val pct = alert.attendancePercent.toInt()
                card.findViewById<TextView>(R.id.tvAlertPercent).text = "$pct%"
                card.findViewById<TextView>(R.id.tvAlertNeeded).text =
                    if (alert.required > 0) "Attend ${alert.required} more consecutive class${if (alert.required != 1) "es" else ""} to reach 75%"
                    else "Borderline — attend all upcoming classes"
                binding.listAttendanceAlerts.addView(card)
            }
        }
    }

    private fun populateSubjectCards(subjects: List<AttendanceSummary>) {
        binding.listDashboardSubjects.removeAllViews()
        if (subjects.isEmpty()) {
            binding.tvEmptySubjects.visibility = View.VISIBLE
        } else {
            binding.tvEmptySubjects.visibility = View.GONE
            val inflater = LayoutInflater.from(this)
            for (sub in subjects) {
                val card = inflater.inflate(R.layout.item_subject_card, binding.listDashboardSubjects, false)
                card.findViewById<TextView>(R.id.tvSubjectName).text = sub.subjectName
                card.findViewById<TextView>(R.id.tvSubjectCode).text = sub.subjectCode.ifBlank { "–" }
                val pct = sub.attendancePercent.toInt()
                card.findViewById<TextView>(R.id.tvSubjectAttPct).text = "$pct%"
                card.findViewById<TextView>(R.id.tvSubjectAttPct).setTextColor(
                    resources.getColor(if (pct >= 75) R.color.primary_green else R.color.red_500, null)
                )
                card.findViewById<ProgressBar>(R.id.subjectAttBar).progress = pct
                card.findViewById<TextView>(R.id.tvSubjectAttCount).text =
                    "✓ ${sub.totalPresent} attended  ✗ ${sub.totalMissed} missed"
                card.setOnClickListener {
                    val intent = Intent(this, SubjectDetailActivity::class.java)
                    intent.putExtra("subject_id", sub.subjectId)
                    intent.putExtra("subject_name", sub.subjectName)
                    startActivity(intent)
                }
                binding.listDashboardSubjects.addView(card)
            }
        }
    }

    private fun formatDate(dateStr: String): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val out = SimpleDateFormat("MMM d", Locale.getDefault())
            out.format(sdf.parse(dateStr)!!)
        } catch (e: Exception) {
            dateStr
        }
    }
}
