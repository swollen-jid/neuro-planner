package com.neuroplanner.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CalendarEntriesTest {
    private fun d(s: String) = LocalDate.parse(s)

    private val task = Task(id = 1, title = "Renovate", colorArgb = 0, deadlineEpochDay = d("2027-01-20").toEpochDay())
    private val weekly = Subtask(
        id = 10, taskId = 1, title = "Water plants", deadlineEpochDay = d("2027-01-04").toEpochDay(),
        recurrence = Recurrence(Frequency.WEEKLY, weekdays = listOf(1)),
    )
    private val oneOff = Subtask(id = 11, taskId = 1, title = "Buy tiles", deadlineEpochDay = d("2027-01-20").toEpochDay())
    private val doneOne = Subtask(id = 12, taskId = 1, title = "Measure", deadlineEpochDay = d("2027-01-06").toEpochDay(), done = true)
    private val noDate = Subtask(id = 13, taskId = 1, title = "Someday")
    private val full = TaskFull(task, listOf(weekly, oneOff, doneOne, noDate), emptyList(), emptyList(), emptyList())

    @Test fun subtasksAppearOnTheirDaysIncludingRepeats() {
        val map = calendarEntries(listOf(full), d("2027-01-01"), d("2027-01-31"), includeDoneSubtasks = false)
        val waterDays = map.filterValues { list -> list.any { (it as? CalendarEntry.SubtaskItem)?.subtask?.id == 10L } }.keys
        assertEquals(listOf("2027-01-04", "2027-01-11", "2027-01-18", "2027-01-25").map(::d), waterDays.toList())
        assertTrue(map.values.flatten().none { it.title == "Someday" })
    }

    @Test fun tasksComeBeforeSubtasksOnTheSameDay() {
        val map = calendarEntries(listOf(full), d("2027-01-01"), d("2027-01-31"), includeDoneSubtasks = false)
        assertEquals(listOf("Renovate", "Buy tiles"), map.getValue(d("2027-01-20")).map { it.title })
    }

    @Test fun doneSubtasksOnlyWhenRequested() {
        val hidden = calendarEntries(listOf(full), d("2027-01-01"), d("2027-01-31"), includeDoneSubtasks = false)
        val shown = calendarEntries(listOf(full), d("2027-01-01"), d("2027-01-31"), includeDoneSubtasks = true)
        assertTrue(hidden[d("2027-01-06")].isNullOrEmpty())
        assertEquals(listOf("Measure"), shown.getValue(d("2027-01-06")).map { it.title })
    }

    @Test fun subtasksOfADayAreOrderedByTime() {
        val late = Subtask(id = 20, taskId = 1, title = "Evening", deadlineEpochDay = d("2027-01-20").toEpochDay(), deadlineMinutes = 20 * 60)
        val early = Subtask(id = 21, taskId = 1, title = "Morning", deadlineEpochDay = d("2027-01-20").toEpochDay(), deadlineMinutes = 7 * 60)
        val withTimes = full.copy(subtasks = full.subtasks + late + early)
        val map = calendarEntries(listOf(withTimes), d("2027-01-01"), d("2027-01-31"), includeDoneSubtasks = false)
        assertEquals(listOf("Renovate", "Morning", "Evening", "Buy tiles"), map.getValue(d("2027-01-20")).map { it.title })
    }
}
