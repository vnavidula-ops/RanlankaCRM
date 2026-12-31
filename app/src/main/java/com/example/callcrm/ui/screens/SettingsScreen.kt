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
import com.example.callcrm.model.SyncStatusState
import com.example.callcrm.reminders.ReminderScheduler
import com.example.callcrm.ui.components.AdminCompanyAndRoleConfigCard
import com.example.callcrm.ui.components.AdminDataDestinationCard
import com.example.callcrm.ui.components.AdminDeleteRecordsCard
import com.example.callcrm.ui.components.AdminPasswordManagementCard
import com.example.callcrm.ui.components.AdminTeamAccountsCard
import com.example.callcrm.ui.components.CallRecordingsSafCard
import com.example.callcrm.ui.components.ChangeOwnPasswordCard
import com.example.callcrm.ui.components.DailyReminderSlotsCard
import com.example.callcrm.ui.components.DropdownSelector
import com.example.callcrm.ui.components.AmbientGlassBackground
import com.example.callcrm.ui.components.GoldBorderCard
import com.example.callcrm.ui.components.LeadSourcesEditorCard
import com.example.callcrm.ui.components.OfflineQueueCard
import com.example.callcrm.ui.components.OverlayAndAutostartCard
import com.example.callcrm.ui.components.RoleSwitcherAndAdminLoginDialog
import com.example.callcrm.ui.components.TargetsAndMergeCard
import com.example.callcrm.ui.components.brandAccentText
import com.example.callcrm.ui.components.statusErrorText
import com.example.callcrm.ui.components.statusSuccessText
import com.example.callcrm.ui.components.statusWarningText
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
    onClearAllTeamAccounts: ((Result<Int>) -> Unit) -> Unit = { cb ->
        cb(Result.failure(IllegalStateException("Unavailable")))
    },
    onChangeAdminPassword: (email: String, currentPw: String, newPw: String, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _, _, cb ->
        cb(Result.failure(IllegalStateException("Unavailable")))
    },
    onChangeOwnPassword: (currentPw: String, newPw: String, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _, cb ->
        cb(Result.failure(IllegalStateException("Unavailable")))
    },
    onSaveAccessControlConfig: (CrmAccessControlConfig, (Result<Unit>) -> Unit) -> Unit = { _, cb ->
        cb(Result.success(Unit))
    },
    onBack: () -> Unit,
    onViewAllCallLogs: () -> Unit,
    onToggleShowAllCallLogs: (Boolean) -> Unit,
    onUpdateSimSettings: (slot: Int, enabled: Boolean?, company: String?) -> Unit = { _, _, _ -> },
    onToggleShareBossCallLogs: (Boolean) -> Unit = {},
    bossSyncedCallsCount: Int = 0,
    bossLastSyncedAt: String = "",
    onAddMemberNumber: (name: String, phone: String) -> Unit,
    onRemoveMemberNumber: (phone: String) -> Unit,
    onSaveConnection: (
        projectId: String,
        apiKey: String,
        firestoreCollection: String,
        firestoreStateDoc: String,
        firestoreListCollection: String,
        customServerEnabled: Boolean,
        customServerUrl: String,
        customServerToken: String,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit,
    onTestCustomServer: (
        endpointUrl: String,
        bearerToken: String,
        onResult: (Result<String>) -> Unit
    ) -> Unit = { _, _, cb -> cb(Result.failure(IllegalStateException("Unavailable"))) },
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
    onMergeDuplicates: (List<DuplicateGroup>) -> Unit = {},
    onDeleteRecords: (Set<String>, (Result<Int>) -> Unit) -> Unit = { _, cb -> cb(Result.success(0)) },
    syncStatus: SyncStatusState = SyncStatusState(),
    pendingRecordIds: Set<String> = emptySet(),
    onRetrySyncNow: () -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isAdmin = authSession.isAdmin
    val isSuperAdmin = authSession.isSuperAdmin
    val activeRole = authSession.effectiveRole
    var showRoleDialog by remember { mutableStateOf(false) }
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

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientGlassBackground()
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(MaroonDark, Color(0xFF660B2F), MaroonPrimary)
                            )
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.05f),
                                        Color.Transparent,
                                        GoldAccent.copy(alpha = 0.07f)
                                    )
                                )
                            )
                    )
                    Column(modifier = Modifier.fillMaxWidth()) {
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
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    GoldAccent.copy(alpha = 0.18f),
                                    GoldAccent.copy(alpha = 0.85f),
                                    GoldAccent.copy(alpha = 0.18f)
                                )
                            )
                        )
                )
                    }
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
                    color = brandAccentText()
                )
                if (authSession.displayEmail.isNotBlank()) {
                    Text(
                        text = "${authSession.displayEmail} • Remembered on this phone",
                        style = MaterialTheme.typography.bodySmall,
                        color = statusSuccessText(),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = when {
                        isSuperAdmin -> "Full Super Admin privileges unlocked: Team Accounts, Attendance Cards, Permissions, Password Management, and Firebase Connection."
                        isAdmin -> "Admin access unlocked: Add Staff, Call Save/Edit, SIM Setup & personal password. System settings are Super Admin only."
                        else -> "Assigned companies (${assignedCompanies.size}). Personal SIM setup & password settings only."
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
                            if (authSession.isSignedIn) "Switch Account"
                            else "🔐 Sign In with Email",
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

            // Own password change available to ALL signed-in roles (Staff, Manager, Boss, Admin, Super Admin)
            if (authSession.isSignedIn && !isSuperAdmin) {
                ChangeOwnPasswordCard(
                    userEmail = authSession.displayEmail,
                    onChangeOwnPassword = onChangeOwnPassword
                )
            }

            if (isAdmin) {
                AdminTeamAccountsCard(
                    accessControl = accessControl,
                    isSuperAdmin = isSuperAdmin,
                    onCreateAccount = onCreateTeamAccount,
                    onUpdateAccount = onUpdateTeamAccount,
                    onDeleteAccount = onDeleteTeamAccount,
                    onSendPasswordReset = onSendPasswordReset,
                    onClearAllAccounts = onClearAllTeamAccounts
                )
            }

            if (isSuperAdmin) {
                AdminPasswordManagementCard(
                    accessControl = accessControl,
                    onChangePassword = onChangeAdminPassword
                )

                AdminCompanyAndRoleConfigCard(
                    accessControl = accessControl,
                    onSaveConfig = onSaveAccessControlConfig
                )

                AdminDeleteRecordsCard(
                    allRecords = allRecords,
                    onDeleteRecords = onDeleteRecords
                )
            }

            // Visible to ALL roles (Staff, Manager, Boss, Admin) — saved locally on this phone only
            SimSetupCard(
                settings = settings,
                simLabels = activeSimLabels,
                companyOptions = simCompanyOptions,
                onUpdateSimSettings = onUpdateSimSettings
            )

            // Call Log Sharing toggle ONLY for Boss (Super Admin sees full Call Log Settings)
            if (!isSuperAdmin && activeRole == CrmUserRole.BOSS) {
                SettingsCard(title = "📲 Call Log Sharing") {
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
                }
            }

            // Super Admin ONLY: Call Log Settings, Data Destination, Sync & Capture, Offline Queue,
            // Reminders, Overlay, SAF Folder, Lead Sources, Targets, Appearance, Reliability & Full Updater
            if (isSuperAdmin) {
                // 1. Call Log Settings: "All Call Log" + "Add Member Number" directly below it
                SettingsCard(title = "📲 Call Log Settings", adminBadge = "Super Admin") {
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

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GoldAccent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (bossLastSyncedAt.isNotBlank()) {
                                "💎 Boss Call Log: $bossSyncedCallsCount calls synced ($bossLastSyncedAt). View & save to Web CRM in Calls → Team Logs."
                            } else {
                                "💎 Boss Call Log: Waiting for Boss phone to sync. Open Calls → Team Logs once synced."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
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

                AdminDataDestinationCard(
                    settings = settings,
                    isSuperAdmin = true,
                    onSaveDestination = onSaveConnection,
                    onTestCustomServer = onTestCustomServer
                )

                SettingsCard(title = "🔄 Sync & Call Capture", adminBadge = "Super Admin") {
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

                OfflineQueueCard(
                    syncStatus = syncStatus,
                    pendingRecordIds = pendingRecordIds,
                    allRecords = allRecords,
                    onRetrySyncNow = onRetrySyncNow,
                    onOpenSignIn = { showRoleDialog = true }
                )

                DailyReminderSlotsCard(
                    settings = settings,
                    onToggleReminders = onToggleReminders,
                    onUpdateSlots = onUpdateReminderSlots,
                    onToggleIncludeOverdue = onToggleReminderIncludeOverdue,
                    onToggleSkipSundays = onToggleReminderSkipSundays
                )

                OverlayAndAutostartCard(
                    overlayEnabled = settings.overlayPopupEnabled,
                    onToggleOverlay = onToggleOverlayPopup
                )

                CallRecordingsSafCard(
                    folderUri = settings.recordingsFolderUri,
                    noticeAccepted = settings.recordingNoticeAccepted,
                    onFolderPicked = onSetRecordingsFolderUri,
                    onAcceptNotice = onAcceptRecordingNotice
                )

                LeadSourcesEditorCard(
                    leadSources = settings.leadSources,
                    onSaveLeadSources = onSaveLeadSources
                )

                TargetsAndMergeCard(
                    dailyTargetLkr = settings.dailyTargetLkr,
                    monthlyTargetLkr = settings.monthlyTargetLkr,
                    allRecords = allRecords,
                    onSaveTargets = onSaveTargets,
                    onMergeDuplicates = onMergeDuplicates
                )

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

                SettingsCard(title = "🛡️ Reliability & Permissions", adminBadge = "Super Admin") {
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
            }

            // App Version & Updates (Full controls for Super Admin; read-only + auto-update always ON for others)
            SettingsCard(title = if (isSuperAdmin) "🚀 App Updates (GitHub)" else "🚀 App Version") {
                Text(
                    text = "Installed Version: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                    fontWeight = FontWeight.SemiBold
                )
                if (isSuperAdmin) {
                    SettingsToggleRow(
                        title = "Auto-update when a new version is released",
                        subtitle = "Downloads and launches installer automatically without prompting",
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
                } else {
                    Text(
                        text = "Auto-update: Always ON (installs new releases automatically)",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusGreen,
                        fontWeight = FontWeight.Medium
                    )
                }

                when (updateState) {
                    is AppUpdateState.Checking -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Checking for updates...", style = MaterialTheme.typography.bodySmall)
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

                if (isSuperAdmin) {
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
            }

            Spacer(Modifier.height(24.dp))
        }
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
    adminBadge: String? = null,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (!adminBadge.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = GoldAccent.copy(alpha = 0.16f),
                        border = BorderStroke(0.75.dp, GoldAccent.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = adminBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = brandAccentText(),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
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
                        tint = if (enabled) brandAccentText() else MaterialTheme.colorScheme.onSurfaceVariant,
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
