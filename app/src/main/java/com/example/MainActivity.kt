package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.PaymentStatus
import com.example.notifications.ReminderScheduler
import com.example.security.SecurityHelper
import com.example.ui.AppRoute
import com.example.ui.ConfirmTodayPopupDialog
import com.example.ui.HomeScreen
import com.example.ui.LockScreen
import com.example.ui.PagoDiarioViewModel
import com.example.ui.SettingsScreen
import com.example.ui.UpdateAvailableDialog
import com.example.ui.openExternalUpdateUrl
import com.example.ui.theme.PagoDiarioTheme
import com.example.ui.theme.RoyalBlue

class MainActivity : FragmentActivity() {
    private val viewModel: PagoDiarioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        if (intent?.getBooleanExtra(ReminderScheduler.EXTRA_SHOW_CONFIRM_POPUP, false) == true) {
            val targetIso = intent.getStringExtra(ReminderScheduler.EXTRA_TARGET_DATE_ISO)
            viewModel.requestConfirmPopup(targetIso)
        }

        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) {
                    viewModel.onAppBackgrounded()
                } else if (event == Lifecycle.Event.ON_RESUME) {
                    viewModel.refreshSystemStatuses()
                }
            }
        )

        setContent {
            PagoDiarioTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }

                val useDarkStatusIcons = state.isReady && state.isUnlocked && state.currentRoute == AppRoute.SETTINGS
                LaunchedEffect(useDarkStatusIcons) {
                    WindowInsetsControllerCompat(window, window.decorView)
                        .isAppearanceLightStatusBars = useDarkStatusIcons
                }

                LaunchedEffect(state.feedbackMessage) {
                    val message = state.feedbackMessage
                    if (!message.isNullOrEmpty()) {
                        snackbarHostState.showSnackbar(message)
                        viewModel.consumeFeedback()
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (!state.isReady) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(RoyalBlue)
                        )
                    } else if (!state.isUnlocked) {
                        LockScreen(
                            security = state.preferences.security,
                            biometricStatus = state.biometricStatus,
                            onVerifySecret = viewModel::verifyAndUnlock,
                            onRequestBiometric = {
                                viewModel.suppressNextAutoLock()
                                SecurityHelper.showBiometricPrompt(
                                    activity = this@MainActivity,
                                    onSuccess = { viewModel.unlockWithBiometric() }
                                )
                            }
                        )
                    } else {
                        Crossfade(
                            targetState = state.currentRoute,
                            label = "route_crossfade"
                        ) { route ->
                            when (route) {
                                AppRoute.HOME -> HomeScreen(
                                    state = state,
                                    onMarkToday = viewModel::markToday,
                                    onMarkDay = viewModel::markDay,
                                    onClearDay = viewModel::clearDay,
                                    onUpdateNote = viewModel::updateDayNote,
                                    onAttachReceipt = viewModel::attachReceipt,
                                    onRemoveReceipt = viewModel::removeReceipt,
                                    onChangeMonth = viewModel::changeMonth,
                                    onScheduleChange = viewModel::updatePaymentSchedule,
                                    onClearSample = viewModel::clearSampleEntries,
                                    onOpenSettings = { viewModel.navigateTo(AppRoute.SETTINGS) },
                                    onLockNow = viewModel::lockNow,
                                    onRefreshPermissions = viewModel::refreshSystemStatuses,
                                    onBeforeLaunchExternalPicker = viewModel::suppressNextAutoLock,
                                    onUpdateClick = { url ->
                                        viewModel.suppressNextAutoLock()
                                        openExternalUpdateUrl(this@MainActivity, url)
                                    },
                                    onDismissUpdateBanner = viewModel::dismissUpdateBanner
                                )

                                AppRoute.SETTINGS -> SettingsScreen(
                                    state = state,
                                    onBack = { viewModel.navigateTo(AppRoute.HOME) },
                                    onReminderEnabledChange = viewModel::setReminderEnabled,
                                    onFirstTimeChange = viewModel::setFirstReminderTime,
                                    onSecondEnabledChange = viewModel::setSecondReminderEnabled,
                                    onSecondTimeChange = viewModel::setSecondReminderTime,
                                    onSoundEnabledChange = viewModel::setSoundEnabled,
                                    onPopupPromptEnabledChange = viewModel::setPopupPromptEnabled,
                                    onTestReminder = viewModel::triggerTestReminder,
                                    onMonthlyTargetDaysChange = viewModel::updateMonthlyTargetDays,
                                    onDailyAmountChange = viewModel::updateDailyAmount,
                                    onScheduleChange = viewModel::updatePaymentSchedule,
                                    onSetLockCredential = viewModel::setLockCredential,
                                    onDisableLock = viewModel::disableLock,
                                    onVerifyCurrentSecret = viewModel::verifyCurrentSecret,
                                    onBiometricEnabledChange = viewModel::setBiometricEnabled,
                                    onAutoLockEnabledChange = viewModel::setAutoLockEnabled,
                                    onClearAllCalendar = viewModel::clearEntireCalendar,
                                    onCheckUpdates = { viewModel.checkForUpdates(manual = true) },
                                    onBeforeLaunchExternal = viewModel::suppressNextAutoLock
                                )
                            }
                        }

                        val popupDate = state.popupTargetDate
                        if (popupDate != null) {
                            ConfirmTodayPopupDialog(
                                targetDate = popupDate,
                                isYesterday = popupDate < state.today,
                                dailyAmount = state.preferences.dailyAmount,
                                onConfirmPaid = { viewModel.markPopupDay(popupDate, PaymentStatus.PAID) },
                                onConfirmUnpaid = { viewModel.markPopupDay(popupDate, PaymentStatus.UNPAID) },
                                onDismiss = viewModel::dismissConfirmPopup
                            )
                        } else {
                            val updateInfo = state.availableUpdate
                            if (state.showUpdateDialog && updateInfo != null) {
                                UpdateAvailableDialog(
                                    update = updateInfo,
                                    onUpdateClick = {
                                        viewModel.suppressNextAutoLock()
                                        openExternalUpdateUrl(this@MainActivity, updateInfo.downloadUrl)
                                        viewModel.dismissUpdateDialog()
                                    },
                                    onDismiss = viewModel::dismissUpdateDialog
                                )
                            }
                        }
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 16.dp)
                    ) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = MaterialTheme.colorScheme.onBackground,
                            contentColor = MaterialTheme.colorScheme.background
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(ReminderScheduler.EXTRA_SHOW_CONFIRM_POPUP, false)) {
            val targetIso = intent.getStringExtra(ReminderScheduler.EXTRA_TARGET_DATE_ISO)
            viewModel.requestConfirmPopup(targetIso)
        }
    }
}
