package com.example.callcrm.data

import com.example.callcrm.model.TeamMemberPresence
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
 * Isolated per-user Firestore REST client & codec for real-time online/offline presence
 * and monthly active days (`presence_{safeUid}`).
 * IMPORTANT: Never emit an `audioDate` field so legacy Web CRM audio queries never collide.
 */
object TeamPresenceCodec {
    const val DOC_PREFIX = "presence_"
    const val PRESENCE_TYPE_VALUE = "daily_team_presence"
    const val MAX_ACTIVE_DATES = 90

    fun sanitizeOwnerDocId(ownerUid: String): String {
        val clean = ownerUid.trim()
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .trim('_')
            .take(60)
            .ifBlank { "unknown_user" }
        return "$DOC_PREFIX$clean"
    }

    fun recordHeartbeat(
        existing: TeamMemberPresence?,
        ownerUid: String,
        ownerEmail: String,
        ownerName: String,
        ownerRole: String,
        nowDate: String,
        nowTime: String,
        nowMs: Long,
        isOnline: Boolean
    ): TeamMemberPresence {
        val sameDay = existing != null && existing.lastDate == nowDate
        val firstOnline = when {
            isOnline && sameDay && existing!!.firstOnlineAtToday.isNotBlank() -> existing.firstOnlineAtToday
            isOnline -> nowTime
            sameDay -> existing!!.firstOnlineAtToday
            else -> ""
        }
        val lastOnline = when {
            isOnline -> nowTime
            sameDay -> existing!!.lastOnlineAtToday
            else -> ""
        }
        val lastOffline = when {
            !isOnline -> nowTime
            sameDay -> existing!!.lastOfflineAtToday
            else -> ""
        }
        val mergedDates = buildList {
            existing?.activeDates?.forEach { d ->
                val clean = d.trim()
                if (clean.length == 10) add(clean)
            }
            if (isOnline && nowDate.length == 10) add(nowDate)
        }.distinct().sortedDescending().take(MAX_ACTIVE_DATES).sorted()

        return TeamMemberPresence(
            ownerUid = ownerUid,
            ownerEmail = ownerEmail.trim().lowercase(),
            ownerName = ownerName.ifBlank { ownerRole.ifBlank { "Team Member" } },
            ownerRole = ownerRole,
            isOnline = isOnline,
            lastDate = nowDate,
            firstOnlineAtToday = firstOnline,
            lastOnlineAtToday = lastOnline,
            lastOfflineAtToday = lastOffline,
            lastHeartbeatMillis = nowMs,
            activeDates = mergedDates
        )
    }

    /** Strips sensitive attendance timestamps/active days for non-Super-Admin managerial viewers. */
    fun stripForManagerialViewer(presence: TeamMemberPresence, nowMs: Long, today: String): TeamMemberPresence {
        return TeamMemberPresence(
            ownerUid = presence.ownerUid,
            ownerEmail = presence.ownerEmail,
            ownerName = presence.ownerName,
            ownerRole = presence.ownerRole,
            isOnline = presence.isEffectivelyOnline(nowMs, today),
            lastDate = if (presence.isEffectivelyOnline(nowMs, today)) today else "",
            firstOnlineAtToday = "",
            lastOnlineAtToday = "",
            lastOfflineAtToday = "",
            lastHeartbeatMillis = if (presence.isEffectivelyOnline(nowMs, today)) nowMs else 0L,
            activeDates = emptyList()
        )
    }

