package com.example

import com.example.data.DateKey
import com.example.data.DateUtils
import com.example.data.PaymentSchedule
import com.example.data.PaymentScheduleMode
import com.example.data.YearMonthKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentScheduleTest {

    @Test
    fun `isoWeekday maps December 2026 dates accurately`() {
        // 2026-12-01 is Tuesday (2), 2026-12-06 is Sunday (7), 2026-12-07 is Monday (1)
        assertEquals(2, DateUtils.isoWeekday(DateKey(2026, 12, 1)))
        assertEquals(7, DateUtils.isoWeekday(DateKey(2026, 12, 6)))
        assertEquals(1, DateUtils.isoWeekday(DateKey(2026, 12, 7)))
    }

    @Test
    fun `weekday schedule counts only matching days in month`() {
        val schedule = PaymentSchedule(
            mode = PaymentScheduleMode.WEEKDAYS,
            selectedWeekdays = PaymentSchedule.MON_TO_FRI
        )
        val dec2026 = YearMonthKey(2026, 12)
        // Dec 2026 has 31 days starting Tuesday: 4 full weeks (20) + Tue, Wed, Thu = 23 weekdays
        assertEquals(23, schedule.scheduledDaysCountInMonth(dec2026))
        assertTrue(schedule.isPaymentDay(DateKey(2026, 12, 1)))
        assertFalse(schedule.isPaymentDay(DateKey(2026, 12, 5)))
        assertFalse(schedule.isEveryDay)
    }

    @Test
    fun `month days schedule handles short months safely`() {
        val schedule = PaymentSchedule(
            mode = PaymentScheduleMode.MONTH_DAYS,
            selectedMonthDays = setOf(1, 15, 30)
        )
        assertEquals(3, schedule.scheduledDaysCountInMonth(YearMonthKey(2026, 12)))
        assertEquals(2, schedule.scheduledDaysCountInMonth(YearMonthKey(2026, 2)))
        assertTrue(schedule.isPaymentDay(DateKey(2026, 12, 15)))
        assertFalse(schedule.isPaymentDay(DateKey(2026, 12, 16)))
    }
}
