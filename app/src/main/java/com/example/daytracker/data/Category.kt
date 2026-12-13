// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.data

/**
 * [isCounter] types are habit counters: they count the days since you started
 * something (NEW habit) or stopped something (QUIT), and can be reset after a slip.
 */
enum class Category(val emoji: String, val label: String, val isCounter: Boolean = false) {
    BIRTHDAY("🎂", "Birthday"),
    ANNIVERSARY("💍", "Anniversary"),
    GOAL("🎯", "Goal"),
    HABIT("🌱", "New habit", isCounter = true),
    QUIT("🚫", "Quit", isCounter = true),
    TRIP("✈️", "Trip"),
    OTHER("⭐", "Other");

    companion object {
        fun from(name: String): Category = entries.firstOrNull { it.name == name } ?: OTHER
    }
}

fun Event.categoryType(): Category = Category.from(category)
