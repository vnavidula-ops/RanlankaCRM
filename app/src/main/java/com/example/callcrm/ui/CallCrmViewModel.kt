package com.example.callcrm.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import com.example.BuildConfig
import com.example.callcrm.CallCrmApplication
import com.example.callcrm.ai.ExtractedClosedDeal
import com.example.callcrm.ai.ExtractionUiState
import com.example.callcrm.ai.PhotoDealExtractor
import com.example.callcrm.ai.PreparedSlipPhoto
import com.example.callcrm.call.CallCaptureBus
import com.example.callcrm.call.CallerIdSuggestionBus
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.data.DeviceCallLogReader
import com.example.callcrm.data.SaveOutcome
import com.example.callcrm.model.AppSettingsState
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.CapturedCall
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmSharedState
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.model.MemberNumber
import com.example.callcrm.model.SyncStatusState
import com.example.callcrm.model.VoipCallLogEntry
import com.example.callcrm.reminders.ReminderScheduler
import com.example.callcrm.service.CallMonitorService
import com.example.callcrm.ui.theme.ThemeMode
import com.example.callcrm.update.ApkCompatibility
import com.example.callcrm.update.AppUpdateManager
import com.example.callcrm.update.AppUpdateState
import com.example.callcrm.update.GitHubReleaseInfo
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class MainTab(val route: String, val label: String) {
    TODAY("today", "Today"),
    QUEUE("queue", "Queue"),
    ADD("add", "Add"),
    CALLS("calls", "Calls"),
    SUMMARY("summary", "Summary")
}

data class PhotoClosedUiState(
    val selectedPhotoUri: Uri? = null,
    val preparedPhoto: PreparedSlipPhoto? = null,
    val isPreparingPhoto: Boolean = false,
    val photoError: String? = null,
    val extractionState: ExtractionUiState = ExtractionUiState.Idle,
    val isSaving: Boolean = false,
    val saveError: String? = null
)

sealed interface SlipPhotoViewerState {
    data object Closed : SlipPhotoViewerState
    data class Loading(val record: CrmRecord) : SlipPhotoViewerState
    data class Loaded(val record: CrmRecord, val bitmap: Bitmap) : SlipPhotoViewerState
    data class Error(val record: CrmRecord, val message: String) : SlipPhotoViewerState
}

class CallCrmViewModel(application: Application) : AndroidViewModel(application) {

    internal val app = application as CallCrmApplication
    internal val repository: CrmRepository = app.repository

    val sharedState: StateFlow<CrmSharedState> = repository.sharedState
    val todayTeamRecordings: StateFlow<List<com.example.callcrm.model.TodayTempRecording>> =
        repository.todayTeamRecordings
    val teamDailyLogs: StateFlow<List<com.example.callcrm.model.TeamMemberDailyLog>> =
        repository.teamDailyLogs
    val teamPresence: StateFlow<List<com.example.callcrm.model.TeamMemberPresence>> =
        repository.teamPresence
    val todayPettyCash: StateFlow<List<com.example.callcrm.model.PettyCashEntry>> =
        repository.todayPettyCash
    val syncStatus: StateFlow<SyncStatusState> = repository.syncStatus
    internal val _authSession = MutableStateFlow(AuthSessionState())
    val authSession: StateFlow<AuthSessionState> = _authSession.asStateFlow()
    private val _sessionHydrated = MutableStateFlow(false)

