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

@OptIn(ExperimentalLayoutApi::class)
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

enum class FollowUpDoneChoice(val label: String) {
    APPOINTMENT_OR_WILL_COME("Appointment / Will Come"),
    NOT_INTERESTED("Customer Not Interested"),
    NO_ANSWER("No Answer")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FollowUpOutcomeDialog(
    record: CrmRecord,
    branches: List<String>,
    onDismiss: () -> Unit,
    onAppointmentWillCome: (mode: String, branch: String, date: String, time: String, note: String) -> Unit,
    onNotInterested: (note: String) -> Unit,
    onNoAnswer: (needFollowBack: Boolean, followBackDate: String, note: String) -> Unit
) {
    val showroomOptions = remember(branches) {
        (CrmWebSettings.SHOWROOM_BRANCHES + branches.map { FormatUtils.normalizeShowroom(it) })
            .filter { it.isNotBlank() }
            .distinct()
    }
    var choice by remember(record) { mutableStateOf(FollowUpDoneChoice.APPOINTMENT_OR_WILL_COME) }
    var apptMode by remember(record) { mutableStateOf("Appointment") }
    var branch by remember(showroomOptions) {
        mutableStateOf(record.branch.ifBlank { showroomOptions.firstOrNull().orEmpty().ifBlank { "Nawala" } })
    }
    var apptDate by remember(record) { mutableStateOf(FormatUtils.todayDate()) }
    var apptTime by remember(record) { mutableStateOf(FormatUtils.currentTimeHm()) }
    var needFollowBack by remember(record) { mutableStateOf(true) }
    var followBackDate by remember(record) { mutableStateOf(FormatUtils.tomorrowDate()) }
    var note by remember(record) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Follow-Up Done • ${record.customerName.ifBlank { record.phone }}")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Select Follow-Up Result:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FollowUpDoneChoice.entries.forEach { opt ->
                        FilterChip(
                            selected = choice == opt,
                            onClick = { choice = opt },
                            label = { Text(opt.label) },
                            modifier = Modifier.testTag("followup_choice_${opt.name.lowercase()}")
                        )
                    }
                }

                when (choice) {
                    FollowUpDoneChoice.APPOINTMENT_OR_WILL_COME -> {
                        Text(
                            text = "Appointment or Will Come?",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = apptMode == "Appointment",
                                onClick = { apptMode = "Appointment" },
                                label = { Text("Appointment") }
                            )
                            FilterChip(
                                selected = apptMode == "Will Come",
                                onClick = { apptMode = "Will Come" },
                                label = { Text("Will Come") }
                            )
                        }
                        Text(
                            text = "Showroom / Branch",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            showroomOptions.forEach { sr ->
                                FilterChip(
                                    selected = branch.equals(sr, ignoreCase = true),
                                    onClick = { branch = sr },
                                    label = { Text(sr) }
                                )
                            }
                        }
                        DatePickerField(
                            label = "$apptMode Date",
                            value = apptDate,
                            onValueChange = { apptDate = it }
                        )
                        TimePickerField(
                            label = "$apptMode Time",
                            value = apptTime,
                            onValueChange = { apptTime = it }
                        )
                    }
                    FollowUpDoneChoice.NOT_INTERESTED -> {
                        Text(
                            text = "Follow-up will be marked completed as Not Interested and removed from Follow-Ups.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FollowUpDoneChoice.NO_ANSWER -> {
                        Text(
                            text = "Do you need another Follow-Back?",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = needFollowBack,
                                onClick = { needFollowBack = true },
                                label = { Text("Yes, Schedule Follow-Back") },
                                modifier = Modifier.testTag("followup_no_answer_reschedule")
                            )
                            FilterChip(
                                selected = !needFollowBack,
                                onClick = { needFollowBack = false },
                                label = { Text("No Follow-Back (Finish)") },
                                modifier = Modifier.testTag("followup_no_answer_finish")
                            )
                        }
                        if (needFollowBack) {
                            DatePickerField(
                                label = "Follow-Back Date",
                                value = followBackDate,
                                onValueChange = { followBackDate = it }
                            )
                        } else {
                            Text(
                                text = "Follow-up will be closed permanently and will not show again.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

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
                enabled = when (choice) {
                    FollowUpDoneChoice.APPOINTMENT_OR_WILL_COME -> apptDate.isNotBlank()
                    FollowUpDoneChoice.NO_ANSWER -> !needFollowBack || followBackDate.isNotBlank()
                    FollowUpDoneChoice.NOT_INTERESTED -> true
                },
                onClick = {
                    when (choice) {
                        FollowUpDoneChoice.APPOINTMENT_OR_WILL_COME ->
                            onAppointmentWillCome(apptMode, branch, apptDate.trim(), apptTime.trim(), note.trim())
                        FollowUpDoneChoice.NOT_INTERESTED ->
                            onNotInterested(note.trim())
                        FollowUpDoneChoice.NO_ANSWER ->
                            onNoAnswer(needFollowBack, followBackDate.trim(), note.trim())
                    }
                },
                modifier = Modifier.testTag("confirm_followup_outcome_button")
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

