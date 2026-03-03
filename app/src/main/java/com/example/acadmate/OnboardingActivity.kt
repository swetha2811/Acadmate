package com.example.acadmate

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.viewpager2.widget.ViewPager2
import com.example.acadmate.databinding.ActivityOnboardingBinding

class OnboardingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOnboardingBinding
    private lateinit var onboardingItems: List<OnboardingItem>
    private lateinit var adapter: OnboardingAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupOnboarding()
    }

    private fun setupOnboarding() {
        onboardingItems = listOf(
            OnboardingItem(
                icon = R.drawable.ic_calendar,
                title = getString(R.string.onboarding_timetable_title),
                description = getString(R.string.onboarding_timetable_desc),
                iconBackgroundRes = R.drawable.bg_icon_green
            ),
            OnboardingItem(
                icon = R.drawable.ic_clipboard_check_blue,
                title = getString(R.string.onboarding_attendance_title),
                description = getString(R.string.onboarding_attendance_desc),
                iconBackgroundRes = R.drawable.bg_icon_blue
            ),
            OnboardingItem(
                icon = R.drawable.ic_ai_sparkle,
                title = getString(R.string.onboarding_ai_title),
                description = getString(R.string.onboarding_ai_desc),
                iconBackgroundRes = R.drawable.bg_icon_orange
            )
        )

        adapter = OnboardingAdapter(
            items = onboardingItems,
            onSkipClicked = { navigateToMain() },
            onNextClicked = { position ->
                if (position < onboardingItems.size - 1) {
                    binding.viewPager.setCurrentItem(position + 1, true)
                } else {
                    navigateToMain()
                }
            }
        )

        binding.viewPager.adapter = adapter

        // Disable swipe gesture so only button controls navigation
        binding.viewPager.isUserInputEnabled = false
    }

    private fun navigateToMain() {
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }
}
