// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.data

import com.example.daytracker.R
import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * One-way copy of upcoming events into the phone's Google Calendar. Each entry carries the event's
 * sync id in its description, which is how it is found again for updates and deletes.
 */
object CalendarSync {
    val PERMISSIONS = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
    private const val KEY_ON = "on"
    private const val KEY_ADDED = "added"
    private val mutex = Mutex()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("calendar_sync", Context.MODE_PRIVATE)

    fun enabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ON, false) &&
        PERMISSIONS.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_ON, on).remove(KEY_ADDED).apply()
    }

    /** Brings the calendar in line with the events. False if there is no Google calendar to use. */
    suspend fun run(context: Context): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!enabled(context)) return@withLock true
            try {
                val calendarId = googleCalendar(context) ?: return@withLock false
                val added = prefs(context).getStringSet(KEY_ADDED, emptySet()).orEmpty().toMutableSet()
                AppDatabase.get(context).eventDao().getAllIncludingDeleted()
                    .filter { it.syncId.isNotBlank() }
                    .forEach { copy(context, calendarId, it, added) }
                prefs(context).edit().putStringSet(KEY_ADDED, added).apply()
                true
            } catch (_: Exception) {
                false // Never let the calendar get in the way of saving an event
            }
        }
    }

    private fun googleCalendar(context: Context): Long? = context.contentResolver.query(
        Calendars.CONTENT_URI,
        arrayOf(Calendars._ID),
        "${Calendars.ACCOUNT_TYPE} = ? AND ${Calendars.CALENDAR_ACCESS_LEVEL} >= ?",
        arrayOf("com.google", Calendars.CAL_ACCESS_CONTRIBUTOR.toString()),
        // The account's own calendar first
        "(${Calendars.OWNER_ACCOUNT} = ${Calendars.ACCOUNT_NAME}) DESC"
    )?.use { if (it.moveToFirst()) it.getLong(0) else null }

    private fun copy(context: Context, calendarId: Long, event: Event, added: MutableSet<String>) {
        val resolver = context.contentResolver
        val ref = "ref:${event.syncId}"
        val existing = resolver.query(
            Events.CONTENT_URI,
            arrayOf(Events._ID, Events.TITLE, Events.DTSTART, Events.RRULE),
            "${Events.DESCRIPTION} LIKE ? AND ${Events.DELETED} = 0",
            arrayOf("%$ref%"),
            null
        )?.use {
            if (it.moveToFirst()) {
                Existing(it.getLong(0), it.getString(1), it.getLong(2), it.getString(3))
            } else null
        }

        if (event.deleted) {
            added.remove(event.syncId) // so that Undo adds it again
            if (existing != null) {
                resolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, existing.id), null, null)
            }
            return
        }

        val start = event.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val rule = when {
            !event.repeatsYearly -> null
            // Last day of February: the 29th in leap years, the 28th otherwise
            event.date.isLeap29() -> "FREQ=YEARLY;BYMONTH=2;BYMONTHDAY=-1"
            else -> "FREQ=YEARLY"
        }
        if (existing != null) {
            added.add(event.syncId)
            if (existing.title == event.title && existing.start == start && existing.rule == rule) return
        } else {
            // Only upcoming events are added, and one removed by hand in Calendar stays removed
            val upcoming = event.repeatsYearly || !event.date.isBefore(LocalDate.now())
            if (!upcoming || event.syncId in added) return
        }

        val values = ContentValues().apply {
            put(Events.TITLE, event.title)
            put(Events.DTSTART, start)
            put(Events.ALL_DAY, 1)
            put(Events.EVENT_TIMEZONE, "UTC")
            if (rule == null) {
                put(Events.DTEND, start + 86_400_000L)
                putNull(Events.RRULE)
                putNull(Events.DURATION)
            } else {
                put(Events.RRULE, rule)
                put(Events.DURATION, "P1D")
                putNull(Events.DTEND)
            }
        }
        if (existing != null) {
            resolver.update(ContentUris.withAppendedId(Events.CONTENT_URI, existing.id), values, null, null)
        } else {
            values.put(Events.CALENDAR_ID, calendarId)
            values.put(Events.DESCRIPTION, context.getString(R.string.calendar_description) + "\n$ref")
            if (resolver.insert(Events.CONTENT_URI, values) != null) added.add(event.syncId)
        }
    }

    private fun LocalDate.isLeap29() = monthValue == 2 && dayOfMonth == 29

    private data class Existing(val id: Long, val title: String?, val start: Long, val rule: String?)
}
