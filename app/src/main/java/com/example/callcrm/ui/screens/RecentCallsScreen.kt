package com.example.callcrm.ui.screens

import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneLocked
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.callcrm.ai.CallAnalysisUiState
import com.example.callcrm.ai.CallRecordingAnalyzer
import com.example.callcrm.call.CallerIdNotificationListener
import com.example.callcrm.data.CallRecordingScanner
import com.example.callcrm.data.DeviceCallLogReader
import com.example.callcrm.model.BossCallLogPayload
import com.example.callcrm.model.CallRecordingFile
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.model.TeamDailyCallEntry
import com.example.callcrm.model.TeamMemberDailyLog
import com.example.callcrm.model.TodayTempRecording
import com.example.callcrm.ui.components.AiCallAnalysisCard
import com.example.callcrm.ui.components.EmptyState
import com.example.callcrm.ui.components.InfoChip
import com.example.callcrm.ui.components.SearchBarField
import com.example.callcrm.ui.components.TeamDailyLogsSheet
import com.example.callcrm.ui.components.TodayTeamAudioSheet
import com.example.callcrm.ui.components.brandAccentText
import com.example.callcrm.ui.components.dialPhoneNumber
import com.example.callcrm.ui.components.statusErrorText
import com.example.callcrm.ui.components.statusSuccessText
import com.example.callcrm.ui.components.statusWarningText
import com.example.callcrm.ui.motion.pressScale
import com.example.callcrm.ui.motion.staggeredEntrance
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.GoldBorderBottomDark
import com.example.callcrm.ui.theme.GoldBorderBottomLight
import com.example.callcrm.ui.theme.GoldBorderTopDark
import com.example.callcrm.ui.theme.GoldBorderTopLight
import com.example.callcrm.ui.theme.GoldBright
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.LocalIsDarkTheme
import com.example.callcrm.ui.theme.MaroonDark
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.MaroonShadowTint
import com.example.callcrm.ui.theme.StatusAmber
import com.example.callcrm.ui.theme.StatusBlue
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.util.FormatUtils
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class CallLogFilter(val label: String) {
    ALL("All"),
    NOT_SAVED("Not Saved"),
    SAVED("Saved"),
    REGULAR_CUSTOMERS("Regular Customer"),
    NEW_CUSTOMERS("New Customer"),
    REGULAR_CALLERS("Regular Caller"),
    NEW_CALLERS("New Caller")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentCallsScreen(
    calls: List<DeviceCallLogEntry>,
    showAllCallLogs: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onOpenCallForm: (DeviceCallLogEntry) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleShowTodayOnly: () -> Unit,
    onRequestPermissions: () -> Unit,
    isAdmin: Boolean = false,
    isSuperAdmin: Boolean = false,
    canViewTeamDailyLogs: Boolean = isSuperAdmin,
    isBoss: Boolean = false,
    bossCalls: List<DeviceCallLogEntry> = emptyList(),
    bossCallMeta: BossCallLogPayload = BossCallLogPayload(),
    onLoadRemoteRecording: (suspend (DeviceCallLogEntry) -> Result<File>)? = null,
    todayTeamRecordings: List<TodayTempRecording> = emptyList(),
    onRefreshTodayTeamAudio: ((Result<Int>) -> Unit) -> Unit = {},
    onLoadTodayTeamAudioFile: (suspend (TodayTempRecording) -> Result<File>)? = null,
    teamDailyLogs: List<TeamMemberDailyLog> = emptyList(),
    onRefreshTeamDailyLogs: ((Result<Int>) -> Unit) -> Unit = {},
    onLoadTeamCallAudioFile: (suspend (TeamMemberDailyLog, TeamDailyCallEntry) -> Result<File>)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hasPermission = remember(calls) { DeviceCallLogReader.hasCallLogPermission(context) }
    val canAccessTodayTeamAudio = canViewTeamDailyLogs
    val showBossCallsTab = isSuperAdmin || bossCalls.isNotEmpty()
    var showTodayTeamAudioSheet by remember { mutableStateOf(false) }
    var refreshingTeamAudio by remember { mutableStateOf(false) }
    var teamAudioBannerError by remember { mutableStateOf<String?>(null) }
    var showTeamDailyLogsSheet by remember { mutableStateOf(false) }
    var refreshingTeamDailyLogs by remember { mutableStateOf(false) }
    var teamDailyLogsError by remember { mutableStateOf<String?>(null) }
    var viewingBossCalls by remember(showBossCallsTab) { mutableStateOf(false) }
    val activeCalls = if (showBossCallsTab && viewingBossCalls) bossCalls else calls

    var isTruecallerInstalled by remember {
        mutableStateOf(CallerIdNotificationListener.isTruecallerInstalled(context))
    }
    var hasNotifAccess by remember {
        mutableStateOf(CallerIdNotificationListener.isNotificationAccessEnabled(context))
    }
    var dismissTruecallerBanner by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isTruecallerInstalled = CallerIdNotificationListener.isTruecallerInstalled(context)
                hasNotifAccess = CallerIdNotificationListener.isNotificationAccessEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(CallLogFilter.ALL) }
    var selectedCustomerEntry by remember { mutableStateOf<DeviceCallLogEntry?>(null) }

    val filtered = remember(activeCalls, search, filter) {
        val base = when (filter) {
            CallLogFilter.ALL -> activeCalls
            CallLogFilter.NOT_SAVED -> activeCalls.filter { !it.isSavedOnCallDate }
            CallLogFilter.SAVED -> activeCalls.filter { it.isSavedOnCallDate }
            CallLogFilter.REGULAR_CUSTOMERS -> activeCalls.filter { it.isRegularCustomer }
            CallLogFilter.NEW_CUSTOMERS -> activeCalls.filter { it.isNewCustomer }
            CallLogFilter.REGULAR_CALLERS -> activeCalls.filter { it.isRegularCaller }
            CallLogFilter.NEW_CALLERS -> activeCalls.filter { !it.isRegularCustomer && !it.isNewCustomer && !it.isRegularCaller }
        }
        if (search.isBlank()) base else {
            val q = search.trim()
            base.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.phone.contains(q, ignoreCase = true) ||
                    it.direction.contains(q, ignoreCase = true) ||
                    it.simCompanyHint.contains(q, ignoreCase = true) ||
                    it.callSource.contains(q, ignoreCase = true)
            }
        }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            showBossCallsTab && viewingBossCalls -> "Boss Call Log"
                            showAllCallLogs -> "All Call Log"
                            else -> "Today's Call Log"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when {
                            showBossCallsTab && viewingBossCalls ->
                                if (bossCallMeta.lastSyncedAt.isNotBlank()) {
                                    "${bossCallMeta.ownerName.ifBlank { "Boss" }} • Synced ${bossCallMeta.lastSyncedAt} • Tap + to save to Web"
                                } else {
                                    "Waiting for Boss phone to sync calls"
                                }
                            showAllCallLogs ->
                                "Showing all call history • Tap Settings to filter or hide members"
                            else ->
                                "Showing today's calls only • Open Settings for All Call Log"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("call_log_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Call Log Settings",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (showBossCallsTab) {
                Spacer(Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !viewingBossCalls,
                        onClick = { viewingBossCalls = false },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("calls_tab_my")
                    ) {
                        Text("My Calls (${calls.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    SegmentedButton(
                        selected = viewingBossCalls,
                        onClick = { viewingBossCalls = true },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("calls_tab_boss")
                    ) {
                        Text("Boss Calls (${bossCalls.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            if (canAccessTodayTeamAudio) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    onClick = {
                        teamAudioBannerError = null
                        showTodayTeamAudioSheet = true
                        refreshingTeamAudio = true
                        onRefreshTodayTeamAudio { res ->
                            refreshingTeamAudio = false
                            res.onFailure { err ->
                                teamAudioBannerError = err.message ?: "Unable to refresh today's team audio."
                            }
                        }
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = MaroonDark,
                    border = BorderStroke(0.9.dp, GoldAccent.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_today_team_audio_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(MaroonDark, Color(0xFF6B0B36), MaroonPrimary)
                                )
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = GoldBright.copy(alpha = 0.16f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = GoldBright,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Today's Team Audio (${todayTeamRecordings.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = teamAudioBannerError ?: "Today only • Not saved to CRM DB • Play & AI Analyze",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (teamAudioBannerError != null) GoldBright else Color.White.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = GoldBright
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaroonPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "AI",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaroonPrimary
                                )
                            }
                        }
                    }
                }
            }

            if (canViewTeamDailyLogs) {
                val totalTeamCalls = remember(teamDailyLogs) { teamDailyLogs.sumOf { it.totalRawCalls } }
                val totalTeamSaved = remember(teamDailyLogs) { teamDailyLogs.sumOf { it.savedCallsCount } }
                Spacer(Modifier.height(8.dp))
                Surface(
                    onClick = {
                        teamDailyLogsError = null
                        showTeamDailyLogsSheet = true
                        refreshingTeamDailyLogs = true
                        onRefreshTeamDailyLogs { res ->
                            refreshingTeamDailyLogs = false
                            res.onFailure { err ->
                                teamDailyLogsError = err.message ?: "Unable to refresh team daily logs."
                            }
                        }
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.9.dp, GoldAccent.copy(alpha = 0.40f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_team_daily_logs_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = brandAccentText().copy(alpha = 0.14f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Groups,
                                    contentDescription = null,
                                    tint = brandAccentText(),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isSuperAdmin) {
                                    "Team Daily Logs (${teamDailyLogs.size} Profiles)"
                                } else {
                                    "Assigned Call Logs (${teamDailyLogs.size} Profiles)"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = teamDailyLogsError
                                    ?: "$totalTeamCalls calls • $totalTeamSaved saved • Tap to open profiles & audio",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (teamDailyLogsError != null) statusErrorText() else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        InfoChip(
                            text = if (isSuperAdmin) "Super Admin" else "Assigned",
                            tint = brandAccentText()
                        )
                    }
                }
            }

            if (!(showBossCallsTab && viewingBossCalls) && showAllCallLogs) {
                Spacer(Modifier.height(4.dp))
                Surface(
                    onClick = onToggleShowTodayOnly,
                    shape = RoundedCornerShape(10.dp),
                    color = StatusBlue.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "Viewing All Call Log • Tap to switch back to Today only",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusBlue,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (isTruecallerInstalled && !hasNotifAccess && !dismissTruecallerBanner) {
                Spacer(Modifier.height(8.dp))
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = StatusBlue.copy(alpha = 0.10f)),
                    border = BorderStroke(1.dp, StatusBlue.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = StatusBlue
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Enable Truecaller Name Auto-Suggest",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = StatusBlue
                            )
                            Text(
                                text = "Turn on Notification Access for CallCRM so Truecaller caller names auto-fill here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { CallerIdNotificationListener.openNotificationAccessSettings(context) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("enable_truecaller_access_button")
                        ) {
                            Text("Enable")
                        }
                        IconButton(
                            onClick = { dismissTruecallerBanner = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            if (!hasPermission && !(showBossCallsTab && viewingBossCalls)) {
                Spacer(Modifier.height(16.dp))
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneLocked,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Call Log permission needed",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Allow Call Log, Phone State, Contacts, and Audio access to detect SIM 1/2, exclude members, and play call recordings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Button(onClick = onRequestPermissions) {
                            Text("Grant Permissions")
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(10.dp))
                SearchBarField(
                    query = search,
                    onQueryChange = { search = it },
                    placeholder = "Search caller name, phone, SIM..."
                )

                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CallLogFilter.entries) { item ->
                        FilterChip(
                            selected = filter == item,
                            onClick = { filter = item },
                            label = { Text(item.label, fontWeight = if (filter == item) FontWeight.SemiBold else FontWeight.Normal) },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaroonPrimary,
                                selectedLabelColor = Color.White,
                                selectedLeadingIconColor = GoldBright
                            )
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyState(
                            title = if (showBossCallsTab && viewingBossCalls) "No Boss calls yet" else "No matching calls",
                            subtitle = when {
                                showBossCallsTab && viewingBossCalls && bossCalls.isEmpty() ->
                                    "Once Boss signs in on their phone with internet, their calls will appear here automatically."
                                showBossCallsTab && viewingBossCalls ->
                                    "No matching Boss calls for this filter."
                                showAllCallLogs ->
                                    "No matching calls found on this device."
                                else ->
                                    "No calls recorded for today yet. Tap Settings above to view All Call Log."
                            },
                            icon = Icons.Rounded.Call
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(
                            items = filtered,
                            key = { _, it -> "${it.id}_${it.timestampMillis}" }
                        ) { index, entry ->
                            RecentCallCard(
                                entry = entry,
                                onCardClick = { selectedCustomerEntry = entry },
                                onPlusClick = { onOpenCallForm(entry) },
                                modifier = Modifier
                                    .animateItem()
                                    .staggeredEntrance(index)
                            )
                        }
                    }
                }
            }
        }
    }

    val detailEntry = selectedCustomerEntry
    if (detailEntry != null) {
        androidx.compose.runtime.key("${detailEntry.phone}_${detailEntry.id}") {
            CallCustomerDetailSheet(
                entry = detailEntry,
                allRecentCalls = activeCalls,
                allowLocalRecordings = !(showBossCallsTab && viewingBossCalls),
                onLoadRemoteRecording = onLoadRemoteRecording,
                onDismiss = { selectedCustomerEntry = null },
                onOpenCallForm = {
                    selectedCustomerEntry = null
                    onOpenCallForm(detailEntry)
                }
            )
        }
    }

    if (showTodayTeamAudioSheet && canAccessTodayTeamAudio) {
        TodayTeamAudioSheet(
            recordings = todayTeamRecordings,
            isRefreshing = refreshingTeamAudio,
            onRefresh = {
                teamAudioBannerError = null
                refreshingTeamAudio = true
                onRefreshTodayTeamAudio { res ->
                    refreshingTeamAudio = false
                    res.onFailure { err ->
                        teamAudioBannerError = err.message ?: "Unable to refresh today's team audio."
                    }
                }
            },
            onLoadAudioFile = { item ->
                onLoadTodayTeamAudioFile?.invoke(item)
                    ?: Result.failure(IllegalStateException("Audio playback unavailable."))
            },
            onDismiss = { showTodayTeamAudioSheet = false }
        )
    }

    if (showTeamDailyLogsSheet && canViewTeamDailyLogs) {
        TeamDailyLogsSheet(
            profiles = teamDailyLogs,
            isRefreshing = refreshingTeamDailyLogs,
            isSuperAdmin = isSuperAdmin,
            errorMessage = teamDailyLogsError,
            onRefresh = {
                teamDailyLogsError = null
                refreshingTeamDailyLogs = true
                onRefreshTeamDailyLogs { res ->
                    refreshingTeamDailyLogs = false
                    res.onFailure { err ->
                        teamDailyLogsError = err.message ?: "Unable to refresh team daily logs."
                    }
                }
            },
            onLoadCallAudioFile = { profile, call ->
                onLoadTeamCallAudioFile?.invoke(profile, call)
                    ?: Result.failure(IllegalStateException("Audio playback unavailable."))
            },
            onDismiss = { showTeamDailyLogsSheet = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecentCallCard(
    entry: DeviceCallLogEntry,
    onCardClick: () -> Unit,
    onPlusClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val cardShape = RoundedCornerShape(20.dp)
    val borderBrush = if (isDark) {
        Brush.verticalGradient(listOf(GoldBorderTopDark, GoldBorderBottomDark))
    } else {
        Brush.verticalGradient(listOf(GoldBorderTopLight, GoldBorderBottomLight))
    }
    val (dirIcon, dirColor) = when (entry.direction) {
        "Incoming" -> Icons.AutoMirrored.Rounded.CallReceived to StatusGreen
        "Outgoing" -> Icons.AutoMirrored.Rounded.CallMade to StatusBlue
        else -> Icons.AutoMirrored.Rounded.CallMissed to StatusRed
    }

    Surface(
        onClick = onCardClick,
        shape = cardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderBrush),
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isDark) 5.dp else 3.dp,
                shape = cardShape,
                ambientColor = MaroonShadowTint,
                spotColor = MaroonShadowTint
            )
            .pressScale()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = dirColor.copy(alpha = 0.14f),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = dirIcon,
                        contentDescription = entry.direction,
                        tint = dirColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = entry.name.ifBlank { entry.phone.ifBlank { "Unknown" } },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (entry.isRegularCustomer) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Regular customer",
                            tint = GoldAccent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                if (entry.name.isNotBlank() && entry.phone.isNotBlank()) {
                    Text(
                        text = entry.phone,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                        color = brandAccentText(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = buildString {
                        append("Last: ${entry.direction}")
                        if (entry.callCount > 1) append(" (${entry.callCount} calls)")
                        append(" • ${entry.durationText} • ${entry.callDate} ${entry.time}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (entry.callSource == "WhatsApp") {
                        InfoChip(text = "WhatsApp", tint = statusSuccessText())
                    } else if (entry.callSource == "3CX") {
                        InfoChip(text = "3CX", tint = StatusBlue)
                    }
                    if (entry.nameSource == "Truecaller") {
                        InfoChip(text = "Truecaller", tint = StatusBlue)
                    } else if (entry.nameSource == "CRM") {
                        InfoChip(text = "CRM", tint = GoldAccent)
                    }
                    if (entry.simSlot >= 0 && entry.simCompanyHint.isNotBlank()) {
                        InfoChip(
                            text = "SIM ${entry.simSlot + 1} • ${entry.simCompanyHint}",
                            tint = StatusBlue
                        )
                    }
                    when {
                        entry.isPendingSync -> InfoChip(text = "⏳ Pending Sync", tint = statusWarningText())
                        entry.isSavedOnCallDate -> InfoChip(text = "✓ Saved", tint = statusSuccessText())
                        else -> InfoChip(text = "Not Saved", tint = statusWarningText())
                    }
                    when {
                        entry.isRegularCustomer -> InfoChip(text = "★ Regular Customer", tint = GoldAccent)
                        entry.isNewCustomer -> InfoChip(text = "New Customer", tint = statusSuccessText())
                        entry.isRegularCaller -> InfoChip(text = "Regular Caller", tint = StatusBlue)
                        else -> InfoChip(text = "New Caller", tint = statusWarningText())
                    }
                    if (entry.recordingStoragePath.isNotBlank()) {
                        InfoChip(text = "🎙️ Audio", tint = brandAccentText())
                    }
                }
            }

            // Explicit "+" button -> opens Call Form directly
            Surface(
                onClick = onPlusClick,
                shape = CircleShape,
                color = MaroonPrimary,
                border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.55f)),
                modifier = Modifier
                    .size(48.dp)
                    .pressScale()
                    .testTag("call_log_plus_${entry.id}")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Open Call Form for ${entry.name.ifBlank { entry.phone }}",
                        tint = GoldBright,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CallCustomerDetailSheet(
    entry: DeviceCallLogEntry,
    allRecentCalls: List<DeviceCallLogEntry>,
    allowLocalRecordings: Boolean = true,
    onLoadRemoteRecording: (suspend (DeviceCallLogEntry) -> Result<File>)? = null,
    onDismiss: () -> Unit,
    onOpenCallForm: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var remoteLoading by remember(entry) { mutableStateOf(false) }
    var remoteError by remember(entry) { mutableStateOf<String?>(null) }
    var remoteCachedFile by remember(entry) { mutableStateOf<File?>(null) }
    var bossAiState by remember(entry) { mutableStateOf<CallAnalysisUiState>(CallAnalysisUiState.Idle) }

    var hasAudioPermission by remember {
        mutableStateOf(CallRecordingScanner.hasAudioPermission(context))
    }
    var recordings by remember(entry) { mutableStateOf<List<CallRecordingFile>>(emptyList()) }
    var scanningRecordings by remember(entry) { mutableStateOf(false) }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
    }

    LaunchedEffect(entry, hasAudioPermission, allRecentCalls, allowLocalRecordings) {
        if (allowLocalRecordings && hasAudioPermission) {
            scanningRecordings = true
            recordings = withContext(Dispatchers.IO) {
                val dupName = entry.name.trim().isNotBlank() && allRecentCalls.any { other ->
                    !FormatUtils.phonesMatch(other.phone, entry.phone) &&
                        other.name.trim().equals(entry.name.trim(), ignoreCase = true)
                }
                CallRecordingScanner.findRecordingsForCustomer(
                    context = context,
                    phone = entry.phone,
                    customerName = entry.name,
                    calls = entry.calls,
                    allRecentCalls = allRecentCalls,
                    duplicateNameExists = dupName
                )
            }
            scanningRecordings = false
        }
    }

    // Audio playback state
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

    fun togglePlayback(rec: CallRecordingFile) {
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
            mediaPlayer = mp
            playingUri = rec.uriString
            totalDurationMs = mp.duration.coerceAtLeast(1)
            positionMs = 0
            isPlaying = true
        }.onFailure {
            runCatching { mp.release() }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.name.ifBlank { entry.phone.ifBlank { "Customer" } },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (entry.phone.isNotBlank()) {
                        Text(
                            text = entry.phone,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                when {
                    entry.isPendingSync -> InfoChip(text = "⏳ Pending Sync", tint = StatusAmber)
                    entry.isSavedOnCallDate -> InfoChip(text = "✓ Saved", tint = StatusGreen)
                    else -> InfoChip(text = "Not Saved", tint = StatusAmber)
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                when {
                    entry.isRegularCustomer -> InfoChip(text = "★ Regular Customer", tint = GoldAccent)
                    entry.isNewCustomer -> InfoChip(text = "New Customer", tint = StatusGreen)
                    entry.isRegularCaller -> InfoChip(text = "Regular Caller", tint = StatusBlue)
                    else -> InfoChip(text = "New Caller", tint = StatusAmber)
                }
                if (entry.nameSource == "Truecaller") {
                    InfoChip(text = "Truecaller Suggested", tint = StatusBlue)
                } else if (entry.nameSource == "CRM") {
                    InfoChip(text = "CRM Match", tint = GoldAccent)
                }
                if (entry.callSource == "WhatsApp") {
                    InfoChip(text = "WhatsApp Call", tint = StatusGreen)
                } else if (entry.callSource == "3CX") {
                    InfoChip(text = "3CX Call", tint = StatusBlue)
                }
                InfoChip(
                    text = "Last Call: ${entry.direction}",
                    tint = if (entry.direction == "Incoming") StatusGreen else StatusBlue
                )
                InfoChip(
                    text = "Today Total: ${entry.durationText}",
                    tint = MaterialTheme.colorScheme.primary
                )
                if (entry.simSlot >= 0 && entry.simCompanyHint.isNotBlank()) {
                    InfoChip(
                        text = "SIM ${entry.simSlot + 1} -> ${entry.simCompanyHint}",
                        tint = StatusBlue
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { dialPhoneNumber(context, entry.phone) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = null)
                    Text("  Call Back")
                }
                Button(
                    onClick = onOpenCallForm,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.2f)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text("  Open Call Form")
                }
            }

            // Call Recording Playback section (supports BOTH Boss temp cloud recordings & local device recordings)
            val hasRemoteTempAudio = entry.recordingStoragePath.isNotBlank() && onLoadRemoteRecording != null
            if (allowLocalRecordings || hasRemoteTempAudio) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Call Recordings",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (hasRemoteTempAudio) {
                        val remoteKey = "remote:${entry.recordingStoragePath}"
                        val isRemotePlaying = playingUri == remoteKey
                        val sizeMb = if (entry.recordingSizeBytes > 0L) {
                            String.format(java.util.Locale.US, "%.2f MB", entry.recordingSizeBytes / (1024.0 * 1024.0))
                        } else ""
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("boss_temp_recording_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            if (remoteLoading) return@Surface
                                            val existing = remoteCachedFile
                                            if (existing != null && existing.exists()) {
                                                togglePlayback(
                                                    CallRecordingFile(
                                                        uriString = remoteKey,
                                                        filePath = existing.absolutePath,
                                                        displayName = entry.recordingName.ifBlank { "Boss Call Audio" },
                                                        dateAddedMillis = entry.recordingTimestampMillis.takeIf { it > 0L } ?: entry.timestampMillis
                                                    )
                                                )
                                            } else {
                                                remoteLoading = true
                                                remoteError = null
                                                scope.launch {
                                                    val res = onLoadRemoteRecording?.invoke(entry)
                                                        ?: Result.failure(IllegalStateException("Audio playback unavailable."))
                                                    remoteLoading = false
                                                    res.onSuccess { file ->
                                                        remoteCachedFile = file
                                                        togglePlayback(
                                                            CallRecordingFile(
                                                                uriString = remoteKey,
                                                                filePath = file.absolutePath,
                                                                displayName = entry.recordingName.ifBlank { "Boss Call Audio" },
                                                                dateAddedMillis = entry.recordingTimestampMillis.takeIf { it > 0L } ?: entry.timestampMillis
                                                            )
                                                        )
                                                    }.onFailure { err ->
                                                        remoteError = err.message ?: "Unable to load audio recording."
                                                    }
                                                }
                                            }
                                        },
                                        shape = CircleShape,
                                        color = MaroonPrimary,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("boss_temp_recording_play_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (remoteLoading) {
                                                CircularProgressIndicator(
                                                    color = GoldBright,
                                                    strokeWidth = 2.dp,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = if (isRemotePlaying && isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                    contentDescription = if (isRemotePlaying && isPlaying) "Pause Boss recording" else "Play Boss recording",
                                                    tint = GoldBright
                                                )
                                            }
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.recordingName.ifBlank { "Boss Temp Voice Recording" },
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = listOf("Temp Cloud Audio", "Listen before saving", sizeMb)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = brandAccentText()
                                        )
                                    }
                                }
                                if (isRemotePlaying && totalDurationMs > 0) {
                                    LinearProgressIndicator(
                                        progress = { (positionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        text = "${FormatUtils.formatDurationSeconds(positionMs / 1000L)} / ${FormatUtils.formatDurationSeconds(totalDurationMs / 1000L)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = brandAccentText()
                                    )
                                }
                                remoteError?.let { msg ->
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusRed
                                    )
                                }
                                fun runBossAiAnalysis() {
                                    bossAiState = CallAnalysisUiState.Analyzing
                                    scope.launch {
                                        val fileRes = remoteCachedFile?.takeIf { it.exists() }?.let { Result.success(it) }
                                            ?: onLoadRemoteRecording?.invoke(entry)?.onSuccess { remoteCachedFile = it }
                                            ?: Result.failure(IllegalStateException("Audio playback unavailable."))
                                        fileRes.fold(
                                            onSuccess = { file ->
                                                val hint = listOf(
                                                    "Boss Call Recording",
                                                    entry.name.takeIf { it.isNotBlank() }?.let { "Customer: $it" },
                                                    entry.phone.takeIf { it.isNotBlank() }?.let { "Phone: $it" },
                                                    entry.direction.takeIf { it.isNotBlank() }?.let { "Direction: $it" },
                                                    entry.durationText.takeIf { it.isNotBlank() }?.let { "Duration: $it" }
                                                ).filterNotNull().joinToString(", ")
                                                bossAiState = runCatching {
                                                    CallRecordingAnalyzer.analyzeAudioFile(
                                                        file = file,
                                                        mimeType = entry.recordingMimeType,
                                                        contextHint = hint
                                                    )
                                                }.fold(
                                                    onSuccess = { CallAnalysisUiState.Success(it) },
                                                    onFailure = {
                                                        CallAnalysisUiState.Error(
                                                            CallRecordingAnalyzer.toUserFriendlyErrorMessage(it)
                                                        )
                                                    }
                                                )
                                            },
                                            onFailure = { err ->
                                                bossAiState = CallAnalysisUiState.Error(
                                                    err.message ?: "Unable to load audio for AI analysis."
                                                )
                                            }
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { runBossAiAnalysis() },
                                    enabled = bossAiState !is CallAnalysisUiState.Analyzing,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("boss_recording_ai_analyze_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = GoldAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (bossAiState is CallAnalysisUiState.Success) {
                                            "Re-analyze with AI"
                                        } else {
                                            "AI Analyze Call"
                                        }
                                    )
                                }
                                AiCallAnalysisCard(
                                    state = bossAiState,
                                    onRetry = { runBossAiAnalysis() }
                                )
                                Button(
                                    onClick = onOpenCallForm,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("boss_recording_save_to_crm_button")
                                ) {
                                    Text("Open Call Form to Save")
                                }
                            }
                        }
                    }

                    if (!allowLocalRecordings) {
                        // Remote Boss call view: no local device scan
                    } else if (!hasAudioPermission) {
                        Text(
                            text = "Allow audio storage access to scan local call recording folders and play recordings right here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { audioPermLauncher.launch(CallRecordingScanner.requiredAudioPermission()) },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Allow Recording Access")
                        }
                    } else if (scanningRecordings) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text("Scanning local call recordings...", style = MaterialTheme.typography.bodySmall)
                    } else if (recordings.isEmpty()) {
                        Text(
                            text = "No matching local call recording found for ${entry.phone} on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        recordings.forEach { rec ->
                            val isCurrent = playingUri == rec.uriString
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            onClick = { togglePlayback(rec) },
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (isCurrent && isPlaying) {
                                                        Icons.Rounded.Pause
                                                    } else {
                                                        Icons.Rounded.PlayArrow
                                                    },
                                                    contentDescription = if (isCurrent && isPlaying) "Pause" else "Play",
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
                                                    text = rec.displayName,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = FormatUtils.formatDateFromMillis(rec.dateAddedMillis) + " " +
                                                    FormatUtils.formatTimeFromMillis(rec.dateAddedMillis),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    if (isCurrent) {
                                        val progress = if (totalDurationMs > 0) {
                                            (positionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
                                        } else 0f
                                        LinearProgressIndicator(
                                            progress = { progress },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Text(
                                            text = "${FormatUtils.formatDurationSeconds(positionMs / 1000L)} / ${FormatUtils.formatDurationSeconds(totalDurationMs / 1000L)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }

            // Recent call attempts for this customer
            if (entry.calls.isNotEmpty()) {
                Text(
                    text = "Call History (${entry.calls.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                entry.calls.take(10).forEachIndexed { idx, attempt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = when (attempt.direction) {
                                    "Incoming" -> Icons.AutoMirrored.Rounded.CallReceived
                                    "Outgoing" -> Icons.AutoMirrored.Rounded.CallMade
                                    else -> Icons.AutoMirrored.Rounded.CallMissed
                                },
                                contentDescription = null,
                                tint = when (attempt.direction) {
                                    "Incoming" -> StatusGreen
                                    "Outgoing" -> StatusBlue
                                    else -> StatusRed
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${attempt.direction}${if (idx == 0) " (Last)" else ""} • ${attempt.callDate} ${attempt.time}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (attempt.simSlot >= 0 && attempt.simCompanyHint.isNotBlank()) {
                                Icon(
                                    imageVector = Icons.Rounded.SimCard,
                                    contentDescription = null,
                                    tint = StatusBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = attempt.durationText,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
