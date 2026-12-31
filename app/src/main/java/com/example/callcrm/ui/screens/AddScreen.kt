package com.example.callcrm.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AddIcCall
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.example.callcrm.ui.components.GoldBorderCard
import com.example.callcrm.ui.components.GoldTextField
import com.example.callcrm.model.PettyCashEntry
import com.example.callcrm.ui.components.PettyCashPane
import com.example.callcrm.ui.components.PhotoClosedBusinessPane
import com.example.callcrm.ui.components.PrimaryButton
import com.example.callcrm.ui.components.PrimaryButtonState
import com.example.callcrm.ui.components.SearchableLocationField
import com.example.callcrm.ui.components.SectionHeader
import com.example.callcrm.ui.components.TimePickerField
import com.example.callcrm.ui.motion.RanLankaMotion
import com.example.callcrm.ui.motion.rememberReduceMotion
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.GoldBright
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.model.LeadSourceItem
import com.example.callcrm.ui.components.ExistingCustomerCheckBanner
import com.example.callcrm.ui.components.LeadSourceChipPicker
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.util.CustomerIntelligence
import com.example.callcrm.util.CustomerMetaKeys
import com.example.callcrm.util.DefaultLeadSources
import com.example.callcrm.util.FormatUtils
import kotlinx.coroutines.delay

