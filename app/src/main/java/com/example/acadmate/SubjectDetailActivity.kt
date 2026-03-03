package com.example.acadmate

import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.acadmate.databinding.ActivitySubjectDetailBinding
import com.example.acadmate.network.*
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.datepicker.MaterialDatePicker
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class SubjectDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySubjectDetailBinding
    private var subjectId: Int = -1
    private var subjectName: String = ""

    private var selectedPriority = "High"
    private var selectedExamType = "Mid"
    private var selectedNoteTag  = "Unit"
    private var pendingFileUri: Uri? = null
    private var pendingAssignFileUri: Uri? = null
    private var pendingPracticalFileUri: Uri? = null

    private val filePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            pendingFileUri = result.data?.data
            onFilePicked(pendingFileUri)
        }
    }
    private var onFilePicked: (Uri?) -> Unit = {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySubjectDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        subjectId   = intent.getIntExtra("subject_id", -1)
        subjectName = intent.getStringExtra("subject_name") ?: "Subject"
        binding.tvSubjectDetailName.text = subjectName

        binding.ivBack.setOnClickListener { finish() }
        setActiveTab(Tab.OVERVIEW)
        binding.tabOverview.setOnClickListener    { setActiveTab(Tab.OVERVIEW) }
        binding.tabAssignments.setOnClickListener { setActiveTab(Tab.ASSIGNMENTS) }
        binding.tabPracticals.setOnClickListener  { setActiveTab(Tab.PRACTICALS) }
        binding.tabExams.setOnClickListener       { setActiveTab(Tab.EXAMS) }
        binding.tabNotes.setOnClickListener       { setActiveTab(Tab.NOTES) }
        binding.fab.setOnClickListener { showAddOptionsSheet() }

        loadHeaderStats()
    }

    private fun loadHeaderStats() {
        lifecycleScope.launch {
            try {
                val sumResp = RetrofitClient.api.getAttendanceSummary(deviceTime = deviceTime())
                val summary = sumResp.data?.find { it.subjectId == subjectId }
                if (summary != null) {
                    binding.tvHeaderAttPct.text = "${summary.attendancePercent.toInt()} %"
                }
                val aResp = RetrofitClient.api.listAssignments(subjectId)
                val pending = aResp.data?.count { it.isDone == 0 } ?: 0
                binding.tvHeaderPending.text = pending.toString()

                val eResp = RetrofitClient.api.listExams(subjectId)
                binding.tvHeaderExams.text = (eResp.data?.size ?: 0).toString()
            } catch (_: Exception) {}
        }
    }

    private enum class Tab { OVERVIEW, ASSIGNMENTS, PRACTICALS, EXAMS, NOTES }

    private fun setActiveTab(tab: Tab) {
        listOf(
            binding.tvTabOverview    to binding.indicatorOverview,
            binding.tvTabAssignments to binding.indicatorAssignments,
            binding.tvTabPracticals  to binding.indicatorPracticals,
            binding.tvTabExams       to binding.indicatorExams,
            binding.tvTabNotes       to binding.indicatorNotes
        ).forEach { (tv, ind) -> deactivateTab(tv, ind) }

        binding.contentOverview.visibility    = View.GONE
        binding.contentAssignments.visibility = View.GONE
        binding.contentPracticals.visibility  = View.GONE
        binding.contentExams.visibility       = View.GONE
        binding.contentNotes.visibility       = View.GONE

        when (tab) {
            Tab.OVERVIEW     -> { activateTab(binding.tvTabOverview,    binding.indicatorOverview);    binding.contentOverview.visibility    = View.VISIBLE; loadOverview() }
            Tab.ASSIGNMENTS  -> { activateTab(binding.tvTabAssignments, binding.indicatorAssignments); binding.contentAssignments.visibility = View.VISIBLE; loadAssignments() }
            Tab.PRACTICALS   -> { activateTab(binding.tvTabPracticals,  binding.indicatorPracticals);  binding.contentPracticals.visibility  = View.VISIBLE; loadPracticals() }
            Tab.EXAMS        -> { activateTab(binding.tvTabExams,       binding.indicatorExams);       binding.contentExams.visibility       = View.VISIBLE; loadExams() }
            Tab.NOTES        -> { activateTab(binding.tvTabNotes,       binding.indicatorNotes);       binding.contentNotes.visibility       = View.VISIBLE; loadNotes() }
        }
    }

    // ── Load data ─────────────────────────────────────────────────────────────

    private fun loadAssignments() {
        if (subjectId == -1) return
        lifecycleScope.launch {
            try {
                val resp = RetrofitClient.api.listAssignments(subjectId)
                binding.listAssignments.removeAllViews()
                resp.data?.forEach { a -> addAssignmentCard(a) }
            } catch (_: Exception) {}
        }
    }

    private fun loadPracticals() {
        if (subjectId == -1) return
        lifecycleScope.launch {
            try {
                val resp = RetrofitClient.api.listPracticals(subjectId)
                binding.listPracticals.removeAllViews()
                resp.data?.forEach { p -> addPracticalCard(p) }
            } catch (_: Exception) {}
        }
    }

    private fun loadExams() {
        if (subjectId == -1) return
        lifecycleScope.launch {
            try {
                val resp = RetrofitClient.api.listExams(subjectId)
                binding.listExams.removeAllViews()
                resp.data?.forEach { e -> addExamCard(e.type, e.examDate ?: "–", e.examTime ?: "–", e.location ?: "–", e.syllabus ?: "–") }
            } catch (_: Exception) {}
        }
    }

    private fun loadNotes() {
        if (subjectId == -1) return
        lifecycleScope.launch {
            try {
                val resp = RetrofitClient.api.listNotes(subjectId)
                binding.listNotes.removeAllViews()
                resp.data?.forEach { n -> addNoteCard(n) }
            } catch (_: Exception) {}
        }
    }

    // ── Options sheet ─────────────────────────────────────────────────────────

    private fun showAddOptionsSheet() {
        val sheet = BottomSheetDialog(this)
        val view  = layoutInflater.inflate(R.layout.bottom_sheet_add_options, null)
        sheet.setContentView(view)
        view.findViewById<ImageView>(R.id.btnCloseSheet).setOnClickListener { sheet.dismiss() }
        view.findViewById<LinearLayout>(R.id.btnOptAssignment).setOnClickListener { sheet.dismiss(); showNewAssignmentDialog() }
        view.findViewById<LinearLayout>(R.id.btnOptPractical).setOnClickListener  { sheet.dismiss(); showNewPracticalDialog() }
        view.findViewById<LinearLayout>(R.id.btnOptExam).setOnClickListener       { sheet.dismiss(); showNewExamDialog() }
        view.findViewById<LinearLayout>(R.id.btnOptNote).setOnClickListener       { sheet.dismiss(); showNewNoteDialog() }
        sheet.show()
    }

    // ── Assignment ────────────────────────────────────────────────────────────

    private fun showNewAssignmentDialog() {
        selectedPriority = "High"; pendingAssignFileUri = null
        val sheet = BottomSheetDialog(this)
        val view  = layoutInflater.inflate(R.layout.dialog_new_assignment, null)
        sheet.setContentView(view)

        val etTitle   = view.findViewById<EditText>(R.id.etAssignTitle)
        val etDueDate = view.findViewById<EditText>(R.id.etAssignDue)
        val etDesc    = view.findViewById<EditText>(R.id.etAssignDescription)
        val btnHigh   = view.findViewById<TextView>(R.id.btnPriorityHigh)
        val btnMedium = view.findViewById<TextView>(R.id.btnPriorityMedium)
        val btnLow    = view.findViewById<TextView>(R.id.btnPriorityLow)
        val btnSave   = view.findViewById<TextView>(R.id.btnSaveAssignment)
        val btnAttach = view.findViewById<TextView>(R.id.btnAttachAssignFile)
        val rowFile   = view.findViewById<LinearLayout>(R.id.rowAssignAttachedFile)
        val tvFileName= view.findViewById<TextView>(R.id.tvAssignAttachedFileName)

        fun refresh() = listOf(btnHigh to "High", btnMedium to "Medium", btnLow to "Low").forEach { (b, p) -> setToggleState(b, p == selectedPriority) }
        refresh()
        btnHigh.setOnClickListener   { selectedPriority = "High";   refresh() }
        btnMedium.setOnClickListener { selectedPriority = "Medium"; refresh() }
        btnLow.setOnClickListener    { selectedPriority = "Low";    refresh() }
        etDueDate.setOnClickListener { showDatePicker(etDueDate) }
        view.findViewById<ImageView>(R.id.iconCalendarAssign).setOnClickListener { showDatePicker(etDueDate) }
        view.findViewById<ImageView>(R.id.btnCloseAssign).setOnClickListener { sheet.dismiss() }

        btnAttach.setOnClickListener {
            onFilePicked = { uri ->
                if (uri != null) {
                    pendingAssignFileUri = uri
                    tvFileName.text = getFileName(uri); rowFile.visibility = View.VISIBLE
                    view.findViewById<TextView>(R.id.btnRemoveAssignFile).setOnClickListener {
                        pendingAssignFileUri = null; rowFile.visibility = View.GONE
                    }
                }
            }
            filePicker.launch(Intent(Intent.ACTION_GET_CONTENT).apply { type = "*/*" })
        }

        btnSave.setOnClickListener {
            val title = etTitle.text.toString().trim()
            if (title.isEmpty()) { etTitle.error = "Enter title"; return@setOnClickListener }
            val due  = convertDisplayDateToIso(etDueDate.text.toString().trim())
            val desc = etDesc.text.toString().trim().ifBlank { null }
            btnSave.isEnabled = false; btnSave.text = "Saving…"
            lifecycleScope.launch {
                try {
                    var filePath: String? = null
                    if (pendingAssignFileUri != null) {
                        filePath = uploadAssignmentFile(pendingAssignFileUri!!)
                    }
                    val resp = RetrofitClient.api.createAssignment(
                        CreateAssignmentRequest(subjectId = subjectId, title = title, dueDate = due.ifBlank { null }, priority = selectedPriority, description = desc, filePath = filePath)
                    )
                    if (resp.success) {
                        val a = Assignment(id = resp.data?.id ?: 0, subjectId = subjectId, title = title, dueDate = due.ifBlank { null }, priority = selectedPriority, isDone = 0, description = desc, filePath = filePath)
                        addAssignmentCard(a)
                        setActiveTab(Tab.ASSIGNMENTS); sheet.dismiss(); loadHeaderStats()
                    } else { Toast.makeText(this@SubjectDetailActivity, resp.message, Toast.LENGTH_SHORT).show(); btnSave.isEnabled = true; btnSave.text = "Save" }
                } catch (e: Exception) { Toast.makeText(this@SubjectDetailActivity, e.localizedMessage, Toast.LENGTH_SHORT).show(); btnSave.isEnabled = true; btnSave.text = "Save" }
            }
        }
        sheet.show()
    }

    private fun addAssignmentCard(a: Assignment, parent: LinearLayout = binding.listAssignments) {
        val card = layoutInflater.inflate(R.layout.item_assignment_card, parent, false)
        card.tag = a.id
        card.findViewById<TextView>(R.id.tvCardTitle).text = a.title
        card.findViewById<TextView>(R.id.tvCardDate).text  = "Due  ${a.dueDate ?: "\u2013"}"
        val tvPri = card.findViewById<TextView>(R.id.tvCardPriority)
        tvPri.text = a.priority
        when (a.priority) {
            "High"   -> { tvPri.setTextColor(Color.parseColor("#DC2626")); tvPri.setBackgroundResource(R.drawable.bg_priority_high) }
            "Medium" -> { tvPri.setTextColor(Color.parseColor("#059669")); tvPri.setBackgroundResource(R.drawable.bg_priority_medium) }
            else     -> { tvPri.setTextColor(Color.parseColor("#6B7280")); tvPri.setBackgroundResource(R.drawable.bg_priority_low) }
        }
        if (a.isDone == 1) card.alpha = 0.5f
        card.layoutParams = marginTop(12)
        card.setOnClickListener { showAssignmentDetailSheet(a) }
        parent.addView(card)
    }

    // ── Practical ─────────────────────────────────────────────────────────────

    private fun showNewPracticalDialog() {
        val sheet = BottomSheetDialog(this); pendingPracticalFileUri = null
        val view  = layoutInflater.inflate(R.layout.dialog_new_practical, null)
        sheet.setContentView(view)

        val etTitle   = view.findViewById<EditText>(R.id.etPracticalTitle)
        val etLabNum  = view.findViewById<EditText>(R.id.etLabNumber)
        val etDesc    = view.findViewById<EditText>(R.id.etDescription)
        val etSubDate = view.findViewById<EditText>(R.id.etSubmissionDate)
        val etRefLink = view.findViewById<EditText>(R.id.etReferenceLink)
        val btnSave   = view.findViewById<TextView>(R.id.btnSavePractical)
        val btnAttach = view.findViewById<TextView>(R.id.btnAttachPracticalFile)
        val rowFile   = view.findViewById<LinearLayout>(R.id.rowPracticalAttachedFile)
        val tvFileName= view.findViewById<TextView>(R.id.tvPracticalAttachedFileName)

        etSubDate.setOnClickListener { showDatePicker(etSubDate) }
        view.findViewById<ImageView>(R.id.iconCalendarPractical).setOnClickListener { showDatePicker(etSubDate) }
        view.findViewById<ImageView>(R.id.btnClosePractical).setOnClickListener { sheet.dismiss() }

        btnAttach.setOnClickListener {
            onFilePicked = { uri ->
                if (uri != null) {
                    pendingPracticalFileUri = uri
                    tvFileName.text = getFileName(uri); rowFile.visibility = View.VISIBLE
                    view.findViewById<TextView>(R.id.btnRemovePracticalFile).setOnClickListener {
                        pendingPracticalFileUri = null; rowFile.visibility = View.GONE
                    }
                }
            }
            filePicker.launch(Intent(Intent.ACTION_GET_CONTENT).apply { type = "*/*" })
        }

        btnSave.setOnClickListener {
            val title = etTitle.text.toString().trim()
            if (title.isEmpty()) { etTitle.error = "Enter title"; return@setOnClickListener }
            val labNum  = etLabNum.text.toString().trim()
            val desc    = etDesc.text.toString().trim()
            val sub     = convertDisplayDateToIso(etSubDate.text.toString().trim())
            val refLink = etRefLink.text.toString().trim().ifBlank { null }
            btnSave.isEnabled = false; btnSave.text = "Saving…"
            lifecycleScope.launch {
                try {
                    var filePath: String? = null
                    if (pendingPracticalFileUri != null) {
                        filePath = uploadPracticalFile(pendingPracticalFileUri!!)
                    }
                    val resp = RetrofitClient.api.createPractical(
                        CreatePracticalRequest(subjectId = subjectId, title = title, labNumber = labNum, description = desc, submissionDate = sub.ifBlank { null }, filePath = filePath, referenceLink = refLink)
                    )
                    if (resp.success) {
                        val p = Practical(id = resp.data?.id ?: 0, subjectId = subjectId, title = title, labNumber = labNum, description = desc, submissionDate = sub.ifBlank { null }, isDone = 0, filePath = filePath, referenceLink = refLink)
                        addPracticalCard(p)
                        setActiveTab(Tab.PRACTICALS); sheet.dismiss()
                    } else { Toast.makeText(this@SubjectDetailActivity, resp.message, Toast.LENGTH_SHORT).show(); btnSave.isEnabled = true; btnSave.text = "Save" }
                } catch (e: Exception) { Toast.makeText(this@SubjectDetailActivity, e.localizedMessage, Toast.LENGTH_SHORT).show(); btnSave.isEnabled = true; btnSave.text = "Save" }
            }
        }
        sheet.show()
    }

    private fun addPracticalCard(p: Practical, parent: LinearLayout = binding.listPracticals) {
        val card = layoutInflater.inflate(R.layout.item_practical_card, parent, false)
        card.findViewById<TextView>(R.id.tvPracticalTitle).text = p.title
        card.findViewById<TextView>(R.id.tvLabNumber).text      = p.labNumber ?: "\u2013"
        val tvDesc = card.findViewById<TextView>(R.id.tvDescription)
        val desc = p.description ?: ""
        tvDesc.visibility = if (desc.isEmpty()) View.GONE else View.VISIBLE
        tvDesc.text = desc
        card.findViewById<TextView>(R.id.tvSubmitBy).text = "Submit by: ${p.submissionDate ?: "\u2013"}"
        card.layoutParams = marginTop(12)
        card.setOnClickListener { showPracticalDetailSheet(p) }
        parent.addView(card)
    }

    // ── Exam ──────────────────────────────────────────────────────────────────

    private fun showNewExamDialog() {
        selectedExamType = "Mid"
        val sheet = BottomSheetDialog(this)
        val view  = layoutInflater.inflate(R.layout.dialog_new_exam, null)
        sheet.setContentView(view)

        val btnMid     = view.findViewById<TextView>(R.id.btnTypeMid)
        val btnFinal   = view.findViewById<TextView>(R.id.btnTypeFinal)
        val btnQuiz    = view.findViewById<TextView>(R.id.btnTypeQuiz)
        val etDate     = view.findViewById<EditText>(R.id.etExamDate)
        val etTime     = view.findViewById<EditText>(R.id.etExamTime)
        val etLocation = view.findViewById<EditText>(R.id.etExamLocation)
        val etSyllabus = view.findViewById<EditText>(R.id.etExamSyllabus)
        val btnSave    = view.findViewById<TextView>(R.id.btnSaveExam)

        fun refresh() = listOf(btnMid to "Mid", btnFinal to "Final", btnQuiz to "Quiz").forEach { (b, t) -> setToggleState(b, t == selectedExamType) }
        refresh()
        btnMid.setOnClickListener   { selectedExamType = "Mid";   refresh() }
        btnFinal.setOnClickListener { selectedExamType = "Final"; refresh() }
        btnQuiz.setOnClickListener  { selectedExamType = "Quiz";  refresh() }
        etDate.setOnClickListener { showDatePicker(etDate) }
        view.findViewById<ImageView>(R.id.iconCalendarExam).setOnClickListener { showDatePicker(etDate) }
        etTime.setOnClickListener { showTimePicker(etTime) }
        view.findViewById<ImageView>(R.id.iconClockExam).setOnClickListener { showTimePicker(etTime) }
        view.findViewById<ImageView>(R.id.btnCloseExam).setOnClickListener { sheet.dismiss() }

        btnSave.setOnClickListener {
            val date = convertDisplayDateToIso(etDate.text.toString().trim())
            val time = etTime.text.toString().trim()
            val loc  = etLocation.text.toString().trim()
            val syl  = etSyllabus.text.toString().trim()
            btnSave.isEnabled = false; btnSave.text = "Saving…"
            lifecycleScope.launch {
                try {
                    val resp = RetrofitClient.api.createExam(
                        CreateExamRequest(subjectId = subjectId, type = selectedExamType, examDate = date.ifBlank { null }, examTime = time.ifBlank { null }, location = loc.ifBlank { null }, syllabus = syl.ifBlank { null })
                    )
                    if (resp.success) {
                        addExamCard(selectedExamType, date.ifBlank { "–" }, time.ifBlank { "–" }, loc.ifBlank { "–" }, syl.ifBlank { "–" })
                        setActiveTab(Tab.EXAMS); sheet.dismiss(); loadHeaderStats()
                    } else { Toast.makeText(this@SubjectDetailActivity, resp.message, Toast.LENGTH_SHORT).show(); btnSave.isEnabled = true; btnSave.text = "Save" }
                } catch (e: Exception) { Toast.makeText(this@SubjectDetailActivity, e.localizedMessage, Toast.LENGTH_SHORT).show(); btnSave.isEnabled = true; btnSave.text = "Save" }
            }
        }
        sheet.show()
    }

    private fun addExamCard(type: String, date: String, time: String, location: String, syllabus: String) {
        val card = layoutInflater.inflate(R.layout.item_exam_card, binding.listExams, false)
        card.findViewById<TextView>(R.id.tvExamType).text     = "$type Exam"
        card.findViewById<TextView>(R.id.tvExamLocation).text = location
        card.findViewById<TextView>(R.id.tvExamDateTime).text = "$date  $time"
        card.findViewById<TextView>(R.id.tvExamSyllabus).text = "Syllabus: $syllabus"
        card.layoutParams = marginTop(12)
        binding.listExams.addView(card)
    }

    // ── Note ──────────────────────────────────────────────────────────────────

    private fun showNewNoteDialog() {
        selectedNoteTag = "Unit"; pendingFileUri = null
        val sheet = BottomSheetDialog(this)
        val view  = layoutInflater.inflate(R.layout.dialog_new_note, null)
        sheet.setContentView(view)

        val etTitle     = view.findViewById<EditText>(R.id.etNoteTitle)
        val btnUnit     = view.findViewById<TextView>(R.id.btnTagUnit)
        val btnRevision = view.findViewById<TextView>(R.id.btnTagRevision)
        val btnFormula  = view.findViewById<TextView>(R.id.btnTagFormula)
        val etContent   = view.findViewById<EditText>(R.id.etNoteContent)
        val btnSave     = view.findViewById<TextView>(R.id.btnSaveNote)
        val btnAttach   = view.findViewById<TextView>(R.id.btnAttachFile)
        val rowFile     = view.findViewById<LinearLayout>(R.id.rowAttachedFile)
        val tvFilename  = view.findViewById<TextView>(R.id.tvAttachedFileName)

        fun refresh() = listOf(btnUnit to "Unit", btnRevision to "Revision", btnFormula to "Formula").forEach { (b, t) -> setToggleState(b, t == selectedNoteTag) }
        refresh()
        btnUnit.setOnClickListener     { selectedNoteTag = "Unit";     refresh() }
        btnRevision.setOnClickListener { selectedNoteTag = "Revision"; refresh() }
        btnFormula.setOnClickListener  { selectedNoteTag = "Formula";  refresh() }

        btnAttach.setOnClickListener {
            onFilePicked = { uri ->
                if (uri != null) {
                    val name = getFileName(uri)
                    tvFilename.text = name; rowFile.visibility = View.VISIBLE
                    view.findViewById<TextView>(R.id.btnRemoveFile).setOnClickListener {
                        pendingFileUri = null; rowFile.visibility = View.GONE
                    }
                }
            }
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply { type = "*/*" }
            filePicker.launch(intent)
        }

        view.findViewById<ImageView>(R.id.btnCloseNote).setOnClickListener { sheet.dismiss() }

        btnSave.setOnClickListener {
            val title   = etTitle.text.toString().trim()
            val content = etContent.text.toString().trim()
            if (title.isEmpty()) { etTitle.error = "Enter title"; return@setOnClickListener }
            btnSave.isEnabled = false; btnSave.text = "Saving…"

            lifecycleScope.launch {
                try {
                    var filePath: String? = null
                    if (pendingFileUri != null) {
                        filePath = uploadFileAndGetPath(pendingFileUri!!)
                    }
                    val resp = RetrofitClient.api.createNote(
                        CreateNoteRequest(subjectId = subjectId, title = title, tag = selectedNoteTag, content = content, filePath = filePath)
                    )
                    if (resp.success) {
                        val n = Note(id = resp.data?.id ?: 0, subjectId = subjectId, title = title, tag = selectedNoteTag, content = content, filePath = filePath)
                        addNoteCard(n)
                        setActiveTab(Tab.NOTES); sheet.dismiss()
                    } else { Toast.makeText(this@SubjectDetailActivity, resp.message, Toast.LENGTH_SHORT).show(); btnSave.isEnabled = true; btnSave.text = "Save Note" }
                } catch (e: Exception) { Toast.makeText(this@SubjectDetailActivity, e.localizedMessage, Toast.LENGTH_SHORT).show(); btnSave.isEnabled = true; btnSave.text = "Save Note" }
            }
        }
        sheet.show()
    }

    private suspend fun uploadFileAndGetPath(uri: Uri): String? {
        return try {
            val input = contentResolver.openInputStream(uri) ?: return null
            val file = File.createTempFile("upload_", "_${getFileName(uri)}", cacheDir)
            file.outputStream().use { input.copyTo(it) }
            val body = file.asRequestBody(contentResolver.getType(uri)?.toMediaTypeOrNull())
            val part = MultipartBody.Part.createFormData("file", file.name, body)
            val resp = RetrofitClient.api.uploadFile(part)
            file.delete()
            if (resp.success) resp.filePath else null
        } catch (_: Exception) { null }
    }

    private suspend fun uploadAssignmentFile(uri: Uri): String? {
        return try {
            val input = contentResolver.openInputStream(uri) ?: return null
            val file = File.createTempFile("assign_", "_${getFileName(uri)}", cacheDir)
            file.outputStream().use { input.copyTo(it) }
            val body = file.asRequestBody(contentResolver.getType(uri)?.toMediaTypeOrNull())
            val part = MultipartBody.Part.createFormData("file", file.name, body)
            val resp = RetrofitClient.api.uploadAssignmentFile(part)
            file.delete()
            if (resp.success) resp.filePath else null
        } catch (_: Exception) { null }
    }

    private suspend fun uploadPracticalFile(uri: Uri): String? {
        return try {
            val input = contentResolver.openInputStream(uri) ?: return null
            val file = File.createTempFile("practical_", "_${getFileName(uri)}", cacheDir)
            file.outputStream().use { input.copyTo(it) }
            val body = file.asRequestBody(contentResolver.getType(uri)?.toMediaTypeOrNull())
            val part = MultipartBody.Part.createFormData("file", file.name, body)
            val resp = RetrofitClient.api.uploadPracticalFile(part)
            file.delete()
            if (resp.success) resp.filePath else null
        } catch (_: Exception) { null }
    }

    // ── Overview ──────────────────────────────────────────────────────────────

    private fun loadOverview() {
        lifecycleScope.launch {
            try {
                val aResp = RetrofitClient.api.listAssignments(subjectId)
                val pResp = RetrofitClient.api.listPracticals(subjectId)
                val eResp = RetrofitClient.api.listExams(subjectId)
                val nResp = RetrofitClient.api.listNotes(subjectId)
                val sumResp = RetrofitClient.api.getAttendanceSummary(deviceTime = deviceTime())

                val assignments = aResp.data ?: emptyList()
                val practicals  = pResp.data ?: emptyList()
                val exams       = eResp.data ?: emptyList()
                val notes       = nResp.data ?: emptyList()
                val summary     = sumResp.data?.find { it.subjectId == subjectId }

                // Stats row
                val pct     = summary?.attendancePercent?.toInt() ?: 0
                val pending = assignments.count { it.isDone == 0 } + practicals.count { it.isDone == 0 }
                binding.tvOvAttPct.text  = "$pct%"
                binding.tvOvPending.text = pending.toString()
                binding.tvOvExams.text   = exams.size.toString()
                binding.tvOvNotes.text   = notes.size.toString()

                // Recent 3 assignments
                binding.listOvAssignments.removeAllViews()
                val recentA = assignments.take(3)
                binding.tvOvNoAssign.visibility = if (recentA.isEmpty()) View.VISIBLE else View.GONE
                recentA.forEach { a -> addAssignmentCard(a, binding.listOvAssignments) }

                // Recent 3 practicals
                binding.listOvPracticals.removeAllViews()
                val recentP = practicals.take(3)
                binding.tvOvNoPractical.visibility = if (recentP.isEmpty()) View.VISIBLE else View.GONE
                recentP.forEach { p -> addPracticalCard(p, binding.listOvPracticals) }

                // Recent 3 exams
                binding.listOvExams.removeAllViews()
                val recentE = exams.take(3)
                binding.tvOvNoExam.visibility = if (recentE.isEmpty()) View.VISIBLE else View.GONE
                recentE.forEach { e ->
                    val card = layoutInflater.inflate(R.layout.item_exam_card, binding.listOvExams, false)
                    card.findViewById<TextView>(R.id.tvExamType).text     = "${e.type} Exam"
                    card.findViewById<TextView>(R.id.tvExamLocation).text = e.location ?: "–"
                    card.findViewById<TextView>(R.id.tvExamDateTime).text = "${e.examDate ?: "–"}  ${e.examTime ?: "–"}"
                    card.findViewById<TextView>(R.id.tvExamSyllabus).text = "Syllabus: ${e.syllabus ?: "–"}"
                    card.layoutParams = marginTop(12)
                    binding.listOvExams.addView(card)
                }

                // Recent 3 notes
                binding.listOvNotes.removeAllViews()
                val recentN = notes.take(3)
                binding.tvOvNoNote.visibility = if (recentN.isEmpty()) View.VISIBLE else View.GONE
                recentN.forEach { n -> addNoteCard(n, binding.listOvNotes) }

                // Files to Check section
                val allFiles = mutableListOf<Pair<String, String>>() // title to url
                assignments.mapNotNull { a -> a.filePath?.let { a.title to it } }.forEach { allFiles.add(it) }
                practicals.mapNotNull  { p -> p.filePath?.let { p.title to it } }.forEach { allFiles.add(it) }
                notes.mapNotNull       { n -> n.filePath?.let { n.title to it } }.forEach { allFiles.add(it) }

                binding.sectionOvFiles.visibility = if (allFiles.isEmpty()) View.GONE else View.VISIBLE
                binding.listOvFiles.removeAllViews()
                allFiles.forEach { (title, url) ->
                    val row = layoutInflater.inflate(R.layout.item_file_row, binding.listOvFiles, false)
                    row.findViewById<TextView>(R.id.tvFileName).text = title
                    row.layoutParams = marginTop(4)
                    row.setOnClickListener { openUrl(toFileUrl(url)) }
                    binding.listOvFiles.addView(row)
                }
            } catch (_: Exception) {}
        }
    }

    // ── Detail Sheets ─────────────────────────────────────────────────────────

    private fun showAssignmentDetailSheet(a: Assignment) {
        val sheet = BottomSheetDialog(this)
        val view  = layoutInflater.inflate(R.layout.dialog_assignment_detail, null)
        sheet.setContentView(view)
        view.findViewById<TextView>(R.id.tvDetailAssignTitle).text       = a.title
        view.findViewById<TextView>(R.id.tvDetailAssignDue).text         = "Due: ${a.dueDate ?: "–"}"
        view.findViewById<TextView>(R.id.tvDetailAssignDescription).text = a.description ?: "No description provided."
        val tvPri = view.findViewById<TextView>(R.id.tvDetailAssignPriority)
        tvPri.text = a.priority
        tvPri.setBackgroundResource(when (a.priority) { "High" -> R.drawable.bg_priority_high; "Medium" -> R.drawable.bg_priority_medium; else -> R.drawable.bg_priority_low })
        val rowFile = view.findViewById<View>(R.id.rowDetailAssignFile)
        if (!a.filePath.isNullOrBlank()) {
            rowFile.visibility = View.VISIBLE
            view.findViewById<TextView>(R.id.tvDetailAssignFileName).text = a.filePath!!.substringAfterLast('/')
            rowFile.setOnClickListener { openUrl(toFileUrl(a.filePath)) }
        } else { rowFile.visibility = View.GONE }
        val btnDone = view.findViewById<TextView>(R.id.btnDetailAssignToggleDone)
        btnDone.text = if (a.isDone == 1) "Mark as Incomplete" else "Mark as Done"
        btnDone.setOnClickListener { sheet.dismiss() }
        view.findViewById<View>(R.id.btnCloseAssignDetail).setOnClickListener { sheet.dismiss() }
        sheet.show()
    }

    private fun showPracticalDetailSheet(p: Practical) {
        val sheet = BottomSheetDialog(this)
        val view  = layoutInflater.inflate(R.layout.dialog_practical_detail, null)
        sheet.setContentView(view)
        view.findViewById<TextView>(R.id.tvDetailPracticalTitle).text       = p.title
        view.findViewById<TextView>(R.id.tvDetailPracticalLabNum).text      = "Lab ${p.labNumber}"
        view.findViewById<TextView>(R.id.tvDetailPracticalDescription).text = p.description ?: "No description provided."
        view.findViewById<TextView>(R.id.tvDetailPracticalSubmission).text  = "Submission: ${p.submissionDate ?: "–"}"
        val rowLink = view.findViewById<View>(R.id.rowDetailPracticalLink)
        if (!p.referenceLink.isNullOrBlank()) {
            rowLink.visibility = View.VISIBLE
            view.findViewById<TextView>(R.id.tvDetailPracticalLink).text = p.referenceLink
            rowLink.setOnClickListener { openUrl(p.referenceLink) }
        } else { rowLink.visibility = View.GONE }
        val rowFile = view.findViewById<View>(R.id.rowDetailPracticalFile)
        if (!p.filePath.isNullOrBlank()) {
            rowFile.visibility = View.VISIBLE
            view.findViewById<TextView>(R.id.tvDetailPracticalFileName).text = p.filePath!!.substringAfterLast('/')
            rowFile.setOnClickListener { openUrl(toFileUrl(p.filePath)) }
        } else { rowFile.visibility = View.GONE }
        val btnDone = view.findViewById<TextView>(R.id.btnDetailPracticalToggleDone)
        btnDone.text = if (p.isDone == 1) "Mark as Incomplete" else "Mark as Done"
        btnDone.setOnClickListener { sheet.dismiss() }
        view.findViewById<View>(R.id.btnClosePracticalDetail).setOnClickListener { sheet.dismiss() }
        sheet.show()
    }

    private fun showNoteDetailSheet(n: Note) {
        val sheet = BottomSheetDialog(this)
        val view  = layoutInflater.inflate(R.layout.dialog_note_detail, null)
        sheet.setContentView(view)
        view.findViewById<TextView>(R.id.tvDetailNoteTitle).text   = n.title
        view.findViewById<TextView>(R.id.tvDetailNoteTopic).text   = n.tag
        view.findViewById<TextView>(R.id.tvDetailNoteContent).text = n.content ?: ""
        view.findViewById<TextView>(R.id.tvDetailNoteDate).text    = n.createdAt ?: ""
        val rowFile = view.findViewById<View>(R.id.rowDetailNoteFile)
        if (!n.filePath.isNullOrBlank()) {
            rowFile.visibility = View.VISIBLE
            view.findViewById<TextView>(R.id.tvDetailNoteFileName).text = n.filePath!!.substringAfterLast('/')
            rowFile.setOnClickListener { openUrl(toFileUrl(n.filePath)) }
        } else {
            rowFile.visibility = View.GONE
        }
        view.findViewById<View>(R.id.btnCloseNoteDetail).setOnClickListener { sheet.dismiss() }
        sheet.show()
    }

    // ── Utilities ─────────────────────────────────────────────────────────────

    private fun addNoteCard(n: Note, parent: LinearLayout = binding.listNotes) {
        val card = layoutInflater.inflate(R.layout.item_note_card, parent, false)
        card.findViewById<TextView>(R.id.tvNoteTitle).text   = n.title
        card.findViewById<TextView>(R.id.tvNoteTag).text     = n.tag.uppercase()
        card.findViewById<TextView>(R.id.tvNotePreview).text = n.content ?: ""
        card.findViewById<TextView>(R.id.tvNoteDate).text    = n.createdAt ?: SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        // Show attachment indicator if note has a file
        val ivAttach = card.findViewById<android.widget.ImageView?>(R.id.ivNoteAttachment)
        val tvAttachLabel = card.findViewById<TextView?>(R.id.tvNoteAttachLabel)
        val hasFile = !n.filePath.isNullOrBlank()
        ivAttach?.visibility = if (hasFile) View.VISIBLE else View.GONE
        tvAttachLabel?.visibility = if (hasFile) View.VISIBLE else View.GONE
        card.layoutParams = marginTop(12)
        card.setOnClickListener { showNoteDetailSheet(n) }
        parent.addView(card)
    }

    private fun convertDisplayDateToIso(date: String): String {
        if (date.isBlank()) return ""
        return try {
            val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
            val out = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            out.format(sdf.parse(date)!!)
        } catch (_: Exception) { date }
    }

    private fun getFileName(uri: Uri): String {
        var name = "file"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) name = cursor.getString(idx)
            }
        }
        return name
    }

    private fun showDatePicker(target: EditText) {
        val picker = MaterialDatePicker.Builder.datePicker().setTitleText("Select Date").build()
        picker.addOnPositiveButtonClickListener { ms ->
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
            cal.timeInMillis = ms
            target.setText(String.format("%02d-%02d-%04d", cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.YEAR)))
        }
        picker.show(supportFragmentManager, "date_picker")
    }

    private fun showTimePicker(target: EditText) {
        val cal = Calendar.getInstance()
        TimePickerDialog(this, { _, hour, minute -> target.setText(String.format("%02d:%02d", hour, minute)) },
            cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
    }

    private fun activateTab(label: TextView, indicator: View) {
        label.setTextColor(ContextCompat.getColor(this, R.color.primary_green))
        label.setTypeface(label.typeface, Typeface.BOLD)
        indicator.visibility = View.VISIBLE
    }

    private fun deactivateTab(label: TextView, indicator: View) {
        label.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
        label.setTypeface(Typeface.create(label.typeface, Typeface.NORMAL), Typeface.NORMAL)
        indicator.visibility = View.GONE
    }

    private fun setToggleState(btn: TextView, selected: Boolean) {
        if (selected) {
            btn.setBackgroundResource(R.drawable.bg_toggle_selected)
            btn.setTextColor(ContextCompat.getColor(this, R.color.primary_green))
        } else {
            btn.setBackgroundResource(R.drawable.bg_toggle_normal)
            btn.setTextColor(Color.parseColor("#6B7280"))
        }
    }

    private fun marginTop(dp: Int): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.topMargin = (dp * resources.displayMetrics.density).toInt()
        return lp
    }

    /** Convert a relative server path to an absolute URL. */
    private fun toFileUrl(path: String?): String? {
        if (path.isNullOrBlank()) return null
        return if (path.startsWith("http")) path
        else BuildConfig.BASE_URL.trimEnd('/') + '/' + path.trimStart('/')
    }

    /** Open a URL in the browser / appropriate app. Shows toast on failure. */
    private fun openUrl(url: String?) {
        if (url.isNullOrBlank()) { Toast.makeText(this, "No file attached", Toast.LENGTH_SHORT).show(); return }
        try { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
        catch (_: Exception) { Toast.makeText(this, "Cannot open file", Toast.LENGTH_SHORT).show() }
    }

    private fun deviceTime(): String {
        val c = Calendar.getInstance()
        return String.format("%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
    }
}
