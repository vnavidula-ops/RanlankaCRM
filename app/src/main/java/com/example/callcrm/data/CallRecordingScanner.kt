package com.example.callcrm.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.example.callcrm.model.CallAttempt
import com.example.callcrm.model.CallRecordingFile
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.util.FormatUtils
import java.io.File
import kotlin.math.abs

object CallRecordingScanner {

    private val audioExtensions = setOf("m4a", "amr", "3gp", "mp3", "wav", "aac", "ogg", "opus", "awb")

    private val excludedPathSegments = listOf(
        "whatsapp",
        "telegram",
        "viber",
        "ringtone",
        "notification",
        "alarm",
        "podcast",
        "audiobook",
        "tiktok",
        "instagram",
        "snapchat",
        "download/music"
    )

    private val recordingFolderKeywords = listOf(
        "recordings/call",
        "record/call",
        "call_rec",
        "callrec",
        "call recording",
        "callrecordings",
        "phonerecord",
        "sound_recorder/call",
        "acrcalls",
        "cubecallrecorder",
        "/call/"
    )

    private val genericFolderKeywords = listOf(
        "call", "record", "sound_recorder", "voicerecorder", "miui", "cube", "acr"
    )

    private val genericNameStopWords = setOf(
        "call", "recording", "record", "audio", "voice", "sound", "unknown",
        "private", "hidden", "customer", "client", "phone", "number", "rec"
    )

    private val standardRelativeDirectories = listOf(
        "Recordings/Call",
        "Recordings/Call Recordings",
        "Recordings",
        "Music/Recordings/Call Recordings",
        "Documents/CallRecordings",
        "Call",
        "CallRecordings",
        "Sounds/CallRecordings",
        "Sounds",
        "MIUI/sound_recorder/call_rec",
        "Record/Call",
        "PhoneRecord",
        "CubeCallRecorder/All",
        "ACRCalls"
    )

    private val phoneTokenRegex = Regex("""\+?\d[\d\s\-().]{6,18}\d""")
    private val dateTime8Regex = Regex("""^20\d{6}$""")
    private val dateTime14Regex = Regex("""^20\d{10,12}$""")

