package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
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
    val today: DateKey = DateUtils.today(),
    val missedYesterdayDate: DateKey? = null,
    val popupTargetDate: DateKey? = null,
    val displayedMonth: YearMonthKey = DateUtils.currentYearMonth(),
    val entriesByDate: Map<String, PaymentDayEntity> = emptyMap(),
    val stats: MonthStats = MonthStats(),
    val hasSampleEntries: Boolean = false,
    val preferences: UserPreferences = UserPreferences(),
    val biometricStatus: BiometricStatus = BiometricStatus.UNAVAILABLE,
    val hasNotificationPermission: Boolean = true,
    val canScheduleExactAlarms: Boolean = true,
    val feedbackMessage: String? = null,
    val availableUpdate: UpdateInfo? = null,
    val showUpdateBanner: Boolean = false,
    val showUpdateDialog: Boolean = false,
    val isCheckingUpdate: Boolean = false
) {
    val todayEntry: PaymentDayEntity?
        get() = entriesByDate[today.toIsoString()]

    val shouldShowConfirmPopup: Boolean
        get() = popupTargetDate != null
}

class PagoDiarioViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val dao = AppDatabase.getInstance(appContext).paymentDao()
    private val repository = PaymentRepository(appContext, dao)
    private val preferencesStore = AppPreferences(appContext)

    private val displayedMonth = MutableStateFlow(DateUtils.currentYearMonth())
    private val currentRoute = MutableStateFlow(AppRoute.HOME)
    private val isUnlocked = MutableStateFlow(true)
    private val isInitialized = MutableStateFlow(false)
    private val feedbackMessage = MutableStateFlow<String?>(null)
    private val biometricStatus = MutableStateFlow(SecurityHelper.checkBiometricStatus(appContext))
    private val hasNotificationPermission = MutableStateFlow(
        ReminderScheduler.hasNotificationPermission(appContext)
    )
    private val canScheduleExactAlarms = MutableStateFlow(
        ReminderScheduler.canScheduleExactAlarms(appContext)
    )
    private val dismissedPopupDates = MutableStateFlow<Set<String>>(emptySet())
    private val forcedPopupDate = MutableStateFlow<DateKey?>(null)
    private val clockMillis = MutableStateFlow(System.currentTimeMillis())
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
            combine(
                dismissedPopupDates,
                forcedPopupDate,
                hasNotificationPermission,
                canScheduleExactAlarms,
                clockMillis
            ) { dismissed, forced, notifPerm, exactAlarm, nowMs ->
                PopupAndPermFlags(dismissed, forced, notifPerm, exactAlarm, nowMs)
            }
        ) { unlocked, ready, msg, bio, extra ->
            InternalUiFlags(
                unlocked = unlocked,
                ready = ready,
                feedback = msg,
                bioStatus = bio,
                dismissedDates = extra.dismissedDates,
                forcedDate = extra.forcedDate,
                hasNotifPerm = extra.hasNotifPerm,
                canExactAlarms = extra.canExactAlarms,
                nowMillis = extra.nowMillis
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

        val today = DateUtils.dateFromMillis(flags.nowMillis)
        val hourOfDay = DateUtils.hourOfDayFromMillis(flags.nowMillis)
        val yesterday = DateUtils.addDays(today, -1)
        val entriesMap = entries.associateBy { it.dateIso }
        val stats = computeStats(month, today, entriesMap, prefs)
        val unlockedNow = !prefs.security.isLockActive || flags.unlocked
        val schedule = prefs.paymentSchedule

        val missedYesterday = if (
            schedule.isPaymentDay(yesterday) && entriesMap[yesterday.toIsoString()] == null
        ) {
            yesterday
        } else {
            null
        }

        val popupTarget = if (flags.ready && unlockedNow && route == AppRoute.HOME) {
            resolvePopupTargetDate(
                today = today,
                hourOfDay = hourOfDay,
                schedule = schedule,
                entriesMap = entriesMap,
                popupPromptEnabled = prefs.reminders.popupPromptEnabled,
                dismissedDates = flags.dismissedDates,
                forcedDate = flags.forcedDate
            )
        } else {
            null
        }

        val showPopup = popupTarget != null
        val updateInfo = updateFlags.update
        val showDialog = flags.ready && unlockedNow && !showPopup &&
            updateInfo != null && !updateFlags.dialogDismissed
        val showBanner = flags.ready && unlockedNow &&
            updateInfo != null && !updateFlags.bannerDismissed

        MainUiState(
            isReady = flags.ready,
            isUnlocked = unlockedNow,
            currentRoute = route,
            today = today,
            missedYesterdayDate = missedYesterday,
            popupTargetDate = popupTarget,
            displayedMonth = month,
            entriesByDate = entriesMap,
            stats = stats,
            hasSampleEntries = entries.any { it.isSample },
            preferences = prefs,
            biometricStatus = flags.bioStatus,
            hasNotificationPermission = flags.hasNotifPerm,
            canScheduleExactAlarms = flags.canExactAlarms,
            feedbackMessage = flags.feedback,
            availableUpdate = updateInfo,
            showUpdateBanner = showBanner,
            showUpdateDialog = showDialog,
            isCheckingUpdate = updateFlags.checking
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    init {
        viewModelScope.launch {
            val initialPrefs = preferencesStore.preferencesFlow.first()
            if (!initialPrefs.hasSeededSample) {
                repository.seedSampleDataForCurrentMonth()
                preferencesStore.markSampleSeeded()
            }
            if (initialPrefs.security.isLockActive) {
                isUnlocked.value = false
            }
            ReminderScheduler.applySettings(appContext, initialPrefs.reminders)
            isInitialized.value = true
        }
        viewModelScope.launch {
            while (isActive) {
                val waitMs = DateUtils.millisUntilNextNoonOrMidnight(System.currentTimeMillis())
                delay(waitMs)
                clockMillis.value = System.currentTimeMillis()
            }
        }
        checkForUpdates(manual = false)
    }

    fun refreshSystemStatuses() {
        clockMillis.value = System.currentTimeMillis()
        biometricStatus.value = SecurityHelper.checkBiometricStatus(appContext)
        hasNotificationPermission.value = ReminderScheduler.hasNotificationPermission(appContext)
        canScheduleExactAlarms.value = ReminderScheduler.canScheduleExactAlarms(appContext)
        viewModelScope.launch {
            val prefs = preferencesStore.getSnapshot()
            ReminderScheduler.applySettings(appContext, prefs.reminders)
        }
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
            refreshSystemStatuses()
        }
        currentRoute.value = route
    }

    fun changeMonth(delta: Int) {
        displayedMonth.update { it.plusMonths(delta) }
    }

    fun markDay(dateKey: DateKey, status: PaymentStatus) {
        viewModelScope.launch {
            repository.setStatus(dateKey.toIsoString(), status)
        }
    }

    fun markToday(status: PaymentStatus) {
        val today = DateUtils.today()
        displayedMonth.value = YearMonthKey(today.year, today.month)
        dismissedPopupDates.update { it + today.toIsoString() }
        if (forcedPopupDate.value == today) {
            forcedPopupDate.value = null
        }
        markDay(today, status)
    }

    fun markPopupDay(dateKey: DateKey, status: PaymentStatus) {
        displayedMonth.value = YearMonthKey(dateKey.year, dateKey.month)
        dismissedPopupDates.update { it + dateKey.toIsoString() }
        if (forcedPopupDate.value == dateKey) {
            forcedPopupDate.value = null
        }
        markDay(dateKey, status)
    }

    fun requestConfirmPopup(targetDateIso: String? = null) {
        currentRoute.value = AppRoute.HOME
        val parsed = targetDateIso?.let { DateKey.fromIsoString(it) } ?: DateUtils.today()
        forcedPopupDate.value = parsed
    }

    fun dismissConfirmPopup() {
        val currentTarget = uiState.value.popupTargetDate
        if (currentTarget != null) {
            dismissedPopupDates.update { it + currentTarget.toIsoString() }
        }
        forcedPopupDate.value = null
    }

    fun clearDay(dateKey: DateKey) {
        viewModelScope.launch {
            repository.clearDay(dateKey.toIsoString())
        }
    }

    fun updateDayNote(dateKey: DateKey, note: String) {
        viewModelScope.launch {
            repository.updateNote(dateKey.toIsoString(), note)
        }
    }

    fun attachReceipt(dateKey: DateKey, uri: Uri) {
        viewModelScope.launch {
            val savedPath = repository.saveReceiptFromUri(dateKey.toIsoString(), uri)
            if (savedPath != null) {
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
            val yesterdayIso = DateUtils.addDays(DateUtils.today(), -1).toIsoString()
            dismissedPopupDates.update { it + yesterdayIso }
            repository.deleteSampleEntries()
            feedbackMessage.value = "Días de ejemplo borrados"
        }
    }

    fun clearEntireCalendar() {
        viewModelScope.launch {
            val yesterdayIso = DateUtils.addDays(DateUtils.today(), -1).toIsoString()
            dismissedPopupDates.update { it + yesterdayIso }
            repository.clearAll()
            feedbackMessage.value = "Calendario borrado"
        }
    }

    fun updatePaymentSchedule(schedule: PaymentSchedule) {
        viewModelScope.launch {
            preferencesStore.setPaymentSchedule(schedule)
        }
    }

    fun setReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setReminderEnabled(enabled)
            val updated = uiState.value.preferences.reminders.copy(enabled = enabled)
            ReminderScheduler.applySettings(appContext, updated)
            hasNotificationPermission.value = ReminderScheduler.hasNotificationPermission(appContext)
            canScheduleExactAlarms.value = ReminderScheduler.canScheduleExactAlarms(appContext)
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
        hasNotificationPermission.value = ReminderScheduler.hasNotificationPermission(appContext)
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
        }
    }

    fun updateDailyAmount(rawText: String) {
        val digits = rawText.filter { it.isDigit() }
        val parsed = digits.toLongOrNull()?.takeIf { it > 0L }
        viewModelScope.launch {
            preferencesStore.setDailyAmount(parsed)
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

    private data class PopupAndPermFlags(
        val dismissedDates: Set<String>,
        val forcedDate: DateKey?,
        val hasNotifPerm: Boolean,
        val canExactAlarms: Boolean,
        val nowMillis: Long
    )

    private data class InternalUiFlags(
        val unlocked: Boolean,
        val ready: Boolean,
        val feedback: String?,
        val bioStatus: BiometricStatus,
        val dismissedDates: Set<String>,
        val forcedDate: DateKey?,
        val hasNotifPerm: Boolean,
        val canExactAlarms: Boolean,
        val nowMillis: Long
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

        fun resolvePopupTargetDate(
            today: DateKey,
            hourOfDay: Int,
            schedule: PaymentSchedule,
            entriesMap: Map<String, PaymentDayEntity>,
            popupPromptEnabled: Boolean,
            dismissedDates: Set<String>,
            forcedDate: DateKey?
        ): DateKey? {
            if (forcedDate != null) return forcedDate
            if (!popupPromptEnabled) return null

            val yesterday = DateUtils.addDays(today, -1)
            val yesterdayPending = schedule.isPaymentDay(yesterday) &&
                entriesMap[yesterday.toIsoString()] == null &&
                yesterday.toIsoString() !in dismissedDates

            if (yesterdayPending) return yesterday

            val isAfterNoon = hourOfDay >= 12
            val todayPending = schedule.isPaymentDay(today) &&
                entriesMap[today.toIsoString()] == null &&
                today.toIsoString() !in dismissedDates

            return if (isAfterNoon && todayPending) today else null
        }
    }
}
