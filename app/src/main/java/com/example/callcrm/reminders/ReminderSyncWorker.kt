package com.example.callcrm.reminders

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.callcrm.CallCrmApplication
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.model.AppSettingsState
import com.example.callcrm.notifications.NotificationHelper
import com.example.callcrm.util.FormatUtils
import java.util.Calendar

class ReminderSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? CallCrmApplication ?: return Result.success()
        val repo = app.repository
        val prefs = repo.preferences

        repo.syncNow()

        val settings = prefs.getSettings()
        if (!settings.remindersEnabled) return Result.success()
        if (settings.reminderSkipSundays && ReminderScheduler.isSundayInColombo()) {
            return Result.success()
        }

        // Avoid firing follow-up notifications before the earliest enabled reminder slot
        val now = Calendar.getInstance(FormatUtils.COLOMBO_TIME_ZONE)
        val nowMins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val earliestMins = settings.reminderSlots
            .ifEmpty { AppSettingsState.DEFAULT_REMINDER_SLOTS }
            .filter { it.enabled }
            .minOfOrNull { it.hour * 60 + it.minute }
            ?: (settings.morningReminderHour * 60 + settings.morningReminderMinute)
        if (nowMins < earliestMins) {
            return Result.success()
        }

        val today = FormatUtils.todayDate()
        val records = repo.sharedState.value.records
        val dueFollowUps = CrmRepository.dueFollowUps(
            records = records,
            allRecords = records,
            today = today
        )
            .filter { rec ->
                if (!settings.reminderIncludeOverdue && CrmRepository.isPreviousDayFollowUp(rec, records, today)) {
                    return@filter false
                }
                true
            }
            .distinctBy { CrmRepository.customerDedupKey(it) }

        for (rec in dueFollowUps) {
            if (prefs.isSnoozed(rec.id)) continue
            val key = "cust_${rec.id}_$today"
            if (prefs.isNotifiedKeyPresent(key)) continue
            NotificationHelper.showCustomerFollowUpNotification(applicationContext, rec)
            prefs.markNotifiedKey(key, today)
        }

        return Result.success()
    }
}
