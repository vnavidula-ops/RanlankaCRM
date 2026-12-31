package com.example.callcrm.data

import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.model.TeamDailyCallEntry
import com.example.callcrm.model.TeamMemberDailyLog
import com.example.callcrm.model.TodayTempRecording
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Isolated per-user Firestore codec for today-only raw daily call logs (`daily_log_{safeUid}`).
 * IMPORTANT: Never write an `audioDate` field on these documents so the legacy Web CRM
 * `rl-today-positive` audio-chunk query does not misinterpret them as base64 audio chunks.
 */
object TeamDailyCallLogCodec {

    const val DOC_PREFIX = "daily_log_"
    const val LOG_TYPE_VALUE = "daily_team_call_log"
    const val MAX_CALLS_PER_USER = 120

    fun sanitizeOwnerDocId(ownerUid: String): String {
        val clean = ownerUid.trim()
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .trim('_')
            .take(60)
            .ifBlank { "unknown_user" }
        return "$DOC_PREFIX$clean"
    }

    fun buildTempRecordingKey(
        today: String,
        ownerUid: String,
        callId: String,
        timestampMillis: Long
    ): String {
        return "${today}_${ownerUid}_${callId}_${timestampMillis}"
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .take(80)
    }

    fun buildFromDeviceCalls(
        ownerUid: String,
        ownerName: String,
        ownerEmail: String,
        ownerRole: String,
        today: String,
        lastSyncedAt: String,
        lastSyncedMillis: Long,
        deviceCalls: List<DeviceCallLogEntry>,
        uploadedAudioByKey: Map<String, TodayTempRecording>
    ): TeamMemberDailyLog {
        val todayEntries = deviceCalls
            .filter { it.callDate == today }
            .sortedByDescending { it.timestampMillis }
            .take(MAX_CALLS_PER_USER)
            .map { entry ->
                val tempKey = buildTempRecordingKey(today, ownerUid, entry.id, entry.timestampMillis)
                val uploaded = uploadedAudioByKey[tempKey]
                val storageBucket = uploaded?.storageBucket?.takeIf { it.isNotBlank() }
                    ?: entry.recordingStorageBucket
                val storagePath = uploaded?.storagePath?.takeIf { it.isNotBlank() }
                    ?: entry.recordingStoragePath
                val recName = uploaded?.fileName?.takeIf { it.isNotBlank() }
                    ?: entry.recordingName
                val recMime = uploaded?.mimeType?.takeIf { it.isNotBlank() }
                    ?: entry.recordingMimeType
                val recSize = uploaded?.sizeBytes?.takeIf { it > 0L }
                    ?: entry.recordingSizeBytes
                val recTs = uploaded?.uploadedAtMs?.takeIf { it > 0L }
                    ?: entry.recordingTimestampMillis
                TeamDailyCallEntry(
                    id = entry.id,
                    name = entry.name,
                    phone = entry.phone,
                    direction = entry.direction.ifBlank { "Incoming" },
                    callDate = entry.callDate,
                    time = entry.time,
                    durationSeconds = entry.durationSeconds,
                    durationText = entry.durationText,
                    timestampMillis = entry.timestampMillis,
                    simSlot = entry.simSlot,
                    simCompanyHint = entry.simCompanyHint,
                    callSource = entry.callSource,
                    isSaved = entry.isSavedOnCallDate,
                    recordingStorageBucket = storageBucket,
                    recordingStoragePath = storagePath,
                    recordingName = recName,
                    recordingMimeType = recMime,
                    recordingSizeBytes = recSize,
                    recordingTimestampMillis = recTs
                )
            }

        val savedCount = todayEntries.count { it.isSaved }
        val totalCount = todayEntries.size
        val audioCount = todayEntries.count { it.recordingStoragePath.isNotBlank() }

        return TeamMemberDailyLog(
            ownerUid = ownerUid,
            ownerName = ownerName.ifBlank { ownerRole.ifBlank { "Team Member" } },
            ownerEmail = ownerEmail,
            ownerRole = ownerRole,
            logDate = today,
            totalRawCalls = totalCount,
            savedCallsCount = savedCount,
            notSavedCallsCount = (totalCount - savedCount).coerceAtLeast(0),
            recordingsCount = audioCount,
            lastSyncedAt = lastSyncedAt,
            lastSyncedMillis = lastSyncedMillis,
            calls = todayEntries
        )
    }

