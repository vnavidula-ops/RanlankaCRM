package com.example.callcrm.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.example.callcrm.util.FormatUtils
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

private const val TAG = "PhotoDealExtractor"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_IMAGE_DIMENSION = 1600

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class ExtractedClosedDeal(
    val customerName: String = "",
    val phone: String = "",
    val nic: String = "",
    val company: String = "",
    val branch: String = "",
    val itemType: String = "",
    val jewelleryDetails: String = "",
    val weightGrams: Double = 0.0,
    val purityKarat: String = "",
    val pricePerGram: Double = 0.0,
    val totalAmountLkr: Double = 0.0,
    val transactionDate: String = "",
    val notes: String = "",
    val staffMember: String = ""
)

sealed interface ExtractionUiState {
    data object Idle : ExtractionUiState
    data object Extracting : ExtractionUiState
    data class Success(val extracted: ExtractedClosedDeal) : ExtractionUiState
    data class Error(val message: String) : ExtractionUiState
}

data class PreparedSlipPhoto(
    val bitmap: Bitmap,
    val jpegBytes: ByteArray,
    val sha256Hex: String
)

object PhotoDealExtractor {

    private val dealSchema = Schema.obj(
        properties = mapOf(
            "customerName" to Schema.string(description = "Full name of the customer if written on slip/document, or empty string if absent"),
            "phone" to Schema.string(description = "Sri Lankan or international phone number of customer if present, or empty string"),
            "nic" to Schema.string(description = "Sri Lankan National Identity Card (NIC) number if visible (e.g. 951234567V or 199512345678), or empty string"),
            "company" to Schema.string(description = "Company name matching known list (CMG, JE, RNLMLV, RNLNWL, C4G, GB, 3CX), or empty string"),
            "branch" to Schema.string(description = "Branch or showroom name e.g. Nawala or Mount Lavinia, or empty string"),
            "itemType" to Schema.string(description = "Item category e.g. Gold Jewellery, Broken Jewellery, Gold Coin, Silver, Watch, Diamond, Gem"),
            "jewelleryDetails" to Schema.string(description = "Description of items e.g. 22K necklace, 2 bangles, ring, sovereign coin"),
            "weightGrams" to Schema.double(description = "Total weight in grams as a number (convert Sovereign/Pavan to grams at 8g per Sovereign if only Pavan shown, or 0 if absent)"),
            "purityKarat" to Schema.string(description = "Gold purity / karat e.g. 22K, 24K, 21K, 18K, 916, or empty string"),
            "pricePerGram" to Schema.double(description = "Rate per gram in LKR as a number, or 0 if not listed"),
            "totalAmountLkr" to Schema.double(description = "Total transaction payout/invoice amount in Sri Lankan Rupees (LKR) as a number, or 0 if absent"),
            "transactionDate" to Schema.string(description = "Date on receipt normalized strictly as YYYY-MM-DD, or empty string if unclear"),
            "notes" to Schema.string(description = "Receipt/invoice number, payment mode, or handwritten remarks"),
            "staffMember" to Schema.string(description = "Staff or cashier name if signed/printed, or empty string")
        ),
        optionalProperties = listOf(
            "customerName",
            "phone",
            "nic",
            "company",
            "branch",
            "itemType",
            "jewelleryDetails",
            "weightGrams",
            "purityKarat",
            "pricePerGram",
            "totalAmountLkr",
            "transactionDate",
            "notes",
            "staffMember"
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = dealSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun prepareBitmap(rawBitmap: Bitmap): PreparedSlipPhoto =
        withContext(Dispatchers.IO) {
            val maxSide = maxOf(rawBitmap.width, rawBitmap.height)
            val scaled = if (maxSide > MAX_IMAGE_DIMENSION) {
                val scale = MAX_IMAGE_DIMENSION.toFloat() / maxSide.toFloat()
                val dstW = (rawBitmap.width * scale).toInt().coerceAtLeast(1)
                val dstH = (rawBitmap.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(rawBitmap, dstW, dstH, true)
            } else {
                rawBitmap.copy(Bitmap.Config.ARGB_8888, false) ?: rawBitmap
            }
            val jpegStream = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 86, jpegStream)
            val bytes = jpegStream.toByteArray()
            val shaHex = MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { "%02x".format(it) }
            PreparedSlipPhoto(
                bitmap = scaled,
                jpegBytes = bytes,
                sha256Hex = shaHex
            )
        }

    suspend fun preparePhoto(context: Context, imageUri: Uri): PreparedSlipPhoto =
        withContext(Dispatchers.IO) {
            val rawBytes = runCatching {
                context.contentResolver.openInputStream(imageUri)?.use { stream ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val read = stream.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > 24 * 1024 * 1024) {
                            throw IllegalStateException("Image exceeds 24MB limit.")
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                }
            }.getOrNull()

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (rawBytes != null && rawBytes.isNotEmpty()) {
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            } else {
                context.contentResolver.openInputStream(imageUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                } ?: throw IllegalStateException("Unable to read selected image file.")
            }

            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) {
                throw IllegalStateException("Selected image appears empty or unsupported.")
            }

            var sampleSize = 1
            while (srcW / sampleSize > MAX_IMAGE_DIMENSION * 2 || srcH / sampleSize > MAX_IMAGE_DIMENSION * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = if (rawBytes != null && rawBytes.isNotEmpty()) {
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            } else {
                context.contentResolver.openInputStream(imageUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
            } ?: throw IllegalStateException("Failed to decode photo bitmap.")

            val rotationDeg = runCatching {
                val exifStream = if (rawBytes != null && rawBytes.isNotEmpty()) {
                    ByteArrayInputStream(rawBytes)
                } else {
                    context.contentResolver.openInputStream(imageUri)
                }
                exifStream?.use { stream ->
                    val exif = ExifInterface(stream)
                    when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f
            }.getOrDefault(0f)

            val rotated = if (rotationDeg != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDeg) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            val maxSide = maxOf(rotated.width, rotated.height)
            val finalBitmap = if (maxSide > MAX_IMAGE_DIMENSION) {
                val scale = MAX_IMAGE_DIMENSION.toFloat() / maxSide.toFloat()
                val dstW = (rotated.width * scale).toInt().coerceAtLeast(1)
                val dstH = (rotated.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(rotated, dstW, dstH, true).also {
                    if (it !== rotated) rotated.recycle()
                }
            } else {
                rotated
            }

            val jpegStream = ByteArrayOutputStream()
            finalBitmap.compress(Bitmap.CompressFormat.JPEG, 84, jpegStream)
            val bytes = jpegStream.toByteArray()
            val shaHex = MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { "%02x".format(it) }

            PreparedSlipPhoto(
                bitmap = finalBitmap,
                jpegBytes = bytes,
                sha256Hex = shaHex
            )
        }

    suspend fun extractFromPreparedPhoto(
        prepared: PreparedSlipPhoto,
        availableCompanies: List<String>,
        availableBranches: List<String>
    ): ExtractedClosedDeal {
        val safeBitmap = if (!prepared.bitmap.isRecycled) {
            prepared.bitmap
        } else {
            withContext(Dispatchers.IO) {
                BitmapFactory.decodeByteArray(prepared.jpegBytes, 0, prepared.jpegBytes.size)
            } ?: throw IllegalStateException("Photo bitmap expired. Please retake or re-upload the image.")
        }
        return extractFromBitmap(
            bitmap = safeBitmap,
            availableCompanies = availableCompanies,
            availableBranches = availableBranches
        )
    }

    suspend fun extractFromBitmap(
        bitmap: Bitmap,
        availableCompanies: List<String>,
        availableBranches: List<String>
    ): ExtractedClosedDeal {
        val companyList = availableCompanies.joinToString(", ")
        val branchList = availableBranches.joinToString(", ")
        val promptText = """
            You are extracting structured gold & jewellery transaction data for Ran Lanka Gem & Jewellery (Pvt) Ltd. in Sri Lanka.
            Carefully examine this photo of a printed receipt, handwritten customer slip, weighing note, valuation card, or jewellery bill.
            Known companies: $companyList
            Known branches: $branchList
            Rules:
            - Extract only values clearly readable or strongly implied in the photo. Leave unknown string fields empty ("") and unknown numbers as 0.
            - Match company and branch to the closest known option when visible on headers/stamps (e.g. CMG -> Cash My Gold (CMG), JE -> Jewell Exchange (JE), C4G -> Cash For Gold (C4G), GB / Gold Brothers -> Gold Brothers (GB), 3CX -> 3CX, Mount Lavinia / RNLMLV -> Ran Lanka - Mount Lavinia (RNLMLV), Nawala / RNLNWL -> Ran Lanka - Nawala (RNLNWL)).
            - Format transactionDate strictly as YYYY-MM-DD if visible (e.g. 18/12/2026 -> 2026-12-18).
            - For numbers (weightGrams, pricePerGram, totalAmountLkr), strip currency text like Rs. or LKR and commas.
            - Put Sri Lankan NIC number into nic (if visible) and invoice/slip serial numbers or handwritten remarks into notes.
        """.trimIndent()

        val inputContent = content {
            image(bitmap)
            text(promptText)
        }

        val rawJson = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI returned an empty extraction response. Try a clearer photo or enter details manually.")
        }

        return parseExtractedJson(
            rawJson = rawJson,
            availableCompanies = availableCompanies,
            availableBranches = availableBranches
        )
    }

    fun parseExtractedJson(
        rawJson: String,
        availableCompanies: List<String>,
        availableBranches: List<String>
    ): ExtractedClosedDeal {
        val json = try {
            JSONObject(rawJson)
        } catch (e: JSONException) {
            val start = rawJson.indexOf('{')
            val end = rawJson.lastIndexOf('}')
            if (start >= 0 && end > start) {
                JSONObject(rawJson.substring(start, end + 1))
            } else {
                throw e
            }
        }
        val rawCompany = json.optString("company", "").trim()
        val matchedCompany = if (rawCompany.isBlank()) {
            ""
        } else {
            availableCompanies.firstOrNull { opt ->
                FormatUtils.matchesCompanyEntry(company = rawCompany, companyFilter = opt) ||
                    opt.contains(rawCompany, ignoreCase = true)
            } ?: rawCompany
        }

        val rawBranch = json.optString("branch", "").trim()
        val normalizedBranch = FormatUtils.normalizeShowroom(rawBranch)
        val matchedBranch = if (rawBranch.isBlank()) {
            ""
        } else {
            availableBranches.firstOrNull {
                it.equals(normalizedBranch, ignoreCase = true) || it.equals(rawBranch, ignoreCase = true)
            } ?: normalizedBranch.ifBlank { rawBranch }
        }

        val rawDate = json.optString("transactionDate", "").trim()
        val isoDate = FormatUtils.normalizeIsoDate(rawDate).ifBlank { FormatUtils.todayDate() }

        val rawNic = json.optString("nic", "").trim().uppercase()
        return ExtractedClosedDeal(
            customerName = FormatUtils.capitalizeWordsStart(json.optString("customerName", "").trim()),
            phone = json.optString("phone", "").trim(),
            nic = rawNic,
            company = matchedCompany,
            branch = matchedBranch,
            itemType = json.optString("itemType", "").trim(),
            jewelleryDetails = FormatUtils.capitalizeFirst(json.optString("jewelleryDetails", "").trim()),
            weightGrams = optSafeDouble(json, "weightGrams"),
            purityKarat = json.optString("purityKarat", "").trim(),
            pricePerGram = optSafeDouble(json, "pricePerGram"),
            totalAmountLkr = optSafeDouble(json, "totalAmountLkr"),
            transactionDate = isoDate,
            notes = FormatUtils.capitalizeFirst(json.optString("notes", "").trim()),
            staffMember = FormatUtils.capitalizeWordsStart(json.optString("staffMember", "").trim())
        )
    }

    private fun optSafeDouble(json: JSONObject, key: String): Double {
        if (json.isNull(key)) return 0.0
        val raw = json.opt(key) ?: return 0.0
        val parsed = when (raw) {
            is Number -> raw.toDouble()
            is String -> {
                val numericToken = Regex("(\\d[\\d,]*(?:\\.\\d+)?)")
                    .find(raw)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.replace(",", "")
                numericToken?.toDoubleOrNull() ?: 0.0
            }
            else -> 0.0
        }
        return parsed.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    }

    fun toUserFriendlyErrorMessage(err: Throwable): String {
        if (err is TimeoutCancellationException) {
            return "AI extraction timed out. Check your internet connection and tap Retry Extract Details."
        }
        val rawMsg = err.message.orEmpty()
        val lower = rawMsg.lowercase()
        return when {
            "app check" in lower || "403" in lower ->
                "AI verification failed (App Check 403). Update the APK or check Google Play Services & internet, then retry."
            "quota" in lower || "429" in lower || "503" in lower || "overloaded" in lower ->
                "AI service is busy right now. Wait a moment and tap Retry Extract Details."
            rawMsg.isNotBlank() -> rawMsg
            else -> "Unable to extract text from photo. You can still review and enter fields manually."
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary AI model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }
}
