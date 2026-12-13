// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker

import android.app.Application
import com.example.daytracker.cloud.CloudRepository
import com.example.daytracker.reminder.Notifier
import com.example.daytracker.reminder.ReminderScheduler

class DayTrackerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.createChannel(this)
        ReminderScheduler.schedule(this)
        // Starts cloud sync if the person is signed in (does nothing without google-services.json)
        CloudRepository.get(this)
    }
}
