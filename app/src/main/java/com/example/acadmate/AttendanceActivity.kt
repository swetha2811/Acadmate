package com.example.acadmate

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.acadmate.databinding.ActivityAttendanceBinding
import com.example.acadmate.network.AttendanceMarkRequest
import com.example.acadmate.network.DashboardClass
import com.example.acadmate.network.RetrofitClient
import com.example.acadmate.session.SessionManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class AttendanceActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAttendanceBinding
    private lateinit var session: SessionManager

    private var allSlots: List<DashboardClass> = emptyList()
    // slotId -> "present" or "absent" (local cache, survives re-renders within session)
    private val markedMap = HashMap<Int, String>()

    private val today: String
        get() = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

    // 1-minute periodic ticker
    private val handler = Handler(Looper.getMainLooper())
    private val tickRunnable = object : Runnable {
        override fun run() {
            classifyAndRender()
            handler.postDelayed(this, 60_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAttendanceBinding.inflate(layoutInflater)
        setContentView(binding.root)
        session = SessionManager(this)
        setupBottomNav()
    }

    override fun onResume() {
        super.onResume()
        binding.bottomNav.selectedItemId = R.id.nav_attendance
        loadTodaySlots()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacksAndMessages(null)
    }

    // ──────────────────────────────────────────
    //  Data loading
    // ──────────────────────────────────────────

    private fun loadTodaySlots() {
        lifecycleScope.launch {
            try {
                val semId = session.getCurrentSemesterId().coerceAtLeast(0)
                val resp = RetrofitClient.api.getTodayClasses(semId, deviceTime())
                if (resp.success && resp.data != null) {
                    allSlots = resp.data
                    // Prime markedMap from server (already-marked classes for today)
                    for (slot in allSlots) {
                        slot.markedStatus?.let { markedMap[slot.slotId] = it }
                    }
                    handler.removeCallbacksAndMessages(null)
                    classifyAndRender()
                    handler.postDelayed(tickRunnable, 60_000L)
                    scheduleExactTriggers()
                } else {
                    showBothEmpty()
                }
            } catch (e: Exception) {
                Toast.makeText(this@AttendanceActivity, "Failed to load classes", Toast.LENGTH_SHORT).show()
                showBothEmpty()
            }
        }
    }

    /** After marking, re-fetch to refresh attendance_pct values */
    private fun refreshSlotsData() {
        lifecycleScope.launch {
            try {
                val semId = session.getCurrentSemesterId().coerceAtLeast(0)
                val resp = RetrofitClient.api.getTodayClasses(semId, deviceTime())
                if (resp.success && resp.data != null) {
                    allSlots = resp.data
                    for (slot in allSlots) {
                        slot.markedStatus?.let {
                            if (!markedMap.containsKey(slot.slotId)) markedMap[slot.slotId] = it
                        }
                    }
                    classifyAndRender()
                }
            } catch (_: Exception) {}
        }
    }

    // ──────────────────────────────────────────
    //  Time helpers (API 21+ safe, no java.time)
    // ──────────────────────────────────────────

    private fun parseMinutes(timeStr: String): Int {
        val parts = timeStr.trim().split(":")
        return (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 +
               (parts.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    private fun currentMinutes(): Int {
        val c = Calendar.getInstance()
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    /** Returns device-local HH:MM string for passing to server as query param. */
    private fun deviceTime(): String {
        val c = Calendar.getInstance()
        return String.format(Locale.getDefault(), "%02d:%02d",
            c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
    }

    private fun currentTotalMs(): Long {
        val c = Calendar.getInstance()
        return (c.get(Calendar.HOUR_OF_DAY) * 3600L +
                c.get(Calendar.MINUTE) * 60L +
                c.get(Calendar.SECOND)) * 1000L
    }

    /** Post one precise trigger for each upcoming class end time */
    private fun scheduleExactTriggers() {
        val nowMs = currentTotalMs()
        for (slot in allSlots) {
            if (markedMap.containsKey(slot.slotId)) continue
            val endMs = parseMinutes(slot.endTime) * 60_000L
            val delay = endMs - nowMs
            if (delay > 0) handler.postDelayed({ classifyAndRender() }, delay)
        }
    }

    // ──────────────────────────────────────────
    //  Classify & render (grouped by subject)
    // ──────────────────────────────────────────

    private fun classifyAndRender() {
        val now = currentMinutes()

        // upcoming = not marked AND class hasn't ended yet
        val upcoming  = allSlots.filter { !markedMap.containsKey(it.slotId) && parseMinutes(it.endTime) > now }
        // completed = marked OR class has ended
        val completed = allSlots.filter {  markedMap.containsKey(it.slotId) || parseMinutes(it.endTime) <= now }

        // Group by subjectId preserving insertion order
        val upcomingGroups  = upcoming.groupBy  { it.subjectId }
        val completedGroups = completed.groupBy { it.subjectId }

        renderGroupedSection(
            binding.llUpcomingContainer,
            binding.tvUpcomingEmpty,
            upcomingGroups,
            isCompleted = false
        )
        renderGroupedSection(
            binding.llCompletedContainer,
            binding.tvCompletedEmpty,
            completedGroups,
            isCompleted = true
        )
    }

    private fun renderGroupedSection(
        container: LinearLayout,
        emptyView: TextView,
        groups: Map<Int, List<DashboardClass>>,
        isCompleted: Boolean
    ) {
        container.removeAllViews()
        if (groups.isEmpty()) {
            emptyView.visibility = View.VISIBLE
            return
        }
        emptyView.visibility = View.GONE
        val inflater = LayoutInflater.from(this)
        for ((_, slots) in groups) {
            inflateGroupCard(inflater, slots, container, isCompleted)
        }
    }

    private fun inflateGroupCard(
        inflater: LayoutInflater,
        slots: List<DashboardClass>,
        container: LinearLayout,
        isCompleted: Boolean
    ) {
        val groupCard = inflater.inflate(R.layout.item_att_subject_group, container, false)
        val rep = slots.first()

        // — Subject name —
        groupCard.findViewById<TextView>(R.id.tvGroupSubjectName).text = rep.subjectName

        // — Attendance % (overall, from server) —
        val pct = rep.attendancePct
        val tvPct = groupCard.findViewById<TextView>(R.id.tvGroupPct)
        if (rep.expectedClasses == 0) {
            tvPct.text = "Not started"
            tvPct.setTextColor(resources.getColor(R.color.text_secondary, null))
        } else {
            tvPct.text = "${"%.1f".format(pct)}%"
            tvPct.setTextColor(resources.getColor(
                if (pct >= 75f) R.color.primary_green else R.color.red_500, null))
        }

        // — Overall count —
        val totalDisplay = if (rep.expectedClasses > 0) rep.expectedClasses else rep.totalMarked
        groupCard.findViewById<TextView>(R.id.tvGroupCount).text =
            "${rep.presentCount}/$totalDisplay overall"
        groupCard.findViewById<TextView>(R.id.tvGroupTodayCount).text =
            "${slots.size} slot${if (slots.size > 1) "s" else ""} today"

        // — Progress bar —
        groupCard.findViewById<android.widget.ProgressBar>(R.id.groupProgressBar).progress = pct.toInt()

        // — Attended / Missed —
        groupCard.findViewById<TextView>(R.id.tvGroupAttended).text =
            "✓ ${rep.presentCount} Attended"
        val missed = rep.totalMarked - rep.presentCount
        groupCard.findViewById<TextView>(R.id.tvGroupMissed).text = "✗ ${missed.coerceAtLeast(0)} Missed"

        // — Accent bar color based on pct —
        groupCard.findViewById<View>(R.id.groupAccentBar).setBackgroundColor(
            resources.getColor(
                if (pct >= 75f || rep.expectedClasses == 0) R.color.primary_green else R.color.red_500, null)
        )

        // — Slot rows —
        val slotContainer = groupCard.findViewById<LinearLayout>(R.id.llSlotRows)
        for (slot in slots) {
            inflateSlotRow(inflater, slot, slotContainer, groupCard)
        }

        container.addView(groupCard)
    }

    private fun inflateSlotRow(
        inflater: LayoutInflater,
        slot: DashboardClass,
        slotContainer: LinearLayout,
        groupCard: android.view.View
    ) {
        val row     = inflater.inflate(R.layout.item_att_slot_row, slotContainer, false)
        val tvTime  = row.findViewById<TextView>(R.id.tvSlotTime)
        val tvStat  = row.findViewById<TextView>(R.id.tvSlotStatus)
        val llBtns  = row.findViewById<android.view.View>(R.id.llSlotButtons)
        val btnP    = row.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnSlotPresent)
        val btnA    = row.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnSlotAbsent)

        tvTime.text = "${slot.startTime} – ${slot.endTime}"

        val nowMin   = currentMinutes()
        val startMin = parseMinutes(slot.startTime)
        val endMin   = parseMinutes(slot.endTime)
        val alreadyMarked = markedMap[slot.slotId]

        when {
            alreadyMarked != null -> {
                // Already marked — show badge
                llBtns.visibility = android.view.View.GONE
                tvStat.visibility = android.view.View.VISIBLE
                applySlotStatus(tvStat, alreadyMarked)
            }
            endMin <= nowMin -> {
                // Class has ended and not yet marked — show Present / Absent buttons
                tvStat.visibility = android.view.View.GONE
                llBtns.visibility = android.view.View.VISIBLE
                btnP.setOnClickListener {
                    performMarkSlot(slot, "present", tvStat, llBtns, groupCard)
                }
                btnA.setOnClickListener {
                    performMarkSlot(slot, "absent", tvStat, llBtns, groupCard)
                }
            }
            startMin <= nowMin -> {
                // Class is in progress — no marking yet
                llBtns.visibility = android.view.View.GONE
                tvStat.visibility = android.view.View.VISIBLE
                tvStat.text = "⏳ In Progress"
                tvStat.setTextColor(resources.getColor(R.color.icon_orange, null))
            }
            else -> {
                // Class hasn't started yet — no marking
                llBtns.visibility = android.view.View.GONE
                tvStat.visibility = android.view.View.VISIBLE
                tvStat.text = "Upcoming"
                tvStat.setTextColor(resources.getColor(R.color.text_secondary, null))
            }
        }
        slotContainer.addView(row)
    }

    private fun applySlotStatus(tvStatus: TextView, status: String) {
        if (status == "present") {
            tvStatus.text = "✓ Present"
            tvStatus.setTextColor(resources.getColor(R.color.primary_green, null))
        } else {
            tvStatus.text = "✗ Absent"
            tvStatus.setTextColor(resources.getColor(R.color.red_500, null))
        }
    }

    private fun performMarkSlot(
        slot: DashboardClass,
        status: String,
        tvStatus: TextView,
        llButtons: android.view.View,
        groupCard: android.view.View
    ) {
        (llButtons as? android.view.ViewGroup)?.let { vg ->
            for (i in 0 until vg.childCount) {
                (vg.getChildAt(i) as? com.google.android.material.button.MaterialButton)?.isEnabled = false
            }
        }
        lifecycleScope.launch {
            try {
                val req = AttendanceMarkRequest(
                    subjectId   = slot.subjectId,
                    classSlotId = slot.slotId,
                    date        = today,
                    status      = status,
                    deviceTime  = deviceTime()
                )
                val resp = RetrofitClient.api.markAttendance(req)
                if (resp.success) {
                    markedMap[slot.slotId] = status
                    llButtons.visibility = android.view.View.GONE
                    tvStatus.visibility  = android.view.View.VISIBLE
                    applySlotStatus(tvStatus, status)
                    // Update the group card header stats from response
                    resp.data?.let { d ->
                        val tvPct = groupCard.findViewById<TextView>(R.id.tvGroupPct)
                        if (d.expectedClasses == 0) {
                            tvPct.text = "Not started"
                            tvPct.setTextColor(resources.getColor(R.color.text_secondary, null))
                        } else {
                            tvPct.text = "${"%.1f".format(d.attendancePct)}%"
                            tvPct.setTextColor(resources.getColor(
                                if (d.attendancePct >= 75f) R.color.primary_green else R.color.red_500, null))
                        }
                        groupCard.findViewById<android.widget.ProgressBar>(R.id.groupProgressBar)
                            .progress = d.attendancePct.toInt()
                        val total = if (d.expectedClasses > 0) d.expectedClasses else d.totalMarked
                        groupCard.findViewById<TextView>(R.id.tvGroupCount).text =
                            "${d.presentCount}/$total overall"
                        groupCard.findViewById<TextView>(R.id.tvGroupAttended).text =
                            "✓ ${d.presentCount} Attended"
                        groupCard.findViewById<TextView>(R.id.tvGroupMissed).text =
                            "✗ ${d.totalMissed} Missed"
                        groupCard.findViewById<View>(R.id.groupAccentBar).setBackgroundColor(
                            resources.getColor(
                                if (d.attendancePct >= 75f || d.expectedClasses == 0) R.color.primary_green else R.color.red_500, null)
                        )
                        // Low attendance warning
                        if (d.expectedClasses > 0 && d.attendancePct < 75f) {
                            Toast.makeText(this@AttendanceActivity,
                                "⚠ ${slot.subjectName}: ${d.attendancePct.toInt()}% – below 75%, please attend!",
                                Toast.LENGTH_LONG).show()
                        }
                    }
                    Toast.makeText(this@AttendanceActivity,
                        "${slot.subjectName}  ${slot.startTime}–${slot.endTime}: ${status.replaceFirstChar { it.uppercase() }}",
                        Toast.LENGTH_SHORT).show()
                    refreshSlotsData()
                } else {
                    Toast.makeText(this@AttendanceActivity,
                        resp.message ?: "Failed", Toast.LENGTH_SHORT).show()
                    (llButtons as? android.view.ViewGroup)?.let { vg ->
                        for (i in 0 until vg.childCount) {
                            (vg.getChildAt(i) as? com.google.android.material.button.MaterialButton)?.isEnabled = true
                        }
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(this@AttendanceActivity,
                    "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ──────────────────────────────────────────
    //  Helpers
    // ──────────────────────────────────────────

    private fun showBothEmpty() {
        binding.llUpcomingContainer.removeAllViews()
        binding.llCompletedContainer.removeAllViews()
        binding.tvUpcomingEmpty.visibility  = View.VISIBLE
        binding.tvCompletedEmpty.visibility = View.VISIBLE
    }

    private fun setupBottomNav() {
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    startActivity(Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT })
                    overridePendingTransition(0, 0); true
                }
                R.id.nav_timetable -> {
                    startActivity(Intent(this, TimetableActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT })
                    overridePendingTransition(0, 0); true
                }
                R.id.nav_subjects -> {
                    startActivity(Intent(this, SubjectsActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT })
                    overridePendingTransition(0, 0); true
                }
                R.id.nav_attendance -> true
                R.id.nav_settings -> {
                    startActivity(Intent(this, SettingsActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT })
                    overridePendingTransition(0, 0); true
                }
                else -> false
            }
        }
    }
}
