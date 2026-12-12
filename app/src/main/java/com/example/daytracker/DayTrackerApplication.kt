package com.example.daytracker

import android.app.Application
import com.example.daytracker.reminder.Notifier
import com.example.daytracker.reminder.ReminderScheduler

class DayTrackerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.createChannel(this)
        ReminderScheduler.schedule(this)
    }
}
