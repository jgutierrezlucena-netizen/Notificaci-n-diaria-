package com.example.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.DateKey
import com.example.data.DateUtils
import com.example.data.PaymentDayEntity
import com.example.data.PaymentSchedule
import com.example.data.PaymentStatus
import com.example.data.YearMonthKey
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.NavyInk
import com.example.ui.theme.PaidGreen
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueDark
import com.example.ui.theme.RoyalBlueLight
import com.example.ui.theme.SlateLight
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceToday
import com.example.ui.theme.UnpaidRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: MainUiState,
    onMarkToday: (PaymentStatus) -> Unit,
    onMarkDay: (DateKey, PaymentStatus) -> Unit,
    onClearDay: (DateKey) -> Unit,
    onUpdateNote: (DateKey, String) -> Unit,
    onAttachReceipt: (DateKey, android.net.Uri) -> Unit,
    onRemoveReceipt: (DateKey) -> Unit,
    onChangeMonth: (Int) -> Unit,
    onScheduleChange: (PaymentSchedule) -> Unit,
    onClearSample: () -> Unit,
    onOpenSettings: () -> Unit,
    onLockNow: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onBeforeLaunchExternalPicker: () -> Unit,
    onUpdateClick: (String) -> Unit,
    onDismissUpdateBanner: () -> Unit
) {
    val context = LocalContext.current
    var selectedDate by remember { mutableStateOf<DateKey?>(null) }
    var receiptTargetDate by remember { mutableStateOf<DateKey?>(null) }
    var previewReceiptDate by remember { mutableStateOf<DateKey?>(null) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var askedNotificationOnce by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onRefreshPermissions()
    }

    LaunchedEffect(
        state.isReady,
        state.preferences.reminders.enabled,
        state.hasNotificationPermission,
        askedNotificationOnce
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            state.isReady &&
            state.preferences.reminders.enabled &&
            !state.hasNotificationPermission &&
            !askedNotificationOnce
        ) {
            askedNotificationOnce = true
            onBeforeLaunchExternalPicker()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = receiptTargetDate
        if (uri != null && target != null) {
            onAttachReceipt(target, uri)
        }
        receiptTargetDate = null
    }

    fun launchReceiptPicker(forDate: DateKey) {
        receiptTargetDate = forDate
        onBeforeLaunchExternalPicker()
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val scrollState = rememberScrollState()
    val todayEntry = state.todayEntry
    val todayIsPaid = todayEntry?.paymentStatus == PaymentStatus.PAID
    val todayIsUnpaid = todayEntry?.paymentStatus == PaymentStatus.UNPAID
    val todayHasReceipt = !todayEntry?.receiptPath.isNullOrEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(scrollState)
            .navigationBarsPadding()
    ) {
        // Deep royal blue hero header matching screenshot
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(RoyalBlueLight, RoyalBlue, RoyalBlueDark)
                    )
                )
                .statusBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .align(Alignment.Center)
                    .padding(horizontal = 20.dp)
                    .padding(top = 4.dp, bottom = 24.dp)
            ) {
                // Top action row (Version badge on left + Lock & Settings on right)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = PureWhite.copy(alpha = 0.16f),
                        modifier = Modifier.testTag("home_version_badge")
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.3.sp
                            ),
                            color = PureWhite.copy(alpha = 0.92f),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.preferences.security.isLockActive) {
                            IconButton(
                                onClick = onLockNow,
                                modifier = Modifier.testTag("lock_now_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = stringResource(R.string.cd_lock_app),
                                    tint = PureWhite.copy(alpha = 0.9f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("open_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = stringResource(R.string.cd_settings),
                                tint = PureWhite,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.header_question),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 48.sp,
                        lineHeight = 50.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = PureWhite
                )

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val yesBg by animateColorAsState(
                        targetValue = if (todayIsPaid) Color(0xFFE7F7EC) else PureWhite,
                        animationSpec = spring(),
                        label = "yesBg"
                    )
                    val yesTextColor by animateColorAsState(
                        targetValue = if (todayIsPaid) PaidGreen else RoyalBlue,
                        animationSpec = spring(),
                        label = "yesText"
                    )
                    Button(
                        onClick = { onMarkToday(PaymentStatus.PAID) },
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .testTag("btn_yes_paid"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = yesBg,
                            contentColor = yesTextColor
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        if (todayIsPaid) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = stringResource(R.string.btn_yes_paid),
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            letterSpacing = 0.5.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    val noBg by animateColorAsState(
                        targetValue = if (todayIsUnpaid) UnpaidRed else Color.Transparent,
                        animationSpec = spring(),
                        label = "noBg"
                    )
                    val noBorder by animateColorAsState(
                        targetValue = if (todayIsUnpaid) UnpaidRed else PureWhite.copy(alpha = 0.85f),
                        animationSpec = spring(),
                        label = "noBorder"
                    )
                    OutlinedButton(
                        onClick = { onMarkToday(PaymentStatus.UNPAID) },
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .testTag("btn_no_paid"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, noBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = noBg,
                            contentColor = PureWhite
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.btn_no_paid),
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            letterSpacing = 0.5.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Paperclip + Agregar recibo / Ver recibo row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (todayHasReceipt) {
                                    previewReceiptDate = state.today
                                } else {
                                    launchReceiptPicker(state.today)
                                }
                            }
                            .padding(vertical = 10.dp, horizontal = 4.dp)
                            .testTag("add_receipt_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (todayHasReceipt) Icons.Outlined.ReceiptLong else Icons.Filled.AttachFile,
                            contentDescription = stringResource(R.string.cd_add_receipt),
                            tint = PureWhite.copy(alpha = 0.95f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (todayHasReceipt) {
                                stringResource(R.string.action_view_receipt)
                            } else {
                                stringResource(R.string.action_add_receipt)
                            },
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = PureWhite.copy(alpha = 0.95f)
                        )
                    }

                    if (todayHasReceipt) {
                        Text(
                            text = "•",
                            color = PureWhite.copy(alpha = 0.6f)
                        )
                        Text(
                            text = "Cambiar",
                            style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                            color = PureWhite.copy(alpha = 0.85f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { launchReceiptPicker(state.today) }
                                .padding(vertical = 10.dp, horizontal = 6.dp)
                        )
                    }
                }
            }
        }

        // Body section: Update Banner + Calendar + Stats + Sample Banner
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 20.dp)
                .padding(top = 20.dp, bottom = 28.dp)
        ) {
            val updateInfo = state.availableUpdate
            if (state.showUpdateBanner && updateInfo != null) {
                UpdateAvailableBanner(
                    update = updateInfo,
                    onUpdateClick = { onUpdateClick(updateInfo.downloadUrl) },
                    onDismissClick = onDismissUpdateBanner
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (state.preferences.reminders.enabled && !state.hasNotificationPermission) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = UnpaidRed.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, UnpaidRed.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsOff,
                            contentDescription = null,
                            tint = UnpaidRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.banner_notifications_disabled),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = NavyInk,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                onBeforeLaunchExternalPicker()
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotificationOnce) {
                                    askedNotificationOnce = true
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    }
                                    runCatching { context.startActivity(intent) }
                                }
                            },
                            modifier = Modifier.testTag("enable_notifications_banner_btn")
                        ) {
                            Text(
                                text = stringResource(R.string.action_enable_notifications),
                                fontWeight = FontWeight.Bold,
                                color = UnpaidRed
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            val missedYesterday = state.missedYesterdayDate
            if (missedYesterday != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, RoyalBlue.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = RoyalBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(
                                R.string.banner_missed_yesterday,
                                DateUtils.formatFullSpanishDate(missedYesterday)
                            ),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = NavyInk,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { selectedDate = missedYesterday },
                            modifier = Modifier.testTag("confirm_missed_yesterday_btn")
                        ) {
                            Text(
                                text = stringResource(R.string.action_confirm_now),
                                fontWeight = FontWeight.Bold,
                                color = RoyalBlue
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Month navigation header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = state.displayedMonth.displayTitleSpanish(),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 31.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = NavyInk
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onChangeMonth(-1) },
                        modifier = Modifier.testTag("prev_month_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.cd_prev_month),
                            tint = NavyInk,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    IconButton(
                        onClick = { onChangeMonth(1) },
                        modifier = Modifier.testTag("next_month_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.cd_next_month),
                            tint = SlateLight,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            val schedule = state.preferences.paymentSchedule
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { showScheduleDialog = true }
                    .testTag("home_schedule_pill"),
                shape = RoundedCornerShape(20.dp),
                color = SurfaceCard
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(RoyalBlue, CircleShape)
                    )
                    Text(
                        text = "Días de pago: ${schedule.summarySpanish()}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        ),
                        color = RoyalBlue
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Weekday labels: L M M J V S D
            val weekDays = listOf("L", "M", "M", "J", "V", "S", "D")
            Row(modifier = Modifier.fillMaxWidth()) {
                weekDays.forEach { label ->
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp,
                        color = SlateMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Interactive Month Calendar Grid
            CalendarGrid(
                yearMonth = state.displayedMonth,
                today = state.today,
                entriesByDate = state.entriesByDate,
                schedule = schedule,
                onDayClick = { selectedDate = it }
            )

            Spacer(modifier = Modifier.height(28.dp))

            // Summary stats rows matching Screenshot 2
            StatsSection(stats = state.stats)

            // Optional money summary when user configured daily quota amount
            val paidAmt = state.stats.totalPaidAmount
            val pendingAmt = state.stats.totalPendingAmount
            if (paidAmt != null && pendingAmt != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceCard
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Total pagado",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                            Text(
                                text = DateUtils.formatCurrencyDot(paidAmt),
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp,
                                color = PaidGreen
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Por pagar",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                            Text(
                                text = DateUtils.formatCurrencyDot(pendingAmt),
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp,
                                color = UnpaidRed
                            )
                        }
                    }
                }
            }

            // Sample data pill banner matching Screenshot 2
            if (state.hasSampleEntries) {
                Spacer(modifier = Modifier.height(22.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = SurfaceCard
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.banner_sample_days),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                lineHeight = 18.sp
                            ),
                            color = SlateMuted,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onClearSample,
                            modifier = Modifier.testTag("clear_sample_button")
                        ) {
                            Text(
                                text = stringResource(R.string.action_clear_sample),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = RoyalBlue
                            )
                        }
                    }
                }
            }
        }
    }

    // Bottom sheet for editing any tapped calendar day
    val activeDay = selectedDate
    if (activeDay != null) {
        val entry = state.entriesByDate[activeDay.toIsoString()]
        DayDetailSheet(
            dateKey = activeDay,
            entry = entry,
            onDismiss = { selectedDate = null },
            onMarkPaid = {
                onMarkDay(activeDay, PaymentStatus.PAID)
                selectedDate = null
            },
            onMarkUnpaid = {
                onMarkDay(activeDay, PaymentStatus.UNPAID)
                selectedDate = null
            },
            onClear = {
                onClearDay(activeDay)
                selectedDate = null
            },
            onSaveNote = { note -> onUpdateNote(activeDay, note) },
            onAddReceipt = {
                selectedDate = null
                launchReceiptPicker(activeDay)
            },
            onViewReceipt = {
                selectedDate = null
                previewReceiptDate = activeDay
            }
        )
    }

    // Full-screen receipt preview modal
    val previewDate = previewReceiptDate
    if (previewDate != null) {
        val entry = state.entriesByDate[previewDate.toIsoString()]
        if (entry != null && !entry.receiptPath.isNullOrEmpty()) {
            ReceiptPreviewDialog(
                dateKey = previewDate,
                entry = entry,
                onDismiss = { previewReceiptDate = null },
                onReplace = {
                    previewReceiptDate = null
                    launchReceiptPicker(previewDate)
                },
                onDelete = {
                    onRemoveReceipt(previewDate)
                    previewReceiptDate = null
                }
            )
        } else {
            previewReceiptDate = null
        }
    }

    if (showScheduleDialog) {
        PaymentScheduleQuickDialog(
            schedule = state.preferences.paymentSchedule,
            onScheduleChange = onScheduleChange,
            onDismiss = { showScheduleDialog = false }
        )
    }
}