    fun filterTodayLogs(
        logs: List<TeamMemberDailyLog>,
        today: String
    ): Pair<List<TeamMemberDailyLog>, List<TeamMemberDailyLog>> {
        val active = logs
            .filter { it.logDate == today && it.ownerUid.isNotBlank() }
            .distinctBy { it.ownerUid }
            .sortedWith(
                compareByDescending<TeamMemberDailyLog> { it.totalRawCalls > 0 }
                    .thenByDescending { it.lastSyncedMillis }
            )
        val expired = logs.filter { it.logDate != today }
        return active to expired
    }

    fun buildPatchBody(log: TeamMemberDailyLog): String {
        val trimmedCalls = log.calls
            .sortedByDescending { it.timestampMillis }
            .take(MAX_CALLS_PER_USER)
        val savedCount = trimmedCalls.count { it.isSaved }
        val totalCount = trimmedCalls.size
        val notSavedCount = (totalCount - savedCount).coerceAtLeast(0)
        val recordingsCount = trimmedCalls.count { it.recordingStoragePath.isNotBlank() }

        val callValues = JSONArray()
        for (call in trimmedCalls) {
            val cf = JSONObject().apply {
                put("id", strVal(call.id))
                put("name", strVal(call.name))
                put("phone", strVal(call.phone))
                put("direction", strVal(call.direction.ifBlank { "Incoming" }))
                put("callDate", strVal(call.callDate))
                put("time", strVal(call.time))
                put("durationSeconds", intVal(call.durationSeconds))
                put("durationText", strVal(call.durationText))
                put("timestampMillis", intVal(call.timestampMillis))
                put("simSlot", intVal(call.simSlot.toLong()))
                put("simCompanyHint", strVal(call.simCompanyHint))
                put("callSource", strVal(call.callSource))
                put("isSaved", boolVal(call.isSaved))
                put("recordingStorageBucket", strVal(call.recordingStorageBucket))
                put("recordingStoragePath", strVal(call.recordingStoragePath))
                put("recordingName", strVal(call.recordingName))
                put("recordingMimeType", strVal(call.recordingMimeType))
                put("recordingSizeBytes", intVal(call.recordingSizeBytes))
                put("recordingTimestampMillis", intVal(call.recordingTimestampMillis))
            }
            callValues.put(
                JSONObject().put("mapValue", JSONObject().put("fields", cf))
            )
        }

        val fields = JSONObject().apply {
            put("logType", strVal(LOG_TYPE_VALUE))
            put("logDate", strVal(log.logDate))
            put("ownerUid", strVal(log.ownerUid))
            put("ownerName", strVal(log.ownerName))
            put("ownerEmail", strVal(log.ownerEmail))
            put("ownerRole", strVal(log.ownerRole))
            put("totalRawCalls", intVal(totalCount.toLong()))
            put("savedCallsCount", intVal(savedCount.toLong()))
            put("notSavedCallsCount", intVal(notSavedCount.toLong()))
            put("recordingsCount", intVal(recordingsCount.toLong()))
            put("lastSyncedAt", strVal(log.lastSyncedAt))
            put("lastSyncedMillis", intVal(log.lastSyncedMillis))
            put(
                "calls",
                JSONObject().put("arrayValue", JSONObject().put("values", callValues))
            )
        }
        return JSONObject().put("fields", fields).toString()
    }

