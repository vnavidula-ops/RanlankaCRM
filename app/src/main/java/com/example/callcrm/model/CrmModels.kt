package com.example.callcrm.model

import com.example.callcrm.ui.theme.ThemeMode

data class CrmRecord(
    val id: String,
    val callDate: String = "",
    val time: String = "",
    val company: String = "",
    val customerName: String = "",
    val phone: String = "",
    val location: String = "",
    val callType: String = "",
    val status: String = "Pending",
    val branch: String = "",
    val apptDate: String = "",
    val apptTime: String = "",
    val callDuration: String = "",
    val note: String = "",
    val nic: String = "",
    val showroom: String = "",
    val weightGrams: Double = 0.0,
    val ratePerGram: Double = 0.0,
    val dealValue: Double = 0.0,
    val detailsShared: Boolean = false,
    val followUpDone: Boolean = false,
    val addToFollowUps: Boolean = false,
    val isWalkIn: Boolean = false,
    val cancelled: Boolean = false,
    val cancelReason: String = "",
    val manualRegular: Boolean = false,
    val createdById: String = "android_app",
    val createdByName: String = "Android App",
    val source: String = "android",
    val createdAtMs: Long = 0L,
    val customValues: Map<String, String> = emptyMap(),
    /** Raw Firestore mapValue.fields JSON string preserved from server so extra web fields are never lost. */
    val rawFieldsJson: String? = null
) {
    fun isClosedBusiness(): Boolean {
        val s = status.trim().lowercase()
        return s == "closed" || s == "business closed" || s == "closed business"
    }

    fun isCancelledStatus(): Boolean {
        val s = status.trim().lowercase()
        return cancelled || s == "cancelled" || s == "appointment cancelled"
    }
}

data class CrmWebSettings(
    val companies: List<String> = DEFAULT_COMPANIES,
    val callTypes: List<String> = STRICT_CALL_TYPES,
    val statuses: List<String> = DEFAULT_STATUSES,
    val branches: List<String> = DEFAULT_BRANCHES
) {
    companion object {
        val DEFAULT_COMPANIES = listOf(
            "Cash My Gold (CMG)",
            "Jewell Exchange (JE)",
            "Ran Lanka - Mount Lavinia (RNLMLV)",
            "Ran Lanka - Nawala (RNLNWL)",
            "Cash For Gold (C4G)",
            "Gold Brothers (GB)",
            "3CX"
        )
        val CALL_TYPES = listOf(
            "Positive / Price asking",
            "Appointment",
            "Watch",
            "Silver",
            "Coin Buy",
            "Coin Sell",
            "Broken Jewellery",
            "Jewellery Availability Check",
            "Long distance",
            "Money ex",
            "Testing report",
            "Wrong",
            "Gem",
            "Pawn",
            "Diamond only"
        )
        val STRICT_CALL_TYPES = CALL_TYPES
        val DEFAULT_STATUSES = listOf(
            "Price asking",
            "Positive",
            "Will Come",
            "Appointment",
            "Watch",
            "Silver",
            "Coin Buy",
            "Coin Sell",
            "Broken Jewellery",
            "Jewellery Availability Check",
            "Visited Only",
            "Business Closed",
            "Without Call Visit",
            "Not Visited / Not Answer",
            "No Answer - Completed",
            "Not Interested",
            "Appointment Cancelled",
            "Rescheduled",
            "Follow-Up",
            "Long distance",
            "Money ex",
            "Testing report",
            "Wrong",
            "Gem",
            "Pawn",
            "Diamond only"
        )
        val DEFAULT_BRANCHES = listOf(
            "Nawala",
            "Mount Lavinia"
        )
        val SHOWROOM_BRANCHES = listOf(
            "Nawala",
            "Mount Lavinia"
        )

        val POSITIVE_CALL_TYPES = setOf(
            "coin buy",
            "coin_buy",
            "buy coin",
            "coins buy",
            "coin sell",
            "coin_sell",
            "sell coin",
            "coins sell",
            "coin customer",
            "appointment",
            "will come",
            "positive / appointment",
            "positive / price asking",
            "positive/price asking",
            "price asking",
            "price asking only",
            "positive",
            "location asking",
            "location_asking",
            "gold juwellary buy",
            "gold jewellery buy"
        )

        val ENQUIRY_CALL_TYPES = setOf(
            "jewellery availability check",
            "jewelry availability check",
            "juweleary availability chek",
            "jewellery_availability_check",
            "availability check",
            "gem",
            "gems",
            "gemstone",
            "watch",
            "watches",
            "silver",
            "silver rate",
            "silver inquiry",
            "diamond",
            "diamond only",
            "diamond_only"
        )

        val NEGATIVE_CALL_TYPES = setOf(
            "long distance",
            "long_distance",
            "longdistance",
            "outstation",
            "money ex",
            "money exchange",
            "moneyex",
            "money_ex",
            "currency exchange",
            "pawn",
            "pwn",
            "pawning",
            "other",
            "testing report",
            "testing_report",
            "testing",
            "test report",
            "carat check",
            "assay",
            "wrong",
            "wrong number",
            "wrong_number",
            "mistake",
            "broken jewellery",
            "broken jewelry",
            "broken juwellary",
            "broken_jewellery",
            "not interested",
            "pending",
            "cancelled",
            "appointment cancelled",
            "no answer - completed",
            "not visited / not answer",
            "not visited",
            "not answer",
            "no answer"
        )
    }
}

