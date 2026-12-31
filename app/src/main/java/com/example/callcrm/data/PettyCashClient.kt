package com.example.callcrm.data

import com.example.callcrm.model.PettyCashEntry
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

data class PettyCashTotals(
    val totalDepositsLkr: Double = 0.0,
    val totalExpensesLkr: Double = 0.0
) {
    val netBalanceLkr: Double
        get() = totalDepositsLkr - totalExpensesLkr
}

/**
 * Isolated per-entry Firestore REST client & codec for daily Petty Cash (Expenses & Deposits).
 * Uses individual `petty_cash_{safeId}` documents so concurrent entries from multiple Staff
 * never overwrite each other.
 * IMPORTANT: Never emit an `audioDate` field so legacy Web CRM audio queries never collide.
 */
object PettyCashCodec {
    const val DOC_PREFIX = "petty_cash_"
    const val PETTY_CASH_TYPE_VALUE = "daily_petty_cash"

    fun sanitizeEntryDocId(entryId: String): String {
        val clean = entryId.trim()
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .trim('_')
            .take(64)
            .ifBlank { "entry_${System.currentTimeMillis()}" }
        return "$DOC_PREFIX$clean"
    }

    fun computeTotals(entries: List<PettyCashEntry>): PettyCashTotals {
        var deposits = 0.0
        var expenses = 0.0
        entries.forEach { e ->
            if (e.amountLkr > 0.0) {
                if (e.isDeposit) deposits += e.amountLkr else expenses += e.amountLkr
            }
        }
        return PettyCashTotals(totalDepositsLkr = deposits, totalExpensesLkr = expenses)
    }

    fun buildPatchBody(entry: PettyCashEntry): String {
        val normalizedType = if (entry.isDeposit) PettyCashEntry.TYPE_DEPOSIT else PettyCashEntry.TYPE_EXPENSE
        val safeAmt = if (entry.amountLkr.isFinite() && entry.amountLkr >= 0.0) entry.amountLkr else 0.0
        val fields = JSONObject().apply {
            put("pettyCashType", strVal(PETTY_CASH_TYPE_VALUE))
            put("id", strVal(entry.id))
            put("date", strVal(entry.date))
            put("time", strVal(entry.time))
            put("type", strVal(normalizedType))
            put("amountLkr", doubleVal(safeAmt))
            put("company", strVal(entry.company))
            put("branch", strVal(entry.branch))
            put("description", strVal(entry.description))
            put("ownerUid", strVal(entry.ownerUid))
            put("ownerName", strVal(entry.ownerName))
            put("ownerEmail", strVal(entry.ownerEmail.trim().lowercase()))
            put("ownerRole", strVal(entry.ownerRole))
            put("createdAtMs", intVal(entry.createdAtMs))
        }
        return JSONObject().put("fields", fields).toString()
    }

    fun parseDocumentJson(rawJson: String): PettyCashEntry? {
        if (rawJson.isBlank()) return null
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        val fields = root.optJSONObject("fields") ?: return null
        val pType = readStr(fields, "pettyCashType")
        if (pType.isNotBlank() && pType != PETTY_CASH_TYPE_VALUE) return null
        val docNameId = root.optString("name", "")
            .substringAfterLast('/')
            .removePrefix(DOC_PREFIX)
        val id = readStr(fields, "id").ifBlank { docNameId }
        if (id.isBlank()) return null
        val rawType = readStr(fields, "type").uppercase()
        val type = if (rawType == PettyCashEntry.TYPE_DEPOSIT) PettyCashEntry.TYPE_DEPOSIT else PettyCashEntry.TYPE_EXPENSE

        return PettyCashEntry(
            id = id,
            date = readStr(fields, "date"),
            time = readStr(fields, "time"),
            type = type,
            amountLkr = readDouble(fields, "amountLkr"),
            company = readStr(fields, "company"),
            branch = readStr(fields, "branch"),
            description = readStr(fields, "description"),
            ownerUid = readStr(fields, "ownerUid"),
            ownerName = readStr(fields, "ownerName"),
            ownerEmail = readStr(fields, "ownerEmail").trim().lowercase(),
            ownerRole = readStr(fields, "ownerRole"),
            createdAtMs = readLong(fields, "createdAtMs")
        )
    }

    fun parseRunQueryResponse(rawJson: String): List<PettyCashEntry> {
        if (rawJson.isBlank()) return emptyList()
        val array = runCatching { JSONArray(rawJson) }.getOrNull() ?: return emptyList()
        val out = ArrayList<PettyCashEntry>(array.length())
        for (i in 0 until array.length()) {
            val docObj = array.optJSONObject(i)?.optJSONObject("document") ?: continue
            parseDocumentJson(docObj.toString())?.let { out.add(it) }
        }
        return out.sortedByDescending { it.createdAtMs }
    }

