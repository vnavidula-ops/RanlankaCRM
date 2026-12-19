package com.example.callcrm.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CustomerHistoryTag
import com.example.callcrm.ui.components.CrmRecordCard
import com.example.callcrm.ui.components.SearchBarField
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.util.FormatUtils

private enum class QueueFilter(val label: String) {
    TODAY_QUEUE("Today's Queue"),
    VISITED("Visited Only"),
    CLOSED_CUSTOMERS("Closed Customers"),
    APPOINTMENTS("Appointments")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(
    records: List<CrmRecord>,
    pendingRecordIds: Set<String> = emptySet(),
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onMarkVisitedOnly: (CrmRecord) -> Unit,
    onOpenCloseDeal: (CrmRecord) -> Unit,
    onOpenCancel: (CrmRecord) -> Unit,
    onEditRecord: (CrmRecord) -> Unit,
    onOpenPhotoClose: () -> Unit = {},
    canViewSlipPhoto: (CrmRecord) -> Boolean = { false },
    onViewSlipPhoto: (CrmRecord) -> Unit = {},
    onToggleRegularCustomer: (CrmRecord, Boolean) -> Unit = { _, _ -> }
) {
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(QueueFilter.TODAY_QUEUE) }
    val today = remember { FormatUtils.todayDate() }

