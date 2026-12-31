package com.example.callcrm.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import com.example.BuildConfig
import com.example.callcrm.CallCrmApplication
import com.example.callcrm.ai.ExtractedClosedDeal
import com.example.callcrm.ai.ExtractionUiState
import com.example.callcrm.ai.PhotoDealExtractor
import com.example.callcrm.ai.PreparedSlipPhoto
import com.example.callcrm.call.CallCaptureBus
import com.example.callcrm.call.CallerIdSuggestionBus
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.data.DeviceCallLogReader
import com.example.callcrm.data.SaveOutcome
import com.example.callcrm.model.AppSettingsState
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.CapturedCall
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmSharedState
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.model.MemberNumber
import com.example.callcrm.model.SyncStatusState
import com.example.callcrm.model.VoipCallLogEntry
import com.example.callcrm.reminders.ReminderScheduler
import com.example.callcrm.service.CallMonitorService
import com.example.callcrm.ui.theme.ThemeMode
import com.example.callcrm.update.ApkCompatibility
import com.example.callcrm.update.AppUpdateManager
import com.example.callcrm.update.AppUpdateState
import com.example.callcrm.update.GitHubReleaseInfo
import com.example.callcrm.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext


internal fun CallCrmViewModel.checkForUpdatesImpl(manual: Boolean = true) {
    if (_updateState.value is AppUpdateState.Checking ||
        _updateState.value is AppUpdateState.Downloading
    ) return
    viewModelScope.launch {
        _updateState.value = AppUpdateState.Checking
        val repo = settings.value.githubRepo
        val result = AppUpdateManager.fetchLatestRelease(repo)
        result.onSuccess { release ->
            if (release == null) {
                _updateState.value = AppUpdateState.UpToDate(BuildConfig.VERSION_NAME)
                if (manual) {
                    _snackbarEvents.tryEmit("No GitHub Releases published yet for $repo")
                }
            } else if (AppUpdateManager.isUpdateAvailable(release)) {
                // Auto-download and launch OS package installer without asking "Update karannada?"
                _showUpdateDialog.value = false
                if (manual) {
                    _snackbarEvents.tryEmit("New update ${release.tagName} found — downloading automatically...")
                }
                downloadAndInstallUpdate(release)
            } else {
                _updateState.value = AppUpdateState.UpToDate(BuildConfig.VERSION_NAME)
                if (manual) {
                    _snackbarEvents.tryEmit("CallCRM is up to date (v${BuildConfig.VERSION_NAME})")
                }
            }
        }.onFailure { err ->
            val msg = err.message ?: "Unable to check updates"
            _updateState.value = if (manual) AppUpdateState.Error(msg) else AppUpdateState.Idle
            if (manual) {
                _snackbarEvents.tryEmit(msg)
            }
        }
    }
}

internal fun CallCrmViewModel.downloadAndInstallUpdateImpl(release: GitHubReleaseInfo) {
    if (_updateState.value is AppUpdateState.Downloading) return
    viewModelScope.launch {
        _updateState.value = AppUpdateState.Downloading(release, 0f)
        val downloadResult = AppUpdateManager.downloadApk(
            context = app,
            release = release,
            onProgress = { pct ->
                _updateState.value = AppUpdateState.Downloading(release, pct)
            }
        )
        downloadResult.onSuccess { apkFile ->
            val path = apkFile.absolutePath
            when (val compat = AppUpdateManager.verifyDownloadedApk(app, path)) {
                is ApkCompatibility.SignatureMismatch -> {
                    val savedName = AppUpdateManager.saveApkToPublicDownloads(
                        context = app,
                        apkFilePath = path,
                        displayName = release.apkFileName
                    )
                    _updateState.value = AppUpdateState.SignatureMismatch(
                        release = release,
                        apkFilePath = path,
                        savedDownloadsName = savedName
                    )
                    _showUpdateDialog.value = true
                }
                is ApkCompatibility.VersionDowngrade -> {
                    val msg = "Downloaded APK build (${compat.incomingCode}) is older than installed (${compat.installedCode}). Push a new build on GitHub first."
                    _updateState.value = AppUpdateState.Error(msg)
                    _snackbarEvents.tryEmit(msg)
                }
                is ApkCompatibility.PackageMismatch -> {
                    val msg = "APK package ID (${compat.incomingPackage}) does not match CallCRM."
                    _updateState.value = AppUpdateState.Error(msg)
                    _snackbarEvents.tryEmit(msg)
                }
                ApkCompatibility.Corrupted -> {
                    val msg = "Downloaded APK file is incomplete. Please try downloading again."
                    _updateState.value = AppUpdateState.Error(msg)
                    _snackbarEvents.tryEmit(msg)
                }
                ApkCompatibility.Compatible -> {
                    if (AppUpdateManager.canInstallPackages(app)) {
                        _updateState.value = AppUpdateState.ReadyToInstall(release, path)
                        _showUpdateDialog.value = false
                        val launched = AppUpdateManager.launchApkInstaller(app, path)
                        if (!launched) {
                            _showUpdateDialog.value = true
                            _snackbarEvents.tryEmit("Tap Install Update to open the Android installer.")
                        }
                    } else {
                        _updateState.value = AppUpdateState.NeedsInstallPermission(release, path)
                        _showUpdateDialog.value = true
                    }
                }
            }
        }.onFailure { err ->
            val msg = err.message ?: "Failed to download APK"
            _updateState.value = AppUpdateState.Error(msg)
            _snackbarEvents.tryEmit(msg)
        }
    }
}

internal fun CallCrmViewModel.installDownloadedUpdateImpl(release: GitHubReleaseInfo, apkFilePath: String) {
    if (!AppUpdateManager.canInstallPackages(app)) {
        _updateState.value = AppUpdateState.NeedsInstallPermission(release, apkFilePath)
        AppUpdateManager.openInstallUnknownAppsSettings(app)
        return
    }
    val launched = AppUpdateManager.launchApkInstaller(app, apkFilePath)
    if (!launched) {
        _snackbarEvents.tryEmit("Could not open APK file. Try downloading again.")
    }
}

internal fun CallCrmViewModel.shareOrSaveUpdateApkImpl(apkFilePath: String) {
    if (!AppUpdateManager.shareOrSaveApk(app, apkFilePath)) {
        _snackbarEvents.tryEmit("Could not export APK file.")
    }
}

internal fun CallCrmViewModel.uninstallForCleanUpdateImpl() {
    if (!AppUpdateManager.launchUninstallCurrentApp(app)) {
        _snackbarEvents.tryEmit("Open Android Settings -> Apps -> CallCRM -> Uninstall.")
    }
}

