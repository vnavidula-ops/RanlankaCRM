package com.example.callcrm.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.example.callcrm.model.CallAttempt
import com.example.callcrm.model.CallRecordingFile
import com.example.callcrm.util.FormatUtils
import java.io.File
import kotlin.math.abs

object CallRecordingScanner {

    private val audioExtensions = setOf("m4a", "amr", "3gp", "mp3", "wav", "aac", "ogg", "opus", "awb")

    private val recordingFolderKeywords = listOf(
        "call", "record", "callrec", "sound_recorder", "voicerecorder", "miui", "cube", "acr"
    )

    private val standardRelativeDirectories = listOf(
        "Recordings/Call",
        "Recordings/Call Recordings",
        "Recordings",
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
        calls: List<CallAttempt>
    ): List<CallRecordingFile> {
        if (!hasAudioPermission(context)) return emptyList()

        val allAudio = collectCandidateRecordings(context)
        if (allAudio.isEmpty()) return emptyList()

        val phoneDigits = phone.filter { it.isDigit() }
        val normalized9 = FormatUtils.normalizePhoneKey(phone)
        val last7 = if (phoneDigits.length >= 7) phoneDigits.takeLast(7) else phoneDigits
        val cleanName = customerName.trim().lowercase()

        val matched = allAudio.filter { file ->
            val nameLower = file.displayName.lowercase()
            val fileDigits = file.displayName.filter { it.isDigit() }

            val matchesPhone = (normalized9.length >= 7 && fileDigits.contains(normalized9)) ||
                (last7.length >= 7 && fileDigits.contains(last7))

            val matchesName = cleanName.length >= 3 && nameLower.contains(cleanName)

            val matchesTimestamp = calls.any { attempt ->
                // Within 10 minutes of call start or end
                val diff = abs(file.dateAddedMillis - attempt.timestampMillis)
                val endDiff = abs(file.dateAddedMillis - (attempt.timestampMillis + attempt.durationSeconds * 1000L))
                diff <= 10 * 60 * 1000L || endDiff <= 10 * 60 * 1000L
            }

            matchesPhone || matchesName || matchesTimestamp
        }

        return matched
            .distinctBy { it.uriString }
            .sortedByDescending { it.dateAddedMillis }
    }

    private fun collectCandidateRecordings(context: Context): List<CallRecordingFile> {
        val result = mutableListOf<CallRecordingFile>()
        val seenPaths = mutableSetOf<String>()

        // 1. MediaStore.Audio.Media scan
        runCatching {
            val projection = mutableListOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.DISPLAY_NAME,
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
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val durIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val pathIdx = cursor.getColumnIndex(dataCol)

                var count = 0
                while (cursor.moveToNext() && count < 400) {
                    count++
                    val id = cursor.getLong(idIdx)
                    val displayName = cursor.getString(nameIdx).orEmpty()
                    val dateSec = cursor.getLong(dateIdx)
                    val durationMs = cursor.getLong(durIdx)
                    val relOrData = if (pathIdx >= 0) cursor.getString(pathIdx).orEmpty() else ""

                    val looksLikeRecording = recordingFolderKeywords.any { kw ->
                        relOrData.contains(kw, ignoreCase = true) ||
                            displayName.contains(kw, ignoreCase = true)
                    } || displayName.count { it.isDigit() } >= 7

                    if (!looksLikeRecording) continue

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
                            dateAddedMillis = dateSec * 1000L,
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
                            if (absPath !in seenPaths) {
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
}
