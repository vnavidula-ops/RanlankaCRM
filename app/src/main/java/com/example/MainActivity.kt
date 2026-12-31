package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.callcrm.ai.configureAppCheck
import com.example.callcrm.call.CallCaptureBus
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.model.CapturedCall
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.notifications.NotificationHelper
import com.example.callcrm.service.CallMonitorService
import com.example.callcrm.ui.CallCrmViewModel
import com.example.callcrm.ui.MainTab
import androidx.compose.ui.graphics.Color
import com.example.callcrm.ui.components.AmbientGlassBackground
import com.example.callcrm.ui.components.AnimatedBackgroundWatermark
import com.example.callcrm.ui.components.AppUpdateDialog
import com.example.callcrm.ui.components.CallCrmTopBar
import com.example.callcrm.ui.components.CancelAppointmentDialog
import com.example.callcrm.ui.components.CelebrationOverlay
import com.example.callcrm.ui.components.CloseDealDialog
import com.example.callcrm.ui.components.FollowUpOutcomeDialog
import com.example.callcrm.ui.components.LuxuryBottomNavBar
import com.example.callcrm.ui.components.LuxuryNavTab
import com.example.callcrm.ui.components.LuxurySplashOverlay
import com.example.callcrm.ui.components.NotVisitedNoAnswerDialog
import com.example.callcrm.ui.components.QuickCallEntryBottomSheet
import com.example.callcrm.ui.components.RecordEditDialog
import com.example.callcrm.ui.components.RecordSlipPhotoDialog
import com.example.callcrm.ui.components.RescheduleFollowUpDialog
import com.example.callcrm.ui.components.SpeedDialFab
import com.example.callcrm.ui.components.SpeedDialItem
import com.example.callcrm.ui.components.VisitedOnlyReasonDialog
import com.example.callcrm.ui.motion.RanLankaMotion
import com.example.callcrm.ui.motion.rememberReduceMotion
import com.example.callcrm.ui.screens.AddScreen
import com.example.callcrm.ui.screens.BatteryOptimizationPromptDialog
import com.example.callcrm.ui.screens.OnboardingPermissionsScreen
import com.example.callcrm.ui.screens.QueueScreen
import com.example.callcrm.ui.screens.RecentCallsScreen
import com.example.callcrm.ui.screens.SettingsScreen
import com.example.callcrm.ui.screens.SummaryScreen
import com.example.callcrm.ui.screens.TodayScreen
import com.example.callcrm.ui.screens.requiredRuntimePermissions
import com.example.callcrm.ui.theme.CallCrmTheme
import com.example.callcrm.update.AppUpdateManager
import com.example.callcrm.util.FormatUtils
import com.example.callcrm.util.SummaryReportCalculator

class MainActivity : ComponentActivity() {

    private val viewModel: CallCrmViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        handleIntentPayload(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            CallCrmTheme(themeMode = settings.themeMode) {
                CallCrmRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntentPayload(intent)
    }

    private fun handleIntentPayload(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(NotificationHelper.EXTRA_OPEN_CALL_CAPTURE, false)) {
            val call = CapturedCall(
                callLogId = intent.getStringExtra(NotificationHelper.EXTRA_CALL_LOG_ID).orEmpty(),
                customerName = intent.getStringExtra(NotificationHelper.EXTRA_CALL_NAME).orEmpty(),
                nameSource = intent.getStringExtra(NotificationHelper.EXTRA_CALL_NAME_SOURCE).orEmpty(),
                phone = intent.getStringExtra(NotificationHelper.EXTRA_CALL_PHONE).orEmpty(),
                direction = intent.getStringExtra(NotificationHelper.EXTRA_CALL_DIRECTION).orEmpty()
                    .ifBlank { "Call" },
                callDate = intent.getStringExtra(NotificationHelper.EXTRA_CALL_DATE).orEmpty(),
                time = intent.getStringExtra(NotificationHelper.EXTRA_CALL_TIME).orEmpty(),
                callDuration = intent.getStringExtra(NotificationHelper.EXTRA_CALL_DURATION).orEmpty(),
                simSlot = intent.getIntExtra(NotificationHelper.EXTRA_CALL_SIM_SLOT, -1),
                simCompanyHint = intent.getStringExtra(NotificationHelper.EXTRA_CALL_SIM_HINT).orEmpty(),
                source = intent.getStringExtra(NotificationHelper.EXTRA_CALL_SOURCE).orEmpty()
                    .ifBlank { "android" },
                callSource = intent.getStringExtra(NotificationHelper.EXTRA_CALL_SOURCE_TYPE).orEmpty()
            )
            CallCaptureBus.emitCapturedCall(call)
            intent.removeExtra(NotificationHelper.EXTRA_OPEN_CALL_CAPTURE)
        }

        val requestedTab = intent.getStringExtra(NotificationHelper.EXTRA_OPEN_TAB)
        if (!requestedTab.isNullOrBlank()) {
            CallCaptureBus.requestTab(requestedTab)
            intent.removeExtra(NotificationHelper.EXTRA_OPEN_TAB)
        }
    }
}

