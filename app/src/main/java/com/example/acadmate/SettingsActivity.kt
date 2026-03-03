package com.example.acadmate

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.acadmate.databinding.ActivitySettingsBinding
import com.example.acadmate.network.RetrofitClient
import com.example.acadmate.network.UpdateProfileRequest
import com.example.acadmate.session.SessionManager
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var session: SessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        session = SessionManager(this)

        loadProfileFromSession()
        setupProfileEditing()

        binding.btnLogout.setOnClickListener { showLogoutDialog() }

        // Tools
        binding.rowGpa.setOnClickListener  { startActivity(Intent(this, GpaCgpaActivity::class.java)) }
        binding.rowCalc.setOnClickListener { startActivity(Intent(this, ScientificCalculatorActivity::class.java)) }
        binding.rowHelp.setOnClickListener { startActivity(Intent(this, HelpFaqActivity::class.java)) }
        binding.rowNotifications.setOnClickListener { openSystemNotificationSettings() }

        setupBottomNav()
    }

    override fun onResume() {
        super.onResume()
        loadProfileFromSession()
    }

    // ── Profile display ───────────────────────────────────────────────────────

    private fun loadProfileFromSession() {
        val name   = session.getFullName()
        val email  = session.getEmail()
        val course = session.getCourse()

        binding.tvProfileInitial.text  = name.firstOrNull()?.uppercase() ?: "S"
        binding.tvProfileName.text     = name
        binding.tvProfileCourse.text   = course

        binding.tvProfileNameField.text   = name
        binding.tvProfileEmailField.text  = email
        binding.tvProfileCourseField.text = course

        // Sync with server in background too
        lifecycleScope.launch {
            try {
                val resp = RetrofitClient.api.getUserProfile()
                if (resp.success && resp.data != null) {
                    val p = resp.data
                    session.saveSession(session.getUserId(), session.getAuthToken() ?: "", p.fullName, p.email, p.course)
                    binding.tvProfileInitial.text  = p.fullName.firstOrNull()?.uppercase() ?: "S"
                    binding.tvProfileName.text     = p.fullName
                    binding.tvProfileCourse.text   = p.course
                    binding.tvProfileNameField.text   = p.fullName
                    binding.tvProfileEmailField.text  = p.email
                    binding.tvProfileCourseField.text = p.course
                }
            } catch (_: Exception) {}
        }
    }

    // ── Inline editing ────────────────────────────────────────────────────────

    private fun setupProfileEditing() {
        setupFieldEdit(
            tvField  = binding.tvProfileNameField,
            etField  = binding.etEditName,
            btnEdit  = binding.btnEditName,
            getVal   = { session.getFullName() },
            onSave   = { newVal -> saveProfile(newName = newVal) }
        )
        setupFieldEdit(
            tvField  = binding.tvProfileEmailField,
            etField  = binding.etEditEmail,
            btnEdit  = binding.btnEditEmail,
            getVal   = { session.getEmail() },
            onSave   = { newVal -> saveProfile(newEmail = newVal) }
        )
        setupFieldEdit(
            tvField  = binding.tvProfileCourseField,
            etField  = binding.etEditCourse,
            btnEdit  = binding.btnEditCourse,
            getVal   = { session.getCourse() },
            onSave   = { newVal -> saveProfile(newCourse = newVal) }
        )
    }

    private fun setupFieldEdit(
        tvField: TextView,
        etField: EditText,
        btnEdit: ImageView,
        getVal: () -> String,
        onSave: (String) -> Unit
    ) {
        var editing = false
        btnEdit.setOnClickListener {
            if (!editing) {
                // Enter edit mode
                editing = true
                etField.setText(getVal())
                tvField.visibility = View.GONE
                etField.visibility = View.VISIBLE
                etField.requestFocus()
                btnEdit.setImageResource(R.drawable.ic_check)
            } else {
                // Save
                val newVal = etField.text.toString().trim()
                if (newVal.isEmpty()) {
                    etField.error = "Cannot be empty"
                    return@setOnClickListener
                }
                editing = false
                tvField.text = newVal
                tvField.visibility = View.VISIBLE
                etField.visibility = View.GONE
                btnEdit.setImageResource(R.drawable.ic_edit)
                onSave(newVal)
            }
        }
    }

    private fun saveProfile(newName: String? = null, newEmail: String? = null, newCourse: String? = null) {
        val name   = newName   ?: session.getFullName()
        val email  = newEmail  ?: session.getEmail()
        val course = newCourse ?: session.getCourse()

        lifecycleScope.launch {
            try {
                val resp = RetrofitClient.api.updateUserProfile(
                    UpdateProfileRequest(fullName = name, email = email, course = course)
                )
                if (resp.success && resp.data != null) {
                    val p = resp.data
                    session.saveSession(session.getUserId(), session.getAuthToken() ?: "", p.fullName, p.email, p.course)
                    binding.tvProfileInitial.text = p.fullName.firstOrNull()?.uppercase() ?: "S"
                    binding.tvProfileName.text    = p.fullName
                    binding.tvProfileCourse.text  = p.course
                    Toast.makeText(this@SettingsActivity, "Profile updated", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@SettingsActivity, resp.message ?: "Update failed", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@SettingsActivity, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ── Notification Settings ─────────────────────────────────────────────────

    private fun openSystemNotificationSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName"))
        }
        startActivity(intent)
    }

    // ── Logout ────────────────────────────────────────────────────────────────

    private fun showLogoutDialog() {
        AlertDialog.Builder(this)
            .setTitle("Logout")
            .setMessage("Are you sure you want to logout?")
            .setPositiveButton("Logout") { _, _ -> performLogout() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun performLogout() {
        lifecycleScope.launch {
            try {
                RetrofitClient.api.logout()
            } catch (_: Exception) { }
            session.clearSession()
            startActivity(Intent(this@SettingsActivity, LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            })
        }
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
                R.id.nav_subjects -> {
                    startActivity(Intent(this, SubjectsActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT })
                    overridePendingTransition(0, 0); true
                }
                R.id.nav_attendance -> {
                    startActivity(Intent(this, AttendanceActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT })
                    overridePendingTransition(0, 0); true
                }
                R.id.nav_settings -> true
                else -> false
            }
        }
        binding.bottomNav.selectedItemId = R.id.nav_settings
    }
}
