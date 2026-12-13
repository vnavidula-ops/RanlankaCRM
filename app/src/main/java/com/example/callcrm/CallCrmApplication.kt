package com.example.callcrm

import android.app.Application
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
        NotificationHelper.createNotificationChannels(this)
        appScope.launch {
            val settings = repository.preferences.getSettings()
            ReminderScheduler.scheduleAll(this@CallCrmApplication, settings)
        }
    }
}
