package com.example.acadmate

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.acadmate.databinding.ActivitySubjectsBinding
import com.example.acadmate.network.AttendanceSummary
import com.example.acadmate.network.RetrofitClient
import com.example.acadmate.session.SessionManager
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

class SubjectsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySubjectsBinding
    private lateinit var session: SessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySubjectsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        session = SessionManager(this)
        setupBottomNav()
        loadSubjects()
    }

    override fun onResume() {
        super.onResume()
        binding.cardsContainer.alpha = 0f
        binding.cardsContainer.translationY = resources.displayMetrics.density * 60
        binding.cardsContainer.animate()
            .translationY(0f).alpha(1f).setDuration(600)
            .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
        binding.bottomNav.selectedItemId = R.id.nav_subjects
        loadSubjects()
    }

    private fun loadSubjects() {
        lifecycleScope.launch {
            try {
                val semId = session.getCurrentSemesterId().coerceAtLeast(0)
                val resp = RetrofitClient.api.getAttendanceSummary(semId, deviceTime())
                if (resp.success && resp.data != null) {
                    populateSubjects(resp.data)
                } else {
                    showEmpty()
                }
            } catch (e: Exception) {
                Toast.makeText(this@SubjectsActivity, "Failed to load subjects", Toast.LENGTH_SHORT).show()
                showEmpty()
            }
        }
    }

    private fun populateSubjects(subjects: List<AttendanceSummary>) {
        binding.cardsContainer.removeAllViews()
        if (subjects.isEmpty()) {
            showEmpty()
            return
        }
        val inflater = LayoutInflater.from(this)
        for (sub in subjects) {
            val card = inflater.inflate(R.layout.item_subject_card, binding.cardsContainer, false)
            card.findViewById<TextView>(R.id.tvSubjectName).text = sub.subjectName
            card.findViewById<TextView>(R.id.tvSubjectCode).text = sub.subjectCode.ifBlank { "–" }
            val pct = sub.attendancePercent.toInt()
            val tvPct = card.findViewById<TextView>(R.id.tvSubjectAttPct)
            tvPct.text = "$pct%"
            tvPct.setTextColor(resources.getColor(
                if (pct >= 75) R.color.primary_green else R.color.red_500, null))
            card.findViewById<ProgressBar>(R.id.subjectAttBar).progress = pct
            card.findViewById<TextView>(R.id.tvSubjectAttCount).text =
                "${sub.totalPresent}/${sub.totalClasses} classes"
            card.setOnClickListener {
                val intent = Intent(this, SubjectDetailActivity::class.java)
                intent.putExtra("subject_id", sub.subjectId)
                intent.putExtra("subject_name", sub.subjectName)
                startActivity(intent)
            }
            binding.cardsContainer.addView(card)
        }
    }

    private fun showEmpty() {
        binding.cardsContainer.removeAllViews()
        val tv = TextView(this)
        tv.text = "No subjects yet.\nGo to Timetable to add subjects."
        tv.textSize = 14f
        tv.setPadding(0, 48, 0, 0)
        tv.gravity = android.view.Gravity.CENTER
        tv.setTextColor(resources.getColor(R.color.text_secondary, null))
        binding.cardsContainer.addView(tv)
    }

    private fun setupBottomNav() {
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    startActivity(Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT })
                    overridePendingTransition(0, 0); true
                }
                R.id.nav_timetable -> {
                    startActivity(Intent(this, TimetableActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT })
                    overridePendingTransition(0, 0); true
                }
                R.id.nav_subjects -> true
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
        binding.bottomNav.selectedItemId = R.id.nav_subjects
    }

    private fun deviceTime(): String {
        val c = Calendar.getInstance()
        return String.format(Locale.getDefault(), "%02d:%02d",
            c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
    }
}
