package com.example.acadmate

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.acadmate.databinding.ActivityWelcomeHomeBinding

class WelcomeHomeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityWelcomeHomeBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityWelcomeHomeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val userName = intent.getStringExtra("userName") ?: ""
        if (userName.isNotEmpty()) {
            val firstName = userName.split(" ").firstOrNull() ?: userName
            binding.tvWelcome.text = "Welcome, $firstName! 🎓"
        }
    }
}
