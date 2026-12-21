package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.PaymentSchedule
import com.example.data.PaymentScheduleMode
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.NavyInk
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfacePill

@Composable
fun PaymentScheduleSettingsCard(
    schedule: PaymentSchedule,
    onScheduleChange: (PaymentSchedule) -> Unit,
    onOpenMonthDaysPicker: () -> Unit
) {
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
                Icon(
                    imageVector = Icons.Filled.CalendarMonth,
                    contentDescription = null,
                    tint = RoyalBlue,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.schedule_section_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                        color = NavyInk
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = schedule.summarySpanish(),
                        style = MaterialTheme.typography.bodySmall,
                        color = RoyalBlue,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Mode segmented toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ScheduleModePill(
                    label = stringResource(R.string.schedule_mode_weekdays),
                    selected = schedule.mode == PaymentScheduleMode.WEEKDAYS,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("schedule_mode_weekdays"),
                    onClick = {
                        onScheduleChange(schedule.copy(mode = PaymentScheduleMode.WEEKDAYS))
                    }
                )
                ScheduleModePill(
                    label = stringResource(R.string.schedule_mode_month_days),
                    selected = schedule.mode == PaymentScheduleMode.MONTH_DAYS,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("schedule_mode_month_days"),
                    onClick = {
                        onScheduleChange(schedule.copy(mode = PaymentScheduleMode.MONTH_DAYS))
                    }
                )
            }

            if (schedule.mode == PaymentScheduleMode.WEEKDAYS) {
                // 7 weekday chips (L M M J V S D)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    for (isoDay in 1..7) {
                        val selected = isoDay in schedule.selectedWeekdays
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .minimumInteractiveComponentSize()
                                .padding(3.dp)
                                .clip(CircleShape)
                                .background(if (selected) RoyalBlue else PureWhite)
                                .border(
                                    width = 1.5.dp,
                                    color = if (selected) RoyalBlue else SlateMuted.copy(alpha = 0.35f),
                                    shape = CircleShape
                                )
                                .clickable {
                                    val next = if (selected) {
                                        if (schedule.selectedWeekdays.size > 1) {
                                            schedule.selectedWeekdays - isoDay
                                        } else {
                                            schedule.selectedWeekdays
                                        }
                                    } else {
                                        schedule.selectedWeekdays + isoDay
                                    }
                                    onScheduleChange(schedule.copy(selectedWeekdays = next))
                                }
                                .testTag("weekday_chip_$isoDay"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = PaymentSchedule.initialLetter(isoDay),
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = if (selected) PureWhite else NavyInk
                            )
                        }
                    }
                }

                // Quick presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickPresetChip(
                        label = "Todos",
                        selected = schedule.selectedWeekdays == PaymentSchedule.ALL_WEEKDAYS,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onScheduleChange(schedule.copy(selectedWeekdays = PaymentSchedule.ALL_WEEKDAYS))
                        }
                    )
                    QuickPresetChip(
                        label = "Lun–Vie",
                        selected = schedule.selectedWeekdays == PaymentSchedule.MON_TO_FRI,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onScheduleChange(schedule.copy(selectedWeekdays = PaymentSchedule.MON_TO_FRI))
                        }
                    )
                    QuickPresetChip(
                        label = "Lun–Sáb",
                        selected = schedule.selectedWeekdays == PaymentSchedule.MON_TO_SAT,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onScheduleChange(schedule.copy(selectedWeekdays = PaymentSchedule.MON_TO_SAT))
                        }
                    )
                }
            } else {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenMonthDaysPicker)
                        .testTag("open_month_days_picker"),
                    shape = RoundedCornerShape(12.dp),
                    color = SurfacePill
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.schedule_select_month_days),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = RoyalBlue
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleModePill(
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
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) PureWhite else NavyInk
            )
        }
    }
}

@Composable
private fun QuickPresetChip(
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
        color = if (selected) RoyalBlue.copy(alpha = 0.14f) else PureWhite,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) RoyalBlue else SlateMuted.copy(alpha = 0.28f)
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) RoyalBlue else NavyInk
            )
        }
    }
}

@Composable
fun PaymentMonthDaysDialog(
    initialSelectedDays: Set<Int>,
    onDismiss: () -> Unit,
    onConfirm: (Set<Int>) -> Unit
) {
    var selectedDays by remember(initialSelectedDays) {
        mutableStateOf(if (initialSelectedDays.isEmpty()) setOf(1) else initialSelectedDays)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Días de pago del mes",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Selecciona los días del mes en los que corresponde pagar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickPresetChip(
                        label = "Todos",
                        selected = selectedDays.size == 31,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedDays = PaymentSchedule.DEFAULT_MONTH_DAYS }
                    )
                    QuickPresetChip(
                        label = "1, 15 y 30",
                        selected = selectedDays == PaymentSchedule.BIWEEKLY_MONTH_DAYS,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedDays = PaymentSchedule.BIWEEKLY_MONTH_DAYS }
                    )
                }

                // 7-column grid for days 1..31
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (row in 0..4) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (col in 0..6) {
                                val day = row * 7 + col + 1
                                if (day <= 31) {
                                    val isSelected = day in selectedDays
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .background(if (isSelected) RoyalBlue else SurfaceCard)
                                            .clickable {
                                                selectedDays = if (isSelected) {
                                                    if (selectedDays.size > 1) selectedDays - day else selectedDays
                                                } else {
                                                    selectedDays + day
                                                }
                                            }
                                            .testTag("month_day_option_$day"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = day.toString(),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) PureWhite else NavyInk
                                        )
                                    }
                                } else {
                                    Spacer(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedDays) },
                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                modifier = Modifier.testTag("save_month_days_button")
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
fun PaymentScheduleQuickDialog(
    schedule: PaymentSchedule,
    onScheduleChange: (PaymentSchedule) -> Unit,
    onDismiss: () -> Unit
) {
    var showMonthDaysPicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Seleccionar días de pago",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            PaymentScheduleSettingsCard(
                schedule = schedule,
                onScheduleChange = onScheduleChange,
                onOpenMonthDaysPicker = { showMonthDaysPicker = true }
            )
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                modifier = Modifier.testTag("close_quick_schedule_dialog")
            ) {
                Text("Listo")
            }
        }
    )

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
}
