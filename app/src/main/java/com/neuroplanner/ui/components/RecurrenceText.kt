package com.neuroplanner.ui.components

import com.neuroplanner.data.Frequency
import com.neuroplanner.data.MonthlyMode
import com.neuroplanner.data.Recurrence
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

fun dayName(isoDay: Int, style: TextStyle = TextStyle.FULL): String =
    DayOfWeek.of(isoDay).getDisplayName(style, Locale.getDefault())

fun monthName(month: Int, style: TextStyle = TextStyle.FULL): String =
    Month.of(month).getDisplayName(style, Locale.getDefault())

fun ordinalWord(n: Int) = when (n) {
    1 -> "first"; 2 -> "second"; 3 -> "third"; 4 -> "fourth"; -1 -> "last"; else -> "${n}th"
}

private fun every(n: Int, unit: String) = if (n <= 1) "Every $unit" else "Every $n ${unit}s"

/** E.g. "Every month on the last Sunday", "Every 2 weeks on Mon, Thu, until Mar 1, 2027". */
fun Recurrence.describe(): String {
    val base = when (frequency) {
        Frequency.DAILY -> every(interval, "day")
        Frequency.WEEKLY -> every(interval, "week") + " on " +
            weekdays.sorted().joinToString { dayName(it, TextStyle.SHORT) }
        Frequency.MONTHLY -> every(interval, "month") + " " + when (monthlyMode) {
            MonthlyMode.DAY_OF_MONTH -> "on day $dayOfMonth"
            MonthlyMode.LAST_DAY -> "on the last day"
            MonthlyMode.WEEKDAY_OF_MONTH -> "on the ${ordinalWord(weekOfMonth)} ${dayName(weekday)}"
        }
        Frequency.YEARLY -> every(interval, "year") + " on ${monthName(month, TextStyle.SHORT)} $dayOfMonth"
    }
    return base + (untilEpochDay?.let { ", until ${formatDate(LocalDate.ofEpochDay(it))}" } ?: "")
}

fun Recurrence.shortLabel(): String = when (frequency) {
    Frequency.DAILY -> "Daily"
    Frequency.WEEKLY -> "Weekly"
    Frequency.MONTHLY -> "Monthly"
    Frequency.YEARLY -> "Yearly"
}
