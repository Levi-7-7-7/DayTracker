package com.example.daytracker.data

enum class Category(val emoji: String, val label: String) {
    BIRTHDAY("🎂", "Birthday"),
    ANNIVERSARY("💍", "Anniversary"),
    GOAL("🎯", "Goal"),
    HABIT("🌱", "Habit"),
    TRIP("✈️", "Trip"),
    OTHER("⭐", "Other");

    companion object {
        fun from(name: String): Category = entries.firstOrNull { it.name == name } ?: OTHER
    }
}

fun Event.categoryType(): Category = Category.from(category)
