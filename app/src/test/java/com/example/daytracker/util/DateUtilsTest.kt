package com.example.daytracker.util

import com.example.daytracker.data.Event
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DateUtilsTest {
    private val leapBirthday = Event(title = "Leap", date = LocalDate.of(2000, 2, 29), repeatsYearly = true)

    private fun info(today: String) = leapBirthday.computeInfo(LocalDate.parse(today))

    @Test fun nonLeapYear_fallsOnFeb28() {
        val i = info("2027-02-27")
        assertEquals(LocalDate.of(2027, 2, 28), i.target)
        assertEquals(1L, i.days)
        assertEquals(27, i.years)
    }

    @Test fun nonLeapYear_todayIsFeb28() {
        val i = info("2027-02-28")
        assertEquals(0L, i.days)
        assertEquals(27, i.years)
    }

    @Test fun afterFeb28InNonLeapYear_nextIsLeapDay() {
        val i = info("2027-03-01")
        assertEquals(LocalDate.of(2028, 2, 29), i.target)
        assertEquals(28, i.years)
    }

    @Test fun leapYear_staysOnFeb29() {
        val i = info("2028-02-28")
        assertEquals(LocalDate.of(2028, 2, 29), i.target)
        assertEquals(1L, i.days)
    }

    @Test fun afterLeapDay_nextYearIsFeb28() {
        val i = info("2028-03-01")
        assertEquals(LocalDate.of(2029, 2, 28), i.target)
        assertEquals(29, i.years)
    }

    @Test fun century_nonLeapYear2100() {
        assertEquals(LocalDate.of(2100, 2, 28), LocalDate.of(2000, 2, 29).inYear(2100))
    }

    @Test fun ordinaryDate_unaffected() {
        assertFalse(LocalDate.of(2000, 3, 1).isLeapDay())
        assertTrue(LocalDate.of(2000, 2, 29).isLeapDay())
        assertEquals(LocalDate.of(2027, 3, 1), LocalDate.of(2000, 3, 1).inYear(2027))
    }
}
