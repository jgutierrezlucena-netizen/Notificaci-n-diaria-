package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.R
import com.example.data.DateUtils
import com.example.data.LockType
import com.example.data.PaymentSchedule
import com.example.security.BiometricStatus
import com.example.ui.theme.NavyInk
import com.example.ui.theme.PaidGreen
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueDark
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfacePill
import com.example.ui.theme.TealSwitchThumb
import com.example.ui.theme.UnpaidRed
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onReminderEnabledChange: (Boolean) -> Unit,
    onFirstTimeChange: (Int, Int) -> Unit,
    onSecondEnabledChange: (Boolean) -> Unit,
    onSecondTimeChange: (Int, Int) -> Unit,
    onSoundEnabledChange: (Boolean) -> Unit,
    onPopupPromptEnabledChange: (Boolean) -> Unit,
    onTestReminder: () -> Unit,
    onMonthlyTargetDaysChange: (String) -> Unit,
    onDailyAmountChange: (String) -> Unit,
    onScheduleChange: (PaymentSchedule) -> Unit,
    onSetLockCredential: (LockType, String, () -> Unit) -> Unit,
    onDisableLock: () -> Unit,
    onVerifyCurrentSecret: suspend (String) -> Boolean,
    onBiometricEnabledChange: (Boolean) -> Unit,
    onAutoLockEnabledChange: (Boolean) -> Unit,
    onClearAllCalendar: () -> Unit,
    onCheckUpdates: () -> Unit,
    onSignOut: () -> Unit,
    onBeforeLaunchExternal: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reminders = state.preferences.reminders
    val security = state.preferences.security
    val schedule = state.preferences.paymentSchedule

    var showFirstTimePicker by remember { mutableStateOf(false) }
    var showSecondTimePicker by remember { mutableStateOf(false) }
    var showMonthDaysPicker by remember { mutableStateOf(false) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var setupCredentialType by remember { mutableStateOf<LockType?>(null) }
    var showVerifyToDisable by remember { mutableStateOf(false) }
    var showBiometricEnrollDialog by remember { mutableStateOf(false) }
    var needLockFirstMessage by remember { mutableStateOf(false) }

    var daysInput by remember(state.preferences.monthlyTargetDays) {
        mutableStateOf(state.preferences.monthlyTargetDays?.toString().orEmpty())
    }
    var amountInput by remember(state.preferences.dailyAmount) {
        mutableStateOf(state.preferences.dailyAmount?.toString().orEmpty())
    }

    var pendingTestAfterPermission by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onReminderEnabledChange(true)
            if (pendingTestAfterPermission) {
                onTestReminder()
            }
        }
        pendingTestAfterPermission = false
    }

    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = TealSwitchThumb,
        checkedTrackColor = RoyalBlueDark,
        uncheckedThumbColor = PureWhite,
        uncheckedTrackColor = SlateMuted.copy(alpha = 0.45f),
        uncheckedBorderColor = Color.Transparent
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureWhite)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Clean header matching Screenshot 1
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("settings_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = NavyInk
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = NavyInk
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 28.dp)
        ) {
            // Daily Reminders Card matching Screenshot 1
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = SurfaceCard
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.reminders_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                                color = NavyInk
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.reminders_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = SlateMuted
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = reminders.enabled,
                            onCheckedChange = { checked ->
                                if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        onReminderEnabledChange(true)
                                    } else {
                                        onBeforeLaunchExternal()
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                } else {
                                    onReminderEnabledChange(checked)
                                }
                            },
                            colors = switchColors,
                            modifier = Modifier.testTag("switch_reminders")
                        )
                    }

                    // Primer horario
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.reminders_first_time),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 17.sp,
                                color = if (reminders.enabled) NavyInk else SlateMuted
                            )
                        )
                        TimePillButton(
                            timeText = DateUtils.formatTime12HourSpanish(
                                reminders.firstHour,
                                reminders.firstMinute
                            ),
                            enabled = reminders.enabled,
                            testTag = "first_time_pill",
                            onClick = { showFirstTimePicker = true }
                        )
                    }

                    // Segundo horario
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.reminders_second_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 18.sp,
                                    color = if (reminders.enabled) NavyInk else SlateMuted
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.reminders_second_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = SlateMuted
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = reminders.secondEnabled,
                            enabled = reminders.enabled,
                            onCheckedChange = onSecondEnabledChange,
                            colors = switchColors,
                            modifier = Modifier.testTag("switch_second_reminder")
                        )
                    }

                    // Hora del segundo
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.reminders_second_time),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 17.sp,
                                color = if (reminders.enabled && reminders.secondEnabled) NavyInk else SlateMuted
                            )
                        )
                        TimePillButton(
                            timeText = DateUtils.formatTime12HourSpanish(
                                reminders.secondHour,
                                reminders.secondMinute
                            ),
                            enabled = reminders.enabled && reminders.secondEnabled,
                            testTag = "second_time_pill",
                            onClick = { showSecondTimePicker = true }
                        )
                    }

                    HorizontalDivider(color = SlateMuted.copy(alpha = 0.16f))

                    // Sonido de notificación
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.reminders_sound_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 17.sp,
                                    color = if (reminders.enabled) NavyInk else SlateMuted
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.reminders_sound_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = reminders.soundEnabled,
                            enabled = reminders.enabled,
                            onCheckedChange = onSoundEnabledChange,
                            colors = switchColors,
                            modifier = Modifier.testTag("switch_reminder_sound")
                        )
                    }

                    // Pestaña emergente
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.reminders_popup_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 17.sp,
                                    color = NavyInk
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.reminders_popup_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = reminders.popupPromptEnabled,
                            onCheckedChange = onPopupPromptEnabledChange,
                            colors = switchColors,
                            modifier = Modifier.testTag("switch_popup_prompt")
                        )
                    }

                    // Test notification button
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        onTestReminder()
                                    } else {
                                        pendingTestAfterPermission = true
                                        onBeforeLaunchExternal()
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                } else {
                                    onTestReminder()
                                }
                            }
                            .testTag("test_reminder_button"),
                        shape = RoundedCornerShape(12.dp),
                        color = SurfacePill
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                tint = RoyalBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_test_reminder),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = RoyalBlue
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Payment days selector card
            PaymentScheduleSettingsCard(
                schedule = schedule,
                onScheduleChange = onScheduleChange,
                onOpenMonthDaysPicker = { showMonthDaysPicker = true }
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Days to pay in month
            Text(
                text = stringResource(R.string.label_days_in_month),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = NavyInk
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = daysInput,
                onValueChange = { raw ->
                    val filtered = raw.filter { it.isDigit() }.take(2)
                    daysInput = filtered
                    onMonthlyTargetDaysChange(filtered)
                },
                placeholder = {
                    Text(
                        text = if (schedule.isEveryDay) {
                            stringResource(R.string.hint_days_in_month)
                        } else {
                            "Automático (${schedule.summarySpanish()})"
                        },
                        color = SlateMuted
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceCard,
                    unfocusedContainerColor = SurfaceCard,
                    focusedBorderColor = RoyalBlue,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = NavyInk,
                    unfocusedTextColor = NavyInk
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_days_in_month")
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Daily quota amount
            Text(
                text = stringResource(R.string.label_daily_amount),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = NavyInk
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = amountInput,
                onValueChange = { raw ->
                    val filtered = raw.filter { it.isDigit() }.take(12)
                    amountInput = filtered
                    onDailyAmountChange(filtered)
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.hint_daily_amount),
                        color = SlateMuted
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceCard,
                    unfocusedContainerColor = SurfaceCard,
                    focusedBorderColor = RoyalBlue,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = NavyInk,
                    unfocusedTextColor = NavyInk
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_daily_amount")
            )

            Spacer(modifier = Modifier.height(28.dp))

            // Security & Biometric section requested by user
            Text(
                text = stringResource(R.string.security_title),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = NavyInk
            )
            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = SurfaceCard
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Current lock status
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (security.isLockActive) Icons.Filled.Lock else Icons.Outlined.LockOpen,
                            contentDescription = null,
                            tint = if (security.isLockActive) RoyalBlue else SlateMuted,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bloqueo de aplicación",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                                color = NavyInk
                            )
                            Text(
                                text = when (security.lockType) {
                                    LockType.PIN -> "PIN numérico activo"
                                    LockType.PASSWORD -> "Contraseña activa"
                                    LockType.NONE -> "Desactivado"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (security.isLockActive) RoyalBlue else SlateMuted
                            )
                        }
                    }

                    // PIN / Password buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SecurityActionPill(
                            icon = Icons.Filled.Pin,
                            label = if (security.lockType == LockType.PIN) "Cambiar PIN" else "Usar PIN",
                            selected = security.lockType == LockType.PIN,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("setup_pin_button"),
                            onClick = {
                                needLockFirstMessage = false
                                setupCredentialType = LockType.PIN
                            }
                        )
                        SecurityActionPill(
                            icon = Icons.Filled.Password,
                            label = if (security.lockType == LockType.PASSWORD) "Cambiar clave" else "Contraseña",
                            selected = security.lockType == LockType.PASSWORD,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("setup_password_button"),
                            onClick = {
                                needLockFirstMessage = false
                                setupCredentialType = LockType.PASSWORD
                            }
                        )
                    }

                    if (security.isLockActive) {
                        TextButton(
                            onClick = { showVerifyToDisable = true },
                            modifier = Modifier
                                .align(Alignment.End)
                                .testTag("disable_lock_button")
                        ) {
                            Text(
                                text = "Desactivar bloqueo",
                                color = UnpaidRed,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                    }

                    HorizontalDivider(color = SlateMuted.copy(alpha = 0.16f))

                    // Fingerprint / Biometric toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fingerprint,
                            contentDescription = null,
                            tint = if (security.biometricEnabled) RoyalBlue else SlateMuted,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.security_fingerprint),
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                                color = NavyInk
                            )
                            val bioSubtitle = when (state.biometricStatus) {
                                BiometricStatus.AVAILABLE -> stringResource(R.string.security_fingerprint_subtitle)
                                BiometricStatus.NONE_ENROLLED -> "Registra una huella en Ajustes del teléfono"
                                BiometricStatus.UNAVAILABLE -> "No disponible en este dispositivo"
                            }
                            Text(
                                text = bioSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = security.biometricEnabled && security.isLockActive,
                            onCheckedChange = { enable ->
                                if (!enable) {
                                    onBiometricEnabledChange(false)
                                } else if (!security.isLockActive) {
                                    needLockFirstMessage = true
                                } else if (state.biometricStatus == BiometricStatus.AVAILABLE) {
                                    onBiometricEnabledChange(true)
                                } else if (state.biometricStatus == BiometricStatus.NONE_ENROLLED) {
                                    showBiometricEnrollDialog = true
                                }
                            },
                            colors = switchColors,
                            enabled = !enableBlockedByMissingHardware(state.biometricStatus),
                            modifier = Modifier.testTag("switch_fingerprint")
                        )
                    }

                    if (needLockFirstMessage && !security.isLockActive) {
                        Text(
                            text = "Primero configura un PIN o contraseña como respaldo para activar la huella dactilar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = UnpaidRed
                        )
                    }

                    if (security.isLockActive) {
                        HorizontalDivider(color = SlateMuted.copy(alpha = 0.16f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Bloquear al salir",
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.Medium,
                                        color = NavyInk
                                    )
                                )
                                Text(
                                    text = "Pide tu clave o huella al volver a la app",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = security.autoLockEnabled,
                                onCheckedChange = onAutoLockEnabledChange,
                                colors = switchColors,
                                modifier = Modifier.testTag("switch_auto_lock")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // App Version & Manual Update Check Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = SurfaceCard
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.update_check_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                            color = NavyInk
                        )
                        Text(
                            text = "Versión actual: v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(
                        onClick = onCheckUpdates,
                        enabled = !state.isCheckingUpdate,
                        modifier = Modifier.testTag("check_updates_button")
                    ) {
                        Text(
                            text = if (state.isCheckingUpdate) {
                                stringResource(R.string.update_checking)
                            } else {
                                "Verificar"
                            },
                            color = RoyalBlue,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Account & Cloud Sync Card
            Text(
                text = stringResource(R.string.account_section_title),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = NavyInk
            )
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = SurfaceCard
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = SurfacePill,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (state.isCloudSynced) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                                    contentDescription = null,
                                    tint = if (state.isCloudSynced) PaidGreen else SlateMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.userDisplayName?.takeIf { it.isNotBlank() } ?: "Cuenta de Google",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                                color = NavyInk
                            )
                            if (!state.userEmail.isNullOrBlank()) {
                                Text(
                                    text = state.userEmail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted
                                )
                            }
                            Text(
                                text = if (state.isCloudSynced) {
                                    stringResource(R.string.account_synced_status)
                                } else {
                                    "Guardado localmente • esperando conexión"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.isCloudSynced) PaidGreen else SlateMuted
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onSignOut)
                            .testTag("sign_out_button"),
                        shape = RoundedCornerShape(12.dp),
                        color = SurfacePill
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                tint = NavyInk,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.account_sign_out),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NavyInk
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Destructive action matching Screenshot 1 bottom button
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TextButton(
                    onClick = { showClearAllDialog = true },
                    modifier = Modifier.testTag("clear_all_calendar_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_clear_calendar),
                        color = UnpaidRed,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                }
            }
        }
    }

    // Time picker dialogs
    if (showFirstTimePicker) {
        TimePickerModal(
            initialHour = reminders.firstHour,
            initialMinute = reminders.firstMinute,
            title = "Primer horario",
            onDismiss = { showFirstTimePicker = false },
            onConfirm = { h, m ->
                onFirstTimeChange(h, m)
                showFirstTimePicker = false
            }
        )
    }

    if (showSecondTimePicker) {
        TimePickerModal(
            initialHour = reminders.secondHour,
            initialMinute = reminders.secondMinute,
            title = "Hora del segundo",
            onDismiss = { showSecondTimePicker = false },
            onConfirm = { h, m ->
                onSecondTimeChange(h, m)
                showSecondTimePicker = false
            }
        )
    }

    if (showMonthDaysPicker) {
        PaymentMonthDaysDialog(
            initialSelectedDays = schedule.selectedMonthDays,
            onDismiss = { showMonthDaysPicker = false },
            onConfirm = { selected ->
                onScheduleChange(schedule.copy(selectedMonthDays = selected))
                showMonthDaysPicker = false
            }
        )
    }

    // Setup PIN / Password Dialog
    val setupType = setupCredentialType
    if (setupType != null) {
        SetupCredentialDialog(
            type = setupType,
            onDismiss = { setupCredentialType = null },
            onSave = { secret ->
                onSetLockCredential(setupType, secret) {
                    setupCredentialType = null
                }
            }
        )
    }

    // Verify secret before disabling lock
    if (showVerifyToDisable) {
        VerifySecretDialog(
            lockType = security.lockType,
            onDismiss = { showVerifyToDisable = false },
            onConfirm = { attempt, onError ->
                scope.launch {
                    val ok = onVerifyCurrentSecret(attempt)
                    if (ok) {
                        onDisableLock()
                        showVerifyToDisable = false
                    } else {
                        onError("Clave incorrecta")
                    }
                }
            }
        )
    }

    // Confirm Clear All Calendar Dialog
    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text("¿Borrar todo el calendario?") },
            text = {
                Text("Se eliminarán todos los días marcados y las fotos de recibos guardadas. Esta acción no se puede deshacer.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllCalendar()
                        showClearAllDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = UnpaidRed)
                ) {
                    Text("Borrar todo")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Biometric enrollment guide dialog
    if (showBiometricEnrollDialog) {
        AlertDialog(
            onDismissRequest = { showBiometricEnrollDialog = false },
            title = { Text("Huella no configurada") },
            text = {
                Text("Primero registra tu huella dactilar en la configuración de seguridad del teléfono para usarla en PagoDiario.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBiometricEnrollDialog = false
                        onBeforeLaunchExternal()
                        val enrollIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            Intent(Settings.ACTION_BIOMETRIC_ENROLL)
                        } else {
                            Intent(Settings.ACTION_SECURITY_SETTINGS)
                        }
                        runCatching { context.startActivity(enrollIntent) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue)
                ) {
                    Text("Abrir ajustes")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBiometricEnrollDialog = false }) {
                    Text("Cerrar")
                }
            }
        )
    }
}

