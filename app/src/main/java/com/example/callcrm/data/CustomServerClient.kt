package com.example.callcrm.data

import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.PendingMutation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit

object DataDestinationValidator {

    private val SAFE_SEGMENT_REGEX = Regex("^[A-Za-z0-9_-]{1,64}$")
    private val IPV4_REGEX = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")

    fun validateFirestoreSegment(raw: String, fieldLabel: String): Result<String> {
        val clean = raw.trim()
        if (clean.isEmpty()) {
            return Result.failure(IllegalArgumentException("$fieldLabel cannot be empty."))
        }
        if (!SAFE_SEGMENT_REGEX.matches(clean)) {
            return Result.failure(
                IllegalArgumentException("$fieldLabel may only contain letters, numbers, '-' or '_' (no slashes or spaces).")
            )
        }
        return Result.success(clean)
    }

    fun sanitizeFirestoreSegmentOrDefault(raw: String, defaultValue: String): String {
        val clean = raw.trim()
        return if (SAFE_SEGMENT_REGEX.matches(clean)) clean else defaultValue
    }

    fun validateProjectId(raw: String): Result<String> {
        val clean = raw.trim()
        if (clean.isEmpty() || !SAFE_SEGMENT_REGEX.matches(clean)) {
            return Result.failure(
                IllegalArgumentException("Project ID may only contain letters, numbers, '-' or '_'.")
            )
        }
        return Result.success(clean)
    }

    /**
     * Validates an external custom server endpoint URL:
     * - Must use https:// exclusively
     * - Must not embed userinfo (user:pass@host)
     * - Must not target loopback, link-local metadata, or private RFC1918 IP addresses
     */
    fun validateHttpsEndpointUrl(raw: String): Result<String> {
        val clean = raw.trim()
        if (clean.isEmpty()) {
            return Result.failure(IllegalArgumentException("Server URL cannot be empty."))
        }
        val uri = runCatching { URI(clean) }.getOrElse {
            return Result.failure(IllegalArgumentException("Enter a valid HTTPS server URL."))
        }
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme != "https") {
            return Result.failure(IllegalArgumentException("Server URL must start with https:// for security."))
        }
        if (!uri.rawUserInfo.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Do not embed credentials inside the URL. Use the Auth Token field instead."))
        }
        val host = uri.host?.trim()?.lowercase(Locale.US)?.removePrefix("[")?.removeSuffix("]").orEmpty()
        if (host.isEmpty()) {
            return Result.failure(IllegalArgumentException("Server URL must include a valid domain name."))
        }
        if (isDisallowedHost(host)) {
            return Result.failure(
                IllegalArgumentException("Local, loopback, or private network addresses are blocked for security.")
            )
        }
        return Result.success(clean)
    }

    private fun isDisallowedHost(host: String): Boolean {
        if (host == "localhost" ||
            host.endsWith(".localhost") ||
            host.endsWith(".local") ||
            host == "::1" ||
            host == "0:0:0:0:0:0:0:1" ||
            host.startsWith("fe80:") ||
            host.startsWith("fc") ||
            host.startsWith("fd")
        ) {
            return true
        }
        val ipMatch = IPV4_REGEX.matchEntire(host) ?: return false
        val octets = ipMatch.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
        if (octets.size != 4 || octets.any { it !in 0..255 }) return true
        val (a, b) = octets[0] to octets[1]
        return a == 0 ||
            a == 10 ||
            a == 127 ||
            (a == 169 && b == 254) ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168)
    }
}

class CustomServerClient {

    // Disable automatic redirects so Bearer tokens are never forwarded to another host.
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun testConnection(
        endpointUrl: String,
        bearerToken: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        val validUrl = DataDestinationValidator.validateHttpsEndpointUrl(endpointUrl)
            .getOrElse { return@withContext Result.failure(it) }
        val payload = JSONObject()
            .put("event", "test_ping")
            .put("source", "android_callcrm")
            .put("timestampMs", System.currentTimeMillis())
        postJson(validUrl, bearerToken, payload)
    }

