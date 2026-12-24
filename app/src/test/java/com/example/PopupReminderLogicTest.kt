package com.example

import com.example.data.DateKey
import com.example.data.DateUtils
import com.example.data.PaymentDayEntity
import com.example.data.PaymentSchedule
import com.example.data.PaymentStatus
import com.example.ui.PagoDiarioViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class PopupReminderLogicTest {

    private val today = DateKey(2026, 12, 24)
    private val yesterday = DateKey(2026, 12, 23)
    private val schedule = PaymentSchedule()

    @Test
    fun `before noon with yesterday already marked does not prompt for today`() {
        val entries = mapOf(
            yesterday.toIsoString() to PaymentDayEntity(
                dateIso = yesterday.toIsoString(),
                status = PaymentStatus.PAID.name
            )
        )
        val target = PagoDiarioViewModel.resolvePopupTargetDate(
            today = today,
            hourOfDay = 10,
            schedule = schedule,
            entriesMap = entries,
            popupPromptEnabled = true,
            dismissedDates = emptySet(),
            forcedDate = null
        )
        assertNull(target)
    }

    @Test
    fun `before noon with yesterday unmarked prompts for yesterday`() {
        val target = PagoDiarioViewModel.resolvePopupTargetDate(
            today = today,
            hourOfDay = 10,
            schedule = schedule,
            entriesMap = emptyMap(),
            popupPromptEnabled = true,
            dismissedDates = emptySet(),
            forcedDate = null
        )
        assertEquals(yesterday, target)
    }

    @Test
    fun `at or after noon updates popup to prompt for today once yesterday is resolved`() {
        val entries = mapOf(
            yesterday.toIsoString() to PaymentDayEntity(
                dateIso = yesterday.toIsoString(),
                status = PaymentStatus.PAID.name
            )
        )
        val atNoon = PagoDiarioViewModel.resolvePopupTargetDate(
            today = today,
            hourOfDay = 12,
            schedule = schedule,
            entriesMap = entries,
            popupPromptEnabled = true,
            dismissedDates = emptySet(),
            forcedDate = null
        )
        assertEquals(today, atNoon)

        val dismissedYesterday = PagoDiarioViewModel.resolvePopupTargetDate(
            today = today,
            hourOfDay = 14,
            schedule = schedule,
            entriesMap = emptyMap(),
            popupPromptEnabled = true,
            dismissedDates = setOf(yesterday.toIsoString()),
            forcedDate = null
        )
        assertEquals(today, dismissedYesterday)
    }

    @Test
    fun `millisUntilNextNoonOrMidnight targets noon in morning and midnight in afternoon`() {
        val morning = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 24, 11, 59, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val waitToNoon = DateUtils.millisUntilNextNoonOrMidnight(morning)
        assertTrue(waitToNoon in 60_000L..61_000L)

        val evening = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 24, 23, 59, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val waitToMidnight = DateUtils.millisUntilNextNoonOrMidnight(evening)
        assertTrue(waitToMidnight in 60_000L..61_000L)
    }
}
