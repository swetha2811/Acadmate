package com.example.acadmate

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.acadmate.databinding.ActivityTodayClassesBinding
import com.example.acadmate.network.DashboardClass
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.Calendar

class TodayClassesActivity : AppCompatActivity() {

    private lateinit var binding: ActivityTodayClassesBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTodayClassesBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnBackTodayClasses.setOnClickListener { finish() }

        val json = intent.getStringExtra("today_classes")
        if (json.isNullOrBlank()) {
            binding.tvNoClassesToday.visibility = View.VISIBLE
            return
        }

        val type = object : TypeToken<List<DashboardClass>>() {}.type
        val classes: List<DashboardClass> = Gson().fromJson(json, type)
        val sorted = classes.sortedBy { it.startTime }

        if (sorted.isEmpty()) {
            binding.tvNoClassesToday.visibility = View.VISIBLE
            return
        }

        val inflater = LayoutInflater.from(this)
        for (cls in sorted) {
            val card = inflater.inflate(R.layout.item_today_class_card,
                binding.llTodayClassesContainer, false)

            // Stretch card to full width
            card.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * resources.displayMetrics.density).toInt() }

            card.findViewById<TextView>(R.id.tvClassSubjectName).text = cls.subjectName
            card.findViewById<TextView>(R.id.tvClassTime).text        = "${cls.startTime} \u2013 ${cls.endTime}"

            // Compute class state from device-local time (server runs UTC, device may be IST)
            val classState = computeClassState(cls.startTime, cls.endTime)
            val (accentColor, stateLabel) = when (classState) {
                "ongoing"   -> Pair(0xFFF5A623.toInt(), "\u23f3 In Progress")
                "completed" -> Pair(0xFF1DBBA0.toInt(),
                    if (cls.markedStatus != null)
                        "\u2713 ${cls.markedStatus!!.replaceFirstChar { it.uppercase() }}"
                    else "Tap to mark attendance")
                else        -> Pair(0xFF9CA3AF.toInt(), "Upcoming")
            }
            card.findViewById<View>(R.id.classCardAccent).setBackgroundColor(accentColor)

            val tvRoom = card.findViewById<TextView>(R.id.tvClassRoom)
            tvRoom.text = cls.room.ifBlank { stateLabel }
            if (cls.room.isBlank()) {
                tvRoom.setTextColor(resources.getColor(when (classState) {
                    "ongoing"   -> R.color.icon_orange
                    "completed" -> R.color.primary_green
                    else        -> R.color.text_secondary
                }, null))
            }

            card.setOnClickListener {
                val intent = Intent(this, SubjectDetailActivity::class.java)
                intent.putExtra("subject_id", cls.subjectId)
                intent.putExtra("subject_name", cls.subjectName)
                startActivity(intent)
            }

            binding.llTodayClassesContainer.addView(card)
        }
    }

    /** Compute class lifecycle state from device-local time (avoids UTC server timezone). */
    private fun computeClassState(startTime: String, endTime: String): String {
        val cal = Calendar.getInstance()
        val now = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val start = parseMin(startTime)
        val end   = parseMin(endTime)
        return when {
            now < start -> "upcoming"
            now < end   -> "ongoing"
            else        -> "completed"
        }
    }

    private fun parseMin(t: String): Int {
        val p = t.trim().split(":")
        return (p.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (p.getOrNull(1)?.toIntOrNull() ?: 0)
    }
}
