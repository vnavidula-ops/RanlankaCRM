package com.example.callcrm.data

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
 * Manages the strictly ephemeral `today_temp_audio` Firestore document
 * kept completely separate from `shared_state` and `crm_records_list`
 * so daily team call recordings are NEVER saved permanently to the CRM database.
 */
object TodayTempAudioCodec {

    fun filterTodayOnly(
        items: List<TodayTempRecording>,
        today: String
    ): Pair<List<TodayTempRecording>, List<TodayTempRecording>> {
        val active = items.filter { it.callDate == today }
            .distinctBy { it.id.ifBlank { it.storagePath } }
            .sortedByDescending { it.uploadedAtMs }
        val expired = items.filter { it.callDate != today }
        return active to expired
    }

    fun parseDocumentJson(rawJson: String): List<TodayTempRecording> {
        if (rawJson.isBlank()) return emptyList()
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val values = root.optJSONObject("fields")
            ?.optJSONObject("items")
            ?.optJSONObject("arrayValue")
            ?.optJSONArray("values")
            ?: return emptyList()

        val result = ArrayList<TodayTempRecording>(values.length())
        for (i in 0 until values.length()) {
            val fields = values.optJSONObject(i)
                ?.optJSONObject("mapValue")
                ?.optJSONObject("fields") ?: continue
            val path = readStr(fields, "storagePath")
            if (path.isBlank()) continue
            result.add(
                TodayTempRecording(
                    id = readStr(fields, "id"),
                    callDate = readStr(fields, "callDate"),
                    time = readStr(fields, "time"),
                    ownerUid = readStr(fields, "ownerUid"),
                    ownerEmail = readStr(fields, "ownerEmail"),
                    ownerName = readStr(fields, "ownerName"),
                    ownerRole = readStr(fields, "ownerRole"),
                    customerName = readStr(fields, "customerName"),
                    phone = readStr(fields, "phone"),
                    company = readStr(fields, "company"),
                    direction = readStr(fields, "direction").ifBlank { "Incoming" },
                    durationText = readStr(fields, "durationText"),
                    storageBucket = readStr(fields, "storageBucket"),
                    storagePath = path,
                    fileName = readStr(fields, "fileName"),
                    mimeType = readStr(fields, "mimeType"),
                    sizeBytes = readLong(fields, "sizeBytes"),
                    uploadedAtMs = readLong(fields, "uploadedAtMs")
                )
            )
        }
        return result
    }

    fun buildPatchBody(today: String, items: List<TodayTempRecording>): String {
        val values = JSONArray()
        for (item in items.take(200)) {
            val f = JSONObject().apply {
                put("id", strVal(item.id))
                put("callDate", strVal(item.callDate))
                put("time", strVal(item.time))
                put("ownerUid", strVal(item.ownerUid))
                put("ownerEmail", strVal(item.ownerEmail))
                put("ownerName", strVal(item.ownerName))
                put("ownerRole", strVal(item.ownerRole))
                put("customerName", strVal(item.customerName))
                put("phone", strVal(item.phone))
                put("company", strVal(item.company))
                put("direction", strVal(item.direction))
                put("durationText", strVal(item.durationText))
                put("storageBucket", strVal(item.storageBucket))
                put("storagePath", strVal(item.storagePath))
                put("fileName", strVal(item.fileName))
                put("mimeType", strVal(item.mimeType))
                put("sizeBytes", intVal(item.sizeBytes))
                put("uploadedAtMs", intVal(item.uploadedAtMs))
            }
            values.put(JSONObject().apply {
                put("mapValue", JSONObject().apply { put("fields", f) })
            })
        }
        val fields = JSONObject().apply {
            put("date", strVal(today))
            put("updatedAtMs", intVal(System.currentTimeMillis()))
            put("items", JSONObject().apply {
                put("arrayValue", JSONObject().apply { put("values", values) })
            })
        }
        return JSONObject().apply { put("fields", fields) }.toString()
    }

    private fun strVal(v: String) = JSONObject().put("stringValue", v)
    private fun intVal(v: Long) = JSONObject().put("integerValue", v.toString())

    private fun readStr(fields: JSONObject, key: String): String {
        val node = fields.optJSONObject(key) ?: return ""
        return node.optString("stringValue", "")
    }

    private fun readLong(fields: JSONObject, key: String): Long {
        val node = fields.optJSONObject(key) ?: return 0L
        node.optString("integerValue", "").toLongOrNull()?.let { return it }
        return node.optDouble("doubleValue", 0.0).toLong()
    }
}

class TodayTempAudioClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun docUrl(projectId: String, collectionPath: String, docId: String = TEMP_DOC_ID): String {
        val safeCol = DataDestinationValidator.sanitizeFirestoreSegmentOrDefault(collectionPath, "crm_records")
        val safeDoc = DataDestinationValidator.sanitizeFirestoreSegmentOrDefault(docId, TEMP_DOC_ID)
        return "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents/$safeCol/$safeDoc"
    }

    suspend fun fetchItems(
        projectId: String,
        apiKey: String,
        idToken: String,
        collectionPath: String
    ): List<TodayTempRecording> = withContext(Dispatchers.IO) {
        val url = buildString {
            append(docUrl(projectId, collectionPath))
            if (apiKey.isNotBlank()) {
                append("?key=").append(URLEncoder.encode(apiKey.trim(), "UTF-8"))
            }
        }
        val req = Request.Builder().url(url).get().apply {
            if (idToken.isNotBlank()) header("Authorization", "Bearer $idToken")
        }.build()
        client.newCall(req).execute().use { response ->
            if (response.code == 404) return@withContext emptyList()
            if (!response.isSuccessful) {
                throw IOException("Could not load today's temp recordings (HTTP ${response.code}).")
            }
            val body = response.body?.string().orEmpty()
            TodayTempAudioCodec.parseDocumentJson(body)
        }
    }

    suspend fun saveItems(
        projectId: String,
        apiKey: String,
        today: String,
        items: List<TodayTempRecording>,
        idToken: String,
        collectionPath: String
    ) = withContext(Dispatchers.IO) {
        val url = buildString {
            append(docUrl(projectId, collectionPath))
            if (apiKey.isNotBlank()) {
                append("?key=").append(URLEncoder.encode(apiKey.trim(), "UTF-8"))
            }
        }
        val body = TodayTempAudioCodec.buildPatchBody(today, items)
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
                throw IOException("Could not update today's temp recordings (HTTP ${response.code}).")
            }
        }
    }

    companion object {
        const val TEMP_DOC_ID = "today_temp_audio"
    }
}
