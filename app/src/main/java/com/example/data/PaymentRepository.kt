package com.example.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class PaymentRepository(
    private val context: Context,
    private val dao: PaymentDao
) {
    val allEntriesFlow: Flow<List<PaymentDayEntity>> = dao.observeAll()

    private val receiptsDir: File by lazy {
        File(context.filesDir, "receipts").apply { mkdirs() }
    }

    suspend fun getEntry(dateIso: String): PaymentDayEntity? = dao.getByDate(dateIso)

    suspend fun setStatus(dateIso: String, status: PaymentStatus) {
        val existing = dao.getByDate(dateIso)
        val entry = PaymentDayEntity(
            dateIso = dateIso,
            status = status.name,
            receiptPath = existing?.receiptPath,
            note = existing?.note,
            isSample = false,
            updatedAt = System.currentTimeMillis()
        )
        dao.upsert(entry)
    }

    suspend fun clearDay(dateIso: String) {
        val existing = dao.getByDate(dateIso)
        existing?.receiptPath?.let { deleteReceiptFileSafe(it) }
        dao.deleteByDate(dateIso)
    }

    suspend fun updateNote(dateIso: String, note: String?) {
        val existing = dao.getByDate(dateIso)
        val cleanNote = note?.trim()?.ifEmpty { null }
        val entry = existing?.copy(
            note = cleanNote,
            isSample = false,
            updatedAt = System.currentTimeMillis()
        ) ?: PaymentDayEntity(
            dateIso = dateIso,
            status = PaymentStatus.PAID.name,
            note = cleanNote,
            isSample = false,
            updatedAt = System.currentTimeMillis()
        )
        dao.upsert(entry)
    }

    suspend fun saveReceiptFromUri(dateIso: String, uri: Uri): String? = withContext(Dispatchers.IO) {
        // Sanitize dateIso to strict digits and hyphens for safe file naming
        val safeName = dateIso.replace(Regex("[^0-9\\-]"), "")
        if (safeName.isEmpty()) return@withContext null

        val destFile = File(receiptsDir, "receipt_${safeName}_${System.currentTimeMillis()}.jpg")
        val canonicalBase = receiptsDir.canonicalPath + File.separator
        if (!destFile.canonicalPath.startsWith(canonicalBase)) return@withContext null

        return@withContext runCatching {
            val input = context.contentResolver.openInputStream(uri) ?: return@runCatching null
            input.use { stream ->
                FileOutputStream(destFile).use { out ->
                    stream.copyTo(out)
                }
            }
            val existing = dao.getByDate(dateIso)
            // Delete previous receipt file if replacing
            existing?.receiptPath?.let { deleteReceiptFileSafe(it) }

            val updated = PaymentDayEntity(
                dateIso = dateIso,
                status = existing?.status ?: PaymentStatus.PAID.name,
                receiptPath = destFile.absolutePath,
                note = existing?.note,
                isSample = false,
                updatedAt = System.currentTimeMillis()
            )
            dao.upsert(updated)
            destFile.absolutePath
        }.getOrNull()
    }

    suspend fun removeReceipt(dateIso: String) = withContext(Dispatchers.IO) {
        val existing = dao.getByDate(dateIso) ?: return@withContext
        existing.receiptPath?.let { deleteReceiptFileSafe(it) }
        dao.upsert(existing.copy(receiptPath = null, isSample = false, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteSampleEntries() {
        dao.deleteSampleEntries()
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        dao.deleteAll()
        receiptsDir.listFiles()?.forEach { file ->
            if (file.isFile) file.delete()
        }
    }

    suspend fun clearLocalOnly() = withContext(Dispatchers.IO) {
        dao.deleteAll()
    }

    suspend fun replaceFromCloud(
        remoteEntries: List<com.example.cloud.PaymentDayDoc>,
        preserveReceipts: Boolean
    ) = withContext(Dispatchers.IO) {
        val existingByDate = if (preserveReceipts) {
            dao.observeAll().first().associateBy { it.dateIso }
        } else {
            emptyMap()
        }
        val merged = remoteEntries.map { remote ->
            val localReceipt = existingByDate[remote.dateIso]?.receiptPath
            PaymentDayEntity(
                dateIso = remote.dateIso,
                status = remote.status,
                receiptPath = localReceipt,
                note = remote.note,
                isSample = remote.sample,
                updatedAt = remote.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
            )
        }
        dao.deleteAll()
        if (merged.isNotEmpty()) {
            dao.upsertAll(merged)
        }
    }

    fun buildSampleEntriesForCurrentMonth(): List<PaymentDayEntity> {
        val today = DateUtils.today()
        val yearMonth = YearMonthKey(today.year, today.month)
        val lastPastDay = today.day - 1
        if (lastPastDay <= 0) return emptyList()

        val entries = mutableListOf<PaymentDayEntity>()
        for (day in 1..lastPastDay) {
            val dateKey = DateKey(yearMonth.year, yearMonth.month, day)
            val daysAgo = today.day - day
            // Match the screenshot rhythm: recent 5-day paid streak, a couple unpaid days earlier
            val status: PaymentStatus? = when {
                daysAgo in 1..5 -> PaymentStatus.PAID
                daysAgo == 6 -> PaymentStatus.UNPAID
                daysAgo in 7..12 -> PaymentStatus.PAID
                daysAgo in 13..14 -> PaymentStatus.UNPAID
                daysAgo == 17 -> null
                else -> PaymentStatus.PAID
            }
            if (status != null) {
                entries.add(
                    PaymentDayEntity(
                        dateIso = dateKey.toIsoString(),
                        status = status.name,
                        isSample = true
                    )
                )
            }
        }
        return entries
    }

    suspend fun seedSampleDataForCurrentMonth() {
        val entries = buildSampleEntriesForCurrentMonth()
        if (entries.isNotEmpty()) {
            dao.upsertAll(entries)
        }
    }

    private fun deleteReceiptFileSafe(path: String) {
        runCatching {
            val file = File(path)
            val canonicalBase = receiptsDir.canonicalPath + File.separator
            if (file.canonicalPath.startsWith(canonicalBase) && file.exists()) {
                file.delete()
            }
        }
    }
}
