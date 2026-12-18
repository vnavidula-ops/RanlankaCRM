package com.example.callcrm.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.callcrm.ai.ExtractionUiState
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmWebSettings
import com.example.callcrm.ui.PhotoClosedUiState
import com.example.callcrm.ui.SlipPhotoViewerState
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.GoldBright
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonDark
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.StatusAmber
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.util.FormatUtils
import java.io.File

private fun createTempCameraImageUri(context: Context): Uri {
    val dir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
    val file = File(dir, "slip_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoClosedBusinessPane(
    photoState: PhotoClosedUiState,
    records: List<CrmRecord>,
    pendingRecordIds: Set<String>,
    webSettings: CrmWebSettings,
    accessControl: CrmAccessControlConfig,
    authSession: AuthSessionState,
    onPhotoSelected: (Uri) -> Unit,
    onPrepareCameraUri: () -> Uri = { Uri.EMPTY },
    onCameraCaptureResult: (Boolean, Uri?) -> Unit = { _, _ -> },
    onQuickSnapBitmap: (Bitmap) -> Unit = {},
    onClearPhoto: () -> Unit,
    onExtractDetails: () -> Unit,
    onSaveClosedBusiness: (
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
        onDone: () -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    val activeRole = authSession.effectiveRole
    val allowedCompanies = remember(accessControl, activeRole, webSettings.companies) {
        accessControl.companiesForRole(activeRole)
            .ifEmpty { webSettings.companies }
    }
    val branchOptions = remember(webSettings.branches) {
        (CrmWebSettings.SHOWROOM_BRANCHES + webSettings.branches.map { FormatUtils.normalizeShowroom(it) })
            .filter { it.isNotBlank() }
            .distinct()
    }
    val itemTypeOptions = remember {
        listOf(
            "Gold Jewellery",
            "Broken Jewellery",
            "Coin Buy",
            "Coin Sell",
            "Silver",
            "Watch",
            "Diamond",
            "Gem",
            "Other"
        )
    }
    val purityOptions = remember { listOf("24K", "22K", "21K", "18K", "916", "Silver") }

    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraPermissionMessage by remember { mutableStateOf<String?>(null) }
    var cameraPermissionDenied by remember { mutableStateOf(false) }
    var showFullPreview by remember { mutableStateOf(false) }

    val quickSnapLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            cameraPermissionMessage = null
            cameraPermissionDenied = false
            onQuickSnapBitmap(bitmap)
        } else {
            cameraPermissionMessage = "No photo returned from camera. Try Upload Image from Gallery."
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val fallbackUri = pendingCameraUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
        pendingCameraUriString = null
        cameraPermissionMessage = null
        cameraPermissionDenied = false
        onCameraCaptureResult(success, fallbackUri)
    }

    fun startCameraIntent() {
        runCatching {
            val provided = onPrepareCameraUri()
            val uri = if (provided == Uri.EMPTY) createTempCameraImageUri(context) else provided
            pendingCameraUriString = uri.toString()
            // Grant explicit temporary URI read/write permissions for strict OEM camera apps
            runCatching {
                val captureIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                val resolved = context.packageManager.queryIntentActivities(
                    captureIntent,
                    PackageManager.MATCH_DEFAULT_ONLY
                )
                val flags = Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION
                resolved.forEach { info ->
                    val pkg = info.activityInfo?.packageName ?: return@forEach
                    context.grantUriPermission(pkg, uri, flags)
                }
            }
            cameraLauncher.launch(uri)
        }.onFailure { err ->
            pendingCameraUriString = null
            runCatching {
                quickSnapLauncher.launch(null)
            }.onFailure {
                cameraPermissionMessage = "Unable to open camera (${err.localizedMessage ?: "no camera app"}). Try Upload Image from Gallery."
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraPermissionMessage = null
            cameraPermissionDenied = false
            startCameraIntent()
        } else {
            cameraPermissionDenied = true
            cameraPermissionMessage = "Camera permission denied. Allow Camera in Settings or upload a photo below."
        }
    }

    val getContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            cameraPermissionMessage = null
            cameraPermissionDenied = false
            onPhotoSelected(uri)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            cameraPermissionMessage = null
            cameraPermissionDenied = false
            onPhotoSelected(uri)
        }
    }

    fun launchCameraCapture() {
        val hasCamera = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCamera) {
            cameraPermissionMessage = null
            startCameraIntent()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Review form state (always reviewed & explicitly confirmed by user before saving)
    var customerName by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var company by rememberSaveable { mutableStateOf(allowedCompanies.firstOrNull().orEmpty()) }
    var branch by rememberSaveable { mutableStateOf(branchOptions.firstOrNull().orEmpty().ifBlank { "Nawala" }) }
    LaunchedEffect(allowedCompanies) {
        if (allowedCompanies.isNotEmpty() && (company.isBlank() || company !in allowedCompanies)) {
            company = allowedCompanies.first()
        }
    }
    LaunchedEffect(branchOptions) {
        if (branch.isBlank()) {
            branch = branchOptions.firstOrNull().orEmpty().ifBlank { "Nawala" }
        }
    }
    var itemType by rememberSaveable { mutableStateOf("Gold Jewellery") }
    var jewelleryDetails by rememberSaveable { mutableStateOf("") }
    var weightText by rememberSaveable { mutableStateOf("") }
    var purityKarat by rememberSaveable { mutableStateOf("22K") }
    var pricePerGramText by rememberSaveable { mutableStateOf("") }
    var totalAmountText by rememberSaveable { mutableStateOf("") }
    var manualAmountOverride by rememberSaveable { mutableStateOf(false) }
    var transactionDate by rememberSaveable { mutableStateOf(FormatUtils.todayDate()) }
    var notes by rememberSaveable { mutableStateOf("") }
    var staffMember by rememberSaveable {
        mutableStateOf(
            if (authSession.isAdmin) authSession.adminEmail.substringBefore('@')
            else activeRole.displayName
        )
    }
    var showPreviewCard by rememberSaveable { mutableStateOf(true) }

    fun clearAllFormFields() {
        customerName = ""
        phone = ""
        company = allowedCompanies.firstOrNull().orEmpty()
        branch = branchOptions.firstOrNull().orEmpty().ifBlank { "Nawala" }
        itemType = "Gold Jewellery"
        jewelleryDetails = ""
        weightText = ""
        purityKarat = "22K"
        pricePerGramText = ""
        totalAmountText = ""
        manualAmountOverride = false
        transactionDate = FormatUtils.todayDate()
        notes = ""
    }

    // Populate editable fields whenever AI finishes extraction
    LaunchedEffect(photoState.extractionState) {
        val result = (photoState.extractionState as? ExtractionUiState.Success)?.extracted ?: return@LaunchedEffect
        if (result.customerName.isNotBlank()) customerName = result.customerName
        if (result.phone.isNotBlank()) phone = result.phone
        if (result.company.isNotBlank()) {
            val matchedAllowed = allowedCompanies.firstOrNull { opt ->
                FormatUtils.matchesCompanyEntry(company = result.company, companyFilter = opt) ||
                    opt.contains(result.company, ignoreCase = true)
            }
            if (matchedAllowed != null) company = matchedAllowed
        }
        if (result.branch.isNotBlank()) branch = result.branch
        if (result.itemType.isNotBlank()) itemType = result.itemType
        if (result.jewelleryDetails.isNotBlank()) jewelleryDetails = result.jewelleryDetails
        if (result.weightGrams > 0.0) {
            weightText = if (result.weightGrams % 1.0 == 0.0) {
                result.weightGrams.toLong().toString()
            } else {
                "%.2f".format(result.weightGrams)
            }
        }
        if (result.purityKarat.isNotBlank()) purityKarat = result.purityKarat
        if (result.pricePerGram > 0.0) {
            pricePerGramText = if (result.pricePerGram % 1.0 == 0.0) {
                result.pricePerGram.toLong().toString()
            } else {
                "%.2f".format(result.pricePerGram)
            }
        }
        if (result.totalAmountLkr > 0.0) {
            manualAmountOverride = true
            totalAmountText = if (result.totalAmountLkr % 1.0 == 0.0) {
                result.totalAmountLkr.toLong().toString()
            } else {
                "%.2f".format(result.totalAmountLkr)
            }
        } else {
            manualAmountOverride = false
        }
        if (result.transactionDate.isNotBlank()) transactionDate = result.transactionDate
        val mergedNotes = buildString {
            if (result.notes.isNotBlank()) append(result.notes.trim())
            if (result.nic.isNotBlank() && !result.notes.contains(result.nic, ignoreCase = true)) {
                if (isNotEmpty()) append(" • ")
                append("NIC: ${result.nic}")
            }
        }
        if (mergedNotes.isNotBlank()) notes = mergedNotes
        if (result.staffMember.isNotBlank()) staffMember = result.staffMember
        showPreviewCard = true
    }

    // Auto-calculate Total Amount when Weight and Price/g are edited (unless manually overridden)
    LaunchedEffect(weightText, pricePerGramText) {
        if (!manualAmountOverride) {
            val w = FormatUtils.parseFlexibleDouble(weightText)
            val p = FormatUtils.parseFlexibleDouble(pricePerGramText)
            if (w > 0.0 && p > 0.0) {
                val total = w * p
                totalAmountText = if (total % 1.0 == 0.0) total.toLong().toString() else "%.2f".format(total)
            }
        }
    }

    val parsedWeight = FormatUtils.parseFlexibleDouble(weightText)
    val parsedPricePerGram = FormatUtils.parseFlexibleDouble(pricePerGramText)
    val parsedTotalLkr = FormatUtils.parseFlexibleDouble(totalAmountText)
    val slipSha256 = photoState.preparedPhoto?.sha256Hex.orEmpty()

    val duplicateMatch = remember(records, phone, customerName, transactionDate, parsedTotalLkr, slipSha256) {
        CrmRepository.findDuplicateClosedBusiness(
            records = records,
            phone = phone,
            customerName = customerName,
            transactionDate = transactionDate,
            totalAmountLkr = parsedTotalLkr,
            slipSha256 = slipSha256
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Branded Header Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.linearGradient(
                        listOf(MaroonDark, Color(0xFF1D0D19), Color(0xFF110D14))
                    )
                )
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "📸 PHOTO TO CLOSED BUSINESS",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = GoldBright
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = GoldAccent.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "${activeRole.badgeEmoji} ${activeRole.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = GoldBright,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "Snap a slip, valuation note, or receipt. AI reads details into an editable review form — nothing saves until you confirm.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        }

        // Camera & Upload Controls
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { launchCameraCapture() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("photo_open_camera_button")
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Camera", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = { launchCameraCapture() },
                        border = BorderStroke(1.dp, MaroonPrimary),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("photo_take_photo_button")
                    ) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Take Photo", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = {
                        runCatching {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }.onFailure {
                            runCatching {
                                getContentLauncher.launch("image/*")
                            }.onFailure { err ->
                                cameraPermissionMessage = "Unable to open gallery (${err.localizedMessage ?: "error"})."
                            }
                        }
                    },
                    border = BorderStroke(1.dp, GoldAccent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("photo_upload_image_button")
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = GoldAccent)
                    Spacer(Modifier.width(8.dp))
                    Text("Upload Image from Gallery", fontWeight = FontWeight.SemiBold)
                }

                if (cameraPermissionMessage != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = cameraPermissionMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusAmber
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (cameraPermissionDenied) {
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = Uri.fromParts("package", context.packageName, null)
                                            }
                                            context.startActivity(intent)
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Open App Settings", fontWeight = FontWeight.Bold)
                                }
                            }
                            TextButton(
                                onClick = {
                                    val hasCamera = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasCamera) {
                                        runCatching { quickSnapLauncher.launch(null) }
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("Try Quick Snap", fontWeight = FontWeight.Bold, color = GoldAccent)
                            }
                        }
                    }
                }

                if (photoState.isPreparingPhoto) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "Preparing image preview...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (photoState.photoError != null) {
                    Text(
                        text = photoState.photoError,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusRed
                    )
                }

                val prepared = photoState.preparedPhoto
                if (prepared != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.Black.copy(alpha = 0.04f),
                        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showFullPreview = true }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
                        ) {
                            Image(
                                bitmap = prepared.bitmap.asImageBitmap(),
                                contentDescription = "Selected transaction document preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = GoldBright,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Private • Tap to Zoom",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showFullPreview = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("photo_preview_image_button")
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Preview Image", style = MaterialTheme.typography.labelMedium)
                        }

                        OutlinedButton(
                            onClick = { launchCameraCapture() },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("photo_retake_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retake Photo", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = photoState.extractionState !is ExtractionUiState.Extracting,
                            onClick = onExtractDetails,
                            colors = ButtonDefaults.buttonColors(containerColor = GoldAccent),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("photo_extract_details_button")
                        ) {
                            if (photoState.extractionState is ExtractionUiState.Extracting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.Black
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Extracting Details...", color = Color.Black, fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.Black)
                                Spacer(Modifier.width(8.dp))
                                val extractLabel = when (photoState.extractionState) {
                                    is ExtractionUiState.Success -> "Re-Extract Details"
                                    is ExtractionUiState.Error -> "Retry Extract Details"
                                    else -> "Extract Details"
                                }
                                Text(extractLabel, color = Color.Black, fontWeight = FontWeight.ExtraBold)
                            }
                        }

                        IconButton(
                            onClick = onClearPhoto,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove photo", tint = StatusRed)
                        }
                    }
                }

                when (val ex = photoState.extractionState) {
                    is ExtractionUiState.Success -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StatusGreen.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "✓ Details extracted. Please review, edit, or clear any incorrect fields below before saving.",
                                style = MaterialTheme.typography.labelMedium,
                                color = StatusGreen,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    is ExtractionUiState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StatusRed.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${ex.message} You can still fill the review form manually below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusRed,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    else -> Unit
                }
            }
        }

        // Editable Review Form (always requires explicit confirmation)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Review & Correct Details",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = { clearAllFormFields() }) {
                Text("Clear Form")
            }
        }

        ClearableField(
            value = customerName,
            onValueChange = { customerName = FormatUtils.capitalizeWordsStart(it) },
            label = "Customer Name *",
            capitalization = KeyboardCapitalization.Words
        )

        ClearableField(
            value = phone,
            onValueChange = { phone = it },
            label = "Customer Phone Number",
            keyboardType = KeyboardType.Phone
        )

        CustomerHistoryBanner(
            phone = phone,
            records = records,
            targetDate = transactionDate,
            pendingRecordIds = pendingRecordIds
        )

        DropdownSelector(
            label = "Company Name * (Authorized for ${activeRole.displayName})",
            selected = company,
            options = allowedCompanies,
            onSelect = { company = it }
        )

        Text(
            text = "Branch",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            branchOptions.forEach { b ->
                FilterChip(
                    selected = branch.equals(b, ignoreCase = true),
                    onClick = { branch = b },
                    label = { Text(b) }
                )
            }
        }

        DropdownSelector(
            label = "Item Type",
            selected = itemType,
            options = itemTypeOptions,
            onSelect = { itemType = it }
        )

        ClearableField(
            value = jewelleryDetails,
            onValueChange = { jewelleryDetails = FormatUtils.capitalizeFirst(it) },
            label = "Jewellery Details (e.g. 22K necklace, 2 bangles)",
            capitalization = KeyboardCapitalization.Sentences
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ClearableField(
                value = weightText,
                onValueChange = {
                    weightText = it
                    manualAmountOverride = false
                },
                label = "Weight (g)",
                keyboardType = KeyboardType.Decimal,
                modifier = Modifier.weight(1f)
            )
            ClearableField(
                value = pricePerGramText,
                onValueChange = {
                    pricePerGramText = it
                    manualAmountOverride = false
                },
                label = "Price / g (LKR)",
                keyboardType = KeyboardType.Decimal,
                modifier = Modifier.weight(1f)
            )
        }

        Text(
            text = "Gold Purity / Karat",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            purityOptions.forEach { karat ->
                FilterChip(
                    selected = purityKarat.equals(karat, ignoreCase = true),
                    onClick = { purityKarat = karat },
                    label = { Text(karat) }
                )
            }
        }
        ClearableField(
            value = purityKarat,
            onValueChange = { purityKarat = it.uppercase() },
            label = "Purity / Karat (editable)",
            capitalization = KeyboardCapitalization.Characters
        )

        ClearableField(
            value = totalAmountText,
            onValueChange = {
                totalAmountText = it
                manualAmountOverride = it.isNotBlank()
            },
            label = "Total Amount (LKR) *",
            keyboardType = KeyboardType.Decimal
        )

        DatePickerField(
            label = "Transaction Date *",
            value = transactionDate,
            onValueChange = { transactionDate = FormatUtils.normalizeIsoDate(it).ifBlank { it } }
        )

        ClearableField(
            value = notes,
            onValueChange = { notes = FormatUtils.capitalizeFirst(it) },
            label = "Notes (Receipt No, NIC, Remarks)",
            capitalization = KeyboardCapitalization.Sentences,
            singleLine = false,
            minLines = 2
        )

        ClearableField(
            value = staffMember,
            onValueChange = { staffMember = FormatUtils.capitalizeWordsStart(it) },
            label = "Staff Member",
            capitalization = KeyboardCapitalization.Words
        )

        // Duplicate prevention warning
        if (duplicateMatch != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StatusRed.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = StatusRed)
                    Text(
                        text = "Duplicate Closed Transaction Detected: ${duplicateMatch.customerName.ifBlank { duplicateMatch.phone }} (${FormatUtils.formatLkr(duplicateMatch.dealValue)} on ${duplicateMatch.apptDate.ifBlank { duplicateMatch.callDate }}). Saving is blocked to prevent duplicates.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Final Record Preview before Save
        OutlinedButton(
            onClick = { showPreviewCard = !showPreviewCard },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (showPreviewCard) "Hide Final Record Preview" else "Preview Final Closed Business Record")
        }

        if (showPreviewCard) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaroonDark),
                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "FINAL CLOSED BUSINESS PREVIEW",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = GoldBright
                        )
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(18.dp))
                    }
                    HorizontalDivider(color = GoldAccent.copy(alpha = 0.3f))
                    PreviewLine("Customer", customerName.ifBlank { "—" })
                    PreviewLine("Phone", phone.ifBlank { "—" })
                    PreviewLine("Company / Branch", "${company.ifBlank { "—" }} • ${branch.ifBlank { "—" }}")
                    PreviewLine("Item / Purity", "${itemType.ifBlank { "—" }} • ${purityKarat.ifBlank { "—" }}")
                    PreviewLine("Details", jewelleryDetails.ifBlank { "—" })
                    PreviewLine(
                        "Weight / Rate",
                        "${if (parsedWeight > 0) FormatUtils.formatWeight(parsedWeight) else "—"} @ ${if (parsedPricePerGram > 0) FormatUtils.formatLkr(parsedPricePerGram) else "—"}"
                    )
                    PreviewLine("Total Amount", if (parsedTotalLkr > 0) FormatUtils.formatLkr(parsedTotalLkr) else "LKR 0")
                    PreviewLine("Date / Staff", "${FormatUtils.normalizeIsoDate(transactionDate).ifBlank { transactionDate }} • ${staffMember.ifBlank { activeRole.displayName }}")
                    PreviewLine("Photo Security", if (photoState.preparedPhoto != null) "Private Firebase Storage (Role-Gated)" else "No slip attached")
                }
            }
        }

        if (photoState.saveError != null) {
            Text(
                text = photoState.saveError,
                style = MaterialTheme.typography.bodySmall,
                color = StatusRed
            )
        }

        val missingFields = remember(customerName, phone, company, parsedTotalLkr) {
            buildList {
                if (customerName.isBlank() && phone.isBlank()) add("Customer Name or Phone")
                if (company.isBlank()) add("Company")
                if (parsedTotalLkr <= 0.0) add("Total Amount (> 0)")
            }
        }
        val canSave = !photoState.isSaving &&
            duplicateMatch == null &&
            missingFields.isEmpty()

        if (!photoState.isSaving && duplicateMatch == null && missingFields.isNotEmpty()) {
            Text(
                text = "Required to save: ${missingFields.joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall,
                color = StatusAmber,
                fontWeight = FontWeight.SemiBold
            )
        }

        Button(
            enabled = canSave,
            onClick = {
                onSaveClosedBusiness(
                    customerName,
                    phone,
                    company,
                    branch,
                    itemType,
                    jewelleryDetails,
                    parsedWeight,
                    purityKarat,
                    parsedPricePerGram,
                    parsedTotalLkr,
                    transactionDate,
                    notes,
                    staffMember
                ) {
                    clearAllFormFields()
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("save_photo_closed_business_button")
        ) {
            if (photoState.isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("SAVING CLOSED BUSINESS...", fontWeight = FontWeight.ExtraBold)
            } else {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("🟢 SAVE AS CLOSED BUSINESS", fontWeight = FontWeight.ExtraBold)
            }
        }

        Spacer(Modifier.height(28.dp))
    }

    val preparedPreview = photoState.preparedPhoto
    if (showFullPreview && preparedPreview != null) {
        FullImagePreviewDialog(
            bitmap = preparedPreview.bitmap,
            title = "Slip Photo Preview",
            subtitle = "Verify clarity before AI extraction or saving",
            onDismiss = { showFullPreview = false }
        )
    }
}

