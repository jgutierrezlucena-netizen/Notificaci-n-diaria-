package com.example.cloud

import androidx.annotation.Keep
import com.example.data.PaymentSchedule
import com.example.data.PaymentScheduleMode
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String? = null,
    val displayName: String? = null,
    val scheduleMode: String = PaymentScheduleMode.WEEKDAYS.name,
    val selectedWeekdays: List<Int> = PaymentSchedule.ALL_WEEKDAYS.sorted(),
    val selectedMonthDays: List<Int> = PaymentSchedule.DEFAULT_MONTH_DAYS.sorted(),
    val monthlyTargetDays: Int? = null,
    val dailyAmount: Long? = null,
    val sampleSeeded: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toPaymentSchedule(): PaymentSchedule {
        val parsedMode = runCatching { PaymentScheduleMode.valueOf(scheduleMode) }
            .getOrDefault(PaymentScheduleMode.WEEKDAYS)
        val weekdays = selectedWeekdays.filter { it in 1..7 }.toSet()
        val monthDays = selectedMonthDays.filter { it in 1..31 }.toSet()
        return PaymentSchedule(
            mode = parsedMode,
            selectedWeekdays = weekdays,
            selectedMonthDays = monthDays
        )
    }
}

@Keep
@IgnoreExtraProperties
data class PaymentDayDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateIso: String = "",
    val status: String = "PAID",
    val note: String? = null,
    val sample: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)
