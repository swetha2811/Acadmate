package com.example.acadmate

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.acadmate.databinding.ActivityTimetableBinding
import com.example.acadmate.network.*
import com.example.acadmate.notifications.NotificationScheduler
import com.example.acadmate.session.SessionManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class TimetableActivity : AppCompatActivity() {

    private lateinit var binding: ActivityTimetableBinding
    private lateinit var session: SessionManager
    private var selectedDayTab: TextView? = null
    private var selectedDayName: String = "Monday"

    private val cardColors = listOf("#4A7FD4", "#1DBBA0", "#9B59B6", "#F5A623", "#E11D48", "#0891B2")
    private var colorIndex = 0

    // Data passed between "Add Subject" and "Add Class Slot" sheets
    private var pendingSubjectName    = ""
    private var pendingSubjectCode    = ""
    private var pendingSubjectCredits = 3
    private var pendingSubjectType    = "Theory"
    private var pendingMinAttendance  = 75
    private var pendingTotalClasses   = 72
    private var pendingClassesPerWeek = 3
    private var pendingClassesPerDay  = 1
    private var pendingSubjectId      = 0

    // Semesters
    private var currentSemesterId = 0
    private var semesterList: List<com.example.acadmate.network.Semester> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTimetableBinding.inflate(layoutInflater)
        setContentView(binding.root)
        session = SessionManager(this)

        setActiveDay(binding.tabMon, "Monday")
        binding.tabMon.setOnClickListener { setActiveDay(binding.tabMon, "Monday") }
        binding.tabTue.setOnClickListener { setActiveDay(binding.tabTue, "Tuesday") }
        binding.tabWed.setOnClickListener { setActiveDay(binding.tabWed, "Wednesday") }
        binding.tabThu.setOnClickListener { setActiveDay(binding.tabThu, "Thursday") }
        binding.tabFri.setOnClickListener { setActiveDay(binding.tabFri, "Friday") }

        binding.fab.setOnClickListener { showTimetableOptionsSheet() }
        setupBottomNav()
        loadCurrentSemester()

        // Handle intent: immediately show add dialog or add subject sheet
        when {
            intent.getBooleanExtra("SHOW_ADD_DIALOG", false) ->
                binding.root.post { showTimetableOptionsSheet() }
            intent.getBooleanExtra("SHOW_ADD_SUBJECT", false) ->
                binding.root.post { showAddSubjectSheet() }
        }
    }

    override fun onResume() {
        super.onResume()
        binding.cardsContainer.apply {
            alpha = 0f; translationY = resources.displayMetrics.density * 60
            animate().translationY(0f).alpha(1f).setDuration(800)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
        }
        binding.bottomNav.selectedItemId = R.id.nav_timetable
        loadSlotsForDay(selectedDayName)
    }

    private fun loadCurrentSemester() {
        lifecycleScope.launch {
            try {
                val resp = RetrofitClient.api.listSemesters()
                if (resp.success && !resp.data.isNullOrEmpty()) {
                    semesterList = resp.data
                    val sem = resp.data.last()
                    currentSemesterId = sem.id
                    session.setCurrentSemesterId(sem.id)
                    val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                    val dispFmt = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                    binding.tvSemTitle.text = sem.name
                    try {
                        binding.tvSemStartDate.text = dispFmt.format(isoFmt.parse(sem.startDate)!!)
                        binding.tvSemEndDate.text = dispFmt.format(isoFmt.parse(sem.endDate)!!)
                    } catch (_: Exception) {}
                }
                // Make the semester title tappable to switch between semesters
                binding.tvSemTitle.setOnClickListener { showSemesterPicker() }
            } catch (_: Exception) {}
            loadSlotsForDay(selectedDayName)
        }
    }

    private fun showSemesterPicker() {
        if (semesterList.isEmpty()) {
            Toast.makeText(this, "No semesters yet. Create one first.", Toast.LENGTH_SHORT).show()
            return
        }
        val names = semesterList.map { it.name }.toTypedArray()
        val currentIndex = semesterList.indexOfFirst { it.id == currentSemesterId }.coerceAtLeast(0)
        android.app.AlertDialog.Builder(this)
            .setTitle("Select Semester")
            .setSingleChoiceItems(names, currentIndex) { dialog, which ->
                val selected = semesterList[which]
                currentSemesterId = selected.id
                session.setCurrentSemesterId(selected.id)
                binding.tvSemTitle.text = selected.name
                val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val dispFmt = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                try {
                    binding.tvSemStartDate.text = dispFmt.format(isoFmt.parse(selected.startDate)!!)
                    binding.tvSemEndDate.text = dispFmt.format(isoFmt.parse(selected.endDate)!!)
                } catch (_: Exception) {}
                loadSlotsForDay(selectedDayName)
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun loadSlotsForDay(day: String) {
        lifecycleScope.launch {
            try {
                val resp = RetrofitClient.api.listClassSlots(day, currentSemesterId)
                binding.cardsContainer.removeAllViews()
                colorIndex = 0
                if (resp.success && !resp.data.isNullOrEmpty()) {
                    // Group slots by subjectId — preserves order of first appearance
                    val grouped = linkedMapOf<Int, MutableList<ClassSlot>>()
                    resp.data.forEach { slot ->
                        grouped.getOrPut(slot.subjectId) { mutableListOf() }.add(slot)
                    }
                    grouped.values.forEach { subjectSlots -> addGroupedClassCard(subjectSlots) }
                }
            } catch (_: Exception) { }
        }
    }

    // ── Option sheet ─────────────────────────────────────────────────────────

    private fun showTimetableOptionsSheet() {
        val dialog = BottomSheetDialog(this)
        val v = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_timetable_options, null)
        dialog.setContentView(v)
        v.findViewById<View>(R.id.btnOptNewSemester).setOnClickListener {
            dialog.dismiss(); showNewSemesterSheet()
        }
        v.findViewById<View>(R.id.btnOptAddSubjectClass).setOnClickListener {
            dialog.dismiss(); showAddSubjectSheet()
        }
        dialog.show()
    }

    // ── New Semester sheet ───────────────────────────────────────────────────

    private fun showNewSemesterSheet() {
        val dialog = BottomSheetDialog(this)
        val v = LayoutInflater.from(this).inflate(R.layout.dialog_new_semester, null)
        dialog.setContentView(v)

        val etName   = v.findViewById<EditText>(R.id.etSemesterName)
        val tvStart  = v.findViewById<TextView>(R.id.tvStartDate)
        val tvEnd    = v.findViewById<TextView>(R.id.tvEndDate)
        val divStart = v.findViewById<View>(R.id.divStartDate)
        val divEnd   = v.findViewById<View>(R.id.divEndDate)
        val cardDur  = v.findViewById<LinearLayout>(R.id.cardSemDuration)
        val pbDur    = v.findViewById<ProgressBar>(R.id.semDurationProgress)
        val tvRange  = v.findViewById<TextView>(R.id.tvSemDateRange)
        val tvWeeks  = v.findViewById<TextView>(R.id.tvSemWeeks)
        val btnCreate = v.findViewById<Button>(R.id.btnCreateSemester)

        var startCal: Calendar? = null
        var endCal: Calendar? = null
        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val dispFmt = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
        val dispFmt2 = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())

        fun updateDurationCard() {
            val s = startCal ?: return; val e = endCal ?: return
            if (!e.after(s)) return
            cardDur.visibility = View.VISIBLE
            tvRange.text = "${isoFmt.format(s.time)} → ${isoFmt.format(e.time)}"
            val weeks = (((e.timeInMillis - s.timeInMillis) / (1000L * 60 * 60 * 24)).toInt() / 7).coerceAtLeast(1)
            tvWeeks.text = "~$weeks week${if (weeks != 1) "s" else ""}"
            pbDur.progress = ((weeks / 24f) * 100).toInt().coerceIn(1, 100)
        }

        v.findViewById<LinearLayout>(R.id.btnPickStartDate).setOnClickListener {
            val c = startCal ?: Calendar.getInstance()
            DatePickerDialog(this, { _, y, m, d ->
                startCal = Calendar.getInstance().apply { set(y, m, d) }
                tvStart.text = dispFmt.format(startCal!!.time)
                tvStart.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
                divStart.setBackgroundColor(ContextCompat.getColor(this, R.color.primary_green))
                updateDurationCard()
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
        }

        v.findViewById<LinearLayout>(R.id.btnPickEndDate).setOnClickListener {
            val c = endCal ?: Calendar.getInstance()
            DatePickerDialog(this, { _, y, m, d ->
                endCal = Calendar.getInstance().apply { set(y, m, d) }
                tvEnd.text = dispFmt.format(endCal!!.time)
                tvEnd.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
                divEnd.setBackgroundColor(ContextCompat.getColor(this, R.color.primary_green))
                updateDurationCard()
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
        }

        btnCreate.setOnClickListener {
            val name = etName.text.toString().trim().ifEmpty { "New Semester" }
            val start = startCal?.let { isoFmt.format(it.time) } ?: isoFmt.format(Date())
            val end   = endCal?.let   { isoFmt.format(it.time) } ?: isoFmt.format(Date())
            btnCreate.isEnabled = false; btnCreate.text = "Creating…"
            lifecycleScope.launch {
                try {
                    val resp = RetrofitClient.api.createSemester(CreateSemesterRequest(name, start, end))
                    if (resp.success && resp.data != null) {
                        currentSemesterId = resp.data.id
                        binding.tvSemTitle.text = name
                        startCal?.let { binding.tvSemStartDate.text = dispFmt2.format(it.time) }
                        endCal?.let   { binding.tvSemEndDate.text = dispFmt2.format(it.time) }
                        binding.tvSemProgressPct.text = "0% complete"
                        binding.semProgressBar.progress = 0
                        // Refresh semester list for the picker
                        try {
                            val listResp = RetrofitClient.api.listSemesters()
                            if (listResp.success && !listResp.data.isNullOrEmpty()) {
                                semesterList = listResp.data
                            }
                        } catch (_: Exception) {}
                        dialog.dismiss()
                        Toast.makeText(this@TimetableActivity, "\"$name\" created!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this@TimetableActivity, resp.message, Toast.LENGTH_SHORT).show()
                        btnCreate.isEnabled = true; btnCreate.text = "Create Semester"
                    }
                } catch (e: Exception) {
                    Toast.makeText(this@TimetableActivity, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                    btnCreate.isEnabled = true; btnCreate.text = "Create Semester"
                }
            }
        }
        v.findViewById<ImageView>(R.id.btnCloseNewSemester).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    // ── Add Subject sheet ────────────────────────────────────────────────────

    private fun showAddSubjectSheet() {
        if (currentSemesterId == 0) {
            Toast.makeText(this, "Please create a semester first", Toast.LENGTH_SHORT).show()
            showNewSemesterSheet(); return
        }
        val dialog = BottomSheetDialog(this)
        val v = LayoutInflater.from(this).inflate(R.layout.dialog_add_subject, null)
        dialog.setContentView(v)

        val etName   = v.findViewById<EditText>(R.id.etSubjectName)
        val etCode   = v.findViewById<EditText>(R.id.etSubjectCode)
        val etCred   = v.findViewById<EditText>(R.id.etCredits)
        val etCpw    = v.findViewById<EditText>(R.id.etClassesPerWeek)
        val etCpd    = v.findViewById<EditText>(R.id.etClassesPerDay)
        val etMinAtt = v.findViewById<EditText>(R.id.etMinAttendance)
        val tvTotal  = v.findViewById<TextView>(R.id.tvTotalClasses)
        val tvMin    = v.findViewById<TextView>(R.id.tvMinClasses)
        val pbEst    = v.findViewById<ProgressBar>(R.id.estimateProgressBar)
        val btnAdd   = v.findViewById<Button>(R.id.btnAddSubject)

        val btnTheory    = v.findViewById<TextView>(R.id.btnTypeTheory)
        val btnPractical = v.findViewById<TextView>(R.id.btnTypePractical)
        val btnMixed     = v.findViewById<TextView>(R.id.btnTypeMixed)
        var selectedType = "Theory"

        fun applyToggle(active: TextView, vararg inactive: TextView) {
            active.background = ContextCompat.getDrawable(this, R.drawable.bg_day_active)
            active.setTextColor(ContextCompat.getColor(this, R.color.white))
            active.setTypeface(null, Typeface.BOLD)
            inactive.forEach {
                it.background = ContextCompat.getDrawable(this, R.drawable.bg_day_inactive)
                it.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
                it.setTypeface(null, Typeface.NORMAL)
            }
        }

        btnTheory.setOnClickListener    { selectedType = "Theory";    applyToggle(btnTheory, btnPractical, btnMixed) }
        btnPractical.setOnClickListener { selectedType = "Practical"; applyToggle(btnPractical, btnTheory, btnMixed) }
        btnMixed.setOnClickListener     { selectedType = "Mixed";     applyToggle(btnMixed, btnTheory, btnPractical) }

        fun recalc() {
            val cpw = etCpw.text.toString().toIntOrNull() ?: 3
            val cpd = etCpd.text.toString().toIntOrNull() ?: 1
            val att = etMinAtt.text.toString().toIntOrNull() ?: 75
            val tot = cpw * cpd * 24; val minC = (tot * att / 100.0).toInt()
            tvTotal.text = tot.toString(); tvMin.text = minC.toString()
            pbEst.progress = if (tot > 0) ((minC.toFloat() / tot) * 100).toInt() else 0
        }
        recalc()
        val watcher = object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = recalc()
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        }
        etCpw.addTextChangedListener(watcher); etCpd.addTextChangedListener(watcher); etMinAtt.addTextChangedListener(watcher)

        btnAdd.setOnClickListener {
            val name = etName.text.toString().trim()
            if (name.isEmpty()) { etName.error = "Enter a subject name"; return@setOnClickListener }
            pendingSubjectName    = name
            pendingSubjectCode    = etCode.text.toString().trim().ifEmpty { "CODE" }
            pendingSubjectCredits = etCred.text.toString().toIntOrNull() ?: 3
            pendingSubjectType    = selectedType
            pendingMinAttendance  = etMinAtt.text.toString().toIntOrNull() ?: 75
            pendingTotalClasses   = tvTotal.text.toString().toIntOrNull() ?: 72
            pendingClassesPerWeek = etCpw.text.toString().toIntOrNull() ?: 3
            pendingClassesPerDay  = etCpd.text.toString().toIntOrNull() ?: 1
            btnAdd.isEnabled = false; btnAdd.text = "Creating…"

            lifecycleScope.launch {
                try {
                    val resp = RetrofitClient.api.createSubject(
                        CreateSubjectRequest(
                            semesterId        = currentSemesterId,
                            name              = pendingSubjectName,
                            code              = pendingSubjectCode,
                            credits           = pendingSubjectCredits,
                            type              = pendingSubjectType,
                            classesPerWeek    = pendingClassesPerWeek,
                            classesPerDay     = pendingClassesPerDay,
                            minAttendancePct  = pendingMinAttendance,
                            totalClasses      = pendingTotalClasses
                        )
                    )
                    if (resp.success && resp.data != null) {
                        pendingSubjectId = resp.data.id
                        dialog.dismiss()
                        showDaySelectionSheet()
                    } else {
                        Toast.makeText(this@TimetableActivity, resp.message, Toast.LENGTH_SHORT).show()
                        btnAdd.isEnabled = true; btnAdd.text = "Continue to Schedule"
                    }
                } catch (e: Exception) {
                    Toast.makeText(this@TimetableActivity, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                    btnAdd.isEnabled = true; btnAdd.text = "Continue to Schedule"
                }
            }
        }
        v.findViewById<ImageView>(R.id.btnCloseAddSubject).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    // ── Day / Week selection sheet (replaces single Add Class Slot) ──────────

    private fun showDaySelectionSheet() {
        val dialog = BottomSheetDialog(this)
        val v = LayoutInflater.from(this).inflate(R.layout.dialog_day_week_selection, null)
        dialog.setContentView(v)

        v.findViewById<TextView>(R.id.tvDaySubjectName).text = pendingSubjectName
        v.findViewById<TextView>(R.id.tvDayHint).text =
            "Select up to $pendingClassesPerWeek day${if (pendingClassesPerWeek != 1) "s" else ""} (classes/week)"

        val chipIds  = listOf(R.id.dayChipMon, R.id.dayChipTue, R.id.dayChipWed,
                               R.id.dayChipThu, R.id.dayChipFri, R.id.dayChipSat)
        val dayNames = listOf("Monday","Tuesday","Wednesday","Thursday","Friday","Saturday")
        val chips    = chipIds.map { v.findViewById<TextView>(it) }
        val selectedDays = mutableListOf<String>()   // ordered by tap
        var isPerDay = false

        fun refreshChips() {
            chips.forEachIndexed { i, chip ->
                val active = dayNames[i] in selectedDays
                chip.background = ContextCompat.getDrawable(this,
                    if (active) R.drawable.bg_day_active else R.drawable.bg_day_inactive)
                chip.setTextColor(ContextCompat.getColor(this,
                    if (active) R.color.white else R.color.text_secondary))
                chip.setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
            }
        }

        chips.forEachIndexed { i, chip ->
            chip.setOnClickListener {
                val day = dayNames[i]
                if (day in selectedDays) {
                    selectedDays.remove(day)
                } else {
                    if (selectedDays.size >= pendingClassesPerWeek) {
                        Toast.makeText(this, "Max $pendingClassesPerWeek day(s) allowed", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    selectedDays.add(day)
                }
                refreshChips()
                rebuildSlots(v, selectedDays, isPerDay, pendingClassesPerDay)
            }
        }
        val btnSingle = v.findViewById<TextView>(R.id.btnModeSingle)
        val btnPerDay = v.findViewById<TextView>(R.id.btnModePerDay)

        fun applyModeToggle(perDay: Boolean) {
            isPerDay = perDay
            val (activeBtn, inactiveBtn) = if (perDay) btnPerDay to btnSingle else btnSingle to btnPerDay
            activeBtn.background = ContextCompat.getDrawable(this, R.drawable.bg_day_active)
            activeBtn.setTextColor(ContextCompat.getColor(this, R.color.white))
            activeBtn.setTypeface(null, Typeface.BOLD)
            inactiveBtn.background = ContextCompat.getDrawable(this, R.drawable.bg_day_inactive)
            inactiveBtn.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            inactiveBtn.setTypeface(null, Typeface.NORMAL)
            rebuildSlots(v, selectedDays, isPerDay, pendingClassesPerDay)
        }

        btnSingle.setOnClickListener { applyModeToggle(false) }
        btnPerDay.setOnClickListener { applyModeToggle(true) }
        applyModeToggle(false)   // initial state

        val btnConfirm = v.findViewById<Button>(R.id.btnConfirmDays)
        btnConfirm.setOnClickListener {
            if (selectedDays.isEmpty()) {
                Toast.makeText(this, "Select at least one day", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val container = v.findViewById<LinearLayout>(R.id.llTimeSlotsContainer)
            val requests = buildSlotRequests(container, selectedDays, isPerDay, pendingClassesPerDay, pendingSubjectId)
            if (requests == null) return@setOnClickListener   // validation failed — already toasted
            btnConfirm.isEnabled = false; btnConfirm.text = "Adding…"
            lifecycleScope.launch {
                var successCount = 0
                var needsRefresh = false
                for (req in requests) {
                    try {
                        val resp = RetrofitClient.api.createClassSlot(req)
                        if (resp.success && resp.data != null) {
                            successCount++
                            NotificationScheduler.scheduleClassReminder(this@TimetableActivity, resp.data)
                            NotificationScheduler.scheduleAttendancePrompt(this@TimetableActivity, resp.data)
                            if (req.day == selectedDayName) needsRefresh = true
                        }
                    } catch (_: Exception) {}
                }
                dialog.dismiss()
                Toast.makeText(this@TimetableActivity,
                    "$pendingSubjectName: $successCount slot(s) added!", Toast.LENGTH_SHORT).show()
                if (needsRefresh) loadSlotsForDay(selectedDayName)
                // If launched just to add a subject (from MainActivity FAB), pop back
                val launchedToAdd = intent.getBooleanExtra("SHOW_ADD_SUBJECT", false) ||
                                    intent.getBooleanExtra("SHOW_ADD_DIALOG", false)
                if (launchedToAdd && successCount > 0) finish()
                if (successCount == 0) btnConfirm.isEnabled = true
            }
        }
        v.findViewById<ImageView>(R.id.btnCloseDaySheet).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    /** Rebuilds the llTimeSlotsContainer based on current selected days + mode + cpd */
    private fun rebuildSlots(
        v: View,
        selectedDays: List<String>,
        isPerDay: Boolean,
        cpd: Int
    ) {
        val container = v.findViewById<LinearLayout>(R.id.llTimeSlotsContainer)
        container.removeAllViews()
        if (selectedDays.isEmpty()) return

        val dp4 = (4 * resources.displayMetrics.density).toInt()
        val dp8 = (8 * resources.displayMetrics.density).toInt()
        val dp12 = (12 * resources.displayMetrics.density).toInt()
        val dp16 = (16 * resources.displayMetrics.density).toInt()

        fun addSectionLabel(text: String) {
            val tv = TextView(this)
            tv.text = text; tv.textSize = 13f; tv.setTypeface(null, Typeface.BOLD)
            tv.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
            tv.setPadding(0, dp8, 0, dp4)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dp8; tv.layoutParams = lp
            container.addView(tv)
        }

        fun addTimeRow(label: String, tag: String) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = android.view.Gravity.CENTER_VERTICAL
            row.setPadding(0, dp8, 0, dp4)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            row.layoutParams = lp

            val lbl = TextView(this); lbl.text = label; lbl.textSize = 13f
            lbl.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            val lblLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            lbl.layoutParams = lblLp; row.addView(lbl)

            val tvStart = TextView(this); tvStart.text = "Tap to set"
            tvStart.textSize = 13f; tvStart.setTextColor(ContextCompat.getColor(this, R.color.primary_green))
            tvStart.tag = "start_$tag"
            tvStart.setPadding(dp12, dp8, dp12, dp8)
            tvStart.background = ContextCompat.getDrawable(this, R.drawable.bg_deadline_card)
            tvStart.setOnClickListener {
                val c = Calendar.getInstance()
                TimePickerDialog(this, { _, h, m ->
                    tvStart.text = String.format(Locale.getDefault(), "%02d:%02d", h, m)
                }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show()
            }
            val startLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            startLp.marginEnd = dp8; tvStart.layoutParams = startLp; row.addView(tvStart)

            val tvEnd = TextView(this); tvEnd.text = "Tap to set"
            tvEnd.textSize = 13f; tvEnd.setTextColor(0xFFE11D48.toInt())
            tvEnd.tag = "end_$tag"
            tvEnd.setPadding(dp12, dp8, dp12, dp8)
            tvEnd.background = ContextCompat.getDrawable(this, R.drawable.bg_deadline_card)
            tvEnd.setOnClickListener {
                val c = Calendar.getInstance()
                TimePickerDialog(this, { _, h, m ->
                    tvEnd.text = String.format(Locale.getDefault(), "%02d:%02d", h, m)
                }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show()
            }
            tvEnd.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            row.addView(tvEnd)
            container.addView(row)

            // Divider
            val div = View(this)
            div.setBackgroundColor(0x1A000000)
            div.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).also { it.topMargin = dp4 }
            container.addView(div)
        }

        fun addRoomModeRow(tag: String) {
            // Room
            val etRoom = EditText(this); etRoom.hint = "Room (optional)"; etRoom.textSize = 13f
            etRoom.background = ContextCompat.getDrawable(this, R.drawable.bg_deadline_card)
            etRoom.tag = "room_$tag"; etRoom.setPadding(dp12, dp8, dp12, dp8)
            val rlp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            rlp.topMargin = dp8; rlp.bottomMargin = dp8; etRoom.layoutParams = rlp
            container.addView(etRoom)

            // Mode toggle
            val modeRow = LinearLayout(this); modeRow.orientation = LinearLayout.HORIZONTAL
            val lpMode = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lpMode.bottomMargin = dp16; modeRow.layoutParams = lpMode
            val modeLabel = TextView(this); modeLabel.text = "Mode: "; modeLabel.textSize = 13f
            modeLabel.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            modeRow.addView(modeLabel)

            fun makeMode(text: String, active: Boolean): TextView {
                val tv = TextView(this); tv.text = text; tv.textSize = 12f; tv.gravity = android.view.Gravity.CENTER
                tv.setPadding(dp12, dp8, dp12, dp8)
                tv.tag = if (active) "mode_active_$tag" else "mode_inactive_$tag"
                if (active) {
                    tv.background = ContextCompat.getDrawable(this, R.drawable.bg_day_active)
                    tv.setTextColor(ContextCompat.getColor(this, R.color.white))
                    tv.setTypeface(null, Typeface.BOLD)
                } else {
                    tv.background = ContextCompat.getDrawable(this, R.drawable.bg_day_inactive)
                    tv.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
                }
                return tv
            }
            val tvTheory    = makeMode("Theory", true)
            val tvPractical = makeMode("Practical", false)
            tvTheory.tag    = "modeT_$tag"
            tvPractical.tag = "modeP_$tag"
            fun toggleMode(selTheory: Boolean) {
                (tvTheory.background as? android.graphics.drawable.GradientDrawable)
                tvTheory.background = ContextCompat.getDrawable(this,
                    if (selTheory) R.drawable.bg_day_active else R.drawable.bg_day_inactive)
                tvTheory.setTextColor(ContextCompat.getColor(this,
                    if (selTheory) R.color.white else R.color.text_secondary))
                tvTheory.setTypeface(null, if (selTheory) Typeface.BOLD else Typeface.NORMAL)
                tvPractical.background = ContextCompat.getDrawable(this,
                    if (!selTheory) R.drawable.bg_day_active else R.drawable.bg_day_inactive)
                tvPractical.setTextColor(ContextCompat.getColor(this,
                    if (!selTheory) R.color.white else R.color.text_secondary))
                tvPractical.setTypeface(null, if (!selTheory) Typeface.BOLD else Typeface.NORMAL)
                // store selection via tag hack
                tvTheory.isSelected  = selTheory
                tvPractical.isSelected = !selTheory
            }
            tvTheory.isSelected = true; tvPractical.isSelected = false
            tvTheory.setOnClickListener { toggleMode(true) }
            tvPractical.setOnClickListener { toggleMode(false) }
            val lpT = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lpT.marginEnd = dp8; tvTheory.layoutParams = lpT
            tvPractical.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            modeRow.addView(tvTheory); modeRow.addView(tvPractical)
            container.addView(modeRow)
        }

        if (!isPerDay) {
            addSectionLabel("Class Times (all selected days)")
            for (i in 1..cpd) { addTimeRow("Class $i Start → End", "single_$i") }
            addRoomModeRow("single")
        } else {
            for (day in selectedDays) {
                addSectionLabel("⬛ $day")
                for (i in 1..cpd) { addTimeRow("Class $i Start → End", "${day}_$i") }
                addRoomModeRow(day)
            }
        }
    }

    /** Walk the container and collect CreateClassSlotRequest for every day × slot. Returns null if validation fails. */
    private fun buildSlotRequests(
        container: LinearLayout,
        selectedDays: List<String>,
        isPerDay: Boolean,
        cpd: Int,
        subjectId: Int
    ): List<CreateClassSlotRequest>? {
        val requests = mutableListOf<CreateClassSlotRequest>()

        fun readTime(tag: String): String? {
            val tv = container.findViewWithTag<TextView>(tag) ?: return null
            val t = tv.text.toString()
            return if (t.contains(":")) t else null
        }

        fun readRoom(tag: String): String {
            val et = container.findViewWithTag<EditText>("room_$tag")
            return et?.text?.toString()?.trim()?.ifEmpty { "TBD" } ?: "TBD"
        }

        fun readMode(tag: String): String {
            val tv = container.findViewWithTag<TextView>("modeT_$tag")
            return if (tv?.isSelected == true) "Theory" else "Practical"
        }

        if (!isPerDay) {
            // Collect single-mode times
            val times = (1..cpd).map { i ->
                val s = readTime("start_single_$i")
                val e = readTime("end_single_$i")
                if (s == null || e == null) {
                    Toast.makeText(this, "Set time for Class $i", Toast.LENGTH_SHORT).show()
                    return null
                }
                s to e
            }
            val room = readRoom("room_single")
            val mode = readMode("single")
            for (day in selectedDays) {
                for ((start, end) in times) {
                    requests.add(CreateClassSlotRequest(subjectId, day, mode, start, end, room))
                }
            }
        } else {
            for (day in selectedDays) {
                val times = (1..cpd).map { i ->
                    val s = readTime("start_${day}_$i")
                    val e = readTime("end_${day}_$i")
                    if (s == null || e == null) {
                        Toast.makeText(this, "Set time for $day Class $i", Toast.LENGTH_SHORT).show()
                        return null
                    }
                    s to e
                }
                val room = readRoom("room_$day")
                val mode = readMode(day)
                for ((start, end) in times) {
                    requests.add(CreateClassSlotRequest(subjectId, day, mode, start, end, room))
                }
            }
        }
        return requests
    }

    // ── Build grouped card from multiple slots of the same subject ─────────────

    private fun addGroupedClassCard(subjectSlots: List<ClassSlot>) {
        if (subjectSlots.isEmpty()) return
        val primary = subjectSlots.first()  // use first slot for subject-level info
        val card = LayoutInflater.from(this).inflate(R.layout.item_timetable_class_card, binding.cardsContainer, false)
        val hexColor = cardColors[colorIndex % cardColors.size]; colorIndex++
        card.findViewById<View>(R.id.cardAccentBar).setBackgroundColor(Color.parseColor(hexColor))
        card.findViewById<TextView>(R.id.tvCardSubjectName).text  = primary.subjectName
        card.findViewById<TextView>(R.id.tvCardCode).text         = primary.subjectCode
        card.findViewById<TextView>(R.id.tvCardRoom).text         = primary.room
        card.findViewById<TextView>(R.id.tvCardMin).text          = "${primary.minAtt} %"
        card.findViewById<TextView>(R.id.tvCardCreditsVal).text   = primary.credits.toString()
        val pct = primary.attendancePct.toInt()
        card.findViewById<TextView>(R.id.tvCardClassesVal).text   = "${primary.presentCount}/${primary.totalClasses}"
        card.findViewById<ProgressBar>(R.id.cardAttendanceBar).progress = pct
        card.findViewById<TextView>(R.id.tvCardAttendancePct).text = "$pct %"
        applyTypeTag(card.findViewById(R.id.tvCardTag1), primary.subjectType)
        val tag2 = card.findViewById<TextView>(R.id.tvCardTag2)
        if (primary.subjectType.lowercase() != primary.mode.lowercase()) {
            tag2.visibility = View.VISIBLE; applyTypeTag(tag2, primary.mode)
        } else tag2.visibility = View.GONE

        // Add one timing row per slot into the timings container
        val timingsContainer = card.findViewById<LinearLayout>(R.id.llTimingsContainer)
        val dp4 = (resources.displayMetrics.density * 4).toInt()
        subjectSlots.forEach { slot ->
            val tv = TextView(this)
            tv.text = "${slot.startTime} – ${slot.endTime}"
            tv.textSize = 12f
            tv.setTextColor(resources.getColor(R.color.text_primary, null))
            tv.setTypeface(null, Typeface.BOLD)
            tv.gravity = android.view.Gravity.END
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp4
            tv.layoutParams = lp
            timingsContainer.addView(tv)
        }

        card.setOnClickListener {
            val intent = Intent(this, SubjectDetailActivity::class.java)
            intent.putExtra("subject_id", primary.subjectId)
            intent.putExtra("subject_name", primary.subjectName)
            startActivity(intent)
        }
        binding.cardsContainer.addView(card, 0)
        card.alpha = 0f; card.translationY = resources.displayMetrics.density * 40
        card.animate().alpha(1f).translationY(0f).setDuration(450)
            .setInterpolator(android.view.animation.DecelerateInterpolator(1.4f)).start()
    }

    private fun applyTypeTag(tv: TextView, type: String) {
        when (type.lowercase()) {
            "theory" -> { tv.text = "Theory"; tv.setTextColor(0xFF4A7FD4.toInt()); tv.background = ContextCompat.getDrawable(this, R.drawable.bg_tag_theory) }
            "practical" -> { tv.text = "Practical"; tv.setTextColor(ContextCompat.getColor(this, R.color.primary_green)); tv.background = ContextCompat.getDrawable(this, R.drawable.bg_tag_practical) }
            "mixed" -> { tv.text = "Mixed"; tv.setTextColor(ContextCompat.getColor(this, R.color.icon_orange)); tv.background = ContextCompat.getDrawable(this, R.drawable.bg_tag_mixed) }
        }
    }

    private fun setActiveDay(activeTab: TextView, dayName: String) {
        selectedDayName = dayName
        selectedDayTab?.let {
            it.background = ContextCompat.getDrawable(this, R.drawable.bg_day_inactive)
            it.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            it.setTypeface(it.typeface, Typeface.NORMAL)
        }
        activeTab.background = ContextCompat.getDrawable(this, R.drawable.bg_day_active)
        activeTab.setTextColor(ContextCompat.getColor(this, R.color.white))
        activeTab.setTypeface(activeTab.typeface, Typeface.BOLD)
        selectedDayTab = activeTab
        loadSlotsForDay(dayName)
    }

    private fun setupBottomNav() {
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    startActivity(Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT })
                    overridePendingTransition(0, 0); true
                }
                R.id.nav_timetable -> true
                R.id.nav_subjects -> {
                    startActivity(Intent(this, SubjectsActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT })
                    overridePendingTransition(0, 0); true
                }
                R.id.nav_attendance -> {
                    startActivity(Intent(this, AttendanceActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT })
                    overridePendingTransition(0, 0); true
                }
                R.id.nav_settings -> {
                    startActivity(Intent(this, SettingsActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT })
                    overridePendingTransition(0, 0); true
                }
                else -> false
            }
        }
        binding.bottomNav.selectedItemId = R.id.nav_timetable
    }
}
