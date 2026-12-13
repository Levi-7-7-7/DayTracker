// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate

@Entity(tableName = "events")
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val date: LocalDate,
    val repeatsYearly: Boolean = false,
    @ColumnInfo(defaultValue = "''") val note: String = "",
    @ColumnInfo(defaultValue = "'OTHER'") val category: String = Category.OTHER.name,
    @ColumnInfo(defaultValue = "0") val reminderEnabled: Boolean = false,
    /** Longest earlier run (in days) that ended with a reset. Habit counters only. */
    @ColumnInfo(defaultValue = "0") val bestStreakDays: Long = 0,
    /** How many times the counter was started over. Habit counters only. */
    @ColumnInfo(defaultValue = "0") val resetCount: Int = 0,
    /** Stable id shared between devices and the cloud backup (the local [id] is per device). */
    @ColumnInfo(defaultValue = "''") val syncId: String = "",
    /** Last time this event changed (epoch millis). The newest change wins when syncing. */
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0,
    /** Deleted events stay as hidden rows so the deletion can sync to other devices. */
    @ColumnInfo(defaultValue = "0") val deleted: Boolean = false,
    /** File name of this event's photo in app storage ([ImageStore]). Stays on this phone: never synced. */
    @ColumnInfo(defaultValue = "''") val image: String = ""
)
