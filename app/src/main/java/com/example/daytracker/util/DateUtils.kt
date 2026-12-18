// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.util

import com.example.daytracker.R
import android.content.Context
import com.example.daytracker.data.Category
import com.example.daytracker.data.Event
import com.example.daytracker.data.categoryType
import java.time.LocalDate
import java.time.Period
import java.time.Year
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * The result of comparing an event with today.
 *
 * days > 0  -> in the future, days left
 * days == 0 -> today
 * days < 0  -> in the past, days since
 */
data class EventInfo(
    val target: LocalDate,
    val days: Long,
    val years: Int
) {
    val isUpcoming: Boolean get() = days >= 0
}

/** True for an event dated 29 February. */
fun LocalDate.isLeapDay(): Boolean = monthValue == 2 && dayOfMonth == 29

/**
 * This date's anniversary in [year]. A 29 February date falls on 28 February in years that
 * have no leap day, and stays on 29 February in leap years.
 */
fun LocalDate.inYear(year: Int): LocalDate =
    if (isLeapDay() && !Year.isLeap(year.toLong())) LocalDate.of(year, 2, 28) else withYear(year)

/**
 * For yearly events (birthdays, anniversaries) the target is the next occurrence.
 * For one-off events the target is the event date itself.
 */
fun Event.computeInfo(today: LocalDate = LocalDate.now()): EventInfo {
    val target = if (repeatsYearly && date.isBefore(today)) {
        val thisYear = date.inYear(today.year)
        if (thisYear.isBefore(today)) date.inYear(today.year + 1) else thisYear
    } else {
        date
    }
    val days = ChronoUnit.DAYS.between(today, target)
    val years = if (repeatsYearly) target.year - date.year else 0
    return EventInfo(target, days, years)
}

/** Counts for plural strings: a Long day count as the Int that [android.content.res.Resources] expects. */
private fun Long.asQuantity(): Int = coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

fun EventInfo.bigNumber(context: Context): String =
    if (days == 0L) context.getString(R.string.today_big) else abs(days).toString()

fun EventInfo.unitLabel(context: Context): String = when {
    days == 0L -> ""
    days > 0L -> context.resources.getQuantityString(R.plurals.unit_days_left, days.asQuantity())
    else -> context.resources.getQuantityString(R.plurals.unit_days_since, (-days).asQuantity())
}

/** "1 yr 2 mo 5 d" for spans of a month or more, otherwise null. */
fun EventInfo.breakdown(context: Context, today: LocalDate = LocalDate.now()): String? {
    val (from, to) = if (days >= 0) today to target else target to today
    val p = Period.between(from, to)
    if (p.years == 0 && p.months == 0) return null
    return buildList {
        if (p.years > 0) add(context.getString(R.string.breakdown_years, p.years))
        if (p.months > 0) add(context.getString(R.string.breakdown_months, p.months))
        if (p.days > 0) add(context.getString(R.string.breakdown_days, p.days))
    }.joinToString(" ")
}

/** "Turning 27" for birthdays, "5 years" for other yearly events. */
fun Event.yearsText(context: Context, info: EventInfo): String? {
    if (!repeatsYearly || info.years <= 0) return null
    return if (categoryType() == Category.BIRTHDAY) {
        context.getString(R.string.turning_age, info.years)
    } else {
        context.resources.getQuantityString(R.plurals.years_count, info.years, info.years)
    }
}

private val PRETTY: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

fun LocalDate.pretty(): String = format(PRETTY)

// ---------------------------------------------------------------------------
// Habit counters (New habit / Quit)
// ---------------------------------------------------------------------------

private val MILESTONES = listOf(1L, 3L, 7L, 14L, 21L, 30L, 60L, 90L, 120L, 180L, 270L, 365L)

/** "1 day" / "12 days". */
fun Long.daysText(context: Context): String =
    context.resources.getQuantityString(R.plurals.days_count, asQuantity(), asQuantity())

/** A habit/quit counter whose start date is today or earlier, so it is actively counting up. */
fun Event.isRunningCounter(info: EventInfo): Boolean =
    categoryType().isCounter && !repeatsYearly && info.days <= 0

/** Days since the counter started (0 on the first day). */
fun Event.elapsedDays(info: EventInfo): Long = (-info.days).coerceAtLeast(0)

/** Longest run so far: the best earlier run or the current one, whichever is longer. */
fun Event.bestStreak(info: EventInfo): Long = maxOf(bestStreakDays, elapsedDays(info))

/** Number shown on cards: the plain day count for running counters, otherwise the usual value. */
fun Event.displayNumber(context: Context, info: EventInfo): String =
    if (isRunningCounter(info)) elapsedDays(info).toString() else info.bigNumber(context)

/** "days free" for quits, "days strong" for new habits, otherwise the usual label. */
fun Event.displayUnit(context: Context, info: EventInfo): String {
    if (!isRunningCounter(info)) return info.unitLabel(context)
    val plural = if (categoryType() == Category.QUIT) R.plurals.unit_days_free else R.plurals.unit_days_strong
    return context.resources.getQuantityString(plural, elapsedDays(info).asQuantity())
}

/** Next goal to aim for: 1, 3, 7, 14, 21, 30, 60, 90, 120, 180, 270, 365, then every year. */
fun nextMilestone(elapsed: Long): Long =
    MILESTONES.firstOrNull { it > elapsed } ?: ((elapsed / 365) + 1) * 365

private fun previousMilestone(elapsed: Long): Long = when {
    elapsed >= 365 -> (elapsed / 365) * 365
    else -> MILESTONES.lastOrNull { it <= elapsed } ?: 0L
}

/** 0..1 progress between the last milestone you passed and the next one. */
fun milestoneProgress(elapsed: Long): Float {
    val from = previousMilestone(elapsed)
    val to = nextMilestone(elapsed)
    return ((elapsed - from).toFloat() / (to - from)).coerceIn(0f, 1f)
}

fun isMilestone(elapsed: Long): Boolean =
    elapsed > 0 && (elapsed in MILESTONES || elapsed % 365 == 0L)
