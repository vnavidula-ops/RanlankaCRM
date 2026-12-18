package com.example.callcrm.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.material.icons.rounded.AddIcCall
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmWebSettings
import com.example.callcrm.model.CustomFieldConfig
import com.example.callcrm.model.CustomFieldTarget
import com.example.callcrm.ui.PhotoClosedUiState
import com.example.callcrm.ui.components.CustomFieldsSection
import com.example.callcrm.ui.components.CustomerHistoryBanner
import com.example.callcrm.ui.components.DatePickerField
import com.example.callcrm.ui.components.DropdownSelector
import com.example.callcrm.ui.components.PhotoClosedBusinessPane
import com.example.callcrm.ui.components.SearchableLocationField
import com.example.callcrm.ui.components.TimePickerField
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.util.FormatUtils

@Composable
fun AddScreen(
    records: List<CrmRecord>,
    pendingRecordIds: Set<String> = emptySet(),
    webSettings: CrmWebSettings,
    customFieldsConfig: List<CustomFieldConfig>,
    accessControl: CrmAccessControlConfig = CrmAccessControlConfig(),
    authSession: AuthSessionState = AuthSessionState(),
    selectedMode: Int = 0,
    onSelectMode: (Int) -> Unit = {},
    photoState: PhotoClosedUiState = PhotoClosedUiState(),
    onPhotoSelected: (Uri) -> Unit = {},
    onPrepareCameraUri: () -> Uri = { Uri.EMPTY },
    onCameraCaptureResult: (Boolean, Uri?) -> Unit = { _, _ -> },
    onQuickSnapBitmap: (android.graphics.Bitmap) -> Unit = {},
    onClearPhoto: () -> Unit = {},
    onExtractDetails: () -> Unit = {},
    onSavePhotoClosedBusiness: (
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
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onSaveCall: (
        customerName: String,
        phone: String,
        company: String,
        callType: String,
        status: String,
        location: String,
        branch: String,
        apptDate: String,
        apptTime: String,
        callDuration: String,
        note: String,
        detailsShared: Boolean,
        customValues: Map<String, String>,
        onSuccess: () -> Unit
    ) -> Unit,
    onSaveWalkIn: (
        customerName: String,
        phone: String,
        branch: String,
        onSaved: (CrmRecord) -> Unit
    ) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = when (selectedMode) {
                1 -> "🚶 Direct Walk-In"
                2 -> "📸 Photo to Closed Business"
                else -> "➕ Add New Call"
            },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = selectedMode == 0,
                onClick = { onSelectMode(0) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                icon = { Icon(Icons.Rounded.AddIcCall, contentDescription = null) },
                modifier = Modifier.testTag("mode_new_call")
            ) {
                Text("Call", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SegmentedButton(
                selected = selectedMode == 1,
                onClick = { onSelectMode(1) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                icon = { Icon(Icons.Rounded.DirectionsWalk, contentDescription = null) },
                modifier = Modifier.testTag("mode_walk_in")
            ) {
                Text("Walk-In", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SegmentedButton(
                selected = selectedMode == 2,
                onClick = { onSelectMode(2) },
                shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                icon = { Icon(Icons.Rounded.CameraAlt, contentDescription = null) },
                modifier = Modifier.testTag("mode_photo_close")
            ) {
                Text("Photo Close", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Spacer(Modifier.height(12.dp))

        AnimatedContent(targetState = selectedMode, label = "addFormSwitch") { mode ->
            when (mode) {
                0 -> ManualCallForm(
                    records = records,
                    pendingRecordIds = pendingRecordIds,
                    webSettings = webSettings,
                    customFieldsConfig = customFieldsConfig,
                    onSaveCall = onSaveCall
                )
                1 -> DirectWalkInForm(
                    records = records,
                    pendingRecordIds = pendingRecordIds,
                    webSettings = webSettings,
                    onSaveWalkIn = onSaveWalkIn
                )
                else -> PhotoClosedBusinessPane(
                    photoState = photoState,
                    records = records,
                    pendingRecordIds = pendingRecordIds,
                    webSettings = webSettings,
                    accessControl = accessControl,
                    authSession = authSession,
                    onPhotoSelected = onPhotoSelected,
                    onPrepareCameraUri = onPrepareCameraUri,
                    onCameraCaptureResult = onCameraCaptureResult,
                    onQuickSnapBitmap = onQuickSnapBitmap,
                    onClearPhoto = onClearPhoto,
                    onExtractDetails = onExtractDetails,
                    onSaveClosedBusiness = onSavePhotoClosedBusiness
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualCallForm(
    records: List<CrmRecord>,
    pendingRecordIds: Set<String> = emptySet(),
    webSettings: CrmWebSettings,
    customFieldsConfig: List<CustomFieldConfig>,
    onSaveCall: (
        customerName: String,
        phone: String,
        company: String,
        callType: String,
        status: String,
        location: String,
        branch: String,
        apptDate: String,
        apptTime: String,
        callDuration: String,
        note: String,
        detailsShared: Boolean,
        customValues: Map<String, String>,
        onSuccess: () -> Unit
    ) -> Unit
) {
    val callTypeOptions = CrmWebSettings.CALL_TYPES
    val showroomOptions = remember(webSettings.branches) {
        (CrmWebSettings.SHOWROOM_BRANCHES + webSettings.branches.map { FormatUtils.normalizeShowroom(it) })
            .filter { it.isNotBlank() }
            .distinct()
    }

    var customerName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var company by remember(webSettings) {
        mutableStateOf(webSettings.companies.firstOrNull().orEmpty())
    }
    var callType by remember {
        mutableStateOf(callTypeOptions.first())
    }
    var bookAppointment by remember { mutableStateOf(false) }
    var appointmentMode by remember { mutableStateOf("Appointment") } // "Appointment" or "Will Come"
    var markForFollowUp by remember { mutableStateOf(false) }
    var location by remember { mutableStateOf("") }
    var branch by remember(showroomOptions) {
        mutableStateOf(showroomOptions.firstOrNull().orEmpty().ifBlank { "Nawala" })
    }
    var apptDate by remember { mutableStateOf(FormatUtils.todayDate()) }
    var apptTime by remember { mutableStateOf(FormatUtils.currentTimeHm()) }
    var callDuration by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var detailsShared by remember { mutableStateOf(false) }
    val customValues = remember { mutableStateMapOf<String, String>() }

    val isPositivePriceType = callType.equals("Positive / Price asking", ignoreCase = true)
    val isAppointmentType = callType.equals("Appointment", ignoreCase = true) ||
        (isPositivePriceType && bookAppointment)

    val derivedCallType = when {
        isAppointmentType -> "Appointment"
        isPositivePriceType && markForFollowUp -> "Positive"
        isPositivePriceType -> "Price asking"
        else -> callType
    }
    val derivedStatus = when {
        isAppointmentType -> appointmentMode
        isPositivePriceType && markForFollowUp -> "Positive"
        isPositivePriceType -> "Price asking"
        markForFollowUp -> "Follow-Up"
        else -> callType
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = customerName,
            onValueChange = { customerName = FormatUtils.capitalizeWordsStart(it) },
            label = { Text("Customer Name") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("Phone Number *") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMono),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        CustomerHistoryBanner(
            phone = phone,
            records = records,
            pendingRecordIds = pendingRecordIds
        )

        DropdownSelector(
            label = "Company Name",
            selected = company,
            options = webSettings.companies,
            onSelect = { company = it }
        )

        DropdownSelector(
            label = "Call Type",
            selected = callType,
            options = callTypeOptions,
            onSelect = { chosen ->
                callType = chosen
                if (chosen.equals("Appointment", ignoreCase = true)) {
                    bookAppointment = true
                    markForFollowUp = false
                } else {
                    bookAppointment = false
                    markForFollowUp = false
                }
            }
        )

        if (isPositivePriceType) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Book Appointment / Will Come", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        text = "Record showroom visit (Nawala / Mount Lavinia)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = bookAppointment,
                    onCheckedChange = { checked ->
                        bookAppointment = checked
                        if (checked) markForFollowUp = false
                    }
                )
            }
        }

        if (isAppointmentType) {
            Text(
                text = "Appointment or Will Come?",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = appointmentMode == "Appointment",
                    onClick = { appointmentMode = "Appointment" },
                    label = { Text("Appointment") },
                    modifier = Modifier.testTag("add_chip_appointment")
                )
                FilterChip(
                    selected = appointmentMode == "Will Come",
                    onClick = { appointmentMode = "Will Come" },
                    label = { Text("Will Come") },
                    modifier = Modifier.testTag("add_chip_will_come")
                )
            }

            Text(
                text = "Showroom / Branch",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                showroomOptions.forEach { sr ->
                    FilterChip(
                        selected = branch.equals(sr, ignoreCase = true),
                        onClick = { branch = sr },
                        label = { Text(sr) }
                    )
                }
            }

            DatePickerField(
                label = if (appointmentMode == "Will Come") "Will Come Date" else "Appointment Date",
                value = apptDate,
                onValueChange = { apptDate = it }
            )
            TimePickerField(
                label = if (appointmentMode == "Will Come") "Will Come Time" else "Appointment Time",
                value = apptTime,
                onValueChange = { apptTime = it }
            )

            OutlinedTextField(
                value = callDuration,
                onValueChange = { callDuration = it },
                label = { Text("Duration (e.g. 2m 10s)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = if (isPositivePriceType) "Add to Follow-Ups (Positive)" else "Mark for Follow-Up",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Off by default so non-follow-up calls won't clutter Follow-Ups",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = markForFollowUp,
                    onCheckedChange = { markForFollowUp = it },
                    modifier = Modifier.testTag("add_manual_followup_switch")
                )
            }

            if (markForFollowUp) {
                DatePickerField(
                    label = "Follow-Up Date",
                    value = apptDate,
                    onValueChange = { apptDate = it }
                )
            }

            SearchableLocationField(
                value = location,
                onValueChange = { location = it }
            )

            OutlinedTextField(
                value = callDuration,
                onValueChange = { callDuration = it },
                label = { Text("Duration (optional, e.g. 2m 10s)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Details Shared", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = detailsShared, onCheckedChange = { detailsShared = it })
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = FormatUtils.capitalizeFirst(it) },
                label = { Text("Note") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                minLines = 2,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            CustomFieldsSection(
                configs = customFieldsConfig,
                targetForm = CustomFieldTarget.CALL_ENTRY,
                values = customValues,
                onValueChange = { k, v -> customValues[k] = v }
            )
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = buildString {
                    append("Auto Status: $derivedStatus")
                    if (isAppointmentType && branch.isNotBlank()) append(" • $branch")
                    if (!isAppointmentType && !markForFollowUp) append(" (No follow-up clutter)")
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        Button(
            onClick = {
                val finalCustomValues = customValues.toMutableMap()
                if (markForFollowUp && !isAppointmentType) {
                    finalCustomValues["manualFollowUp"] = "true"
                } else {
                    finalCustomValues.remove("manualFollowUp")
                }
                onSaveCall(
                    customerName,
                    phone,
                    company,
                    derivedCallType,
                    derivedStatus,
                    if (isAppointmentType) "" else location,
                    if (isAppointmentType) branch else "",
                    if (isAppointmentType || markForFollowUp) apptDate else "",
                    if (isAppointmentType) apptTime else "",
                    callDuration,
                    if (isAppointmentType) "" else note,
                    if (isAppointmentType) false else detailsShared,
                    finalCustomValues.toMap()
                ) {
                    customerName = ""
                    phone = ""
                    bookAppointment = false
                    appointmentMode = "Appointment"
                    markForFollowUp = false
                    location = ""
                    callDuration = ""
                    note = ""
                    detailsShared = false
                    customValues.clear()
                }
            },
            enabled = phone.isNotBlank() || customerName.isNotBlank(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("save_manual_call_button")
        ) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null)
            Text("  Save Call to CRM", fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun DirectWalkInForm(
    records: List<CrmRecord>,
    pendingRecordIds: Set<String> = emptySet(),
    webSettings: CrmWebSettings,
    onSaveWalkIn: (
        customerName: String,
        phone: String,
        branch: String,
        onSaved: (CrmRecord) -> Unit
    ) -> Unit
) {
    var branch by remember(webSettings) {
        mutableStateOf(webSettings.branches.firstOrNull().orEmpty())
    }
    var customerName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Company Name locked ONLY to Ranlanka for Direct Walk-In
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Storefront,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "Company Name",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "Ranlanka",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        DropdownSelector(
            label = "Branch / Location",
            selected = branch,
            options = webSettings.branches,
            onSelect = { branch = it }
        )

        OutlinedTextField(
            value = customerName,
            onValueChange = { customerName = FormatUtils.capitalizeWordsStart(it) },
            label = { Text("Customer Name *") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("Phone Number") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMono),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        CustomerHistoryBanner(
            phone = phone,
            records = records,
            pendingRecordIds = pendingRecordIds
        )

        Button(
            onClick = {
                onSaveWalkIn(
                    customerName,
                    phone,
                    branch
                ) {
                    customerName = ""
                    phone = ""
                }
            },
            enabled = customerName.isNotBlank() || phone.isNotBlank(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("save_walkin_button")
        ) {
            Icon(Icons.Rounded.DirectionsWalk, contentDescription = null)
            Text(
                text = "  Save Walk-In to Queue",
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}
