// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException

/** Runs at the earliest reminder time and posts a notification for events that need one. */
class ReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        try {
            ReminderCheck.run(applicationContext)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Never let one bad run stop the chain: the next check is queued below
        } finally {
            ReminderScheduler.scheduleNext(applicationContext)
        }
        return Result.success()
    }
}
