package com.trackpense.app

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

object RecurrenceScheduleMath {
    fun nextMonthlyOccurrence(current: LocalDate, recurrenceDay: Int): LocalDate {
        val month = current.plusMonths(1).let { java.time.YearMonth.from(it) }
        return month.atDay(recurrenceDay.coerceIn(1, month.lengthOfMonth()))
    }

    fun nextOccurrence(current: LocalDate, frequency: String, recurrenceDay: Int): LocalDate =
        when (frequency.trim().lowercase(Locale.ROOT)) {
            "weekly" -> current.plusWeeks(1)
            "yearly", "annual", "annually" -> current.plusYears(1)
            else -> nextMonthlyOccurrence(current, recurrenceDay)
        }

    fun nextOccurrenceOnOrAfter(
        today: LocalDate,
        frequency: String,
        startDate: LocalDate,
        recurrenceDay: Int
    ): LocalDate {
        var candidate = startDate
        while (candidate.isBefore(today)) {
            candidate = nextOccurrence(candidate, frequency, recurrenceDay)
        }
        return candidate
    }
}

object WorkbookSyncValues {
    private val timeFormats = listOf(
        DateTimeFormatter.ISO_LOCAL_TIME,
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("h:mm a").toFormatter(Locale.US),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("h:mm:ss a").toFormatter(Locale.US)
    )

    fun normalizeTime(value: String, defaultValue: String): String {
        val parsed = timeFormats.firstNotNullOfOrNull { formatter ->
            runCatching { LocalTime.parse(value.trim(), formatter) }.getOrNull()
        } ?: runCatching { LocalTime.parse(defaultValue.trim()) }.getOrElse { LocalTime.of(12, 0) }
        return parsed.format(DateTimeFormatter.ofPattern("HH:mm"))
    }
}