enum class CustomerHistoryTag {
    NONE,
    NEW_CALLER,
    REGULAR_CALLER,
    NEW_CUSTOMER,
    REGULAR_CUSTOMER
}

enum class CustomFieldTarget {
    CALL_ENTRY,
    WALKIN_FORM,
    CLOSE_DEAL_FORM,
    BOTH,
    ALL;

    fun matches(formTarget: CustomFieldTarget): Boolean {
        return when (this) {
            ALL -> true
            BOTH -> formTarget == CALL_ENTRY || formTarget == WALKIN_FORM
            else -> this == formTarget
        }
    }

    companion object {
        fun fromRaw(raw: String): CustomFieldTarget {
            return when (raw.trim().lowercase()) {
                "call_entry", "call", "call_form" -> CALL_ENTRY
                "walkin_form", "walkin", "walk_in" -> WALKIN_FORM
                "close_deal_form", "close_deal", "deal" -> CLOSE_DEAL_FORM
                "both" -> BOTH
                "all" -> ALL
                else -> ALL
            }
        }
    }
}

data class CustomFieldConfig(
    val key: String,
    val label: String,
    val type: String = "text",
    val target: CustomFieldTarget = CustomFieldTarget.ALL,
    val options: List<String> = emptyList(),
    val required: Boolean = false,
    val placeholder: String = ""
)

enum class CrmUserRole(val displayName: String, val badgeEmoji: String) {
    SUPER_ADMIN("Super Admin", "🛡️"),
    ADMIN("Admin", "👑"),
    BOSS("Boss", "💎"),
    MANAGER("Manager", "📋"),
    STAFF("Staff", "🎧");

    val isAdminOrAbove: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN
}

data class CrmUserAccount(
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: CrmUserRole = CrmUserRole.STAFF,
    val assignedCompanies: List<String> = emptyList(),
    /** Emails of other team members (e.g. Boss/Admin) whose raw daily call logs & temp recordings this user can view. Managed only by Super Admin. */
    val viewableCallLogEmails: List<String> = emptyList(),
    /** Explicit permission granted ONLY by Super Admin allowing a selected Admin/Boss/Manager to view full All Summary, Staff Performance & Company Performance. */
    val canViewAllSummary: Boolean = false,
    val active: Boolean = true,
    val createdAt: String = ""
)

