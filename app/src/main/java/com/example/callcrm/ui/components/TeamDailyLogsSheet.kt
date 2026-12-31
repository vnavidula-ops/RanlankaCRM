package com.example.callcrm.ui.components

import android.media.MediaPlayer
import android.media.PlaybackParams
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.callcrm.ai.CallAnalysisUiState
import com.example.callcrm.ai.CallRecordingAnalyzer
import com.example.callcrm.model.TeamDailyCallEntry
import com.example.callcrm.model.TeamMemberDailyLog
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

private enum class RoleFilter(val label: String) {
    ALL("All"),
    STAFF("Staff"),
    MANAGER("Manager"),
    BOSS("Boss"),
    ADMIN("Admin")
}

private enum class DetailCallFilter(val label: String) {
    ALL("All"),
    SAVED("Saved"),
    NOT_SAVED("Not Saved"),
    WITH_AUDIO("With Audio")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TeamDailyLogsSheet(
    profiles: List<TeamMemberDailyLog>,
    isRefreshing: Boolean,
    isSuperAdmin: Boolean = true,
    errorMessage: String? = null,
    onRefresh: () -> Unit,
    onLoadCallAudioFile: suspend (TeamMemberDailyLog, TeamDailyCallEntry) -> Result<File>,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val today = remember { FormatUtils.todayDate() }

    var selectedRoleFilter by remember { mutableStateOf(RoleFilter.ALL) }
    var selectedProfileUid by remember { mutableStateOf<String?>(null) }
    var detailFilter by remember { mutableStateOf(DetailCallFilter.ALL) }

    val selectedProfile = remember(profiles, selectedProfileUid) {
        selectedProfileUid?.let { uid -> profiles.firstOrNull { it.ownerUid == uid } }
    }

    val cachedFiles = remember { mutableStateMapOf<String, File>() }
    val loadingIds = remember { mutableStateMapOf<String, Boolean>() }
    val errorMessages = remember { mutableStateMapOf<String, String>() }
    val aiStates = remember { mutableStateMapOf<String, CallAnalysisUiState>() }

    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingKey by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableIntStateOf(0) }
    var totalDurationMs by remember { mutableIntStateOf(0) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }

