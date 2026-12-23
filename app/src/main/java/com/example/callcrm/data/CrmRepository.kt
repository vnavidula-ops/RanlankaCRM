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
import com.example.callcrm.model.SyncStatusState
import com.example.callcrm.model.SyncStatusType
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
    private val authClient = FirebaseAuthRestClient()
    private val storageClient = FirebaseStorageRestClient()
    private val syncMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val authSessionFlow = preferences.authSessionFlow

    private val _sharedState = MutableStateFlow(CrmSharedState())
    val sharedState: StateFlow<CrmSharedState> = _sharedState.asStateFlow()

    private val _syncStatus = MutableStateFlow(SyncStatusState())
    val syncStatus: StateFlow<SyncStatusState> = _syncStatus.asStateFlow()

    private val _isOnline = MutableStateFlow(checkCurrentlyOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    @Volatile
    private var lastUploadedBossCallFingerprint: String = ""
    @Volatile
    private var lastUploadedBossCallAtMillis: Long = 0L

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
                            idToken = token
                        )
                    }
                    preferences.removeMutationsByIds(sentIds)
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
                                        idToken = token
                                    )
                                }
                                preferences.removeMutationsByIds(setOf(single.mutationId))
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
                            restClient.fetchSharedStateRaw(settings.projectId, settings.apiKey, token)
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
                        idToken = token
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
                    idToken = token
                )
            }
            preferences.saveCachedDocumentJson(updatedRaw)
        }
    }

    suspend fun updateSettings(transform: (AppSettingsState) -> AppSettingsState) {
        preferences.updateSettings(transform)
    }

    suspend fun selectNonAdminRole(role: CrmUserRole): Result<Unit> = withContext(scope.coroutineContext) {
        if (role == CrmUserRole.ADMIN) {
            return@withContext Result.failure(IllegalArgumentException("Admin requires password login."))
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
                            activeRole = CrmUserRole.ADMIN,
                            adminVerified = true,
                            adminEmail = cleanEmail,
                            isAccountSignedIn = true,
                            accountEmail = cleanEmail,
                            accountDisplayName = "Admin"
                        )
                    }
                    return@withContext Result.success(CrmUserRole.ADMIN)
                }
                val authAttempt = authClient.signInWithPassword(settings.apiKey, cleanEmail, password)
                if (authAttempt.isSuccess) {
                    val tokens = authAttempt.getOrThrow()
                    preferences.updateAuthSession {
                        it.copy(
                            activeRole = CrmUserRole.ADMIN,
                            adminVerified = true,
                            adminEmail = tokens.email,
                            adminIdToken = tokens.idToken,
                            adminRefreshToken = tokens.refreshToken,
                            adminLocalId = tokens.localId,
                            isAccountSignedIn = true,
                            accountUid = tokens.localId,
                            accountEmail = tokens.email,
                            accountDisplayName = "Admin",
                            accountIdToken = tokens.idToken,
                            accountRefreshToken = tokens.refreshToken
                        )
                    }
                    return@withContext Result.success(CrmUserRole.ADMIN)
                }
                return@withContext Result.failure(
                    IllegalArgumentException("Incorrect initial Admin password. Enter 123 to unlock initial Admin setup.")
                )
            }

            val authRes = authClient.signInWithPassword(settings.apiKey, cleanEmail, password)
            val tokens = authRes.getOrElse { return@withContext Result.failure(it) }
            val resolvedEmail = tokens.email.trim().lowercase().ifBlank { cleanEmail }

            if (resolvedEmail == configuredAdminEmail) {
                preferences.updateAuthSession {
                    it.copy(
                        activeRole = CrmUserRole.ADMIN,
                        adminVerified = true,
                        adminEmail = resolvedEmail,
                        adminIdToken = tokens.idToken,
                        adminRefreshToken = tokens.refreshToken,
                        adminLocalId = tokens.localId,
                        isAccountSignedIn = true,
                        accountUid = tokens.localId,
                        accountEmail = resolvedEmail,
                        accountDisplayName = "Admin",
                        accountIdToken = tokens.idToken,
                        accountRefreshToken = tokens.refreshToken
                    )
                }
                return@withContext Result.success(CrmUserRole.ADMIN)
            }

            val matchedAccount = access.findAccountByEmail(resolvedEmail)
                ?: access.accounts.firstOrNull { tokens.localId.isNotBlank() && it.uid == tokens.localId }

            if (matchedAccount == null) {
                return@withContext Result.failure(
                    SecurityException("This account is not registered in Ran Lanka CRM. Ask Admin to add your email.")
                )
            }
            if (!matchedAccount.active) {
                return@withContext Result.failure(
                    SecurityException("This account has been disabled by Admin. Please contact Admin.")
                )
            }

            val assignedRole = matchedAccount.role
            val isRoleAdmin = assignedRole == CrmUserRole.ADMIN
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
        if (role == CrmUserRole.ADMIN) {
            return@withContext Result.failure(IllegalArgumentException("Create accounts as Boss, Manager, or Staff."))
        }
        if (cleanEmail == adminEmail) {
            return@withContext Result.failure(IllegalArgumentException("That email is already assigned to Admin."))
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
        val allowedLower = access.companies.map { it.lowercase() }.toSet()
        val sanitized = updated.copy(
            email = updated.email.trim().lowercase(),
            displayName = FormatUtils.capitalizeWordsStart(updated.displayName.trim()),
            assignedCompanies = FormatUtils.normalizeRanLankaCompanyList(updated.assignedCompanies, fallbackToDefaults = false)
                .filter { it.lowercase() in allowedLower }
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
        val nextAccounts = access.accounts.filterNot { acc ->
            (acc.uid.isNotBlank() && acc.uid == target) || acc.email.equals(target, ignoreCase = true)
        }
        if (nextAccounts.size == access.accounts.size) {
            return@withContext Result.failure(IllegalArgumentException("Account not found."))
        }
        saveAccessControlConfig(access.copy(accounts = nextAccounts, configured = true))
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
        val adminEmail = accessControl.adminEmail.trim().lowercase()
            .ifBlank { CrmAccessControlConfig.DEFAULT_ADMIN_EMAIL.lowercase() }
        if (session.isAdmin && session.accountEmail.equals(adminEmail, ignoreCase = true)) {
            return
        }
        if (session.isAdmin) return

        val matched = accessControl.findAccountByEmail(session.accountEmail)
            ?: accessControl.accounts.firstOrNull { session.accountUid.isNotBlank() && it.uid == session.accountUid }

        if (matched == null || !matched.active) {
            // Admin disabled or deleted this account — sign out cleanly on this phone.
            signOutAccount()
            return
        }
        if (matched.role != session.activeRole ||
            (matched.displayName.isNotBlank() && matched.displayName != session.accountDisplayName)
        ) {
            preferences.updateAuthSession { cur ->
                cur.copy(
                    activeRole = matched.role,
                    adminVerified = matched.role == CrmUserRole.ADMIN,
                    accountDisplayName = matched.displayName.ifBlank { cur.accountDisplayName }
                )
            }
        }
    }

    suspend fun signInAdmin(email: String, password: String): Result<Unit> = withContext(scope.coroutineContext) {
        val cleanEmail = email.trim().ifBlank { sharedState.value.accessControl.adminEmail }
        val res = signInWithAccount(cleanEmail, password)
        val role = res.getOrElse { return@withContext Result.failure(it) }
        if (role != CrmUserRole.ADMIN) {
            return@withContext Result.failure(
                SecurityException("This account has the ${role.displayName} role. Admin access requires an Admin account.")
            )
        }
        Result.success(Unit)
    }

    suspend fun changeAdminPassword(
        adminEmailInput: String,
        currentPassword: String,
        newPassword: String
    ): Result<Unit> = withContext(scope.coroutineContext) {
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
                activeRole = CrmUserRole.ADMIN,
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
        val isAuthorizedCompany = activeRole == CrmUserRole.ADMIN || allowedCompanies.any { allowed ->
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
                        idToken = token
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
                    idToken = token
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
        val trimmed = calls
            .sortedByDescending { it.timestampMillis }
            .take(120)
        val ownerUid = session.effectiveUid()
        val fingerprint = buildString {
            append(ownerUid).append('|').append(trimmed.size).append('|')
            trimmed.take(5).forEach {
                append(it.id).append(':').append(it.timestampMillis).append(':').append(it.durationSeconds).append(';')
            }
        }
        val now = System.currentTimeMillis()
        if (!force && fingerprint == lastUploadedBossCallFingerprint && (now - lastUploadedBossCallAtMillis) < 120_000L) {
            return@withLock Result.success(trimmed.size)
        }
        return@withLock runCatching {
            val payload = BossCallLogPayload(
                ownerName = session.effectiveDisplayName.ifBlank { "Boss" },
                ownerEmail = session.displayEmail,
                ownerUid = ownerUid,
                lastSyncedAt = "${FormatUtils.todayDate()} ${FormatUtils.currentTimeHm()}",
                lastSyncedMillis = now,
                calls = trimmed
            )
            val updatedRaw = withFirestoreAuthRetry { token ->
                restClient.patchBossCallLogsSafely(
                    projectId = settings.projectId,
                    apiKey = settings.apiKey,
                    payload = payload,
                    idToken = token
                )
            }
            preferences.saveCachedDocumentJson(updatedRaw)
            lastUploadedBossCallFingerprint = fingerprint
            lastUploadedBossCallAtMillis = now
            trimmed.size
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
