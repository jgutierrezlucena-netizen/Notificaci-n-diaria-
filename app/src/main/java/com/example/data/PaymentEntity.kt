package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class PaymentStatus {
    PAID,
    UNPAID
}

@Entity(tableName = "payment_days")
data class PaymentDayEntity(
    @PrimaryKey val dateIso: String, // yyyy-MM-dd
    val status: String, // "PAID" or "UNPAID"
    val receiptPath: String? = null,
    val note: String? = null,
    val isSample: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val paymentStatus: PaymentStatus
        get() = if (status == PaymentStatus.PAID.name) PaymentStatus.PAID else PaymentStatus.UNPAID
}
