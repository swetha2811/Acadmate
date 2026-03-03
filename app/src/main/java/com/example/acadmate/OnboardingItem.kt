package com.example.acadmate

import androidx.annotation.DrawableRes

data class OnboardingItem(
    @DrawableRes val icon: Int,
    val title: String,
    val description: String,
    val iconBackgroundRes: Int
)
