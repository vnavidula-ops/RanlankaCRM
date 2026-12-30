package com.example.callcrm.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneCallback
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.callcrm.ai.PhotoDealExtractor
import com.example.callcrm.ai.PreparedSlipPhoto
import com.example.callcrm.data.CallRecordingScanner
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.model.CallRecordingFile
import com.example.callcrm.model.CapturedCall
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmWebSettings
import com.example.callcrm.model.CustomFieldConfig
import com.example.callcrm.model.CustomFieldTarget
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.model.LeadSourceItem
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.StatusAmber
import com.example.callcrm.ui.theme.StatusBlue
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.util.CustomerIntelligence
import com.example.callcrm.util.CustomerMetaKeys
import com.example.callcrm.util.DefaultLeadSources
import com.example.callcrm.util.FormatUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickCallEntryBottomSheet(
    capturedCall: CapturedCall,
    records: List<CrmRecord> = emptyList(),
    pendingRecordIds: Set<String> = emptySet(),
    allRecentCalls: List<DeviceCallLogEntry> = emptyList(),
    webSettings: CrmWebSettings,
    customFieldsConfig: List<CustomFieldConfig>,
    leadSources: List<LeadSourceItem> = DefaultLeadSources.defaultItems,
    recordingsFolderUri: String = "",
    onLoadRemoteRecording: (suspend (CapturedCall) -> Result<File>)? = null,
    onDismissUnlabelled: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (
        customerName: String,
        phone: String,
        company: String,
        callType: String,
        status: String,
        location: String,
        branch: String,
        apptDate: String,
        apptTime: String,
        callDuration: String,
        note: String,
        detailsShared: Boolean,
        customValues: Map<String, String>
    ) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val callTypeOptions = remember(webSettings.callTypes) {
        CrmWebSettings.CALL_TYPES
    }
    val showroomOptions = remember(webSettings.branches) {
        (CrmWebSettings.SHOWROOM_BRANCHES + webSettings.branches.map { FormatUtils.normalizeShowroom(it) })
            .filter { it.isNotBlank() }
            .distinct()
    }

    var customerName by remember(capturedCall) {
        mutableStateOf(FormatUtils.capitalizeWordsStart(capturedCall.customerName))
    }
    var phone by remember(capturedCall) { mutableStateOf(capturedCall.phone) }
    var company by remember(capturedCall, webSettings) {
        mutableStateOf(
            FormatUtils.resolveCompanyForSimHint(webSettings.companies, capturedCall.simCompanyHint)
        )
    }
    var callType by remember(capturedCall) {
        mutableStateOf(callTypeOptions.first())
    }
    var bookAppointment by remember(capturedCall) { mutableStateOf(false) }
    var appointmentMode by remember(capturedCall) { mutableStateOf("Appointment") }
    var markForFollowUp by remember(capturedCall) { mutableStateOf(false) }
    var location by remember { mutableStateOf("") }
    var branch by remember(showroomOptions) {
        mutableStateOf(showroomOptions.firstOrNull().orEmpty().ifBlank { "Nawala" })
    }
    var apptDate by remember { mutableStateOf(FormatUtils.todayDate()) }
    var apptTime by remember { mutableStateOf(FormatUtils.currentTimeHm()) }
    var duration by remember(capturedCall) { mutableStateOf(capturedCall.callDuration.ifBlank { "0s" }) }
    var note by remember { mutableStateOf("") }
    var detailsShared by remember { mutableStateOf(false) }
    var leadSource by remember(capturedCall) { mutableStateOf("") }
    var leadSourceOther by remember(capturedCall) { mutableStateOf("") }
    var referredBy by remember(capturedCall) { mutableStateOf("") }
    val customValues = remember(capturedCall) { mutableStateMapOf<String, String>() }
    var isSaving by remember(capturedCall) { mutableStateOf(false) }
    var playbackSpeed by remember { mutableStateOf(1f) }

    val existingProfile = remember(phone, records) {
        if (phone.count { it.isDigit() } >= 9) CustomerIntelligence.findProfileByPhone(phone, records)
        else null
    }
    val knownLeadSource = existingProfile?.firstSource
        ?.takeIf { it.isNotBlank() && !it.equals(DefaultLeadSources.UNKNOWN, true) }
        .orEmpty()

    // Inline Voice Recording Player state (listen while filling out the form)
    var hasAudioPermission by remember {
        mutableStateOf(CallRecordingScanner.hasAudioPermission(context))
    }
    var recordings by remember(capturedCall) { mutableStateOf<List<CallRecordingFile>>(emptyList()) }
    var scanningRecordings by remember(capturedCall) { mutableStateOf(false) }
    var remoteAudioError by remember(capturedCall) { mutableStateOf<String?>(null) }
    var playerExpanded by remember { mutableStateOf(true) }
    var selectedRecIndex by remember(capturedCall) { mutableIntStateOf(0) }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
    }

    val manualAudioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val manualRec = CallRecordingFile(
                uriString = uri.toString(),
                filePath = null,
                displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Selected recording",
                dateAddedMillis = System.currentTimeMillis(),
                durationMillis = 0L
            )
            recordings = listOf(manualRec) + recordings.filterNot { it.uriString == manualRec.uriString }
            selectedRecIndex = 0
            customValues[CustomerMetaKeys.RECORDING_URI] = manualRec.uriString
            customValues[CustomerMetaKeys.RECORDING_NAME] = manualRec.displayName
        }
    }

    LaunchedEffect(capturedCall, hasAudioPermission, allRecentCalls, records, recordingsFolderUri) {
        if (capturedCall.recordingStoragePath.isNotBlank() && onLoadRemoteRecording != null) {
            scanningRecordings = true
            remoteAudioError = null
            val res = onLoadRemoteRecording.invoke(capturedCall)
            res.onSuccess { file ->
                val remoteRec = CallRecordingFile(
                    uriString = "remote:${capturedCall.recordingStoragePath}",
                    filePath = file.absolutePath,
                    displayName = capturedCall.recordingName.ifBlank { "Boss Call Recording" },
                    dateAddedMillis = System.currentTimeMillis(),
                    durationMillis = 0L
                )
                recordings = listOf(remoteRec)
                selectedRecIndex = 0
            }.onFailure { err ->
                remoteAudioError = err.message ?: "Unable to load temporary Boss recording."
            }
            scanningRecordings = false
            return@LaunchedEffect
        }
        if (hasAudioPermission || recordingsFolderUri.isNotBlank()) {
            scanningRecordings = true
            recordings = withContext(Dispatchers.IO) {
                val targetName = capturedCall.customerName.trim()
                val dupNameInCalls = targetName.isNotBlank() && allRecentCalls.any { other ->
                    !FormatUtils.phonesMatch(other.phone, capturedCall.phone) &&
                        other.name.trim().equals(targetName, ignoreCase = true)
                }
                val dupNameInCrm = targetName.isNotBlank() && records.any { other ->
                    !FormatUtils.phonesMatch(other.phone, capturedCall.phone) &&
                        other.customerName.trim().equals(targetName, ignoreCase = true)
                }
                CallRecordingScanner.findRecordingsForCustomer(
                    context = context,
                    phone = capturedCall.phone,
                    customerName = capturedCall.customerName,
                    calls = capturedCall.calls,
                    allRecentCalls = allRecentCalls,
                    duplicateNameExists = dupNameInCalls || dupNameInCrm,
                    safTreeUri = recordingsFolderUri
                )
            }
            selectedRecIndex = 0
            scanningRecordings = false
        }
    }

    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingUri by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableIntStateOf(0) }
    var totalDurationMs by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            }
            mediaPlayer = null
        }
    }

    LaunchedEffect(isPlaying, mediaPlayer) {
        while (isActive && isPlaying && mediaPlayer != null) {
            val mp = mediaPlayer
            if (mp != null) {
                runCatching {
                    positionMs = mp.currentPosition
                    totalDurationMs = mp.duration.coerceAtLeast(1)
                }
            }
            delay(250L)
        }
    }

    fun toggleRecordingPlayback(rec: CallRecordingFile) {
        if (playingUri == rec.uriString && mediaPlayer != null) {
            val mp = mediaPlayer!!
            if (mp.isPlaying) {
                mp.pause()
                isPlaying = false
            } else {
                mp.start()
                isPlaying = true
            }
            return
        }

        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        playingUri = null
        isPlaying = false

        val mp = MediaPlayer()
        runCatching {
            if (!rec.filePath.isNullOrBlank()) {
                mp.setDataSource(rec.filePath)
            } else {
                mp.setDataSource(context, Uri.parse(rec.uriString))
            }
            mp.prepare()
            mp.setOnCompletionListener {
                isPlaying = false
                positionMs = 0
            }
            mp.start()
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                runCatching { mp.playbackParams = mp.playbackParams.setSpeed(playbackSpeed) }
            }
            mediaPlayer = mp
            playingUri = rec.uriString
            totalDurationMs = mp.duration.coerceAtLeast(1)
            positionMs = 0
            isPlaying = true
        }.onFailure {
            runCatching { mp.release() }
        }
    }

    val effectiveCallDate = capturedCall.callDate.ifBlank { FormatUtils.todayDate() }.take(10)
    val existingTodayRecord = remember(phone, customerName, records, effectiveCallDate) {
        CrmRepository.findSameDayDuplicateRecord(
            records = records,
            phone = phone,
            customerName = customerName,
            callDate = effectiveCallDate
        )
    }

    val isPositivePriceType = callType.equals("Positive / Price asking", ignoreCase = true)
    val isAppointmentType = callType.equals("Appointment", ignoreCase = true) ||
        (isPositivePriceType && bookAppointment)

    val derivedCallType = when {
        isAppointmentType -> "Appointment"
        isPositivePriceType && markForFollowUp -> "Positive"
        isPositivePriceType -> "Price asking"
        else -> callType
    }
    val derivedStatus = when {
        isAppointmentType -> appointmentMode
        isPositivePriceType && markForFollowUp -> "Positive"
        isPositivePriceType -> "Price asking"
        markForFollowUp -> "Follow-Up"
        else -> callType
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhoneCallback,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "📞 Quick Call Capture",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildString {
                            append("Last: ${capturedCall.direction}")
                            if (capturedCall.callSource.isNotBlank()) append(" (${capturedCall.callSource})")
                            append(" • ${capturedCall.callDate} ${capturedCall.time} • Today Total: ${capturedCall.callDuration.ifBlank { "0s" }}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Inline Voice Recording Player — listen while filling in the form below
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Call Recording (${recordings.size})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (recordings.isNotEmpty()) {
                            IconButton(
                                onClick = { playerExpanded = !playerExpanded },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (playerExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (playerExpanded) "Collapse player" else "Expand player"
                                )
                            }
                        }
                    }

                    if (capturedCall.recordingStoragePath.isNotBlank() && scanningRecordings) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = "Loading temporary Boss recording...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (capturedCall.recordingStoragePath.isNotBlank() && recordings.isEmpty() && !remoteAudioError.isNullOrBlank()) {
                        Text(
                            text = remoteAudioError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusRed
                        )
                    } else if (!hasAudioPermission && capturedCall.recordingStoragePath.isBlank()) {
                        OutlinedButton(
                            onClick = { audioPermLauncher.launch(CallRecordingScanner.requiredAudioPermission()) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Allow Audio Access to Listen While Filling")
                        }
                    } else if (scanningRecordings) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else if (recordings.isEmpty()) {
                        Text(
                            text = "No matching call recording found on device for this call.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (playerExpanded) {
                        val activeRec = recordings.getOrElse(selectedRecIndex) { recordings.first() }
                        val isCurrent = playingUri == activeRec.uriString
                        if (recordings.size > 1) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                recordings.take(4).forEachIndexed { idx, rec ->
                                    FilterChip(
                                        selected = idx == selectedRecIndex,
                                        onClick = {
                                            selectedRecIndex = idx
                                            toggleRecordingPlayback(rec)
                                        },
                                        label = { Text("Rec ${idx + 1} (${FormatUtils.formatTimeFromMillis(rec.dateAddedMillis)})") }
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                onClick = { toggleRecordingPlayback(activeRec) },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("quick_form_audio_play_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isCurrent && isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isCurrent && isPlaying) "Pause recording" else "Play recording",
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AudioFile,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = activeRec.displayName,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isCurrent) {
                                    Text(
                                        text = "${FormatUtils.formatDurationSeconds(positionMs / 1000L)} / ${FormatUtils.formatDurationSeconds(totalDurationMs / 1000L)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Text(
                                        text = "Tap Play to listen • Temporarily cached & synced to Web CRM on Save",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (isCurrent && totalDurationMs > 0) {
                            Slider(
                                value = positionMs.toFloat().coerceIn(0f, totalDurationMs.toFloat()),
                                onValueChange = { newPos ->
                                    positionMs = newPos.toInt()
                                    runCatching { mediaPlayer?.seekTo(positionMs) }
                                },
                                valueRange = 0f..totalDurationMs.toFloat(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(1f to "1x", 1.5f to "1.5x", 2f to "2x").forEach { (spd, lbl) ->
                                    FilterChip(
                                        selected = playbackSpeed == spd,
                                        onClick = {
                                            playbackSpeed = spd
                                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                                                runCatching {
                                                    mediaPlayer?.let { mp ->
                                                        mp.playbackParams = mp.playbackParams.setSpeed(spd)
                                                    }
                                                }
                                            }
                                        },
                                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { manualAudioPicker.launch(arrayOf("audio/*")) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Pick recording manually", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (capturedCall.callSource == "3CX" || (capturedCall.simSlot >= 0 && capturedCall.simCompanyHint.isNotBlank())) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StatusBlue.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SimCard,
                            contentDescription = null,
                            tint = StatusBlue
                        )
                        Text(
                            text = if (capturedCall.callSource == "3CX") {
                                "Detected 3CX Call -> Auto-selected 3CX"
                            } else {
                                "Detected SIM ${capturedCall.simSlot + 1} -> Auto-selected ${capturedCall.simCompanyHint} (you can change below)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else if (capturedCall.callSource == "WhatsApp") {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StatusGreen.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Detected WhatsApp Call",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (existingTodayRecord != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StatusAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Already saved today (${existingTodayRecord.customerName.ifBlank { existingTodayRecord.phone }}) — Saving updates today's record so no duplicate is created.",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusAmber,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            OutlinedTextField(
                value = customerName,
                onValueChange = { customerName = FormatUtils.capitalizeWordsStart(it) },
                label = { Text("Customer Name") },
                supportingText = when (capturedCall.nameSource) {
                    "Truecaller" -> ({
                        Text(
                            text = "Auto-suggested via Truecaller",
                            color = StatusBlue,
                            fontWeight = FontWeight.Medium
                        )
                    })
                    "CRM" -> ({
                        Text(
                            text = "Matched from saved CRM history",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    })
                    else -> null
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Phone Number") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMono),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            CustomerHistoryBanner(
                phone = phone,
                records = records,
                targetDate = capturedCall.callDate.ifBlank { FormatUtils.todayDate() },
                pendingRecordIds = pendingRecordIds
            )

            ExistingCustomerCheckBanner(
                phone = phone,
                customerName = customerName,
                records = records,
                targetDate = effectiveCallDate,
                onAutoFillExisting = { profile ->
                    if (profile.primaryName.isNotBlank()) customerName = profile.primaryName
                    if (leadSource.isBlank() &&
                        profile.firstSource.isNotBlank() &&
                        !profile.firstSource.equals(DefaultLeadSources.UNKNOWN, true)
                    ) {
                        leadSource = profile.firstSource
                    }
                }
            )

            LeadSourceChipPicker(
                selectedSource = leadSource,
                knownSource = knownLeadSource,
                otherText = leadSourceOther,
                referredByText = referredBy,
                leadSources = leadSources,
                allRecords = records,
                collapseWhenKnown = true,
                onSelectSource = { leadSource = it },
                onOtherTextChange = { leadSourceOther = it },
                onReferredByChange = { referredBy = it }
            )

            DropdownSelector(
                label = "Company Name",
                selected = company,
                options = webSettings.companies,
                onSelect = { company = it }
            )

            DropdownSelector(
                label = "Call Type",
                selected = callType,
                options = callTypeOptions,
                onSelect = { chosen ->
                    callType = chosen
                    if (chosen.equals("Appointment", ignoreCase = true)) {
                        bookAppointment = true
                        markForFollowUp = false
                    } else {
                        bookAppointment = false
                        markForFollowUp = false
                    }
                }
            )

            if (isPositivePriceType) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Book Appointment / Will Come", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = "Record showroom visit (Nawala / Mount Lavinia)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = bookAppointment,
                        onCheckedChange = { checked ->
                            bookAppointment = checked
                            if (checked) markForFollowUp = false
                        }
                    )
                }
            }

            if (isAppointmentType) {
                Text(
                    text = "Appointment or Will Come?",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = appointmentMode == "Appointment",
                        onClick = { appointmentMode = "Appointment" },
                        label = { Text("Appointment") },
                        modifier = Modifier.testTag("quick_chip_appointment")
                    )
                    FilterChip(
                        selected = appointmentMode == "Will Come",
                        onClick = { appointmentMode = "Will Come" },
                        label = { Text("Will Come") },
                        modifier = Modifier.testTag("quick_chip_will_come")
                    )
                }

                Text(
                    text = "Showroom / Branch",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    showroomOptions.forEach { sr ->
                        FilterChip(
                            selected = branch.equals(sr, ignoreCase = true),
                            onClick = { branch = sr },
                            label = { Text(sr) }
                        )
                    }
                }

                DatePickerField(
                    label = if (appointmentMode == "Will Come") "Will Come Date" else "Appointment Date",
                    value = apptDate,
                    onValueChange = { apptDate = it }
                )
                TimePickerField(
                    label = if (appointmentMode == "Will Come") "Will Come Time" else "Appointment Time",
                    value = apptTime,
                    onValueChange = { apptTime = it }
                )

                OutlinedTextField(
                    value = duration,
                    onValueChange = { duration = it },
                    label = { Text("Today Total Duration") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = if (isPositivePriceType) "Add to Follow-Ups (Positive)" else "Mark for Follow-Up",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Off by default so non-follow-up calls won't clutter Follow-Ups",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = markForFollowUp,
                        onCheckedChange = { markForFollowUp = it },
                        modifier = Modifier.testTag("quick_manual_followup_switch")
                    )
                }

                if (markForFollowUp) {
                    DatePickerField(
                        label = "Follow-Up Date",
                        value = apptDate,
                        onValueChange = { apptDate = it }
                    )
                }

                SearchableLocationField(
                    value = location,
                    onValueChange = { location = it }
                )

                OutlinedTextField(
                    value = duration,
                    onValueChange = { duration = it },
                    label = { Text("Today Total Duration") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Details / Location Shared on WhatsApp", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = detailsShared,
                        onCheckedChange = { detailsShared = it }
                    )
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = FormatUtils.capitalizeFirst(it) },
                    label = { Text("Call Note (grams, karat, rate quoted...)") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                CustomFieldsSection(
                    configs = customFieldsConfig,
                    targetForm = CustomFieldTarget.CALL_ENTRY,
                    values = customValues,
                    onValueChange = { k, v -> customValues[k] = v }
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = buildString {
                        append("Auto Status: $derivedStatus")
                        if (isAppointmentType && branch.isNotBlank()) append(" • $branch")
                        if (!isAppointmentType && !markForFollowUp) append(" (No follow-up clutter)")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (onDismissUnlabelled != null && existingTodayRecord == null) {
                            onDismissUnlabelled()
                        } else {
                            onDismiss()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (onDismissUnlabelled != null && existingTodayRecord == null) "Later" else "Skip")
                }
                Button(
                    enabled = !isSaving,
                    onClick = {
                        if (isSaving) return@Button
                        isSaving = true
                        val finalCustomValues = customValues.toMutableMap()
                        if (markForFollowUp && !isAppointmentType) {
                            finalCustomValues["manualFollowUp"] = "true"
                        } else {
                            finalCustomValues.remove("manualFollowUp")
                        }
                        val resolvedSource = leadSource.ifBlank { knownLeadSource }
                        if (resolvedSource.isNotBlank()) {
                            finalCustomValues[CustomerMetaKeys.LEAD_SOURCE] = resolvedSource
                            finalCustomValues[CustomerMetaKeys.LAST_LEAD_SOURCE] = resolvedSource
                            finalCustomValues[CustomerMetaKeys.FIRST_LEAD_SOURCE] =
                                knownLeadSource.ifBlank { resolvedSource }
                        }
                        if (leadSourceOther.isNotBlank()) {
                            finalCustomValues[CustomerMetaKeys.LEAD_SOURCE_OTHER] = leadSourceOther.trim()
                        }
                        if (referredBy.isNotBlank()) {
                            finalCustomValues[CustomerMetaKeys.REFERRED_BY] = referredBy.trim()
                        }
                        val phoneKey = FormatUtils.normalizePhoneKey(phone)
                        if (phoneKey.length >= 9) {
                            finalCustomValues[CustomerMetaKeys.CUSTOMER_KEY] = phoneKey
                        }
                        if (capturedCall.recordingStoragePath.isNotBlank()) {
                            finalCustomValues[CustomerMetaKeys.RECORDING_STORAGE_BUCKET] = capturedCall.recordingStorageBucket
                            finalCustomValues[CustomerMetaKeys.RECORDING_STORAGE_PATH] = capturedCall.recordingStoragePath
                            finalCustomValues[CustomerMetaKeys.RECORDING_UPLOADED_REMOTE] = "true"
                            if (capturedCall.recordingName.isNotBlank()) {
                                finalCustomValues[CustomerMetaKeys.RECORDING_NAME] = capturedCall.recordingName
                            }
                            if (capturedCall.recordingMimeType.isNotBlank()) {
                                finalCustomValues[CustomerMetaKeys.RECORDING_MIME_TYPE] = capturedCall.recordingMimeType
                            }
                            if (capturedCall.recordingSizeBytes > 0L) {
                                finalCustomValues[CustomerMetaKeys.RECORDING_SIZE_BYTES] = capturedCall.recordingSizeBytes.toString()
                            }
                        } else {
                            recordings.getOrNull(selectedRecIndex)?.let { rec ->
                                finalCustomValues[CustomerMetaKeys.RECORDING_URI] = rec.uriString
                                finalCustomValues[CustomerMetaKeys.RECORDING_NAME] = rec.displayName
                                if (rec.durationMillis > 0L) {
                                    finalCustomValues[CustomerMetaKeys.RECORDING_DURATION_MS] = rec.durationMillis.toString()
                                }
                            }
                        }
                        onSave(
                            customerName,
                            phone,
                            company,
                            derivedCallType,
                            derivedStatus,
                            if (isAppointmentType) "" else location,
                            if (isAppointmentType) branch else "",
                            if (isAppointmentType || markForFollowUp) apptDate else "",
                            if (isAppointmentType) apptTime else "",
                            duration,
                            if (isAppointmentType) "" else note,
                            if (isAppointmentType) false else detailsShared,
                            if (isAppointmentType) finalCustomValues.toMap() else finalCustomValues.toMap()
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.6f)
                        .testTag("quick_save_to_crm_button")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                    Spacer(Modifier.padding(4.dp))
                    Text(if (existingTodayRecord != null) "Update Today's CRM" else "Quick Save")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CloseDealDialog(
    record: CrmRecord,
    customFieldsConfig: List<CustomFieldConfig>,
    availableCompanies: List<String> = CrmWebSettings.DEFAULT_COMPANIES,
    availableBranches: List<String> = CrmWebSettings.SHOWROOM_BRANCHES,
    onDismiss: () -> Unit,
    onConfirm: (
        nic: String,
        showroom: String,
        weightGrams: Double,
        ratePerGram: Double,
        dealValue: Double,
        note: String,
        customValues: Map<String, String>
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val branchOptions = remember(availableBranches) {
        (CrmWebSettings.SHOWROOM_BRANCHES + availableBranches.map { FormatUtils.normalizeShowroom(it) })
            .filter { it.isNotBlank() }
            .distinct()
    }

    var nic by remember(record) { mutableStateOf(record.nic) }
    var showroom by remember(record) {
        mutableStateOf(record.showroom.ifBlank { branchOptions.firstOrNull().orEmpty().ifBlank { "Nawala" } })
    }
    var weightText by remember(record) {
        mutableStateOf(if (record.weightGrams > 0) record.weightGrams.toString() else "")
    }
    var rateText by remember(record) {
        mutableStateOf(if (record.ratePerGram > 0) record.ratePerGram.toString() else "")
    }
    var dealValueText by remember(record) {
        mutableStateOf(if (record.dealValue > 0) record.dealValue.toLong().toString() else "")
    }
    var manualValueEdited by remember { mutableStateOf(false) }
    var note by remember(record) { mutableStateOf(FormatUtils.capitalizeFirst(record.note)) }
    val customValues = remember(record) {
        mutableStateMapOf<String, String>().apply {
            putAll(record.customValues)
        }
    }

    var pendingCaptureUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var isScanningSlip by remember { mutableStateOf(false) }
    var scanStatusMessage by remember { mutableStateOf<String?>(null) }
    var scanErrorMessage by remember { mutableStateOf<String?>(null) }
    var cameraPermissionDenied by remember { mutableStateOf(false) }

    fun applyExtractedSlip(prepared: PreparedSlipPhoto) {
        scope.launch {
            isScanningSlip = true
            scanErrorMessage = null
            scanStatusMessage = "Reading slip details with AI..."
            try {
                val extracted = PhotoDealExtractor.extractFromPreparedPhoto(
                    prepared = prepared,
                    availableCompanies = availableCompanies.ifEmpty { CrmWebSettings.DEFAULT_COMPANIES },
                    availableBranches = branchOptions
                )
                if (extracted.nic.isNotBlank()) nic = extracted.nic
                if (extracted.branch.isNotBlank()) showroom = extracted.branch
                if (extracted.weightGrams > 0.0) {
                    weightText = if (extracted.weightGrams % 1.0 == 0.0) {
                        extracted.weightGrams.toLong().toString()
                    } else {
                        "%.2f".format(extracted.weightGrams)
                    }
                }
                if (extracted.pricePerGram > 0.0) {
                    rateText = if (extracted.pricePerGram % 1.0 == 0.0) {
                        extracted.pricePerGram.toLong().toString()
                    } else {
                        "%.2f".format(extracted.pricePerGram)
                    }
                }
                if (extracted.totalAmountLkr > 0.0) {
                    manualValueEdited = true
                    dealValueText = if (extracted.totalAmountLkr % 1.0 == 0.0) {
                        extracted.totalAmountLkr.toLong().toString()
                    } else {
                        "%.2f".format(extracted.totalAmountLkr)
                    }
                } else {
                    manualValueEdited = false
                }
                val noteAddition = buildList {
                    if (extracted.jewelleryDetails.isNotBlank()) add(extracted.jewelleryDetails)
                    if (extracted.purityKarat.isNotBlank()) add(extracted.purityKarat)
                    if (extracted.notes.isNotBlank()) add(extracted.notes)
                }.joinToString(" • ")
                if (noteAddition.isNotBlank()) {
                    note = if (note.isBlank()) {
                        noteAddition
                    } else if (!note.contains(noteAddition, ignoreCase = true)) {
                        "$note • $noteAddition"
                    } else {
                        note
                    }
                }
                scanStatusMessage = "✓ Details filled from photo — review before saving."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                scanStatusMessage = null
                scanErrorMessage = PhotoDealExtractor.toUserFriendlyErrorMessage(e)
            } finally {
                isScanningSlip = false
            }
        }
    }

    fun processSlipUri(uri: Uri) {
        scope.launch {
            isScanningSlip = true
            scanErrorMessage = null
            scanStatusMessage = "Preparing slip image..."
            val prepared = runCatching { PhotoDealExtractor.preparePhoto(context, uri) }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    isScanningSlip = false
                    scanStatusMessage = null
                    scanErrorMessage = err.message ?: "Unable to read photo. Try Gallery or retake."
                }.getOrNull() ?: return@launch
            applyExtractedSlip(prepared)
        }
    }

    fun processSlipBitmap(bitmap: Bitmap) {
        scope.launch {
            isScanningSlip = true
            scanErrorMessage = null
            scanStatusMessage = "Preparing captured photo..."
            val prepared = runCatching { PhotoDealExtractor.prepareBitmap(bitmap) }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    isScanningSlip = false
                    scanStatusMessage = null
                    scanErrorMessage = err.message ?: "Unable to process captured photo."
                }.getOrNull() ?: return@launch
            applyExtractedSlip(prepared)
        }
    }

    val quickSnapLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            cameraPermissionDenied = false
            processSlipBitmap(bitmap)
        } else {
            scanErrorMessage = "No photo captured. You can pick one from Gallery."
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val savedUri = pendingCaptureUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
        pendingCaptureUriString = null
        cameraPermissionDenied = false
        if (success && savedUri != null) {
            processSlipUri(savedUri)
        } else if (savedUri != null) {
            // Some OEM cameras return false even after writing bytes
            val hasBytes = runCatching {
                context.contentResolver.openInputStream(savedUri)?.use { it.read() != -1 } == true
            }.getOrDefault(false)
            if (hasBytes) {
                processSlipUri(savedUri)
            }
        }
    }

    fun startCloseDealCamera() {
        runCatching {
            val dir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
            val file = File(dir, "close_slip_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCaptureUriString = uri.toString()
            runCatching {
                val resolved = context.packageManager.queryIntentActivities(
                    Intent(MediaStore.ACTION_IMAGE_CAPTURE),
                    PackageManager.MATCH_DEFAULT_ONLY
                )
                val flags = Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION
                resolved.forEach { info ->
                    val pkg = info.activityInfo?.packageName ?: return@forEach
                    context.grantUriPermission(pkg, uri, flags)
                }
            }
            takePictureLauncher.launch(uri)
        }.onFailure {
            pendingCaptureUriString = null
            runCatching { quickSnapLauncher.launch(null) }.onFailure { err ->
                scanErrorMessage = "Unable to open camera (${err.localizedMessage ?: "error"}). Try Gallery."
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraPermissionDenied = false
            scanErrorMessage = null
            startCloseDealCamera()
        } else {
            cameraPermissionDenied = true
            scanErrorMessage = "Camera permission denied. Allow Camera in Settings or choose from Gallery."
        }
    }

    val getContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            cameraPermissionDenied = false
            processSlipUri(uri)
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            cameraPermissionDenied = false
            processSlipUri(uri)
        }
    }

    LaunchedEffect(weightText, rateText) {
        if (!manualValueEdited) {
            val w = FormatUtils.parseFlexibleDouble(weightText)
            val r = FormatUtils.parseFlexibleDouble(rateText)
            if (w > 0 && r > 0) {
                val calc = w * r
                dealValueText = if (calc % 1.0 == 0.0) calc.toLong().toString() else "%.2f".format(calc)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("💰 Close Deal • ${record.customerName.ifBlank { record.phone }}")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Compact Camera / Gallery AI Slip Scan bar
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = GoldAccent.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "📸 Scan Slip (Auto-Fill Details)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                enabled = !isScanningSlip,
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        startCloseDealCamera()
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("close_deal_camera_button")
                            ) {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Camera", maxLines = 1)
                            }
                            OutlinedButton(
                                enabled = !isScanningSlip,
                                onClick = {
                                    runCatching {
                                        pickPhotoLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }.onFailure {
                                        runCatching { getContentLauncher.launch("image/*") }.onFailure { err ->
                                            scanErrorMessage = "Unable to open gallery (${err.localizedMessage ?: "error"})."
                                        }
                                    }
                                },
                                border = BorderStroke(1.dp, GoldAccent),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("close_deal_gallery_button")
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Gallery", maxLines = 1)
                            }
                        }
                        if (isScanningSlip) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        if (scanStatusMessage != null) {
                            Text(
                                text = scanStatusMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (scanStatusMessage?.startsWith("✓") == true) StatusGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (scanErrorMessage != null) {
                            Text(
                                text = scanErrorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusRed
                            )
                            if (cameraPermissionDenied) {
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = Uri.fromParts("package", context.packageName, null)
                                            }
                                            context.startActivity(intent)
                                        }
                                    }
                                ) {
                                    Text("Open App Settings")
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = nic,
                    onValueChange = { nic = it.uppercase() },
                    label = { Text("NIC Number") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Showroom", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    branchOptions.forEach { sr ->
                        FilterChip(
                            selected = showroom.equals(sr, ignoreCase = true),
                            onClick = { showroom = sr },
                            label = { Text(sr) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = weightText,
                        onValueChange = {
                            weightText = it
                            manualValueEdited = false
                        },
                        label = { Text("Weight (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = {
                            rateText = it
                            manualValueEdited = false
                        },
                        label = { Text("Rate / g") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = dealValueText,
                    onValueChange = {
                        dealValueText = it
                        manualValueEdited = true
                    },
                    label = { Text("Total Deal Value (LKR)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = FormatUtils.capitalizeFirst(it) },
                    label = { Text("Deal Note") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                CustomFieldsSection(
                    configs = customFieldsConfig,
                    targetForm = CustomFieldTarget.CLOSE_DEAL_FORM,
                    values = customValues,
                    onValueChange = { k, v -> customValues[k] = v }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        nic,
                        showroom,
                        FormatUtils.parseFlexibleDouble(weightText),
                        FormatUtils.parseFlexibleDouble(rateText),
                        FormatUtils.parseFlexibleDouble(dealValueText),
                        note,
                        customValues.toMap()
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                modifier = Modifier.testTag("confirm_close_deal_button")
            ) {
                Text("Closed Business")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CancelAppointmentDialog(
    record: CrmRecord,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    val presets = listOf(
        "Not arrived",
        "No answer / unreachable",
        "Customer postponed",
        "Sold elsewhere",
        "Price too low"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Not Arrived / Cancel Appointment")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Customer: ${record.customerName.ifBlank { record.phone }}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = reason == preset,
                            onClick = { reason = preset },
                            label = { Text(preset) }
                        )
                    }
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = FormatUtils.capitalizeFirst(it) },
                    label = { Text("Reason") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(reason.ifBlank { "Not arrived / Cancelled" }) },
                colors = ButtonDefaults.buttonColors(containerColor = StatusRed)
            ) {
                Text("Save Cancelled")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Keep")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotVisitedNoAnswerDialog(
    record: CrmRecord,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var detail by remember(record) { mutableStateOf("") }
    val presets = listOf(
        "Not Visited",
        "Not Answer",
        "No Answer - Ringing",
        "Phone Switched Off",
        "Customer Postponed"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Not Visited / Not Answer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Customer: ${record.customerName.ifBlank { record.phone }}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = detail.equals(preset, ignoreCase = true),
                            onClick = { detail = preset },
                            label = { Text(preset) }
                        )
                    }
                }
                OutlinedTextField(
                    value = detail,
                    onValueChange = { detail = FormatUtils.capitalizeFirst(it) },
                    label = { Text("Type status / reason (optional)") },
                    placeholder = { Text("e.g. Not Visited, Not Answer, Call back evening") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(detail.trim().ifBlank { "Not Visited / Not Answer" }) },
                colors = ButtonDefaults.buttonColors(containerColor = StatusRed)
            ) {
                Text("Save Outcome")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisitedOnlyReasonDialog(
    record: CrmRecord,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember(record) { mutableStateOf("") }
    val presets = listOf(
        "Rate checking only",
        "Customer will think & return",
        "Bringing more items later",
        "Testing done only",
        "Document / ID issue"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Visited Only • Add Reason") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Customer: ${record.customerName.ifBlank { record.phone }}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = reason.equals(preset, ignoreCase = true),
                            onClick = { reason = preset },
                            label = { Text(preset) }
                        )
                    }
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = FormatUtils.capitalizeFirst(it) },
                    label = { Text("Visited Only Reason *") },
                    placeholder = { Text("Enter why deal wasn't closed...") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(reason.trim().ifBlank { "Visited Only" }) }
            ) {
                Text("Save Visited Only")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun RescheduleFollowUpDialog(
    record: CrmRecord,
    onDismiss: () -> Unit,
    onConfirm: (newDate: String, newTime: String, note: String) -> Unit
) {
    var newDate by remember(record) {
        mutableStateOf(FormatUtils.tomorrowDate())
    }
    var newTime by remember(record) {
        mutableStateOf(record.apptTime.ifBlank { FormatUtils.currentTimeHm() })
    }
    var note by remember(record) {
        mutableStateOf(FormatUtils.capitalizeFirst(record.note))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reschedule Follow-Up") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Customer: ${record.customerName.ifBlank { record.phone }}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                DatePickerField(
                    label = "New Date",
                    value = newDate,
                    onValueChange = { newDate = it }
                )
                TimePickerField(
                    label = "New Time",
                    value = newTime,
                    onValueChange = { newTime = it }
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = FormatUtils.capitalizeFirst(it) },
                    label = { Text("Note (optional)") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(newDate.trim(), newTime.trim(), note.trim()) },
                enabled = newDate.isNotBlank()
            ) {
                Text("Save Reschedule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

enum class FollowUpDoneChoice(val label: String) {
    APPOINTMENT_OR_WILL_COME("Appointment / Will Come"),
    NOT_INTERESTED("Customer Not Interested"),
    NO_ANSWER("No Answer")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FollowUpOutcomeDialog(
    record: CrmRecord,
    branches: List<String>,
    onDismiss: () -> Unit,
    onAppointmentWillCome: (mode: String, branch: String, date: String, time: String, note: String) -> Unit,
    onNotInterested: (note: String) -> Unit,
    onNoAnswer: (needFollowBack: Boolean, followBackDate: String, note: String) -> Unit
) {
    val showroomOptions = remember(branches) {
        (CrmWebSettings.SHOWROOM_BRANCHES + branches.map { FormatUtils.normalizeShowroom(it) })
            .filter { it.isNotBlank() }
            .distinct()
    }
    var choice by remember(record) { mutableStateOf(FollowUpDoneChoice.APPOINTMENT_OR_WILL_COME) }
    var apptMode by remember(record) { mutableStateOf("Appointment") }
    var branch by remember(showroomOptions) {
        mutableStateOf(record.branch.ifBlank { showroomOptions.firstOrNull().orEmpty().ifBlank { "Nawala" } })
    }
    var apptDate by remember(record) { mutableStateOf(FormatUtils.todayDate()) }
    var apptTime by remember(record) { mutableStateOf(FormatUtils.currentTimeHm()) }
    var needFollowBack by remember(record) { mutableStateOf(true) }
    var followBackDate by remember(record) { mutableStateOf(FormatUtils.tomorrowDate()) }
    var note by remember(record) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Follow-Up Done • ${record.customerName.ifBlank { record.phone }}")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Select Follow-Up Result:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FollowUpDoneChoice.entries.forEach { opt ->
                        FilterChip(
                            selected = choice == opt,
                            onClick = { choice = opt },
                            label = { Text(opt.label) },
                            modifier = Modifier.testTag("followup_choice_${opt.name.lowercase()}")
                        )
                    }
                }

                when (choice) {
                    FollowUpDoneChoice.APPOINTMENT_OR_WILL_COME -> {
                        Text(
                            text = "Appointment or Will Come?",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = apptMode == "Appointment",
                                onClick = { apptMode = "Appointment" },
                                label = { Text("Appointment") }
                            )
                            FilterChip(
                                selected = apptMode == "Will Come",
                                onClick = { apptMode = "Will Come" },
                                label = { Text("Will Come") }
                            )
                        }
                        Text(
                            text = "Showroom / Branch",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            showroomOptions.forEach { sr ->
                                FilterChip(
                                    selected = branch.equals(sr, ignoreCase = true),
                                    onClick = { branch = sr },
                                    label = { Text(sr) }
                                )
                            }
                        }
                        DatePickerField(
                            label = "$apptMode Date",
                            value = apptDate,
                            onValueChange = { apptDate = it }
                        )
                        TimePickerField(
                            label = "$apptMode Time",
                            value = apptTime,
                            onValueChange = { apptTime = it }
                        )
                    }
                    FollowUpDoneChoice.NOT_INTERESTED -> {
                        Text(
                            text = "Follow-up will be marked completed as Not Interested and removed from Follow-Ups.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FollowUpDoneChoice.NO_ANSWER -> {
                        Text(
                            text = "Do you need another Follow-Back?",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = needFollowBack,
                                onClick = { needFollowBack = true },
                                label = { Text("Yes, Schedule Follow-Back") },
                                modifier = Modifier.testTag("followup_no_answer_reschedule")
                            )
                            FilterChip(
                                selected = !needFollowBack,
                                onClick = { needFollowBack = false },
                                label = { Text("No Follow-Back (Finish)") },
                                modifier = Modifier.testTag("followup_no_answer_finish")
                            )
                        }
                        if (needFollowBack) {
                            DatePickerField(
                                label = "Follow-Back Date",
                                value = followBackDate,
                                onValueChange = { followBackDate = it }
                            )
                        } else {
                            Text(
                                text = "Follow-up will be closed permanently and will not show again.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = FormatUtils.capitalizeFirst(it) },
                    label = { Text("Note (optional)") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = when (choice) {
                    FollowUpDoneChoice.APPOINTMENT_OR_WILL_COME -> apptDate.isNotBlank()
                    FollowUpDoneChoice.NO_ANSWER -> !needFollowBack || followBackDate.isNotBlank()
                    FollowUpDoneChoice.NOT_INTERESTED -> true
                },
                onClick = {
                    when (choice) {
                        FollowUpDoneChoice.APPOINTMENT_OR_WILL_COME ->
                            onAppointmentWillCome(apptMode, branch, apptDate.trim(), apptTime.trim(), note.trim())
                        FollowUpDoneChoice.NOT_INTERESTED ->
                            onNotInterested(note.trim())
                        FollowUpDoneChoice.NO_ANSWER ->
                            onNoAnswer(needFollowBack, followBackDate.trim(), note.trim())
                    }
                },
                modifier = Modifier.testTag("confirm_followup_outcome_button")
            ) {
                Text("Save Outcome")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun RecordEditDialog(
    record: CrmRecord,
    webSettings: CrmWebSettings,
    customFieldsConfig: List<CustomFieldConfig>,
    canViewSlipPhoto: Boolean = false,
    onViewSlipPhoto: () -> Unit = {},
    onDismiss: () -> Unit,
    onOpenCloseDeal: () -> Unit,
    canDelete: Boolean = false,
    onDelete: () -> Unit = {},
    onSave: (
        customerName: String,
        phone: String,
        company: String,
        location: String,
        callType: String,
        status: String,
        branch: String,
        apptDate: String,
        apptTime: String,
        note: String,
        detailsShared: Boolean,
        followUpDone: Boolean,
        customValues: Map<String, String>,
        manualRegular: Boolean
    ) -> Unit
) {
    var showDeleteConfirm by remember(record) { mutableStateOf(false) }
    var customerName by remember(record) { mutableStateOf(FormatUtils.capitalizeWordsStart(record.customerName)) }
    var phone by remember(record) { mutableStateOf(record.phone) }
    var company by remember(record) { mutableStateOf(record.company) }
    var location by remember(record) { mutableStateOf(FormatUtils.capitalizeWordsStart(record.location)) }
    var callType by remember(record) { mutableStateOf(record.callType) }
    var status by remember(record) { mutableStateOf(record.status) }
    var branch by remember(record) { mutableStateOf(record.branch) }
    var apptDate by remember(record) { mutableStateOf(record.apptDate) }
    var apptTime by remember(record) { mutableStateOf(record.apptTime) }
    var note by remember(record) { mutableStateOf(FormatUtils.capitalizeFirst(record.note)) }
    var detailsShared by remember(record) { mutableStateOf(record.detailsShared) }
    var followUpDone by remember(record) { mutableStateOf(record.followUpDone) }
    var manualRegular by remember(record) { mutableStateOf(record.manualRegular) }
    var manualFollowUp by remember(record) {
        mutableStateOf(record.customValues["manualFollowUp"].equals("true", ignoreCase = true))
    }
    val customValues = remember(record) {
        mutableStateMapOf<String, String>().apply { putAll(record.customValues) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Customer Record") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = customerName,
                    onValueChange = { customerName = FormatUtils.capitalizeWordsStart(it) },
                    label = { Text("Customer Name") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownSelector(
                    label = "Company",
                    selected = company,
                    options = (webSettings.companies + listOf(record.company))
                        .filter { it.isNotBlank() }
                        .distinct(),
                    onSelect = { company = it }
                )
                DropdownSelector(
                    label = "Call Type",
                    selected = callType,
                    options = (CrmWebSettings.CALL_TYPES + listOf(record.callType, "Walk-In"))
                        .filter { it.isNotBlank() }
                        .distinct(),
                    onSelect = { callType = it }
                )
                DropdownSelector(
                    label = "Status",
                    selected = status,
                    options = (webSettings.statuses + listOf("Business Closed", "Appointment Cancelled", record.status))
                        .filter { it.isNotBlank() }
                        .distinct(),
                    onSelect = { status = it }
                )
                SearchableLocationField(
                    value = location,
                    onValueChange = { location = it }
                )
                DropdownSelector(
                    label = "Showroom / Branch",
                    selected = branch,
                    options = (CrmWebSettings.SHOWROOM_BRANCHES + webSettings.branches + listOf(record.branch))
                        .filter { it.isNotBlank() }
                        .distinct(),
                    onSelect = { branch = it }
                )
                DatePickerField(
                    label = "Appointment Date",
                    value = apptDate,
                    onValueChange = { apptDate = it }
                )
                TimePickerField(
                    label = "Appointment Time",
                    value = apptTime,
                    onValueChange = { apptTime = it }
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = FormatUtils.capitalizeFirst(it) },
                    label = { Text("Note") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Details Shared", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = detailsShared, onCheckedChange = { detailsShared = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Mark for Follow-Up", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = manualFollowUp,
                        onCheckedChange = { checked ->
                            manualFollowUp = checked
                            if (checked) {
                                customValues["manualFollowUp"] = "true"
                                followUpDone = false
                            } else {
                                customValues["manualFollowUp"] = "false"
                            }
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Follow-Up Done", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = followUpDone, onCheckedChange = { followUpDone = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Regular Customer Tag", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Switch New ↔ Regular for closed customers if older history is missing",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = manualRegular,
                        onCheckedChange = { manualRegular = it },
                        modifier = Modifier.testTag("edit_manual_regular_switch")
                    )
                }

                CustomFieldsSection(
                    configs = customFieldsConfig,
                    targetForm = CustomFieldTarget.ALL,
                    values = customValues,
                    onValueChange = { k, v -> customValues[k] = v }
                )

                if (record.customValues["photoStoragePath"]?.isNotBlank() == true && canViewSlipPhoto) {
                    OutlinedButton(
                        onClick = onViewSlipPhoto,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("🔒 View Private Slip Photo")
                    }
                }

                OutlinedButton(
                    onClick = onOpenCloseDeal,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("💰 Closed Business (Close Deal Form)")
                }

                if (canDelete) {
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_dialog_delete_record_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete record from CRM",
                            tint = StatusRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = "Delete Record from CRM (Admin)",
                            color = StatusRed,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        customerName,
                        phone,
                        company,
                        location,
                        callType,
                        status,
                        branch,
                        apptDate,
                        apptTime,
                        note,
                        detailsShared,
                        followUpDone,
                        customValues.toMap(),
                        manualRegular
                    )
                }
            ) {
                Text("Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Record Permanently?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Remove \"${record.customerName.ifBlank { record.phone }}\" (${record.phone}) from BOTH Android and Web CRM? This cannot be undone."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                    modifier = Modifier.testTag("confirm_edit_dialog_delete_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
