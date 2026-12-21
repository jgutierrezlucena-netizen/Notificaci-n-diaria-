package com.example.cloud

import com.example.data.PaymentDayEntity
import com.example.data.PaymentSchedule
import com.example.data.PaymentStatus
import com.example.data.UserPreferences
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    private val dateRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    fun observeUserProfile(uid: String): Flow<UserProfileDoc?> {
        val path = "users/$uid"
        return db.collection("users").document(uid)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(
                    UserProfileDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                if (error is CancellationException && error !is FirebaseFirestoreException) {
                    throw error
                }
                FirestoreErrorHandler.handleFirestoreError(error, OperationType.GET, path, auth)
                emit(null)
            }
    }

    fun observePaymentDays(uid: String): Flow<List<PaymentDayDoc>> {
        val path = "users/$uid/paymentDays"
        return db.collection("users").document(uid).collection("paymentDays")
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(
                        PaymentDayDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }
            .catch { error ->
                if (error is CancellationException && error !is FirebaseFirestoreException) {
                    throw error
                }
                FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, path, auth)
                emit(emptyList())
            }
    }

    suspend fun ensureUserInitialized(
        uid: String,
        email: String?,
        displayName: String?,
        localPrefs: UserPreferences,
        localEntriesToMigrate: List<PaymentDayEntity>,
        sampleEntries: List<PaymentDayEntity>
    ): Result<UserProfileDoc?> {
        val userPath = "users/$uid"
        val userRef = db.collection("users").document(uid)
        val daysRef = userRef.collection("paymentDays")
        return try {
            val userSnap = userRef.get().await()
            val cleanEmail = email?.trim()?.take(254)?.ifEmpty { null }
            val cleanName = displayName?.trim()?.take(120)?.ifEmpty { null }

            if (!userSnap.exists()) {
                val realLocal = localEntriesToMigrate.filter { !it.isSample && dateRegex.matches(it.dateIso) }
                val entriesToSeed = if (realLocal.isNotEmpty()) realLocal else sampleEntries.filter { dateRegex.matches(it.dateIso) }
                val shouldSeedSample = realLocal.isEmpty() && entriesToSeed.isNotEmpty()

                val profileMap = hashMapOf<String, Any?>(
                    "userId" to uid,
                    "email" to cleanEmail,
                    "displayName" to cleanName,
                    "scheduleMode" to localPrefs.paymentSchedule.mode.name,
                    "selectedWeekdays" to localPrefs.paymentSchedule.selectedWeekdays.filter { it in 1..7 }.sorted().take(7),
                    "selectedMonthDays" to localPrefs.paymentSchedule.selectedMonthDays.filter { it in 1..31 }.sorted().take(31),
                    "monthlyTargetDays" to localPrefs.monthlyTargetDays?.coerceIn(1, 31),
                    "dailyAmount" to localPrefs.dailyAmount?.takeIf { it > 0L }?.coerceAtMost(1_000_000_000L),
                    "sampleSeeded" to shouldSeedSample,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }

                val remoteEmpty = daysRef.limit(1).get().await().isEmpty
                val batch = db.batch()
                batch.set(userRef, profileMap)
                if (remoteEmpty && entriesToSeed.isNotEmpty()) {
                    entriesToSeed.take(400).forEach { entry ->
                        val docRef = daysRef.document(entry.dateIso)
                        val cleanNote = entry.note?.trim()?.take(300)?.ifEmpty { null }
                        val dayMap = hashMapOf<String, Any?>(
                            "userId" to uid,
                            "dateIso" to entry.dateIso,
                            "status" to if (entry.status == PaymentStatus.PAID.name) PaymentStatus.PAID.name else PaymentStatus.UNPAID.name,
                            "note" to cleanNote,
                            "sample" to entry.isSample,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                        batch.set(docRef, dayMap)
                    }
                }
                batch.commit().await()
                Result.success(
                    userRef.get().await().toObject(
                        UserProfileDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                )
            } else {
                val existingProfile = userSnap.toObject(
                    UserProfileDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                val updates = hashMapOf<String, Any>()
                if (cleanEmail != null && cleanEmail != existingProfile?.email) {
                    updates["email"] = cleanEmail
                }
                if (cleanName != null && cleanName != existingProfile?.displayName) {
                    updates["displayName"] = cleanName
                }
                if (updates.isNotEmpty()) {
                    updates["updatedAt"] = FieldValue.serverTimestamp()
                    userRef.update(updates).await()
                }
                Result.success(existingProfile)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, userPath, auth))
        }
    }

    suspend fun updateScheduleAndQuota(
        uid: String,
        schedule: PaymentSchedule,
        monthlyTargetDays: Int?,
        dailyAmount: Long?
    ): Result<Unit> {
        val userPath = "users/$uid"
        val userRef = db.collection("users").document(uid)
        return try {
            val snap = userRef.get().await()
            val cleanWeekdays = schedule.selectedWeekdays.filter { it in 1..7 }.sorted().take(7)
            val cleanMonthDays = schedule.selectedMonthDays.filter { it in 1..31 }.sorted().take(31)
            val cleanTarget = monthlyTargetDays?.coerceIn(1, 31)
            val cleanAmount = dailyAmount?.takeIf { it > 0L }?.coerceAtMost(1_000_000_000L)

            if (!snap.exists()) {
                val createMap = hashMapOf<String, Any?>(
                    "userId" to uid,
                    "scheduleMode" to schedule.mode.name,
                    "selectedWeekdays" to cleanWeekdays,
                    "selectedMonthDays" to cleanMonthDays,
                    "monthlyTargetDays" to cleanTarget,
                    "dailyAmount" to cleanAmount,
                    "sampleSeeded" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userRef.set(createMap).await()
            } else {
                val updateMap = hashMapOf<String, Any>(
                    "scheduleMode" to schedule.mode.name,
                    "selectedWeekdays" to cleanWeekdays,
                    "selectedMonthDays" to cleanMonthDays,
                    "monthlyTargetDays" to (cleanTarget ?: FieldValue.delete()),
                    "dailyAmount" to (cleanAmount ?: FieldValue.delete()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, userPath, auth))
        }
    }

    suspend fun upsertPaymentDay(
        uid: String,
        dateIso: String,
        status: PaymentStatus,
        note: String?,
        sample: Boolean
    ): Result<Unit> {
        if (!dateRegex.matches(dateIso)) {
            return Result.failure(IllegalArgumentException("Formato de fecha inválido: $dateIso"))
        }
        val path = "users/$uid/paymentDays/$dateIso"
        val docRef = db.collection("users").document(uid).collection("paymentDays").document(dateIso)
        return try {
            val cleanNote = note?.trim()?.take(300)?.ifEmpty { null }
            val existing = docRef.get().await()
            if (existing.exists()) {
                val updateMap = hashMapOf<String, Any>(
                    "status" to status.name,
                    "note" to (cleanNote ?: FieldValue.delete()),
                    "sample" to sample,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updateMap).await()
            } else {
                val createMap = hashMapOf<String, Any?>(
                    "userId" to uid,
                    "dateIso" to dateIso,
                    "status" to status.name,
                    "note" to cleanNote,
                    "sample" to sample,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(createMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path, auth))
        }
    }

    suspend fun deletePaymentDay(uid: String, dateIso: String): Result<Unit> {
        if (!dateRegex.matches(dateIso)) return Result.success(Unit)
        val path = "users/$uid/paymentDays/$dateIso"
        return try {
            db.collection("users").document(uid).collection("paymentDays").document(dateIso)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path, auth))
        }
    }

    suspend fun deleteSamplePaymentDays(uid: String): Result<Unit> {
        val path = "users/$uid/paymentDays"
        return try {
            val snap = db.collection("users").document(uid).collection("paymentDays")
                .whereEqualTo("sample", true)
                .get()
                .await()
            val docs = snap.documents
            for (chunk in docs.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path, auth))
        }
    }

    suspend fun deleteAllPaymentDays(uid: String): Result<Unit> {
        val path = "users/$uid/paymentDays"
        return try {
            val snap = db.collection("users").document(uid).collection("paymentDays")
                .get()
                .await()
            val docs = snap.documents
            for (chunk in docs.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path, auth))
        }
    }
}
