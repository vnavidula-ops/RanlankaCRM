package com.example.callcrm.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.callcrm.MainActivity
import com.example.R
import com.example.callcrm.model.CapturedCall
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.receiver.NotificationActionReceiver

object NotificationHelper {

    const val CHANNEL_CALL_ENTRY = "call_entry"
    const val CHANNEL_FOLLOWUP_REMINDERS = "followup_reminders"
    const val CHANNEL_CALL_MONITOR = "call_monitor_service"

    const val NOTIF_ID_CALL_MONITOR = 1001
    const val NOTIF_ID_CALL_ENDED = 2001
    const val NOTIF_ID_MORNING_SUMMARY = 3001
    const val NOTIF_ID_EVENING_SUMMARY = 3002

    const val EXTRA_OPEN_CALL_CAPTURE = "extra_open_call_capture"
    const val EXTRA_CALL_LOG_ID = "extra_call_log_id"
    const val EXTRA_CALL_NAME = "extra_call_name"
    const val EXTRA_CALL_PHONE = "extra_call_phone"
    const val EXTRA_CALL_DIRECTION = "extra_call_direction"
    const val EXTRA_CALL_DATE = "extra_call_date"
    const val EXTRA_CALL_TIME = "extra_call_time"
    const val EXTRA_CALL_DURATION = "extra_call_duration"
    const val EXTRA_CALL_SOURCE = "extra_call_source"
    const val EXTRA_CALL_SIM_SLOT = "extra_call_sim_slot"
    const val EXTRA_CALL_SIM_HINT = "extra_call_sim_hint"
    const val EXTRA_CALL_NAME_SOURCE = "extra_call_name_source"
    const val EXTRA_CALL_SOURCE_TYPE = "extra_call_source_type"
    const val EXTRA_OPEN_TAB = "extra_open_tab"

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val callEntryChannel = NotificationChannel(
            CHANNEL_CALL_ENTRY,
            "Call entry",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Quick CRM form prompts right after phone calls end"
            enableVibration(true)
        }

        val followUpChannel = NotificationChannel(
            CHANNEL_FOLLOWUP_REMINDERS,
            "Follow-up reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Customer callback reminders, morning follow-up counts, and tomorrow's appointments"
            enableVibration(true)
        }

        val monitorChannel = NotificationChannel(
            CHANNEL_CALL_MONITOR,
            "Call monitor service",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps automatic call capture active in the background"
            setShowBadge(false)
        }

