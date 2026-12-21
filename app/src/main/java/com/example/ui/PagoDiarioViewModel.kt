package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.cloud.FirestoreSyncRepository
import com.example.data.AppDatabase
import com.example.data.AppPreferences
import com.example.data.DateKey
import com.example.data.DateUtils
import com.example.data.LockType
import com.example.data.PaymentDayEntity
import com.example.data.PaymentRepository
import com.example.data.PaymentSchedule
import com.example.data.PaymentStatus
import com.example.data.UserPreferences
import com.example.data.YearMonthKey
import com.example.notifications.ReminderScheduler
import com.example.security.BiometricStatus
import com.example.security.SecurityHelper
import com.example.update.UpdateCheckResult
import com.example.update.UpdateChecker
import com.example.update.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

enum class AppRoute {
    HOME,
    SETTINGS
}

data class MonthStats(
    val daysToPay: Int = 30,
    val daysPaid: Int = 0,
    val daysUnpaid: Int = 0,
    val currentStreak: Int = 0,
    val totalPaidAmount: Long? = null,
    val totalPendingAmount: Long? = null
)

data class MainUiState(
    val isReady: Boolean = false,
    val isUnlocked: Boolean = true,
    val currentRoute: AppRoute = AppRoute.HOME,
    val userEmail: String? = null,
    val userDisplayName: String? = null,
    val isCloudSynced: Boolean = true,
    val today: DateKey = DateUtils.today(),
    val displayedMonth: YearMonthKey = DateUtils.currentYearMonth(),
    val entriesByDate: Map<String, PaymentDayEntity> = emptyMap(),
    val stats: MonthStats = MonthStats(),
    val hasSampleEntries: Boolean = false,
    val preferences: UserPreferences = UserPreferences(),
    val biometricStatus: BiometricStatus = BiometricStatus.UNAVAILABLE,
    val feedbackMessage: String? = null,
    val shouldShowConfirmPopup: Boolean = false,
    val availableUpdate: UpdateInfo? = null,
    val showUpdateBanner: Boolean = false,
    val showUpdateDialog: Boolean = false,
    val isCheckingUpdate: Boolean = false
) {
    val todayEntry: PaymentDayEntity?
        get() = entriesByDate[today.toIsoString()]
}

