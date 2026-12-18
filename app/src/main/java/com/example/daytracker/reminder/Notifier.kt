// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.reminder

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.daytracker.MainActivity
import com.example.daytracker.R
import com.example.daytracker.data.Event
import com.example.daytracker.data.categoryType

object Notifier {
    private const val CHANNEL_ID = "event_reminders"
    private const val TEST_ID = Int.MAX_VALUE

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notif_channel_description)
        }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    /** False when the person blocked notifications for the app (or never allowed them on Android 13+). */
    fun enabled(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Opens this app's notification settings, where the person can turn notifications back on. */
    fun settingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Posts a reminder for [event]. Tapping it opens that event in the app. */
    fun show(context: Context, event: Event, text: String) =
        post(context, event.id.toInt(), "${event.categoryType().emoji} ${event.title}", text, event.id)

    /** A sample notification so the person can check that reminders reach them. */
    fun showTest(context: Context) =
        post(
            context,
            TEST_ID,
            context.getString(R.string.notif_test_title),
            context.getString(R.string.notif_test_text),
            null
        )

    @SuppressLint("MissingPermission")
    private fun post(context: Context, id: Int, title: String, text: String, eventId: Long?) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (eventId != null) putExtra(MainActivity.EXTRA_EVENT_ID, eventId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            manager.notify(id, notification)
        } catch (_: SecurityException) {
            // Notification permission not granted; nothing to do.
        }
    }
}
