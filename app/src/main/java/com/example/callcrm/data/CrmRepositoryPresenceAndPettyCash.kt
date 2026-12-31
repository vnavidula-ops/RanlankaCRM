package com.example.callcrm.data

import com.example.callcrm.model.AppSettingsState
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.BossCallLogPayload
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmSharedState
import com.example.callcrm.model.CrmUserAccount
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.model.PendingMutation
import com.example.callcrm.model.PettyCashEntry
import com.example.callcrm.model.SyncStatusState
import com.example.callcrm.model.SyncStatusType
import com.example.callcrm.model.TeamMemberDailyLog
import com.example.callcrm.model.TeamMemberPresence
import com.example.callcrm.model.TodayTempRecording
import com.example.callcrm.util.FormatUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

/**
 * Reports the current user's online/offline status & today's active date to `presence_{safeUid}`.
 * Throttles repeated online heartbeats to avoid redundant Firestore writes.
 */
internal suspend fun CrmRepository.reportPresenceImpl(isOnline: Boolean, force: Boolean = false): Result<Unit> =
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
internal suspend fun CrmRepository.refreshTeamPresenceImpl(): Result<List<TeamMemberPresence>> = presenceMutex.withLock {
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
internal suspend fun CrmRepository.addPettyCashEntryImpl(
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

internal fun CrmRepository.canModifyPettyCashEntry(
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
internal suspend fun CrmRepository.updatePettyCashEntryImpl(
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
internal suspend fun CrmRepository.deletePettyCashEntryImpl(entryId: String): Result<Unit> = pettyCashMutex.withLock {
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
internal suspend fun CrmRepository.refreshTodayPettyCashImpl(): Result<List<PettyCashEntry>> = pettyCashMutex.withLock {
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