@Composable
private fun CalendarGrid(
    yearMonth: YearMonthKey,
    today: DateKey,
    entriesByDate: Map<String, PaymentDayEntity>,
    schedule: PaymentSchedule,
    onDayClick: (DateKey) -> Unit
) {
    val firstOffset = yearMonth.firstDayOfWeekMondayIndex()
    val daysCount = yearMonth.daysInMonth()
    val totalSlots = firstOffset + daysCount
    val rows = (totalSlots + 6) / 7

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in 0 until rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                for (col in 0..6) {
                    val slotIndex = row * 7 + col
                    val dayNumber = slotIndex - firstOffset + 1
                    if (dayNumber < 1 || dayNumber > daysCount) {
                        Spacer(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                        )
                    } else {
                        val dateKey = DateKey(yearMonth.year, yearMonth.month, dayNumber)
                        val entry = entriesByDate[dateKey.toIsoString()]
                        val isToday = dateKey == today
                        val isFuture = dateKey > today
                        val isScheduled = schedule.isPaymentDay(dateKey)

                        CalendarDayCell(
                            dayNumber = dayNumber,
                            entry = entry,
                            isToday = isToday,
                            isFuture = isFuture,
                            isScheduled = isScheduled,
                            showScheduleMarkers = !schedule.isEveryDay,
                            modifier = Modifier.weight(1f),
                            onClick = { onDayClick(dateKey) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    dayNumber: Int,
    entry: PaymentDayEntity?,
    isToday: Boolean,
    isFuture: Boolean,
    isScheduled: Boolean,
    showScheduleMarkers: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val status = entry?.paymentStatus
    val hasReceipt = !entry?.receiptPath.isNullOrEmpty()

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .padding(2.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("calendar_day_$dayNumber"),
        contentAlignment = Alignment.Center
    ) {
        val circleModifier = when (status) {
            PaymentStatus.PAID -> Modifier
                .size(44.dp)
                .background(PaidGreen, CircleShape)

            PaymentStatus.UNPAID -> Modifier
                .size(44.dp)
                .background(PureWhite, CircleShape)
                .border(2.dp, UnpaidRed, CircleShape)

            null -> when {
                isToday && isScheduled && showScheduleMarkers -> Modifier
                    .size(44.dp)
                    .background(SurfaceToday, CircleShape)
                    .border(1.5.dp, RoyalBlue.copy(alpha = 0.55f), CircleShape)

                isToday -> Modifier
                    .size(44.dp)
                    .background(SurfaceToday, CircleShape)

                showScheduleMarkers && isScheduled -> Modifier
                    .size(44.dp)
                    .border(1.3.dp, RoyalBlue.copy(alpha = 0.35f), CircleShape)

                else -> Modifier.size(44.dp)
            }
        }

        val textColor = when (status) {
            PaymentStatus.PAID -> PureWhite
            PaymentStatus.UNPAID -> UnpaidRed
            null -> when {
                showScheduleMarkers && !isScheduled -> SlateLight.copy(alpha = 0.65f)
                isFuture -> SlateLight
                else -> NavyInk
            }
        }

        Box(modifier = circleModifier, contentAlignment = Alignment.Center) {
            Text(
                text = dayNumber.toString(),
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = textColor
            )
            if (hasReceipt) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 5.dp)
                        .size(5.dp)
                        .background(
                            color = if (status == PaymentStatus.PAID) PureWhite else RoyalBlue,
                            shape = CircleShape
                        )
                )
            }
        }
    }
}

@Composable
private fun StatsSection(stats: MonthStats) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        StatRow(
            label = stringResource(R.string.stat_days_to_pay),
            value = stats.daysToPay.toString(),
            valueColor = NavyInk
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .border(1.8.dp, SlateMuted, CircleShape)
            )
        }

        StatRow(
            label = stringResource(R.string.stat_days_paid),
            value = stats.daysPaid.toString(),
            valueColor = PaidGreen
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .background(PaidGreen, CircleShape)
            )
        }

        StatRow(
            label = stringResource(R.string.stat_days_unpaid),
            value = stats.daysUnpaid.toString(),
            valueColor = UnpaidRed
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .border(1.8.dp, UnpaidRed, CircleShape)
            )
        }

        StatRow(
            label = stringResource(R.string.stat_streak),
            value = stats.currentStreak.toString(),
            valueColor = NavyInk
        ) {
            Icon(
                imageVector = Icons.Filled.LocalFireDepartment,
                contentDescription = null,
                tint = RoyalBlue,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun StatRow(
    label: String,
    value: String,
    valueColor: Color,
    leading: @Composable () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(26.dp),
            contentAlignment = Alignment.Center
        ) {
            leading()
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp),
            color = NavyInk,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 26.sp,
            color = valueColor
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayDetailSheet(
    dateKey: DateKey,
    entry: PaymentDayEntity?,
    onDismiss: () -> Unit,
    onMarkPaid: () -> Unit,
    onMarkUnpaid: () -> Unit,
    onClear: () -> Unit,
    onSaveNote: (String) -> Unit,
    onAddReceipt: () -> Unit,
    onViewReceipt: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var noteText by remember(dateKey, entry?.note) { mutableStateOf(entry?.note.orEmpty()) }
    val hasReceipt = !entry?.receiptPath.isNullOrEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PureWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
        ) {
            Text(
                text = DateUtils.formatFullSpanishDate(dateKey),
                style = MaterialTheme.typography.headlineMedium,
                color = NavyInk
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = when (entry?.paymentStatus) {
                    PaymentStatus.PAID -> "Estado actual: Pagado"
                    PaymentStatus.UNPAID -> "Estado actual: Sin pagar"
                    null -> "Estado actual: Sin marcar"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = when (entry?.paymentStatus) {
                    PaymentStatus.PAID -> PaidGreen
                    PaymentStatus.UNPAID -> UnpaidRed
                    null -> SlateMuted
                }
            )

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onMarkPaid,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("sheet_mark_paid"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PaidGreen)
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pagado", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onMarkUnpaid,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("sheet_mark_unpaid"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.5.dp, UnpaidRed),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = UnpaidRed)
                ) {
                    Text("No pagué", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("Nota opcional") },
                placeholder = { Text("Ej. Transferencia o efectivo") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RoyalBlue,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                )
            )

            if (noteText != entry?.note.orEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = { onSaveNote(noteText) },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Guardar nota", fontWeight = FontWeight.Bold, color = RoyalBlue)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { if (hasReceipt) onViewReceipt() else onAddReceipt() },
                shape = RoundedCornerShape(14.dp),
                color = SurfaceCard
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (hasReceipt) Icons.Outlined.ReceiptLong else Icons.Filled.AttachFile,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (hasReceipt) "Ver recibo adjunto" else "Adjuntar foto del recibo",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = NavyInk,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = SlateMuted
                    )
                }
            }

            if (entry != null) {
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = onClear,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .testTag("sheet_clear_day")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = UnpaidRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Quitar marca de este día", color = UnpaidRed)
                }
            }
        }
    }
}
