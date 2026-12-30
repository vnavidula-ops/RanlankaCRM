package com.example.callcrm.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.callcrm.model.AppSettingsState
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.model.LeadSourceItem
import com.example.callcrm.model.MemberNumber
import com.example.callcrm.model.PendingMutation
import com.example.callcrm.model.ReminderSlot
import com.example.callcrm.model.VoipCallLogEntry
import com.example.callcrm.ui.theme.ThemeMode
import com.example.callcrm.util.DefaultLeadSources
import com.example.callcrm.util.FormatUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.callCrmDataStore: DataStore<Preferences> by preferencesDataStore(name = "callcrm_prefs")

class AppPreferences(private val context: Context) {

    private object Keys {
        val PROJECT_ID = stringPreferencesKey("project_id")
        val API_KEY = stringPreferencesKey("api_key")
        val FIRESTORE_COLLECTION = stringPreferencesKey("firestore_collection")
        val FIRESTORE_STATE_DOC = stringPreferencesKey("firestore_state_doc")
        val FIRESTORE_LIST_COLLECTION = stringPreferencesKey("firestore_list_collection")
        val CUSTOM_SERVER_ENABLED = booleanPreferencesKey("custom_server_enabled")
        val CUSTOM_SERVER_URL = stringPreferencesKey("custom_server_url")
        val CUSTOM_SERVER_TOKEN = stringPreferencesKey("custom_server_token")
        val AUTO_SYNC = booleanPreferencesKey("auto_sync")
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val MORNING_HOUR = intPreferencesKey("morning_hour")
        val MORNING_MINUTE = intPreferencesKey("morning_minute")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CALL_MONITOR_ENABLED = booleanPreferencesKey("call_monitor_enabled")
        val PERMISSIONS_PROMPT_COMPLETED = booleanPreferencesKey("permissions_prompt_completed")
        val BATTERY_PROMPT_SHOWN = booleanPreferencesKey("battery_prompt_shown")

        val CACHED_DOCUMENT_JSON = stringPreferencesKey("cached_document_json")
        val PENDING_QUEUE_JSON = stringPreferencesKey("pending_queue_json")
        val NOTIFIED_KEYS_JSON = stringPreferencesKey("notified_keys_json")
        val SNOOZE_MAP_JSON = stringPreferencesKey("snooze_map_json")
        val LAST_CALL_STATE = intPreferencesKey("last_call_state")
        val LAST_HANDLED_CALL_KEY = stringPreferencesKey("last_handled_call_key")
        val SHOW_ALL_CALL_LOGS = booleanPreferencesKey("show_all_call_logs")
        val MEMBER_NUMBERS_JSON = stringPreferencesKey("member_numbers_json")
        val CALLER_ID_CACHE_JSON = stringPreferencesKey("caller_id_cache_json")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val VOIP_CALLS_JSON = stringPreferencesKey("voip_calls_json")
        val ACTIVE_ROLE = stringPreferencesKey("active_role")
        val ADMIN_VERIFIED = booleanPreferencesKey("admin_verified")
        val ADMIN_EMAIL = stringPreferencesKey("admin_email")
        val ADMIN_ID_TOKEN = stringPreferencesKey("admin_id_token")
        val ADMIN_REFRESH_TOKEN = stringPreferencesKey("admin_refresh_token")
        val ADMIN_LOCAL_ID = stringPreferencesKey("admin_local_id")
        val DEVICE_UID = stringPreferencesKey("device_uid")
        val ACCOUNT_SIGNED_IN = booleanPreferencesKey("account_signed_in")
        val ACCOUNT_UID = stringPreferencesKey("account_uid")
        val ACCOUNT_EMAIL = stringPreferencesKey("account_email")
        val ACCOUNT_DISPLAY_NAME = stringPreferencesKey("account_display_name")
        val ACCOUNT_ID_TOKEN = stringPreferencesKey("account_id_token")
        val ACCOUNT_REFRESH_TOKEN = stringPreferencesKey("account_refresh_token")
        val SIM1_ENABLED = booleanPreferencesKey("sim1_enabled")
        val SIM2_ENABLED = booleanPreferencesKey("sim2_enabled")
        val SIM1_COMPANY = stringPreferencesKey("sim1_company")
        val SIM2_COMPANY = stringPreferencesKey("sim2_company")
        val SHARE_BOSS_CALL_LOGS = booleanPreferencesKey("share_boss_call_logs")
        val REMINDER_SLOTS_JSON = stringPreferencesKey("reminder_slots_json")
        val REMINDER_INCLUDE_OVERDUE = booleanPreferencesKey("reminder_include_overdue")
        val REMINDER_SKIP_SUNDAYS = booleanPreferencesKey("reminder_skip_sundays")
        val LEAD_SOURCES_JSON = stringPreferencesKey("lead_sources_json")
        val RECORDINGS_FOLDER_URI = stringPreferencesKey("recordings_folder_uri")
        val RECORDING_NOTICE_ACCEPTED = booleanPreferencesKey("recording_notice_accepted")
        val OVERLAY_POPUP_ENABLED = booleanPreferencesKey("overlay_popup_enabled")
        val DAILY_TARGET_LKR = doublePreferencesKey("daily_target_lkr")
        val MONTHLY_TARGET_LKR = doublePreferencesKey("monthly_target_lkr")
    }