    val canViewTeamDailyLogs: StateFlow<Boolean> = sharedState
        .combine(authSession) { state, session ->
            state.accessControl.canViewAnyAssignedCallLogs(session)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val canViewAllSummary: StateFlow<Boolean> = sharedState
        .combine(authSession) { state, session ->
            state.accessControl.canSessionViewAllSummary(session)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    internal val _settings = MutableStateFlow(AppSettingsState())
    val settings: StateFlow<AppSettingsState> = _settings.asStateFlow()
    private val _settingsHydrated = MutableStateFlow(false)

    val isAppHydrated: StateFlow<Boolean> = combine(
        _settingsHydrated,
        _sessionHydrated,
        repository.isCacheHydrated
    ) { settingsReady, sessionReady, cacheReady ->
        settingsReady && sessionReady && cacheReady
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    private val callerIdCache: StateFlow<Map<String, String>> = repository.preferences.callerIdCacheFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    private val voipCalls: StateFlow<List<VoipCallLogEntry>> = repository.preferences.voipCallsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val pendingCapturedCall: StateFlow<CapturedCall?> = CallCaptureBus.pendingCapturedCall
    val requestedTab: StateFlow<String?> = CallCaptureBus.requestedTab

    internal val _selectedTab = MutableStateFlow(MainTab.TODAY)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _addScreenMode = MutableStateFlow(0)
    val addScreenMode: StateFlow<Int> = _addScreenMode.asStateFlow()

    internal val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()

    private val _recentCalls = MutableStateFlow<List<DeviceCallLogEntry>>(emptyList())
    val recentCalls: StateFlow<List<DeviceCallLogEntry>> = _recentCalls.asStateFlow()

    val bossCallsForAdmin: StateFlow<List<DeviceCallLogEntry>> = sharedState
        .combine(authSession) { state, session ->
            val allowedBoss = state.accessControl.canSessionViewMemberLog(
                session = session,
                targetOwnerEmail = state.bossCallLogs.ownerEmail,
                targetOwnerUid = state.bossCallLogs.ownerUid
            )
            if (allowedBoss) {
                CrmRepository.enrichBossCallsWithCrm(
                    rawCalls = state.bossCallLogs.calls,
                    records = state.records,
                    pendingRecordIds = state.pendingRecordIds
                )
            } else {
                emptyList()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    internal val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _closeDealTarget = MutableStateFlow<CrmRecord?>(null)
    val closeDealTarget: StateFlow<CrmRecord?> = _closeDealTarget.asStateFlow()

    private val _cancelTarget = MutableStateFlow<CrmRecord?>(null)
    val cancelTarget: StateFlow<CrmRecord?> = _cancelTarget.asStateFlow()

    private val _notVisitedTarget = MutableStateFlow<CrmRecord?>(null)
    val notVisitedTarget: StateFlow<CrmRecord?> = _notVisitedTarget.asStateFlow()

    private val _visitedOnlyTarget = MutableStateFlow<CrmRecord?>(null)
    val visitedOnlyTarget: StateFlow<CrmRecord?> = _visitedOnlyTarget.asStateFlow()

    private val _rescheduleTarget = MutableStateFlow<CrmRecord?>(null)
    val rescheduleTarget: StateFlow<CrmRecord?> = _rescheduleTarget.asStateFlow()

    private val _followUpOutcomeTarget = MutableStateFlow<CrmRecord?>(null)
    val followUpOutcomeTarget: StateFlow<CrmRecord?> = _followUpOutcomeTarget.asStateFlow()

    private val _editTarget = MutableStateFlow<CrmRecord?>(null)
    val editTarget: StateFlow<CrmRecord?> = _editTarget.asStateFlow()

    internal val _updateState = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val updateState: StateFlow<AppUpdateState> = _updateState.asStateFlow()

    internal val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    internal val _photoClosedState = MutableStateFlow(PhotoClosedUiState())
    val photoClosedState: StateFlow<PhotoClosedUiState> = _photoClosedState.asStateFlow()

    internal val _slipPhotoViewer = MutableStateFlow<SlipPhotoViewerState>(SlipPhotoViewerState.Closed)
    val slipPhotoViewer: StateFlow<SlipPhotoViewerState> = _slipPhotoViewer.asStateFlow()

    private val saveCallMutex = Mutex()
    @Volatile
    private var lastSavedSignature: String = ""
    @Volatile
    private var lastSavedAtMillis: Long = 0L
    @Volatile
    private var lastSavedRecord: CrmRecord? = null

    internal var hasAutoCheckedUpdates = false
    private var pollingJob: Job? = null
    private var presenceHeartbeatJob: Job? = null
    internal var extractJob: Job? = null

    init {
        viewModelScope.launch {
            repository.authSessionFlow.collect { session ->
                _authSession.value = session
                _sessionHydrated.value = true
            }
        }
        viewModelScope.launch {
            repository.preferences.settingsFlow.collect { cfg ->
                _settings.value = cfg
                _settingsHydrated.value = true
            }
        }
        viewModelScope.launch {
            isAppHydrated.first { it }
            combine(
                sharedState,
                settings,
                callerIdCache,
                voipCalls,
                CallerIdSuggestionBus.updates
            ) { state, cfg, suggested, voips, _ ->
                CallLogInputs(
                    records = state.records,
                    pendingRecordIds = state.pendingRecordIds,
                    showAll = cfg.showAllCallLogs,
                    members = cfg.memberNumbers,
                    suggested = suggested,
                    voips = voips,
                    sim1Enabled = cfg.sim1Enabled,
                    sim2Enabled = cfg.sim2Enabled,
                    sim1Company = cfg.sim1Company,
                    sim2Company = cfg.sim2Company
                )
            }.collect { input ->
                refreshDeviceCallLog(
                    records = input.records,
                    pendingRecordIds = input.pendingRecordIds,
                    showAllLogs = input.showAll,
                    memberNumbers = input.members,
                    suggestedCallerNames = input.suggested,
                    voipEntries = input.voips,
                    sim1Enabled = input.sim1Enabled,
                    sim2Enabled = input.sim2Enabled,
                    sim1Company = input.sim1Company,
                    sim2Company = input.sim2Company
                )
            }
        }
        startPollingLoop()
        viewModelScope.launch {
            isAppHydrated.first { it }
            delay(2500L)
            val shouldAutoCheck = !authSession.value.isSuperAdmin || settings.value.autoCheckUpdates
            if (!hasAutoCheckedUpdates && shouldAutoCheck && settings.value.permissionsPromptCompleted) {
                hasAutoCheckedUpdates = true
                checkForUpdates(manual = false)
            }
        }
    }

    private fun startPollingLoop() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            isAppHydrated.first { it }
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
            isAppHydrated.first { it }
            val cfg = settings.value
            val currentState = sharedState.value
            refreshDeviceCallLog(
                records = currentState.records,
                pendingRecordIds = currentState.pendingRecordIds,
                showAllLogs = cfg.showAllCallLogs,
                memberNumbers = cfg.memberNumbers,
                suggestedCallerNames = callerIdCache.value,
                voipEntries = voipCalls.value,
                sim1Enabled = cfg.sim1Enabled,
                sim2Enabled = cfg.sim2Enabled,
                sim1Company = cfg.sim1Company,
                sim2Company = cfg.sim2Company
            )
            if (cfg.autoSyncEnabled) {
                repository.syncNow()
            }
            launch { repository.reportPresence(isOnline = true) }
            launch { repository.refreshTeamPresence() }
            launch { repository.refreshTodayPettyCash() }
            val currentUpdate = _updateState.value
            val shouldAutoCheck = !authSession.value.isSuperAdmin || cfg.autoCheckUpdates
            if (currentUpdate is AppUpdateState.NeedsInstallPermission && AppUpdateManager.canInstallPackages(app)) {
                _updateState.value = AppUpdateState.ReadyToInstall(currentUpdate.release, currentUpdate.apkFilePath)
                AppUpdateManager.launchApkInstaller(app, currentUpdate.apkFilePath)
            } else if (!hasAutoCheckedUpdates && shouldAutoCheck && cfg.permissionsPromptCompleted) {
                hasAutoCheckedUpdates = true
                checkForUpdates(manual = false)
            }
        }
    }

    fun onAppForegrounded() {
        presenceHeartbeatJob?.cancel()
        presenceHeartbeatJob = viewModelScope.launch {
            isAppHydrated.first { it }
            repository.reportPresence(isOnline = true, force = true)
            repository.refreshTeamPresence()
            repository.refreshTodayPettyCash()
            var tick = 0
            while (isActive) {
                delay(60_000L)
                tick++
                val session = authSession.value
                val access = sharedState.value.accessControl
                if (session.isSignedIn && tick % 3 == 0) {
                    repository.reportPresence(isOnline = true, force = false)
                }
                if (session.isSuperAdmin || access.isManagerialSession(session)) {
                    repository.refreshTeamPresence()
                }
            }
        }
    }

    fun onAppBackgrounded() {
        presenceHeartbeatJob?.cancel()
        presenceHeartbeatJob = null
        viewModelScope.launch {
            repository.reportPresence(isOnline = false, force = true)
        }
    }

    override fun onCleared() {
        presenceHeartbeatJob?.cancel()
        pollingJob?.cancel()
        super.onCleared()
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
        _showSettings.value = false
    }

    fun selectAddMode(mode: Int) {
        _addScreenMode.value = mode.coerceIn(0, 3)
    }

    fun openPhotoClosedEntry() {
        _addScreenMode.value = 2
        _selectedTab.value = MainTab.ADD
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
            launch { repository.reportPresence(isOnline = true) }
            launch { repository.refreshTeamPresence() }
            launch { repository.refreshTodayPettyCash() }
            val cfg = settings.value
            val currentState = sharedState.value
            refreshDeviceCallLog(
                records = currentState.records,
                pendingRecordIds = currentState.pendingRecordIds,
                showAllLogs = cfg.showAllCallLogs,
                memberNumbers = cfg.memberNumbers,
                suggestedCallerNames = callerIdCache.value,
                voipEntries = voipCalls.value,
                sim1Enabled = cfg.sim1Enabled,
                sim2Enabled = cfg.sim2Enabled,
                sim1Company = cfg.sim1Company,
                sim2Company = cfg.sim2Company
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
        pendingRecordIds: Set<String> = sharedState.value.pendingRecordIds,
        showAllLogs: Boolean = settings.value.showAllCallLogs,
        memberNumbers: List<MemberNumber> = settings.value.memberNumbers,
        suggestedCallerNames: Map<String, String> = callerIdCache.value,
        voipEntries: List<VoipCallLogEntry> = voipCalls.value,
        sim1Enabled: Boolean = settings.value.sim1Enabled,
        sim2Enabled: Boolean = settings.value.sim2Enabled,
        sim1Company: String = settings.value.sim1Company,
        sim2Company: String = settings.value.sim2Company
    ) {
        viewModelScope.launch {
            val entries = withContext(Dispatchers.IO) {
                DeviceCallLogReader.readRecentCalls(
                    context = app,
                    crmRecords = records,
                    showAllLogs = showAllLogs,
                    memberNumbers = memberNumbers,
                    suggestedCallerNames = suggestedCallerNames,
                    voipCalls = voipEntries,
                    pendingRecordIds = pendingRecordIds,
                    sim1Enabled = sim1Enabled,
                    sim2Enabled = sim2Enabled,
                    sim1Company = sim1Company,
                    sim2Company = sim2Company
                )
            }
            _recentCalls.value = entries
            if (authSession.value.effectiveRole == CrmUserRole.BOSS &&
                settings.value.shareBossCallLogs &&
                entries.isNotEmpty()
            ) {
                launch(Dispatchers.IO) {
                    repository.uploadBossCallLogs(entries)
                }
            }
            if (authSession.value.isSignedIn) {
                launch(Dispatchers.IO) {
                    repository.syncOwnDailyCallLogAndRecordings(entries)
                }
            }
            if (sharedState.value.accessControl.canViewAnyAssignedCallLogs(authSession.value)) {
                launch(Dispatchers.IO) {
                    repository.refreshTodayTeamTempRecordings()
                }
                launch(Dispatchers.IO) {
                    repository.refreshTeamDailyLogs()
                }
            }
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
                callDuration = entry.durationText, // TODAY'S TOTAL duration
                simSlot = entry.simSlot,
                simCompanyHint = entry.simCompanyHint,
                source = if (entry.name.isNotBlank()) "phone_contact" else "android",
                callSource = entry.callSource,
                calls = entry.calls,
                recordingStorageBucket = entry.recordingStorageBucket,
                recordingStoragePath = entry.recordingStoragePath,
                recordingName = entry.recordingName,
                recordingMimeType = entry.recordingMimeType,
                recordingSizeBytes = entry.recordingSizeBytes
            )
        )
    }

    suspend fun loadRemoteTempRecordingFile(
        storageBucket: String,
        storagePath: String,
        mimeType: String,
        fileKey: String,
        targetOwnerEmail: String = "",
        targetOwnerUid: String = ""
    ): Result<java.io.File> {
        return repository.loadAuthorizedTempRecordingFile(
            storageBucket = storageBucket,
            storagePath = storagePath,
            mimeType = mimeType,
            fileKey = fileKey,
            targetOwnerEmail = targetOwnerEmail,
            targetOwnerUid = targetOwnerUid
        )
    }

    fun refreshTodayTeamAudio(onComplete: (Result<Int>) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.refreshTodayTeamTempRecordings()
            onComplete(res.map { it.size })
        }
    }

    fun refreshTeamDailyLogs(onComplete: (Result<Int>) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.refreshTeamDailyLogs()
            onComplete(res.map { it.size })
        }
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
            saveCallMutex.withLock {
                val effectiveCallDate = callDate.ifBlank { FormatUtils.todayDate() }
                val effectiveTime = time.ifBlank { FormatUtils.currentTimeHm() }
                val cleanName = FormatUtils.capitalizeWordsStart(customerName.trim())
                val cleanPhone = phone.trim()
                val cleanCompany = FormatUtils.capitalizeFirst(company.trim())
                val cleanLocation = FormatUtils.capitalizeWordsStart(location.trim())
                val cleanBranch = FormatUtils.normalizeShowroom(branch).ifBlank { branch.trim() }
                val cleanNote = FormatUtils.capitalizeFirst(note.trim())
                val cleanCustom = customValues.filterValues { it.isNotBlank() }

                val signature = "${FormatUtils.normalizePhoneKey(cleanPhone)}|${cleanName.lowercase()}|$effectiveCallDate"
                val now = System.currentTimeMillis()
                val cachedSameTap = lastSavedRecord
                if (signature == lastSavedSignature &&
                    cachedSameTap != null &&
                    (now - lastSavedAtMillis) <= 5_000L
                ) {
                    _snackbarEvents.tryEmit("Already saved today (duplicate prevented)")
                    onComplete(SaveOutcome.SYNCED, cachedSameTap)
                    return@withLock
                }

                val isClosed = status.equals("Closed", true) ||
                    status.equals("Business Closed", true) ||
                    status.equals("Closed Business", true)
                val isCancelled = status.equals("Cancelled", true) ||
                    status.equals("Appointment Cancelled", true)
                val resolvedShowroom = if (cleanBranch.equals("Nawala", true) || cleanBranch.equals("Mount Lavinia", true)) {
                    cleanBranch
                } else {
                    ""
                }
                val resolvedStatus = status.ifBlank { callType.ifBlank { "Logged" } }

                val existingToday = CrmRepository.findSameDayDuplicateRecord(
                    records = sharedState.value.records,
                    phone = cleanPhone,
                    customerName = cleanName,
                    callDate = effectiveCallDate
                )

                if (existingToday != null) {
                    val mergedNote = cleanNote.ifBlank { existingToday.note }
                    val overlay = mutableMapOf<String, Any?>(
                        "callDate" to effectiveCallDate,
                        "time" to effectiveTime,
                        "company" to cleanCompany.ifBlank { existingToday.company },
                        "customerName" to cleanName.ifBlank { existingToday.customerName },
                        "phone" to cleanPhone.ifBlank { existingToday.phone },
                        "location" to cleanLocation.ifBlank { existingToday.location },
                        "callType" to callType.ifBlank { existingToday.callType },
                        "status" to resolvedStatus,
                        "branch" to cleanBranch.ifBlank { existingToday.branch },
                        "apptDate" to apptDate.trim().ifBlank { existingToday.apptDate },
                        "apptTime" to apptTime.trim().ifBlank { existingToday.apptTime },
                        "callDuration" to callDuration.trim().ifBlank { existingToday.callDuration },
                        "note" to mergedNote,
                        "detailsShared" to (detailsShared || existingToday.detailsShared),
                        "followUpDone" to (isClosed || isCancelled),
                        "cancelled" to isCancelled
                    )
                    if (resolvedShowroom.isNotBlank()) {
                        overlay["showroom"] = resolvedShowroom
                    }
                    val updatedRec = existingToday.copy(
                        callDate = effectiveCallDate,
                        time = effectiveTime,
                        company = cleanCompany.ifBlank { existingToday.company },
                        customerName = cleanName.ifBlank { existingToday.customerName },
                        phone = cleanPhone.ifBlank { existingToday.phone },
                        location = cleanLocation.ifBlank { existingToday.location },
                        callType = callType.ifBlank { existingToday.callType },
                        status = resolvedStatus,
                        branch = cleanBranch.ifBlank { existingToday.branch },
                        showroom = resolvedShowroom.ifBlank { existingToday.showroom },
                        apptDate = apptDate.trim().ifBlank { existingToday.apptDate },
                        apptTime = apptTime.trim().ifBlank { existingToday.apptTime },
                        callDuration = callDuration.trim().ifBlank { existingToday.callDuration },
                        note = mergedNote,
                        detailsShared = detailsShared || existingToday.detailsShared,
                        followUpDone = isClosed || isCancelled,
                        cancelled = isCancelled,
                        customValues = existingToday.customValues + cleanCustom
                    )
                    val outcome = repository.updateRecordFields(
                        recordId = existingToday.id,
                        overlayFields = overlay,
                        customValuesOverlay = cleanCustom
                    )
                    lastSavedSignature = signature
                    lastSavedAtMillis = now
                    lastSavedRecord = updatedRec
                    emitOutcomeSnackbar(outcome, customSyncMsg = "Updated today's existing record (duplicate prevented)")
                    scheduleRecordingUploadIfAttached(updatedRec.id, updatedRec.company, cleanCustom)
                    onComplete(outcome, updatedRec)
                    return@withLock
                }

                val record = CrmRecord(
                    id = FormatUtils.generateRecordId(),
                    callDate = effectiveCallDate,
                    time = effectiveTime,
                    company = cleanCompany,
                    customerName = cleanName,
                    phone = cleanPhone,
                    location = cleanLocation,
                    callType = callType,
                    status = resolvedStatus,
                    branch = cleanBranch,
                    showroom = resolvedShowroom,
                    apptDate = apptDate.trim(),
                    apptTime = apptTime.trim(),
                    callDuration = callDuration.trim(),
                    note = cleanNote,
                    detailsShared = detailsShared,
                    followUpDone = isClosed || isCancelled,
                    addToFollowUps = cleanCustom["manualFollowUp"].equals("true", ignoreCase = true),
                    isWalkIn = false,
                    cancelled = isCancelled,
                    createdById = authSession.value.effectiveUid(),
                    createdByName = authSession.value.effectiveDisplayName,
                    source = source,
                    createdAtMs = now,
                    customValues = cleanCustom + mapOf(
                        "createdByRole" to authSession.value.effectiveRole.displayName
                    )
                )
                val outcome = repository.addRecord(record)
                lastSavedSignature = signature
                lastSavedAtMillis = now
                lastSavedRecord = record
                emitOutcomeSnackbar(outcome)
                scheduleRecordingUploadIfAttached(record.id, record.company, cleanCustom)
                onComplete(outcome, record)
            }
        }
    }