    fun stopPlayback() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        playingKey = null
        isPlaying = false
        positionMs = 0
        totalDurationMs = 0
    }

    DisposableEffect(Unit) {
        onDispose { stopPlayback() }
    }

    if (selectedProfile != null) {
        BackHandler {
            stopPlayback()
            selectedProfileUid = null
            detailFilter = DetailCallFilter.ALL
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
        runCatching { mp.playbackParams = PlaybackParams().setSpeed(speed) }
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
        stopPlayback()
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

    fun analyzeCall(profile: TeamMemberDailyLog, call: TeamDailyCallEntry, key: String) {
        aiStates[key] = CallAnalysisUiState.Analyzing
        scope.launch {
            val fileResult = cachedFiles[key]?.takeIf { it.exists() }?.let { Result.success(it) }
                ?: onLoadCallAudioFile(profile, call).onSuccess { cachedFiles[key] = it }
            fileResult.fold(
                onSuccess = { file ->
                    val hint = listOfNotNull(
                        "Staff: ${profile.ownerName} (${prettyRole(profile.ownerRole)})",
                        call.name.takeIf { it.isNotBlank() }?.let { "Customer: $it" },
                        call.phone.takeIf { it.isNotBlank() }?.let { "Phone: $it" },
                        call.simCompanyHint.takeIf { it.isNotBlank() }?.let { "Company: $it" },
                        "Direction: ${call.direction}",
                        call.durationText.takeIf { it.isNotBlank() }?.let { "Duration: $it" },
                        if (call.isSaved) "Saved to CRM: Yes" else "Saved to CRM: No"
                    ).joinToString(", ")

                    aiStates[key] = runCatching {
                        CallRecordingAnalyzer.analyzeAudioFile(
                            file = file,
                            mimeType = call.recordingMimeType,
                            contextHint = hint
                        )
                    }.fold(
                        onSuccess = { CallAnalysisUiState.Success(it) },
                        onFailure = { CallAnalysisUiState.Error(CallRecordingAnalyzer.toUserFriendlyErrorMessage(it)) }
                    )
                },
                onFailure = { err ->
                    aiStates[key] = CallAnalysisUiState.Error(
                        err.message ?: "Could not load audio recording for AI analysis."
                    )
                }
            )
        }
    }

    val filteredProfiles = remember(profiles, selectedRoleFilter) {
        when (selectedRoleFilter) {
            RoleFilter.ALL -> profiles
            RoleFilter.STAFF -> profiles.filter { it.ownerRole.equals("STAFF", ignoreCase = true) }
            RoleFilter.MANAGER -> profiles.filter { it.ownerRole.equals("MANAGER", ignoreCase = true) }
            RoleFilter.BOSS -> profiles.filter { it.ownerRole.equals("BOSS", ignoreCase = true) }
            RoleFilter.ADMIN -> profiles.filter {
                it.ownerRole.equals("ADMIN", ignoreCase = true) ||
                    it.ownerRole.equals("SUPER_ADMIN", ignoreCase = true)
            }
        }
    }

    val totalCallsAll = remember(profiles) { profiles.sumOf { it.totalRawCalls } }
    val totalSavedAll = remember(profiles) { profiles.sumOf { it.savedCallsCount } }
    val totalAudioAll = remember(profiles) { profiles.sumOf { it.recordingsCount } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("team_daily_logs_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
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
                    if (selectedProfile != null) {
                        IconButton(
                            onClick = {
                                stopPlayback()
                                selectedProfileUid = null
                                detailFilter = DetailCallFilter.ALL
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("team_daily_logs_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to team profiles"
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = brandAccentText()
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedProfile?.ownerName?.ifBlank { "Team Member" }
                                ?: if (isSuperAdmin) "Team Daily Logs" else "Assigned Call Logs",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (selectedProfile != null) {
                                "${prettyRole(selectedProfile.ownerRole)} • $today • Synced ${selectedProfile.lastSyncedAt.ifBlank { "Today" }}"
                            } else if (isSuperAdmin) {
                                "Super Admin • Today only ($today) • Auto-clears daily"
                            } else {
                                "Assigned by Super Admin • Today only ($today)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("team_daily_logs_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close Team Daily Logs"
                    )
                }
            }

            if (selectedProfile == null) {
                // Summary Strip + Refresh
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        InfoChip(text = "${profiles.size} Profiles", tint = brandAccentText())
                        InfoChip(text = "$totalCallsAll Calls", tint = StatusBlue)
                        InfoChip(text = "$totalSavedAll Saved", tint = StatusGreen)
                        InfoChip(text = "$totalAudioAll Audio", tint = GoldAccent)
                    }
                    Button(
                        onClick = onRefresh,
                        enabled = !isRefreshing,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("team_daily_logs_refresh_button")
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                color = GoldBright,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh team daily logs",
                                tint = GoldBright,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusRed
                    )
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RoleFilter.entries) { rf ->
                        FilterChip(
                            selected = selectedRoleFilter == rf,
                            onClick = { selectedRoleFilter = rf },
                            label = { Text(rf.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaroonPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }

                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                ) {
                    if (filteredProfiles.isEmpty()) {
                        item(key = "empty_profiles") {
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
                                        imageVector = Icons.Rounded.Groups,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Text(
                                        text = if (isSuperAdmin) {
                                            "No team profiles synced today yet"
                                        } else {
                                            "No assigned call logs synced today yet"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (isSuperAdmin) {
                                            "As Staff, Manager, Boss, and Admin open the app with internet, each person appears here as a profile with their raw call log, saved count, and today's recordings."
                                        } else {
                                            "Once the assigned Boss / Admin phone syncs today's calls with internet, their profile, raw call log, and today's recordings appear here automatically."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(
                            items = filteredProfiles,
                            key = { it.ownerUid }
                        ) { profile ->
                            ProfileSummaryCard(
                                profile = profile,
                                onClick = {
                                    stopPlayback()
                                    selectedProfileUid = profile.ownerUid
                                    detailFilter = DetailCallFilter.ALL
                                }
                            )
                        }
                    }
                }
            } else {
                // Selected profile raw call log detail view
                val filteredCalls = remember(selectedProfile, detailFilter) {
                    when (detailFilter) {
                        DetailCallFilter.ALL -> selectedProfile.calls
                        DetailCallFilter.SAVED -> selectedProfile.calls.filter { it.isSaved }
                        DetailCallFilter.NOT_SAVED -> selectedProfile.calls.filter { !it.isSaved }
                        DetailCallFilter.WITH_AUDIO -> selectedProfile.calls.filter { it.recordingStoragePath.isNotBlank() }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    InfoChip(text = "${selectedProfile.totalRawCalls} Raw", tint = StatusBlue)
                    InfoChip(text = "${selectedProfile.savedCallsCount} Saved", tint = StatusGreen)
                    InfoChip(text = "${selectedProfile.notSavedCallsCount} Not Saved", tint = StatusAmber)
                    InfoChip(text = "${selectedProfile.recordingsCount} Audio", tint = GoldAccent)
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DetailCallFilter.entries) { df ->
                        FilterChip(
                            selected = detailFilter == df,
                            onClick = { detailFilter = df },
                            label = { Text(df.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaroonPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }

                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                ) {
                    if (filteredCalls.isEmpty()) {
                        item(key = "empty_profile_calls") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No calls match this filter for ${selectedProfile.ownerName} today.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        items(
                            items = filteredCalls,
                            key = { "${selectedProfile.ownerUid}_${it.id}_${it.timestampMillis}" }
                        ) { call ->
                            val callKey = "${selectedProfile.ownerUid}_${call.id}_${call.timestampMillis}"
                            val isCurrent = playingKey == callKey
                            val isLoading = loadingIds[callKey] == true
                            val fileError = errorMessages[callKey]
                            val aiState = aiStates[callKey] ?: CallAnalysisUiState.Idle
                            ProfileRawCallCard(
                                call = call,
                                callKey = callKey,
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && isPlaying,
                                isLoadingFile = isLoading,
                                positionMs = positionMs,
                                totalDurationMs = totalDurationMs,
                                playbackSpeed = playbackSpeed,
                                fileError = fileError,
                                aiState = aiState,
                                onTogglePlay = {
                                    if (isLoading) return@ProfileRawCallCard
                                    val cached = cachedFiles[callKey]
                                    if (cached != null && cached.exists()) {
                                        playOrPause(callKey, cached)
                                    } else {
                                        loadingIds[callKey] = true
                                        errorMessages.remove(callKey)
                                        scope.launch {
                                            val res = onLoadCallAudioFile(selectedProfile, call)
                                            loadingIds[callKey] = false
                                            res.onSuccess { file ->
                                                cachedFiles[callKey] = file
                                                playOrPause(callKey, file)
                                            }.onFailure { err ->
                                                errorMessages[callKey] =
                                                    err.message ?: "Unable to load recording."
                                            }
                                        }
                                    }
                                },
                                onSelectSpeed = { spd ->
                                    playbackSpeed = spd
                                    mediaPlayer?.let { applySpeed(it, spd) }
                                },
                                onAnalyze = { analyzeCall(selectedProfile, call, callKey) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileSummaryCard(
    profile: TeamMemberDailyLog,
    onClick: () -> Unit
) {
    val roleColor = roleBadgeColor(profile.ownerRole)
    val initials = profile.ownerName
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifBlank { "TM" }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("team_profile_card_${profile.ownerUid}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = roleColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, roleColor.copy(alpha = 0.5f)),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = roleColor
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = profile.ownerName.ifBlank { "Team Member" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        InfoChip(text = prettyRole(profile.ownerRole), tint = roleColor)
                    }
                    Text(
                        text = listOfNotNull(
                            profile.ownerEmail.takeIf { it.isNotBlank() },
                            profile.lastSyncedAt.takeIf { it.isNotBlank() }?.let { "Synced $it" }
                        ).joinToString(" • ").ifBlank { "Synced today" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Open ${profile.ownerName} call log",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                InfoChip(text = "${profile.totalRawCalls} Calls", tint = StatusBlue)
                InfoChip(text = "${profile.savedCallsCount} Saved", tint = StatusGreen)
                InfoChip(text = "${profile.notSavedCallsCount} Not Saved", tint = StatusAmber)
                InfoChip(text = "${profile.recordingsCount} Audio", tint = brandAccentText())
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileRawCallCard(
    call: TeamDailyCallEntry,
    callKey: String,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isLoadingFile: Boolean,
    positionMs: Int,
    totalDurationMs: Int,
    playbackSpeed: Float,
    fileError: String?,
    aiState: CallAnalysisUiState,
    onTogglePlay: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onAnalyze: () -> Unit
) {
    val hasAudio = call.recordingStoragePath.isNotBlank()
    val (dirIcon, dirColor) = when {
        call.direction.equals("Incoming", ignoreCase = true) ->
            Icons.AutoMirrored.Rounded.CallReceived to StatusGreen
        call.direction.equals("Outgoing", ignoreCase = true) ->
            Icons.AutoMirrored.Rounded.CallMade to StatusBlue
        else -> Icons.AutoMirrored.Rounded.CallMissed to StatusRed
    }
    val sizeMb = if (call.recordingSizeBytes > 0L) {
        String.format(Locale.US, "%.2f MB", call.recordingSizeBytes / (1024.0 * 1024.0))
    } else ""

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (call.isSaved) StatusGreen.copy(alpha = 0.45f) else GoldAccent.copy(alpha = 0.4f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("team_profile_call_card_$callKey")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = dirColor.copy(alpha = 0.14f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = dirIcon,
                            contentDescription = call.direction,
                            tint = dirColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = call.name.ifBlank { call.phone.ifBlank { "Unknown Caller" } },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (call.phone.isNotBlank()) {
                        Text(
                            text = call.phone,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (call.time.isNotBlank()) {
                    Text(
                        text = call.time,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                InfoChip(
                    text = if (call.isSaved) "Saved" else "Not Saved",
                    tint = if (call.isSaved) StatusGreen else StatusAmber
                )
                if (call.durationText.isNotBlank()) {
                    InfoChip(text = call.durationText, tint = dirColor)
                }
                if (call.simCompanyHint.isNotBlank()) {
                    InfoChip(text = call.simCompanyHint, tint = StatusBlue)
                }
                if (call.callSource.isNotBlank()) {
                    InfoChip(text = call.callSource, tint = brandAccentText())
                }
            }

            if (hasAudio) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = onTogglePlay,
                        shape = CircleShape,
                        color = MaroonPrimary,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("team_profile_play_button_$callKey")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isLoadingFile) {
                                CircularProgressIndicator(
                                    color = GoldBright,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause recording" else "Play recording",
                                    tint = GoldBright
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = onAnalyze,
                        enabled = aiState !is CallAnalysisUiState.Analyzing,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("team_profile_ai_button_$callKey")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = GoldAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = buildString {
                                append(if (aiState is CallAnalysisUiState.Success) "Re-analyze" else "AI Analyze")
                                if (sizeMb.isNotBlank()) append(" ($sizeMb)")
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
                                    onClick = { onSelectSpeed(spd) },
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

                AiCallAnalysisCard(
                    state = aiState,
                    onRetry = onAnalyze
                )
            }
        }
    }
}

private fun prettyRole(role: String): String = when (role.uppercase(Locale.ROOT)) {
    "SUPER_ADMIN" -> "Super Admin"
    "ADMIN" -> "Admin"
    "BOSS" -> "Boss"
    "MANAGER" -> "Manager"
    else -> "Staff"
}

private fun roleBadgeColor(role: String): Color = when (role.uppercase(Locale.ROOT)) {
    "SUPER_ADMIN" -> MaroonPrimary
    "ADMIN" -> StatusRed
    "BOSS" -> GoldAccent
    "MANAGER" -> StatusBlue
    else -> StatusGreen
}
