package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.AppDatabase
import com.example.data.AppPreferences
import com.example.data.DateUtils
import com.example.data.PaymentStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val slot = intent.getIntExtra(EXTRA_SLOT, 1001)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val todayIso = DateUtils.today().toIsoString()
                val todayEntry = AppDatabase.getInstance(context).paymentDao().getByDate(todayIso)
                if (todayEntry?.paymentStatus == PaymentStatus.PAID) {
                    return@launch
                }
                val prefs = AppPreferences(context).getSnapshot()
                ReminderScheduler.showImmediateNotification(
                    context = context,
                    soundEnabled = prefs.reminders.soundEnabled,
                    notificationId = slot
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_SLOT = "extra_slot"
    }
}
