package com.example.callcrm.data

import com.example.callcrm.model.PendingMutation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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

class FirestoreRestException(
    val code: Int,
    override val message: String,
    val isPreconditionConflict: Boolean = false
) : IOException(message)

class FirestoreRestClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun baseDocUrl(projectId: String): String {
        val cleanProject = projectId.trim()
        return "https://firestore.googleapis.com/v1/projects/$cleanProject/databases/(default)/documents/crm_records/shared_state"
    }

    private fun Request.Builder.withAuth(idToken: String): Request.Builder {
        val clean = idToken.trim()
        if (clean.isNotEmpty()) {
            header("Authorization", "Bearer $clean")
        }
        return this
    }

    suspend fun fetchSharedStateRaw(
        projectId: String,
        apiKey: String,
        idToken: String = ""
    ): String =
        withContext(Dispatchers.IO) {
            val encodedKey = URLEncoder.encode(apiKey.trim(), "UTF-8")
            val url = "${baseDocUrl(projectId)}?key=$encodedKey"
            val request = Request.Builder()
                .url(url)
                .withAuth(idToken)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw FirestoreRestException(
                        code = response.code,
                        message = parseFirestoreError(body, response.code, hasAuth = idToken.isNotBlank())
                    )
                }
                body
            }
        }

    /**
     * Executes an atomic read-merge-write with currentDocument.updateTime precondition.
     * Retries up to 4 times if the server returns 409 / FAILED_PRECONDITION / ABORTED.
     * Returns the updated raw document JSON returned by Firestore.
     */
    suspend fun applyMutationsSafely(
        projectId: String,
        apiKey: String,
        mutations: List<PendingMutation>,
        idToken: String = ""
    ): String = withContext(Dispatchers.IO) {
        if (mutations.isEmpty()) {
            return@withContext fetchSharedStateRaw(projectId, apiKey, idToken)
        }

        val maxAttempts = 6
        var lastError: Throwable? = null

        for (attempt in 1..maxAttempts) {
            val currentDocRaw = fetchSharedStateRaw(projectId, apiKey, idToken)
            val (updateTime, serverValuesArray) = FirestoreRestCodec.extractRawRecordsValuesArray(currentDocRaw)

            val mergedArray = mergeMutationsOntoArray(serverValuesArray, mutations)
            val patchJson = FirestoreRestCodec.buildRecordsPatchBody(mergedArray)

            val encodedKey = URLEncoder.encode(apiKey.trim(), "UTF-8")
            val urlBuilder = StringBuilder(baseDocUrl(projectId))
                .append("?updateMask.fieldPaths=records")
                .append("&key=").append(encodedKey)
            if (updateTime.isNotBlank()) {
                val encodedUpdateTime = URLEncoder.encode(updateTime, "UTF-8")
                urlBuilder.append("&currentDocument.updateTime=").append(encodedUpdateTime)
            }

            val request = Request.Builder()
                .url(urlBuilder.toString())
                .withAuth(idToken)
                .patch(patchJson.toRequestBody(jsonMediaType))
                .build()

            val result = client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    return@withContext body
                }
                val isConflict = response.code == 409 ||
                    response.code == 412 ||
                    body.contains("FAILED_PRECONDITION", ignoreCase = true) ||
                    body.contains("ABORTED", ignoreCase = true)

                FirestoreRestException(
                    code = response.code,
                    message = parseFirestoreError(body, response.code, hasAuth = idToken.isNotBlank()),
                    isPreconditionConflict = isConflict
                )
            }

            lastError = result
            if (!result.isPreconditionConflict || attempt == maxAttempts) {
                throw result
            }
            delay((250L * attempt).coerceAtMost(1200L))
        }

        throw lastError ?: FirestoreRestException(500, "Failed to update shared_state")
    }

    suspend fun patchAccessControlSafely(
        projectId: String,
        apiKey: String,
        config: com.example.callcrm.model.CrmAccessControlConfig,
        currentSettings: com.example.callcrm.model.CrmWebSettings,
        idToken: String = ""
    ): String = withContext(Dispatchers.IO) {
        val maxAttempts = 4
        var lastError: Throwable? = null

        for (attempt in 1..maxAttempts) {
            val currentDocRaw = fetchSharedStateRaw(projectId, apiKey, idToken)
            val updateTime = runCatching { JSONObject(currentDocRaw).optString("updateTime", "") }.getOrDefault("")
            val patchJson = FirestoreRestCodec.buildAccessControlPatchBody(config, currentSettings)

            val encodedKey = URLEncoder.encode(apiKey.trim(), "UTF-8")
            val urlBuilder = StringBuilder(baseDocUrl(projectId))
                .append("?updateMask.fieldPaths=accessControl")
                .append("&updateMask.fieldPaths=settings.companies")
                .append("&key=").append(encodedKey)
            if (updateTime.isNotBlank()) {
                urlBuilder.append("&currentDocument.updateTime=")
                    .append(URLEncoder.encode(updateTime, "UTF-8"))
            }

            val request = Request.Builder()
                .url(urlBuilder.toString())
                .withAuth(idToken)
                .patch(patchJson.toRequestBody(jsonMediaType))
                .build()

            val result = client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    return@withContext body
                }
                val isConflict = response.code == 409 ||
                    response.code == 412 ||
                    body.contains("FAILED_PRECONDITION", ignoreCase = true) ||
                    body.contains("ABORTED", ignoreCase = true)

                FirestoreRestException(
                    code = response.code,
                    message = parseFirestoreError(body, response.code, hasAuth = idToken.isNotBlank()),
                    isPreconditionConflict = isConflict
                )
            }

            lastError = result
            if (!result.isPreconditionConflict || attempt == maxAttempts) {
                throw result
            }
            delay(250L * attempt)
        }

        throw lastError ?: FirestoreRestException(500, "Failed to update accessControl")
    }

    suspend fun patchBossCallLogsSafely(
        projectId: String,
        apiKey: String,
        payload: com.example.callcrm.model.BossCallLogPayload,
        idToken: String = ""
    ): String = withContext(Dispatchers.IO) {
        val patchJson = FirestoreRestCodec.buildBossCallLogsPatchBody(payload)
        val encodedKey = URLEncoder.encode(apiKey.trim(), "UTF-8")
        val url = StringBuilder(baseDocUrl(projectId))
            .append("?updateMask.fieldPaths=bossCallLogs")
            .append("&key=").append(encodedKey)
            .toString()

        val request = Request.Builder()
            .url(url)
            .withAuth(idToken)
            .patch(patchJson.toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw FirestoreRestException(
                    code = response.code,
                    message = parseFirestoreError(body, response.code, hasAuth = idToken.isNotBlank())
                )
            }
            body
        }
    }

    /**
     * Admin-only permanent deletion of specific record IDs from the shared Firestore document.
     * Uses optimistic concurrency (`currentDocument.updateTime`) and preserves every other
     * record's raw Firestore fields verbatim. Returns (updatedRawJson, removedCount).
     */
    suspend fun deleteRecordsSafely(
        projectId: String,
        apiKey: String,
        recordIds: Set<String>,
        idToken: String = ""
    ): Pair<String, Int> = withContext(Dispatchers.IO) {
        val cleanIds = recordIds.map { it.trim() }.filter { it.isNotBlank() }.toSet()
        if (cleanIds.isEmpty()) {
            val currentDocRaw = fetchSharedStateRaw(projectId, apiKey, idToken)
            return@withContext currentDocRaw to 0
        }

        val maxAttempts = 6
        var lastError: Throwable? = null
        var totalRemoved = 0

        for (attempt in 1..maxAttempts) {
            val currentDocRaw = fetchSharedStateRaw(projectId, apiKey, idToken)
            val (updateTime, serverValuesArray) = FirestoreRestCodec.extractRawRecordsValuesArray(currentDocRaw)
            val filteredArray = JSONArray()
            var removedThisAttempt = 0
            for (i in 0 until serverValuesArray.length()) {
                val item = serverValuesArray.optJSONObject(i) ?: continue
                val idVal = item.optJSONObject("mapValue")
                    ?.optJSONObject("fields")
                    ?.optJSONObject("id")
                val idStr = FirestoreRestCodec.readString(idVal).trim()
                if (idStr.isNotEmpty() && idStr in cleanIds) {
                    removedThisAttempt++
                } else {
                    filteredArray.put(item)
                }
            }
            if (removedThisAttempt == 0) {
                return@withContext currentDocRaw to totalRemoved
            }

            val patchJson = FirestoreRestCodec.buildRecordsPatchBody(filteredArray)
            val encodedKey = URLEncoder.encode(apiKey.trim(), "UTF-8")
            val urlBuilder = StringBuilder(baseDocUrl(projectId))
                .append("?updateMask.fieldPaths=records")
                .append("&key=").append(encodedKey)
            if (updateTime.isNotBlank()) {
                urlBuilder.append("&currentDocument.updateTime=")
                    .append(URLEncoder.encode(updateTime, "UTF-8"))
            }

            val request = Request.Builder()
                .url(urlBuilder.toString())
                .withAuth(idToken)
                .patch(patchJson.toRequestBody(jsonMediaType))
                .build()

            val result = client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    totalRemoved += removedThisAttempt
                    return@withContext body to totalRemoved
                }
                val isConflict = response.code == 409 ||
                    response.code == 412 ||
                    body.contains("FAILED_PRECONDITION", ignoreCase = true) ||
                    body.contains("ABORTED", ignoreCase = true)
                FirestoreRestException(
                    code = response.code,
                    message = parseFirestoreError(body, response.code, hasAuth = idToken.isNotBlank()),
                    isPreconditionConflict = isConflict
                )
            }

            lastError = result
            if (!result.isPreconditionConflict || attempt == maxAttempts) {
                throw result
            }
            delay((250L * attempt).coerceAtMost(1200L))
        }

        throw lastError ?: FirestoreRestException(500, "Failed to delete selected records")
    }

    private fun mergeMutationsOntoArray(
        serverValues: JSONArray,
        mutations: List<PendingMutation>
    ): JSONArray {
        val working = JSONArray(serverValues.toString())

        for (mutation in mutations) {
            when (mutation) {
                is PendingMutation.AddRecord -> {
                    val existingIdx = findIndexById(working, mutation.record.id)
                    if (existingIdx == -1) {
                        working.put(FirestoreRestCodec.recordToFirestoreMapValue(mutation.record))
                    }
                }
                is PendingMutation.OverlayRecord -> {
                    val idx = findIndexById(working, mutation.recordId)
                    if (idx != -1) {
                        val item = working.optJSONObject(idx) ?: continue
                        val mapValue = item.optJSONObject("mapValue") ?: continue
                        val rawFields = mapValue.optJSONObject("fields") ?: continue
                        val mergedFields = FirestoreRestCodec.applyOverlayToRawRecordFields(
                            rawFields = rawFields,
                            overlayFields = mutation.overlayFields,
                            customValuesOverlay = mutation.customValuesOverlay
                        )
                        val updatedItem = JSONObject().apply {
                            put("mapValue", JSONObject().apply {
                                put("fields", mergedFields)
                            })
                        }
                        working.put(idx, updatedItem)
                    }
                    // Safe Sync Rule 6: If deleted on web, never re-add it.
                }
            }
        }

        return working
    }

    private fun findIndexById(values: JSONArray, targetId: String): Int {
        for (i in 0 until values.length()) {
            val idVal = values.optJSONObject(i)
                ?.optJSONObject("mapValue")
                ?.optJSONObject("fields")
                ?.optJSONObject("id")
            if (FirestoreRestCodec.readString(idVal) == targetId) {
                return i
            }
        }
        return -1
    }

    private fun parseFirestoreError(body: String, code: Int, hasAuth: Boolean = false): String {
        val serverMsg = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("").trim()
        val suffix = if (serverMsg.isNotBlank()) " ($serverMsg)" else ""
        return when (code) {
            401 -> "HTTP 401: Session expired — sign in again in Settings.$suffix"
            403 -> when {
                serverMsg.contains("referer", ignoreCase = true) ||
                    serverMsg.contains("API key", ignoreCase = true) ->
                    "HTTP 403: API key blocked — check API key restrictions in Google Cloud.$suffix"
                !hasAuth ->
                    "HTTP 403: Not signed in — sign in with email & password in Settings, or check Firestore rules.$suffix"
                else ->
                    "HTTP 403: Permission denied — check Firestore Security Rules for this account.$suffix"
            }
            404 -> "HTTP 404: CRM document not found (check Project ID)."
            429 -> "HTTP 429: Too many requests — retrying shortly."
            in 500..599 -> "HTTP $code: Firebase server busy — try again shortly."
            else -> if (serverMsg.isNotBlank()) "HTTP $code: $serverMsg" else "HTTP $code"
        }
    }
}
