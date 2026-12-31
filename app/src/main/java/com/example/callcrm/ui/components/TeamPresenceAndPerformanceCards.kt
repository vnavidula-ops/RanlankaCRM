package com.example.callcrm.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.callcrm.data.PettyCashCodec
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.model.PettyCashEntry
import com.example.callcrm.model.TeamMemberPresence
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.util.FormatUtils

/**
 * Super Admin-ONLY attendance & activity cards showing every Staff / Boss / Admin member's
 * current Online/Offline status, today's Online time, Off time, and Monthly Active Days.
 * NEVER render this composable for Admin, Boss, Manager, or Staff.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SuperAdminPresenceCardsSection(
    presenceList: List<TeamMemberPresence>,
    accessControl: CrmAccessControlConfig,
    onRefresh: () -> Unit = {}
) {
    val today = remember { FormatUtils.todayDate() }
    val nowMs = System.currentTimeMillis()
    var selectedMonthAnchor by remember { mutableStateOf(today) }
    val selectedMonthPrefix = remember(selectedMonthAnchor) { selectedMonthAnchor.take(7) }
    val monthLabel = remember(selectedMonthAnchor) { FormatUtils.formatMonthLabel(selectedMonthAnchor) }

    // Merge known accounts so Super Admin sees cards even for members who haven't opened the app today
    val mergedCards = remember(presenceList, accessControl.accounts, today, nowMs) {
        val byEmail = linkedMapOf<String, TeamMemberPresence>()
        presenceList.forEach { p ->
            val key = p.ownerEmail.trim().lowercase().ifBlank { p.ownerUid }
            byEmail[key] = p
        }
        accessControl.accounts.forEach { acc ->
            val key = acc.email.trim().lowercase().ifBlank { acc.uid }
            if (key !in byEmail) {
                byEmail[key] = TeamMemberPresence(
                    ownerUid = acc.uid,
                    ownerEmail = acc.email.trim().lowercase(),
                    ownerName = acc.displayName.ifBlank { acc.email.substringBefore('@') },
                    ownerRole = acc.role.name,
                    isOnline = false
                )
            }
        }
        byEmail.values.sortedWith(
            compareByDescending<TeamMemberPresence> { it.isEffectivelyOnline(nowMs, today) }
                .thenBy { roleSortOrder(it.ownerRole) }
                .thenBy { it.ownerName.lowercase() }
        )
    }

    val onlineCount = mergedCards.count { it.isEffectivelyOnline(nowMs, today) }

    GoldBorderCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("super_admin_presence_section"),
        contentPadding = PaddingValues(16.dp),
        cornerRadius = 20.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Groups, contentDescription = null, tint = GoldAccent)
                    Column {
                        Text(
                            text = "Team Attendance & Activity",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Super Admin Only • $onlineCount/${mergedCards.size} Online now",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (onlineCount > 0) StatusGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("super_admin_presence_refresh")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh team activity", tint = brandAccentText())
                }
            }

            // Month switcher for Monthly Active Days
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { selectedMonthAnchor = FormatUtils.shiftMonth(selectedMonthAnchor, -1) }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous month")
                    }
                    Text(
                        text = "Active Days • $monthLabel",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = brandAccentText()
                    )
                    IconButton(onClick = { selectedMonthAnchor = FormatUtils.shiftMonth(selectedMonthAnchor, 1) }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next month")
                    }
                }
            }

            if (mergedCards.isEmpty()) {
                Text(
                    text = "No team activity recorded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                mergedCards.forEach { member ->
                    val isOnlineNow = member.isEffectivelyOnline(nowMs, today)
                    val sameDay = member.lastDate == today
                    val onlineTimeText = if (sameDay && member.firstOnlineAtToday.isNotBlank()) member.firstOnlineAtToday else "—"
                    val offTimeText = when {
                        isOnlineNow -> "Active now"
                        sameDay && member.lastOfflineAtToday.isNotBlank() -> member.lastOfflineAtToday
                        sameDay && member.lastOnlineAtToday.isNotBlank() -> member.lastOnlineAtToday
                        else -> "—"
                    }
                    val activeDays = member.monthlyActiveDaysCount(selectedMonthPrefix)

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isOnlineNow) StatusGreen.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(
                            1.dp,
                            if (isOnlineNow) StatusGreen.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(if (isOnlineNow) StatusGreen else Color.Gray.copy(alpha = 0.55f))
                                    )
                                    Column {
                                        Text(
                                            text = "${roleEmoji(member.ownerRole)} ${member.ownerName.ifBlank { member.ownerEmail.substringBefore('@') }}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = roleDisplayName(member.ownerRole),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isOnlineNow) StatusGreen.copy(alpha = 0.14f) else Color.Gray.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = if (isOnlineNow) "ONLINE" else "OFFLINE",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isOnlineNow) statusSuccessText() else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                PresenceStatPill("Online:", onlineTimeText)
                                PresenceStatPill("Off:", offTimeText)
                                PresenceStatPill("Active Days:", "$activeDays day(s)", highlight = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresenceStatPill(label: String, value: String, highlight: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (highlight) GoldAccent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (highlight) GoldAccent.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = if (highlight) brandAccentText() else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * Compact overview for Admin / Boss / Manager WITHOUT `canViewAllSummary`:
 * Shows ONLY Staff Online status (NO online/off timestamps, NO monthly active days!)
 * plus Total Saved Calls, Closed Business count & LKR value, and today Petty Cash summary.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminCompactOverviewSection(
    presenceList: List<TeamMemberPresence>,
    totalSavedCalls: Int,
    closedDealsCount: Int,
    closedVolumeLkr: Double,
    todayPettyCash: List<PettyCashEntry>,
    periodDisplay: String,
    canSeeFullSummary: Boolean,
    onRefreshPresence: () -> Unit = {}
) {
    val today = remember { FormatUtils.todayDate() }
    val nowMs = System.currentTimeMillis()
    val onlineStaff = remember(presenceList, nowMs, today) {
        presenceList.filter { p ->
            p.ownerRole.equals(CrmUserRole.STAFF.name, ignoreCase = true) &&
                p.isEffectivelyOnline(nowMs, today)
        }
    }
    val cashTotals = remember(todayPettyCash) { PettyCashCodec.computeTotals(todayPettyCash) }

    GoldBorderCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_compact_overview_card"),
        contentPadding = PaddingValues(16.dp),
        cornerRadius = 20.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Team Snapshot",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = periodDisplay,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRefreshPresence, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh staff online", tint = brandAccentText())
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OverviewTile("Saved Calls", "$totalSavedCalls", brandAccentText(), Modifier.weight(1f))
                OverviewTile("Closed Deals", "$closedDealsCount", statusSuccessText(), Modifier.weight(1f))
            }
            OverviewTile("Closed Volume", FormatUtils.formatLkr(closedVolumeLkr), GoldAccent, Modifier.fillMaxWidth())

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            Text(
                text = "Staff Online Now (${onlineStaff.size})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (onlineStaff.isNotEmpty()) statusSuccessText() else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (onlineStaff.isEmpty()) {
                Text(
                    text = "No staff currently online.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    onlineStaff.forEach { staff ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = StatusGreen.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(StatusGreen)
                                )
                                Text(
                                    text = staff.ownerName.ifBlank { "Staff" },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = StatusGreen
                                )
                            }
                        }
                    }
                }
            }

            if (todayPettyCash.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Petty Cash (Today)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "In ${FormatUtils.formatLkr(cashTotals.totalDepositsLkr)} • Out ${FormatUtils.formatLkr(cashTotals.totalExpensesLkr)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!canSeeFullSummary) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = GoldAccent.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Full All Summary, Staff Performance & Company Performance are visible only to Super Admin and selected Admins.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class StaffPerfRow(
    val name: String,
    val callsSaved: Int,
    val closedDeals: Int,
    val volumeLkr: Double
)

/**
 * Detailed Staff Performance & Today Petty Cash breakdown — visible ONLY to Super Admin
 * and selected Admins granted `canViewAllSummary`.
 */