    val settingsFlow: Flow<AppSettingsState> = context.callCrmDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val theme = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)
        AppSettingsState(
            projectId = prefs[Keys.PROJECT_ID] ?: AppSettingsState.DEFAULT_PROJECT_ID,
            apiKey = prefs[Keys.API_KEY] ?: AppSettingsState.DEFAULT_API_KEY,
            firestoreCollection = prefs[Keys.FIRESTORE_COLLECTION] ?: AppSettingsState.DEFAULT_FIRESTORE_COLLECTION,
            firestoreStateDoc = prefs[Keys.FIRESTORE_STATE_DOC] ?: AppSettingsState.DEFAULT_FIRESTORE_STATE_DOC,
            firestoreListCollection = prefs[Keys.FIRESTORE_LIST_COLLECTION] ?: AppSettingsState.DEFAULT_FIRESTORE_LIST_COLLECTION,
            customServerEnabled = prefs[Keys.CUSTOM_SERVER_ENABLED] ?: false,
            customServerUrl = prefs[Keys.CUSTOM_SERVER_URL].orEmpty(),
            customServerToken = prefs[Keys.CUSTOM_SERVER_TOKEN].orEmpty(),
            autoSyncEnabled = prefs[Keys.AUTO_SYNC] ?: true,
            remindersEnabled = prefs[Keys.REMINDERS_ENABLED] ?: true,
            morningReminderHour = prefs[Keys.MORNING_HOUR] ?: 9,
            morningReminderMinute = prefs[Keys.MORNING_MINUTE] ?: 0,
            reminderSlots = decodeReminderSlots(prefs[Keys.REMINDER_SLOTS_JSON].orEmpty()),
            reminderIncludeOverdue = prefs[Keys.REMINDER_INCLUDE_OVERDUE] ?: true,
            reminderSkipSundays = prefs[Keys.REMINDER_SKIP_SUNDAYS] ?: false,
            themeMode = theme,
            callMonitorEnabled = prefs[Keys.CALL_MONITOR_ENABLED] ?: true,
            permissionsPromptCompleted = prefs[Keys.PERMISSIONS_PROMPT_COMPLETED] ?: false,
            batteryPromptShown = prefs[Keys.BATTERY_PROMPT_SHOWN] ?: false,
            showAllCallLogs = prefs[Keys.SHOW_ALL_CALL_LOGS] ?: false,
            memberNumbers = decodeMembers(prefs[Keys.MEMBER_NUMBERS_JSON] ?: ""),
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            githubRepo = prefs[Keys.GITHUB_REPO] ?: AppSettingsState.DEFAULT_GITHUB_REPO,
            sim1Enabled = prefs[Keys.SIM1_ENABLED] ?: true,
            sim2Enabled = prefs[Keys.SIM2_ENABLED] ?: true,
            sim1Company = prefs[Keys.SIM1_COMPANY] ?: AppSettingsState.DEFAULT_SIM1_COMPANY,
            sim2Company = prefs[Keys.SIM2_COMPANY] ?: AppSettingsState.DEFAULT_SIM2_COMPANY,
            shareBossCallLogs = prefs[Keys.SHARE_BOSS_CALL_LOGS] ?: true,
            leadSources = decodeLeadSources(prefs[Keys.LEAD_SOURCES_JSON].orEmpty()),
            recordingsFolderUri = prefs[Keys.RECORDINGS_FOLDER_URI].orEmpty(),
            recordingNoticeAccepted = prefs[Keys.RECORDING_NOTICE_ACCEPTED] ?: false,
            overlayPopupEnabled = prefs[Keys.OVERLAY_POPUP_ENABLED] ?: true,
            dailyTargetLkr = prefs[Keys.DAILY_TARGET_LKR] ?: 2_000_000.0,
            monthlyTargetLkr = prefs[Keys.MONTHLY_TARGET_LKR] ?: 50_000_000.0
        )
    }

    val cachedDocumentJsonFlow: Flow<String> = context.callCrmDataStore.data.map { prefs ->
        prefs[Keys.CACHED_DOCUMENT_JSON] ?: ""
    }

    val pendingQueueFlow: Flow<List<PendingMutation>> = context.callCrmDataStore.data.map { prefs ->
        decodeQueue(prefs[Keys.PENDING_QUEUE_JSON] ?: "")
    }

    val callerIdCacheFlow: Flow<Map<String, String>> = context.callCrmDataStore.data.map { prefs ->
        decodeCallerIdCache(prefs[Keys.CALLER_ID_CACHE_JSON] ?: "")
    }

    val voipCallsFlow: Flow<List<VoipCallLogEntry>> = context.callCrmDataStore.data.map { prefs ->
        decodeVoipCalls(prefs[Keys.VOIP_CALLS_JSON] ?: "")
    }

    val authSessionFlow: Flow<AuthSessionState> = context.callCrmDataStore.data.map { prefs ->
        val roleName = prefs[Keys.ACTIVE_ROLE] ?: CrmUserRole.STAFF.name
        val role = runCatching { CrmUserRole.valueOf(roleName) }.getOrDefault(CrmUserRole.STAFF)
        AuthSessionState(
            activeRole = role,
            adminVerified = prefs[Keys.ADMIN_VERIFIED] ?: false,
            adminEmail = prefs[Keys.ADMIN_EMAIL] ?: CrmAccessControlConfig.DEFAULT_ADMIN_EMAIL,
            adminIdToken = prefs[Keys.ADMIN_ID_TOKEN] ?: "",
            adminRefreshToken = prefs[Keys.ADMIN_REFRESH_TOKEN] ?: "",
            adminLocalId = prefs[Keys.ADMIN_LOCAL_ID] ?: "",
            deviceUid = prefs[Keys.DEVICE_UID] ?: "",
            isAccountSignedIn = prefs[Keys.ACCOUNT_SIGNED_IN] ?: false,
            accountUid = prefs[Keys.ACCOUNT_UID] ?: "",
            accountEmail = prefs[Keys.ACCOUNT_EMAIL] ?: "",
            accountDisplayName = prefs[Keys.ACCOUNT_DISPLAY_NAME] ?: "",
            accountIdToken = prefs[Keys.ACCOUNT_ID_TOKEN] ?: "",
            accountRefreshToken = prefs[Keys.ACCOUNT_REFRESH_TOKEN] ?: ""
        )
    }

    suspend fun ensureDeviceUid(): String {
        val current = context.callCrmDataStore.data.first()[Keys.DEVICE_UID].orEmpty()
        if (current.isNotBlank()) return current
        val generated = java.util.UUID.randomUUID().toString().replace("-", "").take(16)
        context.callCrmDataStore.edit { prefs ->
            val existing = prefs[Keys.DEVICE_UID].orEmpty()
            if (existing.isBlank()) {
                prefs[Keys.DEVICE_UID] = generated
            }
        }
        return context.callCrmDataStore.data.first()[Keys.DEVICE_UID].orEmpty().ifBlank { generated }
    }

    suspend fun updateAuthSession(transform: (AuthSessionState) -> AuthSessionState) {
        context.callCrmDataStore.edit { prefs ->
            val roleName = prefs[Keys.ACTIVE_ROLE] ?: CrmUserRole.STAFF.name
            val deviceUid = prefs[Keys.DEVICE_UID].orEmpty().ifBlank {
                java.util.UUID.randomUUID().toString().replace("-", "").take(16)
            }
            val current = AuthSessionState(
                activeRole = runCatching { CrmUserRole.valueOf(roleName) }.getOrDefault(CrmUserRole.STAFF),
                adminVerified = prefs[Keys.ADMIN_VERIFIED] ?: false,
                adminEmail = prefs[Keys.ADMIN_EMAIL] ?: CrmAccessControlConfig.DEFAULT_ADMIN_EMAIL,
                adminIdToken = prefs[Keys.ADMIN_ID_TOKEN] ?: "",
                adminRefreshToken = prefs[Keys.ADMIN_REFRESH_TOKEN] ?: "",
                adminLocalId = prefs[Keys.ADMIN_LOCAL_ID] ?: "",
                deviceUid = deviceUid,
                isAccountSignedIn = prefs[Keys.ACCOUNT_SIGNED_IN] ?: false,
                accountUid = prefs[Keys.ACCOUNT_UID] ?: "",
                accountEmail = prefs[Keys.ACCOUNT_EMAIL] ?: "",
                accountDisplayName = prefs[Keys.ACCOUNT_DISPLAY_NAME] ?: "",
                accountIdToken = prefs[Keys.ACCOUNT_ID_TOKEN] ?: "",
                accountRefreshToken = prefs[Keys.ACCOUNT_REFRESH_TOKEN] ?: ""
            )
            val updated = transform(current)
            prefs[Keys.ACTIVE_ROLE] = updated.activeRole.name
            prefs[Keys.ADMIN_VERIFIED] = updated.adminVerified
            prefs[Keys.ADMIN_EMAIL] = updated.adminEmail
            prefs[Keys.ADMIN_ID_TOKEN] = updated.adminIdToken
            prefs[Keys.ADMIN_REFRESH_TOKEN] = updated.adminRefreshToken
            prefs[Keys.ADMIN_LOCAL_ID] = updated.adminLocalId
            prefs[Keys.DEVICE_UID] = updated.deviceUid.ifBlank { deviceUid }
            prefs[Keys.ACCOUNT_SIGNED_IN] = updated.isAccountSignedIn
            prefs[Keys.ACCOUNT_UID] = updated.accountUid
            prefs[Keys.ACCOUNT_EMAIL] = updated.accountEmail
            prefs[Keys.ACCOUNT_DISPLAY_NAME] = updated.accountDisplayName
            prefs[Keys.ACCOUNT_ID_TOKEN] = updated.accountIdToken
            prefs[Keys.ACCOUNT_REFRESH_TOKEN] = updated.accountRefreshToken
        }
    }

    suspend fun getSettings(): AppSettingsState = settingsFlow.first()

    suspend fun updateSettings(transform: (AppSettingsState) -> AppSettingsState) {
        context.callCrmDataStore.edit { prefs ->
            val current = AppSettingsState(
                projectId = prefs[Keys.PROJECT_ID] ?: AppSettingsState.DEFAULT_PROJECT_ID,
                apiKey = prefs[Keys.API_KEY] ?: AppSettingsState.DEFAULT_API_KEY,
                firestoreCollection = prefs[Keys.FIRESTORE_COLLECTION] ?: AppSettingsState.DEFAULT_FIRESTORE_COLLECTION,
                firestoreStateDoc = prefs[Keys.FIRESTORE_STATE_DOC] ?: AppSettingsState.DEFAULT_FIRESTORE_STATE_DOC,
                firestoreListCollection = prefs[Keys.FIRESTORE_LIST_COLLECTION] ?: AppSettingsState.DEFAULT_FIRESTORE_LIST_COLLECTION,
                customServerEnabled = prefs[Keys.CUSTOM_SERVER_ENABLED] ?: false,
                customServerUrl = prefs[Keys.CUSTOM_SERVER_URL].orEmpty(),
                customServerToken = prefs[Keys.CUSTOM_SERVER_TOKEN].orEmpty(),
                autoSyncEnabled = prefs[Keys.AUTO_SYNC] ?: true,
                remindersEnabled = prefs[Keys.REMINDERS_ENABLED] ?: true,
                morningReminderHour = prefs[Keys.MORNING_HOUR] ?: 9,
                morningReminderMinute = prefs[Keys.MORNING_MINUTE] ?: 0,
                reminderSlots = decodeReminderSlots(prefs[Keys.REMINDER_SLOTS_JSON].orEmpty()),
                reminderIncludeOverdue = prefs[Keys.REMINDER_INCLUDE_OVERDUE] ?: true,
                reminderSkipSundays = prefs[Keys.REMINDER_SKIP_SUNDAYS] ?: false,
                themeMode = runCatching {
                    ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
                }.getOrDefault(ThemeMode.SYSTEM),
                callMonitorEnabled = prefs[Keys.CALL_MONITOR_ENABLED] ?: true,
                permissionsPromptCompleted = prefs[Keys.PERMISSIONS_PROMPT_COMPLETED] ?: false,
                batteryPromptShown = prefs[Keys.BATTERY_PROMPT_SHOWN] ?: false,
                showAllCallLogs = prefs[Keys.SHOW_ALL_CALL_LOGS] ?: false,
                memberNumbers = decodeMembers(prefs[Keys.MEMBER_NUMBERS_JSON] ?: ""),
                autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
                githubRepo = prefs[Keys.GITHUB_REPO] ?: AppSettingsState.DEFAULT_GITHUB_REPO,
                sim1Enabled = prefs[Keys.SIM1_ENABLED] ?: true,
                sim2Enabled = prefs[Keys.SIM2_ENABLED] ?: true,
                sim1Company = prefs[Keys.SIM1_COMPANY] ?: AppSettingsState.DEFAULT_SIM1_COMPANY,
                sim2Company = prefs[Keys.SIM2_COMPANY] ?: AppSettingsState.DEFAULT_SIM2_COMPANY,
                shareBossCallLogs = prefs[Keys.SHARE_BOSS_CALL_LOGS] ?: true,
                leadSources = decodeLeadSources(prefs[Keys.LEAD_SOURCES_JSON].orEmpty()),
                recordingsFolderUri = prefs[Keys.RECORDINGS_FOLDER_URI].orEmpty(),
                recordingNoticeAccepted = prefs[Keys.RECORDING_NOTICE_ACCEPTED] ?: false,
                overlayPopupEnabled = prefs[Keys.OVERLAY_POPUP_ENABLED] ?: true,
                dailyTargetLkr = prefs[Keys.DAILY_TARGET_LKR] ?: 2_000_000.0,
                monthlyTargetLkr = prefs[Keys.MONTHLY_TARGET_LKR] ?: 50_000_000.0
            )
            val updated = transform(current)
            prefs[Keys.PROJECT_ID] = updated.projectId
            prefs[Keys.API_KEY] = updated.apiKey
            prefs[Keys.FIRESTORE_COLLECTION] = updated.firestoreCollection
            prefs[Keys.FIRESTORE_STATE_DOC] = updated.firestoreStateDoc
            prefs[Keys.FIRESTORE_LIST_COLLECTION] = updated.firestoreListCollection
            prefs[Keys.CUSTOM_SERVER_ENABLED] = updated.customServerEnabled
            prefs[Keys.CUSTOM_SERVER_URL] = updated.customServerUrl
            prefs[Keys.CUSTOM_SERVER_TOKEN] = updated.customServerToken
            prefs[Keys.AUTO_SYNC] = updated.autoSyncEnabled
            prefs[Keys.REMINDERS_ENABLED] = updated.remindersEnabled
            prefs[Keys.MORNING_HOUR] = updated.morningReminderHour
            prefs[Keys.MORNING_MINUTE] = updated.morningReminderMinute
            prefs[Keys.REMINDER_SLOTS_JSON] = encodeReminderSlots(updated.reminderSlots)
            prefs[Keys.REMINDER_INCLUDE_OVERDUE] = updated.reminderIncludeOverdue
            prefs[Keys.REMINDER_SKIP_SUNDAYS] = updated.reminderSkipSundays
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.CALL_MONITOR_ENABLED] = updated.callMonitorEnabled
            prefs[Keys.PERMISSIONS_PROMPT_COMPLETED] = updated.permissionsPromptCompleted
            prefs[Keys.BATTERY_PROMPT_SHOWN] = updated.batteryPromptShown
            prefs[Keys.SHOW_ALL_CALL_LOGS] = updated.showAllCallLogs
            prefs[Keys.MEMBER_NUMBERS_JSON] = encodeMembers(updated.memberNumbers)
            prefs[Keys.AUTO_CHECK_UPDATES] = updated.autoCheckUpdates
            prefs[Keys.GITHUB_REPO] = updated.githubRepo
            prefs[Keys.SIM1_ENABLED] = updated.sim1Enabled
            prefs[Keys.SIM2_ENABLED] = updated.sim2Enabled
            prefs[Keys.SIM1_COMPANY] = updated.sim1Company
            prefs[Keys.SIM2_COMPANY] = updated.sim2Company
            prefs[Keys.SHARE_BOSS_CALL_LOGS] = updated.shareBossCallLogs
            prefs[Keys.LEAD_SOURCES_JSON] = encodeLeadSources(updated.leadSources)
            prefs[Keys.RECORDINGS_FOLDER_URI] = updated.recordingsFolderUri
            prefs[Keys.RECORDING_NOTICE_ACCEPTED] = updated.recordingNoticeAccepted
            prefs[Keys.OVERLAY_POPUP_ENABLED] = updated.overlayPopupEnabled
            prefs[Keys.DAILY_TARGET_LKR] = updated.dailyTargetLkr
            prefs[Keys.MONTHLY_TARGET_LKR] = updated.monthlyTargetLkr
        }
    }

    suspend fun saveCachedDocumentJson(rawJson: String) {
        context.callCrmDataStore.edit { prefs ->
            prefs[Keys.CACHED_DOCUMENT_JSON] = rawJson
        }
    }

    suspend fun getCachedDocumentJson(): String {
        return context.callCrmDataStore.data.first()[Keys.CACHED_DOCUMENT_JSON] ?: ""
    }

    suspend fun getPendingQueue(): List<PendingMutation> {
        val raw = context.callCrmDataStore.data.first()[Keys.PENDING_QUEUE_JSON] ?: ""
        return decodeQueue(raw)
    }

    suspend fun enqueueMutation(mutation: PendingMutation) {
        context.callCrmDataStore.edit { prefs ->
            val current = decodeQueue(prefs[Keys.PENDING_QUEUE_JSON] ?: "").toMutableList()
            current.add(mutation)
            prefs[Keys.PENDING_QUEUE_JSON] = encodeQueue(current)
        }
    }

    suspend fun removeMutationsByIds(ids: Set<String>) {
        if (ids.isEmpty()) return
        context.callCrmDataStore.edit { prefs ->
            val current = decodeQueue(prefs[Keys.PENDING_QUEUE_JSON] ?: "")
            val remaining = current.filterNot { it.mutationId in ids }
            prefs[Keys.PENDING_QUEUE_JSON] = encodeQueue(remaining)
        }
    }

    suspend fun clearPendingQueue() {
        context.callCrmDataStore.edit { prefs ->
            prefs[Keys.PENDING_QUEUE_JSON] = "[]"
        }
    }

    suspend fun isNotifiedKeyPresent(key: String): Boolean {
        val raw = context.callCrmDataStore.data.first()[Keys.NOTIFIED_KEYS_JSON] ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return false
        for (i in 0 until arr.length()) {
            if (arr.optString(i) == key) return true
        }
        return false
    }

    suspend fun markNotifiedKey(key: String, todayDate: String) {
        context.callCrmDataStore.edit { prefs ->
            val raw = prefs[Keys.NOTIFIED_KEYS_JSON] ?: "[]"
            val arr = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
            val retained = JSONArray()
            var exists = false
            for (i in 0 until arr.length()) {
                val item = arr.optString(i)
                // Keep only keys for today so Store stays small
                if (item.endsWith("_$todayDate")) {
                    retained.put(item)
                    if (item == key) exists = true
                }
            }
            if (!exists) retained.put(key)
            prefs[Keys.NOTIFIED_KEYS_JSON] = retained.toString()
        }
    }

    suspend fun setSnoozeUntil(recordId: String, untilMillis: Long) {
        context.callCrmDataStore.edit { prefs ->
            val raw = prefs[Keys.SNOOZE_MAP_JSON] ?: "{}"
            val obj = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
            obj.put(recordId, untilMillis)
            prefs[Keys.SNOOZE_MAP_JSON] = obj.toString()
        }
    }

    suspend fun isSnoozed(recordId: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val raw = context.callCrmDataStore.data.first()[Keys.SNOOZE_MAP_JSON] ?: "{}"
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return false
        val until = obj.optLong(recordId, 0L)
        return until > nowMillis
    }

    suspend fun getLastCallState(): Int {
        return context.callCrmDataStore.data.first()[Keys.LAST_CALL_STATE] ?: 0
    }

    suspend fun setLastCallState(state: Int) {
        context.callCrmDataStore.edit { prefs ->
            prefs[Keys.LAST_CALL_STATE] = state
        }
    }

    suspend fun getLastHandledCallKey(): String {
        return context.callCrmDataStore.data.first()[Keys.LAST_HANDLED_CALL_KEY] ?: ""
    }

    suspend fun setLastHandledCallKey(key: String) {
        context.callCrmDataStore.edit { prefs ->
            prefs[Keys.LAST_HANDLED_CALL_KEY] = key
        }
    }

    suspend fun getCallerIdCache(): Map<String, String> {
        val raw = context.callCrmDataStore.data.first()[Keys.CALLER_ID_CACHE_JSON] ?: ""
        return decodeCallerIdCache(raw)
    }

    suspend fun saveSuggestedCallerName(phoneKey: String, suggestedName: String) {
        if (phoneKey.length < 7 || suggestedName.isBlank()) return
        context.callCrmDataStore.edit { prefs ->
            val current = decodeCallerIdCache(prefs[Keys.CALLER_ID_CACHE_JSON] ?: "").toMutableMap()
            // Remove and re-insert so most recent stays at end
            current.remove(phoneKey)
            current[phoneKey] = suggestedName
            // Keep max 300 most recent entries
            while (current.size > 300) {
                val oldestKey = current.keys.firstOrNull() ?: break
                current.remove(oldestKey)
            }
            prefs[Keys.CALLER_ID_CACHE_JSON] = encodeCallerIdCache(current)
        }
    }

    suspend fun getVoipCalls(): List<VoipCallLogEntry> {
        val raw = context.callCrmDataStore.data.first()[Keys.VOIP_CALLS_JSON] ?: ""
        return decodeVoipCalls(raw)
    }

    suspend fun upsertVoipCall(entry: VoipCallLogEntry) {
        context.callCrmDataStore.edit { prefs ->
            val current = decodeVoipCalls(prefs[Keys.VOIP_CALLS_JSON] ?: "").toMutableList()
            val existingIdx = current.indexOfFirst { it.id == entry.id }
            if (existingIdx >= 0) {
                val old = current[existingIdx]
                current[existingIdx] = entry.copy(
                    name = entry.name.ifBlank { old.name },
                    phone = entry.phone.ifBlank { old.phone },
                    durationSeconds = maxOf(old.durationSeconds, entry.durationSeconds)
                )
            } else {
                // Also avoid near-duplicate entries within 45s for the same app & phone/name
                val nearDupIdx = current.indexOfFirst { existing ->
                    existing.appSource == entry.appSource &&
                        kotlin.math.abs(existing.timestampMillis - entry.timestampMillis) <= 45_000L &&
                        ((entry.phone.isNotBlank() && FormatUtils.phonesMatch(existing.phone, entry.phone)) ||
                            (entry.name.isNotBlank() && existing.name.equals(entry.name, ignoreCase = true)))
                }
                if (nearDupIdx >= 0) {
                    val old = current[nearDupIdx]
                    current[nearDupIdx] = old.copy(
                        name = entry.name.ifBlank { old.name },
                        phone = entry.phone.ifBlank { old.phone },
                        direction = if (entry.durationSeconds > 0) entry.direction else old.direction,
                        durationSeconds = maxOf(old.durationSeconds, entry.durationSeconds)
                    )
                } else {
                    current.add(0, entry)
                }
            }
            val trimmed = current
                .sortedByDescending { it.timestampMillis }
                .take(200)
            prefs[Keys.VOIP_CALLS_JSON] = encodeVoipCalls(trimmed)
        }
    }

    private fun encodeQueue(list: List<PendingMutation>): String {
        val arr = JSONArray()
        for (item in list) {
            val obj = JSONObject()
            obj.put("mutationId", item.mutationId)
            obj.put("createdAtMillis", item.createdAtMillis)
            when (item) {
                is PendingMutation.AddRecord -> {
                    obj.put("type", "add")
                    obj.put("recordMapValue", FirestoreRestCodec.recordToFirestoreMapValue(item.record))
                }
                is PendingMutation.OverlayRecord -> {
                    obj.put("type", "overlay")
                    obj.put("recordId", item.recordId)
                    val overlayJson = JSONObject()
                    for ((k, v) in item.overlayFields) {
                        when (v) {
                            is Boolean -> overlayJson.put(k, JSONObject().put("t", "b").put("v", v))
                            is Number -> overlayJson.put(k, JSONObject().put("t", "n").put("v", v.toDouble()))
                            is String -> overlayJson.put(k, JSONObject().put("t", "s").put("v", v))
                            null -> Unit
                            else -> overlayJson.put(k, JSONObject().put("t", "s").put("v", v.toString()))
                        }
                    }
                    obj.put("overlay", overlayJson)
                    if (item.customValuesOverlay != null) {
                        val cv = JSONObject()
                        for ((k, v) in item.customValuesOverlay) cv.put(k, v)
                        obj.put("customValues", cv)
                    }
                }
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodeQueue(raw: String): List<PendingMutation> {
        if (raw.isBlank()) return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<PendingMutation>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val mutationId = obj.optString("mutationId")
            val createdAt = obj.optLong("createdAtMillis")
            when (obj.optString("type")) {
                "add" -> {
                    val mapFields = obj.optJSONObject("recordMapValue")
                        ?.optJSONObject("mapValue")
                        ?.optJSONObject("fields") ?: continue
                    val record: CrmRecord = FirestoreRestCodec.parseRecordFromFields(mapFields)
                    out.add(PendingMutation.AddRecord(mutationId, createdAt, record))
                }
                "overlay" -> {
                    val recordId = obj.optString("recordId")
                    val overlayJson = obj.optJSONObject("overlay") ?: JSONObject()
                    val overlayMap = linkedMapOf<String, Any?>()
                    val keys = overlayJson.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val entry = overlayJson.optJSONObject(k) ?: continue
                        when (entry.optString("t")) {
                            "b" -> overlayMap[k] = entry.optBoolean("v")
                            "n" -> overlayMap[k] = entry.optDouble("v")
                            else -> overlayMap[k] = entry.optString("v")
                        }
                    }
                    val cvObj = obj.optJSONObject("customValues")
                    val customValues = if (cvObj != null) {
                        linkedMapOf<String, String>().apply {
                            val cvKeys = cvObj.keys()
                            while (cvKeys.hasNext()) {
                                val ck = cvKeys.next()
                                put(ck, cvObj.optString(ck))
                            }
                        }
                    } else null
                    out.add(
                        PendingMutation.OverlayRecord(
                            mutationId = mutationId,
                            createdAtMillis = createdAt,
                            recordId = recordId,
                            overlayFields = overlayMap,
                            customValuesOverlay = customValues
                        )
                    )
                }
            }
        }
        return out
    }

    private fun encodeMembers(list: List<MemberNumber>): String {
        val arr = JSONArray()
        for (m in list) {
            arr.put(
                JSONObject()
                    .put("name", m.name)
                    .put("phone", m.phone)
            )
        }
        return arr.toString()
    }

    private fun decodeMembers(raw: String): List<MemberNumber> {
        if (raw.isBlank()) return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<MemberNumber>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val phone = obj.optString("phone", "")
            if (phone.isNotBlank()) {
                out.add(MemberNumber(name = obj.optString("name", ""), phone = phone))
            }
        }
        return out
    }

    private fun encodeCallerIdCache(map: Map<String, String>): String {
        val obj = JSONObject()
        for ((k, v) in map) {
            obj.put(k, v)
        }
        return obj.toString()
    }

    private fun decodeCallerIdCache(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyMap()
        val out = linkedMapOf<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.optString(k, "")
            if (k.isNotBlank() && v.isNotBlank()) {
                out[k] = v
            }
        }
        return out
    }

    private fun encodeVoipCalls(list: List<VoipCallLogEntry>): String {
        val arr = JSONArray()
        for (item in list) {
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("appSource", item.appSource)
                    .put("name", item.name)
                    .put("phone", item.phone)
                    .put("direction", item.direction)
                    .put("durationSeconds", item.durationSeconds)
                    .put("timestampMillis", item.timestampMillis)
                    .put("callDate", item.callDate)
                    .put("time", item.time)
            )
        }
        return arr.toString()
    }

    private fun decodeVoipCalls(raw: String): List<VoipCallLogEntry> {
        if (raw.isBlank()) return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<VoipCallLogEntry>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id", "")
            val appSource = obj.optString("appSource", "")
            if (id.isBlank() || appSource.isBlank()) continue
            out.add(
                VoipCallLogEntry(
                    id = id,
                    appSource = appSource,
                    name = obj.optString("name", ""),
                    phone = obj.optString("phone", ""),
                    direction = obj.optString("direction", "Incoming"),
                    durationSeconds = obj.optLong("durationSeconds", 0L),
                    timestampMillis = obj.optLong("timestampMillis", 0L),
                    callDate = obj.optString("callDate", ""),
                    time = obj.optString("time", "")
                )
            )
        }
        return out
    }

    private fun encodeReminderSlots(slots: List<ReminderSlot>): String {
        val arr = JSONArray()
        for (slot in slots) {
            arr.put(
                JSONObject()
                    .put("id", slot.id)
                    .put("label", slot.label)
                    .put("hour", slot.hour)
                    .put("minute", slot.minute)
                    .put("enabled", slot.enabled)
            )
        }
        return arr.toString()
    }

    private fun decodeReminderSlots(raw: String): List<ReminderSlot> {
        if (raw.isBlank()) return AppSettingsState.DEFAULT_REMINDER_SLOTS
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return AppSettingsState.DEFAULT_REMINDER_SLOTS
        val out = mutableListOf<ReminderSlot>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id", "slot_${i + 1}")
            out.add(
                ReminderSlot(
                    id = id,
                    label = obj.optString("label", "Reminder ${i + 1}"),
                    hour = obj.optInt("hour", 9).coerceIn(0, 23),
                    minute = obj.optInt("minute", 0).coerceIn(0, 59),
                    enabled = obj.optBoolean("enabled", true)
                )
            )
        }
        return out.ifEmpty { AppSettingsState.DEFAULT_REMINDER_SLOTS }
    }

    private fun encodeLeadSources(list: List<LeadSourceItem>): String {
        val arr = JSONArray()
        for (item in list) {
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("label", item.label)
                    .put("enabled", item.enabled)
                    .put("order", item.order)
            )
        }
        return arr.toString()
    }

    private fun decodeLeadSources(raw: String): List<LeadSourceItem> {
        if (raw.isBlank()) return DefaultLeadSources.defaultItems
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return DefaultLeadSources.defaultItems
        val out = mutableListOf<LeadSourceItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val label = obj.optString("label", "").trim()
            if (label.isEmpty()) continue
            out.add(
                LeadSourceItem(
                    id = obj.optString("id", label.lowercase().replace(' ', '_')),
                    label = label,
                    enabled = obj.optBoolean("enabled", true),
                    order = obj.optInt("order", i)
                )
            )
        }
        return out.sortedBy { it.order }.ifEmpty { DefaultLeadSources.defaultItems }
    }
}
