package com.example.callcrm.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.callcrm.model.AppSettingsState
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.BossCallLogPayload
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmSharedState
import com.example.callcrm.model.CrmUserAccount
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.model.CustomerHistoryTag
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.model.PendingMutation
import com.example.callcrm.model.PettyCashEntry
import com.example.callcrm.model.SyncStatusState
import com.example.callcrm.model.SyncStatusType
import com.example.callcrm.model.TeamMemberDailyLog
import com.example.callcrm.model.TeamMemberPresence
import com.example.callcrm.model.TodayTempRecording
import com.example.callcrm.reminders.ReminderScheduler
import com.example.callcrm.util.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

enum class SaveOutcome {
    SYNCED,
    QUEUED_OFFLINE,
    QUEUED_ON_ERROR
}

data class PhotoClosedSaveResult(
    val record: CrmRecord,
    val saveOutcome: SaveOutcome,
    val slipUploadResult: PrivateSlipUploadResult
)

class CrmRepository(private val context: Context) {

    val preferences = AppPreferences(context)
    private val restClient = FirestoreRestClient()
    private val customServerClient = CustomServerClient()
    private val authClient = FirebaseAuthRestClient()
    private val storageClient = FirebaseStorageRestClient()
    private val todayTempAudioClient = TodayTempAudioClient()
    private val teamDailyCallLogClient = TeamDailyCallLogClient()
    private val teamPresenceClient = TeamPresenceClient()
    private val pettyCashClient = PettyCashClient()
    private val syncMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val authSessionFlow = preferences.authSessionFlow

    private val _sharedState = MutableStateFlow(CrmSharedState())
    val sharedState: StateFlow<CrmSharedState> = _sharedState.asStateFlow()

    private val _isCacheHydrated = MutableStateFlow(false)
    val isCacheHydrated: StateFlow<Boolean> = _isCacheHydrated.asStateFlow()

    private val _todayTeamRecordings = MutableStateFlow<List<TodayTempRecording>>(emptyList())
    val todayTeamRecordings: StateFlow<List<TodayTempRecording>> = _todayTeamRecordings.asStateFlow()

    private val _teamDailyLogs = MutableStateFlow<List<TeamMemberDailyLog>>(emptyList())
    val teamDailyLogs: StateFlow<List<TeamMemberDailyLog>> = _teamDailyLogs.asStateFlow()

    private val _teamPresence = MutableStateFlow<List<TeamMemberPresence>>(emptyList())
    val teamPresence: StateFlow<List<TeamMemberPresence>> = _teamPresence.asStateFlow()

    private val _todayPettyCash = MutableStateFlow<List<PettyCashEntry>>(emptyList())
    val todayPettyCash: StateFlow<List<PettyCashEntry>> = _todayPettyCash.asStateFlow()

    private val _syncStatus = MutableStateFlow(SyncStatusState())
    val syncStatus: StateFlow<SyncStatusState> = _syncStatus.asStateFlow()

