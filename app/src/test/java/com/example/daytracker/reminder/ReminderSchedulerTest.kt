package com.example.daytracker.reminder

import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderSchedulerTest {
    private val nine = LocalTime.of(9, 0)

    @Test fun beforeReminderTime_runsToday() {
        assertEquals(LocalDateTime.of(2027, 5, 1, 9, 0), nextRunAfter(LocalDateTime.of(2027, 5, 1, 7, 30), nine))
    }

    @Test fun afterReminderTime_runsTomorrow() {
        assertEquals(LocalDateTime.of(2027, 5, 2, 9, 0), nextRunAfter(LocalDateTime.of(2027, 5, 1, 9, 0, 5), nine))
    }

    @Test fun exactlyAtReminderTime_runsTomorrow() {
        assertEquals(LocalDateTime.of(2027, 5, 2, 9, 0), nextRunAfter(LocalDateTime.of(2027, 5, 1, 9, 0), nine))
    }

    @Test fun acrossMonthEnd() {
        assertEquals(LocalDateTime.of(2027, 3, 1, 21, 15), nextRunAfter(LocalDateTime.of(2027, 2, 28, 22, 0), LocalTime.of(21, 15)))
    }
}

class ReminderTimingTest {
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)
    private fun dt(h: Int, m: Int = 0, s: Int = 0) = LocalDateTime.of(2027, 5, 1, h, m, s)
    private val day = java.time.LocalDate.of(2027, 5, 1)

    @Test fun wakeUp_picksEarliestOfSeveralTimes() {
        assertEquals(dt(8, 30), nextWakeUp(dt(7), listOf(t(21), t(8, 30), t(12)), t(9)))
    }

    @Test fun wakeUp_skipsTimesAlreadyPassedToday() {
        assertEquals(dt(21), nextWakeUp(dt(10), listOf(t(8), t(21)), t(9)))
    }

    @Test fun wakeUp_noReminders_usesFallback() {
        assertEquals(LocalDateTime.of(2027, 5, 2, 9, 0), nextWakeUp(dt(10), emptyList(), t(9)))
    }

    @Test fun due_insideWindow() {
        assertEquals(true, isDue(t(14), day, dt(9, 0, 3), dt(14, 0, 2)))
    }

    @Test fun due_alreadyHandledByPreviousRun() {
        assertEquals(false, isDue(t(9), day, dt(9, 0, 3), dt(14, 0, 2)))
    }

    @Test fun due_notYetReached() {
        assertEquals(false, isDue(t(21), day, dt(9, 0, 3), dt(14, 0, 2)))
    }

    @Test fun due_delayedRunStillCatchesUp() {
        assertEquals(true, isDue(t(9), day, day.atStartOfDay().minusSeconds(1), dt(11, 30)))
    }
}