data class CrmAccessControlConfig(
    val companies: List<String> = DEFAULT_COMPANIES_CONFIG,
    val bossCompanies: List<String> = DEFAULT_COMPANIES_CONFIG,
    val managerCompanies: List<String> = DEFAULT_COMPANIES_CONFIG,
    val staffCompanies: List<String> = DEFAULT_COMPANIES_CONFIG,
    val adminEmail: String = DEFAULT_ADMIN_EMAIL,
    val adminPasswordChanged: Boolean = false,
    val configured: Boolean = false,
    val companiesSchemaVersion: Int = 0,
    val accounts: List<CrmUserAccount> = emptyList()
) {
    fun companiesForRole(role: CrmUserRole): List<String> = when (role) {
        CrmUserRole.SUPER_ADMIN, CrmUserRole.ADMIN -> companies
        CrmUserRole.BOSS -> bossCompanies.filter { b -> companies.any { it.equals(b, ignoreCase = true) } }
        CrmUserRole.MANAGER -> managerCompanies.filter { m -> companies.any { it.equals(m, ignoreCase = true) } }
        CrmUserRole.STAFF -> staffCompanies.filter { s -> companies.any { it.equals(s, ignoreCase = true) } }
    }

    fun findAccountByEmail(email: String): CrmUserAccount? {
        val clean = email.trim()
        if (clean.isEmpty()) return null
        return accounts.firstOrNull { it.email.equals(clean, ignoreCase = true) }
    }

    fun findAccountForSession(session: AuthSessionState): CrmUserAccount? {
        return findAccountByEmail(session.accountEmail)
            ?: accounts.firstOrNull { session.accountUid.isNotBlank() && it.uid == session.accountUid }
    }

    fun assignedCallLogTargetEmailsForSession(session: AuthSessionState): Set<String> {
        if (!session.isSignedIn || session.isSuperAdmin) return emptySet()
        val matched = findAccountForSession(session) ?: return emptySet()
        if (!matched.active) return emptySet()
        return matched.viewableCallLogEmails
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() && !it.equals(matched.email, ignoreCase = true) }
            .toSet()
    }

    fun canViewAnyAssignedCallLogs(session: AuthSessionState): Boolean {
        return session.isSuperAdmin || assignedCallLogTargetEmailsForSession(session).isNotEmpty()
    }

    fun canSessionViewMemberLog(
        session: AuthSessionState,
        targetOwnerEmail: String,
        targetOwnerUid: String = ""
    ): Boolean {
        if (!session.isSignedIn) return false
        if (session.isSuperAdmin) return true
        val allowedEmails = assignedCallLogTargetEmailsForSession(session)
        if (allowedEmails.isEmpty()) return false
        val cleanEmail = targetOwnerEmail.trim().lowercase()
        if (cleanEmail.isNotBlank() && cleanEmail in allowedEmails) return true
        if (targetOwnerUid.isNotBlank()) {
            val allowedUids = accounts
                .filter { it.email.trim().lowercase() in allowedEmails && it.uid.isNotBlank() }
                .map { it.uid.trim() }
                .toSet()
            if (targetOwnerUid.trim() in allowedUids) return true
        }
        return false
    }

    fun isManagerialSession(session: AuthSessionState): Boolean {
        if (!session.isSignedIn) return false
        return session.effectiveRole in setOf(
            CrmUserRole.SUPER_ADMIN,
            CrmUserRole.ADMIN,
            CrmUserRole.BOSS,
            CrmUserRole.MANAGER
        )
    }

    fun canSessionViewAllSummary(session: AuthSessionState): Boolean {
        if (!session.isSignedIn) return false
        if (session.isSuperAdmin) return true
        val matched = findAccountForSession(session) ?: return false
        return matched.active && matched.canViewAllSummary
    }

    fun companiesForSession(session: AuthSessionState): List<String> {
        val role = session.effectiveRole
        if (role.isAdminOrAbove) return companies
        val matched = findAccountForSession(session)
        val custom = matched?.assignedCompanies.orEmpty()
            .filter { c -> companies.any { it.equals(c, ignoreCase = true) } }
        return custom.ifEmpty { companiesForRole(role) }
    }

    companion object {
        const val DEFAULT_ADMIN_EMAIL = "admin@ranlankacrm.com"
        const val CURRENT_COMPANIES_SCHEMA_VERSION = 2
        val DEFAULT_COMPANIES_CONFIG = listOf(
            "Cash My Gold (CMG)",
            "Jewell Exchange (JE)",
            "Ran Lanka - Mount Lavinia (RNLMLV)",
            "Ran Lanka - Nawala (RNLNWL)",
            "Cash For Gold (C4G)",
            "Gold Brothers (GB)",
            "3CX"
        )
    }
}

