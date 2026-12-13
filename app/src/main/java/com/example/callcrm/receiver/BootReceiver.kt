package com.example.callcrm.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.callcrm.CallCrmApplication
import com.example.callcrm.reminders.ReminderScheduler
import com.example.callcrm.service.CallMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val app = context.applicationContext as? CallCrmApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = app.repository.preferences.getSettings()
                ReminderScheduler.scheduleAll(context.applicationContext, settings)
                if (settings.callMonitorEnabled) {
                    CallMonitorService.startSafely(context.applicationContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