    private fun scheduleRecordingUploadIfAttached(
        recordId: String,
        company: String,
        customValues: Map<String, String>
    ) {
        val alreadyUploadedPath = customValues[com.example.callcrm.util.CustomerMetaKeys.RECORDING_STORAGE_PATH].orEmpty().trim()
        if (alreadyUploadedPath.isNotBlank()) return
        val uri = customValues[com.example.callcrm.util.CustomerMetaKeys.RECORDING_URI].orEmpty().trim()
        if (uri.isBlank() || recordId.isBlank()) return
        val displayName = customValues[com.example.callcrm.util.CustomerMetaKeys.RECORDING_NAME].orEmpty().trim()
        viewModelScope.launch {
            val res = repository.uploadAndAttachCallRecording(
                recordId = recordId,
                company = company,
                audioUriString = uri,
                displayName = displayName
            )
            when {
                res.uploadedToFirebaseStorage ->
                    _snackbarEvents.tryEmit("Call audio uploaded for Web CRM playback")
                res.cachedLocally ->
                    _snackbarEvents.tryEmit(res.warningMessage ?: "Call audio cached locally on device")
                !res.warningMessage.isNullOrBlank() ->
                    _snackbarEvents.tryEmit(res.warningMessage)
            }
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
                createdById = authSession.value.effectiveUid(),
                createdByName = authSession.value.effectiveDisplayName,
                source = "android",
                createdAtMs = System.currentTimeMillis(),
                customValues = mapOf(
                    "createdByRole" to authSession.value.effectiveRole.displayName
                )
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
            if (done) closeDuplicateOpenFollowUps(record)
            emitOutcomeSnackbar(outcome, customSyncMsg = if (done) "Follow-up marked done" else "Follow-up reopened")
        }
    }

