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

    suspend fun fetchSharedStateRaw(projectId: String, apiKey: String): String =
        withContext(Dispatchers.IO) {
            val encodedKey = URLEncoder.encode(apiKey.trim(), "UTF-8")
            val url = "${baseDocUrl(projectId)}?key=$encodedKey"
            val request = Request.Builder()
                .url(url)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw FirestoreRestException(
                        code = response.code,
                        message = parseFirestoreError(body, response.code)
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
        mutations: List<PendingMutation>
    ): String = withContext(Dispatchers.IO) {
        if (mutations.isEmpty()) {
            return@withContext fetchSharedStateRaw(projectId, apiKey)
        }

        val maxAttempts = 6
        var lastError: Throwable? = null

        for (attempt in 1..maxAttempts) {
            val currentDocRaw = fetchSharedStateRaw(projectId, apiKey)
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
                    message = parseFirestoreError(body, response.code),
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
        currentSettings: com.example.callcrm.model.CrmWebSettings
    ): String = withContext(Dispatchers.IO) {
        val maxAttempts = 4
        var lastError: Throwable? = null

        for (attempt in 1..maxAttempts) {
            val currentDocRaw = fetchSharedStateRaw(projectId, apiKey)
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
                    message = parseFirestoreError(body, response.code),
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
        payload: com.example.callcrm.model.BossCallLogPayload
    ): String = withContext(Dispatchers.IO) {
        val patchJson = FirestoreRestCodec.buildBossCallLogsPatchBody(payload)
        val encodedKey = URLEncoder.encode(apiKey.trim(), "UTF-8")
        val url = StringBuilder(baseDocUrl(projectId))
            .append("?updateMask.fieldPaths=bossCallLogs")
            .append("&key=").append(encodedKey)
            .toString()

        val request = Request.Builder()
            .url(url)
            .patch(patchJson.toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw FirestoreRestException(
                    code = response.code,
                    message = parseFirestoreError(body, response.code)
                )
            }
            body
        }
    }

    /**
     * Atomically replaces/adds ONLY demo records (`demo_rec_*`) on the shared Firestore document
     * while preserving every real record untouched. Returns (updatedRawJson, addedDemoCount).
     */
    suspend fun upsertDemoRecordsSafely(
        projectId: String,
        apiKey: String,
        demoRecords: List<com.example.callcrm.model.CrmRecord>
    ): Pair<String, Int> = withContext(Dispatchers.IO) {
        val maxAttempts = 6
        var lastError: Throwable? = null

        for (attempt in 1..maxAttempts) {
            val currentDocRaw = fetchSharedStateRaw(projectId, apiKey)
            val (updateTime, serverValuesArray) = FirestoreRestCodec.extractRawRecordsValuesArray(currentDocRaw)
            val mergedArray = DemoDataProvider.mergeDemoValues(serverValuesArray, demoRecords)
            val patchJson = FirestoreRestCodec.buildRecordsPatchBody(mergedArray)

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
                .patch(patchJson.toRequestBody(jsonMediaType))
                .build()

            val result = client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    return@withContext body to demoRecords.size
                }
                val isConflict = response.code == 409 ||
                    response.code == 412 ||
                    body.contains("FAILED_PRECONDITION", ignoreCase = true) ||
                    body.contains("ABORTED", ignoreCase = true)
                FirestoreRestException(
                    code = response.code,
                    message = parseFirestoreError(body, response.code),
                    isPreconditionConflict = isConflict
                )
            }

            lastError = result
            if (!result.isPreconditionConflict || attempt == maxAttempts) {
                throw result
            }
            delay((250L * attempt).coerceAtMost(1200L))
        }

        throw lastError ?: FirestoreRestException(500, "Failed to add demo records")
    }

    /**
     * Atomically removes ONLY demo records (`demo_rec_*` / `source = demo_showcase` / `isDemoData = true`)
     * from the shared Firestore document while leaving every real record verbatim.
     * Returns (updatedRawJson, removedDemoCount).
     */
    suspend fun removeDemoRecordsSafely(
        projectId: String,
        apiKey: String
    ): Pair<String, Int> = withContext(Dispatchers.IO) {
        val maxAttempts = 6
        var lastError: Throwable? = null
        var totalRemoved = 0

        for (attempt in 1..maxAttempts) {
            val currentDocRaw = fetchSharedStateRaw(projectId, apiKey)
            val (updateTime, serverValuesArray) = FirestoreRestCodec.extractRawRecordsValuesArray(currentDocRaw)
            val (filteredArray, removedCount) = DemoDataProvider.filterOutDemoValues(serverValuesArray)
            if (removedCount == 0) {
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
                .patch(patchJson.toRequestBody(jsonMediaType))
                .build()

            val result = client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    totalRemoved += removedCount
                    val (_, afterValues) = FirestoreRestCodec.extractRawRecordsValuesArray(body)
                    val (_, remainingDemo) = DemoDataProvider.filterOutDemoValues(afterValues)
                    if (remainingDemo == 0 || attempt == maxAttempts) {
                        return@withContext body to totalRemoved
                    }
                    FirestoreRestException(
                        code = 409,
                        message = "Demo records re-appeared during cleanup; retrying.",
                        isPreconditionConflict = true
                    )
                } else {
                    val isConflict = response.code == 409 ||
                        response.code == 412 ||
                        body.contains("FAILED_PRECONDITION", ignoreCase = true) ||
                        body.contains("ABORTED", ignoreCase = true)
                    FirestoreRestException(
                        code = response.code,
                        message = parseFirestoreError(body, response.code),
                        isPreconditionConflict = isConflict
                    )
                }
            }

            lastError = result
            if (!result.isPreconditionConflict || attempt == maxAttempts) {
                throw result
            }
            delay((250L * attempt).coerceAtMost(1200L))
        }

        throw lastError ?: FirestoreRestException(500, "Failed to remove demo records")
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

    private fun parseFirestoreError(body: String, code: Int): String {
        return try {
            val errObj = JSONObject(body).optJSONObject("error")
            val msg = errObj?.optString("message").orEmpty()
            if (msg.isNotBlank()) "HTTP $code: $msg" else "HTTP $code"
        } catch (_: Exception) {
            "HTTP $code"
        }
    }
}
