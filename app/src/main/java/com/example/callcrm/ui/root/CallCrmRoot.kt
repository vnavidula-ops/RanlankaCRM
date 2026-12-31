package com.example.callcrm.ui.root

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.service.CallMonitorService
import com.example.callcrm.ui.CallCrmViewModel
import com.example.callcrm.ui.components.AccountSignInScreen
import com.example.callcrm.ui.components.LuxurySplashOverlay
import com.example.callcrm.ui.screens.BatteryOptimizationPromptDialog
import com.example.callcrm.ui.screens.OnboardingPermissionsScreen
import com.example.callcrm.ui.screens.SettingsScreen
import com.example.callcrm.ui.screens.requiredRuntimePermissions
import com.example.callcrm.util.FormatUtils
import com.example.callcrm.util.SummaryReportCalculator

@Composable
fun CallCrmRoot(viewModel: CallCrmViewModel) {
    val appContext = LocalContext.current.applicationContext
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isAppHydrated by viewModel.isAppHydrated.collectAsStateWithLifecycle()
    val sharedState by viewModel.sharedState.collectAsStateWithLifecycle()
    val authSession by viewModel.authSession.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val showSettings by viewModel.showSettings.collectAsStateWithLifecycle()
    val recentCalls by viewModel.recentCalls.collectAsStateWithLifecycle()
    val bossCalls by viewModel.bossCallsForAdmin.collectAsStateWithLifecycle()
    val todayTeamRecordings by viewModel.todayTeamRecordings.collectAsStateWithLifecycle()
    val teamDailyLogs by viewModel.teamDailyLogs.collectAsStateWithLifecycle()
    val canViewTeamDailyLogs by viewModel.canViewTeamDailyLogs.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val pendingCapturedCall by viewModel.pendingCapturedCall.collectAsStateWithLifecycle()
    val requestedTab by viewModel.requestedTab.collectAsStateWithLifecycle()
    val closeDealTarget by viewModel.closeDealTarget.collectAsStateWithLifecycle()
    val cancelTarget by viewModel.cancelTarget.collectAsStateWithLifecycle()
    val notVisitedTarget by viewModel.notVisitedTarget.collectAsStateWithLifecycle()
    val visitedOnlyTarget by viewModel.visitedOnlyTarget.collectAsStateWithLifecycle()
    val rescheduleTarget by viewModel.rescheduleTarget.collectAsStateWithLifecycle()
    val followUpOutcomeTarget by viewModel.followUpOutcomeTarget.collectAsStateWithLifecycle()
    val editTarget by viewModel.editTarget.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val showUpdateDialog by viewModel.showUpdateDialog.collectAsStateWithLifecycle()
    val addScreenMode by viewModel.addScreenMode.collectAsStateWithLifecycle()
    val photoClosedState by viewModel.photoClosedState.collectAsStateWithLifecycle()
    val slipPhotoViewer by viewModel.slipPhotoViewer.collectAsStateWithLifecycle()
    val teamPresence by viewModel.teamPresence.collectAsStateWithLifecycle()
    val todayPettyCash by viewModel.todayPettyCash.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showSyncErrorDetail by remember { mutableStateOf(false) }
    var forceOnboarding by remember { mutableStateOf(false) }
    var showSplash by remember { mutableStateOf(true) }
    var fabExpanded by remember { mutableStateOf(false) }
    var celebrationCustomer by remember { mutableStateOf<String?>(null) }
    var celebrationAmount by remember { mutableStateOf("") }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshDeviceCallLog()
        viewModel.markPermissionsPromptCompleted()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
                Lifecycle.Event.ON_RESUME -> viewModel.onAppResumed()
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isAppHydrated, settings.permissionsPromptCompleted, settings.callMonitorEnabled) {
        if (isAppHydrated && settings.permissionsPromptCompleted && settings.callMonitorEnabled) {
            CallMonitorService.startSafely(appContext)
        }
    }

    LaunchedEffect(requestedTab) {
        val tab = requestedTab
        if (!tab.isNullOrBlank()) {
            viewModel.consumeRequestedTab(tab)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            !isAppHydrated -> Unit
            !settings.permissionsPromptCompleted || forceOnboarding -> {
                OnboardingPermissionsScreen(
                    onFinished = {
                        forceOnboarding = false
                        viewModel.markPermissionsPromptCompleted()
                    }
                )
            }
            !authSession.isSignedIn -> {
                AccountSignInScreen(
                    accessControl = sharedState.accessControl,
                    onSignInAccount = { email, pw, cb -> viewModel.signInWithAccount(email, pw, cb) },
                    onSendPasswordReset = { email, cb -> viewModel.sendAccountPasswordReset(email, cb) }
                )
            }
            else -> {
                if (!settings.batteryPromptShown && !showSplash) {
                    BatteryOptimizationPromptDialog(
                        onDismiss = { viewModel.markBatteryPromptShown() }
                    )
                }

                val roleFilteredRecords = remember(sharedState.records, authSession, sharedState.accessControl) {
                    SummaryReportCalculator.filterRecordsBySessionCompanies(
                        records = sharedState.records,
                        session = authSession,
                        accessControl = sharedState.accessControl
                    )
                }

                val dueFollowUpCount = remember(roleFilteredRecords, sharedState.records) {
                    val today = FormatUtils.todayDate()
                    CrmRepository.dueFollowUps(
                        records = roleFilteredRecords,
                        allRecords = sharedState.records,
                        today = today
                    )
                        .distinctBy { CrmRepository.customerDedupKey(it) }
                        .size
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (showSettings) {
                        SettingsScreen(
                            settings = settings,
                            updateState = updateState,
                            authSession = authSession,
                            accessControl = sharedState.accessControl,
                            onSelectNonAdminRole = { viewModel.selectNonAdminRole(it) },
                            onSignInAdmin = { email, pw, cb -> viewModel.signInAdmin(email, pw, cb) },
                            onSignInAccount = { email, pw, cb -> viewModel.signInWithAccount(email, pw, cb) },
                            onSignOutAccount = { viewModel.signOutAccount() },
                            onCreateTeamAccount = { name, email, pw, role, companies, cb ->
                                viewModel.createTeamAccount(name, email, pw, role, companies, cb)
                            },
                            onUpdateTeamAccount = { acc, cb -> viewModel.updateTeamAccount(acc, cb) },
                            onDeleteTeamAccount = { id, cb -> viewModel.removeTeamAccount(id, cb) },
                            onSendPasswordReset = { email, cb -> viewModel.sendAccountPasswordReset(email, cb) },
                            onClearAllTeamAccounts = { cb -> viewModel.clearAllTeamAccounts(cb) },
                            onChangeAdminPassword = { email, cur, next, cb ->
                                viewModel.changeAdminPassword(email, cur, next, cb)
                            },
                            onChangeOwnPassword = { cur, next, cb ->
                                viewModel.changeOwnPassword(cur, next, cb)
                            },
                            onSaveAccessControlConfig = { cfg, cb -> viewModel.saveAccessControlConfig(cfg, cb) },
                            onBack = { viewModel.closeSettings() },
                            onViewAllCallLogs = { viewModel.setShowAllCallLogs(showAll = true, navigateToCalls = true) },
                            onToggleShowAllCallLogs = { viewModel.setShowAllCallLogs(showAll = it) },
                            onUpdateSimSettings = { slot, enabled, company -> viewModel.updateSimSettings(slot, enabled, company) },
                            onToggleShareBossCallLogs = { viewModel.setShareBossCallLogs(it) },
                            bossSyncedCallsCount = sharedState.bossCallLogs.calls.size,
                            bossLastSyncedAt = sharedState.bossCallLogs.lastSyncedAt,
                            onAddMemberNumber = { name, phone -> viewModel.addMemberNumber(name, phone) },
                            onRemoveMemberNumber = { phone -> viewModel.removeMemberNumber(phone) },
                            onSaveConnection = { projectId, apiKey, collection, stateDoc, listCollection, customEnabled, customUrl, customToken, cb ->
                                viewModel.updateConnectionSettings(
                                    projectId = projectId,
                                    apiKey = apiKey,
                                    firestoreCollection = collection,
                                    firestoreStateDoc = stateDoc,
                                    firestoreListCollection = listCollection,
                                    customServerEnabled = customEnabled,
                                    customServerUrl = customUrl,
                                    customServerToken = customToken,
                                    onResult = cb
                                )
                            },
                            onTestCustomServer = { url, token, cb ->
                                viewModel.testCustomServerConnection(url, token, cb)
                            },
                            onToggleAutoSync = { viewModel.setAutoSync(it) },
                            onToggleReminders = { viewModel.setRemindersEnabled(it) },
                            onSetMorningTime = { h, m -> viewModel.setMorningReminderTime(h, m) },
                            onSetThemeMode = { viewModel.setThemeMode(it) },
                            onToggleCallMonitor = { viewModel.setCallMonitorEnabled(it) },
                            onOpenPermissionsSetup = { forceOnboarding = true },
                            onToggleAutoCheckUpdates = { viewModel.setAutoCheckUpdates(it) },
                            onSaveGithubRepo = { viewModel.updateGithubRepo(it) },
                            onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                            onDownloadUpdate = { release ->
                                viewModel.downloadAndInstallUpdate(release)
                                viewModel.openUpdateDialogIfReady()
                            },
                            onInstallReadyApk = { release, apkPath ->
                                viewModel.installDownloadedUpdate(release, apkPath)
                            },
                            onOpenSignatureMismatchGuide = {
                                viewModel.openUpdateDialogIfReady()
                            },
                            allRecords = sharedState.records,
                            onUpdateReminderSlots = { viewModel.setReminderSlots(it) },
                            onToggleReminderIncludeOverdue = { viewModel.toggleReminderIncludeOverdue(it) },
                            onToggleReminderSkipSundays = { viewModel.toggleReminderSkipSundays(it) },
                            onToggleOverlayPopup = { viewModel.toggleOverlayPopup(it) },
                            onSetRecordingsFolderUri = { viewModel.setRecordingsFolderUri(it) },
                            onAcceptRecordingNotice = { viewModel.acceptRecordingNotice() },
                            onSaveLeadSources = { viewModel.saveLeadSources(it) },
                            onSaveTargets = { daily, monthly -> viewModel.saveTargets(daily, monthly) },
                            onMergeDuplicates = { groups -> viewModel.applyDuplicateMerge(groups) },
                            onDeleteRecords = { ids, cb -> viewModel.deleteRecords(ids, cb) },
                            syncStatus = syncStatus,
                            pendingRecordIds = sharedState.pendingRecordIds,
                            onRetrySyncNow = { viewModel.syncNow(showToast = true) }
                        )
                    } else {
                        CallCrmTabsScaffold(
                            viewModel = viewModel,
                            settings = settings,
                            sharedState = sharedState,
                            authSession = authSession,
                            syncStatus = syncStatus,
                            selectedTab = selectedTab,
                            roleFilteredRecords = roleFilteredRecords,
                            dueFollowUpCount = dueFollowUpCount,
                            recentCalls = recentCalls,
                            bossCalls = bossCalls,
                            todayTeamRecordings = todayTeamRecordings,
                            teamDailyLogs = teamDailyLogs,
                            canViewTeamDailyLogs = canViewTeamDailyLogs,
                            isRefreshing = isRefreshing,
                            addScreenMode = addScreenMode,
                            photoClosedState = photoClosedState,
                            teamPresence = teamPresence,
                            todayPettyCash = todayPettyCash,
                            fabExpanded = fabExpanded,
                            onFabExpandedChange = { fabExpanded = it },
                            snackbarHostState = snackbarHostState,
                            onShowSyncErrorDetail = { showSyncErrorDetail = true },
                            onRequestPermissions = {
                                permissionLauncher.launch(requiredRuntimePermissions())
                            }
                        )
                    }

                    CallCrmDialogsHost(
                        viewModel = viewModel,
                        settings = settings,
                        sharedState = sharedState,
                        authSession = authSession,
                        syncStatus = syncStatus,
                        recentCalls = recentCalls,
                        pendingCapturedCall = pendingCapturedCall,
                        closeDealTarget = closeDealTarget,
                        cancelTarget = cancelTarget,
                        notVisitedTarget = notVisitedTarget,
                        visitedOnlyTarget = visitedOnlyTarget,
                        rescheduleTarget = rescheduleTarget,
                        followUpOutcomeTarget = followUpOutcomeTarget,
                        editTarget = editTarget,
                        slipPhotoViewer = slipPhotoViewer,
                        showSyncErrorDetail = showSyncErrorDetail,
                        onDismissSyncErrorDetail = { showSyncErrorDetail = false },
                        updateState = updateState,
                        showUpdateDialog = showUpdateDialog,
                        celebrationCustomer = celebrationCustomer,
                        celebrationAmount = celebrationAmount,
                        onDealCelebration = { customer, amount ->
                            celebrationCustomer = customer
                            celebrationAmount = amount
                        },
                        onCelebrationFinished = {
                            celebrationCustomer = null
                            celebrationAmount = ""
                        }
                    )
                }
            }
        }

        if (showSplash) {
            LuxurySplashOverlay(
                isReady = isAppHydrated,
                onFinished = { showSplash = false }
            )
        }
    }
}
