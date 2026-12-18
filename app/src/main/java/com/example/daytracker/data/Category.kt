// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.data

import com.example.daytracker.R
import androidx.annotation.StringRes

/**
 * [isCounter] types are habit counters: they count the days since you started
 * something (NEW habit) or stopped something (QUIT), and can be reset after a slip.
 */
enum class Category(val emoji: String, @StringRes val labelRes: Int, val isCounter: Boolean = false) {
    BIRTHDAY("🎂", R.string.category_birthday),
    ANNIVERSARY("💍", R.string.category_anniversary),
    GOAL("🎯", R.string.category_goal),
    HABIT("🌱", R.string.category_habit, isCounter = true),
    QUIT("🚫", R.string.category_quit, isCounter = true),
    TRIP("✈️", R.string.category_trip),
    OTHER("⭐", R.string.category_other);

    companion object {
        fun from(name: String): Category = entries.firstOrNull { it.name == name } ?: OTHER
    }
}

fun Event.categoryType(): Category = Category.from(category)