    suspend fun mirrorMutations(
        endpointUrl: String,
        bearerToken: String,
        mutations: List<PendingMutation>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (mutations.isEmpty()) return@withContext Result.success(Unit)
        val validUrl = DataDestinationValidator.validateHttpsEndpointUrl(endpointUrl)
            .getOrElse { return@withContext Result.failure(it) }

        var firstFailure: Throwable? = null
        for (mutation in mutations) {
            val payload = when (mutation) {
                is PendingMutation.AddRecord -> JSONObject()
                    .put("event", "add_record")
                    .put("source", "android_callcrm")
                    .put("timestampMs", mutation.createdAtMillis)
                    .put("record", recordToJson(mutation.record))
                is PendingMutation.OverlayRecord -> JSONObject()
                    .put("event", "update_record")
                    .put("source", "android_callcrm")
                    .put("timestampMs", mutation.createdAtMillis)
                    .put("recordId", mutation.recordId)
                    .put("overlayFields", mapToJson(mutation.overlayFields))
                    .put("customValuesOverlay", stringMapToJson(mutation.customValuesOverlay))
            }
            val res = postJson(validUrl, bearerToken, payload)
            if (res.isFailure && firstFailure == null) {
                firstFailure = res.exceptionOrNull()
            }
        }
        val err = firstFailure
        if (err != null) Result.failure(err) else Result.success(Unit)
    }

    suspend fun mirrorDeleteIds(
        endpointUrl: String,
        bearerToken: String,
        deletedIds: Set<String>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (deletedIds.isEmpty()) return@withContext Result.success(Unit)
        val validUrl = DataDestinationValidator.validateHttpsEndpointUrl(endpointUrl)
            .getOrElse { return@withContext Result.failure(it) }
        val payload = JSONObject()
            .put("event", "delete_records")
            .put("source", "android_callcrm")
            .put("timestampMs", System.currentTimeMillis())
            .put("deletedIds", JSONArray(deletedIds.toList()))
        postJson(validUrl, bearerToken, payload).map { }
    }

    private fun postJson(
        url: String,
        bearerToken: String,
        payload: JSONObject
    ): Result<String> = runCatching {
        val builder = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
        val cleanToken = bearerToken.trim()
        if (cleanToken.isNotEmpty()) {
            builder.header("Authorization", "Bearer $cleanToken")
        }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Server returned HTTP ${response.code}")
            }
            "HTTP ${response.code} OK"
        }
    }

    private fun recordToJson(r: CrmRecord): JSONObject = JSONObject().apply {
        put("id", r.id)
        put("callDate", r.callDate)
        put("time", r.time)
        put("company", r.company)
        put("customerName", r.customerName)
        put("phone", r.phone)
        put("location", r.location)
        put("callType", r.callType)
        put("status", r.status)
        put("branch", r.branch)
        put("apptDate", r.apptDate)
        put("apptTime", r.apptTime)
        put("callDuration", r.callDuration)
        put("note", r.note)
        put("nic", r.nic)
        put("showroom", r.showroom)
        put("weightGrams", r.weightGrams)
        put("ratePerGram", r.ratePerGram)
        put("dealValue", r.dealValue)
        put("detailsShared", r.detailsShared)
        put("followUpDone", r.followUpDone)
        put("addToFollowUps", r.addToFollowUps)
        put("isWalkIn", r.isWalkIn)
        put("cancelled", r.cancelled)
        put("cancelReason", r.cancelReason)
        put("manualRegular", r.manualRegular)
        put("createdById", r.createdById)
        put("createdByName", r.createdByName)
        put("source", r.source)
        put("createdAtMs", r.createdAtMs)
        put("customValues", stringMapToJson(r.customValues))
    }

    private fun mapToJson(map: Map<String, Any?>): JSONObject = JSONObject().apply {
        map.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) }
    }

    private fun stringMapToJson(map: Map<String, String>?): JSONObject = JSONObject().apply {
        map?.forEach { (k, v) -> put(k, v) }
    }
}
