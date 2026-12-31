package com.example.callcrm.call

import android.content.Context
import android.telephony.TelephonyManager
import com.example.callcrm.CallCrmApplication
import com.example.callcrm.data.DeviceCallLogReader
import com.example.callcrm.model.CapturedCall
import com.example.callcrm.notifications.NotificationHelper
import com.example.callcrm.util.CustomerIntelligence
import com.example.callcrm.util.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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

    @Volatile
    private var lastEmittedPhoneKey: String = ""

    @Volatile
    private var lastEmittedAtMillis: Long = 0L

    suspend fun handlePhoneStateTransition(
        context: Context,
        newState: Int,
        fallbackNumber: String = ""
    ) {
        val appForOverlay = context.applicationContext as? CallCrmApplication
        if (newState == TelephonyManager.CALL_STATE_RINGING || newState == TelephonyManager.CALL_STATE_OFFHOOK) {
            if (fallbackNumber.isNotBlank()) {
                CallerIdTracker.recordActivePhone(fallbackNumber)
            }
            val effectivePhone = fallbackNumber.trim()
                .ifBlank { CallerIdTracker.getRecentActivePhone(maxAgeMillis = 60_000L) }
            CallerIdNotificationListener.refreshFromActiveNotifications()
            if (appForOverlay != null) {
                val cfg = appForOverlay.repository.preferences.getSettings()
                if (cfg.overlayPopupEnabled && IncomingCallOverlayManager.canDrawOverlays(context)) {
                    val records = appForOverlay.repository.sharedState.value.records
                    val profile = if (effectivePhone.isNotBlank()) {
                        CustomerIntelligence.findProfileByPhone(effectivePhone, records)
                    } else null
                    val contactName = if (effectivePhone.isNotBlank()) {
                        FormatUtils.capitalizeWordsStart(
                            DeviceCallLogReader.lookupContactName(context, effectivePhone)
                        )
                    } else ""
                    val displayName = profile?.primaryName.orEmpty().ifBlank { contactName }
                    if (newState == TelephonyManager.CALL_STATE_RINGING) {
                        IncomingCallOverlayManager.showRingingCard(
                            context = context.applicationContext,
                            phone = effectivePhone,
                            displayName = displayName,
                            profile = profile
                        )
                    } else {
                        IncomingCallOverlayManager.showLiveCallBar(
                            context = context.applicationContext,
                            phone = effectivePhone,
                            displayName = displayName,
                            profile = profile
                        )
                    }
                }
            }
        } else if (newState == TelephonyManager.CALL_STATE_IDLE) {
            IncomingCallOverlayManager.dismiss()
        }

        stateMutex.withLock {
            val app = context.applicationContext as? CallCrmApplication ?: return
            val prefs = app.repository.preferences
            val prevState = prefs.getLastCallState()
            prefs.setLastCallState(newState)

            val callEnded = newState == TelephonyManager.CALL_STATE_IDLE &&
                (prevState == TelephonyManager.CALL_STATE_OFFHOOK || prevState == TelephonyManager.CALL_STATE_RINGING)

            if (!callEnded) return@withLock

            // Give Android CallLog provider & Truecaller notification a moment to commit
            delay(1300L)
            CallerIdNotificationListener.refreshFromActiveNotifications()

            val suggestedCache = prefs.getCallerIdCache()
            val crmRecords = app.repository.sharedState.value.records
            val appSettings = prefs.getSettings()

            val rawLatest = DeviceCallLogReader.readLatestCall(
                context = context,
                crmRecords = crmRecords,
                suggestedCallerNames = suggestedCache,
                sim1Enabled = appSettings.sim1Enabled,
                sim2Enabled = appSettings.sim2Enabled,
                sim1Company = appSettings.sim1Company,
                sim2Company = appSettings.sim2Company
            )
            var latestCall = if (rawLatest != null) {
                rawLatest
            } else {
                val contactName = FormatUtils.capitalizeWordsStart(
                    DeviceCallLogReader.lookupContactName(context, fallbackNumber)
                )
                val phoneKey = FormatUtils.normalizePhoneKey(fallbackNumber)
                val truecallerName = suggestedCache[phoneKey].orEmpty()
                val crmName = crmRecords.firstOrNull {
                    it.customerName.isNotBlank() && FormatUtils.phonesMatch(it.phone, fallbackNumber)
                }?.customerName.orEmpty()
                val resolvedName = contactName.ifBlank { truecallerName.ifBlank { crmName } }
                val resolvedSource = when {
                    contactName.isNotBlank() -> "Contact"
                    truecallerName.isNotBlank() -> "Truecaller"
                    crmName.isNotBlank() -> "CRM"
                    else -> ""
                }
                CapturedCall(
                    callLogId = "fallback_${System.currentTimeMillis()}",
                    customerName = FormatUtils.capitalizeWordsStart(resolvedName),
                    phone = fallbackNumber,
                    direction = if (prevState == TelephonyManager.CALL_STATE_RINGING) "Missed" else "Call",
                    callDate = FormatUtils.todayDate(),
                    time = FormatUtils.currentTimeHm(),
                    callDuration = "0s",
                    simSlot = -1,
                    simCompanyHint = "",
                    source = if (contactName.isNotBlank()) "phone_contact" else "android",
                    nameSource = resolvedSource
                )
            }

            val resolvedPhoneKey = FormatUtils.normalizePhoneKey(latestCall.phone)
            if (latestCall.customerName.isBlank()) {
                val pendingTcName = CallerIdTracker.consumePendingTruecallerName()
                if (pendingTcName.isNotBlank()) {
                    if (resolvedPhoneKey.length >= 7) {
                        prefs.saveSuggestedCallerName(resolvedPhoneKey, pendingTcName)
                        CallerIdSuggestionBus.notifyUpdated()
                    }
                    latestCall = latestCall.copy(
                        customerName = FormatUtils.capitalizeWordsStart(pendingTcName),
                        nameSource = "Truecaller"
                    )
                }
            }

            val nowMillis = System.currentTimeMillis()
            if (resolvedPhoneKey == lastEmittedPhoneKey && (nowMillis - lastEmittedAtMillis) < 10_000L) {
                return@withLock
            }

            val dedupKey = "${latestCall.callLogId}|${latestCall.phone}|${latestCall.callDate}|${latestCall.time}"
            val lastKey = prefs.getLastHandledCallKey()
            if (dedupKey == lastKey && dedupKey.isNotBlank()) {
                return@withLock
            }
            if (latestCall.callSource.isBlank() &&
                !DeviceCallLogReader.isSimSlotEnabled(
                    latestCall.simSlot,
                    appSettings.sim1Enabled,
                    appSettings.sim2Enabled
                )
            ) {
                prefs.setLastHandledCallKey(dedupKey)
                lastEmittedPhoneKey = resolvedPhoneKey
                lastEmittedAtMillis = nowMillis
                return@withLock
            }
            prefs.setLastHandledCallKey(dedupKey)
            lastEmittedPhoneKey = resolvedPhoneKey
            lastEmittedAtMillis = nowMillis

            NotificationHelper.showCallEndedNotification(context, latestCall)
            CallCaptureBus.emitCapturedCall(latestCall)

            // Auto-sync raw daily call log + newly saved call recording even if app is in background
            scope.launch {
                runCatching {
                    val pushSnapshot: suspend () -> Unit = {
                        val freshSettings = prefs.getSettings()
                        val freshRecords = app.repository.sharedState.value.records
                        val freshPending = app.repository.sharedState.value.pendingRecordIds
                        val entries = DeviceCallLogReader.readRecentCalls(
                            context = app,
                            crmRecords = freshRecords,
                            showAllLogs = freshSettings.showAllCallLogs,
                            memberNumbers = freshSettings.memberNumbers,
                            suggestedCallerNames = prefs.getCallerIdCache(),
                            voipCalls = prefs.voipCallsFlow.first(),
                            pendingRecordIds = freshPending,
                            sim1Enabled = freshSettings.sim1Enabled,
                            sim2Enabled = freshSettings.sim2Enabled,
                            sim1Company = freshSettings.sim1Company,
                            sim2Company = freshSettings.sim2Company
                        )
                        if (entries.isNotEmpty()) {
                            app.repository.syncOwnDailyCallLogAndRecordings(entries)
                        }
                    }
                    // Pass 1: push the new call log entry quickly
                    delay(1_500L)
                    pushSnapshot()
                    // Pass 2: give phone dialer/recorder time to finish saving the audio file, then upload it
                    delay(8_500L)
                    pushSnapshot()
                }
            }
        }
    }

    fun postAsyncPhoneState(context: Context, newState: Int, fallbackNumber: String = "") {
        scope.launch {
            handlePhoneStateTransition(context, newState, fallbackNumber)
        }
    }
}
