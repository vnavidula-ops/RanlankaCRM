package com.example.callcrm.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.callcrm.model.AppSettingsState
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmSharedState
import com.example.callcrm.model.CustomerHistoryTag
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

class CrmRepository(private val context: Context) {

    val preferences = AppPreferences(context)
    private val restClient = FirestoreRestClient()
    private val syncMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _sharedState = MutableStateFlow(CrmSharedState())
    val sharedState: StateFlow<CrmSharedState> = _sharedState.asStateFlow()

    private val _syncStatus = MutableStateFlow(SyncStatusState())
    val syncStatus: StateFlow<SyncStatusState> = _syncStatus.asStateFlow()

    private val _isOnline = MutableStateFlow(checkCurrentlyOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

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
                    val res = restClient.applyMutationsSafely(
                        projectId = settings.projectId,
                        apiKey = settings.apiKey,
                        mutations = queue
                    )
                    preferences.removeMutationsByIds(sentIds)
                    res
                } catch (batchErr: FirestoreRestException) {
                    if (queue.size > 1 && !batchErr.isPreconditionConflict && batchErr.code in 400..499) {
                        var latestRaw: String? = null
                        var firstErr: FirestoreRestException? = null
                        for (single in queue) {
                            try {
                                val res = restClient.applyMutationsSafely(
                                    projectId = settings.projectId,
                                    apiKey = settings.apiKey,
                                    mutations = listOf(single)
                                )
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
                        latestRaw ?: restClient.fetchSharedStateRaw(settings.projectId, settings.apiKey)
                    } else {
                        throw batchErr
                    }
                }
            } else {
                restClient.fetchSharedStateRaw(
                    projectId = settings.projectId,
                    apiKey = settings.apiKey
                )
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
        val mutation = PendingMutation.AddRecord(
            mutationId = UUID.randomUUID().toString(),
            createdAtMillis = System.currentTimeMillis(),
            record = record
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
            val updatedRaw = restClient.applyMutationsSafely(
                projectId = settings.projectId,
                apiKey = settings.apiKey,
                mutations = mutations
            )
            preferences.saveCachedDocumentJson(updatedRaw)
        }
    }

    suspend fun updateSettings(transform: (AppSettingsState) -> AppSettingsState) {
        preferences.updateSettings(transform)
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
        data class CustomerHistoryInfo(
            val tag: CustomerHistoryTag = CustomerHistoryTag.NONE,
            val priorRecordCount: Int = 0,
            val closedDealCount: Int = 0,
            val savedOnTargetDate: Boolean = false
        )

        /**
         * Customers who closed 2 or more businesses (came back and closed again)
         * are marked as "Regular Customer". 1 closed business = "New Customer".
         */
        fun regularPhoneKeys(records: List<CrmRecord>): Set<String> {
            return records
                .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
                .filter { it.isClosedBusiness() }
                .map { FormatUtils.normalizePhoneKey(it.phone) }
                .filter { it.isNotEmpty() }
                .groupingBy { it }
                .eachCount()
                .filterValues { it >= 2 }
                .keys
        }

        fun newCustomerPhoneKeys(records: List<CrmRecord>): Set<String> {
            return records
                .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
                .filter { it.isClosedBusiness() }
                .map { FormatUtils.normalizePhoneKey(it.phone) }
                .filter { it.isNotEmpty() }
                .groupingBy { it }
                .eachCount()
                .filterValues { it == 1 }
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
            val closedCount = matching.count { it.isClosedBusiness() }
            val targetDay = FormatUtils.normalizeIsoDate(targetDate).ifBlank { FormatUtils.todayDate() }
            val savedOnDate = matching.any { recordCallDateIso(it) == targetDay }
            val distinctDates = matching
                .mapNotNull { recordCallDateIso(it).takeIf { d -> d.length == 10 } }
                .distinct()

            val tag = when {
                closedCount >= 2 -> CustomerHistoryTag.REGULAR_CUSTOMER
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

        private val FOLLOW_UP_VALUES = setOf(
            "positive",
            "appointment",
            "will come",
            "rescheduled",
            "follow-up",
            "follow up"
        )

        private val APPOINTMENT_WILL_COME_VALUES = setOf(
            "appointment",
            "will come",
            "rescheduled"
        )

        private val COMPLETED_OR_TERMINAL_STATUSES = setOf(
            "visited only",
            "without call visit",
            "not visited / not answer",
            "not visited",
            "not answer",
            "not interested",
            "no answer - completed",
            "no answer"
        )

        fun isAppointmentOrWillCome(record: CrmRecord): Boolean {
            val normStatus = record.status.trim().lowercase()
            val normType = record.callType.trim().lowercase()
            return normStatus in APPOINTMENT_WILL_COME_VALUES ||
                normType in APPOINTMENT_WILL_COME_VALUES
        }

        /**
         * Only show a call in Follow-Ups when it is Positive / Appointment / Will Come / Rescheduled
         * (or explicitly marked for follow-up via manualFollowUp) — NEVER every Pending/unclosed call.
         */
        fun isFollowUpEligible(record: CrmRecord): Boolean {
            if (record.customValues["manualFollowUp"].equals("true", ignoreCase = true)) {
                return true
            }
            val normStatus = record.status.trim().lowercase()
            val normType = record.callType.trim().lowercase()
            return normStatus in FOLLOW_UP_VALUES || normType in FOLLOW_UP_VALUES
        }

        fun needsFollowUp(record: CrmRecord, today: String = FormatUtils.todayDate()): Boolean {
            if (record.isCancelledStatus() || record.followUpDone || record.isClosedBusiness()) return false
            val normStatus = record.status.trim().lowercase()
            if (normStatus in COMPLETED_OR_TERMINAL_STATUSES) return false

            if (!isFollowUpEligible(record)) return false

            // Keep both today's AND previous days' uncompleted follow-ups visible until resolved,
            // while keeping future scheduled dates hidden until that date arrives.
            val scheduled = record.apptDate.trim().take(10)
            return scheduled.isEmpty() || scheduled <= today
        }

        fun isPreviousDayFollowUp(record: CrmRecord, today: String = FormatUtils.todayDate()): Boolean {
            if (!needsFollowUp(record, today)) return false
            val effectiveDate = record.apptDate.trim().take(10).ifBlank { record.callDate.trim().take(10) }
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
