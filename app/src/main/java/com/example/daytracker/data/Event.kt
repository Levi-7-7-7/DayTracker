// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.LocalTime

@Entity(tableName = "events")
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val date: LocalDate,
    val repeatsYearly: Boolean = false,
    @ColumnInfo(defaultValue = "''") val note: String = "",
    @ColumnInfo(defaultValue = "'OTHER'") val category: String = Category.OTHER.name,
    @ColumnInfo(defaultValue = "0") val reminderEnabled: Boolean = false,
    /** Minutes after midnight this event's reminder fires, or -1 to use the app-wide reminder time. */
    @ColumnInfo(defaultValue = "-1") val reminderMinutes: Int = -1,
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

/** When this event's reminder fires: its own time if it has one, otherwise [default]. */
fun Event.reminderTime(default: LocalTime): LocalTime =
    if (reminderMinutes in 0..1439) LocalTime.of(reminderMinutes / 60, reminderMinutes % 60) else default
