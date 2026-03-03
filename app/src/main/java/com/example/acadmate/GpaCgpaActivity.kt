package com.example.acadmate

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.example.acadmate.databinding.ActivityGpaCgpaBinding

class GpaCgpaActivity : AppCompatActivity() {

    private lateinit var binding: ActivityGpaCgpaBinding

    // Grade label → grade points (10-point scale)
    private val gradeOptions = arrayOf("S (10)", "A+ (9)", "A (8)", "B+ (7)", "B (6)", "C (5)", "P (4)", "F (0)")
    private val gradePoints  = mapOf(
        "S (10)" to 10.0, "A+ (9)" to 9.0, "A (8)" to 8.0, "B+ (7)" to 7.0,
        "B (6)"  to 6.0,  "C (5)"  to 5.0,  "P (4)" to 4.0,  "F (0)"  to 0.0
    )

    // Holds references to each subject row view
    private val subjectRows = mutableListOf<View>()
    // Holds references to each prev-semester row view
    private val prevSemRows = mutableListOf<View>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityGpaCgpaBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.ivBack.setOnClickListener { finish() }

        // Add initial 5 subject rows
        repeat(5) { addSubjectRow() }

        binding.btnAddSubjectRow.setOnClickListener { addSubjectRow() }
        binding.btnAddSemesterCgpa.setOnClickListener { addPrevSemesterRow() }
        binding.btnCalculateSgpa.setOnClickListener { calculateSgpa() }
        binding.btnCalculateCgpa.setOnClickListener { calculateCgpa() }
    }

    // ── Subject rows ──────────────────────────────────────────────────────────

    private fun addSubjectRow() {
        val inflater = LayoutInflater.from(this)
        val row = inflater.inflate(R.layout.item_gpa_subject_row, binding.llSubjectRows, false)

        // Setup grade spinner
        val spinner = row.findViewById<Spinner>(R.id.spinnerGrade)
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, gradeOptions)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter

        // Remove row action
        row.findViewById<ImageView>(R.id.btnRemoveRow).setOnClickListener {
            binding.llSubjectRows.removeView(row)
            subjectRows.remove(row)
        }

        binding.llSubjectRows.addView(row)
        subjectRows.add(row)
    }

    // ── Calculate SGPA ────────────────────────────────────────────────────────

    private fun calculateSgpa() {
        var totalWeighted = 0.0
        var totalCredits  = 0.0

        for (row in subjectRows) {
            val credits = row.findViewById<EditText>(R.id.etGpaCredits)
                .text.toString().toDoubleOrNull() ?: continue
            val gradeLabel = row.findViewById<Spinner>(R.id.spinnerGrade).selectedItem as String
            val pts = gradePoints[gradeLabel] ?: continue
            if (credits <= 0) continue
            totalWeighted += credits * pts
            totalCredits  += credits
        }

        if (totalCredits == 0.0) {
            Toast.makeText(this, "Enter credits for at least one subject", Toast.LENGTH_SHORT).show()
            return
        }

        val sgpa = totalWeighted / totalCredits
        binding.tvSgpaResult.text  = "%.2f".format(sgpa)
        binding.tvSgpaCredits.text = "${totalCredits.toInt()} credits"
        binding.cardSgpaResult.visibility = View.VISIBLE
    }

    // ── Previous semester row ─────────────────────────────────────────────────

    private fun addPrevSemesterRow() {
        val container = binding.llPrevSemesters
        val rowLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.bottomMargin = 8.dpToPx() }
        }

        val etSgpa = EditText(this).apply {
            hint = "SGPA"
            textSize = 13f
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            layoutParams = LinearLayout.LayoutParams(0, 40.dpToPx(), 1f)
            setBackgroundResource(R.drawable.bg_field_underline)
            setPadding(6.dpToPx(), 4.dpToPx(), 6.dpToPx(), 4.dpToPx())
        }

        val etCr = EditText(this).apply {
            hint = "Credits"
            textSize = 13f
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            layoutParams = LinearLayout.LayoutParams(0, 40.dpToPx(), 1f).also { it.leftMargin = 8.dpToPx() }
            setBackgroundResource(R.drawable.bg_field_underline)
            setPadding(6.dpToPx(), 4.dpToPx(), 6.dpToPx(), 4.dpToPx())
        }

        val btnRemove = ImageView(this).apply {
            setImageResource(R.drawable.ic_close)
            setColorFilter(resources.getColor(R.color.red_500, null))
            layoutParams = LinearLayout.LayoutParams(28.dpToPx(), 28.dpToPx()).also { it.leftMargin = 6.dpToPx() }
            isClickable = true
            isFocusable = true
        }

        rowLayout.addView(etSgpa)
        rowLayout.addView(etCr)
        rowLayout.addView(btnRemove)
        container.addView(rowLayout)
        prevSemRows.add(rowLayout)

        btnRemove.setOnClickListener {
            container.removeView(rowLayout)
            prevSemRows.remove(rowLayout)
        }

        // Store etSgpa and etCr as tags for retrieval
        rowLayout.tag = Pair(etSgpa, etCr)
    }

    // ── Calculate CGPA ────────────────────────────────────────────────────────

    private fun calculateCgpa() {
        var totalWeighted = 0.0
        var totalCredits  = 0.0
        var semCount      = 0

        // Include current semester if SGPA result is visible
        val sgpaText = binding.tvSgpaResult.text.toString()
        val crText   = binding.tvSgpaCredits.text.toString().split(" ").firstOrNull()
        if (binding.cardSgpaResult.visibility == View.VISIBLE) {
            val sgpa = sgpaText.toDoubleOrNull() ?: 0.0
            val cr   = crText?.toDoubleOrNull() ?: 0.0
            if (cr > 0) { totalWeighted += sgpa * cr; totalCredits += cr; semCount++ }
        }

        // Previous semesters
        for (row in prevSemRows) {
            val (etSgpa, etCr) = row.tag as? Pair<*, *> ?: continue
            val sgpa = (etSgpa as? EditText)?.text.toString().toDoubleOrNull() ?: continue
            val cr   = (etCr   as? EditText)?.text.toString().toDoubleOrNull() ?: continue
            if (cr <= 0) continue
            totalWeighted += sgpa * cr
            totalCredits  += cr
            semCount++
        }

        if (totalCredits == 0.0) {
            Toast.makeText(this, "No data to calculate CGPA", Toast.LENGTH_SHORT).show()
            return
        }

        val cgpa = totalWeighted / totalCredits
        binding.tvCgpaResult.text    = "%.2f".format(cgpa)
        binding.tvCgpaSemesters.text = "$semCount semester${if (semCount != 1) "s" else ""} · ${totalCredits.toInt()} total credits"
        binding.cardCgpaResult.visibility = View.VISIBLE
    }

    private fun Int.dpToPx(): Int =
        (this * resources.displayMetrics.density).toInt()
}
