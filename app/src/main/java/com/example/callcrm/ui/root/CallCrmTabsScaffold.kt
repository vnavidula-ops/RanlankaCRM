package com.example.callcrm.ui.root

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.callcrm.model.AppSettingsState
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmSharedState
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.model.PettyCashEntry
import com.example.callcrm.model.SyncStatusState
import com.example.callcrm.model.TeamMemberDailyLog
import com.example.callcrm.model.TeamMemberPresence
import com.example.callcrm.model.TodayTempRecording
import com.example.callcrm.ui.CallCrmViewModel
import com.example.callcrm.ui.MainTab
import com.example.callcrm.ui.PhotoClosedUiState
import com.example.callcrm.ui.components.AmbientGlassBackground
import com.example.callcrm.ui.components.AnimatedBackgroundWatermark
import com.example.callcrm.ui.components.CallCrmTopBar
import com.example.callcrm.ui.components.LuxuryBottomNavBar
import com.example.callcrm.ui.components.LuxuryNavTab
import com.example.callcrm.ui.components.SpeedDialFab
import com.example.callcrm.ui.components.SpeedDialItem
import com.example.callcrm.ui.motion.RanLankaMotion
import com.example.callcrm.ui.motion.rememberReduceMotion
import com.example.callcrm.ui.screens.AddScreen
import com.example.callcrm.ui.screens.QueueScreen
import com.example.callcrm.ui.screens.RecentCallsScreen
import com.example.callcrm.ui.screens.SummaryScreen
import com.example.callcrm.ui.screens.TodayScreen
import com.example.callcrm.util.FormatUtils
import com.example.callcrm.util.SummaryReportCalculator

@Composable
internal fun CallCrmTabsScaffold(
    viewModel: CallCrmViewModel,
    settings: AppSettingsState,
    sharedState: CrmSharedState,
    authSession: AuthSessionState,
    syncStatus: SyncStatusState,
    selectedTab: MainTab,
    roleFilteredRecords: List<CrmRecord>,
    dueFollowUpCount: Int,
    recentCalls: List<DeviceCallLogEntry>,
    bossCalls: List<DeviceCallLogEntry>,
    todayTeamRecordings: List<TodayTempRecording>,
    teamDailyLogs: List<TeamMemberDailyLog>,
    canViewTeamDailyLogs: Boolean,
    isRefreshing: Boolean,
    addScreenMode: Int,
    photoClosedState: PhotoClosedUiState,
    teamPresence: List<TeamMemberPresence>,
    todayPettyCash: List<PettyCashEntry>,
    fabExpanded: Boolean,
    onFabExpandedChange: (Boolean) -> Unit,
    snackbarHostState: SnackbarHostState,
    onShowSyncErrorDetail: () -> Unit,
    onRequestPermissions: () -> Unit
) {
    val reduceMotion = rememberReduceMotion()
    val slideDistancePx = with(LocalDensity.current) { 24.dp.toPx().toInt() }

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
                            onShowSyncErrorDetail()
                        } else {
                            viewModel.syncNow(showToast = true)
                        }
                    },
                    dueFollowUpCount = dueFollowUpCount,
                    onBellClick = {
                        onFabExpandedChange(false)
                        viewModel.selectTab(MainTab.TODAY)
                    }
                )
            },
            bottomBar = {
                LuxuryBottomNavBar(
                    tabs = navTabs,
                    selectedIndex = selectedTab.ordinal,
                    onSelect = { idx ->
                        onFabExpandedChange(false)
                        viewModel.selectTab(MainTab.entries[idx])
                    }
                )
            },
            floatingActionButton = {
                if (selectedTab == MainTab.TODAY || selectedTab == MainTab.QUEUE || selectedTab == MainTab.CALLS) {
                    SpeedDialFab(
                        expanded = fabExpanded,
                        onToggle = { onFabExpandedChange(!fabExpanded) },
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
                            onRequestPermissions = onRequestPermissions,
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
