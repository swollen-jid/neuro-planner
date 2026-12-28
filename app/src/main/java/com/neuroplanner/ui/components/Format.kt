package com.neuroplanner.ui.components

import com.neuroplanner.data.Task
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val dateFmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
private val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

fun formatDate(date: LocalDate): String = date.format(dateFmt)

fun formatDeadline(task: Task): String =
    task.deadlineDate?.let { formatDateTime(it, task.deadlineMinutes) } ?: "no deadline"

/** "Dec 29, 2026" or "Dec 29, 2026 3:00 PM". */
fun formatDateTime(date: LocalDate, minutes: Int?): String =
    if (minutes == null) formatDate(date) else "${formatDate(date)} ${formatTime(minutes)}"

fun formatTime(minutes: Int): String = java.time.LocalTime.of(minutes / 60, minutes % 60).format(timeFmt)

/** Relative description such as "Today", "Tomorrow", "In 3 days", "2 days overdue". */
fun relativeDay(date: LocalDate, today: LocalDate = LocalDate.now()): String {
    val diff = date.toEpochDay() - today.toEpochDay()
    return when {
        diff == 0L -> "Today"
        diff == 1L -> "Tomorrow"
        diff == -1L -> "Yesterday"
        diff > 1 -> "In $diff days"
        else -> "${-diff} days overdue"
    }
}

fun reminderLabel(minutesBefore: Int): String = when {
    minutesBefore == 0 -> "at deadline"
    minutesBefore % (7 * 1440) == 0 -> plural(minutesBefore / (7 * 1440), "week") + " before"
    minutesBefore % 1440 == 0 -> plural(minutesBefore / 1440, "day") + " before"
    minutesBefore % 60 == 0 -> plural(minutesBefore / 60, "hour") + " before"
    else -> plural(minutesBefore, "minute") + " before"
}

private fun plural(n: Int, unit: String) = if (n == 1) "1 $unit" else "$n ${unit}s"

fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024))
}
