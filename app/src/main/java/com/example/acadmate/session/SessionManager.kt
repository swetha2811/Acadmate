package com.example.acadmate.session

import android.content.Context
import android.content.SharedPreferences

class SessionManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREF_NAME  = "acadmate_session"
        private const val KEY_USER_ID     = "user_id"
        private const val KEY_TOKEN       = "auth_token"
        private const val KEY_NAME        = "full_name"
        private const val KEY_EMAIL       = "email"
        private const val KEY_COURSE      = "course"
        private const val KEY_SEMESTER_ID = "current_semester_id"
    }

    fun saveSession(userId: Int, token: String, fullName: String, email: String, course: String) {
        prefs.edit()
            .putInt(KEY_USER_ID, userId)
            .putString(KEY_TOKEN, token)
            .putString(KEY_NAME, fullName)
            .putString(KEY_EMAIL, email)
            .putString(KEY_COURSE, course)
            .apply()
    }

    fun clearSession() {
        prefs.edit().clear().apply()
    }

    fun isLoggedIn(): Boolean = !getAuthToken().isNullOrBlank()

    fun getUserId(): Int     = prefs.getInt(KEY_USER_ID, -1)
    fun getAuthToken(): String? = prefs.getString(KEY_TOKEN, null)
    fun getFullName(): String   = prefs.getString(KEY_NAME, "Student") ?: "Student"
    fun getEmail(): String      = prefs.getString(KEY_EMAIL, "") ?: ""
    fun getCourse(): String     = prefs.getString(KEY_COURSE, "") ?: ""
    fun getCurrentSemesterId(): Int = prefs.getInt(KEY_SEMESTER_ID, -1)
    fun setCurrentSemesterId(id: Int) = prefs.edit().putInt(KEY_SEMESTER_ID, id).apply()
}
