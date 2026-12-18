package com.example.callcrm.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PhoneCallback
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import com.example.callcrm.model.CapturedCall
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmWebSettings
import com.example.callcrm.model.CustomFieldConfig
import com.example.callcrm.model.CustomFieldTarget
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.StatusBlue
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickCallEntryBottomSheet(
    capturedCall: CapturedCall,
    records: List<CrmRecord> = emptyList(),
    webSettings: CrmWebSettings,
    customFieldsConfig: List<CustomFieldConfig>,
    onDismiss: () -> Unit,
    onSave: (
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
        customValues: Map<String, String>
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val callTypeOptions = remember(webSettings.callTypes) {
        CrmWebSettings.CALL_TYPES
    }
    val showroomOptions = remember(webSettings.branches) {
        (CrmWebSettings.SHOWROOM_BRANCHES + webSettings.branches.map { FormatUtils.normalizeShowroom(it) })
            .filter { it.isNotBlank() }
            .distinct()
    }

    var customerName by remember(capturedCall) {
        mutableStateOf(FormatUtils.capitalizeWordsStart(capturedCall.customerName))
    }
    var phone by remember(capturedCall) { mutableStateOf(capturedCall.phone) }
    var company by remember(capturedCall, webSettings) {
        mutableStateOf(
            FormatUtils.resolveCompanyForSimHint(webSettings.companies, capturedCall.simCompanyHint)
        )
    }
    var callType by remember(capturedCall) {
        mutableStateOf(callTypeOptions.first())
    }
    var bookAppointment by remember(capturedCall) { mutableStateOf(false) }
    var appointmentMode by remember(capturedCall) { mutableStateOf("Appointment") }
    var markForFollowUp by remember(capturedCall) { mutableStateOf(false) }
    var location by remember { mutableStateOf("") }
    var branch by remember(showroomOptions) {
        mutableStateOf(showroomOptions.firstOrNull().orEmpty().ifBlank { "Nawala" })
    }
    var apptDate by remember { mutableStateOf(FormatUtils.todayDate()) }
    var apptTime by remember { mutableStateOf(FormatUtils.currentTimeHm()) }
    var duration by remember(capturedCall) { mutableStateOf(capturedCall.callDuration.ifBlank { "0s" }) }
    var note by remember { mutableStateOf("") }
    var detailsShared by remember { mutableStateOf(false) }
    val customValues = remember(capturedCall) { mutableStateMapOf<String, String>() }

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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhoneCallback,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "📞 Quick Call Capture",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${capturedCall.direction} • ${capturedCall.callDate} ${capturedCall.time} • ${capturedCall.callDuration.ifBlank { "0s" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (capturedCall.simSlot >= 0 && capturedCall.simCompanyHint.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StatusBlue.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SimCard,
                            contentDescription = null,
                            tint = StatusBlue
                        )
                        Text(
                            text = "Detected SIM ${capturedCall.simSlot + 1} -> Auto-selected ${capturedCall.simCompanyHint} (you can change below)",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            OutlinedTextField(
                value = customerName,
                onValueChange = { customerName = FormatUtils.capitalizeWordsStart(it) },
                label = { Text("Customer Name") },
                supportingText = when (capturedCall.nameSource) {
                    "Truecaller" -> ({
                        Text(
                            text = "Auto-suggested via Truecaller",
                            color = StatusBlue,
                            fontWeight = FontWeight.Medium
                        )
                    })
                    "CRM" -> ({
                        Text(
                            text = "Matched from saved CRM history",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    })
                    else -> null
                },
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
                targetDate = capturedCall.callDate.ifBlank { FormatUtils.todayDate() }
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
                        modifier = Modifier.testTag("quick_chip_appointment")
                    )
                    FilterChip(
                        selected = appointmentMode == "Will Come",
                        onClick = { appointmentMode = "Will Come" },
                        label = { Text("Will Come") },
                        modifier = Modifier.testTag("quick_chip_will_come")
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
                    value = duration,
                    onValueChange = { duration = it },
                    label = { Text("Duration") },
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
                        modifier = Modifier.testTag("quick_manual_followup_switch")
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
                    value = duration,
                    onValueChange = { duration = it },
                    label = { Text("Duration") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Details / Location Shared on WhatsApp", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = detailsShared,
                        onCheckedChange = { detailsShared = it }
                    )
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = FormatUtils.capitalizeFirst(it) },
                    label = { Text("Call Note (grams, karat, rate quoted...)") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2,
                    maxLines = 4,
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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Skip")
                }
                Button(
                    onClick = {
                        val finalCustomValues = customValues.toMutableMap()
                        if (markForFollowUp && !isAppointmentType) {
                            finalCustomValues["manualFollowUp"] = "true"
                        } else {
                            finalCustomValues.remove("manualFollowUp")
                        }
                        onSave(
                            customerName,
                            phone,
                            company,
                            derivedCallType,
                            derivedStatus,
                            if (isAppointmentType) "" else location,
                            if (isAppointmentType) branch else "",
                            if (isAppointmentType || markForFollowUp) apptDate else "",
                            if (isAppointmentType) apptTime else "",
                            duration,
                            if (isAppointmentType) "" else note,
                            if (isAppointmentType) false else detailsShared,
                            if (isAppointmentType) emptyMap() else finalCustomValues.toMap()
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.6f)
                        .testTag("quick_save_to_crm_button")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                    Spacer(Modifier.padding(4.dp))
                    Text("Save to CRM")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CloseDealDialog(
    record: CrmRecord,
    customFieldsConfig: List<CustomFieldConfig>,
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
    var nic by remember(record) { mutableStateOf(record.nic) }
    var showroom by remember(record) {
        mutableStateOf(record.showroom.ifBlank { "Nawala" })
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

    LaunchedEffect(weightText, rateText) {
        if (!manualValueEdited) {
            val w = weightText.toDoubleOrNull() ?: 0.0
            val r = rateText.toDoubleOrNull() ?: 0.0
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
                    listOf("Nawala", "Mount Lavinia").forEach { sr ->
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
                        weightText.toDoubleOrNull() ?: 0.0,
                        rateText.toDoubleOrNull() ?: 0.0,
                        dealValueText.toDoubleOrNull() ?: 0.0,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CancelAppointmentDialog(
    record: CrmRecord,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    val presets = listOf(
        "Not arrived",
        "No answer / unreachable",
        "Customer postponed",
        "Sold elsewhere",
        "Price too low"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Not Arrived / Cancel Appointment")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Customer: ${record.customerName.ifBlank { record.phone }}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = reason == preset,
                            onClick = { reason = preset },
                            label = { Text(preset) }
                        )
                    }
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = FormatUtils.capitalizeFirst(it) },
                    label = { Text("Reason") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(reason.ifBlank { "Not arrived / Cancelled" }) },
                colors = ButtonDefaults.buttonColors(containerColor = StatusRed)
            ) {
                Text("Save Cancelled")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Keep")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotVisitedNoAnswerDialog(
    record: CrmRecord,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var detail by remember(record) { mutableStateOf("") }
    val presets = listOf(
        "Not Visited",
        "Not Answer",
        "No Answer - Ringing",
        "Phone Switched Off",
        "Customer Postponed"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Not Visited / Not Answer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Customer: ${record.customerName.ifBlank { record.phone }}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = detail.equals(preset, ignoreCase = true),
                            onClick = { detail = preset },
                            label = { Text(preset) }
                        )
                    }
                }
                OutlinedTextField(
                    value = detail,
                    onValueChange = { detail = FormatUtils.capitalizeFirst(it) },
                    label = { Text("Type status / reason (optional)") },
                    placeholder = { Text("e.g. Not Visited, Not Answer, Call back evening") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(detail.trim().ifBlank { "Not Visited / Not Answer" }) },
                colors = ButtonDefaults.buttonColors(containerColor = StatusRed)
            ) {
                Text("Save Outcome")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisitedOnlyReasonDialog(
    record: CrmRecord,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember(record) { mutableStateOf("") }
    val presets = listOf(
        "Rate checking only",
        "Customer will think & return",
        "Bringing more items later",
        "Testing done only",
        "Document / ID issue"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Visited Only • Add Reason") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Customer: ${record.customerName.ifBlank { record.phone }}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = reason.equals(preset, ignoreCase = true),
                            onClick = { reason = preset },
                            label = { Text(preset) }
                        )
                    }
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = FormatUtils.capitalizeFirst(it) },
                    label = { Text("Visited Only Reason *") },
                    placeholder = { Text("Enter why deal wasn't closed...") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(reason.trim().ifBlank { "Visited Only" }) }
            ) {
                Text("Save Visited Only")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun RescheduleFollowUpDialog(
    record: CrmRecord,
    onDismiss: () -> Unit,
    onConfirm: (newDate: String, newTime: String, note: String) -> Unit
) {
    var newDate by remember(record) {
        mutableStateOf(FormatUtils.tomorrowDate())
    }
    var newTime by remember(record) {
        mutableStateOf(record.apptTime.ifBlank { FormatUtils.currentTimeHm() })
    }
    var note by remember(record) {
        mutableStateOf(FormatUtils.capitalizeFirst(record.note))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reschedule Follow-Up") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Customer: ${record.customerName.ifBlank { record.phone }}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                DatePickerField(
                    label = "New Date",
                    value = newDate,
                    onValueChange = { newDate = it }
                )
                TimePickerField(
                    label = "New Time",
                    value = newTime,
                    onValueChange = { newTime = it }
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = FormatUtils.capitalizeFirst(it) },
                    label = { Text("Note (optional)") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(newDate.trim(), newTime.trim(), note.trim()) },
                enabled = newDate.isNotBlank()
            ) {
                Text("Save Reschedule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun RecordEditDialog(
    record: CrmRecord,
    webSettings: CrmWebSettings,
    customFieldsConfig: List<CustomFieldConfig>,
    onDismiss: () -> Unit,
    onOpenCloseDeal: () -> Unit,
    onSave: (
        customerName: String,
        phone: String,
        company: String,
        location: String,
        callType: String,
        status: String,
        branch: String,
        apptDate: String,
        apptTime: String,
        note: String,
        detailsShared: Boolean,
        followUpDone: Boolean,
        customValues: Map<String, String>
    ) -> Unit
) {
    var customerName by remember(record) { mutableStateOf(FormatUtils.capitalizeWordsStart(record.customerName)) }
    var phone by remember(record) { mutableStateOf(record.phone) }
    var company by remember(record) { mutableStateOf(record.company) }
    var location by remember(record) { mutableStateOf(FormatUtils.capitalizeWordsStart(record.location)) }
    var callType by remember(record) { mutableStateOf(record.callType) }
    var status by remember(record) { mutableStateOf(record.status) }
    var branch by remember(record) { mutableStateOf(record.branch) }
    var apptDate by remember(record) { mutableStateOf(record.apptDate) }
    var apptTime by remember(record) { mutableStateOf(record.apptTime) }
    var note by remember(record) { mutableStateOf(FormatUtils.capitalizeFirst(record.note)) }
    var detailsShared by remember(record) { mutableStateOf(record.detailsShared) }
    var followUpDone by remember(record) { mutableStateOf(record.followUpDone) }
    var manualFollowUp by remember(record) {
        mutableStateOf(record.customValues["manualFollowUp"].equals("true", ignoreCase = true))
    }
    val customValues = remember(record) {
        mutableStateMapOf<String, String>().apply { putAll(record.customValues) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Customer Record") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    label = { Text("Phone") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownSelector(
                    label = "Company",
                    selected = company,
                    options = (webSettings.companies + listOf("Ranlanka")).distinct(),
                    onSelect = { company = it }
                )
                DropdownSelector(
                    label = "Call Type",
                    selected = callType,
                    options = (CrmWebSettings.CALL_TYPES + listOf(record.callType, "Walk-In"))
                        .filter { it.isNotBlank() }
                        .distinct(),
                    onSelect = { callType = it }
                )
                DropdownSelector(
                    label = "Status",
                    selected = status,
                    options = (webSettings.statuses + listOf("Business Closed", "Appointment Cancelled", record.status))
                        .filter { it.isNotBlank() }
                        .distinct(),
                    onSelect = { status = it }
                )
                SearchableLocationField(
                    value = location,
                    onValueChange = { location = it }
                )
                DropdownSelector(
                    label = "Showroom / Branch",
                    selected = branch,
                    options = (CrmWebSettings.SHOWROOM_BRANCHES + webSettings.branches + listOf(record.branch))
                        .filter { it.isNotBlank() }
                        .distinct(),
                    onSelect = { branch = it }
                )
                DatePickerField(
                    label = "Appointment Date",
                    value = apptDate,
                    onValueChange = { apptDate = it }
                )
                TimePickerField(
                    label = "Appointment Time",
                    value = apptTime,
                    onValueChange = { apptTime = it }
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = FormatUtils.capitalizeFirst(it) },
                    label = { Text("Note") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Details Shared", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = detailsShared, onCheckedChange = { detailsShared = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Mark for Follow-Up", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = manualFollowUp,
                        onCheckedChange = { checked ->
                            manualFollowUp = checked
                            if (checked) {
                                customValues["manualFollowUp"] = "true"
                                followUpDone = false
                            } else {
                                customValues["manualFollowUp"] = "false"
                            }
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Follow-Up Done", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = followUpDone, onCheckedChange = { followUpDone = it })
                }

                CustomFieldsSection(
                    configs = customFieldsConfig,
                    targetForm = CustomFieldTarget.ALL,
                    values = customValues,
                    onValueChange = { k, v -> customValues[k] = v }
                )

                OutlinedButton(
                    onClick = onOpenCloseDeal,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("💰 Closed Business (Close Deal Form)")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        customerName,
                        phone,
                        company,
                        location,
                        callType,
                        status,
                        branch,
                        apptDate,
                        apptTime,
                        note,
                        detailsShared,
                        followUpDone,
                        customValues.toMap()
                    )
                }
            ) {
                Text("Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
