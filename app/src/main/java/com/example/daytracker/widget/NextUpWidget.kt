// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.example.daytracker.MainActivity
import com.example.daytracker.R
import com.example.daytracker.data.AppDatabase
import com.example.daytracker.data.Event
import com.example.daytracker.data.ImageStore
import com.example.daytracker.data.categoryType
import com.example.daytracker.util.breakdown
import com.example.daytracker.util.displayNumber
import com.example.daytracker.util.displayUnit
import com.example.daytracker.util.pretty
import com.example.daytracker.util.yearsText
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Home-screen widget with the next upcoming event, or the longest running one when nothing is
 * coming up. Tapping it opens that event. It shows more the bigger it is made (see [WidgetSize]).
 * It is refreshed when events change (see [DayTrackerApplication]), when the date changes, when it
 * is resized and about once an hour.
 */
class NextUpWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshInBackground(context)
    }

    /** The person dragged the widget to another size: redraw it with the matching amount of detail. */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, manager, appWidgetId, newOptions)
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
        /** Photo thumbnail size in pixels: small enough for the limit on widget pictures. */
        private const val PHOTO_PX = 192

        /** Redraws every placed widget. Does nothing when none is on a home screen. */
        suspend fun refresh(context: Context, events: List<Event>? = null) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val ids = manager.getAppWidgetIds(ComponentName(app, NextUpWidget::class.java))
            if (ids.isEmpty()) return
            val list = events ?: AppDatabase.get(app).eventDao().getAll()
            val pick = pickWidgetEvent(list)

            // Only load the photo if some widget is big enough to show it, and only once
            var photo: Bitmap? = null
            var photoLoaded = false

            for (id in ids) {
                val options = manager.getAppWidgetOptions(id)
                val size = WidgetSize.forSize(
                    options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180),
                    options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
                )
                if (size == WidgetSize.LARGE && !photoLoaded) {
                    photoLoaded = true
                    photo = pick?.event?.image?.takeIf { it.isNotEmpty() }
                        ?.let { ImageStore.load(app, it, PHOTO_PX) }
                        ?.let { circleCrop(it, PHOTO_PX) }
                }
                manager.updateAppWidget(id, buildViews(app, pick, size, photo))
            }
        }

        private fun layoutFor(size: WidgetSize): Int = when (size) {
            WidgetSize.SMALL -> R.layout.widget_next_up_small
            WidgetSize.MEDIUM -> R.layout.widget_next_up
            WidgetSize.LARGE -> R.layout.widget_next_up_large
        }

        private fun buildViews(context: Context, pick: WidgetPick?, size: WidgetSize, photo: Bitmap?): RemoteViews {
            val views = RemoteViews(context.packageName, layoutFor(size))

            if (pick == null) {
                views.setTextViewText(R.id.widget_title, context.getString(R.string.empty_title))
                views.setViewVisibility(R.id.widget_number, View.GONE)
                views.setViewVisibility(R.id.widget_unit, View.GONE)
                if (size != WidgetSize.SMALL) {
                    views.setTextViewText(R.id.widget_label, context.getString(R.string.app_name).uppercase())
                    views.setTextViewText(R.id.widget_detail, context.getString(R.string.empty_button))
                }
                if (size == WidgetSize.LARGE) {
                    views.setViewVisibility(R.id.widget_photo, View.GONE)
                    views.setViewVisibility(R.id.widget_extra, View.GONE)
                }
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
            val number = event.displayNumber(context, info)
            val unit = event.displayUnit(context, info)
            val shortDate = info.target.pretty()
            // "Friday, March 3, 2027" in the phone's language
            val longDate = info.target.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))

            // Every size: the number and the event name
            views.setTextViewText(R.id.widget_number, number)
            views.setViewVisibility(R.id.widget_number, View.VISIBLE)
            views.setTextViewText(R.id.widget_unit, unit)
            views.setViewVisibility(R.id.widget_unit, if (unit.isEmpty()) View.GONE else View.VISIBLE)
            views.setTextViewText(
                R.id.widget_title,
                if (size == WidgetSize.SMALL) event.title else "${event.categoryType().emoji}  ${event.title}"
            )

            // Medium and up: label and date
            if (size != WidgetSize.SMALL) {
                views.setTextViewText(R.id.widget_label, label)
                views.setTextViewText(R.id.widget_detail, if (size == WidgetSize.LARGE) longDate else shortDate)
            }

            // Large: photo and an extra line ("Turning 27", "1 yr 2 mo")
            if (size == WidgetSize.LARGE) {
                if (photo != null) {
                    views.setImageViewBitmap(R.id.widget_photo, photo)
                    views.setContentDescription(
                        R.id.widget_photo,
                        context.getString(R.string.cd_event_photo_named, event.title)
                    )
                    views.setViewVisibility(R.id.widget_photo, View.VISIBLE)
                } else {
                    views.setViewVisibility(R.id.widget_photo, View.GONE)
                }
                val extra = listOfNotNull(event.yearsText(context, info), info.breakdown(context))
                    .joinToString(" · ")
                views.setTextViewText(R.id.widget_extra, extra)
                views.setViewVisibility(R.id.widget_extra, if (extra.isEmpty()) View.GONE else View.VISIBLE)
            }

            // One spoken sentence for the whole widget instead of separate bits
            val spoken = when (size) {
                WidgetSize.SMALL -> listOf(event.title, number, unit)
                WidgetSize.MEDIUM -> listOf(label, event.title, number, unit, shortDate)
                WidgetSize.LARGE -> listOf(label, event.title, number, unit, longDate)
            }
            views.setContentDescription(
                R.id.widget_root,
                spoken.filter { it.isNotEmpty() }.joinToString(", ")
            )
            views.setOnClickPendingIntent(R.id.widget_root, openApp(context, event.id))
            return views
        }

        /** A round, centre-cropped square thumbnail. */
        private fun circleCrop(source: Bitmap, sizePx: Int): Bitmap {
            val side = minOf(source.width, source.height)
            val square = Bitmap.createBitmap(
                source, (source.width - side) / 2, (source.height - side) / 2, side, side
            )
            val scaled = Bitmap.createScaledBitmap(square, sizePx, sizePx, true)
            val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            }
            Canvas(out).drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f, paint)
            return out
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
