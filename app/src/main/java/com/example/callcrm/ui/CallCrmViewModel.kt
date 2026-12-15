package com.example.callcrm.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.callcrm.CallCrmApplication
import com.example.callcrm.call.CallCaptureBus
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.data.DeviceCallLogReader
import com.example.callcrm.data.SaveOutcome
import com.example.callcrm.model.AppSettingsState
import com.example.callcrm.model.CapturedCall
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmSharedState
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.model.MemberNumber
import com.example.callcrm.model.SyncStatusState
import com.example.callcrm.reminders.ReminderScheduler
import com.example.callcrm.service.CallMonitorService
import com.example.callcrm.ui.theme.ThemeMode
import com.example.callcrm.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MainTab(val route: String, val label: String) {
    TODAY("today", "Today"),
    QUEUE("queue", "Queue"),
    ADD("add", "Add"),
    CALLS("calls", "Calls"),
    SUMMARY("summary", "Summary")
}

class CallCrmViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as CallCrmApplication
    private val repository: CrmRepository = app.repository

    val sharedState: StateFlow<CrmSharedState> = repository.sharedState
    val syncStatus: StateFlow<SyncStatusState> = repository.syncStatus
    val settings: StateFlow<AppSettingsState> = repository.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettingsState())
    private val callerIdCache: StateFlow<Map<String, String>> = repository.preferences.callerIdCacheFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val pendingCapturedCall: StateFlow<CapturedCall?> = CallCaptureBus.pendingCapturedCall
    val requestedTab: StateFlow<String?> = CallCaptureBus.requestedTab

    private val _selectedTab = MutableStateFlow(MainTab.TODAY)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()

    private val _recentCalls = MutableStateFlow<List<DeviceCallLogEntry>>(emptyList())
    val recentCalls: StateFlow<List<DeviceCallLogEntry>> = _recentCalls.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _closeDealTarget = MutableStateFlow<CrmRecord?>(null)
    val closeDealTarget: StateFlow<CrmRecord?> = _closeDealTarget.asStateFlow()

    private val _cancelTarget = MutableStateFlow<CrmRecord?>(null)
    val cancelTarget: StateFlow<CrmRecord?> = _cancelTarget.asStateFlow()

    private val _editTarget = MutableStateFlow<CrmRecord?>(null)
    val editTarget: StateFlow<CrmRecord?> = _editTarget.asStateFlow()

    private var pollingJob: Job? = null

    init {
        viewModelScope.launch {
            combine(sharedState, settings, callerIdCache) { state, cfg, suggested ->
                QuadCallLogInputs(state.records, cfg.showAllCallLogs, cfg.memberNumbers, suggested)
            }.collect { input ->
                refreshDeviceCallLog(
                    records = input.records,
                    showAllLogs = input.showAll,
                    memberNumbers = input.members,
                    suggestedCallerNames = input.suggested
                )
            }
        }
        startPollingLoop()
    }

    private fun startPollingLoop() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                val cfg = settings.value
                if (cfg.autoSyncEnabled) {
                    repository.syncNow()
                }
                delay(15_000L)
            }
        }
    }

    fun onAppResumed() {
        viewModelScope.launch {
            val cfg = settings.value
            refreshDeviceCallLog(
                records = sharedState.value.records,
                showAllLogs = cfg.showAllCallLogs,
                memberNumbers = cfg.memberNumbers,
                suggestedCallerNames = callerIdCache.value
            )
            if (cfg.autoSyncEnabled) {
                repository.syncNow()
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
        _showSettings.value = false
    }

    fun openSettings() {
        _showSettings.value = true
    }

    fun closeSettings() {
        _showSettings.value = false
    }

    fun consumeRequestedTab(tabKey: String) {
        val target = when (tabKey.lowercase()) {
            "today" -> MainTab.TODAY
            "queue" -> MainTab.QUEUE
            "add" -> MainTab.ADD
            "calls" -> MainTab.CALLS
            "summary" -> MainTab.SUMMARY
            else -> MainTab.TODAY
        }
        _selectedTab.value = target
        _showSettings.value = false
        CallCaptureBus.clearRequestedTab()
    }

    fun syncNow(showToast: Boolean = false) {
        viewModelScope.launch {
            _isRefreshing.value = true
            val ok = repository.syncNow()
            val cfg = settings.value
            refreshDeviceCallLog(
                records = sharedState.value.records,
                showAllLogs = cfg.showAllCallLogs,
                memberNumbers = cfg.memberNumbers,
                suggestedCallerNames = callerIdCache.value
            )
            _isRefreshing.value = false
            if (showToast) {
                val msg = when {
                    ok -> "Synced with web CRM"
                    !repository.checkCurrentlyOnline() -> "Offline - will sync when connected"
                    else -> syncStatus.value.errorMessage ?: "Sync error"
                }
                _snackbarEvents.tryEmit(msg)
            }
        }
    }

    fun refreshDeviceCallLog(
        records: List<CrmRecord> = sharedState.value.records,
        showAllLogs: Boolean = settings.value.showAllCallLogs,
        memberNumbers: List<MemberNumber> = settings.value.memberNumbers,
        suggestedCallerNames: Map<String, String> = callerIdCache.value
    ) {
        viewModelScope.launch {
            val entries = withContext(Dispatchers.IO) {
                DeviceCallLogReader.readRecentCalls(
                    context = app,
                    crmRecords = records,
                    showAllLogs = showAllLogs,
                    memberNumbers = memberNumbers,
                    suggestedCallerNames = suggestedCallerNames
                )
            }
            _recentCalls.value = entries
        }
    }

    fun openQuickCaptureForCallLog(entry: DeviceCallLogEntry) {
        CallCaptureBus.emitCapturedCall(
            CapturedCall(
                callLogId = entry.id,
                customerName = entry.name,
                nameSource = entry.nameSource,
                phone = entry.phone,
                direction = entry.direction, // LAST call direction
                callDate = entry.callDate,
                time = entry.time,
                callDuration = entry.durationText, // LONGEST call duration
                simSlot = entry.simSlot,
                simCompanyHint = entry.simCompanyHint,
                source = if (entry.name.isNotBlank()) "phone_contact" else "android"
            )
        )
    }

    fun dismissQuickCapture() {
        CallCaptureBus.clearCapturedCall()
    }

    fun saveCapturedOrManualCall(
        customerName: String,
        phone: String,
        company: String,
        callType: String,
        status: String,
        location: String,
        branch: String,
        apptDate: String,
        apptTime: String = "",
        callDate: String,
        time: String,
        callDuration: String,
        note: String,
        detailsShared: Boolean,
        source: String,
        customValues: Map<String, String>,
        onComplete: (SaveOutcome, CrmRecord) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val isClosed = status.equals("Closed", true) ||
                status.equals("Business Closed", true) ||
                status.equals("Closed Business", true)
            val isCancelled = status.equals("Cancelled", true) ||
                status.equals("Appointment Cancelled", true)

            val cleanBranch = FormatUtils.normalizeShowroom(branch).ifBlank { branch.trim() }
            val record = CrmRecord(
                id = FormatUtils.generateRecordId(),
                callDate = callDate.ifBlank { FormatUtils.todayDate() },
                time = time.ifBlank { FormatUtils.currentTimeHm() },
                company = FormatUtils.capitalizeFirst(company.trim()),
                customerName = FormatUtils.capitalizeWordsStart(customerName.trim()),
                phone = phone.trim(),
                location = FormatUtils.capitalizeWordsStart(location.trim()),
                callType = callType,
                status = status.ifBlank { callType.ifBlank { "Logged" } },
                branch = cleanBranch,
                showroom = if (cleanBranch.equals("Nawala", true) || cleanBranch.equals("Mount Lavinia", true)) {
                    cleanBranch
                } else {
                    ""
                },
                apptDate = apptDate.trim(),
                apptTime = apptTime.trim(),
                callDuration = callDuration.trim(),
                note = FormatUtils.capitalizeFirst(note.trim()),
                detailsShared = detailsShared,
                followUpDone = isClosed || isCancelled,
                isWalkIn = false,
                cancelled = isCancelled,
                createdById = "android_app",
                createdByName = "Android App",
                source = source,
                customValues = customValues.filterValues { it.isNotBlank() }
            )
            val outcome = repository.addRecord(record)
            emitOutcomeSnackbar(outcome)
            onComplete(outcome, record)
        }
    }

    /**
     * Requirement 5: Direct Walk-In Entry Form -> Company is ALWAYS "Ranlanka".
     */
    fun saveWalkIn(
        customerName: String,
        phone: String,
        branch: String,
        onSaved: (CrmRecord) -> Unit
    ) {
        viewModelScope.launch {
            val today = FormatUtils.todayDate()
            val record = CrmRecord(
                id = FormatUtils.generateRecordId(),
                callDate = today,
                time = FormatUtils.currentTimeHm(),
                company = "Ranlanka",
                customerName = FormatUtils.capitalizeWordsStart(customerName.trim()),
                phone = phone.trim(),
                location = "",
                callType = "Walk-In",
                status = "Visited Only",
                branch = branch,
                apptDate = today,
                apptTime = FormatUtils.currentTimeHm(),
                callDuration = "",
                note = "",
                followUpDone = false,
                isWalkIn = true,
                cancelled = false,
                createdById = "android_app",
                createdByName = "Android App",
                source = "android",
                customValues = emptyMap()
            )
            val outcome = repository.addRecord(record)
            emitOutcomeSnackbar(outcome, customSyncMsg = "Direct Walk-In added to Queue!")
            onSaved(record)
        }
    }

    fun toggleFollowUpDone(record: CrmRecord, done: Boolean) {
        viewModelScope.launch {
            val outcome = repository.updateRecordFields(
                recordId = record.id,
                overlayFields = mapOf("followUpDone" to done)
            )
            emitOutcomeSnackbar(outcome, customSyncMsg = if (done) "Follow-up marked done" else "Follow-up reopened")
        }
    }

    fun markVisitedOnly(record: CrmRecord) {
        viewModelScope.launch {
            val outcome = repository.updateRecordFields(
                recordId = record.id,
                overlayFields = mapOf(
                    "status" to "Visited Only",
                    "followUpDone" to true
                )
            )
            emitOutcomeSnackbar(outcome, customSyncMsg = "Marked Visited Only & synced")
        }
    }

    fun resolveFollowUpNoAnswerCancel(record: CrmRecord) {
        viewModelScope.launch {
            val outcome = repository.updateRecordFields(
                recordId = record.id,
                overlayFields = mapOf(
                    "status" to "Appointment Cancelled",
                    "cancelled" to true,
                    "cancelReason" to "No answer / did not arrive",
                    "followUpDone" to true
                )
            )
            emitOutcomeSnackbar(outcome, customSyncMsg = "Follow-up resolved as Appointment Cancelled")
        }
    }

    fun openCloseDeal(record: CrmRecord) {
        _closeDealTarget.value = record
    }

    fun dismissCloseDeal() {
        _closeDealTarget.value = null
    }

    fun submitCloseDeal(
        record: CrmRecord,
        nic: String,
        showroom: String,
        weightGrams: Double,
        ratePerGram: Double,
        dealValue: Double,
        note: String,
        customValues: Map<String, String>
    ) {
        viewModelScope.launch {
            val overlay = mapOf(
                "status" to "Business Closed",
                "nic" to nic.trim().uppercase(),
                "showroom" to showroom.trim(),
                "weightGrams" to weightGrams,
                "ratePerGram" to ratePerGram,
                "dealValue" to dealValue,
                "note" to FormatUtils.capitalizeFirst(note.trim()),
                "followUpDone" to true,
                "cancelled" to false
            )
            val outcome = repository.updateRecordFields(
                recordId = record.id,
                overlayFields = overlay,
                customValuesOverlay = customValues.filterValues { it.isNotBlank() }
            )
            _closeDealTarget.value = null
            emitOutcomeSnackbar(outcome, customSyncMsg = "Business Closed & moved to Closed Customers!")
        }
    }

    fun openCancelDialog(record: CrmRecord) {
        _cancelTarget.value = record
    }

    fun dismissCancelDialog() {
        _cancelTarget.value = null
    }

    fun submitCancelAppointment(record: CrmRecord, reason: String) {
        viewModelScope.launch {
            val overlay = mapOf(
                "status" to "Appointment Cancelled",
                "cancelled" to true,
                "cancelReason" to FormatUtils.capitalizeFirst(reason.trim()),
                "followUpDone" to true
            )
            val outcome = repository.updateRecordFields(
                recordId = record.id,
                overlayFields = overlay
            )
            _cancelTarget.value = null
            emitOutcomeSnackbar(outcome, customSyncMsg = "Saved as Appointment Cancelled")
        }
    }

    fun openEditRecord(record: CrmRecord) {
        _editTarget.value = record
    }

    fun dismissEditRecord() {
        _editTarget.value = null
    }

    fun submitRecordEdit(
        record: CrmRecord,
        customerName: String,
        phone: String,
        company: String,
        location: String,
        callType: String,
        status: String,
        branch: String,
        apptDate: String,
        apptTime: String,
        note: String,
        detailsShared: Boolean,
        followUpDone: Boolean,
        customValues: Map<String, String>
    ) {
        viewModelScope.launch {
            val isCancelled = status.equals("Cancelled", true) ||
                status.equals("Appointment Cancelled", true)
            val cleanBranch = FormatUtils.normalizeShowroom(branch).ifBlank { branch.trim() }
            val overlay = mutableMapOf<String, Any?>(
                "customerName" to FormatUtils.capitalizeWordsStart(customerName.trim()),
                "phone" to phone.trim(),
                "company" to company,
                "location" to FormatUtils.capitalizeWordsStart(location.trim()),
                "callType" to callType,
                "status" to status,
                "branch" to cleanBranch,
                "apptDate" to apptDate.trim(),
                "apptTime" to apptTime.trim(),
                "note" to FormatUtils.capitalizeFirst(note.trim()),
                "detailsShared" to detailsShared,
                "followUpDone" to (followUpDone || isCancelled),
                "cancelled" to isCancelled
            )
            if (cleanBranch.equals("Nawala", true) || cleanBranch.equals("Mount Lavinia", true)) {
                overlay["showroom"] = cleanBranch
            }
            val outcome = repository.updateRecordFields(
                recordId = record.id,
                overlayFields = overlay,
                customValuesOverlay = customValues
            )
            _editTarget.value = null
            emitOutcomeSnackbar(outcome)
        }
    }

    fun setShowAllCallLogs(showAll: Boolean, navigateToCalls: Boolean = false) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(showAllCallLogs = showAll) }
            if (navigateToCalls) {
                _selectedTab.value = MainTab.CALLS
                _showSettings.value = false
            }
            _snackbarEvents.tryEmit(
                if (showAll) "Showing all device call logs" else "Showing today's call logs only"
            )
        }
    }

    fun addMemberNumber(name: String, phone: String) {
        val cleanPhone = phone.trim()
        if (FormatUtils.normalizePhoneKey(cleanPhone).isEmpty()) return
        val cleanName = FormatUtils.capitalizeWordsStart(name.trim()).ifBlank { "Staff Member" }
        viewModelScope.launch {
            repository.updateSettings { current ->
                val filtered = current.memberNumbers.filterNot {
                    FormatUtils.phonesMatch(it.phone, cleanPhone)
                }
                current.copy(memberNumbers = filtered + MemberNumber(cleanName, cleanPhone))
            }
            _snackbarEvents.tryEmit("Hidden member number: $cleanName")
        }
    }

    fun removeMemberNumber(phone: String) {
        viewModelScope.launch {
            repository.updateSettings { current ->
                current.copy(
                    memberNumbers = current.memberNumbers.filterNot {
                        FormatUtils.phonesMatch(it.phone, phone)
                    }
                )
            }
            _snackbarEvents.tryEmit("Member number removed")
        }
    }

    fun updateConnectionSettings(projectId: String, apiKey: String) {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(
                    projectId = projectId.trim().ifBlank { AppSettingsState.DEFAULT_PROJECT_ID },
                    apiKey = apiKey.trim().ifBlank { AppSettingsState.DEFAULT_API_KEY }
                )
            }
            syncNow(showToast = true)
        }
    }

    fun setAutoSync(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(autoSyncEnabled = enabled) }
        }
    }

    fun setRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(remindersEnabled = enabled) }
            ReminderScheduler.scheduleAll(app, settings.value.copy(remindersEnabled = enabled))
        }
    }

    fun setMorningReminderTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(morningReminderHour = hour, morningReminderMinute = minute)
            }
            ReminderScheduler.scheduleAll(
                app,
                settings.value.copy(morningReminderHour = hour, morningReminderMinute = minute)
            )
            _snackbarEvents.tryEmit(
                "Morning reminder set for %02d:%02d".format(hour, minute)
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(themeMode = mode) }
        }
    }

    fun setCallMonitorEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(callMonitorEnabled = enabled) }
            if (enabled) {
                CallMonitorService.startSafely(app)
            } else {
                CallMonitorService.stop(app)
            }
        }
    }

    fun markPermissionsPromptCompleted() {
        viewModelScope.launch {
            repository.updateSettings { it.copy(permissionsPromptCompleted = true) }
            if (settings.value.callMonitorEnabled) {
                CallMonitorService.startSafely(app)
            }
        }
    }

    fun markBatteryPromptShown() {
        viewModelScope.launch {
            repository.updateSettings { it.copy(batteryPromptShown = true) }
        }
    }

    fun showMessage(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }

    private fun emitOutcomeSnackbar(outcome: SaveOutcome, customSyncMsg: String = "Saved & synced") {
        val msg = when (outcome) {
            SaveOutcome.SYNCED -> customSyncMsg
            SaveOutcome.QUEUED_OFFLINE -> "Offline - saved locally & will sync"
            SaveOutcome.QUEUED_ON_ERROR -> "Queued locally - sync retry pending"
        }
        _snackbarEvents.tryEmit(msg)
    }

    private data class QuadCallLogInputs(
        val records: List<CrmRecord>,
        val showAll: Boolean,
        val members: List<MemberNumber>,
        val suggested: Map<String, String>
    )
}
