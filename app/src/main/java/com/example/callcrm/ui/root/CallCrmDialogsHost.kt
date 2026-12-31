package com.example.callcrm.ui.root

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.callcrm.model.AppSettingsState
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.CapturedCall
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmSharedState
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.model.SyncStatusState
import com.example.callcrm.ui.CallCrmViewModel
import com.example.callcrm.ui.SlipPhotoViewerState
import com.example.callcrm.ui.components.AppUpdateDialog
import com.example.callcrm.ui.components.CancelAppointmentDialog
import com.example.callcrm.ui.components.CelebrationOverlay
import com.example.callcrm.ui.components.CloseDealDialog
import com.example.callcrm.ui.components.FollowUpOutcomeDialog
import com.example.callcrm.ui.components.NotVisitedNoAnswerDialog
import com.example.callcrm.ui.components.QuickCallEntryBottomSheet
import com.example.callcrm.ui.components.RecordEditDialog
import com.example.callcrm.ui.components.RecordSlipPhotoDialog
import com.example.callcrm.ui.components.RescheduleFollowUpDialog
import com.example.callcrm.ui.components.VisitedOnlyReasonDialog
import com.example.callcrm.update.AppUpdateManager
import com.example.callcrm.update.AppUpdateState
import com.example.callcrm.util.FormatUtils
import com.example.callcrm.util.SummaryReportCalculator

@Composable
internal fun CallCrmDialogsHost(
    viewModel: CallCrmViewModel,
    settings: AppSettingsState,
    sharedState: CrmSharedState,
    authSession: AuthSessionState,
    syncStatus: SyncStatusState,
    recentCalls: List<DeviceCallLogEntry>,
    pendingCapturedCall: CapturedCall?,
    closeDealTarget: CrmRecord?,
    cancelTarget: CrmRecord?,
    notVisitedTarget: CrmRecord?,
    visitedOnlyTarget: CrmRecord?,
    rescheduleTarget: CrmRecord?,
    followUpOutcomeTarget: CrmRecord?,
    editTarget: CrmRecord?,
    slipPhotoViewer: SlipPhotoViewerState,
    showSyncErrorDetail: Boolean,
    onDismissSyncErrorDetail: () -> Unit,
    updateState: AppUpdateState,
    showUpdateDialog: Boolean,
    celebrationCustomer: String?,
    celebrationAmount: String,
    onDealCelebration: (customerName: String, amountLabel: String) -> Unit,
    onCelebrationFinished: () -> Unit
) {
    val appContext = LocalContext.current.applicationContext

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
                onDealCelebration(
                    dealRecord.customerName,
                    if (value > 0.0) FormatUtils.formatLkr(value) else ""
                )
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
        SyncErrorDialog(
            errorMessage = syncStatus.errorMessage ?: "Unknown sync error",
            onRetryNow = {
                onDismissSyncErrorDetail()
                viewModel.syncNow(showToast = true)
            },
            onOpenSettings = {
                onDismissSyncErrorDetail()
                viewModel.openSettings()
            },
            onDismiss = onDismissSyncErrorDetail
        )
    }

    if (showUpdateDialog) {
        AppUpdateDialog(
            updateState = updateState,
            onDismiss = { viewModel.dismissUpdateDialog() },
            onDownloadAndInstall = { release -> viewModel.downloadAndInstallUpdate(release) },
            onInstallReadyApk = { release, path -> viewModel.installDownloadedUpdate(release, path) },
            onOpenInstallPermission = {
                AppUpdateManager.openInstallUnknownAppsSettings(appContext)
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
        onFinished = onCelebrationFinished
    )
}
