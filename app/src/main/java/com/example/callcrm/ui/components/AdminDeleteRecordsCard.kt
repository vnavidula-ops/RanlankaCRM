package com.example.callcrm.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.util.FormatUtils

private enum class AdminDeleteFilter(val label: String) {
    ALL("All"),
    SUSPECTED_TEST("Demo / Test"),
    TODAY("Today"),
    CLOSED("Closed")
}

/**
 * Pure visual helper for Admin's "Demo / Test" filter chip so yesterday's leftover
 * demo/test records can be spotted quickly. Never deletes anything automatically.
 */
fun isLikelyLegacyTestRecord(record: CrmRecord): Boolean {
    val idLower = record.id.trim().lowercase()
    val srcLower = record.source.trim().lowercase()
    val createdIdLower = record.createdById.trim().lowercase()
    val createdNameLower = record.createdByName.trim().lowercase()
    val rawLower = record.rawFieldsJson.orEmpty().lowercase()
    val phoneDigits = record.phone.filter { it.isDigit() }
    val hasDemoTag = record.customValues.keys.any { it.contains("demo", ignoreCase = true) }

    return idLower.startsWith("demo_") ||
        srcLower.contains("demo") ||
        createdIdLower.contains("demo") ||
        createdNameLower.contains("demo") ||
        rawLower.contains("isdemodata") ||
        rawLower.contains("demo_showcase") ||
        hasDemoTag ||
        Regex("^(?:94|0)?7000010\\d{2}$").matches(phoneDigits)
}

@Composable
fun AdminDeleteRecordsCard(
    allRecords: List<CrmRecord>,
    onDeleteRecords: (Set<String>, (Result<Int>) -> Unit) -> Unit
) {
    var showManager by remember { mutableStateOf(false) }
    val suspectedCount = remember(allRecords) {
        allRecords.count { isLikelyLegacyTestRecord(it) }
    }

    GoldBorderCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Manage and delete CRM records",
                    tint = StatusRed
                )
                Text(
                    text = "Manage & Delete Records (Admin)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Text(
                text = "Permanently remove unwanted or leftover test records from BOTH Android and Web CRM. Only records you tick and confirm are deleted.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "${allRecords.size} total records",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                if (suspectedCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = StatusRed.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = "$suspectedCount demo / test found",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = StatusRed,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { showManager = true },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_open_delete_manager_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Open record deletion manager",
                    tint = StatusRed
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (suspectedCount > 0) {
                        "Review & Delete Records ($suspectedCount flagged)"
                    } else {
                        "Review & Delete Records"
                    },
                    color = StatusRed,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (showManager) {
        AdminManageDeleteRecordsDialog(
            allRecords = allRecords,
            initialFilter = if (suspectedCount > 0) AdminDeleteFilter.SUSPECTED_TEST else AdminDeleteFilter.ALL,
            onDismiss = { showManager = false },
            onDeleteRecords = onDeleteRecords
        )
    }
}

