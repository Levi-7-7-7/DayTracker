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
