// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker

import android.app.Application
import com.example.daytracker.cloud.AppCheckSetup
import com.example.daytracker.cloud.CloudRepository
import com.example.daytracker.reminder.Notifier
import com.example.daytracker.data.AppDatabase
import com.example.daytracker.reminder.ReminderScheduler
import com.example.daytracker.widget.NextUpWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class DayTrackerApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannel(this)
        ReminderScheduler.schedule(this)
        // Must come before the first Firebase request
        AppCheckSetup.install(this)
        // Starts cloud sync if the person is signed in (does nothing without google-services.json)
        CloudRepository.get(this)
        // Keeps the home-screen widget up to date after every edit, delete or cloud sync
        appScope.launch {
            AppDatabase.get(this@DayTrackerApplication).eventDao().observeAll()
                .distinctUntilChanged()
                .collect { events ->
                    try {
                        NextUpWidget.refresh(this@DayTrackerApplication, events)
                    } catch (_: Exception) {
                        // The next change or the hourly update will try again
                    }
                }
        }
    }
}
