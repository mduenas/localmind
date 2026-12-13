package com.markduenas.localmind.ui.calendar

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

class CalendarDatesTest {

    @Test
    fun nextMonthStartIsFirstOfFollowingMonth() {
        assertEquals(LocalDate(2026, 7, 1), LocalDate(2026, 6, 30).nextMonthStart())
        assertEquals(LocalDate(2026, 2, 1), LocalDate(2026, 1, 31).nextMonthStart())
    }

    @Test
    fun nextMonthStartWrapsToJanuary() {
        assertEquals(LocalDate(2027, 1, 1), LocalDate(2026, 12, 15).nextMonthStart())
    }

    @Test
    fun prevMonthStartIsFirstOfPreviousMonth() {
        assertEquals(LocalDate(2026, 2, 1), LocalDate(2026, 3, 31).prevMonthStart())
    }

    @Test
    fun prevMonthStartWrapsToDecember() {
        assertEquals(LocalDate(2025, 12, 1), LocalDate(2026, 1, 1).prevMonthStart())
    }

    @Test
    fun monthEndIsLastDayOfMonth() {
        assertEquals(LocalDate(2026, 1, 31), LocalDate(2026, 1, 1).monthEnd())
        assertEquals(LocalDate(2026, 4, 30), LocalDate(2026, 4, 1).monthEnd())
        assertEquals(LocalDate(2026, 12, 31), LocalDate(2026, 12, 1).monthEnd())
    }

    @Test
    fun monthEndHandlesFebruaryInLeapAndCommonYears() {
        assertEquals(LocalDate(2026, 2, 28), LocalDate(2026, 2, 1).monthEnd())
        assertEquals(LocalDate(2028, 2, 29), LocalDate(2028, 2, 1).monthEnd())
    }

    @Test
    fun weekStartIsPrecedingSunday() {
        // 2026-12-10 is a Thursday; its week starts Sunday 2026-12-06.
        assertEquals(DayOfWeek.THURSDAY, LocalDate(2026, 12, 10).dayOfWeek)
        assertEquals(LocalDate(2026, 12, 6), LocalDate(2026, 12, 10).weekStart())
        assertEquals(LocalDate(2026, 12, 6), LocalDate(2026, 12, 12).weekStart()) // Saturday
        assertEquals(LocalDate(2026, 12, 6), LocalDate(2026, 12, 7).weekStart()) // Monday
    }

    @Test
    fun weekStartOfSundayIsSameDay() {
        assertEquals(LocalDate(2026, 12, 6), LocalDate(2026, 12, 6).weekStart())
    }

    @Test
    fun weekStartCrossesMonthAndYear() {
        // 2027-01-01 is a Friday; its week starts Sunday 2026-12-27.
        assertEquals(LocalDate(2026, 12, 27), LocalDate(2027, 1, 1).weekStart())
    }
}