data class AuthSessionState(
    val activeRole: CrmUserRole = CrmUserRole.STAFF,
    val adminVerified: Boolean = false,
    val adminEmail: String = CrmAccessControlConfig.DEFAULT_ADMIN_EMAIL,
    val adminIdToken: String = "",
    val adminRefreshToken: String = "",
    val adminLocalId: String = "",
    val deviceUid: String = "",
    val isAccountSignedIn: Boolean = false,
    val accountUid: String = "",
    val accountEmail: String = "",
    val accountDisplayName: String = "",
    val accountIdToken: String = "",
    val accountRefreshToken: String = ""
) {
    val effectiveRole: CrmUserRole
        get() = if (activeRole.isAdminOrAbove && !adminVerified) CrmUserRole.STAFF else activeRole

    val isSuperAdmin: Boolean
        get() = effectiveRole == CrmUserRole.SUPER_ADMIN

    val isAdmin: Boolean
        get() = effectiveRole.isAdminOrAbove

    val canEditDataDestination: Boolean
        get() = isSuperAdmin

    val isSignedIn: Boolean
        get() = adminVerified || isAccountSignedIn

    val displayEmail: String
        get() = when {
            isAdmin && accountEmail.isNotBlank() -> accountEmail
            isAdmin && adminEmail.isNotBlank() -> adminEmail
            accountEmail.isNotBlank() -> accountEmail
            else -> ""
        }

    val effectiveDisplayName: String
        get() = when {
            accountDisplayName.isNotBlank() -> accountDisplayName
            isSuperAdmin -> adminEmail.substringBefore('@').ifBlank { "Super Admin" }
            isAdmin -> adminEmail.substringBefore('@').ifBlank { "Admin" }
            else -> effectiveRole.displayName
        }

    fun effectiveUid(): String = when {
        isAdmin && adminLocalId.isNotBlank() -> adminLocalId
        isAccountSignedIn && accountUid.isNotBlank() -> accountUid
        deviceUid.isNotBlank() -> "${effectiveRole.name.lowercase()}_$deviceUid"
        else -> "android_${effectiveRole.name.lowercase()}"
    }
}

data class BossCallLogPayload(
    val ownerName: String = "",
    val ownerEmail: String = "",
    val ownerUid: String = "",
    val lastSyncedAt: String = "",
    val lastSyncedMillis: Long = 0L,
    val calls: List<DeviceCallLogEntry> = emptyList()
)

data class CrmSharedState(
    val records: List<CrmRecord> = emptyList(),
    val settings: CrmWebSettings = CrmWebSettings(),
    val accessControl: CrmAccessControlConfig = CrmAccessControlConfig(),
    val customFieldsConfig: List<CustomFieldConfig> = emptyList(),
    val bossCallLogs: BossCallLogPayload = BossCallLogPayload(),
    val updateTime: String = "",
    val pendingRecordIds: Set<String> = emptySet()
)

data class MemberNumber(
    val name: String,
    val phone: String
)

data class LeadSourceItem(
    val id: String,
    val label: String,
    val enabled: Boolean = true,
    val order: Int = 0
)

data class ReminderSlot(
    val id: String,
    val label: String,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true
)

data class AppSettingsState(
    val projectId: String = DEFAULT_PROJECT_ID,
    val apiKey: String = DEFAULT_API_KEY,
    val firestoreCollection: String = DEFAULT_FIRESTORE_COLLECTION,
    val firestoreStateDoc: String = DEFAULT_FIRESTORE_STATE_DOC,
    val firestoreListCollection: String = DEFAULT_FIRESTORE_LIST_COLLECTION,
    val customServerEnabled: Boolean = false,
    val customServerUrl: String = "",
    val customServerToken: String = "",
    val autoSyncEnabled: Boolean = true,
    val remindersEnabled: Boolean = true,
    val morningReminderHour: Int = 9,
    val morningReminderMinute: Int = 0,
    val reminderSlots: List<ReminderSlot> = DEFAULT_REMINDER_SLOTS,
    val reminderIncludeOverdue: Boolean = true,
    val reminderSkipSundays: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val callMonitorEnabled: Boolean = true,
    val permissionsPromptCompleted: Boolean = false,
    val batteryPromptShown: Boolean = false,
    val showAllCallLogs: Boolean = false,
    val memberNumbers: List<MemberNumber> = emptyList(),
    val autoCheckUpdates: Boolean = true,
    val githubRepo: String = DEFAULT_GITHUB_REPO,
    val sim1Enabled: Boolean = true,
    val sim2Enabled: Boolean = true,
    val sim1Company: String = DEFAULT_SIM1_COMPANY,
    val sim2Company: String = DEFAULT_SIM2_COMPANY,
    val shareBossCallLogs: Boolean = true,
    val leadSources: List<LeadSourceItem> = emptyList(),
    val recordingsFolderUri: String = "",
    val recordingNoticeAccepted: Boolean = false,
    val overlayPopupEnabled: Boolean = true,
    val dailyTargetLkr: Double = 2_000_000.0,
    val monthlyTargetLkr: Double = 50_000_000.0
) {
    companion object {
        const val DEFAULT_PROJECT_ID = "call-and-visit-crm"
        const val DEFAULT_API_KEY = "AIzaSyCquC3ea0EasrjjrxxCKtmSDP7Gbj9r-Kk"
        const val DEFAULT_FIRESTORE_COLLECTION = "crm_records"
        const val DEFAULT_FIRESTORE_STATE_DOC = "shared_state"
        const val DEFAULT_FIRESTORE_LIST_COLLECTION = "crm_records_list"
        const val DEFAULT_GITHUB_REPO = "vnavidula-ops/RanlankaCRM"
        const val DEFAULT_SIM1_COMPANY = "CMG"
        const val DEFAULT_SIM2_COMPANY = "JE"
        val DEFAULT_REMINDER_SLOTS = listOf(
            ReminderSlot("slot_1", "Morning", 9, 0, true),
            ReminderSlot("slot_2", "Midday", 13, 0, true),
            ReminderSlot("slot_3", "Afternoon", 14, 0, true)
        )
    }
}