    fun requiredAudioPermission(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    fun hasAudioPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            requiredAudioPermission()
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun findRecordingsForCustomer(
        context: Context,
        phone: String,
        customerName: String,
        calls: List<CallAttempt>,
        allRecentCalls: List<DeviceCallLogEntry> = emptyList(),
        duplicateNameExists: Boolean = false,
        safTreeUri: String = ""
    ): List<CallRecordingFile> {
        val safCandidates = if (safTreeUri.isNotBlank()) {
            collectSafRecordings(context, safTreeUri)
        } else emptyList()
        val mediaCandidates = if (hasAudioPermission(context)) {
            collectCandidateRecordings(context)
        } else emptyList()
        val allAudio = (safCandidates + mediaCandidates).distinctBy { it.uriString }
        if (allAudio.isEmpty()) return emptyList()
        return filterRecordingsForCustomer(
            candidates = allAudio,
            phone = phone,
            customerName = customerName,
            calls = calls,
            allRecentCalls = allRecentCalls,
            duplicateNameExists = duplicateNameExists
        )
    }

    internal fun extractPhoneKeysFromFilename(displayName: String): Set<String> {
        val nameNoExt = displayName.substringBeforeLast('.')
        val keys = linkedSetOf<String>()

        phoneTokenRegex.findAll(nameNoExt).forEach { match ->
            val raw = match.value
            val digits = raw.filter { it.isDigit() }
            // Ignore obvious timestamps/dates like 20261213 or 20261213100512
            if (dateTime8Regex.matches(digits) || dateTime14Regex.matches(digits)) {
                return@forEach
            }
            // Also ignore 6-digit YYMMDD or HHMMSS tokens unless separated with spaces/dashes
            if (digits.length < 7) return@forEach
            if (digits.length == 8 && (digits.startsWith("19") || digits.startsWith("20"))) {
                return@forEach
            }
            // Ignore clock-time style dot-separated tokens like 10.05.12 or 26.12.13 10.05.12
            if (raw.count { it == '.' } >= 2) return@forEach
            // Valid phone numbers in Sri Lanka & international format are typically 9..13 digits
            if (digits.length in 9..13) {
                val key = FormatUtils.normalizePhoneKey(digits)
                if (key.length >= 9) keys.add(key)
            } else if (digits.length == 7 && !raw.contains('_')) {
                keys.add(digits)
            }
        }
        return keys
    }

    internal fun isCallRecordingCandidate(displayName: String, folderPath: String): Boolean {
        val combinedLower = "${folderPath.lowercase()}/${displayName.lowercase()}"
        if (excludedPathSegments.any { combinedLower.contains(it) }) {
            return false
        }
        val pathLower = folderPath.lowercase()
        val nameLower = displayName.lowercase()
        if (recordingFolderKeywords.any { pathLower.contains(it) }) {
            return true
        }
        if (genericFolderKeywords.any { pathLower.contains(it) || nameLower.contains(it) }) {
            return true
        }
        return extractPhoneKeysFromFilename(displayName).isNotEmpty()
    }

    internal fun filterRecordingsForCustomer(
        candidates: List<CallRecordingFile>,
        phone: String,
        customerName: String,
        calls: List<CallAttempt>,
        allRecentCalls: List<DeviceCallLogEntry> = emptyList(),
        duplicateNameExists: Boolean = false
    ): List<CallRecordingFile> {
        if (candidates.isEmpty()) return emptyList()

        val targetKey = FormatUtils.normalizePhoneKey(phone)
        val cleanName = customerName.trim().lowercase()
        val usableName = cleanName.count { it.isLetter() } >= 3 &&
            cleanName !in genericNameStopWords

        // Flatten all answered calls across all other customers to disambiguate namesakes & generic filenames
        val otherAnsweredAttempts: List<Pair<String, CallAttempt>> = allRecentCalls
            .filter { other ->
                if (targetKey.isNotEmpty()) {
                    !FormatUtils.phonesMatch(other.phone, phone)
                } else {
                    !other.name.trim().equals(cleanName, ignoreCase = true)
                }
            }
            .flatMap { entry ->
                val key = FormatUtils.normalizePhoneKey(entry.phone)
                entry.calls
                    .filter { it.durationSeconds > 0L && it.timestampMillis > 0L }
                    .map { attempt -> key to attempt }
            }

        val targetAnsweredCalls = calls.filter { it.durationSeconds > 0L && it.timestampMillis > 0L }

        val hasSameNameOtherCustomer = duplicateNameExists || (usableName && allRecentCalls.any { other ->
            val otherNameLower = other.name.trim().lowercase()
            otherNameLower.length >= 3 &&
                (if (targetKey.isNotEmpty()) !FormatUtils.phonesMatch(other.phone, phone) else false) &&
                (otherNameLower == cleanName || matchesCustomerNameInFilename(otherNameLower, cleanName))
        })

        val matched = candidates.filter { file ->
            val filePhoneKeys = extractPhoneKeysFromFilename(file.displayName)

            val matchesTargetPhone = targetKey.length >= 7 && filePhoneKeys.any { fileKey ->
                fileKey == targetKey ||
                    (fileKey.length == 7 && targetKey.endsWith(fileKey)) ||
                    (targetKey.length == 7 && fileKey.endsWith(targetKey))
            }

            if (matchesTargetPhone) {
                return@filter true
            }

            // CRITICAL: If the recording filename explicitly contains another phone number,
            // it NEVER belongs to this customer — skip name & timestamp fallback!
            if (filePhoneKeys.isNotEmpty()) {
                return@filter false
            }

            val bestTargetDistance = bestTimestampDistance(file, targetAnsweredCalls)
            val closerOtherCallExists = otherAnsweredAttempts.any { (_, otherAttempt) ->
                val otherDist = attemptTimestampDistance(file, otherAttempt)
                otherDist != null && (bestTargetDistance == null || otherDist < bestTargetDistance)
            }

            // Second priority: customer contact name in filename (using strict word-boundary match)
            val nameNoExtLower = file.displayName.substringBeforeLast('.').lowercase()
            val matchesTargetName = usableName && matchesCustomerNameInFilename(nameNoExtLower, cleanName)
            if (matchesTargetName) {
                // Never claim a recording whose timestamp matches another customer's call!
                if (closerOtherCallExists) return@filter false
                // If another customer shares this name, require timestamp match against THIS customer's call attempts.
                if (hasSameNameOtherCustomer) {
                    return@filter bestTargetDistance != null
                }
                return@filter true
            }

            // If filename matches a DIFFERENT customer's name from the call log, do not steal it via timestamp
            val matchesOtherCustomerName = allRecentCalls.any { other ->
                !FormatUtils.phonesMatch(other.phone, phone) &&
                    other.name.trim().length >= 3 &&
                    other.name.trim().lowercase() !in genericNameStopWords &&
                    matchesCustomerNameInFilename(nameNoExtLower, other.name.trim().lowercase())
            }
            if (matchesOtherCustomerName) {
                return@filter false
            }

            // Third priority: strict timestamp + duration match ONLY for answered calls (> 0s)
            if (bestTargetDistance == null) return@filter false
            !closerOtherCallExists
        }

        return matched
            .distinctBy { it.uriString }
            .sortedByDescending { it.dateAddedMillis }
    }

    internal fun matchesCustomerNameInFilename(nameNoExtLower: String, customerNameLower: String): Boolean {
        val cleanTarget = customerNameLower.trim()
        if (cleanTarget.isEmpty()) return false
        val cleanedFile = nameNoExtLower
            .replace("call recording", " ")
            .replace("recording", " ")
            .replace('_', ' ')
            .replace('-', ' ')
        val boundaryRegex = Regex("""(?:^|[^a-z0-9])${Regex.escape(cleanTarget)}(?:$|[^a-z0-9])""", RegexOption.IGNORE_CASE)
        return boundaryRegex.containsMatchIn(cleanedFile)
    }

    private fun bestTimestampDistance(
        file: CallRecordingFile,
        answeredCalls: List<CallAttempt>
    ): Long? {
        var best: Long? = null
        for (attempt in answeredCalls) {
            val d = attemptTimestampDistance(file, attempt) ?: continue
            if (best == null || d < best) {
                best = d
            }
        }
        return best
    }

    private fun attemptTimestampDistance(
        file: CallRecordingFile,
        attempt: CallAttempt
    ): Long? {
        if (attempt.durationSeconds <= 0L || attempt.timestampMillis <= 0L) return null
        val start = attempt.timestampMillis
        val end = start + attempt.durationSeconds * 1000L
        val recTime = file.dateAddedMillis

        // Recording timestamp must be near [start - 2min, end + 2min]
        if (recTime < start - 120_000L || recTime > end + 120_000L) {
            return null
        }

        // If audio duration is known (> 5s), verify it reasonably matches call duration
        if (attempt.durationSeconds > 5L && file.durationMillis > 5_000L) {
            val fileDurSec = file.durationMillis / 1000L
            val diffSec = abs(fileDurSec - attempt.durationSeconds)
            val allowedDiff = maxOf(20L, attempt.durationSeconds / 2L)
            if (diffSec > allowedDiff) {
                return null
            }
        }

        // Distance to the call's end timestamp (most recorders finalize file at hang-up),
        // or 0 if strictly inside [start, end]
        return when {
            recTime in start..end -> abs(end - recTime)
            recTime < start -> (start - recTime) + 10_000L
            else -> (recTime - end)
        }
    }

    private fun collectCandidateRecordings(context: Context): List<CallRecordingFile> {
        val result = mutableListOf<CallRecordingFile>()
        val seenPaths = mutableSetOf<String>()

        // 1. MediaStore.Audio.Media scan
        runCatching {
            val projection = mutableListOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.DATE_MODIFIED,
                MediaStore.Audio.Media.DATE_ADDED,
                MediaStore.Audio.Media.DURATION
            )
            val dataCol = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                projection.add(MediaStore.Audio.Media.DATA)
                MediaStore.Audio.Media.DATA
            } else {
                projection.add(MediaStore.Audio.Media.RELATIVE_PATH)
                MediaStore.Audio.Media.RELATIVE_PATH
            }

            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection.toTypedArray(),
                null,
                null,
                "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val modIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
                val addIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val durIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val pathIdx = cursor.getColumnIndex(dataCol)

                var count = 0
                while (cursor.moveToNext() && count < 1500) {
                    count++
                    val id = cursor.getLong(idIdx)
                    val displayName = cursor.getString(nameIdx).orEmpty()
                    val dateModSec = cursor.getLong(modIdx)
                    val dateAddSec = cursor.getLong(addIdx)
                    val durationMs = cursor.getLong(durIdx)
                    val relOrData = if (pathIdx >= 0) cursor.getString(pathIdx).orEmpty() else ""

                    if (!isCallRecordingCandidate(displayName, relOrData)) continue

                    val effectiveMillis = (if (dateModSec > 0L) dateModSec else dateAddSec) * 1000L
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val filePath = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && relOrData.isNotBlank()) {
                        seenPaths.add(relOrData)
                        relOrData
                    } else null

                    result.add(
                        CallRecordingFile(
                            uriString = uri.toString(),
                            filePath = filePath,
                            displayName = displayName.ifBlank { "Recording $id" },
                            dateAddedMillis = effectiveMillis,
                            durationMillis = durationMs
                        )
                    )
                }
            }
        }

        // 2. Direct standard call-recording folder scan on external storage
        runCatching {
            val root = Environment.getExternalStorageDirectory() ?: return@runCatching
            standardRelativeDirectories.forEach { rel ->
                val dir = File(root, rel)
                if (dir.exists() && dir.isDirectory) {
                    dir.listFiles()?.forEach { file ->
                        if (file.isFile && file.extension.lowercase() in audioExtensions) {
                            val absPath = file.absolutePath
                            if (absPath !in seenPaths && isCallRecordingCandidate(file.name, absPath)) {
                                seenPaths.add(absPath)
                                result.add(
                                    CallRecordingFile(
                                        uriString = Uri.fromFile(file).toString(),
                                        filePath = absPath,
                                        displayName = file.name,
                                        dateAddedMillis = file.lastModified(),
                                        durationMillis = 0L
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        return result
    }

    private fun collectSafRecordings(context: Context, treeUriString: String): List<CallRecordingFile> {
        val out = mutableListOf<CallRecordingFile>()
        runCatching {
            val treeUri = Uri.parse(treeUriString)
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            )
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val modIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                var count = 0
                while (cursor.moveToNext() && count < 600) {
                    count++
                    val docId = cursor.getString(idIdx).orEmpty()
                    val name = cursor.getString(nameIdx).orEmpty()
                    val lastMod = cursor.getLong(modIdx)
                    val mime = cursor.getString(mimeIdx).orEmpty()
                    val ext = name.substringAfterLast('.', "").lowercase()
                    val isAudio = mime.startsWith("audio/") || ext in audioExtensions
                    if (!isAudio || docId.isBlank()) continue
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    out.add(
                        CallRecordingFile(
                            uriString = docUri.toString(),
                            filePath = null,
                            displayName = name.ifBlank { "Recording" },
                            dateAddedMillis = lastMod,
                            durationMillis = 0L
                        )
                    )
                }
            }
        }
        return out
    }
}