        nm.createNotificationChannels(listOf(callEntryChannel, followUpChannel, monitorChannel))
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildMonitorNotification(context: Context): Notification {
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_CALL_MONITOR)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("CallCRM Call Monitor active")
            .setContentText("Ready to capture incoming & outgoing calls")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pi)
            .build()
    }

    fun showCallEndedNotification(context: Context, call: CapturedCall) {
        if (!hasNotificationPermission(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CALL_CAPTURE, true)
            putExtra(EXTRA_CALL_LOG_ID, call.callLogId)
            putExtra(EXTRA_CALL_NAME, call.customerName)
            putExtra(EXTRA_CALL_PHONE, call.phone)
            putExtra(EXTRA_CALL_DIRECTION, call.direction)
            putExtra(EXTRA_CALL_DATE, call.callDate)
            putExtra(EXTRA_CALL_TIME, call.time)
            putExtra(EXTRA_CALL_DURATION, call.callDuration)
            putExtra(EXTRA_CALL_SOURCE, call.source)
            putExtra(EXTRA_CALL_SIM_SLOT, call.simSlot)
            putExtra(EXTRA_CALL_SIM_HINT, call.simCompanyHint)
            putExtra(EXTRA_CALL_NAME_SOURCE, call.nameSource)
            putExtra(EXTRA_CALL_SOURCE_TYPE, call.callSource)
        }

        val pi = PendingIntent.getActivity(
            context,
            NOTIF_ID_CALL_ENDED,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val callerLabel = call.customerName.ifBlank { call.phone.ifBlank { "Unknown number" } }
        val details = buildString {
            append(callerLabel)
            if (call.customerName.isNotBlank() && call.nameSource == "Truecaller") {
                append(" (Truecaller)")
            }
            if (call.customerName.isNotBlank() && call.phone.isNotBlank()) {
                append(" (${call.phone})")
            }
            append(" • ${call.direction}")
            if (call.callDuration.isNotBlank()) {
                append(" • ${call.callDuration}")
            }
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_CALL_ENTRY)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Call ended - add to CRM")
            .setContentText(details)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$details\nTap to fill company, call type, location & notes."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_CALL_ENDED, notification)
        }
    }

    fun showMorningSummaryNotification(context: Context, count: Int) {
        if (!hasNotificationPermission(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, "today")
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIF_ID_MORNING_SUMMARY,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val message = if (count == 1) {
            "You have 1 follow-up today"
        } else {
            "You have $count follow-ups today"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_FOLLOWUP_REMINDERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Morning Follow-Up Summary")
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_MORNING_SUMMARY, notification)
        }
    }

    fun showCustomerFollowUpNotification(context: Context, record: CrmRecord) {
        if (!hasNotificationPermission(context)) return

        val notifId = 4000 + (record.id.hashCode() and 0x7FFF)
        val displayName = record.customerName.ifBlank { "Customer" }
        val title = "Call back $displayName ${record.phone}".trim()
        val sub = buildString {
            if (record.company.isNotBlank()) append(record.company)
            if (record.status.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append(record.status)
            }
            if (record.apptDate.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append("Appt: ${record.apptDate}")
            }
        }.ifBlank { "Follow-up reminder" }

        val openTodayIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, "today")
        }
        val contentPi = PendingIntent.getActivity(
            context,
            notifId,
            openTodayIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${record.phone}")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val dialPi = PendingIntent.getActivity(
            context,
            notifId + 10000,
            dialIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val doneIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_MARK_DONE
            putExtra(NotificationActionReceiver.EXTRA_RECORD_ID, record.id)
            putExtra(NotificationActionReceiver.EXTRA_NOTIF_ID, notifId)
        }
        val donePi = PendingIntent.getBroadcast(
            context,
            notifId + 20000,
            doneIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_SNOOZE_1H
            putExtra(NotificationActionReceiver.EXTRA_RECORD_ID, record.id)
            putExtra(NotificationActionReceiver.EXTRA_NOTIF_ID, notifId)
        }
        val snoozePi = PendingIntent.getBroadcast(
            context,
            notifId + 30000,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_FOLLOWUP_REMINDERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(sub)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .addAction(0, "Call now", dialPi)
            .addAction(0, "Done", donePi)
            .addAction(0, "Snooze 1h", snoozePi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    fun showEveningTomorrowSummaryNotification(context: Context, tomorrowRecords: List<CrmRecord>) {
        if (!hasNotificationPermission(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, "queue")
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIF_ID_EVENING_SUMMARY,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val count = tomorrowRecords.size
        val title = "Tomorrow's appointments: $count"
        val summaryLine = if (count == 0) {
            "No appointments scheduled for tomorrow."
        } else {
            tomorrowRecords.take(5).joinToString("\n") { rec ->
                val name = rec.customerName.ifBlank { rec.phone }
                val branchPart = if (rec.branch.isNotBlank()) " (${rec.branch})" else ""
                "• $name$branchPart"
            }
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_FOLLOWUP_REMINDERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(
                if (count == 0) summaryLine else "$count customer(s) expected tomorrow"
            )
            .setStyle(NotificationCompat.BigTextStyle().bigText(summaryLine))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_EVENING_SUMMARY, notification)
        }
    }

    fun showDailySlotSummaryNotification(
        context: Context,
        slotLabel: String,
        dueRecords: List<CrmRecord>
    ) {
        if (!hasNotificationPermission(context) || dueRecords.isEmpty()) return

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, "today")
        }
        val openPi = PendingIntent.getActivity(
            context,
            NOTIF_ID_MORNING_SUMMARY + 50,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nextCustomer = dueRecords.firstOrNull { it.phone.isNotBlank() }
        val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_SNOOZE_30M_SLOT
            putExtra(NotificationActionReceiver.EXTRA_NOTIF_ID, NOTIF_ID_MORNING_SUMMARY)
            putExtra(NotificationActionReceiver.EXTRA_SLOT_LABEL, slotLabel)
        }
        val snoozePi = PendingIntent.getBroadcast(
            context,
            NOTIF_ID_MORNING_SUMMARY + 51,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val count = dueRecords.size
        val summaryLines = dueRecords.take(6).joinToString("\n") { rec ->
            val name = rec.customerName.ifBlank { rec.phone.ifBlank { "Customer" } }
            val comp = rec.company.ifBlank { rec.showroom }
            if (comp.isNotBlank()) "• $name ($comp)" else "• $name"
        } + if (count > 6) "\n+ ${count - 6} more due" else ""

        val builder = NotificationCompat.Builder(context, CHANNEL_FOLLOWUP_REMINDERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("$slotLabel Follow-Ups • $count due")
            .setContentText(
                if (count == 1) "1 customer waiting for follow-up" else "$count customers waiting for follow-up"
            )
            .setStyle(NotificationCompat.BigTextStyle().bigText(summaryLines))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .addAction(0, "Open Follow-Ups", openPi)

        if (nextCustomer != null) {
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${nextCustomer.phone}")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val dialPi = PendingIntent.getActivity(
                context,
                NOTIF_ID_MORNING_SUMMARY + 52,
                dialIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Call next", dialPi)
        }
        builder.addAction(0, "Snooze 30 min", snoozePi)

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_MORNING_SUMMARY, builder.build())
        }
    }

    fun showUnlabelledCallNotification(context: Context, call: CapturedCall) {
        if (!hasNotificationPermission(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CALL_CAPTURE, true)
            putExtra(EXTRA_CALL_LOG_ID, call.callLogId)
            putExtra(EXTRA_CALL_NAME, call.customerName)
            putExtra(EXTRA_CALL_PHONE, call.phone)
            putExtra(EXTRA_CALL_DIRECTION, call.direction)
            putExtra(EXTRA_CALL_DATE, call.callDate)
            putExtra(EXTRA_CALL_TIME, call.time)
            putExtra(EXTRA_CALL_DURATION, call.callDuration)
            putExtra(EXTRA_CALL_SOURCE, call.source)
            putExtra(EXTRA_CALL_SIM_SLOT, call.simSlot)
            putExtra(EXTRA_CALL_SIM_HINT, call.simCompanyHint)
            putExtra(EXTRA_CALL_NAME_SOURCE, call.nameSource)
            putExtra(EXTRA_CALL_SOURCE_TYPE, call.callSource)
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIF_ID_CALL_ENDED + 5,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val label = call.customerName.ifBlank { call.phone.ifBlank { "Recent call" } }
        val notification = NotificationCompat.Builder(context, CHANNEL_CALL_ENTRY)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Saved as Unlabelled")
            .setContentText("$label is under 'Needs details' on Today.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .addAction(0, "Complete details", pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_CALL_ENDED + 5, notification)
        }
    }
}
