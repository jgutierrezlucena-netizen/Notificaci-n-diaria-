package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.R
import com.example.data.AppDatabase
import com.example.data.AppPreferences
import com.example.data.DateUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val slot = intent.getIntExtra(EXTRA_SLOT, 1001)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = AppPreferences(context).getSnapshot()
                // Always schedule the next day's alarm first so reminders stay chained reliably
                ReminderScheduler.applySettings(context, prefs.reminders)

                if (!prefs.reminders.enabled) return@launch

                val dao = AppDatabase.getInstance(context).paymentDao()
                val schedule = prefs.paymentSchedule
                val today = DateUtils.today()
                val yesterday = DateUtils.addDays(today, -1)

                // 1. Check if yesterday was a scheduled payment day and still has no confirmation
                if (schedule.isPaymentDay(yesterday)) {
                    val yesterdayIso = yesterday.toIsoString()
                    val yesterdayEntry = dao.getByDate(yesterdayIso)
                    if (yesterdayEntry == null) {
                        ReminderScheduler.showImmediateNotification(
                            context = context,
                            soundEnabled = prefs.reminders.soundEnabled,
                            notificationId = slot + ReminderScheduler.YESTERDAY_NOTIFICATION_OFFSET,
                            title = context.getString(R.string.notification_yesterday_title),
                            body = context.getString(
                                R.string.notification_yesterday_body,
                                DateUtils.formatFullSpanishDate(yesterday)
                            ),
                            targetDateIso = yesterdayIso
                        )
                    }
                }

                // 2. Check if today is a scheduled payment day, it is 12:00 PM or later, and still has no confirmation
                val isAfterNoon = DateUtils.hourOfDayFromMillis(System.currentTimeMillis()) >= 12
                if (isAfterNoon && schedule.isPaymentDay(today)) {
                    val todayIso = today.toIsoString()
                    val todayEntry = dao.getByDate(todayIso)
                    if (todayEntry == null) {
                        ReminderScheduler.showImmediateNotification(
                            context = context,
                            soundEnabled = prefs.reminders.soundEnabled,
                            notificationId = slot,
                            title = context.getString(R.string.notification_title),
                            body = context.getString(R.string.notification_body),
                            targetDateIso = todayIso
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_SLOT = "extra_slot"
    }
}
