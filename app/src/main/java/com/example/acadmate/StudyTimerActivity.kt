package com.example.acadmate

import android.graphics.Typeface
import android.os.Bundle
import android.os.CountDownTimer
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.acadmate.databinding.ActivityStudyTimerBinding

class StudyTimerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityStudyTimerBinding

    // ── Data ──────────────────────────────────────────────────────────────────
    private val subjects = listOf(
        "Data Structures",
        "Database Systems",
        "Operating Systems",
        "Computer Networks"
    )
    private val durations = listOf(25, 45, 60, 90) // minutes

    private var selectedSubjectIdx  = 0
    private var selectedDurationIdx = 0

    private var totalMillis     = durations[0] * 60 * 1000L
    private var remainingMillis = totalMillis

    private enum class TimerState { IDLE, RUNNING, PAUSED }
    private var timerState = TimerState.IDLE

    private var countDownTimer: CountDownTimer? = null

    private val subjectChipViews = mutableListOf<TextView>()
    private val timeChipViews    = mutableListOf<TextView>()

    // ── Lifecycle ─────────────────────────────────────────────────────────────
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityStudyTimerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnCloseTimer.setOnClickListener { finish() }

        buildSubjectChips()
        buildTimeChips()
        refreshTimerDisplay()

        binding.btnStartPause.setOnClickListener { onStartPauseClicked() }
        binding.btnReset.setOnClickListener      { onResetClicked() }
    }

    override fun onDestroy() {
        super.onDestroy()
        countDownTimer?.cancel()
    }

    // ── Chip builders ─────────────────────────────────────────────────────────

    private fun buildSubjectChips() {
        binding.subjectChipsRow.removeAllViews()
        subjectChipViews.clear()
        subjects.forEachIndexed { index, name ->
            if (index > 0) binding.subjectChipsRow.addView(spacer(8))
            val chip = makeSubjectChip(name, index == selectedSubjectIdx)
            chip.setOnClickListener {
                if (timerState == TimerState.IDLE) {
                    selectedSubjectIdx = index
                    updateSubjectChipStates()
                    binding.tvTimerSubject.text = subjects[selectedSubjectIdx]
                }
            }
            subjectChipViews.add(chip)
            binding.subjectChipsRow.addView(chip)
        }
    }

    private fun buildTimeChips() {
        binding.timeChipsRow.removeAllViews()
        timeChipViews.clear()
        durations.forEachIndexed { index, minutes ->
            if (index > 0) binding.timeChipsRow.addView(spacer(8))
            val chip = makeTimeChip("$minutes min", index == selectedDurationIdx)
            chip.setOnClickListener {
                if (timerState == TimerState.IDLE) {
                    selectedDurationIdx = index
                    totalMillis         = durations[index] * 60 * 1000L
                    remainingMillis     = totalMillis
                    updateTimeChipStates()
                    refreshTimerDisplay()
                }
            }
            timeChipViews.add(chip)
            binding.timeChipsRow.addView(chip)
        }
    }

    /** Creates a transparent spacer View with explicit LayoutParams so it never collapses. */
    private fun spacer(widthDp: Int): View {
        val px = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, widthDp.toFloat(), resources.displayMetrics
        ).toInt()
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(px, 1)
        }
    }

    // ── Chip factories ────────────────────────────────────────────────────────

    private fun makeSubjectChip(label: String, selected: Boolean): TextView {
        val hPad = dp(14); val vPad = dp(8)
        return TextView(this).apply {
            text = "● $label"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(chipTextColor(selected, subject = true))
            setBackgroundResource(
                if (selected) R.drawable.bg_subject_chip_selected
                else R.drawable.bg_subject_chip_unselected
            )
            setPadding(hPad, vPad, hPad, vPad)
        }
    }

    private fun makeTimeChip(label: String, selected: Boolean): TextView {
        val hPad = dp(16); val vPad = dp(8)
        return TextView(this).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(chipTextColor(selected, subject = false))
            setBackgroundResource(
                if (selected) R.drawable.bg_time_chip_selected
                else R.drawable.bg_time_chip_unselected
            )
            setPadding(hPad, vPad, hPad, vPad)
        }
    }

    private fun chipTextColor(selected: Boolean, subject: Boolean): Int {
        return if (selected) ContextCompat.getColor(this, android.R.color.white)
        else ContextCompat.getColor(this, R.color.text_secondary)
    }

    // ── State update helpers ──────────────────────────────────────────────────

    private fun updateSubjectChipStates() {
        subjectChipViews.forEachIndexed { index, chip ->
            val sel = index == selectedSubjectIdx
            chip.setTypeface(null, if (sel) Typeface.BOLD else Typeface.NORMAL)
            chip.setTextColor(chipTextColor(sel, subject = true))
            chip.setBackgroundResource(
                if (sel) R.drawable.bg_subject_chip_selected else R.drawable.bg_subject_chip_unselected
            )
        }
    }

    private fun updateTimeChipStates() {
        timeChipViews.forEachIndexed { index, chip ->
            val sel = index == selectedDurationIdx
            chip.setTypeface(null, if (sel) Typeface.BOLD else Typeface.NORMAL)
            chip.setTextColor(chipTextColor(sel, subject = false))
            chip.setBackgroundResource(
                if (sel) R.drawable.bg_time_chip_selected else R.drawable.bg_time_chip_unselected
            )
        }
    }

    // ── Timer display ─────────────────────────────────────────────────────────

    private fun refreshTimerDisplay() {
        val totalSec = remainingMillis / 1000
        binding.tvTimerDisplay.text = String.format("%02d:%02d", totalSec / 60, totalSec % 60)
        binding.tvTimerSubject.text = subjects[selectedSubjectIdx]
        val pct = if (totalMillis > 0)
            ((remainingMillis.toFloat() / totalMillis.toFloat()) * 100).toInt().coerceIn(0, 100)
        else 0
        binding.timerProgress.progress = pct
    }

    // ── Button handlers ───────────────────────────────────────────────────────

    private fun onStartPauseClicked() {
        when (timerState) {
            TimerState.IDLE, TimerState.PAUSED -> startTimer()
            TimerState.RUNNING                 -> pauseTimer()
        }
    }

    private fun startTimer() {
        timerState = TimerState.RUNNING
        setButtonPause()
        countDownTimer = object : CountDownTimer(remainingMillis, 1000L) {
            override fun onTick(ms: Long) {
                remainingMillis = ms
                refreshTimerDisplay()
            }
            override fun onFinish() {
                remainingMillis = 0
                refreshTimerDisplay()
                timerState = TimerState.IDLE
                setButtonStart()
            }
        }.start()
    }

    private fun pauseTimer() {
        countDownTimer?.cancel()
        timerState = TimerState.PAUSED
        setButtonStart()
    }

    private fun onResetClicked() {
        countDownTimer?.cancel()
        timerState      = TimerState.IDLE
        remainingMillis = totalMillis
        refreshTimerDisplay()
        setButtonStart()
    }

    // ── Button appearance ─────────────────────────────────────────────────────

    private fun setButtonStart() {
        binding.btnStartPause.setBackgroundResource(R.drawable.bg_btn_green)
        binding.icStartPause.setImageResource(R.drawable.ic_play_arrow)
        binding.tvStartPause.text = "Start"
    }

    private fun setButtonPause() {
        binding.btnStartPause.setBackgroundResource(R.drawable.bg_btn_pause_orange)
        binding.icStartPause.setImageResource(R.drawable.ic_pause)
        binding.tvStartPause.text = "Pause"
    }

    // ── dp helper ─────────────────────────────────────────────────────────────

    private fun dp(value: Int) = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics
    ).toInt()
}
