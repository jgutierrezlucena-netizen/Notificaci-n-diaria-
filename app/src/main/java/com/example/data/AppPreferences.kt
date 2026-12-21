package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "pagodiario_prefs")

enum class LockType {
    NONE,
    PIN,
    PASSWORD
}

data class ReminderSettings(
    val enabled: Boolean = true,
    val firstHour: Int = 20,
    val firstMinute: Int = 0,
    val secondEnabled: Boolean = true,
    val secondHour: Int = 9,
    val secondMinute: Int = 0,
    val soundEnabled: Boolean = true,
    val popupPromptEnabled: Boolean = true
)

data class SecuritySettings(
    val lockType: LockType = LockType.NONE,
    val credentialHash: String = "",
    val credentialSalt: String = "",
    val biometricEnabled: Boolean = false,
    val autoLockEnabled: Boolean = true,
    val failedAttempts: Int = 0,
    val lockoutUntilMillis: Long = 0L
) {
    val isLockActive: Boolean
        get() = lockType != LockType.NONE && credentialHash.isNotEmpty() && credentialSalt.isNotEmpty()
}

data class UserPreferences(
    val reminders: ReminderSettings = ReminderSettings(),
    val monthlyTargetDays: Int? = null,
    val dailyAmount: Long? = null,
    val paymentSchedule: PaymentSchedule = PaymentSchedule(),
    val hasSeededSample: Boolean = false,
    val security: SecuritySettings = SecuritySettings(),
    val lastSyncedUid: String? = null
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val FIRST_HOUR = intPreferencesKey("first_hour")
        val FIRST_MINUTE = intPreferencesKey("first_minute")
        val SECOND_ENABLED = booleanPreferencesKey("second_enabled")
        val SECOND_HOUR = intPreferencesKey("second_hour")
        val SECOND_MINUTE = intPreferencesKey("second_minute")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val POPUP_PROMPT_ENABLED = booleanPreferencesKey("popup_prompt_enabled")
        val MONTHLY_TARGET_DAYS = intPreferencesKey("monthly_target_days")
        val DAILY_AMOUNT = longPreferencesKey("daily_amount")
        val SCHEDULE_MODE = stringPreferencesKey("schedule_mode")
        val SELECTED_WEEKDAYS = stringPreferencesKey("selected_weekdays")
        val SELECTED_MONTH_DAYS = stringPreferencesKey("selected_month_days")
        val HAS_SEEDED_SAMPLE = booleanPreferencesKey("has_seeded_sample")
        val LAST_SYNCED_UID = stringPreferencesKey("last_synced_uid")

        val LOCK_TYPE = stringPreferencesKey("lock_type")
        val CREDENTIAL_HASH = stringPreferencesKey("credential_hash")
        val CREDENTIAL_SALT = stringPreferencesKey("credential_salt")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val AUTO_LOCK_ENABLED = booleanPreferencesKey("auto_lock_enabled")
        val FAILED_ATTEMPTS = intPreferencesKey("failed_attempts")
        val LOCKOUT_UNTIL = longPreferencesKey("lockout_until")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val lockTypeName = prefs[Keys.LOCK_TYPE] ?: LockType.NONE.name
        val lockType = runCatching { LockType.valueOf(lockTypeName) }.getOrDefault(LockType.NONE)
        val scheduleModeName = prefs[Keys.SCHEDULE_MODE] ?: PaymentScheduleMode.WEEKDAYS.name
        val scheduleMode = runCatching { PaymentScheduleMode.valueOf(scheduleModeName) }
            .getOrDefault(PaymentScheduleMode.WEEKDAYS)
        val selectedWeekdays = parseIntSet(
            raw = prefs[Keys.SELECTED_WEEKDAYS],
            validRange = 1..7,
            default = PaymentSchedule.ALL_WEEKDAYS
        )
        val selectedMonthDays = parseIntSet(
            raw = prefs[Keys.SELECTED_MONTH_DAYS],
            validRange = 1..31,
            default = PaymentSchedule.DEFAULT_MONTH_DAYS
        )

        UserPreferences(
            reminders = ReminderSettings(
                enabled = prefs[Keys.REMINDER_ENABLED] ?: true,
                firstHour = prefs[Keys.FIRST_HOUR] ?: 20,
                firstMinute = prefs[Keys.FIRST_MINUTE] ?: 0,
                secondEnabled = prefs[Keys.SECOND_ENABLED] ?: true,
                secondHour = prefs[Keys.SECOND_HOUR] ?: 9,
                secondMinute = prefs[Keys.SECOND_MINUTE] ?: 0,
                soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
                popupPromptEnabled = prefs[Keys.POPUP_PROMPT_ENABLED] ?: true
            ),
            monthlyTargetDays = prefs[Keys.MONTHLY_TARGET_DAYS],
            dailyAmount = prefs[Keys.DAILY_AMOUNT],
            paymentSchedule = PaymentSchedule(
                mode = scheduleMode,
                selectedWeekdays = selectedWeekdays,
                selectedMonthDays = selectedMonthDays
            ),
            hasSeededSample = prefs[Keys.HAS_SEEDED_SAMPLE] ?: false,
            security = SecuritySettings(
                lockType = lockType,
                credentialHash = prefs[Keys.CREDENTIAL_HASH] ?: "",
                credentialSalt = prefs[Keys.CREDENTIAL_SALT] ?: "",
                biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
                autoLockEnabled = prefs[Keys.AUTO_LOCK_ENABLED] ?: true,
                failedAttempts = prefs[Keys.FAILED_ATTEMPTS] ?: 0,
                lockoutUntilMillis = prefs[Keys.LOCKOUT_UNTIL] ?: 0L
            ),
            lastSyncedUid = prefs[Keys.LAST_SYNCED_UID]
        )
    }

    suspend fun getSnapshot(): UserPreferences = preferencesFlow.first()

    suspend fun setReminderEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REMINDER_ENABLED] = enabled }
    }

    suspend fun setFirstReminderTime(hour: Int, minute: Int) {
        context.dataStore.edit {
            it[Keys.FIRST_HOUR] = hour.coerceIn(0, 23)
            it[Keys.FIRST_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setSecondReminderEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SECOND_ENABLED] = enabled }
    }

    suspend fun setSecondReminderTime(hour: Int, minute: Int) {
        context.dataStore.edit {
            it[Keys.SECOND_HOUR] = hour.coerceIn(0, 23)
            it[Keys.SECOND_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun setPopupPromptEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.POPUP_PROMPT_ENABLED] = enabled }
    }

    suspend fun setMonthlyTargetDays(days: Int?) {
        context.dataStore.edit {
            if (days == null) it.remove(Keys.MONTHLY_TARGET_DAYS)
            else it[Keys.MONTHLY_TARGET_DAYS] = days.coerceIn(1, 31)
        }
    }

    suspend fun setDailyAmount(amount: Long?) {
        context.dataStore.edit {
            if (amount == null || amount <= 0L) it.remove(Keys.DAILY_AMOUNT)
            else it[Keys.DAILY_AMOUNT] = amount.coerceAtMost(1_000_000_000L)
        }
    }

    suspend fun setPaymentSchedule(schedule: PaymentSchedule) {
        context.dataStore.edit {
            it[Keys.SCHEDULE_MODE] = schedule.mode.name
            it[Keys.SELECTED_WEEKDAYS] = schedule.selectedWeekdays.sorted().joinToString(",")
            it[Keys.SELECTED_MONTH_DAYS] = schedule.selectedMonthDays.sorted().joinToString(",")
        }
    }

    suspend fun setLastSyncedUid(uid: String?) {
        context.dataStore.edit {
            if (uid.isNullOrEmpty()) it.remove(Keys.LAST_SYNCED_UID)
            else it[Keys.LAST_SYNCED_UID] = uid
        }
    }

    suspend fun markSampleSeeded() {
        context.dataStore.edit { it[Keys.HAS_SEEDED_SAMPLE] = true }
    }

    suspend fun saveLockCredential(
        lockType: LockType,
        hashHex: String,
        saltHex: String
    ) {
        context.dataStore.edit {
            it[Keys.LOCK_TYPE] = lockType.name
            it[Keys.CREDENTIAL_HASH] = hashHex
            it[Keys.CREDENTIAL_SALT] = saltHex
            it[Keys.FAILED_ATTEMPTS] = 0
            it[Keys.LOCKOUT_UNTIL] = 0L
        }
    }

    suspend fun disableLock() {
        context.dataStore.edit {
            it[Keys.LOCK_TYPE] = LockType.NONE.name
            it.remove(Keys.CREDENTIAL_HASH)
            it.remove(Keys.CREDENTIAL_SALT)
            it[Keys.BIOMETRIC_ENABLED] = false
            it[Keys.FAILED_ATTEMPTS] = 0
            it[Keys.LOCKOUT_UNTIL] = 0L
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setAutoLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_LOCK_ENABLED] = enabled }
    }

    suspend fun recordFailedAttempt(attempts: Int, lockoutUntilMillis: Long) {
        context.dataStore.edit {
            it[Keys.FAILED_ATTEMPTS] = attempts
            it[Keys.LOCKOUT_UNTIL] = lockoutUntilMillis
        }
    }

    suspend fun resetFailedAttempts() {
        context.dataStore.edit {
            it[Keys.FAILED_ATTEMPTS] = 0
            it[Keys.LOCKOUT_UNTIL] = 0L
        }
    }

    private fun parseIntSet(raw: String?, validRange: IntRange, default: Set<Int>): Set<Int> {
        if (raw == null) return default
        if (raw.isBlank()) return emptySet()
        return raw.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in validRange }
            .toSet()
    }
}
