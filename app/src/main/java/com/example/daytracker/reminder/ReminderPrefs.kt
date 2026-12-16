// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.reminder

import android.content.Context
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

/** Small settings store for reminders: the time of day and bookkeeping for the daily job. */
object ReminderPrefs {
    private const val FILE = "reminder_prefs"
    private const val KEY_HOUR = "hour"
    private const val KEY_MINUTE = "minute"
    private const val KEY_LAST_RUN = "last_run"
    private const val KEY_ASKED_PERMISSION = "asked_permission"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Time of day for the daily check. Defaults to 9:00. */
    fun time(context: Context): LocalTime {
        val p = prefs(context)
        return LocalTime.of(p.getInt(KEY_HOUR, 9).coerceIn(0, 23), p.getInt(KEY_MINUTE, 0).coerceIn(0, 59))
    }

    fun setTime(context: Context, time: LocalTime) {
        prefs(context).edit().putInt(KEY_HOUR, time.hour).putInt(KEY_MINUTE, time.minute).apply()
    }

    /** When the reminder check last ran (local date and time), or null if it never has. */
    fun lastRun(context: Context): LocalDateTime? {
        val seconds = prefs(context).getLong(KEY_LAST_RUN, 0L)
        return if (seconds == 0L) null else LocalDateTime.ofEpochSecond(seconds, 0, ZoneOffset.UTC)
    }

    fun markRan(context: Context, at: LocalDateTime) {
        prefs(context).edit().putLong(KEY_LAST_RUN, at.toEpochSecond(ZoneOffset.UTC)).apply()
    }

    /** True once the app has shown the system notification permission prompt by itself. */
    fun askedPermission(context: Context): Boolean = prefs(context).getBoolean(KEY_ASKED_PERMISSION, false)

    fun markAskedPermission(context: Context) {
        prefs(context).edit().putBoolean(KEY_ASKED_PERMISSION, true).apply()
    }
}
