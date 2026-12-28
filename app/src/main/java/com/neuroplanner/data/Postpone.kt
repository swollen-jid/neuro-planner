package com.neuroplanner.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** How far to push a task's deadline. */
sealed interface Postpone {
    data class Hours(val hours: Int) : Postpone
    data class Days(val days: Int) : Postpone
    /** Move to a specific day, keeping the deadline's time of day. */
    data class ToDate(val date: LocalDate) : Postpone
}

/**
 * The deadline (epoch day, minutes-of-day) after postponing [task]. Relative amounts count from the later of
 * the current deadline and [now], so postponing never moves a deadline earlier and an overdue task
 * postponed by a day lands tomorrow.
 */
fun postponedDeadline(task: Task, by: Postpone, now: LocalDateTime): Pair<Long, Int?> =
    postponedMoment(task.deadlineDate, task.deadlineMinutes, by, now).let { (d, m) -> d.toEpochDay() to m }

/** Same rules for any date + optional time (tasks and subtasks). */
fun postponedMoment(date: LocalDate?, minutes: Int?, by: Postpone, now: LocalDateTime): Pair<LocalDate, Int?> {
    val today = now.toLocalDate()
    return when (by) {
        is Postpone.Days -> postponedDate(date, by, today) to minutes
        is Postpone.Hours -> {
            val nowMinute = now.truncatedTo(ChronoUnit.MINUTES)
            // An all-day deadline has no time to move: count from now.
            val deadline = if (date != null && minutes != null) date.atTime(minutes / 60, minutes % 60) else null
            val result = maxOf(deadline ?: nowMinute, nowMinute).plusHours(by.hours.toLong())
            result.toLocalDate() to (result.hour * 60 + result.minute)
        }
        is Postpone.ToDate -> by.date to minutes
    }
}

/**
 * Date-only version, used for subtasks (which have no time): days count from the later of [deadline] and
 * [today]. Hours are treated as days rounded up, as there is no time to move.
 */
fun postponedDate(deadline: LocalDate?, by: Postpone, today: LocalDate): LocalDate = when (by) {
    is Postpone.Days -> maxOf(deadline ?: today, today).plusDays(by.days.toLong())
    is Postpone.Hours -> maxOf(deadline ?: today, today).plusDays(((by.hours + 23) / 24).toLong())
    is Postpone.ToDate -> by.date
}
