package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payment_days ORDER BY dateIso ASC")
    fun observeAll(): Flow<List<PaymentDayEntity>>

    @Query("SELECT * FROM payment_days WHERE dateIso = :dateIso LIMIT 1")
    suspend fun getByDate(dateIso: String): PaymentDayEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: PaymentDayEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<PaymentDayEntity>)

    @Query("DELETE FROM payment_days WHERE dateIso = :dateIso")
    suspend fun deleteByDate(dateIso: String)

    @Query("DELETE FROM payment_days WHERE isSample = 1")
    suspend fun deleteSampleEntries()

    @Query("DELETE FROM payment_days")
    suspend fun deleteAll()
}