    private val _isOnline = MutableStateFlow(checkCurrentlyOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    @Volatile
    private var lastUploadedBossCallFingerprint: String = ""
    @Volatile
    private var lastUploadedBossCallAtMillis: Long = 0L
    @Volatile
    private var lastUploadedDailyLogFingerprint: String = ""
    @Volatile
    private var lastUploadedDailyLogAtMillis: Long = 0L
    @Volatile
    private var lastPresenceReportedAtMillis: Long = 0L
    @Volatile
    private var lastPresenceReportedOnline: Boolean? = null
    @Volatile
    private var cachedOwnPresence: TeamMemberPresence? = null
    private val uploadedBossTempRecordings = java.util.concurrent.ConcurrentHashMap<String, CallRecordingUploadResult>()
    private val bossTempRecordingNames = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Long>>()
    private val uploadedTodayTempKeys = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val uploadedTodayTempMeta = java.util.concurrent.ConcurrentHashMap<String, TodayTempRecording>()
    private val todayAudioMutex = Mutex()
    private val dailyLogMutex = Mutex()
    private val presenceMutex = Mutex()
    private val pettyCashMutex = Mutex()

    init {
        scope.launch {
            combine(
                preferences.cachedDocumentJsonFlow,
                preferences.pendingQueueFlow,
                isOnline
            ) { cachedJson, queue, online ->
                Triple(cachedJson, queue, online)
            }.collect { (cachedJson, queue, online) ->
                val baseState = runCatching {
                    FirestoreRestCodec.parseDocumentResponse(cachedJson)
                }.getOrDefault(CrmSharedState())
                val effectiveRecords = applyMutationsInMemory(baseState.records, queue)
                val pendingIds = queue.mapNotNull { mutation ->
                    when (mutation) {
                        is PendingMutation.AddRecord -> mutation.record.id.takeIf { it.isNotBlank() }
                        is PendingMutation.OverlayRecord -> mutation.recordId.takeIf { it.isNotBlank() }
                    }
                }.toSet()
                _sharedState.value = baseState.copy(
                    records = effectiveRecords,
                    pendingRecordIds = pendingIds
                )
                _isCacheHydrated.value = true
                if (cachedJson.isNotBlank()) {
                    reconcileSignedInAccount(baseState.accessControl)
                }

                val current = _syncStatus.value
                val nextType = when {
                    !online -> SyncStatusType.OFFLINE_QUEUED
                    current.type == SyncStatusType.OFFLINE_QUEUED && online -> SyncStatusType.IDLE
                    else -> current.type
                }
                _syncStatus.value = current.copy(
                    type = nextType,
                    pendingQueueCount = queue.size
                )
            }
        }

        registerNetworkCallback()
    }

    private fun registerNetworkCallback() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching {
            cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _isOnline.value = true
                    scope.launch {
                        if (preferences.getPendingQueue().isNotEmpty()) {
                            syncNow()
                        }
                    }
                }

                override fun onLost(network: Network) {
                    _isOnline.value = checkCurrentlyOnline()
                    if (!_isOnline.value) {
                        _syncStatus.value = _syncStatus.value.copy(
                            type = SyncStatusType.OFFLINE_QUEUED
                        )
                    }
                }
            })
        }
    }

    fun checkCurrentlyOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun syncNow(): Boolean = syncMutex.withLock {
        val settings = preferences.getSettings()
        val queue = preferences.getPendingQueue()

        if (!checkCurrentlyOnline()) {
            _isOnline.value = false
            _syncStatus.value = _syncStatus.value.copy(
                type = SyncStatusType.OFFLINE_QUEUED,
                pendingQueueCount = queue.size,
                errorMessage = null
            )
            return@withLock false
        }

        _isOnline.value = true
        _syncStatus.value = _syncStatus.value.copy(
            type = SyncStatusType.SYNCING,
            pendingQueueCount = queue.size,
            errorMessage = null
        )

        return@withLock try {
            val updatedRawJson = if (queue.isNotEmpty()) {
                try {
                    val sentIds = queue.map { it.mutationId }.toSet()
                    val res = withFirestoreAuthRetry { token ->
                        restClient.applyMutationsSafely(
                            projectId = settings.projectId,
                            apiKey = settings.apiKey,
                            mutations = queue,
                            idToken = token,
                            collectionPath = settings.firestoreCollection,
                            stateDocId = settings.firestoreStateDoc,
                            listCollectionPath = settings.firestoreListCollection
                        )
                    }
                    preferences.removeMutationsByIds(sentIds)
                    if (settings.customServerEnabled && settings.customServerUrl.isNotBlank()) {
                        customServerClient.mirrorMutations(
                            endpointUrl = settings.customServerUrl,
                            bearerToken = settings.customServerToken,
                            mutations = queue
                        )
                    }
                    res
                } catch (batchErr: FirestoreRestException) {
                    if (queue.size > 1 && !batchErr.isPreconditionConflict && batchErr.code in 400..499) {
                        var latestRaw: String? = null
                        var firstErr: FirestoreRestException? = null
                        for (single in queue) {
                            try {
                                val res = withFirestoreAuthRetry { token ->
                                    restClient.applyMutationsSafely(
                                        projectId = settings.projectId,
                                        apiKey = settings.apiKey,
                                        mutations = listOf(single),
                                        idToken = token,
                                        collectionPath = settings.firestoreCollection,
                                        stateDocId = settings.firestoreStateDoc,
                                        listCollectionPath = settings.firestoreListCollection
                                    )
                                }
                                preferences.removeMutationsByIds(setOf(single.mutationId))
                                if (settings.customServerEnabled && settings.customServerUrl.isNotBlank()) {
                                    customServerClient.mirrorMutations(
                                        endpointUrl = settings.customServerUrl,
                                        bearerToken = settings.customServerToken,
                                        mutations = listOf(single)
                                    )
                                }
                                latestRaw = res
                            } catch (singleErr: FirestoreRestException) {
                                if (firstErr == null) firstErr = singleErr
                            }
                        }
                        if (latestRaw != null) {
                            preferences.saveCachedDocumentJson(latestRaw)
                        }
                        if (firstErr != null) throw firstErr
                        latestRaw ?: withFirestoreAuthRetry { token ->
                            restClient.fetchSharedStateRaw(
                                projectId = settings.projectId,
                                apiKey = settings.apiKey,
                                idToken = token,
                                collectionPath = settings.firestoreCollection,
                                stateDocId = settings.firestoreStateDoc
                            )
                        }
                    } else {
                        throw batchErr
                    }
                }
            } else {
                withFirestoreAuthRetry { token ->
                    restClient.fetchSharedStateRaw(
                        projectId = settings.projectId,
                        apiKey = settings.apiKey,
                        idToken = token,
                        collectionPath = settings.firestoreCollection,
                        stateDocId = settings.firestoreStateDoc
                    )
                }
            }

            preferences.saveCachedDocumentJson(updatedRawJson)
            val remainingQueue = preferences.getPendingQueue()
            _syncStatus.value = SyncStatusState(
                type = if (remainingQueue.isEmpty()) SyncStatusType.LIVE_SYNCED else SyncStatusType.OFFLINE_QUEUED,
                pendingQueueCount = remainingQueue.size,
                lastSyncedAt = FormatUtils.currentTimeHm(),
                errorMessage = null
            )
            true
        } catch (e: FirestoreRestException) {
            _syncStatus.value = _syncStatus.value.copy(
                type = SyncStatusType.ERROR,
                pendingQueueCount = preferences.getPendingQueue().size,
                errorMessage = e.message
            )
            false
        } catch (e: IOException) {
            _syncStatus.value = _syncStatus.value.copy(
                type = SyncStatusType.OFFLINE_QUEUED,
                pendingQueueCount = preferences.getPendingQueue().size,
                errorMessage = e.message
            )
            false
        } catch (e: Exception) {
            _syncStatus.value = _syncStatus.value.copy(
                type = SyncStatusType.ERROR,
                pendingQueueCount = preferences.getPendingQueue().size,
                errorMessage = e.message ?: "Sync failed"
            )
            false
        }
    }

    suspend fun addRecord(record: CrmRecord): SaveOutcome = withContext(scope.coroutineContext) {
        val stampedRecord = if (record.createdAtMs > 0L) {
            record
        } else {
            record.copy(createdAtMs = System.currentTimeMillis())
        }
        val mutation = PendingMutation.AddRecord(
            mutationId = UUID.randomUUID().toString(),
            createdAtMillis = stampedRecord.createdAtMs,
            record = stampedRecord
        )
        preferences.enqueueMutation(mutation)
        if (!checkCurrentlyOnline()) {
            ReminderScheduler.scheduleImmediateSync(context)
            return@withContext SaveOutcome.QUEUED_OFFLINE
        }
        val ok = syncNow()
        if (ok) {
            SaveOutcome.SYNCED
        } else {
            ReminderScheduler.scheduleImmediateSync(context)
            if (!checkCurrentlyOnline()) SaveOutcome.QUEUED_OFFLINE else SaveOutcome.QUEUED_ON_ERROR
        }
    }

    suspend fun updateRecordFields(
        recordId: String,
        overlayFields: Map<String, Any?>,
        customValuesOverlay: Map<String, String>? = null
    ): SaveOutcome = withContext(scope.coroutineContext) {
        val mutation = PendingMutation.OverlayRecord(
            mutationId = UUID.randomUUID().toString(),
            createdAtMillis = System.currentTimeMillis(),
            recordId = recordId,
            overlayFields = overlayFields,
            customValuesOverlay = customValuesOverlay
        )
        preferences.enqueueMutation(mutation)
        if (!checkCurrentlyOnline()) {
            ReminderScheduler.scheduleImmediateSync(context)
            return@withContext SaveOutcome.QUEUED_OFFLINE
        }
        val ok = syncNow()
        if (ok) {
            SaveOutcome.SYNCED
        } else {
            ReminderScheduler.scheduleImmediateSync(context)
            if (!checkCurrentlyOnline()) SaveOutcome.QUEUED_OFFLINE else SaveOutcome.QUEUED_ON_ERROR
        }
    }

    private suspend fun expirePastAppointmentsIfNeeded(settings: AppSettingsState) {
        val cached = preferences.getCachedDocumentJson()
        if (cached.isBlank()) return
        val parsed = runCatching { FirestoreRestCodec.parseDocumentResponse(cached) }.getOrNull() ?: return
        val today = FormatUtils.todayDate()
        val expiredRecords = parsed.records.filter { isExpiredUncompletedAppointment(it, today) }
        if (expiredRecords.isEmpty()) return

        val mutations = expiredRecords.map { rec ->
            PendingMutation.OverlayRecord(
                mutationId = UUID.randomUUID().toString(),
                createdAtMillis = System.currentTimeMillis(),
                recordId = rec.id,
                overlayFields = mapOf(
                    "status" to "Appointment Cancelled",
                    "cancelled" to true,
                    "cancelReason" to "Expired (scheduled date passed)",
                    "followUpDone" to true
                )
            )
        }
        runCatching {
            val updatedRaw = withFirestoreAuthRetry { token ->
                restClient.applyMutationsSafely(
                    projectId = settings.projectId,
                    apiKey = settings.apiKey,
                    mutations = mutations,
                    idToken = token,
                    collectionPath = settings.firestoreCollection,
                    stateDocId = settings.firestoreStateDoc,
                    listCollectionPath = settings.firestoreListCollection
                )
            }
            preferences.saveCachedDocumentJson(updatedRaw)
        }
    }

    suspend fun updateSettings(transform: (AppSettingsState) -> AppSettingsState) {
        preferences.updateSettings(transform)
    }

    suspend fun updateDataDestinationConfig(
        projectId: String,
        apiKey: String,
        firestoreCollection: String,
        firestoreStateDoc: String,
        firestoreListCollection: String,
        customServerEnabled: Boolean,
        customServerUrl: String,
        customServerToken: String
    ): Result<Unit> = withContext(scope.coroutineContext) {
        val session = authSessionFlow.first()
        if (!session.isSuperAdmin) {
            return@withContext Result.failure(
                SecurityException("Only Super Admin can change data destination or server settings.")
            )
        }
        val validProject = DataDestinationValidator.validateProjectId(projectId)
            .getOrElse { return@withContext Result.failure(it) }
        val validCollection = DataDestinationValidator.validateFirestoreSegment(firestoreCollection, "Collection Path")
            .getOrElse { return@withContext Result.failure(it) }
        val validStateDoc = DataDestinationValidator.validateFirestoreSegment(firestoreStateDoc, "State Document")
            .getOrElse { return@withContext Result.failure(it) }
        val validListCollection = DataDestinationValidator.validateFirestoreSegment(firestoreListCollection, "Records List Path")
            .getOrElse { return@withContext Result.failure(it) }
        val cleanUrl = customServerUrl.trim()
        val validatedUrl = if (customServerEnabled || cleanUrl.isNotEmpty()) {
            DataDestinationValidator.validateHttpsEndpointUrl(cleanUrl)
                .getOrElse { return@withContext Result.failure(it) }
        } else {
            ""
        }
        val cleanApiKey = apiKey.trim().ifBlank { AppSettingsState.DEFAULT_API_KEY }
        val cleanToken = customServerToken.trim()
        preferences.updateSettings { current ->
            current.copy(
                projectId = validProject,
                apiKey = cleanApiKey,
                firestoreCollection = validCollection,
                firestoreStateDoc = validStateDoc,
                firestoreListCollection = validListCollection,
                customServerEnabled = customServerEnabled,
                customServerUrl = validatedUrl,
                customServerToken = cleanToken
            )
        }
        Result.success(Unit)
    }

    suspend fun testCustomServerConnection(
        endpointUrl: String,
        bearerToken: String
    ): Result<String> = withContext(scope.coroutineContext) {
        val session = authSessionFlow.first()
        if (!session.isSuperAdmin) {
            return@withContext Result.failure(
                SecurityException("Only Super Admin can test or change server settings.")
            )
        }
        customServerClient.testConnection(endpointUrl, bearerToken)
    }

    suspend fun selectNonAdminRole(role: CrmUserRole): Result<Unit> = withContext(scope.coroutineContext) {
        if (role.isAdminOrAbove) {
            return@withContext Result.failure(IllegalArgumentException("${role.displayName} requires password login."))
        }
        val currentSession = authSessionFlow.first()
        val hasTeamAccounts = sharedState.value.accessControl.accounts.isNotEmpty()
        if (hasTeamAccounts && !currentSession.isAdmin) {
            return@withContext Result.failure(
                SecurityException("Role switching is locked. Sign in with your email and password account.")
            )
        }
        // Admin may preview non-Admin views only before switching; clearing adminVerified keeps privilege separation.
        if (hasTeamAccounts && currentSession.isAdmin) {
            return@withContext Result.failure(
                SecurityException("Use Sign Out to switch from Admin to a team account.")
            )
        }
        preferences.updateAuthSession {
            it.copy(
                activeRole = role,
                adminVerified = false
            )
        }
        Result.success(Unit)
    }

    suspend fun signInWithAccount(email: String, password: String): Result<CrmUserRole> =
        withContext(scope.coroutineContext) {
            val cleanEmail = email.trim().lowercase()
            if (cleanEmail.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Please enter your email address."))
            }
            if (password.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Please enter your password."))
            }

            val settings = preferences.getSettings()
            val access = sharedState.value.accessControl
            val configuredAdminEmail = access.adminEmail.trim().lowercase()
                .ifBlank { CrmAccessControlConfig.DEFAULT_ADMIN_EMAIL.lowercase() }
            val isAdminEmail = cleanEmail == configuredAdminEmail

            if (isAdminEmail && !access.adminPasswordChanged) {
                if (FirebaseAuthRestClient.matchesInitialSetupPassword(password)) {
                    preferences.updateAuthSession {
                        it.copy(
                            activeRole = CrmUserRole.SUPER_ADMIN,
                            adminVerified = true,
                            adminEmail = cleanEmail,
                            isAccountSignedIn = true,
                            accountEmail = cleanEmail,
                            accountDisplayName = "Super Admin"
                        )
                    }
                    return@withContext Result.success(CrmUserRole.SUPER_ADMIN)
                }
                val authAttempt = authClient.signInWithPassword(settings.apiKey, cleanEmail, password)
                if (authAttempt.isSuccess) {
                    val tokens = authAttempt.getOrThrow()
                    preferences.updateAuthSession {
                        it.copy(
                            activeRole = CrmUserRole.SUPER_ADMIN,
                            adminVerified = true,
                            adminEmail = tokens.email,
                            adminIdToken = tokens.idToken,
                            adminRefreshToken = tokens.refreshToken,
                            adminLocalId = tokens.localId,
                            isAccountSignedIn = true,
                            accountUid = tokens.localId,
                            accountEmail = tokens.email,
                            accountDisplayName = "Super Admin",
                            accountIdToken = tokens.idToken,
                            accountRefreshToken = tokens.refreshToken
                        )
                    }
                    return@withContext Result.success(CrmUserRole.SUPER_ADMIN)
                }
                return@withContext Result.failure(
                    IllegalArgumentException("Incorrect initial Super Admin password. Enter 123 to unlock initial setup.")
                )
            }

            val authRes = authClient.signInWithPassword(settings.apiKey, cleanEmail, password)
            val tokens = authRes.getOrElse { return@withContext Result.failure(it) }
            val resolvedEmail = tokens.email.trim().lowercase().ifBlank { cleanEmail }

            var latestAccess = access
            var latestAdminEmail = configuredAdminEmail
            var matchedAccount = if (resolvedEmail == latestAdminEmail) {
                null
            } else {
                latestAccess.findAccountByEmail(resolvedEmail)
                    ?: latestAccess.accounts.firstOrNull { tokens.localId.isNotBlank() && it.uid == tokens.localId }
            }

            // If local cache missed this Firebase-verified email (fresh install / stale cache), fetch latest accessControl once.
            var refreshErrorMsg: String? = null
            if (resolvedEmail != latestAdminEmail && matchedAccount == null) {
                if (!checkCurrentlyOnline()) {
                    refreshErrorMsg = "Internet connection required on first sign-in to verify your account."
                } else {
                    val fetchRes = runCatching {
                        val freshRaw = restClient.fetchSharedStateRaw(
                            projectId = settings.projectId,
                            apiKey = settings.apiKey,
                            idToken = tokens.idToken,
                            collectionPath = settings.firestoreCollection,
                            stateDocId = settings.firestoreStateDoc
                        )
                        if (freshRaw.isNotBlank()) {
                            preferences.saveCachedDocumentJson(freshRaw)
                            val freshDoc = FirestoreRestCodec.parseDocumentResponse(freshRaw)
                            latestAccess = freshDoc.accessControl
                            latestAdminEmail = latestAccess.adminEmail.trim().lowercase()
                                .ifBlank { CrmAccessControlConfig.DEFAULT_ADMIN_EMAIL.lowercase() }
                            matchedAccount = latestAccess.findAccountByEmail(resolvedEmail)
                                ?: latestAccess.accounts.firstOrNull { tokens.localId.isNotBlank() && it.uid == tokens.localId }
                        }
                    }
                    if (fetchRes.isFailure) {
                        refreshErrorMsg = fetchRes.exceptionOrNull()?.message
                            ?: "Could not load CRM account list from Firebase."
                    }
                }
            }

            if (resolvedEmail == latestAdminEmail) {
                preferences.updateAuthSession {
                    it.copy(
                        activeRole = CrmUserRole.SUPER_ADMIN,
                        adminVerified = true,
                        adminEmail = resolvedEmail,
                        adminIdToken = tokens.idToken,
                        adminRefreshToken = tokens.refreshToken,
                        adminLocalId = tokens.localId,
                        isAccountSignedIn = true,
                        accountUid = tokens.localId,
                        accountEmail = resolvedEmail,
                        accountDisplayName = "Super Admin",
                        accountIdToken = tokens.idToken,
                        accountRefreshToken = tokens.refreshToken
                    )
                }
                return@withContext Result.success(CrmUserRole.SUPER_ADMIN)
            }

            if (matchedAccount == null) {
                if (!refreshErrorMsg.isNullOrBlank()) {
                    return@withContext Result.failure(
                        IOException("Signed in to Firebase, but could not verify account list: $refreshErrorMsg")
                    )
                }
                return@withContext Result.failure(
                    SecurityException("This account is not registered in Ran Lanka CRM. Ask Super Admin or Admin to add your email ($resolvedEmail).")
                )
            }
            if (!matchedAccount.active) {
                return@withContext Result.failure(
                    SecurityException("This account has been disabled by Admin. Please contact Admin.")
                )
            }

            // Reserve SUPER_ADMIN strictly for the primary configured owner email.
            val assignedRole = if (matchedAccount.role == CrmUserRole.SUPER_ADMIN) {
                CrmUserRole.ADMIN
            } else {
                matchedAccount.role
            }
            val isRoleAdmin = assignedRole.isAdminOrAbove
            preferences.updateAuthSession {
                it.copy(
                    activeRole = assignedRole,
                    adminVerified = isRoleAdmin,
                    adminEmail = if (isRoleAdmin) resolvedEmail else it.adminEmail,
                    adminIdToken = if (isRoleAdmin) tokens.idToken else "",
                    adminRefreshToken = if (isRoleAdmin) tokens.refreshToken else "",
                    adminLocalId = if (isRoleAdmin) tokens.localId else "",
                    isAccountSignedIn = true,
                    accountUid = tokens.localId.ifBlank { matchedAccount.uid },
                    accountEmail = resolvedEmail,
                    accountDisplayName = matchedAccount.displayName.ifBlank { resolvedEmail.substringBefore('@') },
                    accountIdToken = tokens.idToken,
                    accountRefreshToken = tokens.refreshToken
                )
            }
            Result.success(assignedRole)
        }

    suspend fun signOutAccount() = withContext(scope.coroutineContext) {
        runCatching { reportPresence(isOnline = false, force = true) }
        _teamPresence.value = emptyList()
        _teamDailyLogs.value = emptyList()
        _todayTeamRecordings.value = emptyList()
        _todayPettyCash.value = emptyList()
        cachedOwnPresence = null
        lastPresenceReportedOnline = null
        lastPresenceReportedAtMillis = 0L
        preferences.updateAuthSession {
            it.copy(
                activeRole = CrmUserRole.STAFF,
                adminVerified = false,
                adminIdToken = "",
                adminRefreshToken = "",
                adminLocalId = "",
                isAccountSignedIn = false,
                accountUid = "",
                accountEmail = "",
                accountDisplayName = "",
                accountIdToken = "",
                accountRefreshToken = ""
            )
        }
    }

    /** Changes the currently signed-in user's own Firebase Auth password (works for ALL roles). */
    suspend fun changeOwnPassword(
        currentPassword: String,
        newPassword: String
    ): Result<Unit> = withContext(scope.coroutineContext) {
        val session = authSessionFlow.first()
        if (!session.isSignedIn) {
            return@withContext Result.failure(SecurityException("Please sign in first."))
        }
        val cleanEmail = session.displayEmail.trim()
        if (cleanEmail.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("No email address associated with this account."))
        }
        if (currentPassword.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Please enter your current password."))
        }
        if (newPassword.length < 6) {
            return@withContext Result.failure(IllegalArgumentException("New password must be at least 6 characters."))
        }
        if (!checkCurrentlyOnline()) {
            return@withContext Result.failure(IOException("Internet connection required to change password."))
        }
        val apiKey = preferences.getSettings().apiKey
        val signInRes = authClient.signInWithPassword(apiKey, cleanEmail, currentPassword)
        if (signInRes.isFailure) {
            return@withContext Result.failure(IllegalArgumentException("Current password is incorrect."))
        }
        val freshTokens = signInRes.getOrThrow()
        val updateRes = authClient.updatePassword(apiKey, freshTokens.idToken, newPassword)
        val updatedTokens = updateRes.getOrElse { return@withContext Result.failure(it) }
        preferences.updateAuthSession { cur ->
            cur.copy(
                accountIdToken = updatedTokens.idToken,
                accountRefreshToken = updatedTokens.refreshToken.ifBlank { cur.accountRefreshToken },
                adminIdToken = if (cur.isAdmin) updatedTokens.idToken else cur.adminIdToken,
                adminRefreshToken = if (cur.isAdmin) updatedTokens.refreshToken.ifBlank { cur.adminRefreshToken } else cur.adminRefreshToken
            )
        }
        Result.success(Unit)
    }

    suspend fun createTeamAccount(
        displayName: String,
        email: String,
        password: String,
        role: CrmUserRole,
        assignedCompanies: List<String>
    ): Result<CrmUserAccount> = withContext(scope.coroutineContext) {
        val currentSession = authSessionFlow.first()
        if (!currentSession.isAdmin) {
            return@withContext Result.failure(SecurityException("Only Admin can create team accounts."))
        }
        val cleanName = FormatUtils.capitalizeWordsStart(displayName.trim())
        val cleanEmail = email.trim().lowercase()
        val access = sharedState.value.accessControl
        val adminEmail = access.adminEmail.trim().lowercase()

        if (cleanName.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Please enter the person's name."))
        }
        if (cleanEmail.isBlank() || !cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            return@withContext Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        if (password.length < 6) {
            return@withContext Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        }
        if (role == CrmUserRole.SUPER_ADMIN) {
            return@withContext Result.failure(IllegalArgumentException("Super Admin is reserved for the primary owner account."))
        }
        if (!currentSession.isSuperAdmin && role != CrmUserRole.STAFF) {
            return@withContext Result.failure(SecurityException("Admins can only add Staff accounts. Contact Super Admin for Boss, Manager, or Admin accounts."))
        }
        if (cleanEmail == adminEmail) {
            return@withContext Result.failure(IllegalArgumentException("That email is already assigned to Super Admin."))
        }
        if (access.findAccountByEmail(cleanEmail) != null) {
            return@withContext Result.failure(IllegalArgumentException("An account for $cleanEmail already exists."))
        }
        if (!checkCurrentlyOnline()) {
            return@withContext Result.failure(IOException("Internet connection required to create a Firebase account."))
        }

        val settings = preferences.getSettings()
        // Never overwrite Admin's stored DataStore session tokens when creating another user!
        val signUpRes = authClient.signUpWithPassword(settings.apiKey, cleanEmail, password)
        val createdUid = if (signUpRes.isSuccess) {
            signUpRes.getOrThrow().localId
        } else {
            val errMsg = signUpRes.exceptionOrNull()?.message.orEmpty()
            if (errMsg.contains("already exists", ignoreCase = true)) {
                // Allow re-linking an existing Firebase Auth user only if password verifies.
                val verifyExisting = authClient.signInWithPassword(settings.apiKey, cleanEmail, password)
                if (verifyExisting.isSuccess) {
                    verifyExisting.getOrThrow().localId
                } else {
                    return@withContext Result.failure(
                        IllegalArgumentException("Email already exists in Firebase Auth. Use a new email or enter that user's existing password to link it.")
                    )
                }
            } else {
                return@withContext Result.failure(signUpRes.exceptionOrNull() ?: IllegalStateException("Failed to create account."))
            }
        }

        val allowedLower = access.companies.map { it.lowercase() }.toSet()
        val cleanAssigned = FormatUtils.normalizeRanLankaCompanyList(assignedCompanies, fallbackToDefaults = false)
            .filter { it.lowercase() in allowedLower }

        val newAccount = CrmUserAccount(
            uid = createdUid,
            email = cleanEmail,
            displayName = cleanName,
            role = role,
            assignedCompanies = cleanAssigned,
            active = true,
            createdAt = FormatUtils.todayDate()
        )
        val saveRes = saveAccessControlConfig(
            access.copy(
                accounts = access.accounts + newAccount,
                configured = true
            )
        )
        if (saveRes.isFailure) {
            return@withContext Result.failure(saveRes.exceptionOrNull() ?: IOException("Failed to save account to Firestore."))
        }
        Result.success(newAccount)
    }

    suspend fun updateTeamAccount(updated: CrmUserAccount): Result<Unit> = withContext(scope.coroutineContext) {
        val currentSession = authSessionFlow.first()
        if (!currentSession.isAdmin) {
            return@withContext Result.failure(SecurityException("Only Admin can edit team accounts."))
        }
        val access = sharedState.value.accessControl
        val idx = access.accounts.indexOfFirst {
            (updated.uid.isNotBlank() && it.uid == updated.uid) ||
                it.email.equals(updated.email, ignoreCase = true)
        }
        if (idx == -1) {
            return@withContext Result.failure(IllegalArgumentException("Account not found."))
        }
        val existing = access.accounts[idx]
        if (updated.role == CrmUserRole.SUPER_ADMIN || existing.role == CrmUserRole.SUPER_ADMIN) {
            return@withContext Result.failure(SecurityException("Super Admin role cannot be assigned or modified here."))
        }
        if (!currentSession.isSuperAdmin && (existing.role != CrmUserRole.STAFF || updated.role != CrmUserRole.STAFF)) {
            return@withContext Result.failure(SecurityException("Only Super Admin can edit Boss, Manager, or Admin accounts."))
        }
        val allowedLower = access.companies.map { it.lowercase() }.toSet()
        val cleanViewableTargets = if (currentSession.isSuperAdmin) {
            updated.viewableCallLogEmails
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() && !it.equals(existing.email, ignoreCase = true) }
                .distinct()
        } else {
            // Only Super Admin may grant or alter raw call log & recording sharing permissions
            existing.viewableCallLogEmails
        }
        val cleanCanViewAllSummary = if (currentSession.isSuperAdmin) {
            updated.canViewAllSummary
        } else {
            // Only Super Admin may grant or revoke full All Summary / performance permissions
            existing.canViewAllSummary
        }
        val sanitized = updated.copy(
            email = updated.email.trim().lowercase(),
            displayName = FormatUtils.capitalizeWordsStart(updated.displayName.trim()),
            assignedCompanies = FormatUtils.normalizeRanLankaCompanyList(updated.assignedCompanies, fallbackToDefaults = false)
                .filter { it.lowercase() in allowedLower },
            viewableCallLogEmails = cleanViewableTargets,
            canViewAllSummary = cleanCanViewAllSummary
        )
        val nextAccounts = access.accounts.toMutableList().apply { set(idx, sanitized) }
        saveAccessControlConfig(access.copy(accounts = nextAccounts, configured = true))
    }

    suspend fun removeTeamAccount(uidOrEmail: String): Result<Unit> = withContext(scope.coroutineContext) {
        val currentSession = authSessionFlow.first()
        if (!currentSession.isAdmin) {
            return@withContext Result.failure(SecurityException("Only Admin can remove team accounts."))
        }
        val access = sharedState.value.accessControl
        val target = uidOrEmail.trim()
        val existing = access.accounts.firstOrNull { acc ->
            (acc.uid.isNotBlank() && acc.uid == target) || acc.email.equals(target, ignoreCase = true)
        } ?: return@withContext Result.failure(IllegalArgumentException("Account not found."))
        if (existing.role == CrmUserRole.SUPER_ADMIN) {
            return@withContext Result.failure(SecurityException("Super Admin account cannot be removed."))
        }
        if (!currentSession.isSuperAdmin && existing.role != CrmUserRole.STAFF) {
            return@withContext Result.failure(SecurityException("Only Super Admin can remove Boss, Manager, or Admin accounts."))
        }
        val removedEmail = existing.email.trim().lowercase()
        val nextAccounts = access.accounts
            .filterNot { acc ->
                (acc.uid.isNotBlank() && acc.uid == target) || acc.email.equals(target, ignoreCase = true)
            }
            .map { acc ->
                if (acc.viewableCallLogEmails.any { it.equals(removedEmail, ignoreCase = true) }) {
                    acc.copy(viewableCallLogEmails = acc.viewableCallLogEmails.filterNot { it.equals(removedEmail, ignoreCase = true) })
                } else {
                    acc
                }
            }
        saveAccessControlConfig(access.copy(accounts = nextAccounts, configured = true))
    }

    suspend fun clearAllTeamAccounts(): Result<Int> = withContext(scope.coroutineContext) {
        val currentSession = authSessionFlow.first()
        if (!currentSession.isSuperAdmin) {
            return@withContext Result.failure(
                SecurityException("Only Super Admin can clear all team accounts.")
            )
        }
        val access = sharedState.value.accessControl
        val removedCount = access.accounts.size
        val saveRes = saveAccessControlConfig(
            access.copy(accounts = emptyList(), configured = true)
        )
        if (saveRes.isFailure) {
            return@withContext Result.failure(
                saveRes.exceptionOrNull() ?: IOException("Could not clear accounts from Firestore.")
            )
        }
        SuperAdminCredentialVault.clearAll(context)
        Result.success(removedCount)
    }

    suspend fun sendAccountPasswordReset(email: String): Result<Unit> = withContext(scope.coroutineContext) {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Email is required."))
        }
        if (!checkCurrentlyOnline()) {
            return@withContext Result.failure(IOException("Internet connection required to send reset email."))
        }
        val apiKey = preferences.getSettings().apiKey
        authClient.sendPasswordResetEmail(apiKey, cleanEmail)
    }

    private suspend fun reconcileSignedInAccount(accessControl: CrmAccessControlConfig) {
        val session = authSessionFlow.first()
        if (!session.isAccountSignedIn) return
        if (shouldAutoUpgradePrimaryAdmin(session, accessControl)) {
            if (!session.isSuperAdmin) {
                preferences.updateAuthSession { cur ->
                    cur.copy(
                        activeRole = CrmUserRole.SUPER_ADMIN,
                        adminVerified = true,
                        accountDisplayName = if (cur.accountDisplayName.isBlank() || cur.accountDisplayName == "Admin") {
                            "Super Admin"
                        } else {
                            cur.accountDisplayName
                        }
                    )
                }
            }
            return
        }
        if (session.isSuperAdmin) return

        val matched = accessControl.findAccountByEmail(session.accountEmail)
            ?: accessControl.accounts.firstOrNull { session.accountUid.isNotBlank() && it.uid == session.accountUid }

        if (matched == null || !matched.active) {
            // Super Admin / Admin disabled or deleted this account — sign out cleanly on this phone.
            signOutAccount()
            return
        }
        val safeRole = if (matched.role == CrmUserRole.SUPER_ADMIN) CrmUserRole.ADMIN else matched.role
        if (safeRole != session.activeRole ||
            (matched.displayName.isNotBlank() && matched.displayName != session.accountDisplayName)
        ) {
            preferences.updateAuthSession { cur ->
                cur.copy(
                    activeRole = safeRole,
                    adminVerified = safeRole.isAdminOrAbove,
                    accountDisplayName = matched.displayName.ifBlank { cur.accountDisplayName }
                )
            }
        }
    }

    suspend fun signInAdmin(email: String, password: String): Result<Unit> = withContext(scope.coroutineContext) {
        val cleanEmail = email.trim().ifBlank { sharedState.value.accessControl.adminEmail }
        val res = signInWithAccount(cleanEmail, password)
        val role = res.getOrElse { return@withContext Result.failure(it) }
        if (!role.isAdminOrAbove) {
            return@withContext Result.failure(
                SecurityException("This account has the ${role.displayName} role. Admin access requires an Admin or Super Admin account.")
            )
        }
        Result.success(Unit)
    }

    suspend fun changeAdminPassword(
        adminEmailInput: String,
        currentPassword: String,
        newPassword: String
    ): Result<Unit> = withContext(scope.coroutineContext) {
        val session = authSessionFlow.first()
        if (!session.isSuperAdmin) {
            return@withContext Result.failure(
                SecurityException("Only Super Admin can change the primary owner password.")
            )
        }
        val cleanEmail = adminEmailInput.trim().ifBlank { sharedState.value.accessControl.adminEmail }
        val settings = preferences.getSettings()
        val currentAccess = sharedState.value.accessControl

        if (newPassword.length < 6) {
            return@withContext Result.failure(
                IllegalArgumentException("New password must be at least 6 characters for Firebase Authentication.")
            )
        }

        val updatedTokensResult: Result<FirebaseAuthTokens> = if (!currentAccess.adminPasswordChanged) {
            if (FirebaseAuthRestClient.matchesInitialSetupPassword(currentPassword)) {
                val signUpRes = authClient.signUpWithPassword(settings.apiKey, cleanEmail, newPassword)
                if (signUpRes.isSuccess) {
                    signUpRes
                } else {
                    val errText = signUpRes.exceptionOrNull()?.message.orEmpty()
                    if (errText.contains("already exists", ignoreCase = true)) {
                        // Try signing in with existing session token if any, otherwise prompt user
                        val signInTry = authClient.signInWithPassword(settings.apiKey, cleanEmail, currentPassword)
                        if (signInTry.isSuccess) {
                            authClient.updatePassword(settings.apiKey, signInTry.getOrThrow().idToken, newPassword)
                        } else {
                            signUpRes
                        }
                    } else {
                        signUpRes
                    }
                }
            } else {
                // Verify against Firebase Auth in case Admin already exists remotely
                val signInRes = authClient.signInWithPassword(settings.apiKey, cleanEmail, currentPassword)
                if (signInRes.isSuccess) {
                    authClient.updatePassword(settings.apiKey, signInRes.getOrThrow().idToken, newPassword)
                } else {
                    Result.failure(IllegalArgumentException("Current password is incorrect."))
                }
            }
        } else {
            val signInRes = authClient.signInWithPassword(settings.apiKey, cleanEmail, currentPassword)
            if (signInRes.isFailure) {
                return@withContext Result.failure(
                    signInRes.exceptionOrNull() ?: IllegalArgumentException("Current password is incorrect.")
                )
            }
            authClient.updatePassword(settings.apiKey, signInRes.getOrThrow().idToken, newPassword)
        }

        val tokens = updatedTokensResult.getOrElse { return@withContext Result.failure(it) }

        val updatedConfig = currentAccess.copy(
            adminEmail = tokens.email.ifBlank { cleanEmail },
            adminPasswordChanged = true,
            configured = true
        )
        saveAccessControlConfig(updatedConfig)

        preferences.updateAuthSession {
            it.copy(
                activeRole = CrmUserRole.SUPER_ADMIN,
                adminVerified = true,
                adminEmail = updatedConfig.adminEmail,
                adminIdToken = tokens.idToken,
                adminRefreshToken = tokens.refreshToken,
                adminLocalId = tokens.localId
            )
        }
        Result.success(Unit)
    }

    private suspend fun <T> withFirestoreAuthRetry(
        block: suspend (idToken: String) -> T
    ): T {
        val initialToken = getValidIdTokenForCurrentSession(forceRefresh = false)
        return try {
            block(initialToken)
        } catch (e: FirestoreRestException) {
            if ((e.code == 401 || e.code == 403) && initialToken.isNotBlank()) {
                val refreshed = getValidIdTokenForCurrentSession(forceRefresh = true)
                if (refreshed.isNotBlank() && refreshed != initialToken) {
                    return block(refreshed)
                }
            }
            throw e
        }
    }

    suspend fun getValidIdTokenForCurrentSession(forceRefresh: Boolean = false): String =
        withContext(scope.coroutineContext) {
            val session = authSessionFlow.first()
            val cached = session.adminIdToken.ifBlank { session.accountIdToken }
            if (!forceRefresh && cached.isNotBlank()) {
                return@withContext cached
            }
            val apiKey = preferences.getSettings().apiKey
            if (session.adminRefreshToken.isNotBlank()) {
                val refreshed = authClient.refreshIdToken(apiKey, session.adminRefreshToken)
                if (refreshed.isSuccess) {
                    val t = refreshed.getOrThrow()
                    if (t.idToken.isNotBlank()) {
                        preferences.updateAuthSession { cur ->
                            cur.copy(
                                adminIdToken = t.idToken,
                                adminRefreshToken = t.refreshToken.ifBlank { cur.adminRefreshToken },
                                adminLocalId = t.localId.ifBlank { cur.adminLocalId },
                                accountIdToken = if (cur.isAdmin) t.idToken else cur.accountIdToken,
                                accountRefreshToken = if (cur.isAdmin) t.refreshToken.ifBlank { cur.accountRefreshToken } else cur.accountRefreshToken
                            )
                        }
                        return@withContext t.idToken
                    }
                }
            }
            if (session.accountRefreshToken.isNotBlank()) {
                val refreshed = authClient.refreshIdToken(apiKey, session.accountRefreshToken)
                if (refreshed.isSuccess) {
                    val t = refreshed.getOrThrow()
                    if (t.idToken.isNotBlank()) {
                        preferences.updateAuthSession { cur ->
                            cur.copy(
                                accountIdToken = t.idToken,
                                accountRefreshToken = t.refreshToken.ifBlank { cur.accountRefreshToken },
                                accountUid = t.localId.ifBlank { cur.accountUid }
                            )
                        }
                        return@withContext t.idToken
                    }
                }
            }
            cached
        }

    suspend fun savePhotoClosedBusiness(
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
        jpegBytes: ByteArray?,
        photoSha256: String
    ): Result<PhotoClosedSaveResult> = withContext(scope.coroutineContext) {
        val session = authSessionFlow.first()
        val deviceUid = preferences.ensureDeviceUid()
        val effectiveSession = session.copy(deviceUid = deviceUid)
        val activeRole = effectiveSession.effectiveRole
        val accessConfig = sharedState.value.accessControl

        val allowedCompanies = accessConfig.companiesForSession(effectiveSession)
        val isAuthorizedCompany = activeRole.isAdminOrAbove || allowedCompanies.any { allowed ->
            FormatUtils.matchesCompanyEntry(
                company = company,
                branch = branch,
                companyFilter = allowed
            )
        }
        if (!isAuthorizedCompany) {
            return@withContext Result.failure(
                SecurityException("Unauthorized company selection for ${activeRole.displayName}.")
            )
        }

        val cleanDate = FormatUtils.normalizeIsoDate(transactionDate).ifBlank { FormatUtils.todayDate() }
        val cleanName = FormatUtils.capitalizeWordsStart(customerName.trim())
        val cleanPhone = phone.trim()
        val cleanCompany = company.trim()
        val cleanBranch = FormatUtils.normalizeShowroom(branch).ifBlank { branch.trim() }
        val cleanItemType = itemType.trim().ifBlank { "Gold Jewellery" }
        val cleanDetails = FormatUtils.capitalizeFirst(jewelleryDetails.trim())
        val cleanPurity = goldPurity.trim().uppercase()
        val cleanStaff = FormatUtils.capitalizeWordsStart(staffMember.trim())
        val cleanNotes = FormatUtils.capitalizeFirst(notes.trim())

        val duplicate = findDuplicateClosedBusiness(
            records = sharedState.value.records,
            phone = cleanPhone,
            customerName = cleanName,
            transactionDate = cleanDate,
            totalAmountLkr = totalAmountLkr,
            slipSha256 = photoSha256
        )
        if (duplicate != null) {
            return@withContext Result.failure(
                IllegalStateException(
                    "Duplicate closed transaction blocked: ${duplicate.customerName.ifBlank { duplicate.phone }} (${FormatUtils.formatLkr(duplicate.dealValue)} on $cleanDate)."
                )
            )
        }

        val recordId = FormatUtils.generateRecordId()
        val createdByUid = effectiveSession.effectiveUid()
        val createdByRole = activeRole.displayName
        val createdByName = cleanStaff.ifBlank {
            effectiveSession.effectiveDisplayName
        }

        val idToken = getValidIdTokenForCurrentSession()
        val slipUploadResult = if (jpegBytes != null && jpegBytes.isNotEmpty()) {
            storageClient.saveAndUploadPrivateSlip(
                context = context,
                recordId = recordId,
                company = cleanCompany,
                jpegBytes = jpegBytes,
                idToken = idToken
            )
        } else {
            PrivateSlipUploadResult(
                uploadedToFirebaseStorage = false,
                storageBucket = FirebaseStorageRestClient.DEFAULT_STORAGE_BUCKET,
                storagePath = "",
                localCacheFileName = "",
                warningMessage = "No image attached"
            )
        }

        val noteSummary = buildString {
            if (cleanDetails.isNotBlank()) append(cleanDetails)
            if (cleanPurity.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append(cleanPurity)
            }
            if (cleanNotes.isNotBlank()) {
                if (isNotEmpty()) append(" — ")
                append(cleanNotes)
            }
        }

        val customValues = linkedMapOf<String, String>().apply {
            put("entryMethod", "photo_ai_confirmed")
            put("createdByUid", createdByUid)
            put("createdByName", createdByName)
            put("createdByRole", createdByRole)
            put("transactionDate", cleanDate)
            put("outcomeDate", cleanDate)
            put("followUpOutcome", "Closed Business")
            put("itemType", cleanItemType)
            if (cleanDetails.isNotBlank()) put("jewelleryDetails", cleanDetails)
            if (cleanPurity.isNotBlank()) put("goldPurity", cleanPurity)
            if (cleanStaff.isNotBlank()) put("staffMember", cleanStaff)
            if (cleanNotes.isNotBlank()) put("photoNotes", cleanNotes)
            if (slipUploadResult.storagePath.isNotBlank()) {
                put("photoStorageBucket", slipUploadResult.storageBucket)
                put("photoStoragePath", slipUploadResult.storagePath)
                put("photoUploadedRemote", slipUploadResult.uploadedToFirebaseStorage.toString())
            }
            if (photoSha256.isNotBlank()) {
                put("photoSha256", photoSha256)
            }
        }

        val extraRawJson = FirestoreRestCodec.encodeExtraRecordFieldsJson(
            mapOf(
                "createdByUid" to createdByUid,
                "createdByRole" to createdByRole,
                "transactionDate" to cleanDate,
                "itemType" to cleanItemType,
                "jewelleryDetails" to cleanDetails,
                "goldPurity" to cleanPurity,
                "staffMember" to cleanStaff,
                "photoStorageBucket" to if (slipUploadResult.storagePath.isNotBlank()) slipUploadResult.storageBucket else "",
                "photoStoragePath" to slipUploadResult.storagePath,
                "photoSha256" to photoSha256
            )
        )

        val showroomValue = if (cleanBranch.equals("Nawala", true) || cleanBranch.equals("Mount Lavinia", true)) {
            cleanBranch
        } else {
            cleanBranch
        }

        val record = CrmRecord(
            id = recordId,
            callDate = cleanDate,
            time = FormatUtils.currentTimeHm(),
            company = cleanCompany,
            customerName = cleanName,
            phone = cleanPhone,
            location = "",
            callType = cleanItemType,
            status = "Business Closed",
            branch = cleanBranch,
            apptDate = cleanDate,
            apptTime = FormatUtils.currentTimeHm(),
            callDuration = "",
            note = noteSummary,
            nic = "",
            showroom = showroomValue,
            weightGrams = weightGrams,
            ratePerGram = pricePerGram,
            dealValue = totalAmountLkr,
            detailsShared = false,
            followUpDone = true,
            isWalkIn = true,
            cancelled = false,
            cancelReason = "",
            manualRegular = false,
            createdById = createdByUid,
            createdByName = createdByName,
            source = "android_photo_closed",
            createdAtMs = System.currentTimeMillis(),
            customValues = customValues,
            rawFieldsJson = extraRawJson
        )

        val saveOutcome = addRecord(record)
        Result.success(
            PhotoClosedSaveResult(
                record = record,
                saveOutcome = saveOutcome,
                slipUploadResult = slipUploadResult
            )
        )
    }

    suspend fun loadAuthorizedRecordPhoto(record: CrmRecord): Result<ByteArray> {
        val session = authSessionFlow.first()
        val idToken = getValidIdTokenForCurrentSession()
        val access = sharedState.value.accessControl
        return storageClient.loadAuthorizedSlipBytes(
            context = context,
            record = record,
            activeRole = session.effectiveRole,
            accessControl = access,
            idToken = idToken,
            allowedCompaniesOverride = access.companiesForSession(session)
        )
    }

    suspend fun uploadAndAttachCallRecording(
        recordId: String,
        company: String,
        audioUriString: String,
        displayName: String
    ): CallRecordingUploadResult = withContext(scope.coroutineContext) {
        val settings = preferences.getSettings()
        val bucket = if (settings.projectId.isNotBlank() && settings.projectId != AppSettingsState.DEFAULT_PROJECT_ID) {
            "${settings.projectId}.firebasestorage.app"
        } else {
            FirebaseStorageRestClient.DEFAULT_STORAGE_BUCKET
        }
        val idToken = getValidIdTokenForCurrentSession()
        val result = storageClient.saveAndUploadCallRecording(
            context = context,
            recordId = recordId,
            company = company,
            audioUriString = audioUriString,
            displayName = displayName,
            idToken = idToken,
            bucketOverride = bucket
        )
        if (result.storagePath.isNotBlank() || result.cachedLocally) {
            val meta = mutableMapOf<String, String>(
                com.example.callcrm.util.CustomerMetaKeys.RECORDING_UPLOADED_REMOTE to result.uploadedToFirebaseStorage.toString()
            )
            if (result.storagePath.isNotBlank()) {
                meta[com.example.callcrm.util.CustomerMetaKeys.RECORDING_STORAGE_BUCKET] = result.storageBucket
                meta[com.example.callcrm.util.CustomerMetaKeys.RECORDING_STORAGE_PATH] = result.storagePath
            }
            if (result.mimeType.isNotBlank()) {
                meta[com.example.callcrm.util.CustomerMetaKeys.RECORDING_MIME_TYPE] = result.mimeType
            }
            if (result.sizeBytes > 0L) {
                meta[com.example.callcrm.util.CustomerMetaKeys.RECORDING_SIZE_BYTES] = result.sizeBytes.toString()
            }
            updateRecordFields(
                recordId = recordId,
                overlayFields = emptyMap(),
                customValuesOverlay = meta
            )
        }
        result
    }

    suspend fun loadAuthorizedCallRecording(record: CrmRecord): Result<Pair<ByteArray, String>> {
        val session = authSessionFlow.first()
        val idToken = getValidIdTokenForCurrentSession()
        val access = sharedState.value.accessControl
        return storageClient.loadAuthorizedRecordingBytes(
            context = context,
            record = record,
            activeRole = session.effectiveRole,
            accessControl = access,
            idToken = idToken,
            allowedCompaniesOverride = access.companiesForSession(session)
        )
    }

    suspend fun loadAuthorizedTempRecordingFile(
        storageBucket: String,
        storagePath: String,
        mimeType: String,
        fileKey: String,
        targetOwnerEmail: String = "",
        targetOwnerUid: String = ""
    ): Result<java.io.File> {
        val session = authSessionFlow.first()
        val access = sharedState.value.accessControl
        val isAssignedTarget = (targetOwnerEmail.isNotBlank() || targetOwnerUid.isNotBlank()) &&
            access.canSessionViewMemberLog(session, targetOwnerEmail, targetOwnerUid)
        if (!session.isSuperAdmin && !isAssignedTarget) {
            return Result.failure(
                SecurityException("You do not have permission to listen to another team member's recordings.")
            )
        }
        val idToken = getValidIdTokenForCurrentSession()
        return storageClient.loadAuthorizedTempRecordingFile(
            context = context,
            storageBucket = storageBucket,
            storagePath = storagePath,
            mimeType = mimeType,
            fileKey = fileKey,
            activeRole = session.effectiveRole,
            idToken = idToken,
            allowAssignedViewer = isAssignedTarget
        )
    }

    /**
     * Uploads today's matching call recordings for the current team member into the
     * isolated ephemeral `today_temp_audio` document & `today_temp_recordings/` Storage prefix.
     * Entries from previous days are automatically purged on write (NEVER saved to CRM DB records).
     */
    suspend fun syncOwnTodayTempRecordings(
        calls: List<DeviceCallLogEntry>
    ): Result<Int> = todayAudioMutex.withLock {
        val session = authSessionFlow.first()
        val settings = preferences.getSettings()
        val hasAudioAccess = CallRecordingScanner.hasAudioPermission(context) ||
            settings.recordingsFolderUri.isNotBlank()
        if (!hasAudioAccess || !checkCurrentlyOnline()) {
            return@withLock Result.success(0)
        }
        val idToken = getValidIdTokenForCurrentSession()
        if (idToken.isBlank()) return@withLock Result.success(0)

        val today = FormatUtils.todayDate()
        val todayCalls = calls
            .filter { it.callDate == today }
            .sortedByDescending { it.timestampMillis }
            .take(40)
        if (todayCalls.isEmpty()) return@withLock Result.success(0)

        val bucket = if (settings.projectId.isNotBlank() && settings.projectId != AppSettingsState.DEFAULT_PROJECT_ID) {
            "${settings.projectId}.firebasestorage.app"
        } else {
            FirebaseStorageRestClient.DEFAULT_STORAGE_BUCKET
        }
        val ownerUid = session.effectiveUid()
        val ownerEmail = session.displayEmail.trim().lowercase()
        val ownerName = session.effectiveDisplayName.ifBlank { session.effectiveRole.displayName }
        val ownerRole = session.effectiveRole.displayName

        val newlyUploaded = mutableListOf<TodayTempRecording>()
        var uploadsThisPass = 0
        for (entry in todayCalls) {
            if (uploadsThisPass >= 6) break
            val recId = TeamDailyCallLogCodec.buildTempRecordingKey(
                today = today,
                ownerUid = ownerUid,
                callId = entry.id,
                timestampMillis = entry.timestampMillis
            )
            if (uploadedTodayTempKeys.containsKey(recId)) continue

            val dupName = entry.name.trim().isNotBlank() && todayCalls.any { other ->
                !FormatUtils.phonesMatch(other.phone, entry.phone) &&
                    other.name.trim().equals(entry.name.trim(), ignoreCase = true)
            }
            val matches = runCatching {
                CallRecordingScanner.findRecordingsForCustomer(
                    context = context,
                    phone = entry.phone,
                    customerName = entry.name,
                    calls = entry.calls,
                    allRecentCalls = todayCalls,
                    duplicateNameExists = dupName,
                    safTreeUri = settings.recordingsFolderUri
                )
            }.getOrDefault(emptyList())
            val newestRec = matches.firstOrNull() ?: continue

            uploadsThisPass++
            val uploaded = storageClient.saveAndUploadCallRecording(
                context = context,
                recordId = recId,
                company = entry.simCompanyHint.ifBlank { today },
                audioUriString = newestRec.uriString,
                displayName = newestRec.displayName,
                idToken = idToken,
                bucketOverride = bucket,
                objectPathPrefix = "today_temp_recordings"
            )
            if (uploaded.uploadedToFirebaseStorage) {
                uploadedTodayTempKeys[recId] = uploaded.storagePath
                val tempRec = TodayTempRecording(
                    id = recId,
                    callDate = today,
                    time = entry.time,
                    ownerUid = ownerUid,
                    ownerEmail = ownerEmail,
                    ownerName = ownerName,
                    ownerRole = ownerRole,
                    customerName = entry.name,
                    phone = entry.phone,
                    company = entry.simCompanyHint.ifBlank { "" },
                    direction = entry.direction,
                    durationText = entry.durationText,
                    storageBucket = uploaded.storageBucket,
                    storagePath = uploaded.storagePath,
                    fileName = newestRec.displayName,
                    mimeType = uploaded.mimeType,
                    sizeBytes = uploaded.sizeBytes,
                    uploadedAtMs = System.currentTimeMillis()
                )
                uploadedTodayTempMeta[recId] = tempRec
                newlyUploaded.add(tempRec)
            }
        }

        if (newlyUploaded.isEmpty()) {
            return@withLock Result.success(0)
        }

        return@withLock runCatching {
            val existingRaw = runCatching {
                todayTempAudioClient.fetchItems(
                    projectId = settings.projectId,
                    apiKey = settings.apiKey,
                    idToken = idToken,
                    collectionPath = settings.firestoreCollection
                )
            }.getOrDefault(emptyList())

            val (stillToday, expired) = TodayTempAudioCodec.filterTodayOnly(existingRaw, today)
            // Best-effort cleanup of previous day's temporary Storage objects
            expired.take(25).forEach { stale ->
                storageClient.deleteStorageObjectSafely(
                    storageBucket = stale.storageBucket,
                    storagePath = stale.storagePath,
                    idToken = idToken
                )
            }
            val merged = (newlyUploaded + stillToday)
                .distinctBy { it.id.ifBlank { it.storagePath } }
                .sortedByDescending { it.uploadedAtMs }
            todayTempAudioClient.saveItems(
                projectId = settings.projectId,
                apiKey = settings.apiKey,
                today = today,
                items = merged,
                idToken = idToken,
                collectionPath = settings.firestoreCollection
            )
            val access = sharedState.value.accessControl
            if (access.canViewAnyAssignedCallLogs(session)) {
                _todayTeamRecordings.value = merged.filter { rec ->
                    access.canSessionViewMemberLog(session, rec.ownerEmail, rec.ownerUid)
                }
            }
            newlyUploaded.size
        }
    }

    /**
     * Fetches today's ephemeral team recordings strictly for SUPER_ADMIN (all recordings)
     * or team members explicitly assigned specific accounts via `viewableCallLogEmails`.
     * Purges any previous-day entries automatically on Super Admin refresh.
     */
    suspend fun refreshTodayTeamTempRecordings(): Result<List<TodayTempRecording>> =
        todayAudioMutex.withLock {
            val session = authSessionFlow.first()
            val access = sharedState.value.accessControl
            if (!access.canViewAnyAssignedCallLogs(session)) {
                _todayTeamRecordings.value = emptyList()
                return@withLock Result.failure(
                    SecurityException("Only Super Admin or explicitly assigned viewers can listen to other team members' recordings.")
                )
            }
            if (!checkCurrentlyOnline()) {
                return@withLock Result.failure(IOException("Internet connection required to load today's team audio."))
            }
            val settings = preferences.getSettings()
            val idToken = getValidIdTokenForCurrentSession()
            val today = FormatUtils.todayDate()
            return@withLock runCatching {
                val raw = todayTempAudioClient.fetchItems(
                    projectId = settings.projectId,
                    apiKey = settings.apiKey,
                    idToken = idToken,
                    collectionPath = settings.firestoreCollection
                )
                val (activeToday, expired) = TodayTempAudioCodec.filterTodayOnly(raw, today)
                if (session.isSuperAdmin && expired.isNotEmpty() && idToken.isNotBlank()) {
                    expired.take(25).forEach { stale ->
                        storageClient.deleteStorageObjectSafely(
                            storageBucket = stale.storageBucket,
                            storagePath = stale.storagePath,
                            idToken = idToken
                        )
                    }
                    runCatching {
                        todayTempAudioClient.saveItems(
                            projectId = settings.projectId,
                            apiKey = settings.apiKey,
                            today = today,
                            items = activeToday,
                            idToken = idToken,
                            collectionPath = settings.firestoreCollection
                        )
                    }
                }
                val visibleToday = activeToday.filter { rec ->
                    access.canSessionViewMemberLog(session, rec.ownerEmail, rec.ownerUid)
                }
                _todayTeamRecordings.value = visibleToday
                visibleToday
            }
        }

    /**
     * Syncs the current signed-in user's today-only raw call log AND links any uploaded
     * temporary call recordings into their isolated `daily_log_{safeUid}` document.
     * Runs for ALL roles (Staff, Manager, Boss, Admin, Super Admin) so Super Admin
     * can view every team member as a Profile with raw call counts, saved count, and audio.
     */
    suspend fun syncOwnDailyCallLogAndRecordings(
        calls: List<DeviceCallLogEntry>,
        force: Boolean = false
    ): Result<Int> {
        val session = authSessionFlow.first()
        if (!session.isSignedIn || !checkCurrentlyOnline()) {
            return Result.success(0)
        }
        // Step 1: Upload today's matching call recordings once to `today_temp_recordings/`
        runCatching { syncOwnTodayTempRecordings(calls) }

        return dailyLogMutex.withLock {
            val freshSession = authSessionFlow.first()
            if (!freshSession.isSignedIn || !checkCurrentlyOnline()) {
                return@withLock Result.success(0)
            }
            val settings = preferences.getSettings()
            val today = FormatUtils.todayDate()
            val now = System.currentTimeMillis()
            val ownerUid = freshSession.effectiveUid()
            val ownerName = freshSession.effectiveDisplayName.ifBlank { freshSession.effectiveRole.displayName }
            val ownerRole = freshSession.effectiveRole.name

            val dailyLog = TeamDailyCallLogCodec.buildFromDeviceCalls(
                ownerUid = ownerUid,
                ownerName = ownerName,
                ownerEmail = freshSession.displayEmail,
                ownerRole = ownerRole,
                today = today,
                lastSyncedAt = "$today ${FormatUtils.currentTimeHm()}",
                lastSyncedMillis = now,
                deviceCalls = calls,
                uploadedAudioByKey = uploadedTodayTempMeta
            )

            val fingerprint = buildString {
                append(ownerUid).append('|').append(today).append('|')
                append(dailyLog.totalRawCalls).append('|')
                append(dailyLog.savedCallsCount).append('|')
                append(dailyLog.recordingsCount).append('|')
                dailyLog.calls.take(6).forEach {
                    append(it.id).append(':').append(it.timestampMillis).append(':')
                        .append(if (it.isSaved) "S" else "N")
                        .append(if (it.recordingStoragePath.isNotBlank()) "A" else "")
                        .append(';')
                }
            }
            if (!force && fingerprint == lastUploadedDailyLogFingerprint && (now - lastUploadedDailyLogAtMillis) < 90_000L) {
                return@withLock Result.success(dailyLog.totalRawCalls)
            }

            runCatching {
                withFirestoreAuthRetry { token ->
                    teamDailyCallLogClient.upsertDailyLog(
                        projectId = settings.projectId,
                        apiKey = settings.apiKey,
                        idToken = token,
                        collectionPath = settings.firestoreCollection,
                        log = dailyLog
                    )
                }
                lastUploadedDailyLogFingerprint = fingerprint
                lastUploadedDailyLogAtMillis = now
                // Keep Super Admin's own profile instantly fresh locally when they view profiles
                if (freshSession.isSuperAdmin) {
                    val existing = _teamDailyLogs.value.filterNot { it.ownerUid == ownerUid }
                    _teamDailyLogs.value = (listOf(dailyLog) + existing)
                        .sortedWith(
                            compareByDescending<TeamMemberDailyLog> { it.totalRawCalls > 0 }
                                .thenByDescending { it.lastSyncedMillis }
                        )
                }
                dailyLog.totalRawCalls
            }
        }
    }

    /**
     * Fetches today's per-user raw call log profiles for SUPER_ADMIN (all profiles)
     * or for team members explicitly granted access to specific accounts via `viewableCallLogEmails`.
     * Previous-day profile docs and their temporary recordings are purged best-effort by Super Admin only.
     */
    suspend fun refreshTeamDailyLogs(): Result<List<TeamMemberDailyLog>> = dailyLogMutex.withLock {
        val session = authSessionFlow.first()
        val access = sharedState.value.accessControl
        val canViewAny = access.canViewAnyAssignedCallLogs(session)
        if (!canViewAny) {
            _teamDailyLogs.value = emptyList()
            return@withLock Result.failure(
                SecurityException("You do not have permission to view other team members' raw call logs.")
            )
        }
        if (!checkCurrentlyOnline()) {
            return@withLock Result.failure(IOException("Internet connection required to load assigned call logs."))
        }
        val settings = preferences.getSettings()
        val today = FormatUtils.todayDate()
        runCatching {
            val raw = withFirestoreAuthRetry { token ->
                teamDailyCallLogClient.fetchAllTeamLogs(
                    projectId = settings.projectId,
                    apiKey = settings.apiKey,
                    idToken = token,
                    collectionPath = settings.firestoreCollection
                )
            }
            val (allToday, expired) = TeamDailyCallLogCodec.filterTodayLogs(raw, today)
            if (session.isSuperAdmin && expired.isNotEmpty()) {
                val idToken = getValidIdTokenForCurrentSession()
                if (idToken.isNotBlank()) {
                    var deletedAudioCount = 0
                    expired.take(25).forEach { staleLog ->
                        staleLog.calls.forEach { call ->
                            if (deletedAudioCount < 25 && call.recordingStoragePath.isNotBlank()) {
                                deletedAudioCount++
                                storageClient.deleteStorageObjectSafely(
                                    storageBucket = call.recordingStorageBucket,
                                    storagePath = call.recordingStoragePath,
                                    idToken = idToken
                                )
                            }
                        }
                        teamDailyCallLogClient.deleteDailyLog(
                            projectId = settings.projectId,
                            apiKey = settings.apiKey,
                            idToken = idToken,
                            collectionPath = settings.firestoreCollection,
                            ownerUid = staleLog.ownerUid
                        )
                    }
                }
            }
            val visibleToday = allToday.filter { log ->
                access.canSessionViewMemberLog(
                    session = session,
                    targetOwnerEmail = log.ownerEmail,
                    targetOwnerUid = log.ownerUid
                )
            }
            _teamDailyLogs.value = visibleToday
            visibleToday
        }
    }

    /**
     * Reports the current user's online/offline status & today's active date to `presence_{safeUid}`.
     * Throttles repeated online heartbeats to avoid redundant Firestore writes.
     */
    suspend fun reportPresence(isOnline: Boolean, force: Boolean = false): Result<Unit> =
        presenceMutex.withLock {
            val session = authSessionFlow.first()
            if (!session.isSignedIn || !checkCurrentlyOnline()) return@withLock Result.success(Unit)
            val nowMs = System.currentTimeMillis()
            if (!force && lastPresenceReportedOnline == isOnline && (nowMs - lastPresenceReportedAtMillis) < 90_000L) {
                return@withLock Result.success(Unit)
            }
            val settings = preferences.getSettings()
            val ownerUid = session.effectiveUid()
            val today = FormatUtils.todayDate()
            val timeHm = FormatUtils.currentTimeHm()
            runCatching {
                val existing = cachedOwnPresence?.takeIf { it.ownerUid == ownerUid }
                    ?: runCatching {
                        withFirestoreAuthRetry { token ->
                            teamPresenceClient.fetchPresence(
                                projectId = settings.projectId,
                                apiKey = settings.apiKey,
                                idToken = token,
                                collectionPath = settings.firestoreCollection,
                                ownerUid = ownerUid
                            )
                        }
                    }.getOrNull()

                val updated = TeamPresenceCodec.recordHeartbeat(
                    existing = existing,
                    ownerUid = ownerUid,
                    ownerEmail = session.displayEmail,
                    ownerName = session.effectiveDisplayName.ifBlank { session.effectiveRole.displayName },
                    ownerRole = session.effectiveRole.name,
                    nowDate = today,
                    nowTime = timeHm,
                    nowMs = nowMs,
                    isOnline = isOnline
                )
                withFirestoreAuthRetry { token ->
                    teamPresenceClient.upsertPresence(
                        projectId = settings.projectId,
                        apiKey = settings.apiKey,
                        idToken = token,
                        collectionPath = settings.firestoreCollection,
                        presence = updated
                    )
                }
                cachedOwnPresence = updated
                lastPresenceReportedOnline = isOnline
                lastPresenceReportedAtMillis = nowMs
                if (session.isSuperAdmin) {
                    val others = _teamPresence.value.filterNot { it.ownerUid == ownerUid }
                    _teamPresence.value = (listOf(updated) + others)
                        .sortedWith(
                            compareByDescending<TeamMemberPresence> { it.isEffectivelyOnline(nowMs, today) }
                                .thenByDescending { it.lastHeartbeatMillis }
                        )
                }
                Unit
            }
        }

    /**
     * Fetches team presence. Super Admin receives FULL records (online time, off time, monthly active days).
     * Managerial viewers (Admin/Boss/Manager) receive ONLY stripped online/offline booleans (no timestamps/active days).
     * Staff receive an empty list.
     */
    suspend fun refreshTeamPresence(): Result<List<TeamMemberPresence>> = presenceMutex.withLock {
        val session = authSessionFlow.first()
        val access = sharedState.value.accessControl
        val isSuper = session.isSuperAdmin
        val isManagerial = access.isManagerialSession(session)
        if (!isSuper && !isManagerial) {
            _teamPresence.value = emptyList()
            return@withLock Result.success(emptyList())
        }
        if (!checkCurrentlyOnline()) {
            return@withLock Result.failure(IOException("Internet connection required to refresh team status."))
        }
        val settings = preferences.getSettings()
        val today = FormatUtils.todayDate()
        val nowMs = System.currentTimeMillis()
        runCatching {
            val raw = withFirestoreAuthRetry { token ->
                teamPresenceClient.fetchAllPresence(
                    projectId = settings.projectId,
                    apiKey = settings.apiKey,
                    idToken = token,
                    collectionPath = settings.firestoreCollection
                )
            }
            val processed = TeamPresenceCodec.filterForViewer(
                raw = raw,
                session = session,
                access = access,
                nowMs = nowMs,
                today = today
            )
            _teamPresence.value = processed
            processed
        }
    }

    /** Saves a today Petty Cash entry (EXPENSE or DEPOSIT) scoped by session company permissions. */
    suspend fun addPettyCashEntry(
        type: String,
        amountLkr: Double,
        company: String,
        branch: String,
        description: String
    ): Result<PettyCashEntry> = pettyCashMutex.withLock {
        val session = authSessionFlow.first()
        if (!session.isSignedIn) {
            return@withLock Result.failure(SecurityException("Please sign in first."))
        }
        if (!amountLkr.isFinite() || amountLkr <= 0.0) {
            return@withLock Result.failure(IllegalArgumentException("Please enter a valid amount greater than 0."))
        }
        val cleanDesc = FormatUtils.capitalizeFirst(description.trim())
        if (cleanDesc.isBlank()) {
            return@withLock Result.failure(IllegalArgumentException("Please enter a short description or note."))
        }
        val access = sharedState.value.accessControl
        val allowedCompanies = access.companiesForSession(session)
        val cleanCompany = company.trim().ifBlank { allowedCompanies.firstOrNull().orEmpty() }
        val isAuthorized = session.isAdmin || allowedCompanies.isEmpty() || allowedCompanies.any { allowed ->
            FormatUtils.matchesCompanyEntry(
                company = cleanCompany,
                branch = branch,
                companyFilter = allowed
            )
        }
        if (!isAuthorized) {
            return@withLock Result.failure(SecurityException("Unauthorized company selection for ${session.effectiveRole.displayName}."))
        }
        if (!checkCurrentlyOnline()) {
            return@withLock Result.failure(IOException("Internet connection required to save petty cash entry."))
        }

        val settings = preferences.getSettings()
        val nowMs = System.currentTimeMillis()
        val today = FormatUtils.todayDate()
        val normalizedType = if (type.equals(PettyCashEntry.TYPE_DEPOSIT, ignoreCase = true)) {
            PettyCashEntry.TYPE_DEPOSIT
        } else {
            PettyCashEntry.TYPE_EXPENSE
        }
        val entry = PettyCashEntry(
            id = "pc_${nowMs}_${UUID.randomUUID().toString().take(6)}",
            date = today,
            time = FormatUtils.currentTimeHm(),
            type = normalizedType,
            amountLkr = amountLkr,
            company = cleanCompany,
            branch = FormatUtils.normalizeShowroom(branch).ifBlank { branch.trim() },
            description = cleanDesc,
            ownerUid = session.effectiveUid(),
            ownerName = session.effectiveDisplayName.ifBlank { session.effectiveRole.displayName },
            ownerEmail = session.displayEmail.trim().lowercase(),
            ownerRole = session.effectiveRole.name,
            createdAtMs = nowMs
        )
        runCatching {
            withFirestoreAuthRetry { token ->
                pettyCashClient.upsertEntry(
                    projectId = settings.projectId,
                    apiKey = settings.apiKey,
                    idToken = token,
                    collectionPath = settings.firestoreCollection,
                    entry = entry
                )
            }
            _todayPettyCash.value = (listOf(entry) + _todayPettyCash.value)
                .distinctBy { it.id }
                .sortedByDescending { it.createdAtMs }
            entry
        }
    }

    private fun canModifyPettyCashEntry(
        entry: PettyCashEntry,
        session: AuthSessionState,
        access: CrmAccessControlConfig
    ): Boolean {
        if (!session.isSignedIn) return false
        if (session.isSuperAdmin || access.canSessionViewAllSummary(session)) return true
        val isOwner = (entry.ownerUid.isNotBlank() && entry.ownerUid == session.effectiveUid()) ||
            (session.displayEmail.isNotBlank() && entry.ownerEmail.equals(session.displayEmail, ignoreCase = true))
        if (isOwner) return true
        if (access.isManagerialSession(session)) {
            val allowedCompanies = access.companiesForSession(session)
            return allowedCompanies.isEmpty() || allowedCompanies.any { c ->
                FormatUtils.matchesCompanyEntry(
                    company = entry.company,
                    branch = entry.branch,
                    companyFilter = c
                )
            }
        }
        return false
    }

    /** Updates an existing today Petty Cash entry (authorized for Super Admin, owner, or scoped manager/admin). */
    suspend fun updatePettyCashEntry(
        entryId: String,
        type: String,
        amountLkr: Double,
        company: String,
        branch: String,
        description: String
    ): Result<PettyCashEntry> = pettyCashMutex.withLock {
        val session = authSessionFlow.first()
        if (!session.isSignedIn) {
            return@withLock Result.failure(SecurityException("Please sign in first."))
        }
        val existing = _todayPettyCash.value.firstOrNull { it.id == entryId }
            ?: return@withLock Result.failure(IllegalArgumentException("Petty cash entry not found."))
        val access = sharedState.value.accessControl
        if (!canModifyPettyCashEntry(existing, session, access)) {
            return@withLock Result.failure(SecurityException("You don't have permission to edit this entry."))
        }
        if (!amountLkr.isFinite() || amountLkr <= 0.0) {
            return@withLock Result.failure(IllegalArgumentException("Please enter a valid amount greater than 0."))
        }
        val cleanDesc = FormatUtils.capitalizeFirst(description.trim())
        if (cleanDesc.isBlank()) {
            return@withLock Result.failure(IllegalArgumentException("Please enter a short description or note."))
        }
        val allowedCompanies = access.companiesForSession(session)
        val cleanCompany = company.trim().ifBlank { existing.company.ifBlank { allowedCompanies.firstOrNull().orEmpty() } }
        val isCompanyAuthorized = session.isAdmin || allowedCompanies.isEmpty() || allowedCompanies.any { allowed ->
            FormatUtils.matchesCompanyEntry(
                company = cleanCompany,
                branch = branch,
                companyFilter = allowed
            )
        }
        if (!isCompanyAuthorized) {
            return@withLock Result.failure(SecurityException("Unauthorized company selection for ${session.effectiveRole.displayName}."))
        }
        if (!checkCurrentlyOnline()) {
            return@withLock Result.failure(IOException("Internet connection required to update petty cash entry."))
        }
        val settings = preferences.getSettings()
        val normalizedType = if (type.equals(PettyCashEntry.TYPE_DEPOSIT, ignoreCase = true)) {
            PettyCashEntry.TYPE_DEPOSIT
        } else {
            PettyCashEntry.TYPE_EXPENSE
        }
        val updated = existing.copy(
            type = normalizedType,
            amountLkr = amountLkr,
            company = cleanCompany,
            branch = FormatUtils.normalizeShowroom(branch).ifBlank { branch.trim() },
            description = cleanDesc
        )
        runCatching {
            withFirestoreAuthRetry { token ->
                pettyCashClient.upsertEntry(
                    projectId = settings.projectId,
                    apiKey = settings.apiKey,
                    idToken = token,
                    collectionPath = settings.firestoreCollection,
                    entry = updated
                )
            }
            _todayPettyCash.value = _todayPettyCash.value
                .map { if (it.id == updated.id) updated else it }
                .sortedByDescending { it.createdAtMs }
            updated
        }
    }

    /** Deletes a today Petty Cash entry (authorized for Super Admin, owner, or scoped manager/admin). */
    suspend fun deletePettyCashEntry(entryId: String): Result<Unit> = pettyCashMutex.withLock {
        val session = authSessionFlow.first()
        if (!session.isSignedIn) {
            return@withLock Result.failure(SecurityException("Please sign in first."))
        }
        val existing = _todayPettyCash.value.firstOrNull { it.id == entryId }
            ?: return@withLock Result.failure(IllegalArgumentException("Petty cash entry not found."))
        val access = sharedState.value.accessControl
        if (!canModifyPettyCashEntry(existing, session, access)) {
            return@withLock Result.failure(SecurityException("You don't have permission to delete this entry."))
        }
        if (!checkCurrentlyOnline()) {
            return@withLock Result.failure(IOException("Internet connection required to delete petty cash entry."))
        }
        val settings = preferences.getSettings()
        runCatching {
            withFirestoreAuthRetry { token ->
                pettyCashClient.deleteEntry(
                    projectId = settings.projectId,
                    apiKey = settings.apiKey,
                    idToken = token,
                    collectionPath = settings.firestoreCollection,
                    entryId = entryId
                )
            }
            _todayPettyCash.value = _todayPettyCash.value.filterNot { it.id == entryId }
            Unit
        }
    }

    /** Fetches today's Petty Cash entries filtered by date on Firestore and session permissions locally. */
    suspend fun refreshTodayPettyCash(): Result<List<PettyCashEntry>> = pettyCashMutex.withLock {
        val session = authSessionFlow.first()
        if (!session.isSignedIn || !checkCurrentlyOnline()) {
            return@withLock Result.success(_todayPettyCash.value)
        }
        val settings = preferences.getSettings()
        val today = FormatUtils.todayDate()
        val access = sharedState.value.accessControl
        val allowedCompanies = access.companiesForSession(session)
        runCatching {
            val todayEntries = withFirestoreAuthRetry { token ->
                pettyCashClient.fetchEntriesForDate(
                    projectId = settings.projectId,
                    apiKey = settings.apiKey,
                    idToken = token,
                    collectionPath = settings.firestoreCollection,
                    date = today
                )
            }
            val visible = todayEntries.filter { entry ->
                if (entry.date != today) return@filter false
                when {
                    session.isSuperAdmin || access.canSessionViewAllSummary(session) -> true
                    access.isManagerialSession(session) -> {
                        allowedCompanies.isEmpty() || allowedCompanies.any { c ->
                            FormatUtils.matchesCompanyEntry(
                                company = entry.company,
                                branch = entry.branch,
                                companyFilter = c
                            )
                        }
                    }
                    else -> {
                        val sameOwner = entry.ownerUid == session.effectiveUid() ||
                            (session.displayEmail.isNotBlank() && entry.ownerEmail.equals(session.displayEmail, ignoreCase = true))
                        sameOwner || (allowedCompanies.isNotEmpty() && allowedCompanies.any { c ->
                            FormatUtils.matchesCompanyEntry(
                                company = entry.company,
                                branch = entry.branch,
                                companyFilter = c
                            )
                        })
                    }
                }
            }.sortedByDescending { it.createdAtMs }
            _todayPettyCash.value = visible
            visible
        }
    }

    suspend fun saveAccessControlConfig(config: CrmAccessControlConfig): Result<Unit> =
        syncMutex.withLock {
            val settings = preferences.getSettings()
            if (!checkCurrentlyOnline()) {
                return@withLock Result.failure(IOException("Internet connection required to save Admin configuration to Firebase."))
            }
            return@withLock runCatching {
                val updatedRaw = withFirestoreAuthRetry { token ->
                    restClient.patchAccessControlSafely(
                        projectId = settings.projectId,
                        apiKey = settings.apiKey,
                        config = config,
                        currentSettings = sharedState.value.settings,
                        idToken = token,
                        collectionPath = settings.firestoreCollection,
                        stateDocId = settings.firestoreStateDoc
                    )
                }
                preferences.saveCachedDocumentJson(updatedRaw)
            }
        }

    suspend fun deleteRecordsByIds(recordIds: Set<String>): Result<Int> = syncMutex.withLock {
        val session = authSessionFlow.first()
        if (!session.isAdmin) {
            return@withLock Result.failure(SecurityException("Only Admin can delete CRM records."))
        }
        val cleanIds = recordIds.map { it.trim() }.filter { it.isNotBlank() }.toSet()
        if (cleanIds.isEmpty()) {
            return@withLock Result.success(0)
        }
        val settings = preferences.getSettings()
        if (!checkCurrentlyOnline()) {
            return@withLock Result.failure(
                IOException("Internet connection required so deleted records are removed from both Android & Web CRM.")
            )
        }
        return@withLock runCatching {
            // Drop any locally queued mutations targeting these exact deleted IDs
            val queuedIdsToDrop = preferences.getPendingQueue()
                .filter { mutation ->
                    when (mutation) {
                        is PendingMutation.AddRecord -> mutation.record.id.trim() in cleanIds
                        is PendingMutation.OverlayRecord -> mutation.recordId.trim() in cleanIds
                    }
                }
                .map { it.mutationId }
                .toSet()
            if (queuedIdsToDrop.isNotEmpty()) {
                preferences.removeMutationsByIds(queuedIdsToDrop)
            }
            val (updatedRaw, removedCount) = withFirestoreAuthRetry { token ->
                restClient.deleteRecordsSafely(
                    projectId = settings.projectId,
                    apiKey = settings.apiKey,
                    recordIds = cleanIds,
                    idToken = token,
                    collectionPath = settings.firestoreCollection,
                    stateDocId = settings.firestoreStateDoc,
                    listCollectionPath = settings.firestoreListCollection
                )
            }
            if (settings.customServerEnabled && settings.customServerUrl.isNotBlank()) {
                customServerClient.mirrorDeleteIds(
                    endpointUrl = settings.customServerUrl,
                    bearerToken = settings.customServerToken,
                    deletedIds = cleanIds
                )
            }
            preferences.saveCachedDocumentJson(updatedRaw)
            _syncStatus.value = _syncStatus.value.copy(
                type = SyncStatusType.LIVE_SYNCED,
                lastSyncedAt = FormatUtils.currentTimeHm(),
                errorMessage = null
            )
            removedCount
        }
    }

    suspend fun uploadBossCallLogs(
        calls: List<DeviceCallLogEntry>,
        force: Boolean = false
    ): Result<Int> = syncMutex.withLock {
        val session = authSessionFlow.first()
        if (session.effectiveRole != CrmUserRole.BOSS) {
            return@withLock Result.success(0)
        }
        val settings = preferences.getSettings()
        if (!settings.shareBossCallLogs) {
            return@withLock Result.success(0)
        }
        if (!checkCurrentlyOnline()) {
            return@withLock Result.failure(IOException("Offline — Boss call logs will sync when online."))
        }
        val baseTrimmed = calls
            .sortedByDescending { it.timestampMillis }
            .take(120)
        val hasAudioAccess = CallRecordingScanner.hasAudioPermission(context) ||
            settings.recordingsFolderUri.isNotBlank()
        val bucket = if (settings.projectId.isNotBlank() && settings.projectId != AppSettingsState.DEFAULT_PROJECT_ID) {
            "${settings.projectId}.firebasestorage.app"
        } else {
            FirebaseStorageRestClient.DEFAULT_STORAGE_BUCKET
        }
        val idTokenForAudio = if (hasAudioAccess) getValidIdTokenForCurrentSession() else ""

        // Upload matching local recordings for Boss's latest calls into temporary Storage (cached to avoid duplicates)
        val enriched = if (hasAudioAccess && idTokenForAudio.isNotBlank()) {
            var uploadsThisPass = 0
            baseTrimmed.mapIndexed { idx, entry ->
                if (entry.recordingStoragePath.isNotBlank() || idx >= 20) {
                    entry
                } else {
                    val callKey = "${entry.id}_${entry.timestampMillis}".replace(Regex("[^A-Za-z0-9_-]"), "_")
                    val cachedUpload = uploadedBossTempRecordings[callKey]
                    if (cachedUpload != null && cachedUpload.uploadedToFirebaseStorage) {
                        val meta = bossTempRecordingNames[callKey]
                        entry.copy(
                            recordingStorageBucket = cachedUpload.storageBucket,
                            recordingStoragePath = cachedUpload.storagePath,
                            recordingName = meta?.first.orEmpty(),
                            recordingMimeType = cachedUpload.mimeType,
                            recordingSizeBytes = cachedUpload.sizeBytes,
                            recordingTimestampMillis = meta?.second ?: entry.timestampMillis
                        )
                    } else if (uploadsThisPass < 8) {
                        val dupName = entry.name.trim().isNotBlank() && baseTrimmed.any { other ->
                            !FormatUtils.phonesMatch(other.phone, entry.phone) &&
                                other.name.trim().equals(entry.name.trim(), ignoreCase = true)
                        }
                        val matches = runCatching {
                            CallRecordingScanner.findRecordingsForCustomer(
                                context = context,
                                phone = entry.phone,
                                customerName = entry.name,
                                calls = entry.calls,
                                allRecentCalls = baseTrimmed,
                                duplicateNameExists = dupName,
                                safTreeUri = settings.recordingsFolderUri
                            )
                        }.getOrDefault(emptyList())
                        val newestRec = matches.firstOrNull()
                        if (newestRec != null) {
                            uploadsThisPass++
                            val uploaded = storageClient.saveAndUploadCallRecording(
                                context = context,
                                recordId = "boss_$callKey",
                                company = entry.simCompanyHint.ifBlank { "BOSS" },
                                audioUriString = newestRec.uriString,
                                displayName = newestRec.displayName,
                                idToken = idTokenForAudio,
                                bucketOverride = bucket,
                                objectPathPrefix = "boss_temp_recordings"
                            )
                            if (uploaded.uploadedToFirebaseStorage) {
                                uploadedBossTempRecordings[callKey] = uploaded
                                bossTempRecordingNames[callKey] = newestRec.displayName to newestRec.dateAddedMillis
                                entry.copy(
                                    recordingStorageBucket = uploaded.storageBucket,
                                    recordingStoragePath = uploaded.storagePath,
                                    recordingName = newestRec.displayName,
                                    recordingMimeType = uploaded.mimeType,
                                    recordingSizeBytes = uploaded.sizeBytes,
                                    recordingTimestampMillis = newestRec.dateAddedMillis
                                )
                            } else {
                                entry
                            }
                        } else {
                            entry
                        }
                    } else {
                        entry
                    }
                }
            }
        } else {
            baseTrimmed
        }

        val ownerUid = session.effectiveUid()
        val audioCount = enriched.count { it.recordingStoragePath.isNotBlank() }
        val fingerprint = buildString {
            append(ownerUid).append('|').append(enriched.size).append("|a=").append(audioCount).append('|')
            enriched.take(5).forEach {
                append(it.id).append(':').append(it.timestampMillis).append(':').append(it.durationSeconds)
                    .append(':').append(if (it.recordingStoragePath.isNotBlank()) "1" else "0").append(';')
            }
        }
        val now = System.currentTimeMillis()
        if (!force && fingerprint == lastUploadedBossCallFingerprint && (now - lastUploadedBossCallAtMillis) < 120_000L) {
            return@withLock Result.success(enriched.size)
        }
        return@withLock runCatching {
            val payload = BossCallLogPayload(
                ownerName = session.effectiveDisplayName.ifBlank { "Boss" },
                ownerEmail = session.displayEmail,
                ownerUid = ownerUid,
                lastSyncedAt = "${FormatUtils.todayDate()} ${FormatUtils.currentTimeHm()}",
                lastSyncedMillis = now,
                calls = enriched
            )
            val updatedRaw = withFirestoreAuthRetry { token ->
                restClient.patchBossCallLogsSafely(
                    projectId = settings.projectId,
                    apiKey = settings.apiKey,
                    payload = payload,
                    idToken = token,
                    collectionPath = settings.firestoreCollection,
                    stateDocId = settings.firestoreStateDoc
                )
            }
            preferences.saveCachedDocumentJson(updatedRaw)
            lastUploadedBossCallFingerprint = fingerprint
            lastUploadedBossCallAtMillis = now
            enriched.size
        }
    }

    private fun applyMutationsInMemory(
        baseRecords: List<CrmRecord>,
        queue: List<PendingMutation>
    ): List<CrmRecord> {
        if (queue.isEmpty()) return baseRecords
        val working = baseRecords.toMutableList()

        for (mutation in queue) {
            when (mutation) {
                is PendingMutation.AddRecord -> {
                    if (working.none { it.id == mutation.record.id }) {
                        working.add(mutation.record)
                    }
                }
                is PendingMutation.OverlayRecord -> {
                    val idx = working.indexOfFirst { it.id == mutation.recordId }
                    if (idx != -1) {
                        val existing = working[idx]
                        working[idx] = overlayRecordInMemory(
                            existing,
                            mutation.overlayFields,
                            mutation.customValuesOverlay
                        )
                    }
                }
            }
        }
        return working
    }

    private fun overlayRecordInMemory(
        record: CrmRecord,
        overlay: Map<String, Any?>,
        customOverlay: Map<String, String>?
    ): CrmRecord {
        var r = record
        for ((k, v) in overlay) {
            r = when (k) {
                "status" -> r.copy(status = v as? String ?: r.status)
                "callType" -> r.copy(callType = v as? String ?: r.callType)
                "callDate" -> r.copy(callDate = v as? String ?: r.callDate)
                "time" -> r.copy(time = v as? String ?: r.time)
                "note" -> r.copy(note = v as? String ?: r.note)
                "followUpDone" -> r.copy(followUpDone = v as? Boolean ?: r.followUpDone)
                "detailsShared" -> r.copy(detailsShared = v as? Boolean ?: r.detailsShared)
                "cancelled" -> r.copy(cancelled = v as? Boolean ?: r.cancelled)
                "cancelReason" -> r.copy(cancelReason = v as? String ?: r.cancelReason)
                "nic" -> r.copy(nic = v as? String ?: r.nic)
                "showroom" -> r.copy(showroom = v as? String ?: r.showroom)
                "weightGrams" -> r.copy(weightGrams = (v as? Number)?.toDouble() ?: r.weightGrams)
                "ratePerGram" -> r.copy(ratePerGram = (v as? Number)?.toDouble() ?: r.ratePerGram)
                "dealValue" -> r.copy(dealValue = (v as? Number)?.toDouble() ?: r.dealValue)
                "apptDate" -> r.copy(apptDate = v as? String ?: r.apptDate)
                "apptTime" -> r.copy(apptTime = v as? String ?: r.apptTime)
                "branch" -> r.copy(branch = v as? String ?: r.branch)
                "callDuration" -> r.copy(callDuration = v as? String ?: r.callDuration)
                "customerName" -> r.copy(customerName = v as? String ?: r.customerName)
                "phone" -> r.copy(phone = v as? String ?: r.phone)
                "location" -> r.copy(location = v as? String ?: r.location)
                "company" -> r.copy(company = v as? String ?: r.company)
                "manualRegular" -> r.copy(manualRegular = v as? Boolean ?: r.manualRegular)
                else -> r
            }
        }
        if (customOverlay != null) {
            r = r.copy(customValues = r.customValues + customOverlay)
        }
        return r
    }

    companion object {
        /**
         * Seamlessly upgrades legacy primary-owner sessions stored as ADMIN before
         * SUPER_ADMIN was introduced, preventing unexpected auto-logout on sync.
         * Staff ADMIN accounts whose email differs from the primary adminEmail remain ADMIN.
         */
        fun shouldAutoUpgradePrimaryAdmin(
            session: AuthSessionState,
            accessControl: CrmAccessControlConfig
        ): Boolean {
            if (!session.adminVerified) return false
            val adminEmail = accessControl.adminEmail.trim().lowercase()
                .ifBlank { CrmAccessControlConfig.DEFAULT_ADMIN_EMAIL.lowercase() }
            val sessionEmail = session.accountEmail.trim().lowercase()
                .ifBlank { session.adminEmail.trim().lowercase() }
            return sessionEmail.isNotEmpty() && sessionEmail == adminEmail
        }

        /**
         * Enriches remotely synced Boss call log entries against the latest shared CRM records
         * so Admin always sees live Saved / Not Saved / Regular Customer / New Customer badges.
         */
        fun enrichBossCallsWithCrm(
            rawCalls: List<DeviceCallLogEntry>,
            records: List<CrmRecord>,
            pendingRecordIds: Set<String> = emptySet()
        ): List<DeviceCallLogEntry> {
            if (rawCalls.isEmpty()) return emptyList()
            val distinctRecords = records
                .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
            val regularKeys = regularPhoneKeys(distinctRecords)
            val newCustKeys = newCustomerPhoneKeys(distinctRecords)
            val crmByPhoneAndDate = mutableSetOf<String>()
            val crmNamesByPhone = mutableMapOf<String, String>()
            for (rec in distinctRecords) {
                val pKey = FormatUtils.normalizePhoneKey(rec.phone)
                if (pKey.length >= 7) {
                    val recIso = recordCallDateIso(rec)
                    if (recIso.length == 10) crmByPhoneAndDate.add("$pKey|$recIso")
                    if (rec.customerName.isNotBlank() && pKey !in crmNamesByPhone) {
                        crmNamesByPhone[pKey] = rec.customerName
                    }
                }
            }
            return rawCalls.map { entry ->
                val phoneKey = FormatUtils.normalizePhoneKey(entry.phone)
                val callDateIso = FormatUtils.normalizeIsoDate(entry.callDate)
                val isRegularCustomer = phoneKey.length >= 7 && phoneKey in regularKeys
                val isNewCustomer = phoneKey.length >= 7 && phoneKey in newCustKeys
                val isClosed = isRegularCustomer || isNewCustomer
                val matchingCrm = if (phoneKey.length >= 7) {
                    distinctRecords.filter { FormatUtils.normalizePhoneKey(it.phone) == phoneKey }
                } else if (entry.name.isNotBlank()) {
                    distinctRecords.filter { it.customerName.equals(entry.name, ignoreCase = true) }
                } else emptyList()
                val sameDayMatching = if (callDateIso.length == 10) {
                    matchingCrm.filter { recordCallDateIso(it) == callDateIso }
                } else emptyList()
                val savedOnCallDate = if (phoneKey.length >= 7) {
                    callDateIso.length == 10 && "$phoneKey|$callDateIso" in crmByPhoneAndDate
                } else {
                    sameDayMatching.isNotEmpty()
                }
                val isPendingSync = savedOnCallDate && sameDayMatching.any { it.id in pendingRecordIds }
                val matchingDates = if (phoneKey.length >= 7) {
                    matchingCrm.mapNotNull { recordCallDateIso(it).takeIf { d -> d.length == 10 } }.distinct()
                } else emptyList()
                val hasPrior = (callDateIso.length == 10 && matchingDates.any { it < callDateIso }) ||
                    matchingDates.size >= 2
                val resolvedName = entry.name.ifBlank {
                    if (phoneKey.isNotEmpty()) crmNamesByPhone[phoneKey].orEmpty() else ""
                }
                entry.copy(
                    name = resolvedName,
                    nameSource = if (entry.name.isBlank() && resolvedName.isNotBlank()) "CRM" else entry.nameSource,
                    isInCrm = savedOnCallDate,
                    isSavedOnCallDate = savedOnCallDate,
                    isPendingSync = isPendingSync,
                    isClosedCustomer = isClosed,
                    isNewCustomer = isNewCustomer,
                    isRegularCustomer = isRegularCustomer,
                    isRegularCaller = !isClosed && hasPrior
                )
            }
        }

        data class CustomerHistoryInfo(
            val tag: CustomerHistoryTag = CustomerHistoryTag.NONE,
            val priorRecordCount: Int = 0,
            val closedDealCount: Int = 0,
            val savedOnTargetDate: Boolean = false
        )

        /**
         * Customers who closed 2 or more businesses (came back and closed again)
         * or were manually marked as Regular (`manualRegular = true`) are
         * "Regular Customer". 1 closed business = "New Customer".
         */
        fun regularPhoneKeys(records: List<CrmRecord>): Set<String> {
            val distinctRecords = records
                .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
            val closedByPhone = distinctRecords
                .filter { it.isClosedBusiness() }
                .groupBy { FormatUtils.normalizePhoneKey(it.phone) }
                .filterKeys { it.isNotEmpty() }
            return closedByPhone
                .filterValues { deals -> deals.size >= 2 || deals.any { it.manualRegular } }
                .keys
        }

        fun newCustomerPhoneKeys(records: List<CrmRecord>): Set<String> {
            val distinctRecords = records
                .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
            val closedByPhone = distinctRecords
                .filter { it.isClosedBusiness() }
                .groupBy { FormatUtils.normalizePhoneKey(it.phone) }
                .filterKeys { it.isNotEmpty() }
            return closedByPhone
                .filterValues { deals -> deals.size == 1 && deals.none { it.manualRegular } }
                .keys
        }

        /**
         * Any customer phone number that already appears in CRM history (called/entered before).
         */
        fun callerPhoneKeys(records: List<CrmRecord>): Set<String> {
            return records
                .map { FormatUtils.normalizePhoneKey(it.phone) }
                .filter { it.isNotEmpty() }
                .toSet()
        }

        fun customerDedupKey(record: CrmRecord): String {
            val phoneKey = FormatUtils.normalizePhoneKey(record.phone)
            return when {
                phoneKey.length >= 7 -> "p_$phoneKey"
                record.customerName.trim().isNotBlank() -> "n_${record.customerName.trim().lowercase()}"
                else -> "id_${record.id}"
            }
        }

        fun recordCallDateIso(record: CrmRecord): String {
            val direct = FormatUtils.normalizeIsoDate(record.callDate)
            if (direct.isNotEmpty()) return direct
            val appt = FormatUtils.normalizeIsoDate(record.apptDate)
            if (appt.isNotEmpty()) return appt
            val idMillis = record.id.split("_").getOrNull(1)?.toLongOrNull()
            return if (idMillis != null && idMillis > 1_000_000_000_000L) {
                FormatUtils.formatDateFromMillis(idMillis)
            } else {
                ""
            }
        }

        fun customerHistoryInfo(
            phone: String,
            records: List<CrmRecord>,
            targetDate: String = FormatUtils.todayDate(),
            currentRecordId: String? = null
        ): CustomerHistoryInfo {
            val key = FormatUtils.normalizePhoneKey(phone)
            if (key.length < 7) return CustomerHistoryInfo()
            val distinctRecords = records.distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
            val matching = distinctRecords.filter { FormatUtils.normalizePhoneKey(it.phone) == key }
            val closedMatching = matching.filter { it.isClosedBusiness() }
            val closedCount = closedMatching.size
            val isManuallyRegular = closedMatching.any { it.manualRegular }
            val targetDay = FormatUtils.normalizeIsoDate(targetDate).ifBlank { FormatUtils.todayDate() }
            val savedOnDate = matching.any { recordCallDateIso(it) == targetDay }
            val distinctDates = matching
                .mapNotNull { recordCallDateIso(it).takeIf { d -> d.length == 10 } }
                .distinct()

            val tag = when {
                closedCount >= 2 || (closedCount >= 1 && isManuallyRegular) -> CustomerHistoryTag.REGULAR_CUSTOMER
                closedCount == 1 -> CustomerHistoryTag.NEW_CUSTOMER
                currentRecordId != null -> {
                    val currentDate = matching
                        .firstOrNull { it.id == currentRecordId }
                        ?.let { recordCallDateIso(it) }
                        .orEmpty()
                    val hasAnotherDayCall = distinctDates.size >= 2 ||
                        matching.any { other ->
                            other.id != currentRecordId &&
                                recordCallDateIso(other).let { d ->
                                    d.length == 10 && currentDate.length == 10 && d != currentDate
                                }
                        }
                    if (hasAnotherDayCall) {
                        CustomerHistoryTag.REGULAR_CALLER
                    } else {
                        CustomerHistoryTag.NEW_CALLER
                    }
                }
                (targetDay.length == 10 && distinctDates.any { it < targetDay }) ||
                    distinctDates.size >= 2 -> CustomerHistoryTag.REGULAR_CALLER
                else -> CustomerHistoryTag.NEW_CALLER
            }
            return CustomerHistoryInfo(
                tag = tag,
                priorRecordCount = matching.size,
                closedDealCount = closedCount,
                savedOnTargetDate = savedOnDate
            )
        }

        private val GENERIC_CALLER_NAMES = setOf(
            "unknown",
            "unnamed",
            "unnamed customer",
            "customer",
            "caller",
            "whatsapp",
            "3cx",
            "private number"
        )

        fun findSameDayDuplicateRecord(
            records: List<CrmRecord>,
            phone: String,
            customerName: String,
            callDate: String = FormatUtils.todayDate()
        ): CrmRecord? {
            val targetDate = FormatUtils.normalizeIsoDate(callDate).ifBlank { FormatUtils.todayDate() }
            val phoneKey = FormatUtils.normalizePhoneKey(phone)
            val cleanName = customerName.trim()
            val isSpecificName = cleanName.length >= 3 && cleanName.lowercase() !in GENERIC_CALLER_NAMES

            return records.firstOrNull { rec ->
                if (rec.isWalkIn || rec.isClosedBusiness()) return@firstOrNull false
                if (recordCallDateIso(rec) != targetDate) return@firstOrNull false
                when {
                    phoneKey.length >= 7 -> FormatUtils.normalizePhoneKey(rec.phone) == phoneKey
                    isSpecificName -> rec.customerName.trim().equals(cleanName, ignoreCase = true)
                    else -> false
                }
            }
        }

        fun findDuplicateClosedBusiness(
            records: List<CrmRecord>,
            phone: String,
            customerName: String,
            transactionDate: String,
            totalAmountLkr: Double,
            slipSha256: String = ""
        ): CrmRecord? {
            val cleanDate = FormatUtils.normalizeIsoDate(transactionDate).ifBlank { FormatUtils.todayDate() }
            val phoneKey = FormatUtils.normalizePhoneKey(phone)
            val cleanName = customerName.trim()
            val isSpecificName = cleanName.length >= 3 && cleanName.lowercase() !in GENERIC_CALLER_NAMES

            return records.firstOrNull { rec ->
                if (!rec.isClosedBusiness()) return@firstOrNull false
                val existingSha = rec.customValues["photoSha256"].orEmpty()
                if (slipSha256.isNotBlank() && existingSha.equals(slipSha256, ignoreCase = true)) {
                    return@firstOrNull true
                }
                val recDate = FormatUtils.normalizeIsoDate(rec.customValues["transactionDate"].orEmpty())
                    .ifBlank { FormatUtils.normalizeIsoDate(rec.apptDate) }
                    .ifBlank { recordCallDateIso(rec) }
                if (recDate != cleanDate) return@firstOrNull false

                val customerMatches = when {
                    phoneKey.length >= 7 -> FormatUtils.normalizePhoneKey(rec.phone) == phoneKey
                    isSpecificName -> rec.customerName.trim().equals(cleanName, ignoreCase = true)
                    else -> false
                }
                if (!customerMatches) return@firstOrNull false

                val bothSameAmount = totalAmountLkr > 0.0 &&
                    kotlin.math.abs(rec.dealValue - totalAmountLkr) < 1.0
                bothSameAmount
            }
        }

        private val FOLLOW_UP_KEYWORDS = listOf(
            "will come",
            "appointment",
            "follow up",
            "follow-up",
            "rescheduled"
        )

        private val APPOINTMENT_WILL_COME_VALUES = setOf(
            "appointment",
            "will come",
            "rescheduled"
        )

        private val EXCLUDED_STATUS_KEYWORDS = listOf(
            "cancelled",
            "closed",
            "visited",
            "wrong",
            "not interested",
            "not answer",
            "no answer"
        )

        private val ADD_TO_FOLLOW_UPS_RAW_REGEX = Regex(
            """"addToFollowUps"\s*:\s*\{\s*"(?:booleanValue"\s*:\s*true\b|stringValue"\s*:\s*"true")""",
            RegexOption.IGNORE_CASE
        )

        fun hasAddToFollowUps(record: CrmRecord): Boolean {
            if (record.addToFollowUps) return true
            if (record.customValues["addToFollowUps"].equals("true", ignoreCase = true)) {
                return true
            }
            val raw = record.rawFieldsJson ?: return false
            return ADD_TO_FOLLOW_UPS_RAW_REGEX.containsMatchIn(raw)
        }

        fun isAppointmentOrWillCome(record: CrmRecord): Boolean {
            val normStatus = record.status.trim().lowercase()
            val normType = record.callType.trim().lowercase()
            return normStatus in APPOINTMENT_WILL_COME_VALUES ||
                normType in APPOINTMENT_WILL_COME_VALUES
        }

        /**
         * Eligible for follow-up ONLY when callType/status contains "will come", "appointment",
         * "follow up", "follow-up", or "rescheduled", OR addToFollowUps is true,
         * OR customValues.manualFollowUp is "true". "Positive" alone does NOT qualify.
         */
        fun isFollowUpEligible(record: CrmRecord): Boolean {
            if (hasAddToFollowUps(record)) return true
            if (record.customValues["manualFollowUp"].equals("true", ignoreCase = true)) {
                return true
            }
            val normStatus = record.status.trim().lowercase()
            val normType = record.callType.trim().lowercase()
            return FOLLOW_UP_KEYWORDS.any { kw ->
                normStatus.contains(kw) || normType.contains(kw)
            }
        }

        fun isExcludedFromFollowUp(record: CrmRecord): Boolean {
            if (record.cancelled || record.isCancelledStatus() || record.followUpDone || record.isClosedBusiness()) {
                return true
            }
            val normStatus = record.status.trim().lowercase()
            return EXCLUDED_STATUS_KEYWORDS.any { normStatus.contains(it) }
        }

        fun followUpCustomerKey(record: CrmRecord): String {
            val phoneKey = FormatUtils.normalizePhoneKey(record.phone)
            if (phoneKey.length >= 7) return "p_$phoneKey"
            val cleanName = record.customerName.trim().lowercase()
            if (cleanName.isBlank() || cleanName in GENERIC_CALLER_NAMES) return ""
            return "n_$cleanName"
        }

        private fun isSupersedingRecord(other: CrmRecord): Boolean {
            if (isFollowUpEligible(other)) return true
            if (other.cancelled || other.isCancelledStatus() || other.isClosedBusiness()) return true
            val normStatus = other.status.trim().lowercase()
            return EXCLUDED_STATUS_KEYWORDS.any { normStatus.contains(it) }
        }

        private fun isStrictlyNewerRecord(other: CrmRecord, target: CrmRecord): Boolean {
            if (other.createdAtMs != target.createdAtMs) {
                return other.createdAtMs > target.createdAtMs
            }
            val otherDate = recordCallDateIso(other)
            val targetDate = recordCallDateIso(target)
            if (otherDate != targetDate) {
                return otherDate > targetDate
            }
            return other.time.trim() > target.time.trim()
        }

        private fun normalizedApptDateIso(record: CrmRecord): String {
            val raw = record.apptDate.trim()
            if (raw.isEmpty()) return ""
            return FormatUtils.normalizeIsoDate(raw).ifBlank { raw.take(10) }
        }

        fun needsFollowUp(record: CrmRecord, today: String = FormatUtils.todayDate()): Boolean {
            if (isExcludedFromFollowUp(record)) return false
            if (!isFollowUpEligible(record)) return false

            val scheduled = normalizedApptDateIso(record)
            return scheduled.isEmpty() || scheduled <= today
        }

        fun needsFollowUp(
            record: CrmRecord,
            allRecords: List<CrmRecord>,
            today: String = FormatUtils.todayDate()
        ): Boolean {
            if (!needsFollowUp(record, today)) return false
            val targetKey = followUpCustomerKey(record)
            if (targetKey.isEmpty()) return true

            val hasNewerSuperseding = allRecords.any { other ->
                if (other === record) return@any false
                if (other.id.isNotBlank() && other.id == record.id) return@any false
                if (!other.customValues[com.example.callcrm.util.CustomerMetaKeys.MERGED_INTO].isNullOrBlank()) {
                    return@any false
                }
                followUpCustomerKey(other) == targetKey &&
                    isStrictlyNewerRecord(other, record) &&
                    isSupersedingRecord(other)
            }
            return !hasNewerSuperseding
        }

        fun dueFollowUps(
            records: List<CrmRecord>,
            allRecords: List<CrmRecord> = records,
            today: String = FormatUtils.todayDate()
        ): List<CrmRecord> {
            return records
                .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
                .filter { needsFollowUp(it, allRecords, today) }
        }

        fun isPreviousDayFollowUp(record: CrmRecord, today: String = FormatUtils.todayDate()): Boolean {
            if (!needsFollowUp(record, today)) return false
            val effectiveDate = normalizedApptDateIso(record)
                .ifBlank { FormatUtils.normalizeIsoDate(record.callDate).ifBlank { record.callDate.trim().take(10) } }
            return effectiveDate.length == 10 && effectiveDate < today
        }

        fun isPreviousDayFollowUp(
            record: CrmRecord,
            allRecords: List<CrmRecord>,
            today: String = FormatUtils.todayDate()
        ): Boolean {
            if (!needsFollowUp(record, allRecords, today)) return false
            val effectiveDate = normalizedApptDateIso(record)
                .ifBlank { FormatUtils.normalizeIsoDate(record.callDate).ifBlank { record.callDate.trim().take(10) } }
            return effectiveDate.length == 10 && effectiveDate < today
        }

        fun isExpiredUncompletedAppointment(
            record: CrmRecord,
            today: String = FormatUtils.todayDate()
        ): Boolean {
            if (record.isCancelledStatus() || record.isClosedBusiness()) return false
            if (record.status.equals("Visited Only", ignoreCase = true)) return false
            val apptStatuses = setOf("will come", "appointment", "rescheduled")
            val isApptOrWillCome = record.status.trim().lowercase() in apptStatuses ||
                record.callType.trim().lowercase() in apptStatuses
            if (!isApptOrWillCome) return false
            val scheduled = record.apptDate.trim().take(10)
            return scheduled.length == 10 && scheduled < today
        }

        fun isTomorrowAppointment(record: CrmRecord, tomorrow: String = FormatUtils.tomorrowDate()): Boolean {
            if (record.isCancelledStatus() || record.isClosedBusiness()) return false
            val apptStatuses = setOf("will come", "appointment", "rescheduled")
            val matchesState = record.status.trim().lowercase() in apptStatuses ||
                record.callType.trim().lowercase() in apptStatuses
            return matchesState && record.apptDate.take(10) == tomorrow
        }
    }
}
