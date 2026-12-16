// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.reminder

import android.content.Context
import com.example.daytracker.data.AppDatabase
import com.example.daytracker.data.Category
import com.example.daytracker.data.Event
import com.example.daytracker.data.categoryType
import com.example.daytracker.data.reminderTime
import com.example.daytracker.util.EventInfo
import com.example.daytracker.util.computeInfo
import com.example.daytracker.util.daysText
import com.example.daytracker.util.isMilestone
import java.time.LocalDateTime
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Posts every reminder that fell due since the previous check, including ones missed yesterday. */
object ReminderCheck {
    // The alarm and the backup worker can arrive together: only one may check at a time
    private val mutex = Mutex()

    suspend fun run(context: Context) = mutex.withLock {
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val global = ReminderPrefs.time(context)
        val yesterday = today.minusDays(1)
        // On the very first run look at today only; afterwards go back to yesterday at most
        val from = ReminderPrefs.lastRun(context)
            ?.let { maxOf(it, yesterday.atStartOfDay().minusSeconds(1)) }
            ?: today.atStartOfDay().minusSeconds(1)

        val events = AppDatabase.get(context).eventDao().getAll().filter { it.reminderEnabled }
        for (day in listOf(yesterday, today)) {
            events.filter { isDue(it.reminderTime(global), day, from, now) }.forEach { event ->
                val message = messageFor(event, event.computeInfo(day))
                if (message != null) {
                    Notifier.show(context, event, if (day == today) message else "Missed yesterday: $message")
                }
            }
        }
        ReminderPrefs.markRan(context, now)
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