@Composable
private fun CallCrmRoot(viewModel: CallCrmViewModel) {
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
    val reduceMotion = rememberReduceMotion()
    val slideDistancePx = with(LocalDensity.current) { 24.dp.toPx().toInt() }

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
            CallMonitorService.startSafely(viewModel.getApplication())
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
                com.example.callcrm.ui.components.AccountSignInScreen(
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
            val navTabs = remember {
                MainTab.entries.map { tab ->
                    val (selectedIcon, unselectedIcon) = when (tab) {
                        MainTab.TODAY -> Icons.Rounded.Today to Icons.Outlined.Today
                        MainTab.QUEUE -> Icons.Rounded.Diamond to Icons.Outlined.Diamond
                        MainTab.ADD -> Icons.Rounded.AddCircle to Icons.Outlined.AddCircleOutline
                        MainTab.CALLS -> Icons.Rounded.Call to Icons.Outlined.Call
                        MainTab.SUMMARY -> Icons.Rounded.Analytics to Icons.Outlined.Analytics
                    }
                    LuxuryNavTab(
                        key = tab.route,
                        label = tab.label,
                        selectedIcon = selectedIcon,
                        unselectedIcon = unselectedIcon
                    )
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                AmbientGlassBackground()
                Scaffold(
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    containerColor = Color.Transparent,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    CallCrmTopBar(
                        syncStatus = syncStatus,
                        onSyncNow = { viewModel.syncNow(showToast = true) },
                        onOpenSettings = { viewModel.openSettings() },
                        onSyncBadgeClick = {
                            if (!syncStatus.errorMessage.isNullOrBlank()) {
                                showSyncErrorDetail = true
                            } else {
                                viewModel.syncNow(showToast = true)
                            }
                        },
                        dueFollowUpCount = dueFollowUpCount,
                        onBellClick = {
                            fabExpanded = false
                            viewModel.selectTab(MainTab.TODAY)
                        }
                    )
                },
                bottomBar = {
                    LuxuryBottomNavBar(
                        tabs = navTabs,
                        selectedIndex = selectedTab.ordinal,
                        onSelect = { idx ->
                            fabExpanded = false
                            viewModel.selectTab(MainTab.entries[idx])
                        }
                    )
                },
                floatingActionButton = {
                    if (selectedTab == MainTab.TODAY || selectedTab == MainTab.QUEUE || selectedTab == MainTab.CALLS) {
                        SpeedDialFab(
                            expanded = fabExpanded,
                            onToggle = { fabExpanded = !fabExpanded },
                            items = listOf(
                                SpeedDialItem(
                                    label = "Photo Close",
                                    icon = Icons.Rounded.CameraAlt,
                                    testTag = "fab_photo_close",
                                    onClick = { viewModel.openPhotoClosedEntry() }
                                ),
                                SpeedDialItem(
                                    label = "Walk-In",
                                    icon = Icons.Rounded.DirectionsWalk,
                                    testTag = "fab_walk_in",
                                    onClick = {
                                        viewModel.selectAddMode(1)
                                        viewModel.selectTab(MainTab.ADD)
                                    }
                                ),
                                SpeedDialItem(
                                    label = "Log Call",
                                    icon = Icons.Rounded.Call,
                                    testTag = "fab_log_call",
                                    onClick = {
                                        viewModel.selectAddMode(0)
                                        viewModel.selectTab(MainTab.ADD)
                                    }
                                )
                            )
                        )
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (selectedTab != MainTab.SUMMARY) {
                        AnimatedBackgroundWatermark()
                    }

                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            if (reduceMotion) {
                                fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                            } else {
                                val direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                (fadeIn(animationSpec = RanLankaMotion.defaultTween(240)) +
                                    scaleIn(
                                        animationSpec = RanLankaMotion.snappySpring(),
                                        initialScale = 0.96f
                                    ) +
                                    slideInHorizontally(animationSpec = RanLankaMotion.snappySpring()) {
                                        direction * slideDistancePx
                                    })
                                    .togetherWith(
                                        fadeOut(animationSpec = RanLankaMotion.defaultTween(160)) +
                                            scaleOut(
                                                animationSpec = RanLankaMotion.defaultTween(180),
                                                targetScale = 0.98f
                                            ) +
                                            slideOutHorizontally(animationSpec = RanLankaMotion.defaultTween(190)) {
                                                -direction * (slideDistancePx / 2)
                                            }
                                    )
                            }
                        },
                        label = "tabTransition"
                    ) { tab ->
                        when (tab) {
                        MainTab.TODAY -> TodayScreen(
                            records = roleFilteredRecords,
                            allRecords = sharedState.records,
                            pendingRecordIds = sharedState.pendingRecordIds,
                            isRefreshing = isRefreshing,
                            onRefresh = { viewModel.syncNow() },
                            onToggleFollowUp = { rec, done -> viewModel.toggleFollowUpDone(rec, done) },
                            onOpenVisitedOnly = { viewModel.openVisitedOnlyDialog(it) },
                            onOpenCloseDeal = { viewModel.openCloseDeal(it) },
                            onOpenNotVisitedNoAnswer = { viewModel.openNotVisitedDialog(it) },
                            onOpenReschedule = { viewModel.openRescheduleDialog(it) },
                            onQuickRescheduleOneDay = { rec ->
                                viewModel.submitRescheduleFollowUp(
                                    record = rec,
                                    newDate = FormatUtils.tomorrowDate(),
                                    newTime = rec.apptTime,
                                    note = rec.note
                                )
                            },
                            onOpenFollowUpDone = { viewModel.openFollowUpOutcomeDialog(it) },
                            onEditRecord = { viewModel.openEditRecord(it) },
                            onToggleRegularCustomer = { rec, makeRegular ->
                                viewModel.toggleCustomerRegular(rec, makeRegular)
                            }
                        )
                        MainTab.QUEUE -> QueueScreen(
                            records = roleFilteredRecords,
                            pendingRecordIds = sharedState.pendingRecordIds,
                            isRefreshing = isRefreshing,
                            onRefresh = { viewModel.syncNow() },
                            onMarkVisitedOnly = { viewModel.openVisitedOnlyDialog(it) },
                            onOpenCloseDeal = { viewModel.openCloseDeal(it) },
                            onOpenCancel = { viewModel.openCancelDialog(it) },
                            onEditRecord = { viewModel.openEditRecord(it) },
                            onOpenPhotoClose = { viewModel.openPhotoClosedEntry() },
                            canViewSlipPhoto = { rec ->
                                SummaryReportCalculator.canUserAccessRecord(
                                    record = rec,
                                    session = authSession,
                                    accessControl = sharedState.accessControl
                                )
                            },
                            onViewSlipPhoto = { rec -> viewModel.openSlipPhotoViewer(rec) },
                            onToggleRegularCustomer = { rec, makeRegular ->
                                viewModel.toggleCustomerRegular(rec, makeRegular)
                            }
                        )
                        MainTab.ADD -> AddScreen(
                            records = roleFilteredRecords,
                            pendingRecordIds = sharedState.pendingRecordIds,
                            webSettings = sharedState.settings,
                            customFieldsConfig = sharedState.customFieldsConfig,
                            accessControl = sharedState.accessControl,
                            authSession = authSession,
                            leadSources = settings.leadSources,
                            selectedMode = addScreenMode,
                            onSelectMode = { viewModel.selectAddMode(it) },
                            photoState = photoClosedState,
                            onPhotoSelected = { viewModel.onPhotoSelected(it) },
                            onPrepareCameraUri = { viewModel.prepareCameraCaptureUri() },
                            onCameraCaptureResult = { success, fallbackUri ->
                                viewModel.handleCameraCaptureResult(success, fallbackUri)
                            },
                            onQuickSnapBitmap = { bmp -> viewModel.onQuickSnapBitmap(bmp) },
                            onClearPhoto = { viewModel.clearSelectedPhoto() },
                            onExtractDetails = { viewModel.extractDetailsFromSelectedPhoto() },
                            onSavePhotoClosedBusiness = { cust, phone, comp, branch, itemType, details, wt, karat, ppg, total, txDate, notes, staff, onDone ->
                                viewModel.savePhotoClosedBusiness(
                                    customerName = cust,
                                    phone = phone,
                                    company = comp,
                                    branch = branch,
                                    itemType = itemType,
                                    jewelleryDetails = details,
                                    weightGrams = wt,
                                    goldPurity = karat,
                                    pricePerGram = ppg,
                                    totalAmountLkr = total,
                                    transactionDate = txDate,
                                    notes = notes,
                                    staffMember = staff
                                ) {
                                    onDone()
                                }
                            },
                            onSaveCall = { name, phone, company, callType, status, location, branch, apptDate, apptTime, duration, note, detailsShared, customVals, onSuccess ->
                                viewModel.saveCapturedOrManualCall(
                                    customerName = name,
                                    phone = phone,
                                    company = company,
                                    callType = callType,
                                    status = status,
                                    location = location,
                                    branch = branch,
                                    apptDate = apptDate,
                                    apptTime = apptTime,
                                    callDate = "",
                                    time = "",
                                    callDuration = duration,
                                    note = note,
                                    detailsShared = detailsShared,
                                    source = "android",
                                    customValues = customVals
                                ) { _, _ -> onSuccess() }
                            },
                            onSaveWalkIn = { name, phone, branch, onSaved ->
                                viewModel.saveWalkIn(
                                    customerName = name,
                                    phone = phone,
                                    branch = branch,
                                    onSaved = onSaved
                                )
                            },
                            todayPettyCash = todayPettyCash,
                            onRefreshPettyCash = { viewModel.refreshTodayPettyCash() },
                            onAddPettyCashEntry = { type, amount, company, branch, desc, cb ->
                                viewModel.addPettyCashEntry(type, amount, company, branch, desc, cb)
                            },
                            onUpdatePettyCashEntry = { entryId, type, amount, company, branch, desc, cb ->
                                viewModel.updatePettyCashEntry(entryId, type, amount, company, branch, desc, cb)
                            },
                            onDeletePettyCashEntry = { entryId, cb ->
                                viewModel.deletePettyCashEntry(entryId, cb)
                            }
                        )
                        MainTab.CALLS -> RecentCallsScreen(
                            calls = recentCalls,
                            showAllCallLogs = settings.showAllCallLogs,
                            isRefreshing = isRefreshing,
                            onRefresh = {
                                viewModel.refreshDeviceCallLog()
                                viewModel.syncNow()
                            },
                            onOpenCallForm = { entry -> viewModel.openQuickCaptureForCallLog(entry) },
                            onOpenSettings = { viewModel.openSettings() },
                            onToggleShowTodayOnly = { viewModel.setShowAllCallLogs(showAll = false) },
                            onRequestPermissions = {
                                permissionLauncher.launch(requiredRuntimePermissions())
                            },
                            isAdmin = authSession.isAdmin,
                            isSuperAdmin = authSession.isSuperAdmin,
                            canViewTeamDailyLogs = canViewTeamDailyLogs,
                            isBoss = authSession.effectiveRole == CrmUserRole.BOSS,
                            bossCalls = bossCalls,
                            bossCallMeta = sharedState.bossCallLogs,
                            onLoadRemoteRecording = { entry ->
                                viewModel.loadRemoteTempRecordingFile(
                                    storageBucket = entry.recordingStorageBucket,
                                    storagePath = entry.recordingStoragePath,
                                    mimeType = entry.recordingMimeType,
                                    fileKey = "boss_${entry.id}_${entry.timestampMillis}",
                                    targetOwnerEmail = sharedState.bossCallLogs.ownerEmail,
                                    targetOwnerUid = sharedState.bossCallLogs.ownerUid
                                )
                            },
                            todayTeamRecordings = todayTeamRecordings,
                            onRefreshTodayTeamAudio = { cb ->
                                viewModel.refreshTodayTeamAudio(cb)
                            },
                            onLoadTodayTeamAudioFile = { item ->
                                viewModel.loadRemoteTempRecordingFile(
                                    storageBucket = item.storageBucket,
                                    storagePath = item.storagePath,
                                    mimeType = item.mimeType,
                                    fileKey = "today_${item.id.ifBlank { item.storagePath.hashCode().toString() }}",
                                    targetOwnerEmail = item.ownerEmail,
                                    targetOwnerUid = item.ownerUid
                                )
                            },
                            teamDailyLogs = teamDailyLogs,
                            onRefreshTeamDailyLogs = { cb ->
                                viewModel.refreshTeamDailyLogs(cb)
                            },
                            onLoadTeamCallAudioFile = { profile, call ->
                                viewModel.loadRemoteTempRecordingFile(
                                    storageBucket = call.recordingStorageBucket,
                                    storagePath = call.recordingStoragePath,
                                    mimeType = call.recordingMimeType,
                                    fileKey = "daily_${profile.ownerUid}_${call.id}_${call.timestampMillis}",
                                    targetOwnerEmail = profile.ownerEmail,
                                    targetOwnerUid = profile.ownerUid
                                )
                            }
                        )
                        MainTab.SUMMARY -> SummaryScreen(
                            records = sharedState.records,
                            isRefreshing = isRefreshing,
                            onRefresh = { viewModel.syncNow() },
                            onShowMessage = { viewModel.showMessage(it) },
                            accessControl = sharedState.accessControl,
                            authSession = authSession,
                            onSelectNonAdminRole = { viewModel.selectNonAdminRole(it) },
                            onSignInAdmin = { email, pw, cb -> viewModel.signInAdmin(email, pw, cb) },
                            onSignInAccount = { email, pw, cb -> viewModel.signInWithAccount(email, pw, cb) },
                            onSignOutAccount = { viewModel.signOutAccount() },
                            allRecords = sharedState.records,
                            teamPresence = teamPresence,
                            todayPettyCash = todayPettyCash,
                            onRefreshPresence = { viewModel.refreshTeamPresence() }
                        )
                    }
                }
            }
            }
        }
    }

    // Quick Call Capture Bottom Sheet (from call end, notification tap, or Call Log '+' tap)
    val activeCall = pendingCapturedCall
    if (activeCall != null) {
        val scopedCompanies = remember(sharedState.accessControl, authSession, sharedState.settings.companies) {
            sharedState.accessControl.companiesForSession(authSession).ifEmpty { sharedState.settings.companies }
        }
        val scopedWebSettings = remember(sharedState.settings, scopedCompanies) {
            sharedState.settings.copy(companies = scopedCompanies)
        }
        QuickCallEntryBottomSheet(
            capturedCall = activeCall,
            records = sharedState.records,
            pendingRecordIds = sharedState.pendingRecordIds,
            allRecentCalls = recentCalls,
            webSettings = scopedWebSettings,
            customFieldsConfig = sharedState.customFieldsConfig,
            leadSources = settings.leadSources,
            recordingsFolderUri = settings.recordingsFolderUri,
            onLoadRemoteRecording = { call ->
                viewModel.loadRemoteTempRecordingFile(
                    storageBucket = call.recordingStorageBucket,
                    storagePath = call.recordingStoragePath,
                    mimeType = call.recordingMimeType,
                    fileKey = "boss_${call.callLogId}"
                )
            },
            onDismissUnlabelled = {
                viewModel.saveUnlabelledCall(activeCall)
                viewModel.dismissQuickCapture()
            },
            onDismiss = { viewModel.dismissQuickCapture() },
            onSave = { name, phone, company, callType, status, location, branch, apptDate, apptTime, duration, note, detailsShared, customVals ->
                viewModel.saveCapturedOrManualCall(
                    customerName = name,
                    phone = phone,
                    company = company,
                    callType = callType,
                    status = status,
                    location = location,
                    branch = branch,
                    apptDate = apptDate,
                    apptTime = apptTime,
                    callDate = activeCall.callDate,
                    time = activeCall.time,
                    callDuration = duration,
                    note = note,
                    detailsShared = detailsShared,
                    source = activeCall.source,
                    customValues = customVals
                ) { _, _ ->
                    viewModel.dismissQuickCapture()
                }
            }
        )
    }

    val dealRecord = closeDealTarget
    if (dealRecord != null) {
        CloseDealDialog(
            record = dealRecord,
            customFieldsConfig = sharedState.customFieldsConfig,
            availableCompanies = sharedState.settings.companies,
            availableBranches = sharedState.settings.branches,
            onDismiss = { viewModel.dismissCloseDeal() },
            onConfirm = { nic, showroom, weight, rate, value, note, customVals ->
                viewModel.submitCloseDeal(
                    record = dealRecord,
                    nic = nic,
                    showroom = showroom,
                    weightGrams = weight,
                    ratePerGram = rate,
                    dealValue = value,
                    note = note,
                    customValues = customVals
                )
                celebrationCustomer = dealRecord.customerName
                celebrationAmount = if (value > 0.0) FormatUtils.formatLkr(value) else ""
            }
        )
    }

    val cancelRecord = cancelTarget
    if (cancelRecord != null) {
        CancelAppointmentDialog(
            record = cancelRecord,
            onDismiss = { viewModel.dismissCancelDialog() },
            onConfirm = { reason ->
                viewModel.submitCancelAppointment(cancelRecord, reason)
            }
        )
    }

    val notVisitedRecord = notVisitedTarget
    if (notVisitedRecord != null) {
        NotVisitedNoAnswerDialog(
            record = notVisitedRecord,
            onDismiss = { viewModel.dismissNotVisitedDialog() },
            onConfirm = { detail ->
                viewModel.submitNotVisitedNoAnswer(notVisitedRecord, detail)
            }
        )
    }

    val visitedOnlyRecord = visitedOnlyTarget
    if (visitedOnlyRecord != null) {
        VisitedOnlyReasonDialog(
            record = visitedOnlyRecord,
            onDismiss = { viewModel.dismissVisitedOnlyDialog() },
            onConfirm = { reason ->
                viewModel.submitVisitedOnlyReason(visitedOnlyRecord, reason)
            }
        )
    }

    val rescheduleRecord = rescheduleTarget
    if (rescheduleRecord != null) {
        RescheduleFollowUpDialog(
            record = rescheduleRecord,
            onDismiss = { viewModel.dismissRescheduleDialog() },
            onConfirm = { newDate, newTime, note ->
                viewModel.submitRescheduleFollowUp(rescheduleRecord, newDate, newTime, note)
            }
        )
    }

    val outcomeRecord = followUpOutcomeTarget
    if (outcomeRecord != null) {
        FollowUpOutcomeDialog(
            record = outcomeRecord,
            branches = sharedState.settings.branches,
            onDismiss = { viewModel.dismissFollowUpOutcomeDialog() },
            onAppointmentWillCome = { mode, branch, date, time, note ->
                viewModel.submitFollowUpAsAppointment(outcomeRecord, mode, branch, date, time, note)
            },
            onNotInterested = { note ->
                viewModel.submitFollowUpNotInterested(outcomeRecord, note)
            },
            onNoAnswer = { needFollowBack, followBackDate, note ->
                viewModel.submitFollowUpNoAnswer(outcomeRecord, needFollowBack, followBackDate, note)
            }
        )
    }

    val editingRecord = editTarget
    if (editingRecord != null) {
        val canViewPhoto = SummaryReportCalculator.canUserAccessRecord(
            record = editingRecord,
            session = authSession,
            accessControl = sharedState.accessControl
        )
        RecordEditDialog(
            record = editingRecord,
            webSettings = sharedState.settings,
            customFieldsConfig = sharedState.customFieldsConfig,
            canViewSlipPhoto = canViewPhoto,
            onViewSlipPhoto = { viewModel.openSlipPhotoViewer(editingRecord) },
            onDismiss = { viewModel.dismissEditRecord() },
            onOpenCloseDeal = {
                viewModel.dismissEditRecord()
                viewModel.openCloseDeal(editingRecord)
            },
            canDelete = authSession.isAdmin,
            onDelete = {
                viewModel.dismissEditRecord()
                viewModel.deleteRecord(editingRecord)
            },
            onSave = { name, phone, company, location, callType, status, branch, apptDate, apptTime, note, detailsShared, followUpDone, customVals, manualRegular ->
                viewModel.submitRecordEdit(
                    record = editingRecord,
                    customerName = name,
                    phone = phone,
                    company = company,
                    location = location,
                    callType = callType,
                    status = status,
                    branch = branch,
                    apptDate = apptDate,
                    apptTime = apptTime,
                    note = note,
                    detailsShared = detailsShared,
                    followUpDone = followUpDone,
                    customValues = customVals,
                    manualRegular = manualRegular
                )
            }
        )
    }

    RecordSlipPhotoDialog(
        state = slipPhotoViewer,
        onDismiss = { viewModel.closeSlipPhotoViewer() }
    )

    if (showSyncErrorDetail) {
        val errText = syncStatus.errorMessage ?: "Unknown sync error"
        val isAuthError = errText.contains("401") || errText.contains("403")
        AlertDialog(
            onDismissRequest = { showSyncErrorDetail = false },
            title = { Text("Sync Error Details") },
            text = {
                Text(errText)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSyncErrorDetail = false
                        if (isAuthError) {
                            viewModel.openSettings()
                        } else {
                            viewModel.syncNow(showToast = true)
                        }
                    }
                ) {
                    Text(if (isAuthError) "Open Settings" else "Retry Now")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showSyncErrorDetail = false
                        if (isAuthError) {
                            viewModel.syncNow(showToast = true)
                        }
                    }
                ) {
                    Text(if (isAuthError) "Retry Now" else "Close")
                }
            }
        )
    }

    if (showUpdateDialog) {
        AppUpdateDialog(
            updateState = updateState,
            onDismiss = { viewModel.dismissUpdateDialog() },
            onDownloadAndInstall = { release -> viewModel.downloadAndInstallUpdate(release) },
            onInstallReadyApk = { release, path -> viewModel.installDownloadedUpdate(release, path) },
            onOpenInstallPermission = {
                AppUpdateManager.openInstallUnknownAppsSettings(viewModel.getApplication())
            },
            onUninstallForCleanUpdate = {
                viewModel.uninstallForCleanUpdate()
            },
            onShareOrSaveApk = { apkPath ->
                viewModel.shareOrSaveUpdateApk(apkPath)
            }
        )
    }

        CelebrationOverlay(
            visible = celebrationCustomer != null,
            customerName = celebrationCustomer.orEmpty(),
            amountLabel = celebrationAmount,
            onFinished = {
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
