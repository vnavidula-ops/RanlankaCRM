package com.example.callcrm.data

import android.content.Context
import android.net.Uri
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.util.CustomerMetaKeys
import com.example.callcrm.util.FormatUtils
import com.example.callcrm.util.SummaryReportCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class PrivateSlipUploadResult(
    val uploadedToFirebaseStorage: Boolean,
    val storageBucket: String,
    val storagePath: String,
    val localCacheFileName: String,
    val warningMessage: String? = null
)

data class CallRecordingUploadResult(
    val cachedLocally: Boolean,
    val uploadedToFirebaseStorage: Boolean,
    val storageBucket: String,
    val storagePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val localCacheFileName: String,
    val warningMessage: String? = null
)

class FirebaseStorageRestClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(40, TimeUnit.SECONDS)
        .build()

    private val jpegMediaType = "image/jpeg".toMediaType()

    suspend fun saveAndUploadPrivateSlip(
        context: Context,
        recordId: String,
        company: String,
        jpegBytes: ByteArray,
        idToken: String
    ): PrivateSlipUploadResult = withContext(Dispatchers.IO) {
        val localDir = File(context.filesDir, LOCAL_SLIPS_DIR).apply { mkdirs() }
        val localFile = File(localDir, "$recordId.jpg")
        localFile.writeBytes(jpegBytes)

        val objectPath = buildObjectPath(company = company, recordId = recordId)
        val encodedName = URLEncoder.encode(objectPath, "UTF-8")
        val url = "https://firebasestorage.googleapis.com/v0/b/$DEFAULT_STORAGE_BUCKET/o?uploadType=media&name=$encodedName"

        val uploadOutcome = runCatching {
            val reqBuilder = Request.Builder()
                .url(url)
                .post(jpegBytes.toRequestBody(jpegMediaType))
                .header("Content-Type", "image/jpeg")
            if (idToken.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $idToken")
            }
            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    val bodySnippet = response.body?.string().orEmpty().take(180)
                    throw IOException("Storage HTTP ${response.code}: $bodySnippet")
                }
            }
        }

        PrivateSlipUploadResult(
            uploadedToFirebaseStorage = uploadOutcome.isSuccess,
            storageBucket = DEFAULT_STORAGE_BUCKET,
            storagePath = objectPath,
            localCacheFileName = "$recordId.jpg",
            warningMessage = uploadOutcome.exceptionOrNull()?.message
        )
    }

    suspend fun loadAuthorizedSlipBytes(
        context: Context,
        record: CrmRecord,
        activeRole: CrmUserRole,
        accessControl: CrmAccessControlConfig,
        idToken: String,
        allowedCompaniesOverride: List<String>? = null
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        if (!SummaryReportCalculator.canUserAccessRecord(record, activeRole, accessControl, allowedCompaniesOverride)) {
            return@withContext Result.failure(
                SecurityException("Access restricted: ${activeRole.displayName} cannot view photos for ${record.company.ifBlank { "this company" }}.")
            )
        }

        val storagePath = record.customValues["photoStoragePath"].orEmpty().trim()
        val bucket = record.customValues["photoStorageBucket"].orEmpty().trim()
            .ifBlank { DEFAULT_STORAGE_BUCKET }

        if (storagePath.isBlank() && record.id.isBlank()) {
            return@withContext Result.failure(IllegalStateException("No slip photo attached to this record."))
        }

        val localDir = File(context.filesDir, LOCAL_SLIPS_DIR)
        val localFile = File(localDir, "${record.id}.jpg")
        if (localFile.exists() && localFile.length() > 0L) {
            return@withContext runCatching { localFile.readBytes() }
        }

        if (storagePath.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Slip photo reference missing."))
        }

        runCatching {
            val encodedPath = URLEncoder.encode(storagePath, "UTF-8")
            val url = "https://firebasestorage.googleapis.com/v0/b/$bucket/o/$encodedPath?alt=media"
            val reqBuilder = Request.Builder().url(url).get()
            if (idToken.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $idToken")
            }
            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    val msg = when (response.code) {
                        401, 403 -> "Private photo access requires an authorized Firebase session (HTTP ${response.code})."
                        404 -> "Slip photo not found in private Firebase Storage yet."
                        else -> "Unable to load photo (HTTP ${response.code})."
                    }
                    throw IOException(msg)
                }
                val bytes = response.body?.bytes() ?: throw IOException("Empty photo response.")
                localDir.mkdirs()
                runCatching { localFile.writeBytes(bytes) }
                bytes
            }
        }
    }

    suspend fun saveAndUploadCallRecording(
        context: Context,
        recordId: String,
        company: String,
        audioUriString: String,
        displayName: String,
        idToken: String,
        bucketOverride: String = "",
        objectPathPrefix: String = "call_recordings"
    ): CallRecordingUploadResult = withContext(Dispatchers.IO) {
        val cleanBucket = bucketOverride.trim().ifBlank { DEFAULT_STORAGE_BUCKET }
        val uri = runCatching { Uri.parse(audioUriString.trim()) }.getOrNull()
        val scheme = uri?.scheme?.lowercase(Locale.US).orEmpty()
        if (uri == null || (scheme != "content" && scheme != "file")) {
            return@withContext CallRecordingUploadResult(
                cachedLocally = false,
                uploadedToFirebaseStorage = false,
                storageBucket = cleanBucket,
                storagePath = "",
                mimeType = "",
                sizeBytes = 0L,
                localCacheFileName = "",
                warningMessage = "Invalid local recording URI."
            )
        }

        val detectedMime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            ?.takeIf { it.startsWith("audio/") }
            ?: inferAudioMimeType(displayName.ifBlank { uri.lastPathSegment.orEmpty() })
        val extension = extensionForAudio(displayName, detectedMime)

        val audioBytes = runCatching {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IOException("Unable to read selected recording file.")
            input.use { stream ->
                val buffer = ByteArray(16 * 1024)
                val out = ByteArrayOutputStream()
                var total = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > MAX_RECORDING_BYTES) {
                        throw IOException("Recording exceeds 10 MB temporary upload limit.")
                    }
                    out.write(buffer, 0, read)
                }
                if (total <= 0L) throw IOException("Recording file is empty.")
                out.toByteArray()
            }
        }.getOrElse { err ->
            return@withContext CallRecordingUploadResult(
                cachedLocally = false,
                uploadedToFirebaseStorage = false,
                storageBucket = cleanBucket,
                storagePath = "",
                mimeType = detectedMime,
                sizeBytes = 0L,
                localCacheFileName = "",
                warningMessage = err.message ?: "Failed to read call recording."
            )
        }

        val safeRecordId = recordId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val tempFileName = "$safeRecordId.$extension"
        val tempDir = File(context.filesDir, LOCAL_RECORDINGS_TEMP_DIR).apply { mkdirs() }
        val localFile = File(tempDir, tempFileName)
        val cachedLocally = runCatching {
            localFile.writeBytes(audioBytes)
            pruneTempRecordings(tempDir)
        }.isSuccess

        val objectPath = buildRecordingObjectPath(
            company = company,
            recordId = safeRecordId,
            extension = extension,
            prefix = objectPathPrefix
        )
        val encodedName = URLEncoder.encode(objectPath, "UTF-8")
        val url = "https://firebasestorage.googleapis.com/v0/b/$cleanBucket/o?uploadType=media&name=$encodedName"

        val uploadOutcome = if (idToken.isBlank()) {
            Result.failure(IOException("Sign in to sync audio to Web CRM Storage (cached locally)."))
        } else {
            runCatching {
                val reqBuilder = Request.Builder()
                    .url(url)
                    .post(audioBytes.toRequestBody(detectedMime.toMediaType()))
                    .header("Content-Type", detectedMime)
                    .header("Authorization", "Bearer $idToken")
                client.newCall(reqBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        val bodySnippet = response.body?.string().orEmpty().take(160)
                        throw IOException("Storage HTTP ${response.code}: $bodySnippet")
                    }
                }
            }
        }

        CallRecordingUploadResult(
            cachedLocally = cachedLocally,
            uploadedToFirebaseStorage = uploadOutcome.isSuccess,
            storageBucket = cleanBucket,
            storagePath = objectPath,
            mimeType = detectedMime,
            sizeBytes = audioBytes.size.toLong(),
            localCacheFileName = if (cachedLocally) tempFileName else "",
            warningMessage = uploadOutcome.exceptionOrNull()?.message
        )
    }

    suspend fun loadAuthorizedRecordingBytes(
        context: Context,
        record: CrmRecord,
        activeRole: CrmUserRole,
        accessControl: CrmAccessControlConfig,
        idToken: String,
        allowedCompaniesOverride: List<String>? = null
    ): Result<Pair<ByteArray, String>> = withContext(Dispatchers.IO) {
        if (!SummaryReportCalculator.canUserAccessRecord(record, activeRole, accessControl, allowedCompaniesOverride)) {
            return@withContext Result.failure(
                SecurityException("Access restricted: ${activeRole.displayName} cannot play recordings for ${record.company.ifBlank { "this company" }}.")
            )
        }

        val storagePath = record.customValues[CustomerMetaKeys.RECORDING_STORAGE_PATH].orEmpty().trim()
        val bucket = record.customValues[CustomerMetaKeys.RECORDING_STORAGE_BUCKET].orEmpty().trim()
            .ifBlank { DEFAULT_STORAGE_BUCKET }
        val mimeType = record.customValues[CustomerMetaKeys.RECORDING_MIME_TYPE].orEmpty().trim()
            .ifBlank { inferAudioMimeType(record.customValues[CustomerMetaKeys.RECORDING_NAME].orEmpty()) }
        val safeRecordId = record.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val tempDir = File(context.filesDir, LOCAL_RECORDINGS_TEMP_DIR)
        val cachedMatch = tempDir.listFiles()?.firstOrNull {
            it.isFile && it.length() > 0L && it.nameWithoutExtension == safeRecordId
        }
        if (cachedMatch != null) {
            return@withContext runCatching { cachedMatch.readBytes() to mimeType }
        }

        if (storagePath.isBlank()) {
            return@withContext Result.failure(IllegalStateException("No uploaded call recording linked to this record."))
        }

        runCatching {
            val encodedPath = URLEncoder.encode(storagePath, "UTF-8")
            val url = "https://firebasestorage.googleapis.com/v0/b/$bucket/o/$encodedPath?alt=media"
            val reqBuilder = Request.Builder().url(url).get()
            if (idToken.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $idToken")
            }
            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    val msg = when (response.code) {
                        401, 403 -> "Recording access requires an authorized Firebase session (HTTP ${response.code})."
                        404 -> "Call recording not found in Web CRM Storage."
                        else -> "Unable to load call recording (HTTP ${response.code})."
                    }
                    throw IOException(msg)
                }
                val bytes = response.body?.bytes() ?: throw IOException("Empty recording response.")
                tempDir.mkdirs()
                val ext = extensionForAudio(storagePath, mimeType)
                runCatching {
                    File(tempDir, "$safeRecordId.$ext").writeBytes(bytes)
                    pruneTempRecordings(tempDir)
                }
                bytes to mimeType
            }
        }
    }

    suspend fun loadAuthorizedTempRecordingFile(
        context: Context,
        storageBucket: String,
        storagePath: String,
        mimeType: String,
        fileKey: String,
        activeRole: CrmUserRole,
        idToken: String,
        allowAssignedViewer: Boolean = false
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!allowAssignedViewer && activeRole != CrmUserRole.SUPER_ADMIN) {
            return@withContext Result.failure(
                SecurityException("Only Super Admin or explicitly assigned viewers can listen to this recording.")
            )
        }
        val cleanPath = storagePath.trim()
        if (!isSafeRecordingStoragePath(cleanPath)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid recording storage path."))
        }
        val bucket = storageBucket.trim().ifBlank { DEFAULT_STORAGE_BUCKET }
        val safeKey = fileKey.ifBlank { cleanPath.substringAfterLast('/') }
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .take(64)
            .ifBlank { "boss_audio" }
        val resolvedMime = mimeType.trim().ifBlank { inferAudioMimeType(cleanPath) }
        val ext = extensionForAudio(cleanPath, resolvedMime)

        val tempDir = File(context.filesDir, LOCAL_RECORDINGS_TEMP_DIR).apply { mkdirs() }
        val cachedFile = File(tempDir, "temp_$safeKey.$ext")
        if (cachedFile.exists() && cachedFile.length() > 0L) {
            return@withContext Result.success(cachedFile)
        }

        runCatching {
            val encodedPath = URLEncoder.encode(cleanPath, "UTF-8")
            val url = "https://firebasestorage.googleapis.com/v0/b/$bucket/o/$encodedPath?alt=media"
            val reqBuilder = Request.Builder().url(url).get()
            if (idToken.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $idToken")
            }
            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    val msg = when (response.code) {
                        401, 403 -> "Sign in as Admin or Boss to play this recording (HTTP ${response.code})."
                        404 -> "Temporary recording is no longer available in Web Storage."
                        else -> "Unable to load recording (HTTP ${response.code})."
                    }
                    throw IOException(msg)
                }
                val bytes = response.body?.bytes() ?: throw IOException("Empty recording response.")
                cachedFile.writeBytes(bytes)
                pruneTempRecordings(tempDir)
                cachedFile
            }
        }
    }

    suspend fun deleteStorageObjectSafely(
        storageBucket: String,
        storagePath: String,
        idToken: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (idToken.isBlank() || !isSafeRecordingStoragePath(storagePath.trim())) return@withContext false
        val bucket = storageBucket.trim().ifBlank { DEFAULT_STORAGE_BUCKET }
        val encodedPath = URLEncoder.encode(storagePath.trim(), "UTF-8")
        val url = "https://firebasestorage.googleapis.com/v0/b/$bucket/o/$encodedPath"
        runCatching {
            val req = Request.Builder()
                .url(url)
                .delete()
                .header("Authorization", "Bearer $idToken")
                .build()
            client.newCall(req).execute().use { it.isSuccessful || it.code == 404 }
        }.getOrDefault(false)
    }

    private fun pruneTempRecordings(dir: File) {
        val now = System.currentTimeMillis()
        val files = dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: return
        var runningBytes = 0L
        for (file in files) {
            val expired = (now - file.lastModified()) > TEMP_RECORDING_MAX_AGE_MS
            runningBytes += file.length()
            if (expired || runningBytes > TEMP_RECORDING_MAX_TOTAL_BYTES) {
                runCatching { file.delete() }
            }
        }
    }

    companion object {
        const val DEFAULT_STORAGE_BUCKET = "call-and-visit-crm.firebasestorage.app"
        const val LOCAL_SLIPS_DIR = "closed_slips"
        const val LOCAL_RECORDINGS_TEMP_DIR = "call_recordings_temp"
        const val MAX_RECORDING_BYTES = 10L * 1024L * 1024L // 10 MB per audio file
        private const val TEMP_RECORDING_MAX_TOTAL_BYTES = 40L * 1024L * 1024L // 40 MB rolling temp cache
        private const val TEMP_RECORDING_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L // 7 days

        fun buildObjectPath(company: String, recordId: String): String {
            val rawCode = FormatUtils.extractCompanyCode(company)
                .ifBlank { "GENERAL" }
                .replace(Regex("[^A-Za-z0-9_-]"), "_")
            return "closed_business_slips/$rawCode/$recordId.jpg"
        }

        fun buildRecordingObjectPath(
            company: String,
            recordId: String,
            extension: String,
            prefix: String = "call_recordings"
        ): String {
            val safePrefix = when (prefix) {
                "boss_temp_recordings" -> "boss_temp_recordings"
                "today_temp_recordings" -> "today_temp_recordings"
                else -> "call_recordings"
            }
            val rawCode = FormatUtils.extractCompanyCode(company)
                .ifBlank { "GENERAL" }
                .replace(Regex("[^A-Za-z0-9_-]"), "_")
            val safeExt = extension.lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]"), "")
                .ifBlank { "m4a" }
            val safeId = recordId.replace(Regex("[^A-Za-z0-9_-]"), "_")
            return "$safePrefix/$rawCode/$safeId.$safeExt"
        }

        fun isSafeRecordingStoragePath(path: String): Boolean {
            if (path.isBlank() || path.contains("..") || path.contains("\\")) return false
            return path.startsWith("call_recordings/") ||
                path.startsWith("boss_temp_recordings/") ||
                path.startsWith("today_temp_recordings/")
        }

        fun inferAudioMimeType(fileNameOrPath: String): String {
            return when (fileNameOrPath.substringAfterLast('.', "").lowercase(Locale.US)) {
                "mp3" -> "audio/mpeg"
                "wav" -> "audio/wav"
                "amr", "awb" -> "audio/amr"
                "3gp" -> "audio/3gpp"
                "ogg", "opus" -> "audio/ogg"
                "aac" -> "audio/aac"
                else -> "audio/mp4"
            }
        }

        fun extensionForAudio(fileNameOrPath: String, mimeType: String): String {
            val fromName = fileNameOrPath.substringAfterLast('.', "").lowercase(Locale.US)
            if (fromName in setOf("m4a", "mp3", "wav", "amr", "awb", "3gp", "ogg", "opus", "aac")) {
                return fromName
            }
            return when (mimeType.lowercase(Locale.US)) {
                "audio/mpeg", "audio/mp3" -> "mp3"
                "audio/wav", "audio/x-wav" -> "wav"
                "audio/amr", "audio/amr-wb" -> "amr"
                "audio/3gpp" -> "3gp"
                "audio/ogg", "audio/opus" -> "ogg"
                "audio/aac" -> "aac"
                else -> "m4a"
            }
        }
    }
}