    fun openVisitedOnlyDialog(record: CrmRecord) {
        _visitedOnlyTarget.value = record
    }

    fun dismissVisitedOnlyDialog() {
        _visitedOnlyTarget.value = null
    }

    fun submitVisitedOnlyReason(record: CrmRecord, reason: String) {
        viewModelScope.launch {
            val cleanReason = FormatUtils.capitalizeFirst(reason.trim().ifBlank { "Visited Only" })
            val outcome = repository.updateRecordFields(
                recordId = record.id,
                overlayFields = mapOf(
                    "status" to "Visited Only",
                    "cancelReason" to cleanReason,
                    "followUpDone" to true,
                    "cancelled" to false
                ),
                customValuesOverlay = mapOf(
                    "followUpOutcome" to "Visited Only",
                    "visitOnlyReason" to cleanReason,
                    "outcomeDate" to FormatUtils.todayDate()
                )
            )
            closeDuplicateOpenFollowUps(record)
            _visitedOnlyTarget.value = null
            emitOutcomeSnackbar(outcome, customSyncMsg = "Marked Visited Only & synced")
        }
    }

    fun openNotVisitedDialog(record: CrmRecord) {
        _notVisitedTarget.value = record
    }

    fun dismissNotVisitedDialog() {
        _notVisitedTarget.value = null
    }

    fun submitNotVisitedNoAnswer(record: CrmRecord, detail: String) {
        viewModelScope.launch {
            val cleanDetail = FormatUtils.capitalizeFirst(detail.trim().ifBlank { "Not Visited / Not Answer" })
            val outcome = repository.updateRecordFields(
                recordId = record.id,
                overlayFields = mapOf(
                    "status" to "Not Visited / Not Answer",
                    "cancelled" to true,
                    "cancelReason" to cleanDetail,
                    "followUpDone" to true
                ),
                customValuesOverlay = mapOf(
                    "followUpOutcome" to "Not Visited / Not Answer",
                    "followUpOutcomeNote" to cleanDetail,
                    "outcomeDate" to FormatUtils.todayDate()
                )
            )
            closeDuplicateOpenFollowUps(record)
            _notVisitedTarget.value = null
            emitOutcomeSnackbar(outcome, customSyncMsg = "Saved: $cleanDetail")
        }
    }

    fun openRescheduleDialog(record: CrmRecord) {
        _rescheduleTarget.value = record
    }

    fun dismissRescheduleDialog() {
        _rescheduleTarget.value = null
    }

