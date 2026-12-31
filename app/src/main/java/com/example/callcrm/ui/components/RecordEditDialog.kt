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


@Composable
fun RecordEditDialog(
    record: CrmRecord,
    webSettings: CrmWebSettings,
    customFieldsConfig: List<CustomFieldConfig>,
    canViewSlipPhoto: Boolean = false,
    onViewSlipPhoto: () -> Unit = {},
    onDismiss: () -> Unit,
    onOpenCloseDeal: () -> Unit,
    canDelete: Boolean = false,
    onDelete: () -> Unit = {},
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
        customValues: Map<String, String>,
        manualRegular: Boolean
    ) -> Unit
) {
    var showDeleteConfirm by remember(record) { mutableStateOf(false) }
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
    var manualRegular by remember(record) { mutableStateOf(record.manualRegular) }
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
                    options = (webSettings.companies + listOf(record.company))
                        .filter { it.isNotBlank() }
                        .distinct(),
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Regular Customer Tag", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Switch New ↔ Regular for closed customers if older history is missing",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = manualRegular,
                        onCheckedChange = { manualRegular = it },
                        modifier = Modifier.testTag("edit_manual_regular_switch")
                    )
                }

                CustomFieldsSection(
                    configs = customFieldsConfig,
                    targetForm = CustomFieldTarget.ALL,
                    values = customValues,
                    onValueChange = { k, v -> customValues[k] = v }
                )

                if (record.customValues["photoStoragePath"]?.isNotBlank() == true && canViewSlipPhoto) {
                    OutlinedButton(
                        onClick = onViewSlipPhoto,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("🔒 View Private Slip Photo")
                    }
                }

                OutlinedButton(
                    onClick = onOpenCloseDeal,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("💰 Closed Business (Close Deal Form)")
                }

                if (canDelete) {
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_dialog_delete_record_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete record from CRM",
                            tint = StatusRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = "Delete Record from CRM (Admin)",
                            color = StatusRed,
                            fontWeight = FontWeight.Bold
                        )
                    }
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
                        customValues.toMap(),
                        manualRegular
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

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Record Permanently?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Remove \"${record.customerName.ifBlank { record.phone }}\" (${record.phone}) from BOTH Android and Web CRM? This cannot be undone."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                    modifier = Modifier.testTag("confirm_edit_dialog_delete_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
