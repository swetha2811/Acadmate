package com.example.acadmate.network

import okhttp3.MultipartBody
import retrofit2.http.*

interface ApiService {

    // ── Auth ──────────────────────────────────────────────────────────────────
    @POST("auth/register.php")
    suspend fun register(@Body request: AuthRequest): AuthResponse

    @POST("auth/login.php")
    suspend fun login(@Body request: AuthRequest): AuthResponse

    @POST("auth/logout.php")
    suspend fun logout(): ApiResponse<Any>

    // ── Semesters ─────────────────────────────────────────────────────────────
    @POST("semesters/create.php")
    suspend fun createSemester(@Body req: CreateSemesterRequest): ApiResponse<Semester>

    @GET("semesters/list.php")
    suspend fun listSemesters(): ApiResponse<List<Semester>>

    // ── Subjects ──────────────────────────────────────────────────────────────
    @POST("subjects/create.php")
    suspend fun createSubject(@Body req: CreateSubjectRequest): ApiResponse<Subject>

    @GET("subjects/list.php")
    suspend fun listSubjects(@Query("semester_id") semesterId: Int): ApiResponse<List<Subject>>

    @GET("subjects/get.php")
    suspend fun getSubject(@Query("subject_id") subjectId: Int): ApiResponse<Subject>

    // ── Class Slots ───────────────────────────────────────────────────────────
    @POST("class_slots/create.php")
    suspend fun createClassSlot(@Body req: CreateClassSlotRequest): ApiResponse<ClassSlot>

    @GET("class_slots/list.php")
    suspend fun listClassSlots(
        @Query("day") day: String? = null,
        @Query("semester_id") semesterId: Int = 0
    ): ApiResponse<List<ClassSlot>>

    // ── Assignments ───────────────────────────────────────────────────────────
    @POST("assignments/create.php")
    suspend fun createAssignment(@Body req: CreateAssignmentRequest): ApiResponse<Assignment>

    @GET("assignments/list.php")
    suspend fun listAssignments(@Query("subject_id") subjectId: Int): ApiResponse<List<Assignment>>

    @POST("assignments/update_done.php")
    suspend fun updateAssignmentDone(@Body body: Map<String, @JvmSuppressWildcards Any>): ApiResponse<Any>

    @Multipart
    @POST("assignments/upload.php")
    suspend fun uploadAssignmentFile(@Part file: MultipartBody.Part): FileUploadResponse

    // ── Practicals ────────────────────────────────────────────────────────────
    @POST("practicals/create.php")
    suspend fun createPractical(@Body req: CreatePracticalRequest): ApiResponse<Practical>

    @GET("practicals/list.php")
    suspend fun listPracticals(@Query("subject_id") subjectId: Int): ApiResponse<List<Practical>>

    @Multipart
    @POST("practicals/upload.php")
    suspend fun uploadPracticalFile(@Part file: MultipartBody.Part): FileUploadResponse

    // ── Exams ─────────────────────────────────────────────────────────────────
    @POST("exams/create.php")
    suspend fun createExam(@Body req: CreateExamRequest): ApiResponse<Exam>

    @GET("exams/list.php")
    suspend fun listExams(@Query("subject_id") subjectId: Int): ApiResponse<List<Exam>>

    // ── Notes ─────────────────────────────────────────────────────────────────
    @POST("notes/create.php")
    suspend fun createNote(@Body req: CreateNoteRequest): ApiResponse<Note>

    @GET("notes/list.php")
    suspend fun listNotes(@Query("subject_id") subjectId: Int): ApiResponse<List<Note>>

    @Multipart
    @POST("notes/upload.php")
    suspend fun uploadFile(@Part file: MultipartBody.Part): FileUploadResponse

    // ── Attendance ────────────────────────────────────────────────────────────
    @POST("attendance/mark.php")
    suspend fun markAttendance(@Body req: AttendanceMarkRequest): ApiResponse<AttendanceMarkResponse>

    @GET("attendance/summary.php")
    suspend fun getAttendanceSummary(
        @Query("semester_id") semesterId: Int = 0,
        @Query("device_time") deviceTime: String = ""
    ): ApiResponse<List<AttendanceSummary>>

    // ── Dashboard ─────────────────────────────────────────────────────────────
    @GET("dashboard/summary.php")
    suspend fun getDashboardSummary(
        @Query("semester_id") semesterId: Int = 0,
        @Query("device_time") deviceTime: String = ""
    ): ApiResponse<DashboardSummary>

    @GET("dashboard/today_classes.php")
    suspend fun getTodayClasses(
        @Query("semester_id") semesterId: Int = 0,
        @Query("device_time") deviceTime: String = ""
    ): ApiResponse<List<DashboardClass>>

    @GET("dashboard/upcoming_deadlines.php")
    suspend fun getUpcomingDeadlines(
        @Query("semester_id") semesterId: Int = 0
    ): ApiResponse<List<DeadlineItem>>

    @GET("dashboard/attendance_alerts.php")
    suspend fun getAttendanceAlerts(
        @Query("semester_id") semesterId: Int = 0,
        @Query("device_time") deviceTime: String = ""
    ): ApiResponse<List<AttendanceAlert>>

    // ── User Profile ──────────────────────────────────────────────────────────
    @GET("users/get.php")
    suspend fun getUserProfile(): ApiResponse<UserProfile>

    @POST("users/update.php")
    suspend fun updateUserProfile(@Body req: UpdateProfileRequest): ApiResponse<UserProfile>
}
