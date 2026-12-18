package com.example.daytracker.widget

import com.example.daytracker.data.Category
import com.example.daytracker.data.Event
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetPickerTest {
    private val today = LocalDate.of(2026, 12, 18)

    private fun birthday(title: String, date: String) =
        Event(title = title, date = LocalDate.parse(date), repeatsYearly = true, category = Category.BIRTHDAY.name)

    private fun habit(title: String, startedOn: String) =
        Event(title = title, date = LocalDate.parse(startedOn), category = Category.HABIT.name)

    private fun goal(title: String, date: String) =
        Event(title = title, date = LocalDate.parse(date), category = Category.GOAL.name)

    @Test fun noEvents_returnsNull() {
        assertNull(pickWidgetEvent(emptyList(), today))
    }

    @Test fun soonestUpcomingWins() {
        val pick = pickWidgetEvent(
            listOf(birthday("Later", "1990-06-01"), birthday("Soon", "1990-12-25"), goal("Far", "2027-12-01")),
            today
        )!!
        assertEquals("Soon", pick.event.title)
        assertEquals(WidgetKind.NEXT_UP, pick.kind)
    }

    @Test fun upcomingBeatsALongerRunningHabit() {
        val pick = pickWidgetEvent(listOf(habit("Run", "2020-01-01"), goal("Trip", "2027-01-05")), today)!!
        assertEquals("Trip", pick.event.title)
        assertEquals(WidgetKind.NEXT_UP, pick.kind)
    }

    @Test fun withNothingUpcoming_longestRunningWins() {
        val pick = pickWidgetEvent(listOf(habit("Short", "2026-12-01"), habit("Long", "2025-01-01")), today)!!
        assertEquals("Long", pick.event.title)
        assertEquals(WidgetKind.LONGEST_RUNNING, pick.kind)
    }

    @Test fun habitStartedToday_countsAsRunning_notUpcoming() {
        val pick = pickWidgetEvent(listOf(habit("Today", "2026-12-18")), today)!!
        assertEquals(WidgetKind.LONGEST_RUNNING, pick.kind)
    }

    @Test fun eventHappeningToday_isStillNextUp() {
        val pick = pickWidgetEvent(listOf(goal("Exam", "2026-12-18"), habit("Run", "2025-01-01")), today)!!
        assertEquals("Exam", pick.event.title)
        assertEquals(WidgetKind.NEXT_UP, pick.kind)
    }
}
