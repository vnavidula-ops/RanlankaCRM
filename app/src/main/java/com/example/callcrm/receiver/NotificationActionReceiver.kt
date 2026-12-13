package com.example.callcrm.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.callcrm.CallCrmApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val recordId = intent.getStringExtra(EXTRA_RECORD_ID).orEmpty()
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)
        if (recordId.isBlank()) return

        if (notifId != -1) {
            runCatching { NotificationManagerCompat.from(context).cancel(notifId) }
        }

        val app = context.applicationContext as? CallCrmApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_MARK_DONE -> {
                        app.repository.updateRecordFields(
                            recordId = recordId,
                            overlayFields = mapOf("followUpDone" to true)
                        )
                    }
                    ACTION_SNOOZE_1H -> {
                        val snoozeUntil = System.currentTimeMillis() + 3_600_000L
                        app.repository.preferences.setSnoozeUntil(recordId, snoozeUntil)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_MARK_DONE = "com.example.callcrm.ACTION_MARK_DONE"
        const val ACTION_SNOOZE_1H = "com.example.callcrm.ACTION_SNOOZE_1H"
        const val EXTRA_RECORD_ID = "extra_record_id"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
    }
}
