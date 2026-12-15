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
import androidx.compose.material.icons.rounded.Storefront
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
import com.example.callcrm.ui.components.CrmRecordCard
import com.example.callcrm.ui.components.SearchBarField
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.util.FormatUtils

private enum class TodayFilter(val label: String) {
    ALL("All Today"),
    FOLLOW_UPS("Follow-Ups Today"),
    CALLS_TODAY("Calls Today")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    records: List<CrmRecord>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onToggleFollowUp: (CrmRecord, Boolean) -> Unit,
    onMarkVisitedOnly: (CrmRecord) -> Unit,
    onOpenCloseDeal: (CrmRecord) -> Unit,
    onResolveNoAnswer: (CrmRecord) -> Unit,
    onEditRecord: (CrmRecord) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(TodayFilter.ALL) }

    val today = remember { FormatUtils.todayDate() }
    val regularKeys = remember(records) { CrmRepository.regularPhoneKeys(records) }

    val todayItems = remember(records, search, filter, today) {
        val base = records.filter { rec ->
            val isTodayCall = rec.callDate.take(10) == today
            // Strictly only Will Come / Appointment scheduled for TODAY
            val isTodayFollowUp = CrmRepository.needsFollowUp(rec, today)

            when (filter) {
                TodayFilter.ALL -> isTodayCall || isTodayFollowUp
                TodayFilter.FOLLOW_UPS -> isTodayFollowUp
                TodayFilter.CALLS_TODAY -> isTodayCall
            }
        }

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
                .thenByDescending { it.callDate }
                .thenByDescending { it.time }
        )
    }

    val followUpPendingCount = remember(records, today) {
        records.count { CrmRepository.needsFollowUp(it, today) }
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
                        text = "$followUpPendingCount due today",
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
                placeholder = "Search today's calls & follow-ups..."
            )

            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TodayFilter.entries) { item ->
                    FilterChip(
                        selected = filter == item,
                        onClick = { filter = item },
                        label = { Text(item.label) }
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
                            text = "Positive calls, Appointments, Will Come, and manually marked follow-ups appear here.",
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
                        val isRegular = FormatUtils.normalizePhoneKey(record.phone) in regularKeys
                        val isFollowUp = CrmRepository.needsFollowUp(record, today)
                        val isEligible = CrmRepository.isFollowUpEligible(record)

                        CrmRecordCard(
                            record = record,
                            isRegular = isRegular,
                            showFollowUpCheckbox = isEligible,
                            onToggleFollowUp = { checked -> onToggleFollowUp(record, checked) },
                            onClick = { onEditRecord(record) }
                        ) {
                            if (isFollowUp) {
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onMarkVisitedOnly(record) },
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
                                        onClick = { onResolveNoAnswer(record) },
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
                                        Text(" Cancel", style = MaterialTheme.typography.labelMedium)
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