    val queueItems = remember(records, search, filter, today) {
        fun effectiveVisitOrCloseDay(rec: CrmRecord): String {
            return rec.customValues["outcomeDate"].orEmpty().take(10)
                .ifBlank { rec.apptDate.take(10) }
                .ifBlank { rec.callDate.take(10) }
        }

        val distinct = records.distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
        val base = when (filter) {
            QueueFilter.TODAY_QUEUE -> {
                distinct.filter { rec ->
                    if (rec.isClosedBusiness() || rec.isCancelledStatus()) return@filter false
                    val isApptOrWillCome = rec.status.equals("Appointment", true) ||
                        rec.status.equals("Will Come", true) ||
                        rec.status.equals("Rescheduled", true) ||
                        rec.callType.equals("Appointment", true) ||
                        rec.callType.equals("Will Come", true)
                    val isVisitedOnly = rec.status.equals("Visited Only", true) ||
                        rec.status.equals("Without Call Visit", true)

                    when {
                        rec.isWalkIn -> effectiveVisitOrCloseDay(rec) == today
                        isVisitedOnly -> effectiveVisitOrCloseDay(rec) == today
                        isApptOrWillCome -> rec.apptDate.take(10) == today
                        else -> false
                    }
                }.groupBy { CrmRepository.customerDedupKey(it) }
                    .values
                    .map { group ->
                        group.sortedWith(
                            compareByDescending<CrmRecord> { it.isWalkIn }
                                .thenByDescending { it.time }
                                .thenByDescending { it.id }
                        ).first()
                    }
            }
            QueueFilter.VISITED -> {
                distinct.filter { rec ->
                    !rec.isClosedBusiness() && !rec.isCancelledStatus() &&
                        (rec.status.equals("Visited Only", true) || rec.status.equals("Without Call Visit", true)) &&
                        effectiveVisitOrCloseDay(rec) == today
                }.groupBy { CrmRepository.customerDedupKey(it) }
                    .values
                    .map { group ->
                        group.sortedByDescending { it.time }.first()
                    }
            }
            QueueFilter.CLOSED_CUSTOMERS -> {
                distinct.filter { rec ->
                    rec.isClosedBusiness() && effectiveVisitOrCloseDay(rec) == today
                }
            }
            QueueFilter.APPOINTMENTS -> {
                // Strictly today's appointments only (past data lives on web CRM)
                distinct.filter { rec ->
                    val isApptOrCancelled = rec.status.equals("Appointment", true) ||
                        rec.status.equals("Will Come", true) ||
                        rec.status.equals("Rescheduled", true) ||
                        rec.callType.equals("Appointment", true) ||
                        rec.callType.equals("Will Come", true) ||
                        rec.isCancelledStatus()
                    val apptDay = rec.apptDate.take(10).ifBlank { rec.callDate.take(10) }
                    isApptOrCancelled && apptDay == today
                }.groupBy { CrmRepository.customerDedupKey(it) }
                    .values
                    .map { group ->
                        group.sortedWith(
                            compareByDescending<CrmRecord> { !it.isCancelledStatus() }
                                .thenByDescending { it.time }
                                .thenByDescending { it.id }
                        ).first()
                    }
            }
        }

        val searched = if (search.isBlank()) base else {
            val q = search.trim()
            base.filter {
                it.customerName.contains(q, ignoreCase = true) ||
                    it.phone.contains(q, ignoreCase = true) ||
                    it.branch.contains(q, ignoreCase = true) ||
                    it.company.contains(q, ignoreCase = true) ||
                    it.note.contains(q, ignoreCase = true)
            }
        }

        searched.sortedWith(
            compareByDescending<CrmRecord> { it.isWalkIn }
                .thenByDescending { it.apptDate }
                .thenByDescending { it.callDate }
                .thenByDescending { it.time }
        )
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "💎 Visit & Deal Queue",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onOpenPhotoClose,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("queue_photo_close_button")
                    ) {
                        Icon(
                            Icons.Rounded.CameraAlt,
                            contentDescription = "Photo to Closed Business",
                            modifier = Modifier.size(16.dp)
                        )
                        Text(" Photo Close", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${queueItems.size} shown",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            SearchBarField(
                query = search,
                onQueryChange = { search = it },
                placeholder = "Search walk-ins, appointments, branch..."
            )

            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(QueueFilter.entries) { item ->
                    FilterChip(
                        selected = filter == item,
                        onClick = { filter = item },
                        label = { Text(item.label) }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            if (queueItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Diamond,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f),
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = when (filter) {
                                QueueFilter.TODAY_QUEUE -> "Today's queue is clear"
                                QueueFilter.VISITED -> "No Visited Only customers today"
                                QueueFilter.CLOSED_CUSTOMERS -> "No Closed Customers today"
                                QueueFilter.APPOINTMENTS -> "No appointments today"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = when (filter) {
                                QueueFilter.TODAY_QUEUE -> "Only today's Appointments, Will Come, and Direct Walk-Ins appear here."
                                QueueFilter.VISITED -> "Only today's Visited Only customers appear here. Past records are on Web CRM."
                                QueueFilter.CLOSED_CUSTOMERS -> "Only today's closed deals appear here. Past closed history is on Web CRM."
                                QueueFilter.APPOINTMENTS -> "Only today's scheduled appointments appear here."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(queueItems, key = { it.id.ifBlank { "${it.phone}_${it.time}" } }) { record ->
                        val history = remember(record, records, today) {
                            CrmRepository.customerHistoryInfo(
                                phone = record.phone,
                                records = records,
                                targetDate = today,
                                currentRecordId = record.id
                            )
                        }
                        val isRegular = history.tag == CustomerHistoryTag.REGULAR_CUSTOMER
                        val isNewCustomer = history.tag == CustomerHistoryTag.NEW_CUSTOMER ||
                            (history.tag == CustomerHistoryTag.NONE && record.isClosedBusiness())
                        val isRegularCaller = history.tag == CustomerHistoryTag.REGULAR_CALLER
                        val isManualRegularOnly = isRegular && history.closedDealCount < 2
                        val showActions = !record.isClosedBusiness() && !record.isCancelledStatus()

                        CrmRecordCard(
                            record = record,
                            isRegular = isRegular,
                            isNewCustomer = isNewCustomer,
                            isRegularCaller = isRegularCaller,
                            isManualRegular = isManualRegularOnly,
                            isPendingSync = record.id in pendingRecordIds,
                            onToggleRegularCustomer = { makeRegular ->
                                onToggleRegularCustomer(record, makeRegular)
                            },
                            onClick = { onEditRecord(record) }
                        ) {
                            if (showActions) {
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (!record.status.equals("Visited Only", ignoreCase = true)) {
                                        OutlinedButton(
                                            onClick = { onMarkVisitedOnly(record) },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Storefront,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(" Visited", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }

                                    Button(
                                        onClick = { onOpenCloseDeal(record) },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1.3f)
                                    ) {
                                        Icon(
                                            Icons.Rounded.CheckCircleOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(" Closed Business", style = MaterialTheme.typography.labelMedium)
                                    }

                                    OutlinedButton(
                                        onClick = { onOpenCancel(record) },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusRed),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Not arrived / Cancel",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            } else {
                                val hasSlipPhoto = record.customValues["photoStoragePath"]?.isNotBlank() == true
                                if (hasSlipPhoto && canViewSlipPhoto(record)) {
                                    Spacer(Modifier.height(4.dp))
                                    OutlinedButton(
                                        onClick = { onViewSlipPhoto(record) },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("queue_view_slip_photo_button")
                                    ) {
                                        Icon(
                                            Icons.Rounded.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            "  View Private Slip Photo",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
