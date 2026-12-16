// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.daytracker.data.AppDatabase
import com.example.daytracker.data.Category
import com.example.daytracker.data.Event
import com.example.daytracker.data.categoryType
import com.example.daytracker.util.EventInfo
import com.example.daytracker.util.computeInfo
import com.example.daytracker.util.daysText
import com.example.daytracker.util.isMilestone
import java.time.LocalDate
import kotlinx.coroutines.CancellationException

/** Runs about once a day and posts a notification for events that need one. */
class ReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        try {
            val today = LocalDate.now()
            // A repeat run on the same day (for example after the time was changed) must not
            // notify twice.
            if (ReminderPrefs.lastRunDay(applicationContext) != today.toEpochDay()) {
                val events = AppDatabase.get(applicationContext).eventDao().getAll()
                events.filter { it.reminderEnabled }.forEach { event ->
                    val message = messageFor(event, event.computeInfo(today))
                    if (message != null) {
                        Notifier.show(applicationContext, event, message)
                    }
                }
                ReminderPrefs.markRan(applicationContext, today)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Never let one bad run stop the chain: tomorrow's check is queued below
        } finally {
            ReminderScheduler.scheduleNext(applicationContext)
        }
        return Result.success()
    }

    private fun messageFor(event: Event, info: EventInfo): String? {
        val days = info.days
        return when {
            days == 0L -> when {
                event.repeatsYearly && info.years > 0 ->
                    if (event.categoryType() == Category.BIRTHDAY) {
                        "Turning ${info.years} today! 🎉"
                    } else {
                        "${info.years} year${if (info.years == 1) "" else "s"} today! 🎉"
                    }
                event.categoryType().isCounter -> "Day one starts today. You've got this! 💪"
                else -> "It's today! 🎉"
            }
            days == 1L -> "Happening tomorrow."
            days < 0L && !event.repeatsYearly && event.categoryType().isCounter -> {
                // Habit counters: celebrate milestones (1, 3, 7, 14, 30, 90 days ... then every year)
                val elapsed = -days
                if (isMilestone(elapsed)) {
                    val suffix = if (event.categoryType() == Category.QUIT) "free" else "strong"
                    "${elapsed.daysText()} $suffix! 🎉"
                } else {
                    null
                }
            }
            days < 0L && !event.repeatsYearly -> {
                val elapsed = -days
                when {
                    elapsed % 365 == 0L -> {
                        val years = elapsed / 365
                        "$years year${if (years == 1L) "" else "s"} - $elapsed days since"
                    }
                    elapsed % 100 == 0L -> "$elapsed days since"
                    else -> null
                }
            }
            else -> null
        }
    }
}
