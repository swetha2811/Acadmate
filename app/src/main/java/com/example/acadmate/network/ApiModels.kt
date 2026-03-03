package com.example.acadmate.network

import com.google.gson.annotations.SerializedName

// ─── Auth ────────────────────────────────────────────────────────────────────

data class AuthRequest(
    @SerializedName("full_name") val fullName: String = "",
    val email: String,
    val course: String = "",
    val password: String
)

data class AuthResponse(
    val success: Boolean,
    val message: String,
    val data: AuthData?
)

data class AuthData(
    @SerializedName("user_id")    val userId: Int,
    @SerializedName("full_name")  val fullName: String,
    val email: String,
    val course: String,
    @SerializedName("auth_token") val authToken: String
)

// ─── Generic wrapper ─────────────────────────────────────────────────────────

data class ApiResponse<T>(
    val success: Boolean,
    val message: String,
    val data: T?
)

// ─── Semester ────────────────────────────────────────────────────────────────

data class Semester(
    val id: Int,
    @SerializedName("user_id")    val userId: Int,
    val name: String,
    @SerializedName("start_date") val startDate: String,
    @SerializedName("end_date")   val endDate: String
)

data class CreateSemesterRequest(
    val name: String,
    @SerializedName("start_date") val startDate: String,
    @SerializedName("end_date")   val endDate: String
)

// ─── Subject ─────────────────────────────────────────────────────────────────

data class Subject(
    val id: Int,
    @SerializedName("semester_id")        val semesterId: Int,
    @SerializedName("user_id")            val userId: Int,
    val name: String,
    val code: String,
    val credits: Int,
    val type: String,
    @SerializedName("classes_per_week")   val classesPerWeek: Int,
    @SerializedName("classes_per_day")    val classesPerDay: Int = 1,
    @SerializedName("min_attendance_pct") val minAttendancePct: Int,
    @SerializedName("total_classes")      val totalClasses: Int
)

data class CreateSubjectRequest(
    @SerializedName("semester_id")        val semesterId: Int,
    val name: String,
    val code: String,
    val credits: Int,
    val type: String,
    @SerializedName("classes_per_week")   val classesPerWeek: Int,
    @SerializedName("classes_per_day")    val classesPerDay: Int = 1,
    @SerializedName("min_attendance_pct") val minAttendancePct: Int,
    @SerializedName("total_classes")      val totalClasses: Int
)

// ─── Class Slot ──────────────────────────────────────────────────────────────

data class ClassSlot(
    val id: Int,
    @SerializedName("subject_id")      val subjectId: Int,
    @SerializedName("subject_name")    val subjectName: String,
    @SerializedName("subject_code")    val subjectCode: String,
    @SerializedName("subject_type")    val subjectType: String,
    val credits: Int,
    @SerializedName("min_att")         val minAtt: Int,
    @SerializedName("total_classes")   val totalClasses: Int,
    val day: String,
    val mode: String,
    @SerializedName("start_time")      val startTime: String,
    @SerializedName("end_time")        val endTime: String,
    val room: String,
    @SerializedName("present_count")   val presentCount: Int = 0,
    @SerializedName("total_marked")    val totalMarked: Int = 0,
    @SerializedName("attendance_pct")  val attendancePct: Float = 0f
)

data class CreateClassSlotRequest(
    @SerializedName("subject_id") val subjectId: Int,
    val day: String,
    val mode: String,
    @SerializedName("start_time") val startTime: String,
    @SerializedName("end_time")   val endTime: String,
    val room: String
)

// ─── Assignment ──────────────────────────────────────────────────────────────

data class Assignment(
    val id: Int,
    @SerializedName("subject_id") val subjectId: Int,
    val title: String,
    @SerializedName("due_date")   val dueDate: String?,
    val priority: String,
    @SerializedName("is_done")    val isDone: Int = 0,
    val description: String? = null,
    @SerializedName("file_path")  val filePath: String? = null
)

data class CreateAssignmentRequest(
    @SerializedName("subject_id") val subjectId: Int,
    val title: String,
    @SerializedName("due_date")   val dueDate: String?,
    val priority: String,
    val description: String? = null,
    @SerializedName("file_path")  val filePath: String? = null
)

// ─── Practical ───────────────────────────────────────────────────────────────

data class Practical(
    val id: Int,
    @SerializedName("subject_id")       val subjectId: Int,
    val title: String,
    @SerializedName("lab_number")       val labNumber: String,
    val description: String?,
    @SerializedName("submission_date")  val submissionDate: String?,
    @SerializedName("is_done")          val isDone: Int = 0,
    @SerializedName("file_path")        val filePath: String? = null,
    @SerializedName("reference_link")   val referenceLink: String? = null
)

data class CreatePracticalRequest(
    @SerializedName("subject_id")      val subjectId: Int,
    val title: String,
    @SerializedName("lab_number")      val labNumber: String,
    val description: String,
    @SerializedName("submission_date") val submissionDate: String?,
    @SerializedName("file_path")       val filePath: String? = null,
    @SerializedName("reference_link")  val referenceLink: String? = null
)

// ─── Exam ────────────────────────────────────────────────────────────────────

