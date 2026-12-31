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

internal suspend fun CrmRepository.savePhotoClosedBusinessImpl(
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

    val duplicate = CrmRepository.findDuplicateClosedBusiness(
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

internal suspend fun CrmRepository.loadAuthorizedRecordPhotoImpl(record: CrmRecord): Result<ByteArray> {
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

internal suspend fun CrmRepository.uploadAndAttachCallRecordingImpl(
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

internal suspend fun CrmRepository.loadAuthorizedCallRecordingImpl(record: CrmRecord): Result<Pair<ByteArray, String>> {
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

internal suspend fun CrmRepository.loadAuthorizedTempRecordingFileImpl(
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
internal suspend fun CrmRepository.syncOwnTodayTempRecordingsImpl(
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
internal suspend fun CrmRepository.refreshTodayTeamTempRecordingsImpl(): Result<List<TodayTempRecording>> =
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
internal suspend fun CrmRepository.syncOwnDailyCallLogAndRecordingsImpl(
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
internal suspend fun CrmRepository.refreshTeamDailyLogsImpl(): Result<List<TeamMemberDailyLog>> = dailyLogMutex.withLock {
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


internal suspend fun CrmRepository.uploadBossCallLogsImpl(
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