enum class SyncStatusType {
    IDLE,
    SYNCING,
    LIVE_SYNCED,
    OFFLINE_QUEUED,
    ERROR
}

data class SyncStatusState(
    val type: SyncStatusType = SyncStatusType.IDLE,
    val pendingQueueCount: Int = 0,
    val lastSyncedAt: String = "",
    val errorMessage: String? = null
)

data class CapturedCall(
    val callLogId: String = "",
    val customerName: String = "",
    val phone: String = "",
    val direction: String = "Incoming",
    val callDate: String = "",
    val time: String = "",
    val callDuration: String = "",
    val simSlot: Int = -1, // 0 -> SIM 1 (CMG), 1 -> SIM 2 (JE), -1 -> Unknown
    val simCompanyHint: String = "", // "CMG", "JE", or "3CX"
    val source: String = "android",
    val nameSource: String = "", // "", "Contact", "Truecaller", "CRM", "WhatsApp", "3CX"
    val callSource: String = "", // "", "WhatsApp", "3CX"
    val calls: List<CallAttempt> = emptyList(),
    val recordingStorageBucket: String = "",
    val recordingStoragePath: String = "",
    val recordingName: String = "",
    val recordingMimeType: String = "",
    val recordingSizeBytes: Long = 0L
)

data class CallAttempt(
    val id: String,
    val direction: String,
    val durationText: String,
    val durationSeconds: Long,
    val timestampMillis: Long,
    val callDate: String,
    val time: String,
    val simSlot: Int = -1,
    val simCompanyHint: String = "",
    val callSource: String = "" // "", "WhatsApp", "3CX"
)

data class VoipCallLogEntry(
    val id: String,
    val appSource: String, // "WhatsApp" or "3CX"
    val name: String = "",
    val phone: String = "",
    val direction: String = "Incoming",
    val durationSeconds: Long = 0L,
    val timestampMillis: Long,
    val callDate: String,
    val time: String
)

data class DeviceCallLogEntry(
    val id: String,
    val name: String,
    val phone: String,
    /** Direction of the LAST call with this number (Incoming / Outgoing / Missed / etc.). */
    val direction: String,
    /** Today's total duration sum for this customer/number. */
    val durationText: String,
    val durationSeconds: Long,
    val timestampMillis: Long,
    val callDate: String,
    val time: String,
    val callCount: Int = 1,
    val calls: List<CallAttempt> = emptyList(),
    val simSlot: Int = -1,
    val simCompanyHint: String = "",
    val nameSource: String = "", // "", "Contact", "Truecaller", "CRM", "WhatsApp", "3CX"
    val callSource: String = "", // "", "WhatsApp", "3CX"
    val isInCrm: Boolean = false,
    val isSavedOnCallDate: Boolean = false,
    val isPendingSync: Boolean = false,
    val isClosedCustomer: Boolean = false,
    val isNewCustomer: Boolean = false,
    val isRegularCustomer: Boolean = false,
    val isRegularCaller: Boolean = false,
    val recordingStorageBucket: String = "",
    val recordingStoragePath: String = "",
    val recordingName: String = "",
    val recordingMimeType: String = "",
    val recordingSizeBytes: Long = 0L,
    val recordingTimestampMillis: Long = 0L
)

data class CallRecordingFile(
    val uriString: String,
    val filePath: String? = null,
    val displayName: String,
    val dateAddedMillis: Long,
    val durationMillis: Long = 0L
)