    private fun strVal(v: String) = JSONObject().put("stringValue", v)
    private fun intVal(v: Long) = JSONObject().put("integerValue", v.toString())
    private fun doubleVal(v: Double): JSONObject =
        if (v % 1.0 == 0.0) JSONObject().put("integerValue", v.toLong().toString())
        else JSONObject().put("doubleValue", v)
    private fun readStr(fields: JSONObject, key: String) =
        fields.optJSONObject(key)?.optString("stringValue", "") ?: ""
    private fun readLong(fields: JSONObject, key: String): Long {
        val node = fields.optJSONObject(key) ?: return 0L
        node.optString("integerValue", "").toLongOrNull()?.let { return it }
        return node.optDouble("doubleValue", 0.0).toLong()
    }
    private fun readDouble(fields: JSONObject, key: String): Double {
        val node = fields.optJSONObject(key) ?: return 0.0
        if (node.has("doubleValue")) return node.optDouble("doubleValue", 0.0)
        if (node.has("integerValue")) return node.optString("integerValue", "0").toDoubleOrNull() ?: 0.0
        return node.optString("stringValue", "0").toDoubleOrNull() ?: 0.0
    }
}

class PettyCashClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun docUrl(projectId: String, collectionPath: String, docId: String): String {
        val safeCol = DataDestinationValidator.sanitizeFirestoreSegmentOrDefault(collectionPath, "crm_records")
        val safeDoc = DataDestinationValidator.sanitizeFirestoreSegmentOrDefault(docId, "petty_cash_unknown")
        return "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents/$safeCol/$safeDoc"
    }

    private fun runQueryUrl(projectId: String): String =
        "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents:runQuery"

    private fun appendApiKey(url: String, apiKey: String): String =
        if (apiKey.isNotBlank()) "$url?key=${URLEncoder.encode(apiKey.trim(), "UTF-8")}" else url

    suspend fun upsertEntry(
        projectId: String,
        apiKey: String,
        idToken: String,
        collectionPath: String,
        entry: PettyCashEntry
    ) = withContext(Dispatchers.IO) {
        val docId = PettyCashCodec.sanitizeEntryDocId(entry.id)
        val url = appendApiKey(docUrl(projectId, collectionPath, docId), apiKey)
        val body = PettyCashCodec.buildPatchBody(entry)
        val req = Request.Builder()
            .url(url)
            .patch(body.toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
            .apply { if (idToken.isNotBlank()) header("Authorization", "Bearer $idToken") }
            .build()
        client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Could not save petty cash entry (HTTP ${response.code}).")
            }
        }
    }

    suspend fun deleteEntry(
        projectId: String,
        apiKey: String,
        idToken: String,
        collectionPath: String,
        entryId: String
    ) = withContext(Dispatchers.IO) {
        val docId = PettyCashCodec.sanitizeEntryDocId(entryId)
        val url = appendApiKey(docUrl(projectId, collectionPath, docId), apiKey)
        val req = Request.Builder()
            .url(url)
            .delete()
            .apply { if (idToken.isNotBlank()) header("Authorization", "Bearer $idToken") }
            .build()
        client.newCall(req).execute().use { response ->
            if (response.code == 404) return@withContext
            if (!response.isSuccessful) {
                throw IOException("Could not delete petty cash entry (HTTP ${response.code}).")
            }
        }
    }

    /**
     * Single-field filter on `date` so no composite Firestore index is required,
     * then verifies `pettyCashType == daily_petty_cash` client-side.
     */
    suspend fun fetchEntriesForDate(
        projectId: String,
        apiKey: String,
        idToken: String,
        collectionPath: String,
        date: String
    ): List<PettyCashEntry> = withContext(Dispatchers.IO) {
        val cleanDate = date.trim()
        if (cleanDate.isBlank()) return@withContext emptyList()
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
                            put("field", JSONObject().put("fieldPath", "date"))
                            put("op", "EQUAL")
                            put("value", JSONObject().put("stringValue", cleanDate))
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
                throw IOException("Could not load petty cash entries (HTTP ${response.code}).")
            }
            PettyCashCodec.parseRunQueryResponse(response.body?.string().orEmpty())
                .filter { it.date == cleanDate }
        }
    }

    /** Single-field filter on `pettyCashType` so no composite Firestore index is required. */
    suspend fun fetchAllEntries(
        projectId: String,
        apiKey: String,
        idToken: String,
        collectionPath: String
    ): List<PettyCashEntry> = withContext(Dispatchers.IO) {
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
                            put("field", JSONObject().put("fieldPath", "pettyCashType"))
                            put("op", "EQUAL")
                            put("value", JSONObject().put("stringValue", PettyCashCodec.PETTY_CASH_TYPE_VALUE))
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
                throw IOException("Could not load petty cash entries (HTTP ${response.code}).")
            }
            PettyCashCodec.parseRunQueryResponse(response.body?.string().orEmpty())
        }
    }
}
