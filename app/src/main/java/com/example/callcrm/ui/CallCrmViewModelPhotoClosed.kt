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


internal fun CallCrmViewModel.prepareCameraCaptureUriImpl(): Uri {
    val dir = java.io.File(app.cacheDir, "camera_captures").apply { mkdirs() }
    val file = java.io.File(dir, "slip_${System.currentTimeMillis()}.jpg")
    val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
    val prefs = app.getSharedPreferences("callcrm_camera_state", Context.MODE_PRIVATE)
    prefs.edit()
        .putString("pending_uri", uri.toString())
        .putString("pending_path", file.absolutePath)
        .commit()
    return uri
}

internal fun CallCrmViewModel.handleCameraCaptureResultImpl(success: Boolean, fallbackUri: Uri? = null) {
    val prefs = app.getSharedPreferences("callcrm_camera_state", Context.MODE_PRIVATE)
    val uriString = prefs.getString("pending_uri", null)
    val filePath = prefs.getString("pending_path", null)
    prefs.edit().remove("pending_uri").remove("pending_path").apply()

    val uri = uriString?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: fallbackUri
    val hasCapturedBytes = !filePath.isNullOrBlank() &&
        java.io.File(filePath).let { it.exists() && it.length() > 512L }

    if (uri != null && (success || hasCapturedBytes)) {
        onPhotoSelected(uri, autoExtract = true)
    } else if (success) {
        _photoClosedState.value = _photoClosedState.value.copy(
            isPreparingPhoto = false,
            photoError = "Camera returned without a readable photo file. Please try Quick Snap or Upload Image."
        )
    }
}

