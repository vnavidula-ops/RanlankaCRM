package com.example.callcrm.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.callcrm.CallCrmApplication
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.notifications.NotificationHelper
import com.example.callcrm.reminders.ReminderScheduler
import com.example.callcrm.util.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? CallCrmApplication ?: return
        val action = intent.action ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = app.repository
                val prefs = repo.preferences
                val settings = prefs.getSettings()

                // Reschedule next day's alarm right away
                ReminderScheduler.scheduleAll(context.applicationContext, settings)

                if (!settings.remindersEnabled) return@launch

                repo.syncNow()
                val records = repo.sharedState.value.records
                val today = FormatUtils.todayDate()

                when (action) {
                    ACTION_MORNING_SUMMARY -> {
                        val dueToday = records.filter { CrmRepository.needsFollowUp(it, today) }
                        val summaryKey = "morning_summary_$today"
                        if (dueToday.isNotEmpty() && !prefs.isNotifiedKeyPresent(summaryKey)) {
                            NotificationHelper.showMorningSummaryNotification(
                                context.applicationContext,
                                dueToday.size
                            )
                            prefs.markNotifiedKey(summaryKey, today)
                        }
                        for (rec in dueToday) {
                            if (prefs.isSnoozed(rec.id)) continue
                            val custKey = "cust_${rec.id}_$today"
                            if (prefs.isNotifiedKeyPresent(custKey)) continue
                            NotificationHelper.showCustomerFollowUpNotification(
                                context.applicationContext,
                                rec
                            )
                            prefs.markNotifiedKey(custKey, today)
                        }
                    }
                    ACTION_EVENING_TOMORROW -> {
                        val tomorrow = FormatUtils.tomorrowDate()
                        val tomorrowAppts = records.filter {
                            CrmRepository.isTomorrowAppointment(it, tomorrow)
                        }
                        val eveningKey = "evening_summary_$today"
                        if (tomorrowAppts.isNotEmpty() && !prefs.isNotifiedKeyPresent(eveningKey)) {
                            NotificationHelper.showEveningTomorrowSummaryNotification(
                                context.applicationContext,
                                tomorrowAppts
                            )
                            prefs.markNotifiedKey(eveningKey, today)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_MORNING_SUMMARY = "com.example.callcrm.ACTION_MORNING_SUMMARY"
        const val ACTION_EVENING_TOMORROW = "com.example.callcrm.ACTION_EVENING_TOMORROW"
    }
}
