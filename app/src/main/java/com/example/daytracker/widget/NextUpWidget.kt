// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.daytracker.MainActivity
import com.example.daytracker.R
import com.example.daytracker.data.AppDatabase
import com.example.daytracker.data.Event
import com.example.daytracker.data.categoryType
import com.example.daytracker.util.displayNumber
import com.example.daytracker.util.displayUnit
import com.example.daytracker.util.pretty
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Home-screen widget with the next upcoming event, or the longest running one when nothing is
 * coming up. Tapping it opens that event. It is refreshed when events change (see
 * [DayTrackerApplication]), when the date changes and about once an hour.
 */
class NextUpWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshInBackground(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // The count changes at midnight and when the clock or time zone is changed
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> refreshInBackground(context)
        }
    }

    private fun refreshInBackground(context: Context) {
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                refresh(app)
            } catch (_: Exception) {
                // The next refresh will try again
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val ACTION_OPEN = "com.example.daytracker.action.OPEN_FROM_WIDGET"
        private const val REQUEST_OPEN = 7001

        /** Redraws every placed widget. Does nothing when none is on a home screen. */
        suspend fun refresh(context: Context, events: List<Event>? = null) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val ids = manager.getAppWidgetIds(ComponentName(app, NextUpWidget::class.java))
            if (ids.isEmpty()) return
            val list = events ?: AppDatabase.get(app).eventDao().getAll()
            manager.updateAppWidget(ids, buildViews(app, pickWidgetEvent(list)))
        }

        private fun buildViews(context: Context, pick: WidgetPick?): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_next_up)

            if (pick == null) {
                views.setTextViewText(R.id.widget_label, context.getString(R.string.app_name).uppercase())
                views.setTextViewText(R.id.widget_title, context.getString(R.string.empty_title))
                views.setViewVisibility(R.id.widget_number, View.GONE)
                views.setViewVisibility(R.id.widget_unit, View.GONE)
                views.setTextViewText(R.id.widget_detail, context.getString(R.string.empty_button))
                views.setContentDescription(
                    R.id.widget_root,
                    context.getString(R.string.empty_title) + ", " + context.getString(R.string.empty_button)
                )
                views.setOnClickPendingIntent(R.id.widget_root, openApp(context, null))
                return views
            }

            val event = pick.event
            val info = pick.info
            val label = context.getString(
                if (pick.kind == WidgetKind.NEXT_UP) R.string.hero_next_up else R.string.hero_longest_running
            )
            val title = "${event.categoryType().emoji}  ${event.title}"
            val number = event.displayNumber(context, info)
            val unit = event.displayUnit(context, info)
            val date = info.target.pretty()

            views.setTextViewText(R.id.widget_label, label)
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_number, number)
            views.setViewVisibility(R.id.widget_number, View.VISIBLE)
            views.setTextViewText(R.id.widget_unit, unit)
            views.setViewVisibility(R.id.widget_unit, if (unit.isEmpty()) View.GONE else View.VISIBLE)
            views.setTextViewText(R.id.widget_detail, date)
            // One spoken sentence for the whole widget instead of five separate bits
            views.setContentDescription(
                R.id.widget_root,
                listOf(label, event.title, number, unit, date).filter { it.isNotEmpty() }.joinToString(", ")
            )
            views.setOnClickPendingIntent(R.id.widget_root, openApp(context, event.id))
            return views
        }

        private fun openApp(context: Context, eventId: Long?): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                // A private action keeps this PendingIntent apart from the reminder notifications'
                action = ACTION_OPEN
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (eventId != null) putExtra(MainActivity.EXTRA_EVENT_ID, eventId)
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_OPEN,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }
    }
}
