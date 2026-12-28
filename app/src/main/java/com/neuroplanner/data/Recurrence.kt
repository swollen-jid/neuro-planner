package com.neuroplanner.data

import androidx.room.TypeConverter
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

@Serializable
enum class Frequency { DAILY, WEEKLY, MONTHLY, YEARLY }

@Serializable
enum class MonthlyMode {
    /** e.g. "on day 15" (clamped to the month's length). */
    DAY_OF_MONTH,
    /** e.g. "on the 2nd Tuesday" or "on the last Sunday". */
    WEEKDAY_OF_MONTH,
    /** The month's last day. */
    LAST_DAY,
}

/**
 * A repeat rule. The task's deadline is always its current occurrence; completing the task
 * moves the deadline to [nextAfter] it.
 */
@Serializable
data class Recurrence(
    val frequency: Frequency,
    val interval: Int = 1,
    /** WEEKLY: ISO days of week, 1 = Monday … 7 = Sunday. */
    val weekdays: List<Int> = emptyList(),
    val monthlyMode: MonthlyMode = MonthlyMode.DAY_OF_MONTH,
    /** MONTHLY (DAY_OF_MONTH) and YEARLY. */
    val dayOfMonth: Int = 1,
    /** MONTHLY (WEEKDAY_OF_MONTH): 1–4, or -1 for the last one. */
    val weekOfMonth: Int = 1,
    /** MONTHLY (WEEKDAY_OF_MONTH): ISO day of week. */
    val weekday: Int = 1,
    /** YEARLY: 1–12. */
    val month: Int = 1,
    /** Last allowed occurrence (inclusive); null = forever. */
    val untilEpochDay: Long? = null,
) {
    private val step get() = interval.coerceAtLeast(1)
    private val days get() = weekdays.filter { it in 1..7 }.ifEmpty { listOf(1) }.distinct().sorted()

    private fun inMonth(ym: YearMonth): LocalDate = when (monthlyMode) {
        MonthlyMode.DAY_OF_MONTH -> ym.atDay(dayOfMonth.coerceIn(1, ym.lengthOfMonth()))
        MonthlyMode.LAST_DAY -> ym.atEndOfMonth()
        MonthlyMode.WEEKDAY_OF_MONTH -> ym.atDay(1).with(
            TemporalAdjusters.dayOfWeekInMonth(if (weekOfMonth == -1) -1 else weekOfMonth.coerceIn(1, 4), DayOfWeek.of(weekday))
        )
    }

    private fun inYear(year: Int): LocalDate {
        val ym = YearMonth.of(year, month.coerceIn(1, 12))
        return ym.atDay(dayOfMonth.coerceIn(1, ym.lengthOfMonth()))
    }

    /** First date matching the rule on or after [date]; used to align a freshly chosen deadline. */
    fun firstOnOrAfter(date: LocalDate): LocalDate = when (frequency) {
        Frequency.DAILY -> date
        Frequency.WEEKLY -> generateSequence(date) { it.plusDays(1) }.first { it.dayOfWeek.value in days }
        Frequency.MONTHLY -> inMonth(YearMonth.from(date)).takeIf { it >= date } ?: inMonth(YearMonth.from(date).plusMonths(1))
        Frequency.YEARLY -> inYear(date.year).takeIf { it >= date } ?: inYear(date.year + 1)
    }

    /** The occurrence following [occurrence] (which must itself match the rule). */
    fun nextAfter(occurrence: LocalDate): LocalDate = when (frequency) {
        Frequency.DAILY -> occurrence.plusDays(step.toLong())
        Frequency.WEEKLY -> {
            val dow = occurrence.dayOfWeek.value
            days.firstOrNull { it > dow }?.let { occurrence.plusDays((it - dow).toLong()) }
                ?: occurrence.minusDays((dow - 1).toLong()).plusWeeks(step.toLong()).plusDays((days.first() - 1).toLong())
        }
        Frequency.MONTHLY -> inMonth(YearMonth.from(occurrence).plusMonths(step.toLong()))
        Frequency.YEARLY -> inYear(occurrence.year + step)
    }

    fun allows(date: LocalDate) = untilEpochDay == null || date.toEpochDay() <= untilEpochDay

    companion object {
        /** Sensible defaults for [frequency], derived from the date of the first occurrence. */
        fun defaultFor(frequency: Frequency, anchor: LocalDate) = Recurrence(
            frequency = frequency,
            weekdays = listOf(anchor.dayOfWeek.value),
            dayOfMonth = anchor.dayOfMonth,
            weekOfMonth = ((anchor.dayOfMonth - 1) / 7 + 1).let { if (it >= 5) -1 else it },
            weekday = anchor.dayOfWeek.value,
            month = anchor.monthValue,
            untilEpochDay = DEFAULT_UNTIL.toEpochDay(),
        )

        /** End date given to new repeat rules (can be changed or set to "Never"). */
        val DEFAULT_UNTIL: LocalDate = LocalDate.of(2077, 1, 1)
    }
}

/** Dates in [from]..[to] on which this task falls due: its deadline plus, if recurring, later occurrences. */
fun Task.occurrencesIn(from: LocalDate, to: LocalDate): List<LocalDate> = occurrences(deadlineDate, recurrence, from, to)

/** Same as [Task.occurrencesIn], for a subtask. */
fun Subtask.occurrencesIn(from: LocalDate, to: LocalDate): List<LocalDate> = occurrences(deadlineDate, recurrence, from, to)

private fun occurrences(start: LocalDate?, rule: Recurrence?, from: LocalDate, to: LocalDate): List<LocalDate> {
    val first: LocalDate = start ?: return emptyList()
    if (rule == null) return if (first in from..to) listOf(first) else emptyList()
    val out = mutableListOf<LocalDate>()
    var d: LocalDate = first
    var guard = 0
    while (d <= to && rule.allows(d) && guard++ < 2000) {
        if (d >= from) out += d
        d = rule.nextAfter(d)
    }
    return out
}

val RecurrenceJson = Json { ignoreUnknownKeys = true }

fun Recurrence.encode(): String = RecurrenceJson.encodeToString(Recurrence.serializer(), this)
fun decodeRecurrence(s: String?): Recurrence? =
    s?.let { runCatching { RecurrenceJson.decodeFromString(Recurrence.serializer(), it) }.getOrNull() }

class Converters {
    @TypeConverter fun fromRecurrence(r: Recurrence?): String? = r?.encode()
    @TypeConverter fun toRecurrence(s: String?): Recurrence? = decodeRecurrence(s)
}
