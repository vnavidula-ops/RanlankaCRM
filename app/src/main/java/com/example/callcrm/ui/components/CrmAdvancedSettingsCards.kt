package com.example.callcrm.ui.components

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.callcrm.call.IncomingCallOverlayManager
import com.example.callcrm.model.AppSettingsState
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.LeadSourceItem
import com.example.callcrm.model.ReminderSlot
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.util.DefaultLeadSources
import com.example.callcrm.util.DuplicateGroup

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyReminderSlotsCard(
    settings: AppSettingsState,
    onToggleReminders: (Boolean) -> Unit,
    onUpdateSlots: (List<ReminderSlot>) -> Unit,
    onToggleIncludeOverdue: (Boolean) -> Unit,
    onToggleSkipSundays: (Boolean) -> Unit
) {
    val slots = remember(settings.reminderSlots) {
        settings.reminderSlots.ifEmpty { AppSettingsState.DEFAULT_REMINDER_SLOTS }
    }
    var editingSlotIndex by remember { mutableStateOf<Int?>(null) }

    GoldBorderCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "🔔 Daily Follow-Up Reminders (Asia/Colombo)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = brandAccentText()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Master Reminder Toggle", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(
                        "Skips silently if 0 follow-ups are due",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = settings.remindersEnabled, onCheckedChange = onToggleReminders)
            }

            HorizontalDivider(color = GoldAccent.copy(alpha = 0.25f))

            slots.forEachIndexed { idx, slot ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(slot.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "%02d:%02d".format(slot.hour, slot.minute),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                            color = brandAccentText()
                        )
                    }
                    OutlinedButton(
                        onClick = { editingSlotIndex = idx },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Rounded.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Edit")
                    }
                    Switch(
                        checked = slot.enabled,
                        onCheckedChange = { enabled ->
                            val updated = slots.toMutableList()
                            updated[idx] = slot.copy(enabled = enabled)
                            onUpdateSlots(updated)
                        }
                    )
                }
            }

            HorizontalDivider(color = GoldAccent.copy(alpha = 0.25f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Include overdue follow-ups", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = settings.reminderIncludeOverdue, onCheckedChange = onToggleIncludeOverdue)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Skip Sundays", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = settings.reminderSkipSundays, onCheckedChange = onToggleSkipSundays)
            }
        }
    }

    val activeIdx = editingSlotIndex
    if (activeIdx != null && activeIdx in slots.indices) {
        val current = slots[activeIdx]
        val pickerState = rememberTimePickerState(
            initialHour = current.hour,
            initialMinute = current.minute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { editingSlotIndex = null },
            title = { Text("Edit ${current.label} Time") },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                Button(onClick = {
                    val updated = slots.toMutableList()
                    updated[activeIdx] = current.copy(hour = pickerState.hour, minute = pickerState.minute)
                    onUpdateSlots(updated)
                    editingSlotIndex = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingSlotIndex = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun OverlayAndAutostartCard(
    overlayEnabled: Boolean,
    onToggleOverlay: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val canOverlay = remember { IncomingCallOverlayManager.canDrawOverlays(context) }
    var showOemGuide by remember { mutableStateOf(false) }

    GoldBorderCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "📞 Incoming Call Popup & Autostart",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = brandAccentText()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Floating Caller-Info Card", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(
                        "Shows existing customer & multi-company badges when ringing",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = overlayEnabled, onCheckedChange = onToggleOverlay)
            }
            OutlinedButton(
                onClick = { IncomingCallOverlayManager.openOverlayPermissionSettings(context) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Layers, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(
                    if (canOverlay) "Display Over Other Apps: Allowed ✓"
                    else "Allow Display Over Other Apps"
                )
            }
            OutlinedButton(
                onClick = { showOemGuide = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.HelpOutline, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Xiaomi / Oppo / Samsung Autostart Help")
            }
        }
    }

    if (showOemGuide) {
        AlertDialog(
            onDismissRequest = { showOemGuide = false },
            title = { Text("Keep Call Detection Active") },
            text = {
                Text(
                    "• Samsung: Settings → Apps → Ran Lanka CRM → Battery → Unrestricted.\n\n" +
                        "• Xiaomi / Redmi / Poco: Settings → Apps → Permissions → Autostart → Enable Ran Lanka CRM, and set Battery Saver to 'No restrictions'.\n\n" +
                        "• Oppo / Realme / OnePlus: Settings → Battery → App Battery Management → Allow background activity & Auto-launch."
                )
            },
            confirmButton = {
                TextButton(onClick = { showOemGuide = false }) { Text("Got it") }
            }
        )
    }
}

@Composable
fun CallRecordingsSafCard(
    folderUri: String,
    noticeAccepted: Boolean,
    onFolderPicked: (String) -> Unit,
    onAcceptNotice: () -> Unit
) {
    val context = LocalContext.current
    var showNoticeDialog by remember { mutableStateOf(false) }
    var showRecorderGuide by remember { mutableStateOf(false) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onFolderPicked(uri.toString())
        }
    }

    GoldBorderCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "🎙️ Call Recordings Folder (Phone's Own)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = brandAccentText()
            )
            Text(
                text = if (folderUri.isBlank()) {
                    "No folder selected yet. Pick the folder where your phone saves its own call recordings."
                } else {
                    "Linked ✓ Auto-matches audio files within ±2 minutes of each call."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (folderUri.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else StatusGreen
            )
            Text(
                text = "When saving a call with attached audio, a temporary copy (max 10 MB, auto-cleaned after 7 days / 40 MB) is cached on device and uploaded to Web CRM Storage when signed in.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = {
                    if (!noticeAccepted) {
                        showNoticeDialog = true
                    } else {
                        folderPicker.launch(null)
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pick_recordings_folder_button")
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (folderUri.isBlank()) "Pick Recordings Folder" else "Change Recordings Folder")
            }
            OutlinedButton(
                onClick = { showRecorderGuide = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.HelpOutline, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Setup Help (Samsung / Xiaomi / Oppo)")
            }
        }
    }

    if (showNoticeDialog) {
        AlertDialog(
            onDismissRequest = { showNoticeDialog = false },
            title = { Text("Call Recording Notice") },
            text = {
                Text(
                    "Ran Lanka CRM never records audio itself. It only reads audio files created by your phone's built-in call recorder from the folder you choose. " +
                        "Please ensure you follow applicable call-recording consent guidelines in Sri Lanka before recording calls."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showNoticeDialog = false
                    onAcceptNotice()
                    folderPicker.launch(null)
                }) { Text("I Understand & Pick Folder") }
            },
            dismissButton = {
                TextButton(onClick = { showNoticeDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showRecorderGuide) {
        AlertDialog(
            onDismissRequest = { showRecorderGuide = false },
            title = { Text("Built-in Recorder Locations") },
            text = {
                Text(
                    "• Samsung: Internal Storage / Recordings / Call\n\n" +
                        "• Xiaomi / Redmi: MIUI / sound_recorder / call_rec\n\n" +
                        "• Oppo / Realme: Music / Recordings / Call Recordings\n\n" +
                        "• Google Phone: Use 'Pick recording manually' inside Quick-Save if hidden inside app storage."
                )
            },
            confirmButton = {
                TextButton(onClick = { showRecorderGuide = false }) { Text("Close") }
            }
        )
    }
}

@Composable
fun LeadSourcesEditorCard(
    leadSources: List<LeadSourceItem>,
    onSaveLeadSources: (List<LeadSourceItem>) -> Unit
) {
    val list = remember(leadSources) {
        (leadSources.ifEmpty { DefaultLeadSources.defaultItems }).sortedBy { it.order }
    }
    var newLabel by remember { mutableStateOf("") }

    GoldBorderCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "📣 \"How Did You Find Us?\" Options",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = brandAccentText()
            )
            Text(
                text = DefaultLeadSources.SINHALA_PROMPT,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newLabel,
                    onValueChange = { newLabel = it },
                    label = { Text("Add new source") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val clean = newLabel.trim()
                        if (clean.isNotEmpty()) {
                            val next = list + LeadSourceItem(
                                id = clean.lowercase().replace(Regex("[^a-z0-9]+"), "_"),
                                label = clean,
                                enabled = true,
                                order = list.size
                            )
                            onSaveLeadSources(next)
                            newLabel = ""
                        }
                    },
                    enabled = newLabel.trim().isNotEmpty(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add source")
                }
            }

            list.forEachIndexed { idx, item ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(0.5.dp, GoldAccent.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (item.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                if (idx > 0) {
                                    val mutable = list.toMutableList()
                                    val tmp = mutable[idx - 1]
                                    mutable[idx - 1] = mutable[idx]
                                    mutable[idx] = tmp
                                    onSaveLeadSources(mutable.mapIndexed { i, s -> s.copy(order = i) })
                                }
                            },
                            enabled = idx > 0
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                if (idx < list.lastIndex) {
                                    val mutable = list.toMutableList()
                                    val tmp = mutable[idx + 1]
                                    mutable[idx + 1] = mutable[idx]
                                    mutable[idx] = tmp
                                    onSaveLeadSources(mutable.mapIndexed { i, s -> s.copy(order = i) })
                                }
                            },
                            enabled = idx < list.lastIndex
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = {
                            val updated = list.toMutableList()
                            updated[idx] = item.copy(enabled = !item.enabled)
                            onSaveLeadSources(updated)
                        }) {
                            Icon(
                                imageVector = if (item.enabled) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                contentDescription = if (item.enabled) "Hide ${item.label}" else "Show ${item.label}",
                                tint = if (item.enabled) MaroonPrimary else StatusRed,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TargetsAndMergeCard(
    dailyTargetLkr: Double,
    monthlyTargetLkr: Double,
    allRecords: List<CrmRecord>,
    onSaveTargets: (daily: Double, monthly: Double) -> Unit,
    onMergeDuplicates: (List<DuplicateGroup>) -> Unit
) {
    var dailyText by remember(dailyTargetLkr) { mutableStateOf(dailyTargetLkr.toLong().toString()) }
    var monthlyText by remember(monthlyTargetLkr) { mutableStateOf(monthlyTargetLkr.toLong().toString()) }
    var showMergeDialog by remember { mutableStateOf(false) }

    GoldBorderCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "🎯 Sales Targets & Data Tools",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = brandAccentText()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = dailyText,
                    onValueChange = { dailyText = it.filter { c -> c.isDigit() } },
                    label = { Text("Daily Target (LKR)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = monthlyText,
                    onValueChange = { monthlyText = it.filter { c -> c.isDigit() } },
                    label = { Text("Monthly Target") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }
            Button(
                onClick = {
                    val d = dailyText.toDoubleOrNull() ?: dailyTargetLkr
                    val m = monthlyText.toDoubleOrNull() ?: monthlyTargetLkr
                    onSaveTargets(d, m)
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Sales Targets")
            }
            HorizontalDivider(color = GoldAccent.copy(alpha = 0.25f))
            OutlinedButton(
                onClick = { showMergeDialog = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_duplicate_merge_button")
            ) {
                Icon(Icons.Rounded.MergeType, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Find & Merge Duplicate Customers")
            }
        }
    }

    if (showMergeDialog) {
        DuplicateMergeToolDialog(
            records = allRecords,
            onDismiss = { showMergeDialog = false },
            onConfirmMerge = { groups ->
                showMergeDialog = false
                onMergeDuplicates(groups)
            }
        )
    }
}