data class Exam(
    val id: Int,
    @SerializedName("subject_id") val subjectId: Int,
    val type: String,
    @SerializedName("exam_date")  val examDate: String?,
    @SerializedName("exam_time")  val examTime: String?,
    val location: String?,
    val syllabus: String?
)

data class CreateExamRequest(
    @SerializedName("subject_id") val subjectId: Int,
    val type: String,
    @SerializedName("exam_date")  val examDate: String?,
    @SerializedName("exam_time")  val examTime: String?,
    val location: String?,
    val syllabus: String?
)

// ─── Note ────────────────────────────────────────────────────────────────────

data class Note(
    val id: Int,
    @SerializedName("subject_id") val subjectId: Int,
    val title: String,
    val tag: String,
    val content: String?,
    @SerializedName("file_path")  val filePath: String?,
    @SerializedName("created_at") val createdAt: String = ""
)

data class CreateNoteRequest(
    @SerializedName("subject_id") val subjectId: Int,
    val title: String,
    val tag: String,
    val content: String,
    @SerializedName("file_path")  val filePath: String?
)

data class FileUploadResponse(
    val success: Boolean,
    val message: String,
    @SerializedName("file_path") val filePath: String?
)

// ─── Attendance ──────────────────────────────────────────────────────────────

data class AttendanceMarkRequest(
    @SerializedName("subject_id")    val subjectId: Int,
    @SerializedName("class_slot_id") val classSlotId: Int,
    val date: String,
    val status: String,
    @SerializedName("device_time")   val deviceTime: String = ""
)

data class AttendanceSummary(
    @SerializedName("subject_id")         val subjectId: Int,
    @SerializedName("subject_name")       val subjectName: String,
    @SerializedName("subject_code")       val subjectCode: String = "",
    @SerializedName("min_attendance_pct") val minAttendancePct: Int = 75,
    @SerializedName("present_count")      val totalPresent: Int,
    @SerializedName("total_classes")      val totalClasses: Int,
    @SerializedName("total_marked")       val totalMarked: Int = 0,
    @SerializedName("total_missed")       val totalMissed: Int = 0,
    @SerializedName("expected_classes")   val expectedClasses: Int = 0,
    @SerializedName("attendance_pct")     val attendancePercent: Float
)

data class AttendanceMarkResponse(
    @SerializedName("subject_id")       val subjectId: Int,
    val date: String,
    val status: String,
    @SerializedName("present_count")    val presentCount: Int = 0,
    @SerializedName("total_marked")     val totalMarked: Int = 0,
    @SerializedName("total_missed")     val totalMissed: Int = 0,
    @SerializedName("expected_classes") val expectedClasses: Int = 0,
    @SerializedName("attendance_pct")   val attendancePct: Float = 0f
)

// ─── Dashboard ───────────────────────────────────────────────────────────────

data class DashboardClass(
    @SerializedName("slot_id")           val slotId: Int,
    @SerializedName("subject_id")        val subjectId: Int,
    @SerializedName("subject_name")      val subjectName: String,
    @SerializedName("subject_code")      val subjectCode: String = "",
    @SerializedName("start_time")        val startTime: String,
    @SerializedName("end_time")          val endTime: String,
    val room: String = "",
    val day: String = "",
    @SerializedName("classes_per_day")   val classesPerDay: Int = 1,
    @SerializedName("marked_status")     val markedStatus: String? = null,
    // "upcoming" | "ongoing" | "completed" — computed server-side based on current time
    @SerializedName("class_state")       val classState: String = "upcoming",
    @SerializedName("attendance_pct")    val attendancePct: Float = 0f,
    @SerializedName("present_count")     val presentCount: Int = 0,
    @SerializedName("total_marked")      val totalMarked: Int = 0,
    @SerializedName("expected_classes")  val expectedClasses: Int = 0
)

data class DeadlineItem(
    val id: Int,
    val type: String,
    val title: String,
    @SerializedName("due_date")      val dueDate: String,
    val priority: String = "Medium",
    @SerializedName("subject_name")  val subjectName: String,
    @SerializedName("subject_id")    val subjectId: Int,
    @SerializedName("is_tomorrow")   val isTomorrow: Int = 0
)

data class AttendanceAlert(
    @SerializedName("subject_id")         val subjectId: Int,
    @SerializedName("subject_name")       val subjectName: String,
    @SerializedName("attendance_pct")     val attendancePercent: Float,
    @SerializedName("classes_needed")     val required: Int = 0
)

data class DashboardSummary(
    @SerializedName("today_classes")       val todayClasses: List<DashboardClass>,
    @SerializedName("upcoming_deadlines")  val upcomingDeadlines: List<DeadlineItem>,
    @SerializedName("attendance_alerts")   val attendanceAlerts: List<AttendanceAlert>,
    val subjects: List<AttendanceSummary> = emptyList()
)

// ─── User Profile ──────────────────────────────────────────────────────────────

data class UserProfile(
    val id: Int,
    @SerializedName("full_name") val fullName: String,
    val email: String,
    val course: String
)

data class UpdateProfileRequest(
    @SerializedName("full_name") val fullName: String,
    val email: String,
    val course: String,
    val password: String = ""
)