@Composable
fun AddScreen(
    records: List<CrmRecord>,
    pendingRecordIds: Set<String> = emptySet(),
    webSettings: CrmWebSettings,
    customFieldsConfig: List<CustomFieldConfig>,
    accessControl: CrmAccessControlConfig = CrmAccessControlConfig(),
    authSession: AuthSessionState = AuthSessionState(),
    leadSources: List<LeadSourceItem> = DefaultLeadSources.defaultItems,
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
    ) -> Unit,
    todayPettyCash: List<PettyCashEntry> = emptyList(),
    onRefreshPettyCash: () -> Unit = {},
    onAddPettyCashEntry: (
        type: String,
        amountLkr: Double,
        company: String,
        branch: String,
        description: String,
        onResult: (Result<PettyCashEntry>) -> Unit
    ) -> Unit = { _, _, _, _, _, cb -> cb(Result.failure(IllegalStateException("Unavailable"))) },
    onUpdatePettyCashEntry: (
        entryId: String,
        type: String,
        amountLkr: Double,
        company: String,
        branch: String,
        description: String,
        onResult: (Result<PettyCashEntry>) -> Unit
    ) -> Unit = { _, _, _, _, _, _, cb -> cb(Result.failure(IllegalStateException("Unavailable"))) },
    onDeletePettyCashEntry: (
        entryId: String,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit = { _, cb -> cb(Result.failure(IllegalStateException("Unavailable"))) }
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        SectionHeader(
            title = when (selectedMode) {
                1 -> "Direct Walk-In"
                2 -> "Photo to Closed Business"
                3 -> "Petty Cash (Today)"
                else -> "Add New Call"
            },
            subtitle = if (selectedMode == 3) "Add today's expenses & deposits" else "Saves instantly with live CRM sync",
            badgeText = "Syncs live",
            badgeColor = GoldAccent
        )
        Spacer(Modifier.height(10.dp))

        val reduceMotion = rememberReduceMotion()
        val segColors = SegmentedButtonDefaults.colors(
            activeContainerColor = MaroonPrimary,
            activeContentColor = Color.White,
            activeBorderColor = GoldAccent.copy(alpha = 0.78f),
            inactiveContainerColor = MaterialTheme.colorScheme.surface,
            inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            inactiveBorderColor = MaterialTheme.colorScheme.outline
        )

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = selectedMode == 0,
                onClick = { onSelectMode(0) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 4),
                colors = segColors,
                icon = { Icon(Icons.Rounded.AddIcCall, contentDescription = null) },
                modifier = Modifier.testTag("mode_new_call")
            ) {
                Text("Call", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SegmentedButton(
                selected = selectedMode == 1,
                onClick = { onSelectMode(1) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 4),
                colors = segColors,
                icon = { Icon(Icons.Rounded.DirectionsWalk, contentDescription = null) },
                modifier = Modifier.testTag("mode_walk_in")
            ) {
                Text("Walk-In", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SegmentedButton(
                selected = selectedMode == 2,
                onClick = { onSelectMode(2) },
                shape = SegmentedButtonDefaults.itemShape(index = 2, count = 4),
                colors = segColors,
                icon = { Icon(Icons.Rounded.CameraAlt, contentDescription = null) },
                modifier = Modifier.testTag("mode_photo_close")
            ) {
                Text("Close", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SegmentedButton(
                selected = selectedMode == 3,
                onClick = { onSelectMode(3) },
                shape = SegmentedButtonDefaults.itemShape(index = 3, count = 4),
                colors = segColors,
                icon = { Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null) },
                modifier = Modifier.testTag("mode_petty_cash")
            ) {
                Text("Cash", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Spacer(Modifier.height(12.dp))

        AnimatedContent(
            targetState = selectedMode,
            transitionSpec = {
                if (reduceMotion) {
                    fadeIn(RanLankaMotion.defaultTween(0)) togetherWith fadeOut(RanLankaMotion.defaultTween(0))
                } else {
                    val forward = targetState >= initialState
                    (slideInHorizontally(RanLankaMotion.defaultTween()) { if (forward) it / 8 else -it / 8 } + fadeIn(RanLankaMotion.defaultTween())) togetherWith
                        (slideOutHorizontally(RanLankaMotion.defaultTween()) { if (forward) -it / 10 else it / 10 } + fadeOut(RanLankaMotion.defaultTween(180)))
                }
            },
            label = "addFormSwitch"
        ) { mode ->
            when (mode) {
                0 -> ManualCallForm(
                    records = records,
                    pendingRecordIds = pendingRecordIds,
                    webSettings = webSettings,
                    accessControl = accessControl,
                    authSession = authSession,
                    customFieldsConfig = customFieldsConfig,
                    leadSources = leadSources,
                    onSaveCall = onSaveCall
                )
                1 -> DirectWalkInForm(
                    records = records,
                    pendingRecordIds = pendingRecordIds,
                    webSettings = webSettings,
                    onSaveWalkIn = onSaveWalkIn
                )
                3 -> PettyCashPane(
                    entries = todayPettyCash,
                    webSettings = webSettings,
                    accessControl = accessControl,
                    authSession = authSession,
                    onRefresh = onRefreshPettyCash,
                    onAddEntry = onAddPettyCashEntry,
                    onUpdateEntry = onUpdatePettyCashEntry,
                    onDeleteEntry = onDeletePettyCashEntry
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
    accessControl: CrmAccessControlConfig = CrmAccessControlConfig(),
    authSession: AuthSessionState = AuthSessionState(),
    customFieldsConfig: List<CustomFieldConfig>,
    leadSources: List<LeadSourceItem> = DefaultLeadSources.defaultItems,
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
    val allowedCompanies = remember(accessControl, authSession, webSettings.companies) {
        val scoped = accessControl.companiesForSession(authSession)
        scoped.ifEmpty { webSettings.companies }
    }
    val callTypeOptions = CrmWebSettings.CALL_TYPES
    val showroomOptions = remember(webSettings.branches) {
        (CrmWebSettings.SHOWROOM_BRANCHES + webSettings.branches.map { FormatUtils.normalizeShowroom(it) })
            .filter { it.isNotBlank() }
            .distinct()
    }

    var customerName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var company by remember(allowedCompanies) {
        mutableStateOf(allowedCompanies.firstOrNull().orEmpty())
    }
    LaunchedEffect(allowedCompanies) {
        if (company !in allowedCompanies) {
            company = allowedCompanies.firstOrNull().orEmpty()
        }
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
    var leadSource by remember { mutableStateOf("") }
    var leadSourceOther by remember { mutableStateOf("") }
    var referredBy by remember { mutableStateOf("") }
    val customValues = remember { mutableStateMapOf<String, String>() }
    var phoneError by remember { mutableStateOf<String?>(null) }
    var phoneShakeKey by remember { mutableIntStateOf(0) }
    var saveBtnState by remember { mutableStateOf(PrimaryButtonState.IDLE) }

    val existingProfile = remember(phone, records) {
        if (phone.count { it.isDigit() } >= 9) CustomerIntelligence.findProfileByPhone(phone, records)
        else null
    }
    val knownLeadSource = existingProfile?.firstSource
        ?.takeIf { it.isNotBlank() && !it.equals(DefaultLeadSources.UNKNOWN, true) }
        .orEmpty()

    LaunchedEffect(saveBtnState) {
        if (saveBtnState == PrimaryButtonState.SUCCESS) {
            delay(950L)
            saveBtnState = PrimaryButtonState.IDLE
        }
    }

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
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        GoldBorderCard(contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GoldTextField(
                    value = customerName,
                    onValueChange = { customerName = FormatUtils.capitalizeWordsStart(it) },
                    label = "Customer Name",
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
                )

                GoldTextField(
                    value = phone,
                    onValueChange = {
                        phone = it
                        if (phoneError != null) phoneError = null
                    },
                    label = "Phone Number *",
                    errorText = phoneError,
                    errorShakeKey = phoneShakeKey,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )

                CustomerHistoryBanner(
                    phone = phone,
                    records = records,
                    pendingRecordIds = pendingRecordIds
                )

                ExistingCustomerCheckBanner(
                    phone = phone,
                    customerName = customerName,
                    records = records,
                    onAutoFillExisting = { profile ->
                        if (profile.primaryName.isNotBlank()) customerName = profile.primaryName
                        if (phone.isBlank() && profile.primaryPhone.isNotBlank()) phone = profile.primaryPhone
                        if (leadSource.isBlank() &&
                            profile.firstSource.isNotBlank() &&
                            !profile.firstSource.equals(DefaultLeadSources.UNKNOWN, true)
                        ) {
                            leadSource = profile.firstSource
                        }
                    }
                )
            }
        }

        LeadSourceChipPicker(
            selectedSource = leadSource,
            knownSource = knownLeadSource,
            otherText = leadSourceOther,
            referredByText = referredBy,
            leadSources = leadSources,
            allRecords = records,
            collapseWhenKnown = true,
            onSelectSource = { leadSource = it },
            onOtherTextChange = { leadSourceOther = it },
            onReferredByChange = { referredBy = it }
        )

        DropdownSelector(
            label = "Company Name",
            selected = company,
            options = allowedCompanies,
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

        PrimaryButton(
            text = "Save Call to CRM",
            icon = Icons.Rounded.CheckCircle,
            state = saveBtnState,
            enabled = phone.isNotBlank() || customerName.isNotBlank(),
            onClick = {
                val digits = phone.filter { it.isDigit() }
                if (phone.isNotBlank() && digits.length < 9) {
                    phoneError = "Enter a valid phone number (at least 9 digits)"
                    phoneShakeKey++
                    return@PrimaryButton
                }
                val finalCustomValues = customValues.toMutableMap()
                if (markForFollowUp && !isAppointmentType) {
                    finalCustomValues["manualFollowUp"] = "true"
                } else {
                    finalCustomValues.remove("manualFollowUp")
                }
                val resolvedSource = leadSource.ifBlank { knownLeadSource }
                if (resolvedSource.isNotBlank()) {
                    finalCustomValues[CustomerMetaKeys.LEAD_SOURCE] = resolvedSource
                    finalCustomValues[CustomerMetaKeys.LAST_LEAD_SOURCE] = resolvedSource
                    if (knownLeadSource.isBlank()) {
                        finalCustomValues[CustomerMetaKeys.FIRST_LEAD_SOURCE] = resolvedSource
                    } else {
                        finalCustomValues[CustomerMetaKeys.FIRST_LEAD_SOURCE] = knownLeadSource
                    }
                }
                if (leadSourceOther.isNotBlank()) {
                    finalCustomValues[CustomerMetaKeys.LEAD_SOURCE_OTHER] = leadSourceOther.trim()
                }
                if (referredBy.isNotBlank()) {
                    finalCustomValues[CustomerMetaKeys.REFERRED_BY] = referredBy.trim()
                }
                val phoneKey = FormatUtils.normalizePhoneKey(phone)
                if (phoneKey.length >= 9) {
                    finalCustomValues[CustomerMetaKeys.CUSTOMER_KEY] = phoneKey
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
                    saveBtnState = PrimaryButtonState.SUCCESS
                    customerName = ""
                    phone = ""
                    phoneError = null
                    bookAppointment = false
                    appointmentMode = "Appointment"
                    markForFollowUp = false
                    location = ""
                    callDuration = ""
                    note = ""
                    detailsShared = false
                    leadSource = ""
                    leadSourceOther = ""
                    referredBy = ""
                    customValues.clear()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("save_manual_call_button")
        )

        Spacer(Modifier.height(96.dp))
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
    var phoneError by remember { mutableStateOf<String?>(null) }
    var phoneShakeKey by remember { mutableIntStateOf(0) }
    var saveBtnState by remember { mutableStateOf(PrimaryButtonState.IDLE) }

    LaunchedEffect(saveBtnState) {
        if (saveBtnState == PrimaryButtonState.SUCCESS) {
            delay(950L)
            saveBtnState = PrimaryButtonState.IDLE
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Company Name locked ONLY to Ranlanka for Direct Walk-In
        GoldBorderCard(contentPadding = PaddingValues(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Storefront,
                    contentDescription = null,
                    tint = GoldAccent
                )
                Column {
                    Text(
                        text = "Company Name",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Ranlanka",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        GoldBorderCard(contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DropdownSelector(
                    label = "Branch / Location",
                    selected = branch,
                    options = webSettings.branches,
                    onSelect = { branch = it }
                )

                GoldTextField(
                    value = customerName,
                    onValueChange = { customerName = FormatUtils.capitalizeWordsStart(it) },
                    label = "Customer Name *",
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
                )

                GoldTextField(
                    value = phone,
                    onValueChange = {
                        phone = it
                        if (phoneError != null) phoneError = null
                    },
                    label = "Phone Number",
                    errorText = phoneError,
                    errorShakeKey = phoneShakeKey,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )

                CustomerHistoryBanner(
                    phone = phone,
                    records = records,
                    pendingRecordIds = pendingRecordIds
                )
            }
        }

        PrimaryButton(
            text = "Save Walk-In to Queue",
            icon = Icons.Rounded.DirectionsWalk,
            state = saveBtnState,
            enabled = customerName.isNotBlank() || phone.isNotBlank(),
            onClick = {
                val digits = phone.filter { it.isDigit() }
                if (phone.isNotBlank() && digits.length < 9) {
                    phoneError = "Enter a valid phone number (at least 9 digits)"
                    phoneShakeKey++
                    return@PrimaryButton
                }
                onSaveWalkIn(
                    customerName,
                    phone,
                    branch
                ) {
                    saveBtnState = PrimaryButtonState.SUCCESS
                    customerName = ""
                    phone = ""
                    phoneError = null
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("save_walkin_button")
        )

        Spacer(Modifier.height(96.dp))
    }
}