internal fun CallCrmViewModel.onQuickSnapBitmapImpl(bitmap: android.graphics.Bitmap, autoExtract: Boolean = true) {
    extractJob?.cancel()
    viewModelScope.launch {
        _photoClosedState.value = PhotoClosedUiState(
            isPreparingPhoto = true,
            extractionState = ExtractionUiState.Idle
        )
        val res = runCatching { PhotoDealExtractor.prepareBitmap(bitmap) }
        res.onSuccess { prepared ->
            _photoClosedState.value = PhotoClosedUiState(
                preparedPhoto = prepared,
                isPreparingPhoto = false,
                extractionState = ExtractionUiState.Idle
            )
            if (autoExtract) {
                extractDetailsFromSelectedPhoto()
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
            val msg = err.message ?: "Unable to process captured photo"
            _photoClosedState.value = PhotoClosedUiState(
                isPreparingPhoto = false,
                photoError = msg
            )
            _snackbarEvents.tryEmit(msg)
        }
    }
}

internal fun CallCrmViewModel.onPhotoSelectedImpl(uri: Uri, autoExtract: Boolean = true) {
    extractJob?.cancel()
    viewModelScope.launch {
        _photoClosedState.value = PhotoClosedUiState(
            selectedPhotoUri = uri,
            isPreparingPhoto = true,
            extractionState = ExtractionUiState.Idle
        )
        val res = runCatching {
            PhotoDealExtractor.preparePhoto(app, uri)
        }
        res.onSuccess { prepared ->
            _photoClosedState.value = PhotoClosedUiState(
                selectedPhotoUri = uri,
                preparedPhoto = prepared,
                isPreparingPhoto = false,
                extractionState = ExtractionUiState.Idle
            )
            if (autoExtract) {
                extractDetailsFromSelectedPhoto()
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
            Log.e("CallCrmViewModel", "Failed to prepare selected photo", err)
            val msg = err.message ?: "Unable to open image"
            _photoClosedState.value = PhotoClosedUiState(
                selectedPhotoUri = uri,
                isPreparingPhoto = false,
                photoError = msg
            )
            _snackbarEvents.tryEmit(msg)
        }
    }
}

internal fun CallCrmViewModel.clearSelectedPhotoImpl() {
    extractJob?.cancel()
    _photoClosedState.value = PhotoClosedUiState()
}

internal fun CallCrmViewModel.extractDetailsFromSelectedPhotoImpl() {
    val prepared = _photoClosedState.value.preparedPhoto ?: run {
        _snackbarEvents.tryEmit("Select or capture a photo first.")
        return
    }
    if (_photoClosedState.value.extractionState is ExtractionUiState.Extracting) return

    extractJob?.cancel()
    extractJob = viewModelScope.launch {
        _photoClosedState.value = _photoClosedState.value.copy(
            extractionState = ExtractionUiState.Extracting,
            saveError = null
        )
        val state = sharedState.value
        val roleCompanies = state.accessControl.companiesForSession(authSession.value)
            .ifEmpty { state.settings.companies }
        val branches = state.settings.branches.ifEmpty { listOf("Nawala", "Mount Lavinia") }

        try {
            val extracted = PhotoDealExtractor.extractFromPreparedPhoto(
                prepared = prepared,
                availableCompanies = roleCompanies,
                availableBranches = branches
            )
            _photoClosedState.value = _photoClosedState.value.copy(
                extractionState = ExtractionUiState.Success(extracted)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (err: Exception) {
            Log.e("CallCrmViewModel", "AI extraction failed for photo", err)
            val friendly = PhotoDealExtractor.toUserFriendlyErrorMessage(err)
            _photoClosedState.value = _photoClosedState.value.copy(
                extractionState = ExtractionUiState.Error(friendly)
            )
            _snackbarEvents.tryEmit(friendly)
        }
    }
}

internal fun CallCrmViewModel.savePhotoClosedBusinessImpl(
    customerName: String,
    phone: String,
    company: String,
    branch: String,
    itemType: String,
    jewelleryDetails: String,
    weightGrams: Double,
    goldPurity: String,
    pricePerGram: Double,
    totalAmountLkr: Double,
    transactionDate: String,
    notes: String,
    staffMember: String,
    onSaved: (CrmRecord) -> Unit = {}
) {
    if (_photoClosedState.value.isSaving) return
    viewModelScope.launch {
        _photoClosedState.value = _photoClosedState.value.copy(
            isSaving = true,
            saveError = null
        )
        val prepared = _photoClosedState.value.preparedPhoto
        val res = repository.savePhotoClosedBusiness(
            customerName = customerName,
            phone = phone,
            company = company,
            branch = branch,
            itemType = itemType,
            jewelleryDetails = jewelleryDetails,
            weightGrams = weightGrams,
            goldPurity = goldPurity,
            pricePerGram = pricePerGram,
            totalAmountLkr = totalAmountLkr,
            transactionDate = transactionDate,
            notes = notes,
            staffMember = staffMember,
            jpegBytes = prepared?.jpegBytes,
            photoSha256 = prepared?.sha256Hex.orEmpty()
        )
        res.onSuccess { saved ->
            closeDuplicateOpenFollowUps(saved.record)
            _photoClosedState.value = PhotoClosedUiState()
            val msg = when {
                saved.saveOutcome != SaveOutcome.SYNCED ->
                    "Closed Business saved offline — will sync when online"
                saved.slipUploadResult.uploadedToFirebaseStorage ->
                    "Closed Business & private slip photo saved to Firebase!"
                prepared != null ->
                    "Closed Business saved to Firebase! (Slip stored privately on device)"
                else ->
                    "Closed Business saved to Firebase!"
            }
            _snackbarEvents.tryEmit(msg)
            onSaved(saved.record)
        }.onFailure { err ->
            val msg = err.message ?: "Unable to save Closed Business"
            _photoClosedState.value = _photoClosedState.value.copy(
                isSaving = false,
                saveError = msg
            )
            _snackbarEvents.tryEmit(msg)
        }
    }
}

internal fun CallCrmViewModel.openSlipPhotoViewerImpl(record: CrmRecord) {
    viewModelScope.launch {
        _slipPhotoViewer.value = SlipPhotoViewerState.Loading(record)
        val bytesRes = repository.loadAuthorizedRecordPhoto(record)
        bytesRes.onSuccess { bytes ->
            val bmp = withContext(Dispatchers.IO) {
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
            if (bmp != null) {
                _slipPhotoViewer.value = SlipPhotoViewerState.Loaded(record, bmp)
            } else {
                _slipPhotoViewer.value = SlipPhotoViewerState.Error(record, "Unable to decode stored slip image.")
            }
        }.onFailure { err ->
            _slipPhotoViewer.value = SlipPhotoViewerState.Error(
                record,
                err.message ?: "Unable to open private slip photo."
            )
        }
    }
}

internal fun CallCrmViewModel.closeSlipPhotoViewerImpl() {
    _slipPhotoViewer.value = SlipPhotoViewerState.Closed
}