@Composable
private fun AdminManageDeleteRecordsDialog(
    allRecords: List<CrmRecord>,
    initialFilter: AdminDeleteFilter,
    onDismiss: () -> Unit,
    onDeleteRecords: (Set<String>, (Result<Int>) -> Unit) -> Unit
) {
    val today = remember { FormatUtils.todayDate() }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(initialFilter) }
    val selectedIds = remember { mutableStateListOf<String>() }
    var isDeleting by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val filteredRecords = remember(allRecords, searchQuery, activeFilter, today) {
        val q = searchQuery.trim().lowercase()
        allRecords
            .sortedByDescending { it.createdAtMs }
            .filter { rec ->
                val filterOk = when (activeFilter) {
                    AdminDeleteFilter.ALL -> true
                    AdminDeleteFilter.SUSPECTED_TEST -> isLikelyLegacyTestRecord(rec)
                    AdminDeleteFilter.TODAY -> CrmRepository.recordCallDateIso(rec) == today
                    AdminDeleteFilter.CLOSED -> rec.isClosedBusiness()
                }
                if (!filterOk) return@filter false
                if (q.isBlank()) return@filter true
                rec.customerName.lowercase().contains(q) ||
                    rec.phone.lowercase().contains(q) ||
                    rec.company.lowercase().contains(q) ||
                    rec.branch.lowercase().contains(q) ||
                    rec.note.lowercase().contains(q) ||
                    rec.id.lowercase().contains(q)
            }
    }

    Dialog(
        onDismissRequest = { if (!isDeleting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Delete CRM Records",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Deletes permanently from Android & Web CRM",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = { if (!isDeleting) onDismiss() },
                        enabled = !isDeleting
                    ) {
                        Text("Close")
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search name, phone, company, ID…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_delete_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AdminDeleteFilter.entries.forEach { filter ->
                        val count = remember(allRecords, filter, today) {
                            when (filter) {
                                AdminDeleteFilter.ALL -> allRecords.size
                                AdminDeleteFilter.SUSPECTED_TEST -> allRecords.count { isLikelyLegacyTestRecord(it) }
                                AdminDeleteFilter.TODAY -> allRecords.count { CrmRepository.recordCallDateIso(it) == today }
                                AdminDeleteFilter.CLOSED -> allRecords.count { it.isClosedBusiness() }
                            }
                        }
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = { Text("${filter.label} ($count)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (filter == AdminDeleteFilter.SUSPECTED_TEST) {
                                    StatusRed.copy(alpha = 0.16f)
                                } else {
                                    GoldAccent.copy(alpha = 0.2f)
                                }
                            ),
                            modifier = Modifier.testTag("admin_delete_filter_${filter.name.lowercase()}")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedIds.size} selected / ${filteredRecords.size} shown",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                val ids = filteredRecords.map { it.id }.filter { it.isNotBlank() }
                                selectedIds.clear()
                                selectedIds.addAll(ids)
                            },
                            enabled = filteredRecords.isNotEmpty() && !isDeleting
                        ) {
                            Text("Select shown")
                        }
                        TextButton(
                            onClick = { selectedIds.clear() },
                            enabled = selectedIds.isNotEmpty() && !isDeleting
                        ) {
                            Text("Clear")
                        }
                    }
                }

                if (!statusMsg.isNullOrBlank()) {
                    Text(
                        text = statusMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusGreen,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusRed,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (filteredRecords.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (activeFilter == AdminDeleteFilter.SUSPECTED_TEST) {
                                "No leftover demo / test records detected. Switch to 'All' to browse every CRM record."
                            } else {
                                "No matching records found."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filteredRecords, key = { it.id.ifBlank { "${it.phone}_${it.createdAtMs}" } }) { rec ->
                            val isChecked = rec.id in selectedIds
                            val isSuspected = isLikelyLegacyTestRecord(rec)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isChecked) {
                                    StatusRed.copy(alpha = 0.08f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isChecked) StatusRed.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isDeleting && rec.id.isNotBlank()) {
                                        if (isChecked) selectedIds.remove(rec.id) else selectedIds.add(rec.id)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            if (rec.id.isNotBlank()) {
                                                if (checked && rec.id !in selectedIds) selectedIds.add(rec.id)
                                                if (!checked) selectedIds.remove(rec.id)
                                            }
                                        },
                                        enabled = !isDeleting && rec.id.isNotBlank()
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = rec.customerName.ifBlank { "Unnamed" },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (isSuspected) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = StatusRed.copy(alpha = 0.14f)
                                                ) {
                                                    Text(
                                                        text = "TEST?",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = StatusRed,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = listOfNotNull(
                                                rec.phone.takeIf { it.isNotBlank() },
                                                rec.company.takeIf { it.isNotBlank() },
                                                CrmRepository.recordCallDateIso(rec).takeIf { it.isNotBlank() }
                                            ).joinToString(" • "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(rec.status.ifBlank { "No status" })
                                                if (rec.dealValue > 0.0) append(" • ${FormatUtils.formatLkr(rec.dealValue)}")
                                                append(" • id:${rec.id.take(18)}")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMono,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))

                Button(
                    onClick = {
                        errorMsg = null
                        statusMsg = null
                        showConfirm = true
                    },
                    enabled = selectedIds.isNotEmpty() && !isDeleting,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_delete_selected_button")
                ) {
                    if (isDeleting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onError
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Deleting from CRM…")
                    } else {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Delete Selected (${selectedIds.size}) from CRM",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (showConfirm) {
        val countToDelete = selectedIds.size
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = StatusRed
                )
            },
            title = { Text("Delete $countToDelete Record(s)?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This permanently deletes the $countToDelete selected record(s) from BOTH Android and Web CRM (crm_records/shared_state). This cannot be undone."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val idsSnapshot = selectedIds.toSet()
                        showConfirm = false
                        isDeleting = true
                        onDeleteRecords(idsSnapshot) { res ->
                            isDeleting = false
                            res.onSuccess { removed ->
                                selectedIds.removeAll(idsSnapshot)
                                statusMsg = if (removed > 0) {
                                    "Deleted $removed record(s) from Android & Web CRM. Refresh Web CRM tab if cached."
                                } else {
                                    "Selected record(s) were already removed on Web CRM."
                                }
                            }.onFailure {
                                errorMsg = it.message ?: "Failed to delete records"
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                    modifier = Modifier.testTag("admin_confirm_bulk_delete_button")
                ) {
                    Text("Delete Permanently")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
