package com.example.callcrm.data

import android.content.Context
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.util.FormatUtils
import com.example.callcrm.util.SummaryReportCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class PrivateSlipUploadResult(
    val uploadedToFirebaseStorage: Boolean,
    val storageBucket: String,
    val storagePath: String,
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

    companion object {
        const val DEFAULT_STORAGE_BUCKET = "call-and-visit-crm.firebasestorage.app"
        const val LOCAL_SLIPS_DIR = "closed_slips"

        fun buildObjectPath(company: String, recordId: String): String {
            val rawCode = FormatUtils.extractCompanyCode(company)
                .ifBlank { "GENERAL" }
                .replace(Regex("[^A-Za-z0-9_-]"), "_")
            return "closed_business_slips/$rawCode/$recordId.jpg"
        }
    }
}
