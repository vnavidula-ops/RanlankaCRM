package com.example.callcrm.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneDisabled
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CustomerHistoryTag
import com.example.callcrm.ui.components.CrmRecordCard
import com.example.callcrm.ui.components.EmptyState
import com.example.callcrm.ui.components.SearchBarField
import com.example.callcrm.ui.components.SectionHeader
import com.example.callcrm.ui.components.StatCard
import com.example.callcrm.ui.components.brandAccentText
import com.example.callcrm.ui.motion.pressScale
import com.example.callcrm.ui.motion.staggeredEntrance
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.GoldBright
import com.example.callcrm.ui.theme.MaroonDark
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.StatusBlue
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.util.CustomerIntelligence
import com.example.callcrm.util.FormatUtils

private enum class TodayFilter(val label: String) {
    ALL("All Today & Due"),
    NEEDS_DETAILS("Needs details"),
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
    onQuickRescheduleOneDay: (CrmRecord) -> Unit = { onOpenReschedule(it) },
    onEditRecord: (CrmRecord) -> Unit,
    onToggleRegularCustomer: (CrmRecord, Boolean) -> Unit = { _, _ -> },
    allRecords: List<CrmRecord> = records
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(TodayFilter.ALL) }

    val today = remember { FormatUtils.todayDate() }

    val dedupComparator = remember(allRecords, today) {
        compareByDescending<CrmRecord> { CrmRepository.needsFollowUp(it, allRecords, today) }
            .thenByDescending { !it.followUpDone }
            .thenByDescending { it.isClosedBusiness() }
            .thenByDescending { CrmRepository.isAppointmentOrWillCome(it) }
            .thenByDescending { it.callDate.take(10) }
            .thenByDescending { it.time }
            .thenByDescending { it.id }
    }

    val deduplicatedFollowUps = remember(records, allRecords, today) {
        CrmRepository.dueFollowUps(records = records, allRecords = allRecords, today = today)
            .groupBy { CrmRepository.customerDedupKey(it) }
            .values
            .map { it.sortedWith(dedupComparator).first() }
    }

    val todayItems = remember(records, allRecords, search, filter, today) {
        val base = records
            .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
            .filter { rec ->
                val isTodayCall = rec.callDate.take(10) == today
                val isFollowUp = CrmRepository.needsFollowUp(rec, allRecords, today)
                val isPastDue = CrmRepository.isPreviousDayFollowUp(rec, allRecords, today)

                val isUnlabelled = CustomerIntelligence.isUnlabelled(rec)
                when (filter) {
                    TodayFilter.ALL -> isTodayCall || isFollowUp || isUnlabelled
                    TodayFilter.NEEDS_DETAILS -> isUnlabelled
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
                    it.nic.contains(q, ignoreCase = true) ||
                    it.company.contains(q, ignoreCase = true) ||
                    it.location.contains(q, ignoreCase = true) ||
                    it.note.contains(q, ignoreCase = true)
            }
        }

        searched.sortedWith(
            compareBy<CrmRecord> { it.followUpDone }
                .thenByDescending { CustomerIntelligence.isUnlabelled(it) }
                .thenByDescending { CrmRepository.needsFollowUp(it, allRecords, today) }
                .thenByDescending { it.apptDate.ifBlank { it.callDate } }
                .thenByDescending { it.time }
        )
    }

    val needsDetailsCount = remember(records) {
        records
            .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
            .count { CustomerIntelligence.isUnlabelled(it) }
    }
    val followUpPendingCount = deduplicatedFollowUps.size
    val previousDayCount = remember(deduplicatedFollowUps, allRecords, today) {
        deduplicatedFollowUps.count { CrmRepository.isPreviousDayFollowUp(it, allRecords, today) }
    }
    val callsTodayCount = remember(records, today) {
        records
            .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
            .count { it.callDate.take(10) == today }
    }
    val closedTodayCount = remember(records, today) {
        records
            .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
            .count {
                val closeDay = it.customValues["outcomeDate"].orEmpty().take(10)
                    .ifBlank { it.apptDate.take(10) }
                    .ifBlank { it.callDate.take(10) }
                it.isClosedBusiness() && closeDay == today
            }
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
            Spacer(Modifier.height(10.dp))
            SectionHeader(
                title = "Today & Follow-Ups",
                subtitle = if (previousDayCount > 0) "$previousDayCount from previous days" else "Swipe left to close • right for outcome",
                badgeText = "$followUpPendingCount due",
                badgeColor = if (previousDayCount > 0) StatusRed else GoldAccent
            )

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatCard(
                    label = "Due",
                    value = followUpPendingCount,
                    icon = Icons.Rounded.NotificationsActive,
                    accentColor = if (previousDayCount > 0) StatusRed else GoldAccent,
                    onClick = { filter = TodayFilter.FOLLOW_UPS },
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = "Today",
                    value = callsTodayCount,
                    icon = Icons.Rounded.Call,
                    accentColor = MaroonPrimary,
                    onClick = { filter = TodayFilter.CALLS_TODAY },
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = "Closed",
                    value = closedTodayCount,
                    icon = Icons.Rounded.CheckCircle,
                    accentColor = StatusGreen,
                    modifier = Modifier.weight(1f)
                )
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
                    val label = when {
                        item == TodayFilter.PREVIOUS_DAYS && previousDayCount > 0 ->
                            "${item.label} ($previousDayCount)"
                        item == TodayFilter.NEEDS_DETAILS && needsDetailsCount > 0 ->
                            "${item.label} ($needsDetailsCount)"
                        else -> item.label
                    }
                    FilterChip(
                        selected = filter == item,
                        onClick = { filter = item },
                        label = { Text(label, fontWeight = if (filter == item) FontWeight.SemiBold else FontWeight.Normal) },
                        shape = RoundedCornerShape(999.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaroonPrimary,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = GoldBright
                        )
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            if (todayItems.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        title = "No matching calls or follow-ups",
                        subtitle = "Today's and overdue uncompleted Appointments, Will Come, Follow-Ups, Rescheduled, and manually marked follow-ups appear here.",
                        icon = Icons.Rounded.EventAvailable
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(
                        items = todayItems,
                        key = { _, it -> it.id.ifBlank { "${it.phone}_${it.time}" } }
                    ) { index, record ->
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
                        val isFollowUp = CrmRepository.needsFollowUp(record, allRecords, today)
                        val isEligible = CrmRepository.isFollowUpEligible(record)
                        val isApptOrWillCome = CrmRepository.isAppointmentOrWillCome(record)
                        var menuExpanded by remember(record.id) { mutableStateOf(false) }

                        val currentRecord by rememberUpdatedState(record)
                        val currentIsAppt by rememberUpdatedState(isApptOrWillCome)
                        val currentOnClose by rememberUpdatedState(onOpenCloseDeal)
                        val currentOnReschedule by rememberUpdatedState(onOpenReschedule)
                        val currentOnDone by rememberUpdatedState(onOpenFollowUpDone)

                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { value ->
                                when (value) {
                                    SwipeToDismissBoxValue.EndToStart -> {
                                        currentOnClose(currentRecord)
                                        false
                                    }
                                    SwipeToDismissBoxValue.StartToEnd -> {
                                        if (currentIsAppt) {
                                            currentOnReschedule(currentRecord)
                                        } else {
                                            currentOnDone(currentRecord)
                                        }
                                        false
                                    }
                                    SwipeToDismissBoxValue.Settled -> false
                                }
                            }
                        )

                        val cardBody: @Composable () -> Unit = {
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
                                            if (isFollowUp) {
                                                HorizontalDivider()
                                                DropdownMenuItem(
                                                    text = { Text("Reschedule Tomorrow (+1d)") },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Rounded.Update,
                                                            contentDescription = null,
                                                            tint = StatusBlue
                                                        )
                                                    },
                                                    onClick = {
                                                        menuExpanded = false
                                                        onQuickRescheduleOneDay(record)
                                                    }
                                                )
                                            }
                                            val dialDigits = record.phone.filter { it.isDigit() }
                                            if (dialDigits.length >= 7) {
                                                DropdownMenuItem(
                                                    text = { Text("Call Customer") },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Rounded.Call,
                                                            contentDescription = null,
                                                            tint = brandAccentText()
                                                        )
                                                    },
                                                    onClick = {
                                                        menuExpanded = false
                                                        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${record.phone.trim()}"))
                                                        runCatching { context.startActivity(dialIntent) }
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("WhatsApp Follow-Up") },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Rounded.Chat,
                                                            contentDescription = null,
                                                            tint = StatusGreen
                                                        )
                                                    },
                                                    onClick = {
                                                        menuExpanded = false
                                                        val waNumber = when {
                                                            dialDigits.startsWith("94") && dialDigits.length >= 11 -> dialDigits
                                                            dialDigits.startsWith("0") && dialDigits.length == 10 -> "94${dialDigits.drop(1)}"
                                                            dialDigits.length == 9 -> "94$dialDigits"
                                                            else -> dialDigits
                                                        }
                                                        val greetingName = record.customerName.trim().ifBlank { "Sir/Madam" }
                                                        val msg = Uri.encode("Hello $greetingName, this is a friendly follow-up from Ran Lanka regarding your inquiry. Please let us know a convenient time to visit or call back. Thank you!")
                                                        val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$waNumber?text=$msg"))
                                                        runCatching { context.startActivity(waIntent) }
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
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .pressScale()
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

                        if (!record.isClosedBusiness() && !record.isCancelledStatus()) {
                            SwipeToDismissBox(
                                state = dismissState,
                                modifier = Modifier
                                    .animateItem()
                                    .staggeredEntrance(index),
                                backgroundContent = {
                                    val direction = dismissState.dismissDirection
                                    val isCloseSwipe = direction == SwipeToDismissBoxValue.EndToStart
                                    val isFollowSwipe = direction == SwipeToDismissBoxValue.StartToEnd
                                    val progress = dismissState.progress.coerceIn(0f, 1f)
                                    val iconScale = 0.8f + (progress * 0.35f)
                                    val bgColor by animateColorAsState(
                                        targetValue = when {
                                            isCloseSwipe -> StatusGreen
                                            isFollowSwipe -> MaroonPrimary
                                            else -> Color.Transparent
                                        },
                                        label = "todaySwipeBg"
                                    )

                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(
                                                if (isCloseSwipe) {
                                                    Brush.horizontalGradient(listOf(StatusGreen, GoldAccent))
                                                } else if (isFollowSwipe) {
                                                    Brush.horizontalGradient(listOf(MaroonDark, MaroonPrimary))
                                                } else {
                                                    Brush.horizontalGradient(listOf(bgColor, bgColor))
                                                }
                                            )
                                            .padding(horizontal = 20.dp),
                                        contentAlignment = if (isCloseSwipe) Alignment.CenterEnd else Alignment.CenterStart
                                    ) {
                                        if (isCloseSwipe || isFollowSwipe) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.graphicsLayer {
                                                    scaleX = iconScale
                                                    scaleY = iconScale
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (isCloseSwipe) {
                                                        Icons.Rounded.CheckCircleOutline
                                                    } else if (isApptOrWillCome) {
                                                        Icons.Rounded.Schedule
                                                    } else {
                                                        Icons.Rounded.CheckCircle
                                                    },
                                                    contentDescription = if (isCloseSwipe) "Close Business" else "Follow-Up",
                                                    tint = GoldBright
                                                )
                                                Text(
                                                    text = when {
                                                        isCloseSwipe -> "Close Business"
                                                        isApptOrWillCome -> "Reschedule"
                                                        else -> "Follow-Up Done"
                                                    },
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                )
                                            }
                                        }
                                    }
                                },
                                content = { cardBody() }
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .animateItem()
                                    .staggeredEntrance(index)
                            ) {
                                cardBody()
                            }
                        }
                    }
                }
            }
        }
    }
}
