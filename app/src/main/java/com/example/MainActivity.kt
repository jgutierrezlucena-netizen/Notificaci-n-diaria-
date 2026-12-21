package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.cloud.FirestoreSyncRepository
import com.example.data.PaymentStatus
import com.example.notifications.ReminderScheduler
import com.example.security.SecurityHelper
import com.example.ui.AppRoute
import com.example.ui.AuthScreen
import com.example.ui.ConfirmTodayPopupDialog
import com.example.ui.HomeScreen
import com.example.ui.LockScreen
import com.example.ui.PagoDiarioViewModel
import com.example.ui.SettingsScreen
import com.example.ui.UpdateAvailableDialog
import com.example.ui.authStateFlow
import com.example.ui.openExternalUpdateUrl
import com.example.ui.signOutGoogle
import com.example.ui.theme.PagoDiarioTheme
import com.example.ui.theme.RoyalBlue
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private var pendingConfirmPopup by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        if (intent?.getBooleanExtra(ReminderScheduler.EXTRA_SHOW_CONFIRM_POPUP, false) == true) {
            pendingConfirmPopup = true
        }

        val firestore = FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
        val syncRepository = FirestoreSyncRepository(firestore, Firebase.auth)
        val authFlow = Firebase.auth.authStateFlow()

        setContent {
            PagoDiarioTheme {
                val currentUser by authFlow.collectAsStateWithLifecycle(
                    initialValue = Firebase.auth.currentUser
                )
                val user = currentUser
                if (user == null) {
                    LaunchedEffect(Unit) {
                        WindowInsetsControllerCompat(window, window.decorView)
                            .isAppearanceLightStatusBars = false
                    }
                    AuthScreen()
                } else {
                    key(user.uid) {
                        AuthenticatedPagoDiarioApp(
                            activity = this@MainActivity,
                            user = user,
                            syncRepository = syncRepository,
                            pendingConfirmPopup = pendingConfirmPopup,
                            onConsumeConfirmPopup = { pendingConfirmPopup = false }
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
            pendingConfirmPopup = true
        }
    }
}

@Composable
private fun AuthenticatedPagoDiarioApp(
    activity: FragmentActivity,
    user: FirebaseUser,
    syncRepository: FirestoreSyncRepository,
    pendingConfirmPopup: Boolean,
    onConsumeConfirmPopup: () -> Unit
) {
    val appContext = activity.applicationContext
    val viewModel: PagoDiarioViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                PagoDiarioViewModel(
                    applicationContext = appContext,
                    syncRepository = syncRepository,
                    userId = user.uid,
                    userEmail = user.email,
                    userDisplayName = user.displayName
                )
            }
        }
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.onAppBackgrounded()
            } else if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshBiometricStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(pendingConfirmPopup, viewModel) {
        if (pendingConfirmPopup) {
            viewModel.requestConfirmPopup()
            onConsumeConfirmPopup()
        }
    }

    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val useDarkStatusIcons = state.isReady && state.isUnlocked && state.currentRoute == AppRoute.SETTINGS
    LaunchedEffect(useDarkStatusIcons) {
        WindowInsetsControllerCompat(activity.window, activity.window.decorView)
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
                        activity = activity,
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
                        onClearSample = viewModel::clearSampleEntries,
                        onOpenSettings = { viewModel.navigateTo(AppRoute.SETTINGS) },
                        onLockNow = viewModel::lockNow,
                        onBeforeLaunchExternalPicker = viewModel::suppressNextAutoLock,
                        onUpdateClick = { url ->
                            viewModel.suppressNextAutoLock()
                            openExternalUpdateUrl(activity, url)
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
                        onSignOut = {
                            scope.launch {
                                signOutGoogle(activity)
                            }
                        },
                        onBeforeLaunchExternal = viewModel::suppressNextAutoLock
                    )
                }
            }

            if (state.shouldShowConfirmPopup) {
                ConfirmTodayPopupDialog(
                    today = state.today,
                    dailyAmount = state.preferences.dailyAmount,
                    onConfirmPaid = { viewModel.markToday(PaymentStatus.PAID) },
                    onConfirmUnpaid = { viewModel.markToday(PaymentStatus.UNPAID) },
                    onDismiss = viewModel::dismissConfirmPopup
                )
            } else {
                val updateInfo = state.availableUpdate
                if (state.showUpdateDialog && updateInfo != null) {
                    UpdateAvailableDialog(
                        update = updateInfo,
                        onUpdateClick = {
                            viewModel.suppressNextAutoLock()
                            openExternalUpdateUrl(activity, updateInfo.downloadUrl)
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
