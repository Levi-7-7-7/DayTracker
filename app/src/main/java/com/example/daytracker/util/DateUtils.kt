package com.example.daytracker.util

import com.example.daytracker.data.Category
import com.example.daytracker.data.Event
import com.example.daytracker.data.categoryType
import java.time.LocalDate
import java.time.Period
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

/**
 * For yearly events (birthdays, anniversaries) the target is the next occurrence.
 * For one-off events the target is the event date itself.
 */
fun Event.computeInfo(today: LocalDate = LocalDate.now()): EventInfo {
    val target = if (repeatsYearly && date.isBefore(today)) {
        // withYear() moves Feb 29 to Feb 28 in non-leap years
        val thisYear = date.withYear(today.year)
        if (thisYear.isBefore(today)) date.withYear(today.year + 1) else thisYear
    } else {
        date
    }
    val days = ChronoUnit.DAYS.between(today, target)
    val years = if (repeatsYearly) target.year - date.year else 0
    return EventInfo(target, days, years)
}

fun EventInfo.bigNumber(): String = if (days == 0L) "Today" else abs(days).toString()

fun EventInfo.unitLabel(): String = when {
    days == 0L -> ""
    days == 1L -> "day left"
    days > 1L -> "days left"
    days == -1L -> "day since"
    else -> "days since"
}

/** "1 yr 2 mo 5 d" for spans of a month or more, otherwise null. */
fun EventInfo.breakdown(today: LocalDate = LocalDate.now()): String? {
    val (from, to) = if (days >= 0) today to target else target to today
    val p = Period.between(from, to)
    if (p.years == 0 && p.months == 0) return null
    return buildList {
        if (p.years > 0) add("${p.years} yr")
        if (p.months > 0) add("${p.months} mo")
        if (p.days > 0) add("${p.days} d")
    }.joinToString(" ")
}

/** "Turning 27" for birthdays, "5 years" for other yearly events. */
fun Event.yearsText(info: EventInfo): String? {
    if (!repeatsYearly || info.years <= 0) return null
    return if (categoryType() == Category.BIRTHDAY) {
        "Turning ${info.years}"
    } else {
        "${info.years} year${if (info.years == 1) "" else "s"}"
    }
}

private val PRETTY: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

fun LocalDate.pretty(): String = format(PRETTY)