    /**
     * Scopes presence records by viewer role & assigned companies:
     * - Super Admin: receives full raw records for all users.
     * - Staff: receives empty list.
     * - Normal Admin / Boss / Manager: excludes Super Admin, filters to staff matching the viewer's
     *   assigned companies (when restricted), and strips timestamps & monthly active days.
     */
    fun filterForViewer(
        raw: List<TeamMemberPresence>,
        session: com.example.callcrm.model.AuthSessionState,
        access: com.example.callcrm.model.CrmAccessControlConfig,
        nowMs: Long,
        today: String
    ): List<TeamMemberPresence> {
        val isSuper = session.isSuperAdmin
        val isManagerial = access.isManagerialSession(session)
        if (!isSuper && !isManagerial) return emptyList()

        val viewerFiltered = if (isSuper) {
            raw
        } else {
            val viewerAccount = access.findAccountForSession(session)
            val explicitViewerCompanies = viewerAccount?.assignedCompanies
                .orEmpty()
                .map { it.trim() }
                .filter { it.isNotBlank() }
            val viewerCompanies = when {
                explicitViewerCompanies.isNotEmpty() -> explicitViewerCompanies
                session.isAdmin -> emptyList() // unrestricted normal Admin sees all non-Super-Admin staff
                else -> access.companiesForSession(session)
            }
            val viewerCompanyKeys = viewerCompanies.map { normalizeCompanyKey(it) }.toSet()

            raw.filter { p ->
                if (p.ownerRole.equals(com.example.callcrm.model.CrmUserRole.SUPER_ADMIN.name, ignoreCase = true)) {
                    return@filter false
                }
                if (viewerCompanyKeys.isEmpty()) {
                    return@filter true
                }
                val targetAccount = access.accounts.firstOrNull { acc ->
                    (p.ownerEmail.isNotBlank() && acc.email.equals(p.ownerEmail, ignoreCase = true)) ||
                        (p.ownerUid.isNotBlank() && acc.uid.isNotBlank() && acc.uid == p.ownerUid)
                }
                if (targetAccount == null) {
                    return@filter false
                }
                val targetCompanies = targetAccount.assignedCompanies
                    .ifEmpty { access.companiesForRole(targetAccount.role) }
                targetCompanies.any { normalizeCompanyKey(it) in viewerCompanyKeys }
            }.map { stripForManagerialViewer(it, nowMs, today) }
        }

        return viewerFiltered.sortedWith(
            compareByDescending<TeamMemberPresence> { it.isEffectivelyOnline(nowMs, today) }
                .thenBy { it.ownerName.lowercase() }
        )
    }

    private fun normalizeCompanyKey(raw: String): String {
        val code = com.example.callcrm.util.FormatUtils.extractCompanyCode(raw).trim().lowercase()
        return code.ifBlank { raw.trim().lowercase() }
    }

    fun buildPatchBody(presence: TeamMemberPresence): String {
        val datesArr = JSONArray()
        presence.activeDates.distinct().sorted().takeLast(MAX_ACTIVE_DATES).forEach { d ->
            if (d.isNotBlank()) datesArr.put(strVal(d))
        }
        val fields = JSONObject().apply {
            put("presenceType", strVal(PRESENCE_TYPE_VALUE))
            put("ownerUid", strVal(presence.ownerUid))
            put("ownerEmail", strVal(presence.ownerEmail.trim().lowercase()))
            put("ownerName", strVal(presence.ownerName))
            put("ownerRole", strVal(presence.ownerRole))
            put("isOnline", boolVal(presence.isOnline))
            put("lastDate", strVal(presence.lastDate))
            put("firstOnlineAtToday", strVal(presence.firstOnlineAtToday))
            put("lastOnlineAtToday", strVal(presence.lastOnlineAtToday))
            put("lastOfflineAtToday", strVal(presence.lastOfflineAtToday))
            put("lastHeartbeatMillis", intVal(presence.lastHeartbeatMillis))
            put("activeDates", JSONObject().put("arrayValue", JSONObject().put("values", datesArr)))
        }
        return JSONObject().put("fields", fields).toString()
    }

    fun parseDocumentJson(rawJson: String): TeamMemberPresence? {
        if (rawJson.isBlank()) return null
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        val fields = root.optJSONObject("fields") ?: return null
        val pType = readStr(fields, "presenceType")
        if (pType.isNotBlank() && pType != PRESENCE_TYPE_VALUE) return null
        val docNameUid = root.optString("name", "")
            .substringAfterLast('/')
            .removePrefix(DOC_PREFIX)
        val ownerUid = readStr(fields, "ownerUid").ifBlank { docNameUid }
        if (ownerUid.isBlank()) return null

        val arr = fields.optJSONObject("activeDates")
            ?.optJSONObject("arrayValue")
            ?.optJSONArray("values")
        val dates = mutableListOf<String>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i)?.optString("stringValue", "").orEmpty().trim()
                if (s.length == 10) dates.add(s)
            }
        }

        return TeamMemberPresence(
            ownerUid = ownerUid,
            ownerEmail = readStr(fields, "ownerEmail").trim().lowercase(),
            ownerName = readStr(fields, "ownerName"),
            ownerRole = readStr(fields, "ownerRole"),
            isOnline = readBool(fields, "isOnline"),
            lastDate = readStr(fields, "lastDate"),
            firstOnlineAtToday = readStr(fields, "firstOnlineAtToday"),
            lastOnlineAtToday = readStr(fields, "lastOnlineAtToday"),
            lastOfflineAtToday = readStr(fields, "lastOfflineAtToday"),
            lastHeartbeatMillis = readLong(fields, "lastHeartbeatMillis"),
            activeDates = dates.distinct().sorted()
        )
    }

    fun parseRunQueryResponse(rawJson: String): List<TeamMemberPresence> {
        if (rawJson.isBlank()) return emptyList()
        val array = runCatching { JSONArray(rawJson) }.getOrNull() ?: return emptyList()
        val out = ArrayList<TeamMemberPresence>(array.length())
        for (i in 0 until array.length()) {
            val docObj = array.optJSONObject(i)?.optJSONObject("document") ?: continue
            parseDocumentJson(docObj.toString())?.let { out.add(it) }
        }
        return out
    }

    private fun strVal(v: String) = JSONObject().put("stringValue", v)
    private fun intVal(v: Long) = JSONObject().put("integerValue", v.toString())
    private fun boolVal(v: Boolean) = JSONObject().put("booleanValue", v)
    private fun readStr(fields: JSONObject, key: String) =
        fields.optJSONObject(key)?.optString("stringValue", "") ?: ""
    private fun readBool(fields: JSONObject, key: String) =
        fields.optJSONObject(key)?.optBoolean("booleanValue", false) ?: false
    private fun readLong(fields: JSONObject, key: String): Long {
        val node = fields.optJSONObject(key) ?: return 0L
        node.optString("integerValue", "").toLongOrNull()?.let { return it }
        return node.optDouble("doubleValue", 0.0).toLong()
    }
}

class TeamPresenceClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun docUrl(projectId: String, collectionPath: String, docId: String): String {
        val safeCol = DataDestinationValidator.sanitizeFirestoreSegmentOrDefault(collectionPath, "crm_records")
        val safeDoc = DataDestinationValidator.sanitizeFirestoreSegmentOrDefault(docId, "presence_unknown")
        return "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents/$safeCol/$safeDoc"
    }

    private fun runQueryUrl(projectId: String): String =
        "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents:runQuery"

    private fun appendApiKey(url: String, apiKey: String): String =
        if (apiKey.isNotBlank()) "$url?key=${URLEncoder.encode(apiKey.trim(), "UTF-8")}" else url

    suspend fun fetchPresence(
        projectId: String,
        apiKey: String,
        idToken: String,
        collectionPath: String,
        ownerUid: String
    ): TeamMemberPresence? = withContext(Dispatchers.IO) {
        val docId = TeamPresenceCodec.sanitizeOwnerDocId(ownerUid)
        val url = appendApiKey(docUrl(projectId, collectionPath, docId), apiKey)
        val req = Request.Builder()
            .url(url)
            .get()
            .apply { if (idToken.isNotBlank()) header("Authorization", "Bearer $idToken") }
            .build()
        client.newCall(req).execute().use { response ->
            if (response.code == 404) return@withContext null
            if (!response.isSuccessful) {
                throw IOException("Could not load presence (HTTP ${response.code}).")
            }
            TeamPresenceCodec.parseDocumentJson(response.body?.string().orEmpty())
        }
    }

    suspend fun upsertPresence(
        projectId: String,
        apiKey: String,
        idToken: String,
        collectionPath: String,
        presence: TeamMemberPresence
    ) = withContext(Dispatchers.IO) {
        val docId = TeamPresenceCodec.sanitizeOwnerDocId(presence.ownerUid)
        val url = appendApiKey(docUrl(projectId, collectionPath, docId), apiKey)
        val body = TeamPresenceCodec.buildPatchBody(presence)
        val req = Request.Builder()
            .url(url)
            .patch(body.toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
            .apply { if (idToken.isNotBlank()) header("Authorization", "Bearer $idToken") }
            .build()
        client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Could not update presence (HTTP ${response.code}).")
            }
        }
    }

    /** Single-field filter on `presenceType` so no composite Firestore index is needed. */
    suspend fun fetchAllPresence(
        projectId: String,
        apiKey: String,
        idToken: String,
        collectionPath: String
    ): List<TeamMemberPresence> = withContext(Dispatchers.IO) {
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
                            put("field", JSONObject().put("fieldPath", "presenceType"))
                            put("op", "EQUAL")
                            put("value", JSONObject().put("stringValue", TeamPresenceCodec.PRESENCE_TYPE_VALUE))
                        }
                    )
                )
            }
        ).toString()

        val req = Request.Builder()
            .url(url)
            .post(queryPayload.toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
            .apply { if (idToken.isNotBlank()) header("Authorization", "Bearer $idToken") }
            .build()
        client.newCall(req).execute().use { response ->
            if (response.code == 404) return@withContext emptyList()
            if (!response.isSuccessful) {
                throw IOException("Could not load team presence (HTTP ${response.code}).")
            }
            TeamPresenceCodec.parseRunQueryResponse(response.body?.string().orEmpty())
        }
    }
}