    fun submitRescheduleFollowUp(record: CrmRecord, newDate: String, newTime: String, note: String) {
        viewModelScope.launch {
            val cleanNote = FormatUtils.capitalizeFirst(note.trim())
            val overlay = mutableMapOf<String, Any?>(
                "status" to "Rescheduled",
                "apptDate" to newDate.trim(),
                "apptTime" to newTime.trim(),
                "followUpDone" to false,
                "cancelled" to false
            )
            if (cleanNote.isNotBlank()) {
                overlay["note"] = cleanNote
            }
            val outcome = repository.updateRecordFields(
                recordId = record.id,
                overlayFields = overlay,
                customValuesOverlay = mapOf(
                    "rescheduled" to "true",
                    "followUpOutcome" to "Rescheduled",
                    "outcomeDate" to FormatUtils.todayDate()
                )
            )
            closeDuplicateOpenFollowUps(record)
            _rescheduleTarget.value = null
            emitOutcomeSnackbar(outcome, customSyncMsg = "Rescheduled to $newDate")
        }
    }

    fun openFollowUpOutcomeDialog(record: CrmRecord) {
        _followUpOutcomeTarget.value = record
    }

    fun dismissFollowUpOutcomeDialog() {
        _followUpOutcomeTarget.value = null
    }

    fun submitFollowUpAsAppointment(
        record: CrmRecord,
        mode: String,
        branch: String,
        date: String,
        time: String,
        note: String
    ) {
        viewModelScope.launch {
            val cleanBranch = FormatUtils.normalizeShowroom(branch).ifBlank { branch.trim() }
            val cleanNote = FormatUtils.capitalizeFirst(note.trim())
            val overlay = mutableMapOf<String, Any?>(
                "callType" to "Appointment",
                "status" to mode,
                "branch" to cleanBranch,
                "apptDate" to date.trim(),
                "apptTime" to time.trim(),
                "followUpDone" to false,
                "cancelled" to false
            )
            if (cleanBranch.equals("Nawala", true) || cleanBranch.equals("Mount Lavinia", true)) {
                overlay["showroom"] = cleanBranch
            }
            if (cleanNote.isNotBlank()) {
                overlay["note"] = cleanNote
            }
            val outcome = repository.updateRecordFields(
                recordId = record.id,
                overlayFields = overlay,
                customValuesOverlay = mapOf(
                    "followUpOutcome" to mode,
                    "manualFollowUp" to "false"
                )
            )
            closeDuplicateOpenFollowUps(record)
            _followUpOutcomeTarget.value = null
            emitOutcomeSnackbar(outcome, customSyncMsg = "Scheduled $mode for ${date.trim()}")
        }
    }

    fun submitFollowUpNotInterested(record: CrmRecord, note: String) {
        viewModelScope.launch {
            val cleanReason = FormatUtils.capitalizeFirst(note.trim().ifBlank { "Customer Not Interested" })
            val outcome = repository.updateRecordFields(
                recordId = record.id,
                overlayFields = mapOf(
                    "status" to "Not Interested",
                    "cancelled" to true,
                    "cancelReason" to cleanReason,
                    "followUpDone" to true
                ),
                customValuesOverlay = mapOf(
                    "followUpOutcome" to "Not Interested",
                    "followUpOutcomeNote" to cleanReason,
                    "outcomeDate" to FormatUtils.todayDate(),
                    "manualFollowUp" to "false"
                )
            )
            closeDuplicateOpenFollowUps(record)
            _followUpOutcomeTarget.value = null
            emitOutcomeSnackbar(outcome, customSyncMsg = "Completed: Not Interested")
        }
    }

    fun submitFollowUpNoAnswer(
        record: CrmRecord,
        needFollowBack: Boolean,
        followBackDate: String,
        note: String
    ) {
        viewModelScope.launch {
            val cleanNote = FormatUtils.capitalizeFirst(note.trim())
            if (needFollowBack) {
                val targetDate = followBackDate.trim().ifBlank { FormatUtils.tomorrowDate() }
                val overlay = mutableMapOf<String, Any?>(
                    "status" to "Follow-Up",
                    "apptDate" to targetDate,
                    "followUpDone" to false,
                    "cancelled" to false
                )
                if (cleanNote.isNotBlank()) {
                    overlay["note"] = cleanNote
                }
                val outcome = repository.updateRecordFields(
                    recordId = record.id,
                    overlayFields = overlay,
                    customValuesOverlay = mapOf(
                        "manualFollowUp" to "true",
                        "followUpOutcome" to "No Answer - Follow-Back",
                        "outcomeDate" to FormatUtils.todayDate()
                    )
                )
                closeDuplicateOpenFollowUps(record)
                _followUpOutcomeTarget.value = null
                emitOutcomeSnackbar(outcome, customSyncMsg = "Follow-back scheduled for $targetDate")
            } else {
                val reason = cleanNote.ifBlank { "No Answer - Completed" }
                val outcome = repository.updateRecordFields(
                    recordId = record.id,
                    overlayFields = mapOf(
                        "status" to "No Answer - Completed",
                        "cancelled" to true,
                        "cancelReason" to reason,
                        "followUpDone" to true
                    ),
                    customValuesOverlay = mapOf(
                        "followUpOutcome" to "Not Visited / Not Answer",
                        "followUpOutcomeNote" to reason,
                        "outcomeDate" to FormatUtils.todayDate(),
                        "manualFollowUp" to "false"
                    )
                )
                closeDuplicateOpenFollowUps(record)
                _followUpOutcomeTarget.value = null
                emitOutcomeSnackbar(outcome, customSyncMsg = "Completed: No Answer (finished)")
            }
        }
    }