    fun parseDocumentJson(rawJson: String): TeamMemberDailyLog? {
        if (rawJson.isBlank()) return null
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        val fields = root.optJSONObject("fields") ?: return null
        val logType = readStr(fields, "logType")
        if (logType.isNotBlank() && logType != LOG_TYPE_VALUE) return null
        val docNameUid = root.optString("name", "")
            .substringAfterLast('/')
            .removePrefix(DOC_PREFIX)
        val ownerUid = readStr(fields, "ownerUid").ifBlank { docNameUid }
        if (ownerUid.isBlank()) return null

        val callValues = fields.optJSONObject("calls")
            ?.optJSONObject("arrayValue")
            ?.optJSONArray("values")
        val calls = ArrayList<TeamDailyCallEntry>(callValues?.length() ?: 0)
        if (callValues != null) {
            for (i in 0 until callValues.length()) {
                val cf = callValues.optJSONObject(i)
                    ?.optJSONObject("mapValue")
                    ?.optJSONObject("fields") ?: continue
                calls.add(
                    TeamDailyCallEntry(
                        id = readStr(cf, "id"),
                        name = readStr(cf, "name"),
                        phone = readStr(cf, "phone"),
                        direction = readStr(cf, "direction").ifBlank { "Incoming" },
                        callDate = readStr(cf, "callDate"),
                        time = readStr(cf, "time"),
                        durationSeconds = readLong(cf, "durationSeconds"),
                        durationText = readStr(cf, "durationText"),
                        timestampMillis = readLong(cf, "timestampMillis"),
                        simSlot = readLong(cf, "simSlot").toInt(),
                        simCompanyHint = readStr(cf, "simCompanyHint"),
                        callSource = readStr(cf, "callSource"),
                        isSaved = readBool(cf, "isSaved"),
                        recordingStorageBucket = readStr(cf, "recordingStorageBucket"),
                        recordingStoragePath = readStr(cf, "recordingStoragePath"),
                        recordingName = readStr(cf, "recordingName"),
                        recordingMimeType = readStr(cf, "recordingMimeType"),
                        recordingSizeBytes = readLong(cf, "recordingSizeBytes"),
                        recordingTimestampMillis = readLong(cf, "recordingTimestampMillis")
                    )
                )
            }
        }

        val sortedCalls = calls.sortedByDescending { it.timestampMillis }
        val total = sortedCalls.size
        val saved = sortedCalls.count { it.isSaved }
        val recordings = sortedCalls.count { it.recordingStoragePath.isNotBlank() }

        return TeamMemberDailyLog(
            ownerUid = ownerUid,
            ownerName = readStr(fields, "ownerName"),
            ownerEmail = readStr(fields, "ownerEmail"),
            ownerRole = readStr(fields, "ownerRole"),
            logDate = readStr(fields, "logDate"),
            totalRawCalls = readLong(fields, "totalRawCalls").toInt().takeIf { it > 0 } ?: total,
            savedCallsCount = if (fields.has("savedCallsCount")) {
                readLong(fields, "savedCallsCount").toInt()
            } else {
                saved
            },
            notSavedCallsCount = if (fields.has("notSavedCallsCount")) {
                readLong(fields, "notSavedCallsCount").toInt()
            } else {
                (total - saved).coerceAtLeast(0)
            },
            recordingsCount = if (fields.has("recordingsCount")) {
                readLong(fields, "recordingsCount").toInt()
            } else {
                recordings
            },
            lastSyncedAt = readStr(fields, "lastSyncedAt"),
            lastSyncedMillis = readLong(fields, "lastSyncedMillis"),
            calls = sortedCalls
        )
    }

    fun parseRunQueryResponse(rawJson: String): List<TeamMemberDailyLog> {
        if (rawJson.isBlank()) return emptyList()
        val array = runCatching { JSONArray(rawJson) }.getOrNull() ?: return emptyList()
        val out = ArrayList<TeamMemberDailyLog>(array.length())
        for (i in 0 until array.length()) {
            val docObj = array.optJSONObject(i)?.optJSONObject("document") ?: continue
            parseDocumentJson(docObj.toString())?.let { out.add(it) }
        }
        return out
    }

    private fun strVal(v: String) = JSONObject().put("stringValue", v)
    private fun intVal(v: Long) = JSONObject().put("integerValue", v.toString())
    private fun boolVal(v: Boolean) = JSONObject().put("booleanValue", v)

    private fun readStr(fields: JSONObject, key: String): String {
        return fields.optJSONObject(key)?.optString("stringValue", "") ?: ""
    }

    private fun readBool(fields: JSONObject, key: String): Boolean {
        return fields.optJSONObject(key)?.optBoolean("booleanValue", false) ?: false
    }