class PagoDiarioViewModel(
    applicationContext: Context,
    private val syncRepository: FirestoreSyncRepository,
    private val userId: String,
    private val userEmail: String?,
    private val userDisplayName: String?
) : ViewModel() {
    private val appContext = applicationContext.applicationContext
    private val dao = AppDatabase.getInstance(appContext).paymentDao()
    private val repository = PaymentRepository(appContext, dao)
    private val preferencesStore = AppPreferences(appContext)

    private val displayedMonth = MutableStateFlow(DateUtils.currentYearMonth())
    private val currentRoute = MutableStateFlow(AppRoute.HOME)
    private val isUnlocked = MutableStateFlow(true)
    private val isInitialized = MutableStateFlow(false)
    private val isCloudSynced = MutableStateFlow(true)
    private val feedbackMessage = MutableStateFlow<String?>(null)
    private val biometricStatus = MutableStateFlow(SecurityHelper.checkBiometricStatus(appContext))
    private val confirmPopupDismissed = MutableStateFlow(false)
    private val forceShowConfirmPopup = MutableStateFlow(false)
    private val availableUpdate = MutableStateFlow<UpdateInfo?>(null)
    private val updateBannerDismissed = MutableStateFlow(false)
    private val updateDialogDismissed = MutableStateFlow(false)
    private val isCheckingUpdate = MutableStateFlow(false)

    private var suppressAutoLockOnce = false

    val uiState: StateFlow<MainUiState> = combine(
        repository.allEntriesFlow,
        preferencesStore.preferencesFlow,
        displayedMonth,
        currentRoute,
        combine(
            isUnlocked,
            isInitialized,
            feedbackMessage,
            biometricStatus,
            combine(confirmPopupDismissed, forceShowConfirmPopup, isCloudSynced) { dismissed, forced, synced ->
                Triple(dismissed, forced, synced)
            }
        ) { unlocked, ready, msg, bio, popupTriple ->
            InternalUiFlags(
                unlocked = unlocked,
                ready = ready,
                feedback = msg,
                bioStatus = bio,
                popupDismissed = popupTriple.first,
                forcePopup = popupTriple.second,
                cloudSynced = popupTriple.third
            )
        },
        combine(
            availableUpdate,
            updateBannerDismissed,
            updateDialogDismissed,
            isCheckingUpdate
        ) { update, bannerDismissed, dialogDismissed, checking ->
            InternalUpdateFlags(update, bannerDismissed, dialogDismissed, checking)
        }
    ) { flows ->
        @Suppress("UNCHECKED_CAST")
        val entries = flows[0] as List<PaymentDayEntity>
        val prefs = flows[1] as UserPreferences
        val month = flows[2] as YearMonthKey
        val route = flows[3] as AppRoute
        val flags = flows[4] as InternalUiFlags
        val updateFlags = flows[5] as InternalUpdateFlags

        val today = DateUtils.today()
        val entriesMap = entries.associateBy { it.dateIso }
        val stats = computeStats(month, today, entriesMap, prefs)
        val unlockedNow = !prefs.security.isLockActive || flags.unlocked
        val todayUnmarked = entriesMap[today.toIsoString()] == null
        val isScheduledToday = prefs.paymentSchedule.isPaymentDay(today)
        val showPopup = flags.ready && unlockedNow && route == AppRoute.HOME && (
            flags.forcePopup || (prefs.reminders.popupPromptEnabled && !flags.popupDismissed && todayUnmarked && isScheduledToday)
        )
        val updateInfo = updateFlags.update
        val showDialog = flags.ready && unlockedNow && !showPopup &&
            updateInfo != null && !updateFlags.dialogDismissed
        val showBanner = flags.ready && unlockedNow &&
            updateInfo != null && !updateFlags.bannerDismissed

        MainUiState(
            isReady = flags.ready,
            isUnlocked = unlockedNow,
            currentRoute = route,
            userEmail = userEmail,
            userDisplayName = userDisplayName,
            isCloudSynced = flags.cloudSynced,
            today = today,
            displayedMonth = month,
            entriesByDate = entriesMap,
            stats = stats,
            hasSampleEntries = entries.any { it.isSample },
            preferences = prefs,
            biometricStatus = flags.bioStatus,
            feedbackMessage = flags.feedback,
            shouldShowConfirmPopup = showPopup,
            availableUpdate = updateInfo,
            showUpdateBanner = showBanner,
            showUpdateDialog = showDialog,
            isCheckingUpdate = updateFlags.checking
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState(
            userEmail = userEmail,
            userDisplayName = userDisplayName
        )
    )

    init {
        viewModelScope.launch {
            val initialPrefs = preferencesStore.preferencesFlow.first()
            val isAccountSwitch = initialPrefs.lastSyncedUid != null && initialPrefs.lastSyncedUid != userId
            if (isAccountSwitch) {
                repository.clearLocalOnly()
            }
            val localEntriesToMigrate = if (isAccountSwitch) {
                emptyList()
            } else {
                repository.allEntriesFlow.first()
            }
            preferencesStore.setLastSyncedUid(userId)

            if (initialPrefs.security.isLockActive) {
                isUnlocked.value = false
            }
            ReminderScheduler.applySettings(appContext, initialPrefs.reminders)

            val initResult = syncRepository.ensureUserInitialized(
                uid = userId,
                email = userEmail,
                displayName = userDisplayName,
                localPrefs = initialPrefs,
                localEntriesToMigrate = localEntriesToMigrate,
                sampleEntries = repository.buildSampleEntriesForCurrentMonth()
            )
            initResult.onSuccess { profile ->
                if (profile != null) {
                    preferencesStore.setPaymentSchedule(profile.toPaymentSchedule())
                    preferencesStore.setMonthlyTargetDays(profile.monthlyTargetDays)
                    preferencesStore.setDailyAmount(profile.dailyAmount)
                }
                isCloudSynced.value = true
            }.onFailure {
                isCloudSynced.value = false
            }
            preferencesStore.markSampleSeeded()
            isInitialized.value = true

            // Real-time cloud profile observer
            launch {
                syncRepository.observeUserProfile(userId).collect { profile ->
                    if (profile != null) {
                        preferencesStore.setPaymentSchedule(profile.toPaymentSchedule())
                        preferencesStore.setMonthlyTargetDays(profile.monthlyTargetDays)
                        preferencesStore.setDailyAmount(profile.dailyAmount)
                    }
                }
            }

            // Real-time cloud payment days observer (merges with local receipts)
            launch {
                syncRepository.observePaymentDays(userId).collect { remoteDays ->
                    repository.replaceFromCloud(
                        remoteEntries = remoteDays,
                        preserveReceipts = !isAccountSwitch
                    )
                    isCloudSynced.value = true
                }
            }
        }
        checkForUpdates(manual = false)
    }

    fun refreshBiometricStatus() {
        biometricStatus.value = SecurityHelper.checkBiometricStatus(appContext)
    }

    fun suppressNextAutoLock() {
        suppressAutoLockOnce = true
    }

    fun onAppBackgrounded() {
        if (suppressAutoLockOnce) {
            suppressAutoLockOnce = false
            return
        }
        val security = uiState.value.preferences.security
        if (security.isLockActive && security.autoLockEnabled) {
            isUnlocked.value = false
        }
    }

    fun lockNow() {
        if (uiState.value.preferences.security.isLockActive) {
            isUnlocked.value = false
            currentRoute.value = AppRoute.HOME
        }
    }

    fun navigateTo(route: AppRoute) {
        if (route == AppRoute.SETTINGS) {
            refreshBiometricStatus()
        }
        currentRoute.value = route
    }

    fun changeMonth(delta: Int) {
        displayedMonth.update { it.plusMonths(delta) }
    }

    fun markDay(dateKey: DateKey, status: PaymentStatus) {
        viewModelScope.launch {
            val iso = dateKey.toIsoString()
            val existingNote = repository.getEntry(iso)?.note
            repository.setStatus(iso, status)
            syncRepository.upsertPaymentDay(
                uid = userId,
                dateIso = iso,
                status = status,
                note = existingNote,
                sample = false
            ).onFailure {
                isCloudSynced.value = false
            }.onSuccess {
                isCloudSynced.value = true
            }
        }
    }

    fun markToday(status: PaymentStatus) {
        val today = DateUtils.today()
        displayedMonth.value = YearMonthKey(today.year, today.month)
        confirmPopupDismissed.value = true
        forceShowConfirmPopup.value = false
        markDay(today, status)
    }

    fun requestConfirmPopup() {
        currentRoute.value = AppRoute.HOME
        forceShowConfirmPopup.value = true
    }

    fun dismissConfirmPopup() {
        confirmPopupDismissed.value = true
        forceShowConfirmPopup.value = false
    }

    fun clearDay(dateKey: DateKey) {
        viewModelScope.launch {
            val iso = dateKey.toIsoString()
            repository.clearDay(iso)
            syncRepository.deletePaymentDay(userId, iso)
        }
    }

    fun updateDayNote(dateKey: DateKey, note: String) {
        viewModelScope.launch {
            val iso = dateKey.toIsoString()
            val existing = repository.getEntry(iso)
            val status = existing?.paymentStatus ?: PaymentStatus.PAID
            repository.updateNote(iso, note)
            syncRepository.upsertPaymentDay(
                uid = userId,
                dateIso = iso,
                status = status,
                note = note,
                sample = false
            )
        }
    }

    fun attachReceipt(dateKey: DateKey, uri: Uri) {
        viewModelScope.launch {
            val iso = dateKey.toIsoString()
            val existing = repository.getEntry(iso)
            val savedPath = repository.saveReceiptFromUri(iso, uri)
            if (savedPath != null) {
                val status = existing?.paymentStatus ?: PaymentStatus.PAID
                syncRepository.upsertPaymentDay(
                    uid = userId,
                    dateIso = iso,
                    status = status,
                    note = existing?.note,
                    sample = false
                )
                feedbackMessage.value = "Recibo guardado"
            } else {
                feedbackMessage.value = "No se pudo guardar el recibo"
            }
        }
    }

    fun removeReceipt(dateKey: DateKey) {
        viewModelScope.launch {
            repository.removeReceipt(dateKey.toIsoString())
            feedbackMessage.value = "Recibo eliminado"
        }
    }

    fun clearSampleEntries() {
        viewModelScope.launch {
            repository.deleteSampleEntries()
            syncRepository.deleteSamplePaymentDays(userId)
            feedbackMessage.value = "Días de ejemplo borrados"
        }
    }

    fun clearEntireCalendar() {
        viewModelScope.launch {
            repository.clearAll()
            syncRepository.deleteAllPaymentDays(userId)
            feedbackMessage.value = "Calendario borrado"
        }
    }

    fun updatePaymentSchedule(schedule: PaymentSchedule) {
        viewModelScope.launch {
            preferencesStore.setPaymentSchedule(schedule)
            val snapshot = preferencesStore.getSnapshot()
            syncRepository.updateScheduleAndQuota(
                uid = userId,
                schedule = schedule,
                monthlyTargetDays = snapshot.monthlyTargetDays,
                dailyAmount = snapshot.dailyAmount
            )
        }
    }

    fun setReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setReminderEnabled(enabled)
            val updated = uiState.value.preferences.reminders.copy(enabled = enabled)
            ReminderScheduler.applySettings(appContext, updated)
        }
    }

    fun setFirstReminderTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            preferencesStore.setFirstReminderTime(hour, minute)
            val updated = uiState.value.preferences.reminders.copy(
                firstHour = hour,
                firstMinute = minute
            )
            ReminderScheduler.applySettings(appContext, updated)
        }
    }

    fun setSecondReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setSecondReminderEnabled(enabled)
            val updated = uiState.value.preferences.reminders.copy(secondEnabled = enabled)
            ReminderScheduler.applySettings(appContext, updated)
        }
    }

    fun setSecondReminderTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            preferencesStore.setSecondReminderTime(hour, minute)
            val updated = uiState.value.preferences.reminders.copy(
                secondHour = hour,
                secondMinute = minute
            )
            ReminderScheduler.applySettings(appContext, updated)
        }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setSoundEnabled(enabled)
        }
    }

    fun setPopupPromptEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setPopupPromptEnabled(enabled)
        }
    }

    fun triggerTestReminder() {
        val sound = uiState.value.preferences.reminders.soundEnabled
        val sent = ReminderScheduler.showImmediateNotification(
            context = appContext,
            soundEnabled = sound
        )
        feedbackMessage.value = if (sent) {
            "Notificación de prueba enviada"
        } else {
            "Activa el permiso de notificaciones para recibir avisos"
        }
    }

    fun updateMonthlyTargetDays(rawText: String) {
        val digits = rawText.filter { it.isDigit() }
        val parsed = digits.toIntOrNull()?.takeIf { it in 1..31 }
        viewModelScope.launch {
            preferencesStore.setMonthlyTargetDays(parsed)
            val snapshot = preferencesStore.getSnapshot()
            syncRepository.updateScheduleAndQuota(
                uid = userId,
                schedule = snapshot.paymentSchedule,
                monthlyTargetDays = parsed,
                dailyAmount = snapshot.dailyAmount
            )
        }
    }

    fun updateDailyAmount(rawText: String) {
        val digits = rawText.filter { it.isDigit() }
        val parsed = digits.toLongOrNull()?.takeIf { it > 0L }?.coerceAtMost(1_000_000_000L)
        viewModelScope.launch {
            preferencesStore.setDailyAmount(parsed)
            val snapshot = preferencesStore.getSnapshot()
            syncRepository.updateScheduleAndQuota(
                uid = userId,
                schedule = snapshot.paymentSchedule,
                monthlyTargetDays = snapshot.monthlyTargetDays,
                dailyAmount = parsed
            )
        }
    }

    fun setLockCredential(type: LockType, secret: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val salt = SecurityHelper.generateSaltHex()
            val hash = withContext(Dispatchers.Default) {
                SecurityHelper.hashSecret(secret, salt)
            }
            preferencesStore.saveLockCredential(type, hash, salt)
            isUnlocked.value = true
            feedbackMessage.value = if (type == LockType.PIN) {
                "PIN configurado correctamente"
            } else {
                "Contraseña configurada correctamente"
            }
            onDone()
        }
    }

    fun disableLock() {
        viewModelScope.launch {
            preferencesStore.disableLock()
            isUnlocked.value = true
            feedbackMessage.value = "Bloqueo desactivado"
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setBiometricEnabled(enabled)
        }
    }

    fun setAutoLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setAutoLockEnabled(enabled)
        }
    }

    fun unlockWithBiometric() {
        viewModelScope.launch {
            preferencesStore.resetFailedAttempts()
            isUnlocked.value = true
        }
    }

    suspend fun verifyCurrentSecret(input: String): Boolean {
        val sec = uiState.value.preferences.security
        return withContext(Dispatchers.Default) {
            SecurityHelper.verifySecret(input, sec.credentialHash, sec.credentialSalt)
        }
    }

    fun verifyAndUnlock(input: String, onResult: (Boolean, Long) -> Unit) {
        viewModelScope.launch {
            val sec = preferencesStore.getSnapshot().security
            val now = System.currentTimeMillis()
            if (sec.lockoutUntilMillis > now) {
                onResult(false, sec.lockoutUntilMillis)
                return@launch
            }

            val ok = withContext(Dispatchers.Default) {
                SecurityHelper.verifySecret(input, sec.credentialHash, sec.credentialSalt)
            }
            if (ok) {
                preferencesStore.resetFailedAttempts()
                isUnlocked.value = true
                onResult(true, 0L)
            } else {
                val attempts = sec.failedAttempts + 1
                val lockoutUntil = if (attempts >= MAX_FAILED_ATTEMPTS) {
                    System.currentTimeMillis() + LOCKOUT_DURATION_MS
                } else {
                    0L
                }
                val nextAttempts = if (lockoutUntil > 0L) 0 else attempts
                preferencesStore.recordFailedAttempt(nextAttempts, lockoutUntil)
                onResult(false, lockoutUntil)
            }
        }
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (isCheckingUpdate.value) return
        viewModelScope.launch {
            if (manual) isCheckingUpdate.value = true
            try {
                when (val result = UpdateChecker.checkForUpdate(BuildConfig.VERSION_NAME)) {
                    is UpdateCheckResult.Available -> {
                        availableUpdate.value = result.info
                        updateBannerDismissed.value = false
                        updateDialogDismissed.value = false
                    }
                    UpdateCheckResult.UpToDate -> {
                        availableUpdate.value = null
                        if (manual) {
                            feedbackMessage.value = "Ya tienes la última versión (${BuildConfig.VERSION_NAME})"
                        }
                    }
                    UpdateCheckResult.Error -> {
                        if (manual) {
                            feedbackMessage.value = "No se pudo verificar si hay actualizaciones"
                        }
                    }
                }
            } finally {
                isCheckingUpdate.value = false
            }
        }
    }

    fun dismissUpdateBanner() {
        updateBannerDismissed.value = true
    }

    fun dismissUpdateDialog() {
        updateDialogDismissed.value = true
    }

    fun consumeFeedback() {
        feedbackMessage.value = null
    }

    private fun computeStats(
        month: YearMonthKey,
        today: DateKey,
        entriesMap: Map<String, PaymentDayEntity>,
        prefs: UserPreferences
    ): MonthStats {
        val monthPrefix = String.format(Locale.US, "%04d-%02d-", month.year, month.month)
        val paidInMonth = entriesMap.values.count {
            it.dateIso.startsWith(monthPrefix) && it.paymentStatus == PaymentStatus.PAID
        }
        val schedule = prefs.paymentSchedule
        val daysToPay = prefs.monthlyTargetDays
            ?: if (schedule.isEveryDay) month.daysInMonth() else schedule.scheduledDaysCountInMonth(month)
        val daysUnpaid = (daysToPay - paidInMonth).coerceAtLeast(0)

        // Streak counting backwards across scheduled payment days (or every day when all selected)
        val todayPaid = entriesMap[today.toIsoString()]?.paymentStatus == PaymentStatus.PAID
        var cursor = if (todayPaid) today else DateUtils.addDays(today, -1)
        var streak = 0
        var scanned = 0
        while (scanned < 400) {
            val isScheduled = schedule.isPaymentDay(cursor)
            val entry = entriesMap[cursor.toIsoString()]
            if (entry?.paymentStatus == PaymentStatus.PAID) {
                streak++
                cursor = DateUtils.addDays(cursor, -1)
                scanned++
            } else if (!isScheduled && entry == null) {
                // Skip non-payment days when counting consecutive payment streak
                cursor = DateUtils.addDays(cursor, -1)
                scanned++
            } else {
                break
            }
        }

        val dailyAmount = prefs.dailyAmount
        return MonthStats(
            daysToPay = daysToPay,
            daysPaid = paidInMonth,
            daysUnpaid = daysUnpaid,
            currentStreak = streak,
            totalPaidAmount = dailyAmount?.let { it * paidInMonth },
            totalPendingAmount = dailyAmount?.let { it * daysUnpaid }
        )
    }

    private data class InternalUiFlags(
        val unlocked: Boolean,
        val ready: Boolean,
        val feedback: String?,
        val bioStatus: BiometricStatus,
        val popupDismissed: Boolean,
        val forcePopup: Boolean,
        val cloudSynced: Boolean
    )

    private data class InternalUpdateFlags(
        val update: UpdateInfo?,
        val bannerDismissed: Boolean,
        val dialogDismissed: Boolean,
        val checking: Boolean
    )

    companion object {
        const val MAX_FAILED_ATTEMPTS = 5
        const val LOCKOUT_DURATION_MS = 30_000L
    }
}
