package com.neuroplanner.data

import java.time.LocalDate

/** Something due on a calendar day: a task, or one of its subtasks. */
sealed interface CalendarEntry {
    val full: TaskFull
    val title: String
    val done: Boolean
    val colorArgb: Int get() = full.task.colorArgb

    data class TaskItem(override val full: TaskFull) : CalendarEntry {
        override val title get() = full.task.title
        override val done get() = full.task.completed
    }

    data class SubtaskItem(override val full: TaskFull, val subtask: Subtask) : CalendarEntry {
        override val title get() = subtask.title
        override val done get() = subtask.done
    }
}

/**
 * Groups the deadlines of [tasks] and their subtasks (including future occurrences of repeating ones) by day,
 * for days in [from]..[to]. Within a day, tasks come before subtasks. Done subtasks are left out unless
 * [includeDoneSubtasks]; which tasks to pass in (and whether completed ones are included) is up to the caller.
 */
fun calendarEntries(
    tasks: List<TaskFull>,
    from: LocalDate,
    to: LocalDate,
    includeDoneSubtasks: Boolean,
): Map<LocalDate, List<CalendarEntry>> {
    val byDay = sortedMapOf<LocalDate, MutableList<CalendarEntry>>()
    tasks.forEach { full ->
        full.task.occurrencesIn(from, to).forEach { byDay.getOrPut(it) { mutableListOf() } += CalendarEntry.TaskItem(full) }
    }
    tasks.forEach { full ->
        full.sortedSubtasks.filter { includeDoneSubtasks || !it.done }.forEach { sub ->
            sub.occurrencesIn(from, to).forEach { byDay.getOrPut(it) { mutableListOf() } += CalendarEntry.SubtaskItem(full, sub) }
        }
    }
    // Tasks keep their order; subtasks follow, earliest time first (all-day last).
    val order = compareBy<CalendarEntry>({ it is CalendarEntry.SubtaskItem },
        { (it as? CalendarEntry.SubtaskItem)?.subtask?.deadlineMinutes ?: Int.MAX_VALUE })
    return byDay.mapValues { (_, list) -> list.sortedWith(order) }.toSortedMap()
}
