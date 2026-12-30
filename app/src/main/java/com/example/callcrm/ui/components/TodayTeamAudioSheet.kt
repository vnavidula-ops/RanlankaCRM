package com.example.callcrm.ui.components

import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.callcrm.ai.CallAnalysisUiState
import com.example.callcrm.ai.CallRecordingAnalyzer
import com.example.callcrm.model.TodayTempRecording
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.GoldBright
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.StatusAmber
import com.example.callcrm.ui.theme.StatusBlue
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.util.FormatUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiCallAnalysisCard(
    state: CallAnalysisUiState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (state) {
        CallAnalysisUiState.Idle -> Unit

        CallAnalysisUiState.Analyzing -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = GoldAccent.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("ai_analysis_loading_card")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        color = MaroonPrimary,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AI is analyzing this call...",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Understands Sinhala, Singlish, Tamil & English",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        is CallAnalysisUiState.Error -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StatusRed.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.4f)),
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("ai_analysis_error_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusRed
                    )
                    OutlinedButton(
                        onClick = onRetry,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ai_analysis_retry_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Retry AI Analysis")
                    }
                }
            }
        }

        is CallAnalysisUiState.Success -> {
            val result = state.result
            val sentimentTint = when (result.sentiment.lowercase(Locale.ROOT)) {
                "positive" -> StatusGreen
                "frustrated" -> StatusRed
                "urgent", "hesitant" -> StatusAmber
                else -> StatusBlue
            }
            val scoreTint = when {
                result.staffQualityScore >= 4 -> StatusGreen
                result.staffQualityScore == 3 -> StatusAmber
                else -> StatusRed
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.65f)),
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("ai_analysis_result_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = GoldAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "AI Call Analysis",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaroonPrimary
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        InfoChip(text = result.sentiment, tint = sentimentTint)
                        InfoChip(
                            text = "★ ${result.staffQualityScore}/5 Quality",
                            tint = scoreTint
                        )
                        if (result.followUpNeeded) {
                            InfoChip(text = "Follow-Up Needed", tint = StatusAmber)
                        }
                    }

                    if (result.summary.isNotBlank()) {
                        Text(
                            text = result.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (result.customerIntent.isNotBlank()) {
                            AnalysisDetailRow(label = "Intent", value = result.customerIntent)
                        }
                        if (result.itemsDiscussed.isNotBlank()) {
                            AnalysisDetailRow(label = "Items", value = result.itemsDiscussed)
                        }
                        if (result.quotedRateOrAmount.isNotBlank()) {
                            AnalysisDetailRow(label = "Rate / Amount", value = result.quotedRateOrAmount)
                        }
                        if (result.leadSourceMentioned.isNotBlank()) {
                            AnalysisDetailRow(label = "Lead Source", value = result.leadSourceMentioned)
                        }
                    }

                    if (result.keyPoints.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Key Points",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            result.keyPoints.forEach { point ->
                                Text(
                                    text = "• $point",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (result.recommendedAction.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StatusGreen.copy(alpha = 0.09f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Recommended Action",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusGreen
                                )
                                Text(
                                    text = result.recommendedAction,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (result.staffFeedback.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = GoldAccent.copy(alpha = 0.10f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = GoldAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Staff Coaching Feedback",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaroonPrimary
                                    )
                                }
                                Text(
                                    text = result.staffFeedback,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalysisDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(88.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TodayTeamAudioSheet(
    recordings: List<TodayTempRecording>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onLoadAudioFile: suspend (TodayTempRecording) -> Result<File>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val today = remember { FormatUtils.todayDate() }

    var selectedMember by remember { mutableStateOf("All") }
    val owners = remember(recordings) {
        listOf("All") + recordings.map { it.ownerName.ifBlank { "Team Member" } }.distinct()
    }
    val filtered = remember(recordings, selectedMember) {
        if (selectedMember == "All") recordings
        else recordings.filter { it.ownerName.ifBlank { "Team Member" } == selectedMember }
    }

    // Remote file cache, download errors & AI states keyed by recording id/path
    val cachedFiles = remember { mutableStateMapOf<String, File>() }
    val loadingIds = remember { mutableStateMapOf<String, Boolean>() }
    val errorMessages = remember { mutableStateMapOf<String, String>() }
    val aiStates = remember { mutableStateMapOf<String, CallAnalysisUiState>() }

    // Local audio file analyzer state
    var localUri by remember { mutableStateOf<Uri?>(null) }
    var localDisplayName by remember { mutableStateOf("") }
    var localAiState by remember { mutableStateOf<CallAnalysisUiState>(CallAnalysisUiState.Idle) }

    fun runLocalAudioAnalysis(uri: Uri, name: String) {
        localAiState = CallAnalysisUiState.Analyzing
        scope.launch {
            localAiState = runCatching {
                CallRecordingAnalyzer.analyzeAudioUri(
                    context = context,
                    uri = uri,
                    displayName = name,
                    contextHint = "Local audio file analyzed by Boss/Admin"
                )
            }.fold(
                onSuccess = { CallAnalysisUiState.Success(it) },
                onFailure = { CallAnalysisUiState.Error(CallRecordingAnalyzer.toUserFriendlyErrorMessage(it)) }
            )
        }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val resolvedName = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
            }.getOrNull().orEmpty().ifBlank { uri.lastPathSegment.orEmpty().ifBlank { "Selected Audio" } }
            localUri = uri
            localDisplayName = resolvedName
            runLocalAudioAnalysis(uri, resolvedName)
        }
    }

    // Single shared MediaPlayer instance for playback
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingKey by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableIntStateOf(0) }
    var totalDurationMs by remember { mutableIntStateOf(0) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            }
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

    fun applySpeed(mp: MediaPlayer, speed: Float) {
        runCatching {
            val params = PlaybackParams().setSpeed(speed)
            mp.playbackParams = params
        }
    }

    fun playOrPause(key: String, file: File) {
        if (playingKey == key && mediaPlayer != null) {
            val mp = mediaPlayer!!
            if (mp.isPlaying) {
                mp.pause()
                isPlaying = false
            } else {
                applySpeed(mp, playbackSpeed)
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
        playingKey = null
        isPlaying = false

        val mp = MediaPlayer()
        runCatching {
            mp.setDataSource(file.absolutePath)
            mp.prepare()
            if (playbackSpeed != 1f) applySpeed(mp, playbackSpeed)
            mp.setOnCompletionListener {
                isPlaying = false
                positionMs = 0
            }
            mp.start()
            mediaPlayer = mp
            playingKey = key
            positionMs = 0
            totalDurationMs = mp.duration.coerceAtLeast(1)
            isPlaying = true
        }.onFailure { err ->
            runCatching { mp.release() }
            errorMessages[key] = err.message ?: "Unable to play this recording."
        }
    }

    fun analyzeRecording(rec: TodayTempRecording, key: String) {
        aiStates[key] = CallAnalysisUiState.Analyzing
        scope.launch {
            val fileResult = cachedFiles[key]?.takeIf { it.exists() }?.let { Result.success(it) }
                ?: onLoadAudioFile(rec).onSuccess { cachedFiles[key] = it }
            fileResult.fold(
                onSuccess = { file ->
                    val hint = listOf(
                        rec.ownerName.takeIf { it.isNotBlank() }?.let { "Staff: $it (${rec.ownerRole})" },
                        rec.customerName.takeIf { it.isNotBlank() }?.let { "Customer: $it" },
                        rec.phone.takeIf { it.isNotBlank() }?.let { "Phone: $it" },
                        rec.company.takeIf { it.isNotBlank() }?.let { "Company: $it" },
                        rec.direction.takeIf { it.isNotBlank() }?.let { "Direction: $it" },
                        rec.durationText.takeIf { it.isNotBlank() }?.let { "Duration: $it" }
                    ).filterNotNull().joinToString(", ")

                    aiStates[key] = runCatching {
                        CallRecordingAnalyzer.analyzeAudioFile(
                            file = file,
                            mimeType = rec.mimeType,
                            contextHint = hint
                        )
                    }.fold(
                        onSuccess = { CallAnalysisUiState.Success(it) },
                        onFailure = { CallAnalysisUiState.Error(CallRecordingAnalyzer.toUserFriendlyErrorMessage(it)) }
                    )
                },
                onFailure = { err ->
                    aiStates[key] = CallAnalysisUiState.Error(
                        err.message ?: "Could not download audio recording for AI analysis."
                    )
                }
            )
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("today_team_audio_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaroonPrimary
                        )
                        Text(
                            text = "Today's Team Audio",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        InfoChip(text = today, tint = GoldAccent)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Today only • Not saved to CRM database • Auto-clears after midnight",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("today_audio_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close Today's Team Audio"
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("today_audio_refresh_button")
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            color = GoldBright,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = GoldBright,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Refresh")
                }

                OutlinedButton(
                    onClick = { audioPicker.launch(arrayOf("audio/*")) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("today_audio_analyze_local_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Analyze Local File", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (owners.size > 2) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(owners) { owner ->
                        val count = if (owner == "All") recordings.size else recordings.count {
                            it.ownerName.ifBlank { "Team Member" } == owner
                        }
                        FilterChip(
                            selected = selectedMember == owner,
                            onClick = { selectedMember = owner },
                            label = { Text("$owner ($count)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaroonPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                if (localAiState != CallAnalysisUiState.Idle) {
                    item(key = "local_file_ai") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AudioFile,
                                        contentDescription = null,
                                        tint = MaroonPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = localDisplayName.ifBlank { "Local Audio File" },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        localAiState = CallAnalysisUiState.Idle
                                        localUri = null
                                        localDisplayName = ""
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear local file analysis"
                                    )
                                }
                            }
                            AiCallAnalysisCard(
                                state = localAiState,
                                onRetry = {
                                    localUri?.let { runLocalAudioAnalysis(it, localDisplayName) }
                                }
                            )
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item(key = "empty_today_team_audio") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "No team call recordings for today yet",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "When team members refresh their Calls tab, today's recordings appear here for Boss & Admin only. You can also tap Analyze Local File above anytime.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = filtered,
                        key = { it.id.ifBlank { it.storagePath } }
                    ) { rec ->
                        val recKey = rec.id.ifBlank { rec.storagePath }
                        val isCurrent = playingKey == recKey
                        val isLoadingFile = loadingIds[recKey] == true
                        val fileError = errorMessages[recKey]
                        val aiState = aiStates[recKey] ?: CallAnalysisUiState.Idle
                        val sizeMb = if (rec.sizeBytes > 0L) {
                            String.format(Locale.US, "%.2f MB", rec.sizeBytes / (1024.0 * 1024.0))
                        } else ""

                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("today_audio_item_card_$recKey")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = listOf(
                                            rec.ownerName.ifBlank { "Team Member" },
                                            rec.ownerRole.takeIf { it.isNotBlank() }
                                        ).filterNotNull().joinToString(" • "),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaroonPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (rec.time.isNotBlank()) {
                                        Text(
                                            text = rec.time,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            if (isLoadingFile) return@Surface
                                            val cached = cachedFiles[recKey]
                                            if (cached != null && cached.exists()) {
                                                playOrPause(recKey, cached)
                                            } else {
                                                loadingIds[recKey] = true
                                                errorMessages.remove(recKey)
                                                scope.launch {
                                                    val res = onLoadAudioFile(rec)
                                                    loadingIds[recKey] = false
                                                    res.onSuccess { file ->
                                                        cachedFiles[recKey] = file
                                                        playOrPause(recKey, file)
                                                    }.onFailure { err ->
                                                        errorMessages[recKey] =
                                                            err.message ?: "Unable to load audio recording."
                                                    }
                                                }
                                            }
                                        },
                                        shape = CircleShape,
                                        color = MaroonPrimary,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("today_audio_play_button_$recKey")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (isLoadingFile) {
                                                CircularProgressIndicator(
                                                    color = GoldBright,
                                                    strokeWidth = 2.dp,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = if (isCurrent && isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                    contentDescription = if (isCurrent && isPlaying) "Pause recording" else "Play recording",
                                                    tint = GoldBright
                                                )
                                            }
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rec.customerName.ifBlank { rec.phone.ifBlank { "Customer Call" } },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (rec.phone.isNotBlank()) {
                                            Text(
                                                text = rec.phone,
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Text(
                                            text = listOf(rec.direction, rec.durationText, sizeMb)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (rec.company.isNotBlank()) {
                                    InfoChip(text = rec.company, tint = StatusBlue)
                                }

                                if (isCurrent && totalDurationMs > 0) {
                                    LinearProgressIndicator(
                                        progress = { (positionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${FormatUtils.formatDurationSeconds(positionMs / 1000L)} / ${FormatUtils.formatDurationSeconds(totalDurationMs / 1000L)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            listOf(1f to "1x", 1.5f to "1.5x", 2f to "2x").forEach { (spd, label) ->
                                                FilterChip(
                                                    selected = playbackSpeed == spd,
                                                    onClick = {
                                                        playbackSpeed = spd
                                                        mediaPlayer?.let { applySpeed(it, spd) }
                                                    },
                                                    label = { Text(label) },
                                                    modifier = Modifier.minimumInteractiveComponentSize()
                                                )
                                            }
                                        }
                                    }
                                }

                                if (!fileError.isNullOrBlank()) {
                                    Text(
                                        text = fileError,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusRed
                                    )
                                }

                                OutlinedButton(
                                    onClick = { analyzeRecording(rec, recKey) },
                                    enabled = aiState !is CallAnalysisUiState.Analyzing,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("today_audio_ai_analyze_button_$recKey")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = GoldAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (aiState is CallAnalysisUiState.Success) {
                                            "Re-analyze with AI"
                                        } else {
                                            "AI Analyze Call"
                                        }
                                    )
                                }

                                AiCallAnalysisCard(
                                    state = aiState,
                                    onRetry = { analyzeRecording(rec, recKey) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
