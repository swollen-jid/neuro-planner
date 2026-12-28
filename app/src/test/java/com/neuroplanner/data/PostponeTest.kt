package com.neuroplanner.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class PostponeTest {
    private val now = LocalDateTime.of(2026, 12, 28, 14, 20, 37)
    private fun day(s: String) = LocalDate.parse(s).toEpochDay()
    private fun task(date: String?, minutes: Int? = null) =
        Task(title = "t", colorArgb = 0, deadlineEpochDay = date?.let(::day), deadlineMinutes = minutes)

    @Test fun overdueTaskPlusOneDayLandsTomorrow() {
        assertEquals(day("2026-12-29") to null, postponedDeadline(task("2026-12-20"), Postpone.Days(1), now))
    }

    @Test fun futureTaskMovesFromItsOwnDeadline() {
        assertEquals(day("2027-01-12") to 600, postponedDeadline(task("2027-01-05", 600), Postpone.Days(7), now))
    }

    @Test fun hoursCountFromLaterOfDeadlineAndNow() {
        // Deadline at 18:00 today -> 19:00.
        assertEquals(day("2026-12-28") to 19 * 60, postponedDeadline(task("2026-12-28", 18 * 60), Postpone.Hours(1), now))
        // Deadline already passed (09:00) -> now (14:20) + 1h.
        assertEquals(day("2026-12-28") to 15 * 60 + 20, postponedDeadline(task("2026-12-28", 9 * 60), Postpone.Hours(1), now))
    }

    @Test fun hoursCanRollIntoNextDay() {
        assertEquals(day("2026-12-29") to 60, postponedDeadline(task("2026-12-28", 22 * 60), Postpone.Hours(3), now))
    }

    @Test fun toDateKeepsTimeOfDay() {
        assertEquals(day("2027-02-01") to 510, postponedDeadline(task("2026-12-28", 510), Postpone.ToDate(LocalDate.parse("2027-02-01")), now))
    }

    @Test fun taskWithoutDeadlineGetsOne() {
        assertEquals(day("2026-12-29") to null, postponedDeadline(task(null), Postpone.Days(1), now))
    }

    // Subtasks: date only.
    @Test fun subtaskOverdueLandsTomorrow() {
        assertEquals(LocalDate.parse("2026-12-29"), postponedDate(LocalDate.parse("2026-12-01"), Postpone.Days(1), now.toLocalDate()))
    }

    @Test fun subtaskFutureMovesFromItsDate() {
        assertEquals(LocalDate.parse("2027-01-11"), postponedDate(LocalDate.parse("2027-01-04"), Postpone.Days(7), now.toLocalDate()))
    }

    @Test fun postponedWeeklyOccurrenceContinuesToNextScheduledDay() {
        // Weekly on Monday, Monday Jan 4 postponed to Wednesday Jan 6: ticking it off goes to Monday Jan 11, not Jan 18.
        val rule = Recurrence(Frequency.WEEKLY, weekdays = listOf(1))
        assertEquals(LocalDate.parse("2027-01-11"), rule.nextAfter(LocalDate.parse("2027-01-06")))
    }

    @Test fun timedSubtaskHoursMoveItsTime() {
        // Subtask due today 16:00 -> +3 hours -> 19:00 the same day.
        assertEquals(LocalDate.parse("2026-12-28") to 19 * 60,
            postponedMoment(LocalDate.parse("2026-12-28"), 16 * 60, Postpone.Hours(3), now))
    }

    @Test fun daysKeepTheSubtaskTime() {
        assertEquals(LocalDate.parse("2026-12-29") to 8 * 60,
            postponedMoment(LocalDate.parse("2026-12-20"), 8 * 60, Postpone.Days(1), now))
    }
}
