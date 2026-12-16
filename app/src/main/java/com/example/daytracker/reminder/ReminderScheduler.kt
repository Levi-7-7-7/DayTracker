// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.reminder

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.daytracker.data.AppDatabase
import com.example.daytracker.data.reminderTime
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Reminder check, chained: each run queues the next one for the earliest reminder time among
 * your events (each event has its own time, or the app-wide time). With no reminders it still
 * wakes once a day at the app-wide time, which is cheap.
 *
 * A repeating job drifts later under battery saving. Booking every run from the clock keeps
 * reminders at their chosen time, and a delayed run never pushes later ones back.
 */
object ReminderScheduler {
    private const val WORK_NAME = "daily_reminders_v2"
    private const val OLD_WORK_NAME = "daily_reminders" // the first 24-hour periodic job

    /** Makes sure a check is queued. Safe to call repeatedly (keeps the one already waiting). */
    fun schedule(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(OLD_WORK_NAME)
        CoroutineScope(Dispatchers.IO).launch { enqueue(context, ExistingWorkPolicy.KEEP) }
    }

    /** Call after an event or the app-wide time changed: replaces the waiting check. */
    suspend fun reschedule(context: Context) = enqueue(context, ExistingWorkPolicy.REPLACE)

    /** Called by the worker itself: queues the next check behind the one that is running. */
    internal suspend fun scheduleNext(context: Context) = enqueue(context, ExistingWorkPolicy.APPEND_OR_REPLACE)

    private suspend fun enqueue(context: Context, policy: ExistingWorkPolicy) {
        val now = LocalDateTime.now()
        val global = ReminderPrefs.time(context)
        val times = AppDatabase.get(context).eventDao().getAll()
            .filter { it.reminderEnabled }
            .map { it.reminderTime(global) }
        val next = nextWakeUp(now, times, global)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, policy, request)
    }
}

/** The next moment at [time] that is strictly after [now] (today if still ahead, else tomorrow). */
fun nextRunAfter(now: LocalDateTime, time: LocalTime): LocalDateTime {
    val today = now.toLocalDate().atTime(time)
    return if (today.isAfter(now)) today else today.plusDays(1)
}

/** The earliest next reminder moment among [times]; [fallback] when there are none. */
fun nextWakeUp(now: LocalDateTime, times: List<LocalTime>, fallback: LocalTime): LocalDateTime =
    times.ifEmpty { listOf(fallback) }.minOf { nextRunAfter(now, it) }

/**
 * True if a reminder at [time] today fell after [from] and up to [to]. The window runs from the
 * previous check to this one, so every reminder fires exactly once, even if a check ran late.
 */
fun isDue(time: LocalTime, today: LocalDate, from: LocalDateTime, to: LocalDateTime): Boolean {
    val at = today.atTime(time)
    return at.isAfter(from) && !at.isAfter(to)
}