@Composable
fun StaffAndPettyCashPerformanceSection(
    periodRecords: List<CrmRecord>,
    todayPettyCash: List<PettyCashEntry>,
    periodDisplay: String
) {
    val staffRows = remember(periodRecords) {
        periodRecords
            .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
            .groupBy { it.createdByName.trim().ifBlank { "Unassigned" } }
            .map { (name, list) ->
                val closed = list.filter { it.isClosedBusiness() }
                StaffPerfRow(
                    name = name,
                    callsSaved = list.size,
                    closedDeals = closed.size,
                    volumeLkr = closed.sumOf { it.dealValue }
                )
            }
            .sortedWith(compareByDescending<StaffPerfRow> { it.volumeLkr }.thenByDescending { it.callsSaved })
    }
    val cashTotals = remember(todayPettyCash) { PettyCashCodec.computeTotals(todayPettyCash) }

    GoldBorderCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("staff_performance_card"),
        contentPadding = PaddingValues(16.dp),
        cornerRadius = 20.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.TrendingUp, contentDescription = null, tint = GoldAccent)
                Column {
                    Text(
                        text = "Staff Performance",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = periodDisplay,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (staffRows.isEmpty()) {
                Text(
                    text = "No staff entries in this period.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                staffRows.forEachIndexed { idx, row ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${row.callsSaved} saved • ${row.closedDeals} closed",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = FormatUtils.formatLkr(row.volumeLkr),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = brandAccentText()
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(18.dp))
                    Text("Today Petty Cash (${todayPettyCash.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = FormatUtils.formatLkr(cashTotals.netBalanceLkr),
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                    fontWeight = FontWeight.Bold,
                    color = if (cashTotals.netBalanceLkr >= 0) statusSuccessText() else statusErrorText()
                )
            }
            Text(
                text = "Deposits: ${FormatUtils.formatLkr(cashTotals.totalDepositsLkr)} • Expenses: ${FormatUtils.formatLkr(cashTotals.totalExpensesLkr)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Self-service password change card for ANY signed-in role (Staff, Manager, Boss, Admin, Super Admin).
 */
@Composable
fun ChangeOwnPasswordCard(
    userEmail: String,
    onChangeOwnPassword: (currentPw: String, newPw: String, onResult: (Result<Unit>) -> Unit) -> Unit
) {
    var currentPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var confirmPw by remember { mutableStateOf("") }
    var showPasswords by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    GoldBorderCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("change_own_password_card"),
        contentPadding = PaddingValues(18.dp),
        cornerRadius = 20.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, tint = GoldAccent)
                Text(
                    text = "Change My Password",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (userEmail.isNotBlank()) {
                Text(
                    text = userEmail,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val visual = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation()
            OutlinedTextField(
                value = currentPw,
                onValueChange = { currentPw = it; statusMsg = null },
                label = { Text("Current Password") },
                singleLine = true,
                visualTransformation = visual,
                trailingIcon = {
                    IconButton(onClick = { showPasswords = !showPasswords }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = if (showPasswords) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Toggle password visibility"
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("own_pw_current_input")
            )
            OutlinedTextField(
                value = newPw,
                onValueChange = { newPw = it; statusMsg = null },
                label = { Text("New Password (min 6 chars)") },
                singleLine = true,
                visualTransformation = visual,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("own_pw_new_input")
            )
            OutlinedTextField(
                value = confirmPw,
                onValueChange = { confirmPw = it; statusMsg = null },
                label = { Text("Confirm New Password") },
                singleLine = true,
                visualTransformation = visual,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("own_pw_confirm_input")
            )

            statusMsg?.let { (ok, msg) ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ok) StatusGreen else StatusRed,
                    fontWeight = FontWeight.Medium
                )
            }

            Button(
                enabled = !isSaving && currentPw.isNotBlank() && newPw.length >= 6,
                onClick = {
                    if (newPw != confirmPw) {
                        statusMsg = false to "New passwords do not match."
                        return@Button
                    }
                    isSaving = true
                    onChangeOwnPassword(currentPw, newPw) { res ->
                        isSaving = false
                        res.onSuccess {
                            currentPw = ""
                            newPw = ""
                            confirmPw = ""
                            statusMsg = true to "✓ Password updated successfully."
                        }.onFailure { err ->
                            statusMsg = false to (err.message ?: "Could not update password.")
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("own_pw_save_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text("Update My Password", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun roleSortOrder(roleRaw: String): Int = when (roleRaw.uppercase()) {
    "SUPER_ADMIN" -> 0
    "ADMIN" -> 1
    "BOSS" -> 2
    "MANAGER" -> 3
    else -> 4
}

private fun roleEmoji(roleRaw: String): String = when (roleRaw.uppercase()) {
    "SUPER_ADMIN" -> CrmUserRole.SUPER_ADMIN.badgeEmoji
    "ADMIN" -> CrmUserRole.ADMIN.badgeEmoji
    "BOSS" -> CrmUserRole.BOSS.badgeEmoji
    "MANAGER" -> CrmUserRole.MANAGER.badgeEmoji
    else -> CrmUserRole.STAFF.badgeEmoji
}

private fun roleDisplayName(roleRaw: String): String = when (roleRaw.uppercase()) {
    "SUPER_ADMIN" -> CrmUserRole.SUPER_ADMIN.displayName
    "ADMIN" -> CrmUserRole.ADMIN.displayName
    "BOSS" -> CrmUserRole.BOSS.displayName
    "MANAGER" -> CrmUserRole.MANAGER.displayName
    else -> CrmUserRole.STAFF.displayName
}
