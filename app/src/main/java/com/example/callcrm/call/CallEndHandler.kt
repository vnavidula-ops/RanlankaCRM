package com.example.callcrm.call

import android.content.Context
import android.telephony.TelephonyManager
import com.example.callcrm.CallCrmApplication
import com.example.callcrm.data.DeviceCallLogReader
import com.example.callcrm.model.CapturedCall
import com.example.callcrm.notifications.NotificationHelper
import com.example.callcrm.util.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object CallCaptureBus {
    private val _pendingCapturedCall = MutableStateFlow<CapturedCall?>(null)
    val pendingCapturedCall: StateFlow<CapturedCall?> = _pendingCapturedCall.asStateFlow()

    private val _requestedTab = MutableStateFlow<String?>(null)
    val requestedTab: StateFlow<String?> = _requestedTab.asStateFlow()

    fun emitCapturedCall(call: CapturedCall) {
        _pendingCapturedCall.value = call
    }

    fun clearCapturedCall() {
        _pendingCapturedCall.value = null
    }

    fun requestTab(tab: String) {
        _requestedTab.value = tab
    }

    fun clearRequestedTab() {
        _requestedTab.value = null
    }
}

object CallEndHandler {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateMutex = Mutex()

    suspend fun handlePhoneStateTransition(
        context: Context,
        newState: Int,
        fallbackNumber: String = ""
    ) {
        stateMutex.withLock {
            val app = context.applicationContext as? CallCrmApplication ?: return
            val prefs = app.repository.preferences
            val prevState = prefs.getLastCallState()
            prefs.setLastCallState(newState)

            val callEnded = newState == TelephonyManager.CALL_STATE_IDLE &&
                (prevState == TelephonyManager.CALL_STATE_OFFHOOK || prevState == TelephonyManager.CALL_STATE_RINGING)

            if (!callEnded) return@withLock

            // Give Android CallLog provider a moment to commit the just-finished call row
            delay(1300L)

            val latestCall = DeviceCallLogReader.readLatestCall(context)
                ?: CapturedCall(
                    callLogId = "fallback_${System.currentTimeMillis()}",
                    customerName = FormatUtils.capitalizeWordsStart(
                        DeviceCallLogReader.lookupContactName(context, fallbackNumber)
                    ),
                    phone = fallbackNumber,
                    direction = if (prevState == TelephonyManager.CALL_STATE_RINGING) "Missed" else "Call",
                    callDate = FormatUtils.todayDate(),
                    time = FormatUtils.currentTimeHm(),
                    callDuration = "0s",
                    simSlot = -1,
                    simCompanyHint = "",
                    source = "android"
                )

            val dedupKey = "${latestCall.callLogId}|${latestCall.phone}|${latestCall.callDate}|${latestCall.time}"
            val lastKey = prefs.getLastHandledCallKey()
            if (dedupKey == lastKey && dedupKey.isNotBlank()) {
                return@withLock
            }
            prefs.setLastHandledCallKey(dedupKey)

            NotificationHelper.showCallEndedNotification(context, latestCall)
            CallCaptureBus.emitCapturedCall(latestCall)
        }
    }

    fun postAsyncPhoneState(context: Context, newState: Int, fallbackNumber: String = "") {
        scope.launch {
            handlePhoneStateTransition(context, newState, fallbackNumber)
        }
    }
}
