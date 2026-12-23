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

                // Reschedule daily alarms right away so exact reminders never drop
                ReminderScheduler.scheduleAll(context.applicationContext, settings)

                if (!settings.remindersEnabled) return@launch
                if (settings.reminderSkipSundays && ReminderScheduler.isSundayInColombo()) {
                    return@launch
                }

                // Always re-check live list when firing
                repo.syncNow()
                val records = repo.sharedState.value.records
                val today = FormatUtils.todayDate()

                when (action) {
                    ACTION_DAILY_SLOT_REMINDER, ACTION_SNOOZED_SLOT_REMINDER, ACTION_MORNING_SUMMARY -> {
                        val slotId = intent.getStringExtra(EXTRA_SLOT_ID).orEmpty().ifBlank { "morning" }
                        val slotLabel = intent.getStringExtra(EXTRA_SLOT_LABEL).orEmpty().ifBlank { "Follow-Ups" }
                        val dueList = CrmRepository.dueFollowUps(
                            records = records,
                            allRecords = records,
                            today = today
                        )
                            .filter { rec ->
                                if (!settings.reminderIncludeOverdue && CrmRepository.isPreviousDayFollowUp(rec, records, today)) {
                                    return@filter false
                                }
                                !prefs.isSnoozed(rec.id)
                            }
                            .distinctBy { CrmRepository.customerDedupKey(it) }
                        // Skip silently when 0 follow-ups are due
                        if (dueList.isEmpty()) return@launch

                        val isSnoozed = action == ACTION_SNOOZED_SLOT_REMINDER
                        val slotKey = "slot_${slotId}_$today"
                        if (!isSnoozed && prefs.isNotifiedKeyPresent(slotKey)) return@launch

                        NotificationHelper.showDailySlotSummaryNotification(
                            context = context.applicationContext,
                            slotLabel = slotLabel,
                            dueRecords = dueList
                        )
                        if (!isSnoozed) {
                            prefs.markNotifiedKey(slotKey, today)
                        }
                        // Mark individual record notifications as merged for this minute/day
                        // so 30-min-before alerts never double-notify alongside the daily summary
                        for (rec in dueList) {
                            prefs.markNotifiedKey("cust_${rec.id}_$today", today)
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
        const val ACTION_DAILY_SLOT_REMINDER = "com.example.callcrm.ACTION_DAILY_SLOT_REMINDER"
        const val ACTION_SNOOZED_SLOT_REMINDER = "com.example.callcrm.ACTION_SNOOZED_SLOT_REMINDER"
        const val ACTION_EVENING_TOMORROW = "com.example.callcrm.ACTION_EVENING_TOMORROW"
        const val EXTRA_SLOT_ID = "extra_slot_id"
        const val EXTRA_SLOT_LABEL = "extra_slot_label"
    }
}
