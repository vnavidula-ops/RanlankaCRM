package com.example.callcrm.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.callcrm.model.AppSettingsState
import com.example.callcrm.model.ReminderSlot
import com.example.callcrm.receiver.ReminderAlarmReceiver
import com.example.callcrm.util.FormatUtils
import java.util.Calendar
import java.util.concurrent.TimeUnit

object ReminderScheduler {

    private const val WORK_NAME_PERIODIC_REMINDERS = "callcrm_periodic_reminders"
    private const val REQ_CODE_BASE_SLOT = 7100
    private const val REQ_CODE_EVENING = 7002
    private const val REQ_CODE_SNOOZE_30M = 7099

    fun scheduleAll(context: Context, settings: AppSettingsState) {
        schedulePeriodicWork(context)
        val slots = settings.reminderSlots.ifEmpty { AppSettingsState.DEFAULT_REMINDER_SLOTS }
        if (settings.remindersEnabled) {
            slots.forEachIndexed { index, slot ->
                val reqCode = REQ_CODE_BASE_SLOT + index
                if (slot.enabled) {
                    scheduleSlotAlarm(
                        context = context,
                        slot = slot,
                        requestCode = reqCode,
                        skipSundays = settings.reminderSkipSundays
                    )
                } else {
                    cancelSlotAlarm(context, reqCode)
                }
            }
            // Cancel any leftover slot codes beyond current list
            for (extra in slots.size until 5) {
                cancelSlotAlarm(context, REQ_CODE_BASE_SLOT + extra)
            }
            scheduleDailyAlarm(
                context = context,
                action = ReminderAlarmReceiver.ACTION_EVENING_TOMORROW,
                requestCode = REQ_CODE_EVENING,
                hour = 18,
                minute = 0,
                skipSundays = settings.reminderSkipSundays
            )
        } else {
            for (i in 0 until 5) {
                cancelSlotAlarm(context, REQ_CODE_BASE_SLOT + i)
            }
            cancelDailyAlarm(context, ReminderAlarmReceiver.ACTION_EVENING_TOMORROW, REQ_CODE_EVENING)
        }
    }

    fun schedulePeriodicWork(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<ReminderSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME_PERIODIC_REMINDERS,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun scheduleImmediateSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<ReminderSyncWorker>()
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "callcrm_immediate_sync",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun scheduleSlotAlarm(
        context: Context,
        slot: ReminderSlot,
        requestCode: Int,
        skipSundays: Boolean = false
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_DAILY_SLOT_REMINDER
            putExtra(ReminderAlarmReceiver.EXTRA_SLOT_ID, slot.id)
            putExtra(ReminderAlarmReceiver.EXTRA_SLOT_LABEL, slot.label)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = nextOccurrenceColomboMillis(slot.hour, slot.minute, skipSundays)
        setAlarmSafely(am, triggerAt, pi)
    }

    fun scheduleSnooze30Min(context: Context, slotLabel: String = "Snoozed") {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_SNOOZED_SLOT_REMINDER
            putExtra(ReminderAlarmReceiver.EXTRA_SLOT_ID, "snooze_30m")
            putExtra(ReminderAlarmReceiver.EXTRA_SLOT_LABEL, slotLabel)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_CODE_SNOOZE_30M,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = System.currentTimeMillis() + 30L * 60L * 1000L
        setAlarmSafely(am, triggerAt, pi)
    }

    private fun cancelSlotAlarm(context: Context, requestCode: Int) {
        cancelDailyAlarm(context, ReminderAlarmReceiver.ACTION_DAILY_SLOT_REMINDER, requestCode)
    }

    fun scheduleDailyAlarm(
        context: Context,
        action: String,
        requestCode: Int,
        hour: Int,
        minute: Int,
        skipSundays: Boolean = false
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            this.action = action
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = nextOccurrenceColomboMillis(hour, minute, skipSundays)
        setAlarmSafely(am, triggerAt, pi)
    }

    private fun setAlarmSafely(am: AlarmManager, triggerAt: Long, pi: PendingIntent) {
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
        runCatching {
            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
    }

    fun cancelDailyAlarm(context: Context, action: String, requestCode: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            this.action = action
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return am.canScheduleExactAlarms()
    }

    /**
     * Calculates the next trigger timestamp in Asia/Colombo timezone, optionally skipping Sundays.
     */
    fun nextOccurrenceColomboMillis(
        hour: Int,
        minute: Int,
        skipSundays: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val tz = FormatUtils.COLOMBO_TIME_ZONE
        val target = Calendar.getInstance(tz).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (target.timeInMillis <= nowMillis) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        if (skipSundays && target.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        return target.timeInMillis
    }

    fun isSundayInColombo(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val cal = Calendar.getInstance(FormatUtils.COLOMBO_TIME_ZONE).apply {
            timeInMillis = nowMillis
        }
        return cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
    }
}
