package com.example.callcrm.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class FirebaseAuthTokens(
    val email: String,
    val idToken: String,
    val refreshToken: String,
    val localId: String
)

class FirebaseAuthRestClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun signInWithPassword(
        apiKey: String,
        email: String,
        password: String
    ): Result<FirebaseAuthTokens> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("email", email.trim())
            put("password", password)
            put("returnSecureToken", true)
        }
        postIdentityRequest(
            endpoint = "accounts:signInWithPassword",
            apiKey = apiKey,
            payload = payload
        )
    }

    suspend fun signUpWithPassword(
        apiKey: String,
        email: String,
        password: String
    ): Result<FirebaseAuthTokens> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("email", email.trim())
            put("password", password)
            put("returnSecureToken", true)
        }
        postIdentityRequest(
            endpoint = "accounts:signUp",
            apiKey = apiKey,
            payload = payload
        )
    }

    suspend fun updatePassword(
        apiKey: String,
        idToken: String,
        newPassword: String
    ): Result<FirebaseAuthTokens> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("idToken", idToken)
            put("password", newPassword)
            put("returnSecureToken", true)
        }
        postIdentityRequest(
            endpoint = "accounts:update",
            apiKey = apiKey,
            payload = payload
        )
    }

    suspend fun sendPasswordResetEmail(
        apiKey: String,
        email: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedKey = URLEncoder.encode(apiKey.trim(), "UTF-8")
            val url = "https://identitytoolkit.googleapis.com/v1/accounts:sendOobCode?key=$encodedKey"
            val payload = JSONObject().apply {
                put("requestType", "PASSWORD_RESET")
                put("email", email.trim())
            }
            val req = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val code = runCatching {
                        JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("")
                    throw IOException(humanizeFirebaseAuthError(code, response.code))
                }
            }
        }
    }

    suspend fun refreshIdToken(
        apiKey: String,
        refreshToken: String
    ): Result<FirebaseAuthTokens> = withContext(Dispatchers.IO) {
        if (refreshToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Missing refresh token"))
        }
        runCatching {
            val encodedKey = URLEncoder.encode(apiKey.trim(), "UTF-8")
            val url = "https://securetoken.googleapis.com/v1/token?key=$encodedKey"
            val payload = JSONObject().apply {
                put("grant_type", "refresh_token")
                put("refresh_token", refreshToken.trim())
            }
            val req = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("Session refresh failed (HTTP ${response.code})")
                }
                val json = JSONObject(raw)
                FirebaseAuthTokens(
                    email = "",
                    idToken = json.optString("id_token", ""),
                    refreshToken = json.optString("refresh_token", refreshToken),
                    localId = json.optString("user_id", "")
                )
            }
        }
    }

    private fun postIdentityRequest(
        endpoint: String,
        apiKey: String,
        payload: JSONObject
    ): Result<FirebaseAuthTokens> {
        return runCatching {
            val encodedKey = URLEncoder.encode(apiKey.trim(), "UTF-8")
            val url = "https://identitytoolkit.googleapis.com/v1/$endpoint?key=$encodedKey"
            val req = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val code = runCatching {
                        JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("")
                    throw IOException(humanizeFirebaseAuthError(code, response.code))
                }
                val json = JSONObject(raw)
                FirebaseAuthTokens(
                    email = json.optString("email", payload.optString("email", "")),
                    idToken = json.optString("idToken", ""),
                    refreshToken = json.optString("refreshToken", ""),
                    localId = json.optString("localId", "")
                )
            }
        }
    }

    companion object {
        // SHA-256 digest used solely for one-time verification of the initial setup code before Firebase Auth migration.
        private const val INITIAL_SETUP_DIGEST =
            "a665a45920422f9d417e4867efdc4fb8a04a1f3fff1fa07e998e86f7f7a27ae3"

        fun matchesInitialSetupPassword(candidate: String): Boolean {
            if (candidate.isEmpty()) return false
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(candidate.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            return digest == INITIAL_SETUP_DIGEST
        }

        fun humanizeFirebaseAuthError(rawCode: String, httpCode: Int): String {
            val upper = rawCode.uppercase()
            return when {
                upper.contains("INVALID_LOGIN_CREDENTIALS") ||
                    upper.contains("INVALID_PASSWORD") ||
                    upper.contains("EMAIL_NOT_FOUND") ->
                    "Incorrect email or password."
                upper.contains("WEAK_PASSWORD") ->
                    "Password must be at least 6 characters for Firebase Authentication."
                upper.contains("EMAIL_EXISTS") ->
                    "This email already has an account in Firebase Authentication."
                upper.contains("INVALID_EMAIL") ->
                    "Please enter a valid email address."
                upper.contains("OPERATION_NOT_ALLOWED") ->
                    "Enable Email/Password sign-in in Firebase Console -> Authentication -> Sign-in method."
                upper.contains("TOO_MANY_ATTEMPTS") ->
                    "Too many failed attempts. Please wait a moment and try again."
                upper.contains("INVALID_ID_TOKEN") || upper.contains("TOKEN_EXPIRED") ->
                    "Session expired. Please re-enter your current password."
                rawCode.isNotBlank() -> rawCode
                else -> "Authentication error (HTTP $httpCode)"
            }
        }
    }
}