    internal suspend fun closeDuplicateOpenFollowUps(primary: CrmRecord) {
        val targetKey = CrmRepository.customerDedupKey(primary)
        val today = FormatUtils.todayDate()
        val duplicates = sharedState.value.records.filter { other ->
            other.id != primary.id &&
                other.id.isNotBlank() &&
                CrmRepository.customerDedupKey(other) == targetKey &&
                CrmRepository.needsFollowUp(other, sharedState.value.records, today)
        }
        for (dup in duplicates) {
            repository.updateRecordFields(
                recordId = dup.id,
                overlayFields = mapOf("followUpDone" to true),
                customValuesOverlay = mapOf("manualFollowUp" to "false")
            )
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
            val customOverlay = customValues.filterValues { it.isNotBlank() }.toMutableMap().apply {
                if (CrmRepository.isFollowUpEligible(record) || record.isWalkIn) {
                    put("followUpOutcome", "Closed Business")
                    put("outcomeDate", FormatUtils.todayDate())
                }
            }
            val outcome = repository.updateRecordFields(
                recordId = record.id,
                overlayFields = overlay,
                customValuesOverlay = customOverlay
            )
            closeDuplicateOpenFollowUps(record)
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
            val cleanReason = FormatUtils.capitalizeFirst(reason.trim())
            val overlay = mapOf(
                "status" to "Appointment Cancelled",
                "cancelled" to true,
                "cancelReason" to cleanReason,
                "followUpDone" to true
            )
            val outcome = repository.updateRecordFields(
                recordId = record.id,
                overlayFields = overlay,
                customValuesOverlay = mapOf(
                    "followUpOutcome" to "Not Visited / Not Answer",
                    "followUpOutcomeNote" to cleanReason,
                    "outcomeDate" to FormatUtils.todayDate()
                )
            )
            closeDuplicateOpenFollowUps(record)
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
        customValues: Map<String, String>,
        manualRegular: Boolean = record.manualRegular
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
                "cancelled" to isCancelled,
                "manualRegular" to manualRegular
            )
            if (cleanBranch.equals("Nawala", true) || cleanBranch.equals("Mount Lavinia", true)) {
                overlay["showroom"] = cleanBranch
            }
            val outcome = repository.updateRecordFields(
                recordId = record.id,
                overlayFields = overlay,
                customValuesOverlay = customValues
            )
            if (!manualRegular && record.manualRegular) {
                val phoneKey = FormatUtils.normalizePhoneKey(phone)
                if (phoneKey.length >= 7) {
                    sharedState.value.records
                        .filter {
                            it.id != record.id &&
                                it.manualRegular &&
                                FormatUtils.normalizePhoneKey(it.phone) == phoneKey
                        }
                        .forEach { other ->
                            repository.updateRecordFields(
                                recordId = other.id,
                                overlayFields = mapOf("manualRegular" to false)
                            )
                        }
                }
            }
            _editTarget.value = null
            emitOutcomeSnackbar(outcome)
        }
    }

    fun toggleCustomerRegular(record: CrmRecord, makeRegular: Boolean) {
        viewModelScope.launch {
            val phoneKey = FormatUtils.normalizePhoneKey(record.phone)
            val targets = if (makeRegular) {
                listOf(record)
            } else {
                val flagged = if (phoneKey.length >= 7) {
                    sharedState.value.records.filter {
                        it.manualRegular && FormatUtils.normalizePhoneKey(it.phone) == phoneKey
                    }
                } else {
                    emptyList()
                }
                if (flagged.isNotEmpty()) flagged else listOf(record)
            }

            var lastOutcome: SaveOutcome? = null
            for (target in targets) {
                lastOutcome = repository.updateRecordFields(
                    recordId = target.id,
                    overlayFields = mapOf("manualRegular" to makeRegular)
                )
            }
            if (lastOutcome != null) {
                val message = if (makeRegular) {
                    "Marked as Regular Customer ★"
                } else {
                    "Switched back to New Customer"
                }
                val suffix = when (lastOutcome) {
                    SaveOutcome.SYNCED -> ""
                    SaveOutcome.QUEUED_OFFLINE -> " (Queued offline)"
                    SaveOutcome.QUEUED_ON_ERROR -> " (Saved locally — will retry sync)"
                }
                _snackbarEvents.tryEmit(message + suffix)
            }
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

    fun updateConnectionSettings(
        projectId: String,
        apiKey: String,
        firestoreCollection: String = settings.value.firestoreCollection,
        firestoreStateDoc: String = settings.value.firestoreStateDoc,
        firestoreListCollection: String = settings.value.firestoreListCollection,
        customServerEnabled: Boolean = settings.value.customServerEnabled,
        customServerUrl: String = settings.value.customServerUrl,
        customServerToken: String = settings.value.customServerToken,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (!authSession.value.isSuperAdmin) {
            val err = SecurityException("Only Super Admin can change data destination or server settings.")
            _snackbarEvents.tryEmit(err.message ?: "Super Admin access required")
            onResult(Result.failure(err))
            return
        }
        viewModelScope.launch {
            val res = repository.updateDataDestinationConfig(
                projectId = projectId,
                apiKey = apiKey,
                firestoreCollection = firestoreCollection,
                firestoreStateDoc = firestoreStateDoc,
                firestoreListCollection = firestoreListCollection,
                customServerEnabled = customServerEnabled,
                customServerUrl = customServerUrl,
                customServerToken = customServerToken
            )
            res.onSuccess {
                _snackbarEvents.tryEmit("Data destination saved — testing sync...")
                syncNow(showToast = true)
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "Could not save connection settings")
            }
            onResult(res)
        }
    }

    fun testCustomServerConnection(
        endpointUrl: String,
        bearerToken: String,
        onResult: (Result<String>) -> Unit
    ) {
        if (!authSession.value.isSuperAdmin) {
            val err = SecurityException("Only Super Admin can test or change server settings.")
            _snackbarEvents.tryEmit(err.message ?: "Super Admin access required")
            onResult(Result.failure(err))
            return
        }
        viewModelScope.launch {
            onResult(repository.testCustomServerConnection(endpointUrl, bearerToken))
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

    fun updateSimSettings(
        slot: Int,
        enabled: Boolean? = null,
        company: String? = null
    ) {
        val code = company?.trim()?.takeIf { it.isNotEmpty() }?.let { FormatUtils.extractCompanyCode(it) }
        viewModelScope.launch {
            repository.updateSettings { current ->
                when (slot) {
                    1 -> current.copy(
                        sim1Enabled = enabled ?: current.sim1Enabled,
                        sim1Company = code ?: current.sim1Company
                    )
                    2 -> current.copy(
                        sim2Enabled = enabled ?: current.sim2Enabled,
                        sim2Company = code ?: current.sim2Company
                    )
                    else -> current
                }
            }
            val msg = when {
                enabled == false -> "SIM $slot calls hidden on this phone"
                enabled == true -> "SIM $slot enabled for CRM calls"
                code != null -> "SIM $slot set to $code on this phone"
                else -> "SIM settings saved"
            }
            _snackbarEvents.tryEmit(msg)
        }
    }

    fun setShareBossCallLogs(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(shareBossCallLogs = enabled) }
            if (enabled && authSession.value.effectiveRole == CrmUserRole.BOSS) {
                val res = repository.uploadBossCallLogs(_recentCalls.value, force = true)
                res.onSuccess { count ->
                    _snackbarEvents.tryEmit("Boss call log sharing ON • Synced $count calls to Admin")
                }.onFailure { err ->
                    _snackbarEvents.tryEmit(err.message ?: "Enabled — will sync when online")
                }
            } else if (!enabled) {
                _snackbarEvents.tryEmit("Boss call log sharing paused on this phone")
            }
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

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(autoCheckUpdates = enabled) }
        }
    }

    fun updateGithubRepo(repo: String) {
        val clean = AppUpdateManager.sanitizeRepo(repo)
        viewModelScope.launch {
            repository.updateSettings { it.copy(githubRepo = clean) }
            _snackbarEvents.tryEmit("Update source saved: $clean")
        }
    }

    fun dismissUpdateDialog() {
        _showUpdateDialog.value = false
    }

    fun openUpdateDialogIfReady() {
        val st = _updateState.value
        if (st is AppUpdateState.UpdateAvailable ||
            st is AppUpdateState.Downloading ||
            st is AppUpdateState.ReadyToInstall ||
            st is AppUpdateState.NeedsInstallPermission ||
            st is AppUpdateState.SignatureMismatch
        ) {
            _showUpdateDialog.value = true
        }
    }

    // --- Delegated app updates (see CallCrmViewModelUpdates.kt) ---
    fun checkForUpdates(manual: Boolean = true) =
        checkForUpdatesImpl(manual)

    fun downloadAndInstallUpdate(release: GitHubReleaseInfo) =
        downloadAndInstallUpdateImpl(release)

    fun installDownloadedUpdate(release: GitHubReleaseInfo, apkFilePath: String) =
        installDownloadedUpdateImpl(release, apkFilePath)

    fun shareOrSaveUpdateApk(apkFilePath: String) =
        shareOrSaveUpdateApkImpl(apkFilePath)

    fun uninstallForCleanUpdate() =
        uninstallForCleanUpdateImpl()

    fun showMessage(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }

    // --- Delegated team auth, presence & petty cash (see CallCrmViewModelTeamAndAuth.kt) ---
    fun selectNonAdminRole(role: CrmUserRole) =
        selectNonAdminRoleImpl(role)

    fun signInWithAccount(
        email: String,
        password: String,
        onResult: (Result<CrmUserRole>) -> Unit
    ) =
        signInWithAccountImpl(email, password, onResult)

    fun signOutAccount() =
        signOutAccountImpl()

    fun createTeamAccount(
        displayName: String,
        email: String,
        password: String,
        role: CrmUserRole,
        assignedCompanies: List<String>,
        onResult: (Result<com.example.callcrm.model.CrmUserAccount>) -> Unit
    ) =
        createTeamAccountImpl(displayName, email, password, role, assignedCompanies, onResult)

    fun updateTeamAccount(
        account: com.example.callcrm.model.CrmUserAccount,
        onResult: (Result<Unit>) -> Unit
    ) =
        updateTeamAccountImpl(account, onResult)

    fun removeTeamAccount(
        uidOrEmail: String,
        onResult: (Result<Unit>) -> Unit
    ) =
        removeTeamAccountImpl(uidOrEmail, onResult)

    fun clearAllTeamAccounts(
        onResult: (Result<Int>) -> Unit
    ) =
        clearAllTeamAccountsImpl(onResult)

    fun sendAccountPasswordReset(
        email: String,
        onResult: (Result<Unit>) -> Unit
    ) =
        sendAccountPasswordResetImpl(email, onResult)

    fun signInAdmin(
        email: String,
        password: String,
        onResult: (Result<Unit>) -> Unit
    ) =
        signInAdminImpl(email, password, onResult)

    fun changeAdminPassword(
        email: String,
        currentPassword: String,
        newPassword: String,
        onResult: (Result<Unit>) -> Unit
    ) =
        changeAdminPasswordImpl(email, currentPassword, newPassword, onResult)

    fun saveAccessControlConfig(
        config: CrmAccessControlConfig,
        onResult: (Result<Unit>) -> Unit = {}
    ) =
        saveAccessControlConfigImpl(config, onResult)

    fun changeOwnPassword(
        currentPassword: String,
        newPassword: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) =
        changeOwnPasswordImpl(currentPassword, newPassword, onResult)

    fun refreshTeamPresence(onDone: (Result<Int>) -> Unit = {}) =
        refreshTeamPresenceImpl(onDone)

    fun refreshTodayPettyCash(onDone: (Result<Int>) -> Unit = {}) =
        refreshTodayPettyCashImpl(onDone)

    fun addPettyCashEntry(
        type: String,
        amountLkr: Double,
        company: String,
        branch: String,
        description: String,
        onResult: (Result<com.example.callcrm.model.PettyCashEntry>) -> Unit = {}
    ) =
        addPettyCashEntryImpl(type, amountLkr, company, branch, description, onResult)

    fun updatePettyCashEntry(
        entryId: String,
        type: String,
        amountLkr: Double,
        company: String,
        branch: String,
        description: String,
        onResult: (Result<com.example.callcrm.model.PettyCashEntry>) -> Unit = {}
    ) =
        updatePettyCashEntryImpl(entryId, type, amountLkr, company, branch, description, onResult)

    fun deletePettyCashEntry(
        entryId: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) =
        deletePettyCashEntryImpl(entryId, onResult)

    fun deleteRecords(
        recordIds: Set<String>,
        onResult: (Result<Int>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.deleteRecordsByIds(recordIds)
            if (res.isSuccess) {
                val count = res.getOrDefault(0)
                val msg = if (count > 0) {
                    "Deleted $count record(s) from Android & Web CRM"
                } else {
                    "Selected record(s) were already removed from Web CRM"
                }
                _snackbarEvents.tryEmit(msg)
            } else {
                _snackbarEvents.tryEmit(res.exceptionOrNull()?.message ?: "Failed to delete records")
            }
            onResult(res)
        }
    }

    fun deleteRecord(
        record: CrmRecord,
        onResult: (Result<Int>) -> Unit = {}
    ) {
        deleteRecords(setOf(record.id), onResult)
    }

    // --- Delegated photo-closed business & slip viewer (see CallCrmViewModelPhotoClosed.kt) ---
    fun prepareCameraCaptureUri(): Uri =
        prepareCameraCaptureUriImpl()

    fun handleCameraCaptureResult(success: Boolean, fallbackUri: Uri? = null) =
        handleCameraCaptureResultImpl(success, fallbackUri)

    fun onQuickSnapBitmap(bitmap: android.graphics.Bitmap, autoExtract: Boolean = true) =
        onQuickSnapBitmapImpl(bitmap, autoExtract)

    fun onPhotoSelected(uri: Uri, autoExtract: Boolean = true) =
        onPhotoSelectedImpl(uri, autoExtract)

    fun clearSelectedPhoto() =
        clearSelectedPhotoImpl()

    fun extractDetailsFromSelectedPhoto() =
        extractDetailsFromSelectedPhotoImpl()

    fun savePhotoClosedBusiness(
        customerName: String,
        phone: String,
        company: String,
        branch: String,
        itemType: String,
        jewelleryDetails: String,
        weightGrams: Double,
        goldPurity: String,
        pricePerGram: Double,
        totalAmountLkr: Double,
        transactionDate: String,
        notes: String,
        staffMember: String,
        onSaved: (CrmRecord) -> Unit = {}
    ) =
        savePhotoClosedBusinessImpl(customerName, phone, company, branch, itemType, jewelleryDetails, weightGrams, goldPurity, pricePerGram, totalAmountLkr, transactionDate, notes, staffMember, onSaved)

    fun openSlipPhotoViewer(record: CrmRecord) =
        openSlipPhotoViewerImpl(record)

    fun closeSlipPhotoViewer() =
        closeSlipPhotoViewerImpl()

    fun setReminderSlots(slots: List<com.example.callcrm.model.ReminderSlot>) {
        viewModelScope.launch {
            repository.preferences.updateSettings {
                val first = slots.firstOrNull()
                it.copy(
                    reminderSlots = slots,
                    morningReminderHour = first?.hour ?: it.morningReminderHour,
                    morningReminderMinute = first?.minute ?: it.morningReminderMinute
                )
            }
            val updated = repository.preferences.getSettings()
            ReminderScheduler.scheduleAll(app, updated)
            _snackbarEvents.tryEmit("Daily reminder times updated")
        }
    }

    fun toggleReminderIncludeOverdue(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.updateSettings { it.copy(reminderIncludeOverdue = enabled) }
        }
    }

    fun toggleReminderSkipSundays(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.updateSettings { it.copy(reminderSkipSundays = enabled) }
            val updated = repository.preferences.getSettings()
            ReminderScheduler.scheduleAll(app, updated)
        }
    }

    fun saveLeadSources(sources: List<com.example.callcrm.model.LeadSourceItem>) {
        viewModelScope.launch {
            repository.preferences.updateSettings { it.copy(leadSources = sources) }
            _snackbarEvents.tryEmit("Lead sources updated")
        }
    }

    fun setRecordingsFolderUri(uri: String) {
        viewModelScope.launch {
            repository.preferences.updateSettings { it.copy(recordingsFolderUri = uri) }
            _snackbarEvents.tryEmit(
                if (uri.isNotBlank()) "Recordings folder linked" else "Recordings folder cleared"
            )
        }
    }

    fun acceptRecordingNotice() {
        viewModelScope.launch {
            repository.preferences.updateSettings { it.copy(recordingNoticeAccepted = true) }
        }
    }

    fun toggleOverlayPopup(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.updateSettings { it.copy(overlayPopupEnabled = enabled) }
        }
    }

    fun saveTargets(dailyLkr: Double, monthlyLkr: Double) {
        viewModelScope.launch {
            repository.preferences.updateSettings {
                it.copy(
                    dailyTargetLkr = dailyLkr.coerceAtLeast(0.0),
                    monthlyTargetLkr = monthlyLkr.coerceAtLeast(0.0)
                )
            }
            _snackbarEvents.tryEmit("Sales targets updated")
        }
    }

    fun saveUnlabelledCall(capturedCall: CapturedCall) {
        if (capturedCall.phone.isBlank() && capturedCall.customerName.isBlank()) return
        viewModelScope.launch {
            val today = capturedCall.callDate.ifBlank { FormatUtils.todayDate() }
            val existing = CrmRepository.findSameDayDuplicateRecord(
                records = sharedState.value.records,
                phone = capturedCall.phone,
                customerName = capturedCall.customerName,
                callDate = today
            )
            if (existing != null) return@launch
            val nowMs = System.currentTimeMillis()
            val company = FormatUtils.resolveCompanyForSimHint(
                sharedState.value.settings.companies,
                capturedCall.simCompanyHint
            )
            val record = CrmRecord(
                id = FormatUtils.generateRecordId(),
                callDate = today,
                time = capturedCall.time.ifBlank { FormatUtils.currentTimeHm() },
                company = company,
                customerName = FormatUtils.capitalizeWordsStart(capturedCall.customerName),
                phone = capturedCall.phone,
                callType = "Unlabelled",
                status = "Unlabelled",
                callDuration = capturedCall.callDuration.ifBlank { "0s" },
                createdById = authSession.value.effectiveUid(),
                createdByName = authSession.value.effectiveDisplayName,
                source = capturedCall.source.ifBlank { "android" },
                createdAtMs = nowMs,
                customValues = mapOf(
                    com.example.callcrm.util.CustomerMetaKeys.UNLABELLED to "true",
                    com.example.callcrm.util.CustomerMetaKeys.CUSTOMER_KEY to FormatUtils.normalizePhoneKey(capturedCall.phone)
                )
            )
            repository.addRecord(record)
            com.example.callcrm.notifications.NotificationHelper.showUnlabelledCallNotification(
                app,
                capturedCall
            )
            _snackbarEvents.tryEmit("Saved as Unlabelled under 'Needs details'")
        }
    }

    fun applyDuplicateMerge(
        groups: List<com.example.callcrm.util.DuplicateGroup>,
        onDone: (Int) -> Unit = {}
    ) {
        if (groups.isEmpty()) {
            onDone(0)
            return
        }
        viewModelScope.launch {
            var mergedCount = 0
            for (g in groups) {
                val keepCv = g.keepRecord.customValues.toMutableMap()
                if (g.altPhones.isNotEmpty()) {
                    val existingAlts = com.example.callcrm.util.CustomerIntelligence.parseAltPhones(
                        keepCv[com.example.callcrm.util.CustomerMetaKeys.ALT_PHONES]
                    )
                    keepCv[com.example.callcrm.util.CustomerMetaKeys.ALT_PHONES] =
                        com.example.callcrm.util.CustomerIntelligence.formatAltPhones(existingAlts + g.altPhones)
                }
                if (g.combinedNotes.isNotBlank()) {
                    keepCv[com.example.callcrm.util.CustomerMetaKeys.MERGED_NOTES] = g.combinedNotes
                }
                repository.updateRecordFields(
                    recordId = g.keepRecord.id,
                    overlayFields = emptyMap(),
                    customValuesOverlay = keepCv
                )
                for (dup in g.duplicateRecords) {
                    val dupCv = dup.customValues.toMutableMap().apply {
                        put(com.example.callcrm.util.CustomerMetaKeys.MERGED_INTO, g.keepRecord.id)
                    }
                    repository.updateRecordFields(
                        recordId = dup.id,
                        overlayFields = emptyMap(),
                        customValuesOverlay = dupCv
                    )
                    mergedCount++
                }
            }
            _snackbarEvents.tryEmit("Merged $mergedCount duplicate record(s) safely")
            onDone(mergedCount)
        }
    }

    internal fun emitOutcomeSnackbar(outcome: SaveOutcome, customSyncMsg: String = "Saved & synced") {
        val msg = when (outcome) {
            SaveOutcome.SYNCED -> customSyncMsg
            SaveOutcome.QUEUED_OFFLINE -> "Offline - saved locally ONLY (will sync when online)"
            SaveOutcome.QUEUED_ON_ERROR -> "Not in Web CRM yet - sync failed (${syncStatus.value.errorMessage ?: "retrying"})"
        }
        _snackbarEvents.tryEmit(msg)
    }

    private data class CallLogInputs(
        val records: List<CrmRecord>,
        val pendingRecordIds: Set<String>,
        val showAll: Boolean,
        val members: List<MemberNumber>,
        val suggested: Map<String, String>,
        val voips: List<VoipCallLogEntry>,
        val sim1Enabled: Boolean,
        val sim2Enabled: Boolean,
        val sim1Company: String,
        val sim2Company: String
    )
}
