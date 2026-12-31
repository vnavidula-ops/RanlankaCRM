package com.example.callcrm

import android.app.Application
import android.util.Log
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.notifications.NotificationHelper
import com.example.callcrm.reminders.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CallCrmApplication : Application() {

    val repository: CrmRepository by lazy { CrmRepository(this) }
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        try {
            NotificationHelper.createNotificationChannels(this)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to create notification channels at startup", t)
        }
        appScope.launch {
            try {
                val settings = repository.preferences.getSettings()
                ReminderScheduler.scheduleAll(this@CallCrmApplication, settings)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to schedule reminders at startup", t)
            }
        }
    }

    private companion object {
        const val TAG = "CallCrmApp"
    }
}