private fun enableBlockedByMissingHardware(status: BiometricStatus): Boolean =
    status == BiometricStatus.UNAVAILABLE

@Composable
private fun TimePillButton(
    timeText: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = SurfacePill.copy(alpha = if (enabled) 1f else 0.55f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = timeText,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = if (enabled) NavyInk else SlateMuted
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = null,
                tint = if (enabled) NavyInk else SlateMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SecurityActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) RoyalBlue else SurfacePill
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) PureWhite else NavyInk,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) PureWhite else NavyInk
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerModal(
    initialHour: Int,
    initialMinute: Int,
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = false
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(state.hour, state.minute) },
                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue)
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun SetupCredentialDialog(
    type: LockType,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var first by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showText by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val isPin = type == LockType.PIN
    val keyboardType = if (isPin) KeyboardType.NumberPassword else KeyboardType.Password

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isPin) "Configurar PIN" else "Configurar contraseña",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (isPin) {
                        "Ingresa un PIN numérico de 4 a 6 dígitos."
                    } else {
                        "Crea una contraseña de al menos 4 caracteres."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateMuted
                )

                OutlinedTextField(
                    value = first,
                    onValueChange = { value ->
                        first = if (isPin) value.filter { it.isDigit() }.take(6) else value
                        errorMsg = null
                    },
                    label = { Text(if (isPin) "Nuevo PIN" else "Nueva contraseña") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    visualTransformation = if (showText) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showText = !showText }) {
                            Icon(
                                imageVector = if (showText) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = stringResource(R.string.cd_toggle_password)
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_secret_input")
                )

                OutlinedTextField(
                    value = confirm,
                    onValueChange = { value ->
                        confirm = if (isPin) value.filter { it.isDigit() }.take(6) else value
                        errorMsg = null
                    },
                    label = { Text(if (isPin) "Confirmar PIN" else "Confirmar contraseña") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    visualTransformation = if (showText) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_secret_confirm")
                )

                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = UnpaidRed
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val minLen = 4
                    when {
                        first.length < minLen -> errorMsg = "Debe tener al menos 4 ${if (isPin) "dígitos" else "caracteres"}."
                        first != confirm -> errorMsg = "No coinciden. Inténtalo de nuevo."
                        else -> onSave(first)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                modifier = Modifier.testTag("save_credential_button")
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun VerifySecretDialog(
    lockType: LockType,
    onDismiss: () -> Unit,
    onConfirm: (String, (String) -> Unit) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val isPin = lockType == LockType.PIN

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Confirmar identidad", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isPin) "Ingresa tu PIN actual para desactivar el bloqueo." else "Ingresa tu contraseña actual para desactivar el bloqueo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateMuted
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = if (isPin) it.filter { ch -> ch.isDigit() }.take(6) else it
                        errorMsg = null
                    },
                    label = { Text(if (isPin) "PIN actual" else "Contraseña actual") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (isPin) KeyboardType.NumberPassword else KeyboardType.Password
                    ),
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = UnpaidRed)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(input) { errorMsg = it } },
                colors = ButtonDefaults.buttonColors(containerColor = UnpaidRed)
            ) {
                Text("Desactivar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
