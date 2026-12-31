package com.example.callcrm

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.callcrm.ai.configureAppCheck
import com.example.callcrm.call.CallCaptureBus
import com.example.callcrm.model.CapturedCall
import com.example.callcrm.notifications.NotificationHelper
import com.example.callcrm.ui.CallCrmViewModel
import com.example.callcrm.ui.root.CallCrmRoot
import com.example.callcrm.ui.theme.CallCrmTheme

class MainActivity : ComponentActivity() {

    private val viewModel: CallCrmViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { configureAppCheck(this, intent) }
            .onFailure { Log.e(TAG, "Safe AppCheck startup failure", it) }
        enableEdgeToEdge()
        runCatching { handleIntentPayload(intent) }
            .onFailure { Log.e(TAG, "Safe intent payload handling failure", it) }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            CallCrmTheme(themeMode = settings.themeMode) {
                CallCrmRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        runCatching { handleIntentPayload(intent) }
            .onFailure { Log.e(TAG, "Safe onNewIntent payload handling failure", it) }
    }

    private fun handleIntentPayload(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(NotificationHelper.EXTRA_OPEN_CALL_CAPTURE, false)) {
            val call = CapturedCall(
                callLogId = intent.getStringExtra(NotificationHelper.EXTRA_CALL_LOG_ID).orEmpty(),
                customerName = intent.getStringExtra(NotificationHelper.EXTRA_CALL_NAME).orEmpty(),
                nameSource = intent.getStringExtra(NotificationHelper.EXTRA_CALL_NAME_SOURCE).orEmpty(),
                phone = intent.getStringExtra(NotificationHelper.EXTRA_CALL_PHONE).orEmpty(),
                direction = intent.getStringExtra(NotificationHelper.EXTRA_CALL_DIRECTION).orEmpty()
                    .ifBlank { "Call" },
                callDate = intent.getStringExtra(NotificationHelper.EXTRA_CALL_DATE).orEmpty(),
                time = intent.getStringExtra(NotificationHelper.EXTRA_CALL_TIME).orEmpty(),
                callDuration = intent.getStringExtra(NotificationHelper.EXTRA_CALL_DURATION).orEmpty(),
                simSlot = intent.getIntExtra(NotificationHelper.EXTRA_CALL_SIM_SLOT, -1),
                simCompanyHint = intent.getStringExtra(NotificationHelper.EXTRA_CALL_SIM_HINT).orEmpty(),
                source = intent.getStringExtra(NotificationHelper.EXTRA_CALL_SOURCE).orEmpty()
                    .ifBlank { "android" },
                callSource = intent.getStringExtra(NotificationHelper.EXTRA_CALL_SOURCE_TYPE).orEmpty()
            )
            CallCaptureBus.emitCapturedCall(call)
            intent.removeExtra(NotificationHelper.EXTRA_OPEN_CALL_CAPTURE)
        }

        val requestedTab = intent.getStringExtra(NotificationHelper.EXTRA_OPEN_TAB)
        if (!requestedTab.isNullOrBlank()) {
            CallCaptureBus.requestTab(requestedTab)
            intent.removeExtra(NotificationHelper.EXTRA_OPEN_TAB)
        }
    }

    private companion object {
        const val TAG = "MainActivity"
    }
}
