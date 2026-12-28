package com.neuroplanner.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class RecurrenceTest {
    private fun d(s: String) = LocalDate.parse(s)

    private fun Recurrence.series(start: String, n: Int): List<LocalDate> =
        generateSequence(firstOnOrAfter(d(start))) { nextAfter(it) }.take(n).toList()

    @Test fun everyMonday() {
        val r = Recurrence(Frequency.WEEKLY, weekdays = listOf(1))
        assertEquals(listOf(d("2026-12-28"), d("2027-01-04"), d("2027-01-11")), r.series("2026-12-27", 3))
    }

    @Test fun everyTwoWeeksOnMondayAndThursday() {
        val r = Recurrence(Frequency.WEEKLY, interval = 2, weekdays = listOf(1, 4))
        assertEquals(
            listOf(d("2026-12-28"), d("2026-12-31"), d("2027-01-11"), d("2027-01-14"), d("2027-01-25")),
            r.series("2026-12-28", 5),
        )
    }

    @Test fun lastSundayOfMonth() {
        val r = Recurrence(Frequency.MONTHLY, monthlyMode = MonthlyMode.WEEKDAY_OF_MONTH, weekOfMonth = -1, weekday = 7)
        assertEquals(
            listOf(d("2026-12-27"), d("2027-01-31"), d("2027-02-28"), d("2027-03-28")),
            r.series("2026-12-01", 4),
        )
    }

    @Test fun secondTuesdayOfMonth() {
        val r = Recurrence(Frequency.MONTHLY, monthlyMode = MonthlyMode.WEEKDAY_OF_MONTH, weekOfMonth = 2, weekday = 2)
        assertEquals(listOf(d("2027-01-12"), d("2027-02-09")), r.series("2026-12-09", 2))
    }

    @Test fun day31ClampsToShortMonths() {
        val r = Recurrence(Frequency.MONTHLY, dayOfMonth = 31)
        assertEquals(listOf(d("2027-01-31"), d("2027-02-28"), d("2027-03-31"), d("2027-04-30")), r.series("2027-01-05", 4))
    }

    @Test fun lastDayOfMonthEveryThreeMonths() {
        val r = Recurrence(Frequency.MONTHLY, interval = 3, monthlyMode = MonthlyMode.LAST_DAY)
        assertEquals(listOf(d("2027-01-31"), d("2027-04-30"), d("2027-07-31")), r.series("2027-01-10", 3))
    }

    @Test fun yearlyOnLeapDay() {
        val r = Recurrence(Frequency.YEARLY, month = 2, dayOfMonth = 29)
        assertEquals(listOf(d("2027-02-28"), d("2028-02-29")), r.series("2027-01-01", 2))
    }

    @Test fun occurrencesStopAtUntil() {
        val task = Task(
            title = "t", colorArgb = 0, deadlineEpochDay = d("2027-01-04").toEpochDay(),
            recurrence = Recurrence(Frequency.WEEKLY, weekdays = listOf(1), untilEpochDay = d("2027-01-20").toEpochDay()),
        )
        assertEquals(
            listOf(d("2027-01-04"), d("2027-01-11"), d("2027-01-18")),
            task.occurrencesIn(d("2027-01-01"), d("2027-03-01")),
        )
    }

    @Test fun defaultsFromAnchor() {
        // Sunday Dec 27, 2026 is the 4th Sunday; Jan 31, 2027 is the 5th -> "last".
        assertEquals(4, Recurrence.defaultFor(Frequency.MONTHLY, d("2026-12-27")).weekOfMonth)
        assertEquals(-1, Recurrence.defaultFor(Frequency.MONTHLY, d("2027-01-31")).weekOfMonth)
        // New rules end on Jan 1, 2077 unless changed.
        assertEquals(d("2077-01-01").toEpochDay(), Recurrence.defaultFor(Frequency.DAILY, d("2026-12-28")).untilEpochDay)
    }
}
