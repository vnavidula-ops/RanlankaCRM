package com.example.callcrm.ai

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.callcrm.data.FirebaseStorageRestClient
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
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

private const val TAG = "CallRecordingAnalyzer"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val AUDIO_TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val AUDIO_NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val AUDIO_TRANSIENT_PHRASES = listOf(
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

data class CallRecordingAnalysis(
    val summary: String = "",
    val customerIntent: String = "",
    val sentiment: String = "Neutral",
    val quotedRateOrAmount: String = "",
    val itemsDiscussed: String = "",
    val leadSourceMentioned: String = "",
    val followUpNeeded: Boolean = false,
    val recommendedAction: String = "",
    val staffQualityScore: Int = 3,
    val staffFeedback: String = "",
    val keyPoints: List<String> = emptyList()
)

sealed interface CallAnalysisUiState {
    data object Idle : CallAnalysisUiState
    data object Analyzing : CallAnalysisUiState
    data class Success(val result: CallRecordingAnalysis) : CallAnalysisUiState
    data class Error(val message: String) : CallAnalysisUiState
}

object CallRecordingAnalyzer {

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Clear 2-3 sentence summary of the phone call, understanding Sinhala, Singlish, Tamil, and English."),
            "customerIntent" to Schema.string(description = "Main reason customer called, e.g. Price Inquiry, Pawning, Sell Gold, Appointment Booking, Follow-Up, Complaint, Other."),
            "sentiment" to Schema.string(description = "One of: Positive, Neutral, Hesitant, Urgent, Frustrated."),
            "quotedRateOrAmount" to Schema.string(description = "Gold rate per gram/sovereign or LKR amount discussed, or empty string if none."),
            "itemsDiscussed" to Schema.string(description = "Jewellery or gold items mentioned (e.g. 22k chain, bangles, ring), or empty string if none."),
            "leadSourceMentioned" to Schema.string(description = "How customer said they found the business (Facebook, Google, TikTok, Referral, etc.), or empty string."),
            "followUpNeeded" to Schema.boolean(description = "True if the team should follow up with this customer."),
            "recommendedAction" to Schema.string(description = "Short concrete next step for the team."),
            "staffQualityScore" to Schema.integer(description = "Call handling quality score from 1 to 5 based on politeness, clarity, answering rates, and inviting to showroom."),
            "staffFeedback" to Schema.string(description = "Brief 1-2 sentence coaching feedback for Boss/Admin."),
            "keyPoints" to Schema.array(
                items = Schema.string(description = "Short key takeaway bullet"),
                description = "2 to 5 concise key points from the call."
            )
        ),
        optionalProperties = listOf(
            "quotedRateOrAmount",
            "itemsDiscussed",
            "leadSourceMentioned",
            "recommendedAction",
            "staffFeedback",
            "keyPoints"
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = analysisSchema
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

    suspend fun analyzeAudioFile(
        file: File,
        mimeType: String = "",
        contextHint: String = ""
    ): CallRecordingAnalysis {
        val bytes = withContext(Dispatchers.IO) {
            if (!file.exists() || file.length() <= 0L) {
                throw IllegalStateException("Audio file is empty or missing.")
            }
            if (file.length() > FirebaseStorageRestClient.MAX_RECORDING_BYTES) {
                throw IllegalStateException("Audio file exceeds 10 MB limit for AI analysis.")
            }
            file.readBytes()
        }
        val resolvedMime = mimeType.trim().ifBlank {
            FirebaseStorageRestClient.inferAudioMimeType(file.name)
        }
        return analyzeAudioBytes(bytes, resolvedMime, contextHint)
    }

    suspend fun analyzeAudioUri(
        context: Context,
        uri: Uri,
        displayName: String = "",
        contextHint: String = ""
    ): CallRecordingAnalysis {
        val (bytes, mime) = withContext(Dispatchers.IO) {
            val detectedMime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
                ?.takeIf { it.startsWith("audio/") }
                ?: FirebaseStorageRestClient.inferAudioMimeType(displayName.ifBlank { uri.lastPathSegment.orEmpty() })
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Unable to read selected audio file.")
            val data = input.use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > FirebaseStorageRestClient.MAX_RECORDING_BYTES) {
                        throw IllegalStateException("Audio file exceeds 10 MB limit for AI analysis.")
                    }
                    out.write(buf, 0, read)
                }
                if (total <= 0L) throw IllegalStateException("Audio file is empty.")
                out.toByteArray()
            }
            data to detectedMime
        }
        return analyzeAudioBytes(bytes, mime, contextHint)
    }

    suspend fun analyzeAudioBytes(
        audioBytes: ByteArray,
        mimeType: String,
        contextHint: String = ""
    ): CallRecordingAnalysis {
        if (audioBytes.isEmpty()) {
            throw IllegalStateException("Audio data is empty.")
        }
        val promptText = buildString {
            appendLine("You are an expert call quality analyst for Ran Lanka Gem & Jewellery (Pvt) Ltd. in Sri Lanka.")
            appendLine("Listen carefully to this customer call recording. Speakers may use Sinhala, Singlish, Tamil, or English.")
            if (contextHint.isNotBlank()) {
                appendLine("Call context: $contextHint")
            }
            appendLine("Rules:")
            appendLine("- Summarize clearly in simple English (include exact Sinhala/Singlish phrases only if needed for clarity).")
            appendLine("- Identify the exact customer intent, sentiment, gold/jewellery items, quoted rates or amounts, and lead source if mentioned.")
            appendLine("- Give an honest staff handling quality score from 1 (poor) to 5 (excellent) and brief coaching feedback for Boss/Admin.")
            appendLine("- If audio is unclear, silent, or very short, state that honestly without inventing details.")
        }

        val inputContent = content {
            inlineData(audioBytes, mimeType)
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
            throw IllegalStateException("AI returned an empty analysis response. Try again.")
        }

        return parseAnalysisJson(rawJson)
    }

    fun parseAnalysisJson(rawJson: String): CallRecordingAnalysis {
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
        val pointsArr = json.optJSONArray("keyPoints") ?: JSONArray()
        val points = buildList {
            for (i in 0 until pointsArr.length()) {
                val p = pointsArr.optString(i, "").trim()
                if (p.isNotBlank()) add(p)
            }
        }
        val rawScore = json.optInt("staffQualityScore", 3)
        return CallRecordingAnalysis(
            summary = json.optString("summary", "").trim(),
            customerIntent = json.optString("customerIntent", "").trim(),
            sentiment = json.optString("sentiment", "Neutral").trim().ifBlank { "Neutral" },
            quotedRateOrAmount = json.optString("quotedRateOrAmount", "").trim(),
            itemsDiscussed = json.optString("itemsDiscussed", "").trim(),
            leadSourceMentioned = json.optString("leadSourceMentioned", "").trim(),
            followUpNeeded = json.optBoolean("followUpNeeded", false),
            recommendedAction = json.optString("recommendedAction", "").trim(),
            staffQualityScore = rawScore.coerceIn(1, 5),
            staffFeedback = json.optString("staffFeedback", "").trim(),
            keyPoints = points
        )
    }

    fun toUserFriendlyErrorMessage(err: Throwable): String {
        if (err is TimeoutCancellationException) {
            return "AI analysis timed out. Check internet and tap Retry."
        }
        val rawMsg = err.message.orEmpty()
        val lower = rawMsg.lowercase()
        return when {
            "app check" in lower || "403" in lower ->
                "AI verification failed (App Check 403). Update the APK or check Google Play Services & internet."
            "quota" in lower || "429" in lower || "503" in lower || "overloaded" in lower ->
                "AI service is busy right now. Please try again in a moment."
            rawMsg.isNotBlank() -> rawMsg
            else -> "Unable to analyze this recording right now."
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || AUDIO_NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return AUDIO_TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                AUDIO_TRANSIENT_PHRASES.any { it in message }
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
            Log.w(TAG, "Primary AI model timed out; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary AI model transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }
}
