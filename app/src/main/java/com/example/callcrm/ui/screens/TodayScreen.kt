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
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhoneDisabled
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CustomerHistoryTag
import com.example.callcrm.ui.components.CrmRecordCard
import com.example.callcrm.ui.components.SearchBarField
import com.example.callcrm.ui.theme.StatusBlue
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.util.FormatUtils

private enum class TodayFilter(val label: String) {
    ALL("All Today & Due"),
    FOLLOW_UPS("Follow-Ups"),
    PREVIOUS_DAYS("Previous Days"),
    CALLS_TODAY("Calls Today")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    records: List<CrmRecord>,
    pendingRecordIds: Set<String> = emptySet(),
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onToggleFollowUp: (CrmRecord, Boolean) -> Unit,
    onOpenFollowUpDone: (CrmRecord) -> Unit,
    onOpenVisitedOnly: (CrmRecord) -> Unit,
    onOpenCloseDeal: (CrmRecord) -> Unit,
    onOpenNotVisitedNoAnswer: (CrmRecord) -> Unit,
    onOpenReschedule: (CrmRecord) -> Unit,
    onEditRecord: (CrmRecord) -> Unit,
    onToggleRegularCustomer: (CrmRecord, Boolean) -> Unit = { _, _ -> }
) {
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(TodayFilter.ALL) }

    val today = remember { FormatUtils.todayDate() }

    val dedupComparator = remember(today) {
        compareByDescending<CrmRecord> { CrmRepository.needsFollowUp(it, today) }
            .thenByDescending { !it.followUpDone }
            .thenByDescending { it.isClosedBusiness() }
            .thenByDescending { CrmRepository.isAppointmentOrWillCome(it) }
            .thenByDescending { it.callDate.take(10) }
            .thenByDescending { it.time }
            .thenByDescending { it.id }
    }

    val deduplicatedFollowUps = remember(records, today) {
        records
            .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
            .filter { CrmRepository.needsFollowUp(it, today) }
            .groupBy { CrmRepository.customerDedupKey(it) }
            .values
            .map { it.sortedWith(dedupComparator).first() }
    }

    val todayItems = remember(records, search, filter, today) {
        val base = records
            .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
            .filter { rec ->
                val isTodayCall = rec.callDate.take(10) == today
                val isFollowUp = CrmRepository.needsFollowUp(rec, today)
                val isPastDue = CrmRepository.isPreviousDayFollowUp(rec, today)

                when (filter) {
                    TodayFilter.ALL -> isTodayCall || isFollowUp
                    TodayFilter.FOLLOW_UPS -> isFollowUp
                    TodayFilter.PREVIOUS_DAYS -> isPastDue
                    TodayFilter.CALLS_TODAY -> isTodayCall
                }
            }
            .groupBy { CrmRepository.customerDedupKey(it) }
            .values
            .map { it.sortedWith(dedupComparator).first() }

        val searched = if (search.isBlank()) base else {
            val q = search.trim()
            base.filter {
                it.customerName.contains(q, ignoreCase = true) ||
                    it.phone.contains(q, ignoreCase = true) ||
                    it.company.contains(q, ignoreCase = true) ||
                    it.location.contains(q, ignoreCase = true) ||
                    it.note.contains(q, ignoreCase = true)
            }
        }

        searched.sortedWith(
            compareBy<CrmRecord> { it.followUpDone }
                .thenByDescending { CrmRepository.needsFollowUp(it, today) }
                .thenByDescending { it.apptDate.ifBlank { it.callDate } }
                .thenByDescending { it.time }
        )
    }

    val followUpPendingCount = deduplicatedFollowUps.size
    val previousDayCount = remember(deduplicatedFollowUps, today) {
        deduplicatedFollowUps.count { CrmRepository.isPreviousDayFollowUp(it, today) }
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
                    text = "📞 Today & Follow-Ups",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = if (previousDayCount > 0) {
                            "$followUpPendingCount due ($previousDayCount past)"
                        } else {
                            "$followUpPendingCount due"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            SearchBarField(
                query = search,
                onQueryChange = { search = it },
                placeholder = "Search today & past follow-ups..."
            )

            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TodayFilter.entries) { item ->
                    val label = if (item == TodayFilter.PREVIOUS_DAYS && previousDayCount > 0) {
                        "${item.label} ($previousDayCount)"
                    } else {
                        item.label
                    }
                    FilterChip(
                        selected = filter == item,
                        onClick = { filter = item },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            if (todayItems.isEmpty()) {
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
                            imageVector = Icons.Rounded.EventAvailable,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = "No matching calls or follow-ups",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Today's and previous days' uncompleted Positive, Appointment, Will Come, and manually marked follow-ups appear here.",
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
                    items(todayItems, key = { it.id.ifBlank { "${it.phone}_${it.time}" } }) { record ->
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
                        val isFollowUp = CrmRepository.needsFollowUp(record, today)
                        val isEligible = CrmRepository.isFollowUpEligible(record)
                        val isApptOrWillCome = CrmRepository.isAppointmentOrWillCome(record)
                        var menuExpanded by remember(record.id) { mutableStateOf(false) }

                        CrmRecordCard(
                            record = record,
                            isRegular = isRegular,
                            isNewCustomer = isNewCustomer,
                            isRegularCaller = isRegularCaller,
                            isManualRegular = isManualRegularOnly,
                            isPendingSync = record.id in pendingRecordIds,
                            showFollowUpCheckbox = isEligible,
                            onToggleFollowUp = { checked ->
                                if (checked && isFollowUp && !isApptOrWillCome) {
                                    onOpenFollowUpDone(record)
                                } else {
                                    onToggleFollowUp(record, checked)
                                }
                            },
                            onToggleRegularCustomer = { makeRegular ->
                                onToggleRegularCustomer(record, makeRegular)
                            },
                            onClick = { onEditRecord(record) },
                            trailingMenuContent = {
                                if (isFollowUp || isEligible) {
                                    Box {
                                        IconButton(
                                            onClick = { menuExpanded = true },
                                            modifier = Modifier.testTag("followup_menu_${record.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.MoreVert,
                                                contentDescription = "Follow-Up Outcome Actions",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = menuExpanded,
                                            onDismissRequest = { menuExpanded = false }
                                        ) {
                                            if (isApptOrWillCome) {
                                                DropdownMenuItem(
                                                    text = { Text("Not Visited / Not Answer") },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Rounded.PhoneDisabled,
                                                            contentDescription = null,
                                                            tint = StatusRed
                                                        )
                                                    },
                                                    onClick = {
                                                        menuExpanded = false
                                                        onOpenNotVisitedNoAnswer(record)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Visited Only (Add Reason)") },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Rounded.Storefront,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                    },
                                                    onClick = {
                                                        menuExpanded = false
                                                        onOpenVisitedOnly(record)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Close Business") },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Rounded.CheckCircleOutline,
                                                            contentDescription = null,
                                                            tint = StatusGreen
                                                        )
                                                    },
                                                    onClick = {
                                                        menuExpanded = false
                                                        onOpenCloseDeal(record)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Reschedule") },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Rounded.Schedule,
                                                            contentDescription = null,
                                                            tint = StatusBlue
                                                        )
                                                    },
                                                    onClick = {
                                                        menuExpanded = false
                                                        onOpenReschedule(record)
                                                    }
                                                )
                                            } else {
                                                DropdownMenuItem(
                                                    text = { Text("Follow-Up Done") },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Rounded.CheckCircleOutline,
                                                            contentDescription = null,
                                                            tint = StatusGreen
                                                        )
                                                    },
                                                    onClick = {
                                                        menuExpanded = false
                                                        onOpenFollowUpDone(record)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        ) {
                            if (isFollowUp) {
                                Spacer(Modifier.height(4.dp))
                                if (isApptOrWillCome) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { onOpenVisitedOnly(record) },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Storefront,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(" Visited", style = MaterialTheme.typography.labelMedium)
                                        }

                                        Button(
                                            onClick = { onOpenCloseDeal(record) },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1.1f)
                                        ) {
                                            Icon(
                                                Icons.Rounded.CheckCircleOutline,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(" Closed", style = MaterialTheme.typography.labelMedium)
                                        }

                                        OutlinedButton(
                                            onClick = { onOpenNotVisitedNoAnswer(record) },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusRed),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(" Not Visited", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                } else {
                                    Button(
                                        onClick = { onOpenFollowUpDone(record) },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("followup_done_button_${record.id}")
                                    ) {
                                        Icon(
                                            Icons.Rounded.CheckCircleOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text("  Follow-Up Done", style = MaterialTheme.typography.labelLarge)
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
