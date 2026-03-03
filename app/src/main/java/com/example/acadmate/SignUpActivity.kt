package com.example.acadmate

import android.content.Intent
import android.os.Bundle
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.acadmate.databinding.ActivitySignupBinding
import com.example.acadmate.network.AuthRequest
import com.example.acadmate.network.RetrofitClient
import kotlinx.coroutines.launch

class SignUpActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySignupBinding
    private var isPasswordVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySignupBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupPasswordToggle()
        setupClickListeners()
    }

    private fun setupPasswordToggle() {
        binding.ivTogglePassword.setOnClickListener {
            isPasswordVisible = !isPasswordVisible
            binding.etPassword.transformationMethod =
                if (isPasswordVisible) HideReturnsTransformationMethod.getInstance()
                else PasswordTransformationMethod.getInstance()
            binding.ivTogglePassword.setImageResource(
                if (isPasswordVisible) R.drawable.ic_eye_off else R.drawable.ic_eye_open
            )
            binding.etPassword.setSelection(binding.etPassword.text?.length ?: 0)
        }
    }

    private fun setupClickListeners() {
        binding.btnCreateAccount.setOnClickListener {
            val fullName = binding.etFullName.text?.toString()?.trim() ?: ""
            val email    = binding.etEmail.text?.toString()?.trim() ?: ""
            val course   = binding.etCourse.text?.toString()?.trim() ?: ""
            val password = binding.etPassword.text?.toString() ?: ""

            if (fullName.isEmpty()) { binding.etFullName.error = "Enter your name"; return@setOnClickListener }
            if (email.isEmpty())    { binding.etEmail.error = "Enter your email";   return@setOnClickListener }
            if (course.isEmpty())   { binding.etCourse.error = "Enter your course"; return@setOnClickListener }
            if (password.length < 6) { binding.etPassword.error = "Min 6 characters"; return@setOnClickListener }

            setLoading(true)
            lifecycleScope.launch {
                try {
                    val resp = RetrofitClient.api.register(
                        AuthRequest(fullName = fullName, email = email, course = course, password = password)
                    )
                    setLoading(false)
                    if (resp.success && resp.data != null) {
                        val data = resp.data
                        AcadMateApp.from(this@SignUpActivity).sessionManager
                            .saveSession(data.userId, data.authToken, data.fullName, data.email, data.course)
                        startActivity(Intent(this@SignUpActivity, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        })
                    } else {
                        Toast.makeText(this@SignUpActivity, resp.message.ifBlank { "Registration failed" }, Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    setLoading(false)
                    Toast.makeText(this@SignUpActivity, "Network error: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                }
            }
        }

        binding.ivBack.setOnClickListener {
            finish()
        }
    }

    private fun setLoading(loading: Boolean) {
        binding.btnCreateAccount.isEnabled = !loading
        binding.btnCreateAccount.text = if (loading) "Creating account…" else "Create Account"
    }
}
