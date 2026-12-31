package com.example.callcrm.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneCallback
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.callcrm.ai.PhotoDealExtractor
import com.example.callcrm.ai.PreparedSlipPhoto
import com.example.callcrm.data.CallRecordingScanner
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.model.CallRecordingFile
import com.example.callcrm.model.CapturedCall
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmWebSettings
import com.example.callcrm.model.CustomFieldConfig
import com.example.callcrm.model.CustomFieldTarget
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.model.LeadSourceItem
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.StatusAmber
import com.example.callcrm.ui.theme.StatusBlue
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.util.CustomerIntelligence
import com.example.callcrm.util.CustomerMetaKeys
import com.example.callcrm.util.DefaultLeadSources
import com.example.callcrm.util.FormatUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CloseDealDialog(
    record: CrmRecord,
    customFieldsConfig: List<CustomFieldConfig>,
    availableCompanies: List<String> = CrmWebSettings.DEFAULT_COMPANIES,
    availableBranches: List<String> = CrmWebSettings.SHOWROOM_BRANCHES,
    onDismiss: () -> Unit,
    onConfirm: (
        nic: String,
        showroom: String,
        weightGrams: Double,
        ratePerGram: Double,
        dealValue: Double,
        note: String,
        customValues: Map<String, String>
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val branchOptions = remember(availableBranches) {
        (CrmWebSettings.SHOWROOM_BRANCHES + availableBranches.map { FormatUtils.normalizeShowroom(it) })
            .filter { it.isNotBlank() }
            .distinct()
    }

    var nic by remember(record) { mutableStateOf(record.nic) }
    var showroom by remember(record) {
        mutableStateOf(record.showroom.ifBlank { branchOptions.firstOrNull().orEmpty().ifBlank { "Nawala" } })
    }
    var weightText by remember(record) {
        mutableStateOf(if (record.weightGrams > 0) record.weightGrams.toString() else "")
    }
    var rateText by remember(record) {
        mutableStateOf(if (record.ratePerGram > 0) record.ratePerGram.toString() else "")
    }
    var dealValueText by remember(record) {
        mutableStateOf(if (record.dealValue > 0) record.dealValue.toLong().toString() else "")
    }
    var manualValueEdited by remember { mutableStateOf(false) }
    var note by remember(record) { mutableStateOf(FormatUtils.capitalizeFirst(record.note)) }
    val customValues = remember(record) {
        mutableStateMapOf<String, String>().apply {
            putAll(record.customValues)
        }
    }

    var pendingCaptureUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var isScanningSlip by remember { mutableStateOf(false) }
    var scanStatusMessage by remember { mutableStateOf<String?>(null) }
    var scanErrorMessage by remember { mutableStateOf<String?>(null) }
    var cameraPermissionDenied by remember { mutableStateOf(false) }

    fun applyExtractedSlip(prepared: PreparedSlipPhoto) {
        scope.launch {
            isScanningSlip = true
            scanErrorMessage = null
            scanStatusMessage = "Reading slip details with AI..."
            try {
                val extracted = PhotoDealExtractor.extractFromPreparedPhoto(
                    prepared = prepared,
                    availableCompanies = availableCompanies.ifEmpty { CrmWebSettings.DEFAULT_COMPANIES },
                    availableBranches = branchOptions
                )
                if (extracted.nic.isNotBlank()) nic = extracted.nic
                if (extracted.branch.isNotBlank()) showroom = extracted.branch
                if (extracted.weightGrams > 0.0) {
                    weightText = if (extracted.weightGrams % 1.0 == 0.0) {
                        extracted.weightGrams.toLong().toString()
                    } else {
                        "%.2f".format(extracted.weightGrams)
                    }
                }
                if (extracted.pricePerGram > 0.0) {
                    rateText = if (extracted.pricePerGram % 1.0 == 0.0) {
                        extracted.pricePerGram.toLong().toString()
                    } else {
                        "%.2f".format(extracted.pricePerGram)
                    }
                }
                if (extracted.totalAmountLkr > 0.0) {
                    manualValueEdited = true
                    dealValueText = if (extracted.totalAmountLkr % 1.0 == 0.0) {
                        extracted.totalAmountLkr.toLong().toString()
                    } else {
                        "%.2f".format(extracted.totalAmountLkr)
                    }
                } else {
                    manualValueEdited = false
                }
                val noteAddition = buildList {
                    if (extracted.jewelleryDetails.isNotBlank()) add(extracted.jewelleryDetails)
                    if (extracted.purityKarat.isNotBlank()) add(extracted.purityKarat)
                    if (extracted.notes.isNotBlank()) add(extracted.notes)
                }.joinToString(" • ")
                if (noteAddition.isNotBlank()) {
                    note = if (note.isBlank()) {
                        noteAddition
                    } else if (!note.contains(noteAddition, ignoreCase = true)) {
                        "$note • $noteAddition"
                    } else {
                        note
                    }
                }
                scanStatusMessage = "✓ Details filled from photo — review before saving."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                scanStatusMessage = null
                scanErrorMessage = PhotoDealExtractor.toUserFriendlyErrorMessage(e)
            } finally {
                isScanningSlip = false
            }
        }
    }

    fun processSlipUri(uri: Uri) {
        scope.launch {
            isScanningSlip = true
            scanErrorMessage = null
            scanStatusMessage = "Preparing slip image..."
            val prepared = runCatching { PhotoDealExtractor.preparePhoto(context, uri) }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    isScanningSlip = false
                    scanStatusMessage = null
                    scanErrorMessage = err.message ?: "Unable to read photo. Try Gallery or retake."
                }.getOrNull() ?: return@launch
            applyExtractedSlip(prepared)
        }
    }

    fun processSlipBitmap(bitmap: Bitmap) {
        scope.launch {
            isScanningSlip = true
            scanErrorMessage = null
            scanStatusMessage = "Preparing captured photo..."
            val prepared = runCatching { PhotoDealExtractor.prepareBitmap(bitmap) }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    isScanningSlip = false
                    scanStatusMessage = null
                    scanErrorMessage = err.message ?: "Unable to process captured photo."
                }.getOrNull() ?: return@launch
            applyExtractedSlip(prepared)
        }
    }

    val quickSnapLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            cameraPermissionDenied = false
            processSlipBitmap(bitmap)
        } else {
            scanErrorMessage = "No photo captured. You can pick one from Gallery."
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val savedUri = pendingCaptureUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
        pendingCaptureUriString = null
        cameraPermissionDenied = false
        if (success && savedUri != null) {
            processSlipUri(savedUri)
        } else if (savedUri != null) {
            // Some OEM cameras return false even after writing bytes
            val hasBytes = runCatching {
                context.contentResolver.openInputStream(savedUri)?.use { it.read() != -1 } == true
            }.getOrDefault(false)
            if (hasBytes) {
                processSlipUri(savedUri)
            }
        }
    }

    fun startCloseDealCamera() {
        runCatching {
            val dir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
            val file = File(dir, "close_slip_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCaptureUriString = uri.toString()
            runCatching {
                val resolved = context.packageManager.queryIntentActivities(
                    Intent(MediaStore.ACTION_IMAGE_CAPTURE),
                    PackageManager.MATCH_DEFAULT_ONLY
                )
                val flags = Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION
                resolved.forEach { info ->
                    val pkg = info.activityInfo?.packageName ?: return@forEach
                    context.grantUriPermission(pkg, uri, flags)
                }
            }
            takePictureLauncher.launch(uri)
        }.onFailure {
            pendingCaptureUriString = null
            runCatching { quickSnapLauncher.launch(null) }.onFailure { err ->
                scanErrorMessage = "Unable to open camera (${err.localizedMessage ?: "error"}). Try Gallery."
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraPermissionDenied = false
            scanErrorMessage = null
            startCloseDealCamera()
        } else {
            cameraPermissionDenied = true
            scanErrorMessage = "Camera permission denied. Allow Camera in Settings or choose from Gallery."
        }
    }

    val getContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            cameraPermissionDenied = false
            processSlipUri(uri)
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            cameraPermissionDenied = false
            processSlipUri(uri)
        }
    }

    LaunchedEffect(weightText, rateText) {
        if (!manualValueEdited) {
            val w = FormatUtils.parseFlexibleDouble(weightText)
            val r = FormatUtils.parseFlexibleDouble(rateText)
            if (w > 0 && r > 0) {
                val calc = w * r
                dealValueText = if (calc % 1.0 == 0.0) calc.toLong().toString() else "%.2f".format(calc)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("💰 Close Deal • ${record.customerName.ifBlank { record.phone }}")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Compact Camera / Gallery AI Slip Scan bar
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = GoldAccent.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "📸 Scan Slip (Auto-Fill Details)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                enabled = !isScanningSlip,
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        startCloseDealCamera()
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("close_deal_camera_button")
                            ) {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Camera", maxLines = 1)
                            }
                            OutlinedButton(
                                enabled = !isScanningSlip,
                                onClick = {
                                    runCatching {
                                        pickPhotoLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }.onFailure {
                                        runCatching { getContentLauncher.launch("image/*") }.onFailure { err ->
                                            scanErrorMessage = "Unable to open gallery (${err.localizedMessage ?: "error"})."
                                        }
                                    }
                                },
                                border = BorderStroke(1.dp, GoldAccent),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("close_deal_gallery_button")
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Gallery", maxLines = 1)
                            }
                        }
                        if (isScanningSlip) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        if (scanStatusMessage != null) {
                            Text(
                                text = scanStatusMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (scanStatusMessage?.startsWith("✓") == true) StatusGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (scanErrorMessage != null) {
                            Text(
                                text = scanErrorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusRed
                            )
                            if (cameraPermissionDenied) {
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = Uri.fromParts("package", context.packageName, null)
                                            }
                                            context.startActivity(intent)
                                        }
                                    }
                                ) {
                                    Text("Open App Settings")
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = nic,
                    onValueChange = { nic = it.uppercase() },
                    label = { Text("NIC Number") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Showroom", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    branchOptions.forEach { sr ->
                        FilterChip(
                            selected = showroom.equals(sr, ignoreCase = true),
                            onClick = { showroom = sr },
                            label = { Text(sr) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = weightText,
                        onValueChange = {
                            weightText = it
                            manualValueEdited = false
                        },
                        label = { Text("Weight (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = {
                            rateText = it
                            manualValueEdited = false
                        },
                        label = { Text("Rate / g") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = dealValueText,
                    onValueChange = {
                        dealValueText = it
                        manualValueEdited = true
                    },
                    label = { Text("Total Deal Value (LKR)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = FormatUtils.capitalizeFirst(it) },
                    label = { Text("Deal Note") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                CustomFieldsSection(
                    configs = customFieldsConfig,
                    targetForm = CustomFieldTarget.CLOSE_DEAL_FORM,
                    values = customValues,
                    onValueChange = { k, v -> customValues[k] = v }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        nic,
                        showroom,
                        FormatUtils.parseFlexibleDouble(weightText),
                        FormatUtils.parseFlexibleDouble(rateText),
                        FormatUtils.parseFlexibleDouble(dealValueText),
                        note,
                        customValues.toMap()
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                modifier = Modifier.testTag("confirm_close_deal_button")
            ) {
                Text("Closed Business")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