    private fun readLong(fields: JSONObject, key: String): Long {
        val node = fields.optJSONObject(key) ?: return 0L
        node.optString("integerValue", "").toLongOrNull()?.let { return it }
        return node.optDouble("doubleValue", 0.0).toLong()
    }
}

class TeamDailyCallLogClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun docUrl(projectId: String, collectionPath: String, docId: String): String {
        val safeCol = DataDestinationValidator.sanitizeFirestoreSegmentOrDefault(collectionPath, "crm_records")
        val safeDoc = DataDestinationValidator.sanitizeFirestoreSegmentOrDefault(docId, "daily_log_unknown")
        return "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents/$safeCol/$safeDoc"
    }

    private fun runQueryUrl(projectId: String): String {
        return "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents:runQuery"
    }

    private fun appendApiKey(url: String, apiKey: String): String {
        return if (apiKey.isNotBlank()) {
            "$url?key=${URLEncoder.encode(apiKey.trim(), "UTF-8")}"
        } else {
            url
        }
    }

    suspend fun upsertDailyLog(
        projectId: String,
        apiKey: String,
        idToken: String,
        collectionPath: String,
        log: TeamMemberDailyLog
    ) = withContext(Dispatchers.IO) {
        val docId = TeamDailyCallLogCodec.sanitizeOwnerDocId(log.ownerUid)
        val url = appendApiKey(docUrl(projectId, collectionPath, docId), apiKey)
        val body = TeamDailyCallLogCodec.buildPatchBody(log)
        val req = Request.Builder()
            .url(url)
            .patch(body.toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
            .apply {
                if (idToken.isNotBlank()) header("Authorization", "Bearer $idToken")
            }
            .build()
        client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Could not sync daily call log (HTTP ${response.code}).")
            }
        }
    }

    /**
     * Queries all daily team call log documents using a single-field filter on `logType`
     * so no composite Firestore index is required. Callers filter `logDate == today` client-side.
     */
    suspend fun fetchAllTeamLogs(
        projectId: String,
        apiKey: String,
        idToken: String,
        collectionPath: String
    ): List<TeamMemberDailyLog> = withContext(Dispatchers.IO) {
        val safeCol = DataDestinationValidator.sanitizeFirestoreSegmentOrDefault(collectionPath, "crm_records")
        val url = appendApiKey(runQueryUrl(projectId), apiKey)
        val queryPayload = JSONObject().put(
            "structuredQuery",
            JSONObject().apply {
                put("from", JSONArray().put(JSONObject().put("collectionId", safeCol)))
                put(
                    "where",
                    JSONObject().put(
                        "fieldFilter",
                        JSONObject().apply {
                            put("field", JSONObject().put("fieldPath", "logType"))
                            put("op", "EQUAL")
                            put("value", JSONObject().put("stringValue", TeamDailyCallLogCodec.LOG_TYPE_VALUE))
                        }
                    )
                )
            }
        ).toString()

        val req = Request.Builder()
            .url(url)
            .post(queryPayload.toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
            .apply {
                if (idToken.isNotBlank()) header("Authorization", "Bearer $idToken")
            }
            .build()

        client.newCall(req).execute().use { response ->
            if (response.code == 404) return@withContext emptyList()
            if (!response.isSuccessful) {
                throw IOException("Could not load team daily call logs (HTTP ${response.code}).")
            }
            val body = response.body?.string().orEmpty()
            TeamDailyCallLogCodec.parseRunQueryResponse(body)
        }
    }

    suspend fun deleteDailyLog(
        projectId: String,
        apiKey: String,
        idToken: String,
        collectionPath: String,
        ownerUid: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (idToken.isBlank() || ownerUid.isBlank()) return@withContext false
        val docId = TeamDailyCallLogCodec.sanitizeOwnerDocId(ownerUid)
        val url = appendApiKey(docUrl(projectId, collectionPath, docId), apiKey)
        val req = Request.Builder()
            .url(url)
            .delete()
            .header("Authorization", "Bearer $idToken")
            .build()
        runCatching {
            client.newCall(req).execute().use { it.isSuccessful || it.code == 404 }
        }.getOrDefault(false)
    }
}