@Composable
private fun ClearableField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    singleLine: Boolean = true,
    minLines: Int = 1
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        trailingIcon = if (value.isNotEmpty()) {
            {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Rounded.Clear, contentDescription = "Clear $label")
                }
            }
        } else null,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            capitalization = capitalization
        ),
        textStyle = if (keyboardType == KeyboardType.Phone || keyboardType == KeyboardType.Decimal) {
            MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMono)
        } else {
            MaterialTheme.typography.bodyLarge
        },
        singleLine = singleLine,
        minLines = minLines,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun PreviewLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.68f),
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
fun FullImagePreviewDialog(
    bitmap: android.graphics.Bitmap,
    title: String,
    subtitle: String,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    val transformState = rememberTransformableState { zoomChange, _, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 4f)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color.Black,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = GoldBright
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close preview", tint = Color.White)
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .transformable(state = transformState)
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale
                            )
                    )
                }
            }
        }
    }
}

@Composable
fun RecordSlipPhotoDialog(
    state: SlipPhotoViewerState,
    onDismiss: () -> Unit
) {
    when (state) {
        SlipPhotoViewerState.Closed -> Unit
        is SlipPhotoViewerState.Loading -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Loading Private Slip Photo") },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Text("Verifying company permissions & loading ${state.record.customerName.ifBlank { state.record.id }}...")
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
            )
        }
        is SlipPhotoViewerState.Loaded -> {
            val rec = state.record
            val sub = buildString {
                append(rec.customerName.ifBlank { rec.phone })
                if (rec.company.isNotBlank()) append(" • ${rec.company}")
                if (rec.dealValue > 0.0) append(" • ${FormatUtils.formatLkr(rec.dealValue)}")
            }
            FullImagePreviewDialog(
                bitmap = state.bitmap,
                title = "🔒 Private Transaction Slip",
                subtitle = sub,
                onDismiss = onDismiss
            )
        }
        is SlipPhotoViewerState.Error -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Private Slip Photo Access") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(state.message, color = StatusRed)
                        Text(
                            text = "Company: ${state.record.company.ifBlank { "Unassigned" }} • Branch: ${state.record.branch.ifBlank { "—" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
            )
        }
    }
}
