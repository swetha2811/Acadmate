package com.example.acadmate

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.acadmate.databinding.ActivityHelpFaqBinding

class HelpFaqActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHelpFaqBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHelpFaqBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.ivBack.setOnClickListener { finish() }
    }
}
