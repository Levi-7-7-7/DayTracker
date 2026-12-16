// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.reminder

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Daily reminder check, chained: each run schedules the next one for the chosen time of day.
 *
 * A repeating 24-hour job drifts later and later under battery saving. Scheduling every run
 * from the clock keeps the reminder at the chosen time, and a run that is delayed (phone
 * asleep) never pushes the following days later.
 */
object ReminderScheduler {
    private const val WORK_NAME = "daily_reminders_v2"
    private const val OLD_WORK_NAME = "daily_reminders" // the earlier 24-hour periodic job

    /** Makes sure a check is queued. Safe to call repeatedly (keeps the one already waiting). */
    fun schedule(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(OLD_WORK_NAME)
        enqueue(context, ExistingWorkPolicy.KEEP)
    }

    /** Call after the reminder time changed: replaces the waiting check. */
    fun reschedule(context: Context) = enqueue(context, ExistingWorkPolicy.REPLACE)

    /** Called by the worker itself: queues tomorrow's check behind the one that is running. */
    internal fun scheduleNext(context: Context) = enqueue(context, ExistingWorkPolicy.APPEND_OR_REPLACE)

    private fun enqueue(context: Context, policy: ExistingWorkPolicy) {
        val now = LocalDateTime.now()
        val next = nextRunAfter(now, ReminderPrefs.time(context))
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
