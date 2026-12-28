package com.trackpense.app

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class RecurrenceScheduleMathTest {
    @Test
    fun weeklyScheduleAdvancesSevenDays() {
        assertEquals(
            LocalDate.parse("2026-12-28"),
            RecurrenceScheduleMath.nextOccurrence(LocalDate.parse("2026-12-21"), "weekly", 21)
        )
    }

    @Test
    fun monthlyScheduleClampsToLastDayOfShortMonth() {
        assertEquals(
            LocalDate.parse("2027-02-28"),
            RecurrenceScheduleMath.nextOccurrence(LocalDate.parse("2027-01-31"), "monthly", 31)
        )
    }

    @Test
    fun yearlyScheduleAdvancesOneYear() {
        assertEquals(
            LocalDate.parse("2027-12-28"),
            RecurrenceScheduleMath.nextOccurrence(LocalDate.parse("2026-12-28"), "yearly", 28)
        )
    }

    @Test
    fun leapDayYearlyScheduleReturnsToFebruaryTwentyNinthWhenPossible() {
        assertEquals(
            LocalDate.parse("2028-02-29"),
            RecurrenceScheduleMath.nextOccurrence(LocalDate.parse("2027-02-28"), "yearly", 29, 2)
        )
    }

    @Test
    fun catchUpSkipsPastDatesAndReturnsNextValidOccurrence() {
        assertEquals(
            LocalDate.parse("2027-01-04"),
            RecurrenceScheduleMath.nextOccurrenceOnOrAfter(
                LocalDate.parse("2027-01-03"),
                "weekly",
                LocalDate.parse("2026-12-21"),
                21
            )
        )
    }

    @Test
    fun workbookTimeAccepts24HourAndAmPmFormats() {
        assertEquals("14:35", WorkbookSyncValues.normalizeTime("14:35:00", "09:00"))
        assertEquals("14:35", WorkbookSyncValues.normalizeTime("2:35 PM", "09:00"))
    }

    @Test
    fun legacyWorkbookMissingTimeUsesSafeDefault() {
        assertEquals("09:00", WorkbookSyncValues.normalizeTime("", "09:00"))
    }
}