data class TodayTempRecording(
    val id: String = "",
    val callDate: String = "",
    val time: String = "",
    val ownerUid: String = "",
    val ownerEmail: String = "",
    val ownerName: String = "",
    val ownerRole: String = "",
    val customerName: String = "",
    val phone: String = "",
    val company: String = "",
    val direction: String = "Incoming",
    val durationText: String = "",
    val storageBucket: String = "",
    val storagePath: String = "",
    val fileName: String = "",
    val mimeType: String = "",
    val sizeBytes: Long = 0L,
    val uploadedAtMs: Long = 0L
)

data class TeamDailyCallEntry(
    val id: String = "",
    val name: String = "",
    val phone: String = "",
    val direction: String = "Incoming",
    val callDate: String = "",
    val time: String = "",
    val durationSeconds: Long = 0L,
    val durationText: String = "",
    val timestampMillis: Long = 0L,
    val simSlot: Int = -1,
    val simCompanyHint: String = "",
    val callSource: String = "",
    val isSaved: Boolean = false,
    val recordingStorageBucket: String = "",
    val recordingStoragePath: String = "",
    val recordingName: String = "",
    val recordingMimeType: String = "",
    val recordingSizeBytes: Long = 0L,
    val recordingTimestampMillis: Long = 0L
)

data class TeamMemberDailyLog(
    val ownerUid: String = "",
    val ownerName: String = "",
    val ownerEmail: String = "",
    val ownerRole: String = "",
    val logDate: String = "",
    val totalRawCalls: Int = 0,
    val savedCallsCount: Int = 0,
    val notSavedCallsCount: Int = 0,
    val recordingsCount: Int = 0,
    val lastSyncedAt: String = "",
    val lastSyncedMillis: Long = 0L,
    val calls: List<TeamDailyCallEntry> = emptyList()
)

data class TeamMemberPresence(
    val ownerUid: String = "",
    val ownerEmail: String = "",
    val ownerName: String = "",
    val ownerRole: String = "",
    val isOnline: Boolean = false,
    val lastDate: String = "",
    val firstOnlineAtToday: String = "",
    val lastOnlineAtToday: String = "",
    val lastOfflineAtToday: String = "",
    val lastHeartbeatMillis: Long = 0L,
    val activeDates: List<String> = emptyList()
) {
    /** Returns true if online flag is set and heartbeat was seen within the last 10 minutes. */
    fun isEffectivelyOnline(nowMillis: Long = System.currentTimeMillis(), today: String = ""): Boolean {
        if (!isOnline) return false
        if (today.isNotBlank() && lastDate.isNotBlank() && lastDate != today) return false
        return lastHeartbeatMillis <= 0L || (nowMillis - lastHeartbeatMillis) <= 10 * 60 * 1000L
    }

    /** Count of unique active dates in a given month prefix (`YYYY-MM`). */
    fun monthlyActiveDaysCount(monthPrefix: String): Int {
        if (monthPrefix.isBlank()) return activeDates.distinct().size
        return activeDates.asSequence()
            .map { it.trim() }
            .filter { it.startsWith(monthPrefix) }
            .distinct()
            .count()
    }
}

data class PettyCashEntry(
    val id: String = "",
    val date: String = "",
    val time: String = "",
    /** "EXPENSE" or "DEPOSIT" */
    val type: String = TYPE_EXPENSE,
    val amountLkr: Double = 0.0,
    val company: String = "",
    val branch: String = "",
    val description: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val ownerEmail: String = "",
    val ownerRole: String = "",
    val createdAtMs: Long = 0L
) {
    val isDeposit: Boolean
        get() = type.equals(TYPE_DEPOSIT, ignoreCase = true)

    val isExpense: Boolean
        get() = !isDeposit

    companion object {
        const val TYPE_EXPENSE = "EXPENSE"
        const val TYPE_DEPOSIT = "DEPOSIT"
    }
}

sealed class PendingMutation(
    val mutationId: String,
    val createdAtMillis: Long
) {
    class AddRecord(
        mutationId: String,
        createdAtMillis: Long,
        val record: CrmRecord
    ) : PendingMutation(mutationId, createdAtMillis)

    class OverlayRecord(
        mutationId: String,
        createdAtMillis: Long,
        val recordId: String,
        val overlayFields: Map<String, Any?>,
        val customValuesOverlay: Map<String, String>? = null
    ) : PendingMutation(mutationId, createdAtMillis)
}
