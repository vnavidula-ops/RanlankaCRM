package com.example.callcrm.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.callcrm.call.CallerIdNotificationListener
import com.example.callcrm.data.DeviceCallLogReader
import com.example.callcrm.model.AppSettingsState
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmUserAccount
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.model.CrmWebSettings
import com.example.callcrm.model.LeadSourceItem
import com.example.callcrm.model.ReminderSlot
import com.example.callcrm.reminders.ReminderScheduler
import com.example.callcrm.ui.components.AdminCompanyAndRoleConfigCard
import com.example.callcrm.ui.components.AdminPasswordManagementCard
import com.example.callcrm.ui.components.AdminTeamAccountsCard
import com.example.callcrm.ui.components.CallRecordingsSafCard
import com.example.callcrm.ui.components.DailyReminderSlotsCard
import com.example.callcrm.ui.components.DropdownSelector
import com.example.callcrm.ui.components.GoldBorderCard
import com.example.callcrm.ui.components.LeadSourcesEditorCard
import com.example.callcrm.ui.components.OverlayAndAutostartCard
import com.example.callcrm.ui.components.RoleSwitcherAndAdminLoginDialog
import com.example.callcrm.ui.components.TargetsAndMergeCard
import com.example.callcrm.util.DuplicateGroup
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.GoldBright
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonDark
import com.example.callcrm.ui.theme.MaroonHeaderEnd
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.StatusAmber
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.ui.theme.ThemeMode
import com.example.callcrm.update.AppUpdateState
import com.example.callcrm.update.GitHubReleaseInfo
import com.example.callcrm.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettingsState,
    updateState: AppUpdateState = AppUpdateState.Idle,
    authSession: AuthSessionState = AuthSessionState(),
    accessControl: CrmAccessControlConfig = CrmAccessControlConfig(),
    onSelectNonAdminRole: (CrmUserRole) -> Unit = {},
    onSignInAdmin: (email: String, password: String, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _, cb ->
        cb(Result.failure(IllegalStateException("Unavailable")))
    },
    onSignInAccount: (email: String, password: String, onResult: (Result<CrmUserRole>) -> Unit) -> Unit = { _, _, cb ->
        cb(Result.failure(IllegalStateException("Unavailable")))
    },
    onSignOutAccount: () -> Unit = {},
    onCreateTeamAccount: (
        displayName: String,
        email: String,
        password: String,
        role: CrmUserRole,
        assignedCompanies: List<String>,
        onResult: (Result<CrmUserAccount>) -> Unit
    ) -> Unit = { _, _, _, _, _, cb -> cb(Result.failure(IllegalStateException("Unavailable"))) },
    onUpdateTeamAccount: (CrmUserAccount, (Result<Unit>) -> Unit) -> Unit = { _, cb ->
        cb(Result.failure(IllegalStateException("Unavailable")))
    },
    onDeleteTeamAccount: (String, (Result<Unit>) -> Unit) -> Unit = { _, cb ->
        cb(Result.failure(IllegalStateException("Unavailable")))
    },
    onSendPasswordReset: (String, (Result<Unit>) -> Unit) -> Unit = { _, cb ->
        cb(Result.failure(IllegalStateException("Unavailable")))
    },
    onChangeAdminPassword: (email: String, currentPw: String, newPw: String, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _, _, cb ->
        cb(Result.failure(IllegalStateException("Unavailable")))
    },
    onSaveAccessControlConfig: (CrmAccessControlConfig, (Result<Unit>) -> Unit) -> Unit = { _, cb ->
        cb(Result.success(Unit))
    },
    demoRecordsCount: Int = 0,
    realRecordsCount: Int = 0,
    onEnableDemoData: ((Result<Int>) -> Unit) -> Unit = { cb -> cb(Result.success(0)) },
    onRemoveDemoData: ((Result<Int>) -> Unit) -> Unit = { cb -> cb(Result.success(0)) },
    onBack: () -> Unit,
    onViewAllCallLogs: () -> Unit,
    onToggleShowAllCallLogs: (Boolean) -> Unit,
    onUpdateSimSettings: (slot: Int, enabled: Boolean?, company: String?) -> Unit = { _, _, _ -> },
    onToggleShareBossCallLogs: (Boolean) -> Unit = {},
    bossSyncedCallsCount: Int = 0,
    bossLastSyncedAt: String = "",
    onAddMemberNumber: (name: String, phone: String) -> Unit,
    onRemoveMemberNumber: (phone: String) -> Unit,
    onSaveConnection: (String, String) -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    onToggleReminders: (Boolean) -> Unit,
    onSetMorningTime: (Int, Int) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onToggleCallMonitor: (Boolean) -> Unit,
    onOpenPermissionsSetup: () -> Unit,
    onToggleAutoCheckUpdates: (Boolean) -> Unit = {},
    onSaveGithubRepo: (String) -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onDownloadUpdate: (GitHubReleaseInfo) -> Unit = {},
    onInstallReadyApk: (GitHubReleaseInfo, String) -> Unit = { _, _ -> },
    onOpenSignatureMismatchGuide: () -> Unit = {},
    allRecords: List<CrmRecord> = emptyList(),
    onUpdateReminderSlots: (List<ReminderSlot>) -> Unit = {},
    onToggleReminderIncludeOverdue: (Boolean) -> Unit = {},
    onToggleReminderSkipSundays: (Boolean) -> Unit = {},
    onToggleOverlayPopup: (Boolean) -> Unit = {},
    onSetRecordingsFolderUri: (String) -> Unit = {},
    onAcceptRecordingNotice: () -> Unit = {},
    onSaveLeadSources: (List<LeadSourceItem>) -> Unit = {},
    onSaveTargets: (Double, Double) -> Unit = { _, _ -> },
    onMergeDuplicates: (List<DuplicateGroup>) -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isAdmin = authSession.isAdmin
    val activeRole = authSession.effectiveRole
    var showRoleDialog by remember { mutableStateOf(false) }
    var projectId by remember(settings.projectId) { mutableStateOf(settings.projectId) }
    var apiKey by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var githubRepo by remember(settings.githubRepo) { mutableStateOf(settings.githubRepo) }
    var showTimePicker by remember { mutableStateOf(false) }

    var memberName by remember { mutableStateOf("") }
    var memberPhone by remember { mutableStateOf("") }

    var hasCallerIdNotifAccess by remember {
        mutableStateOf(CallerIdNotificationListener.isNotificationAccessEnabled(context))
    }
    var activeSimLabels by remember {
        mutableStateOf(DeviceCallLogReader.getActiveSimLabels(context))
    }
    val simCompanyOptions = remember(accessControl, authSession) {
        val roleCompanies = accessControl.companiesForSession(authSession)
        val rawList = if (roleCompanies.isNotEmpty()) roleCompanies else CrmWebSettings.DEFAULT_COMPANIES
        FormatUtils.normalizeRanLankaCompanyList(rawList, fallbackToDefaults = true)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCallerIdNotifAccess = CallerIdNotificationListener.isNotificationAccessEnabled(context)
                activeSimLabels = DeviceCallLogReader.getActiveSimLabels(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isIgnoringBattery = remember {
        val pm = context.getSystemService(PowerManager::class.java)
        pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    }
    val canExactAlarms = remember { ReminderScheduler.canScheduleExactAlarms(context) }

    Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(MaroonDark, MaroonPrimary, MaroonHeaderEnd)
                        )
                    )
            ) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = Color.White,
                        navigationIconContentColor = GoldBright
                    ),
                    title = { Text("Settings", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = GoldBright
                            )
                        }
                    }
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.5.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    GoldAccent.copy(alpha = 0.35f),
                                    GoldBright,
                                    GoldAccent.copy(alpha = 0.35f)
                                )
                            )
                        )
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Active Role & Access Card
            SettingsCard(title = "👤 CRM Account & Access") {
                val assignedCompanies = accessControl.companiesForSession(authSession)
                Text(
                    text = "${activeRole.badgeEmoji} ${authSession.effectiveDisplayName} (${activeRole.displayName})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaroonPrimary
                )
                if (authSession.displayEmail.isNotBlank()) {
                    Text(
                        text = "${authSession.displayEmail} • Remembered on this phone",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = if (isAdmin) {
                        "Full Admin privileges unlocked: Companies (${assignedCompanies.size}), Team Accounts, Staff/Boss/Manager visibility, Password Management, and Firebase Connection."
                    } else {
                        "Assigned companies (${assignedCompanies.size}). Admin Settings & Account Management are restricted to Admin only."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (assignedCompanies.isNotEmpty()) {
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        assignedCompanies.forEach { companyName ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = companyName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showRoleDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_switch_role_button")
                    ) {
                        Text(
                            if (accessControl.accounts.isNotEmpty()) "Switch Account"
                            else if (isAdmin) "Switch Role"
                            else "🔐 Role / Admin Sign In",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (authSession.isSignedIn) {
                        OutlinedButton(
                            onClick = onSignOutAccount,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("settings_sign_out_button")
                        ) {
                            Text("Sign Out", color = StatusRed, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (isAdmin) {
                AdminTeamAccountsCard(
                    accessControl = accessControl,
                    onCreateAccount = onCreateTeamAccount,
                    onUpdateAccount = onUpdateTeamAccount,
                    onDeleteAccount = onDeleteTeamAccount,
                    onSendPasswordReset = onSendPasswordReset
                )

                AdminPasswordManagementCard(
                    accessControl = accessControl,
                    onChangePassword = onChangeAdminPassword
                )

                AdminCompanyAndRoleConfigCard(
                    accessControl = accessControl,
                    onSaveConfig = onSaveAccessControlConfig
                )

                AdminDemoDataCard(
                    demoRecordsCount = demoRecordsCount,
                    realRecordsCount = realRecordsCount,
                    onEnableDemoData = onEnableDemoData,
                    onRemoveDemoData = onRemoveDemoData
                )
            }

            // Visible to ALL roles (Staff, Manager, Boss, Admin) — saved locally on this phone only
            SimSetupCard(
                settings = settings,
                simLabels = activeSimLabels,
                companyOptions = simCompanyOptions,
                onUpdateSimSettings = onUpdateSimSettings
            )

            // 1. Call Log Settings: "All Call Log" + "Add Member Number" directly below it
            SettingsCard(title = "📲 Call Log Settings") {
                Button(
                    onClick = onViewAllCallLogs,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_all_call_log_button")
                ) {
                    Icon(Icons.Rounded.History, contentDescription = null)
                    Text("  All Call Log", fontWeight = FontWeight.Bold)
                }

                SettingsToggleRow(
                    title = "Show All Call Logs (Instead of Today Only)",
                    subtitle = "Default shows today's calls only",
                    checked = settings.showAllCallLogs,
                    onCheckedChange = onToggleShowAllCallLogs
                )

                if (activeRole == CrmUserRole.BOSS) {
                    SettingsToggleRow(
                        title = "Share Boss Call Log with Admin",
                        subtitle = if (settings.shareBossCallLogs) {
                            if (bossLastSyncedAt.isNotBlank()) {
                                "Active • $bossSyncedCallsCount calls synced ($bossLastSyncedAt)"
                            } else {
                                "Active • Syncs automatically to Admin"
                            }
                        } else {
                            "Paused • Admin will not receive new call updates"
                        },
                        checked = settings.shareBossCallLogs,
                        onCheckedChange = onToggleShareBossCallLogs
                    )
                } else if (isAdmin) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GoldAccent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (bossLastSyncedAt.isNotBlank()) {
                                "💎 Boss Call Log: $bossSyncedCallsCount calls synced ($bossLastSyncedAt). View & save to Web CRM in Calls → Boss Calls."
                            } else {
                                "💎 Boss Call Log: Waiting for Boss phone to sync. Open Calls → Boss Calls once synced."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = { CallerIdNotificationListener.openNotificationAccessSettings(context) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_truecaller_access_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                    Text(
                        if (hasCallerIdNotifAccess) {
                            "  Truecaller Name Auto-Suggest: Active ✓"
                        } else {
                            "  Enable Truecaller Name Auto-Suggest"
                        }
                    )
                }
                Text(
                    text = "Reads caller names from Truecaller Caller-ID notifications when Notification Access is enabled.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (isAdmin) {
                    HorizontalDivider()

                    Text(
                        text = "Add Member Number",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Internal company / staff numbers added here are hidden from the Call Log.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = memberName,
                        onValueChange = { memberName = FormatUtils.capitalizeWordsStart(it) },
                        label = { Text("Staff / Member Name") },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = memberPhone,
                        onValueChange = { memberPhone = it },
                        label = { Text("Member Phone Number *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            onAddMemberNumber(memberName, memberPhone)
                            memberName = ""
                            memberPhone = ""
                        },
                        enabled = FormatUtils.normalizePhoneKey(memberPhone).isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_member_number_button")
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null)
                        Text("  Add Member Number")
                    }

                    if (settings.memberNumbers.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Hidden Member Numbers (${settings.memberNumbers.size})",
                                style = MaterialTheme.typography.labelLarge
                            )
                            settings.memberNumbers.forEach { member ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = member.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = member.phone,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = { onRemoveMemberNumber(member.phone) }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Remove ${member.name}",
                                                tint = StatusRed
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isAdmin) {
                // Firebase REST Connection (Admin Only)
                SettingsCard(title = "🔗 Web CRM Connection") {
                    OutlinedTextField(
                        value = projectId,
                        onValueChange = { projectId = it },
                        label = { Text("Firebase Project ID") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("Firebase Web API Key") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onSaveConnection(projectId, apiKey) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_connection_button")
                    ) {
                        Text("Save & Test Sync")
                    }
                }
            }

            // Sync & Call Monitor
            SettingsCard(title = "🔄 Sync & Call Capture") {
                SettingsToggleRow(
                    title = "Auto-sync every 15 seconds",
                    subtitle = "Keeps lists live with web CRM while open",
                    checked = settings.autoSyncEnabled,
                    onCheckedChange = onToggleAutoSync
                )
                SettingsToggleRow(
                    title = "Background Call Monitor",
                    subtitle = "Detects call end even when app is closed",
                    checked = settings.callMonitorEnabled,
                    onCheckedChange = onToggleCallMonitor
                )
            }

            // Daily Follow-Up Reminders (3 customizable Asia/Colombo slots: 09:00, 13:00, 14:00)
            DailyReminderSlotsCard(
                settings = settings,
                onToggleReminders = onToggleReminders,
                onUpdateSlots = onUpdateReminderSlots,
                onToggleIncludeOverdue = onToggleReminderIncludeOverdue,
                onToggleSkipSundays = onToggleReminderSkipSundays
            )

            // Incoming Call Floating Overlay & OEM Autostart
            OverlayAndAutostartCard(
                overlayEnabled = settings.overlayPopupEnabled,
                onToggleOverlay = onToggleOverlayPopup
            )

            // Phone's Own Call Recordings Folder (SAF)
            CallRecordingsSafCard(
                folderUri = settings.recordingsFolderUri,
                noticeAccepted = settings.recordingNoticeAccepted,
                onFolderPicked = onSetRecordingsFolderUri,
                onAcceptNotice = onAcceptRecordingNotice
            )

            // Editable "How Did You Find Us?" Lead Source Chips
            LeadSourcesEditorCard(
                leadSources = settings.leadSources,
                onSaveLeadSources = onSaveLeadSources
            )

            // Sales Targets & Duplicate Customer Merge Tool
            TargetsAndMergeCard(
                dailyTargetLkr = settings.dailyTargetLkr,
                monthlyTargetLkr = settings.monthlyTargetLkr,
                allRecords = allRecords,
                onSaveTargets = onSaveTargets,
                onMergeDuplicates = onMergeDuplicates
            )

            // Appearance
            SettingsCard(title = "🎨 Appearance") {
                Text("Theme", style = MaterialTheme.typography.bodyMedium)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = settings.themeMode == mode,
                            onClick = { onSetThemeMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = ThemeMode.entries.size
                            )
                        ) {
                            Text(mode.name.lowercase().replaceFirstChar { it.uppercase() })
                        }
                    }
                }
            }

            // Reliability & Permissions
            SettingsCard(title = "🛡️ Reliability & Permissions") {
                OutlinedButton(
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:${context.packageName}")
                        )
                        val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        runCatching { context.startActivity(intent) }
                            .onFailure { runCatching { context.startActivity(fallback) } }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null)
                    Text(
                        if (isIgnoringBattery) "  Battery: Unrestricted ✓"
                        else "  Set Battery to Unrestricted"
                    )
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:${context.packageName}")
                            )
                            runCatching { context.startActivity(intent) }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.AccessTime, contentDescription = null)
                        Text(
                            if (canExactAlarms) "  Exact Alarms Allowed ✓"
                            else "  Allow Exact Alarms"
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenPermissionsSetup,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null)
                    Text("  Review App Permissions")
                }
            }

            // App Updates via GitHub Releases
            SettingsCard(title = "🚀 App Updates (GitHub)") {
                Text(
                    text = "Installed Version: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                    fontWeight = FontWeight.SemiBold
                )
                SettingsToggleRow(
                    title = "Auto-check updates on app launch",
                    subtitle = "Notifies you automatically when a new GitHub Release APK is ready",
                    checked = settings.autoCheckUpdates,
                    onCheckedChange = onToggleAutoCheckUpdates
                )
                OutlinedTextField(
                    value = githubRepo,
                    onValueChange = { githubRepo = it },
                    label = { Text("GitHub Repo (owner/name)") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (githubRepo.trim() != settings.githubRepo) {
                    OutlinedButton(
                        onClick = { onSaveGithubRepo(githubRepo) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Update Repo")
                    }
                }

                when (updateState) {
                    is AppUpdateState.Checking -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Checking GitHub Releases...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    is AppUpdateState.UpToDate -> {
                        Text(
                            text = "✓ You are on the latest version (v${updateState.currentVersion})",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusGreen,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    is AppUpdateState.UpdateAvailable -> {
                        Button(
                            onClick = { onDownloadUpdate(updateState.release) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_download_update_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Download & Install ${updateState.release.tagName}")
                        }
                    }
                    is AppUpdateState.Downloading -> {
                        val pct = (updateState.progress * 100).toInt().coerceIn(0, 100)
                        LinearProgressIndicator(
                            progress = { updateState.progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Downloading ${updateState.release.tagName}... $pct%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    is AppUpdateState.ReadyToInstall -> {
                        Button(
                            onClick = { onInstallReadyApk(updateState.release, updateState.apkFilePath) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.InstallMobile, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Install ${updateState.release.tagName}")
                        }
                    }
                    is AppUpdateState.NeedsInstallPermission -> {
                        Button(
                            onClick = { onInstallReadyApk(updateState.release, updateState.apkFilePath) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.InstallMobile, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Allow Install & Update")
                        }
                    }
                    is AppUpdateState.SignatureMismatch -> {
                        Text(
                            text = if (!updateState.savedDownloadsName.isNullOrBlank()) {
                                "Different signing key detected. Saved ${updateState.savedDownloadsName} to Downloads — uninstall old app once, then install from Downloads."
                            } else {
                                "Different signing key detected. Uninstall old app once, then install ${updateState.release.tagName}."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusAmber
                        )
                        Button(
                            onClick = onOpenSignatureMismatchGuide,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.InstallMobile, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("View Reinstall Steps")
                        }
                    }
                    is AppUpdateState.Error -> {
                        Text(
                            text = updateState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusRed
                        )
                    }
                    AppUpdateState.Idle -> Unit
                }

                OutlinedButton(
                    onClick = onCheckForUpdates,
                    enabled = updateState !is AppUpdateState.Checking && updateState !is AppUpdateState.Downloading,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("check_for_updates_button")
                ) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Check for Updates")
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showTimePicker) {
        val pickerState = rememberTimePickerState(
            initialHour = settings.morningReminderHour,
            initialMinute = settings.morningReminderMinute,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Morning Reminder Time") },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                Button(
                    onClick = {
                        onSetMorningTime(pickerState.hour, pickerState.minute)
                        showTimePicker = false
                    }
                ) {
                    Text("Save Time")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showRoleDialog) {
        RoleSwitcherAndAdminLoginDialog(
            authSession = authSession,
            accessControl = accessControl,
            onDismiss = { showRoleDialog = false },
            onSelectNonAdminRole = onSelectNonAdminRole,
            onSignInAdmin = onSignInAdmin,
            onSignInAccount = onSignInAccount,
            onSignOut = onSignOutAccount
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    GoldBorderCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(18.dp),
        cornerRadius = 20.dp
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SimSetupCard(
    settings: AppSettingsState,
    simLabels: Map<Int, String>,
    companyOptions: List<String>,
    onUpdateSimSettings: (slot: Int, enabled: Boolean?, company: String?) -> Unit
) {
    SettingsCard(title = "📶 SIM 1 & SIM 2 Setup") {
        Text(
            text = "Saved on this phone only. Turn off a SIM if you don't use it for work so its calls stay hidden.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        SimSlotRow(
            slotNumber = 1,
            carrierLabel = simLabels[0].orEmpty(),
            enabled = settings.sim1Enabled,
            selectedCompanyCode = settings.sim1Company,
            companyOptions = companyOptions,
            onToggleEnabled = { onUpdateSimSettings(1, it, null) },
            onSelectCompany = { onUpdateSimSettings(1, null, it) }
        )

        SimSlotRow(
            slotNumber = 2,
            carrierLabel = simLabels[1].orEmpty(),
            enabled = settings.sim2Enabled,
            selectedCompanyCode = settings.sim2Company,
            companyOptions = companyOptions,
            onToggleEnabled = { onUpdateSimSettings(2, it, null) },
            onSelectCompany = { onUpdateSimSettings(2, null, it) }
        )

        if (!settings.sim1Enabled && !settings.sim2Enabled) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = StatusAmber.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Both SIMs are off — only 3CX / WhatsApp calls will show.",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = StatusAmber,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun SimSlotRow(
    slotNumber: Int,
    carrierLabel: String,
    enabled: Boolean,
    selectedCompanyCode: String,
    companyOptions: List<String>,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectCompany: (String) -> Unit
) {
    val resolvedDisplay = remember(companyOptions, selectedCompanyCode) {
        if (selectedCompanyCode.isBlank()) companyOptions.firstOrNull().orEmpty()
        else FormatUtils.resolveCompanyForSimHint(companyOptions, selectedCompanyCode)
    }
    val heading = if (carrierLabel.isNotBlank()) "SIM $slotNumber • $carrierLabel" else "SIM $slotNumber"

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (enabled) {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
        },
        border = BorderStroke(
            1.dp,
            if (enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SimCard,
                        contentDescription = heading,
                        tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = heading,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (enabled) {
                                "Company: ${FormatUtils.extractCompanyCode(resolvedDisplay)}"
                            } else {
                                "Calls on SIM $slotNumber are hidden from Call Log & popups"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("settings_sim${slotNumber}_switch")
                )
            }

            if (enabled && companyOptions.isNotEmpty()) {
                DropdownSelector(
                    label = "SIM $slotNumber Company",
                    selected = resolvedDisplay,
                    options = companyOptions,
                    onSelect = onSelectCompany,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_sim${slotNumber}_company")
                )
            }
        }
    }
}

@Composable
private fun AdminDemoDataCard(
    demoRecordsCount: Int,
    realRecordsCount: Int,
    onEnableDemoData: ((Result<Int>) -> Unit) -> Unit,
    onRemoveDemoData: ((Result<Int>) -> Unit) -> Unit
) {
    val isActive = demoRecordsCount > 0
    var isWorking by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var showRemoveConfirm by remember { mutableStateOf(false) }

    SettingsCard(title = "🎬 Video Demo Data (Admin)") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = if (isActive) {
                        "Demo Mode: ON ($demoRecordsCount records)"
                    } else {
                        "Demo Mode: OFF"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isActive) StatusGreen else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Real records safe & untouched: $realRecordsCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isWorking) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 2.5.dp
                )
            } else {
                Switch(
                    checked = isActive,
                    onCheckedChange = { wantOn ->
                        errorMsg = null
                        statusMsg = null
                        if (wantOn) {
                            isWorking = true
                            onEnableDemoData { res ->
                                isWorking = false
                                res.onFailure { errorMsg = it.message ?: "Failed to add demo data" }
                            }
                        } else {
                            showRemoveConfirm = true
                        }
                    },
                    modifier = Modifier.testTag("admin_demo_mode_switch")
                )
            }
        }

        Text(
            text = "Adds 18 realistic branch records (Nawala & Mount Lavinia across all 7 companies) to both Android & Web CRM for your intro video. Every demo record is tagged separately so removing them never affects real data.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (!statusMsg.isNullOrBlank()) {
            Text(
                text = statusMsg.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = StatusGreen,
                fontWeight = FontWeight.Medium
            )
        }

        if (!errorMsg.isNullOrBlank()) {
            Text(
                text = errorMsg.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = StatusRed,
                fontWeight = FontWeight.Medium
            )
        }

        if (isActive) {
            OutlinedButton(
                onClick = { showRemoveConfirm = true },
                enabled = !isWorking,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_remove_demo_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove demo data",
                    tint = StatusRed
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Remove Demo Data ($demoRecordsCount)",
                    color = StatusRed,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            OutlinedButton(
                onClick = {
                    errorMsg = null
                    statusMsg = null
                    isWorking = true
                    onRemoveDemoData { res ->
                        isWorking = false
                        res.onSuccess { removed ->
                            statusMsg = if (removed > 0) {
                                "Removed $removed leftover demo records from Web & Android CRM."
                            } else {
                                "Live Web CRM checked: 0 demo records remain in database. Refresh your Web CRM browser tab if cached."
                            }
                        }.onFailure {
                            errorMsg = it.message ?: "Failed to scan Web CRM"
                        }
                    }
                },
                enabled = !isWorking,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_scan_clean_demo_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Scan and clean demo data on Web CRM"
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Scan & Clean Web CRM",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    if (showRemoveConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirm = false },
            title = { Text("Remove Demo Data?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This removes only the $demoRecordsCount tagged demo records from both Android & Web CRM. Your $realRecordsCount real records will NOT be changed."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRemoveConfirm = false
                        errorMsg = null
                        statusMsg = null
                        isWorking = true
                        onRemoveDemoData { res ->
                            isWorking = false
                            res.onSuccess { removed ->
                                statusMsg = if (removed > 0) {
                                    "Removed $removed demo records from Web & Android CRM."
                                } else {
                                    "Live Web CRM checked: 0 demo records remain in database. Refresh your Web CRM tab if cached."
                                }
                            }.onFailure { errorMsg = it.message ?: "Failed to remove demo data" }
                        }
                    },
                    modifier = Modifier.testTag("confirm_remove_demo_button")
                ) {
                    Text("Remove Demo")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}


