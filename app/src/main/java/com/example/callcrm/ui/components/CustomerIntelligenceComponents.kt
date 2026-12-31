package com.example.callcrm.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.LeadSourceItem
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.GoldBright
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonDark
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.StatusAmber
import com.example.callcrm.ui.theme.StatusBlue
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.util.CustomerIntelligence
import com.example.callcrm.util.CustomerMetaKeys
import com.example.callcrm.util.CustomerProfile
import com.example.callcrm.util.DefaultLeadSources
import com.example.callcrm.util.DuplicateGroup
import com.example.callcrm.util.FormatUtils
import com.example.callcrm.util.LeadSourceAnalytics
import com.example.callcrm.util.LeadSourceBreakdownRow

/**
 * Maroon -> Gold luxury spectrum for stacked horizontal lead-source bar.
 */
private val LeadSourceSpectrum = listOf(
    Color(0xFF6E0840),
    Color(0xFF8B0A50),
    Color(0xFFA6296A),
    Color(0xFFB85B2E),
    Color(0xFFC29A2D),
    Color(0xFFD4A849),
    Color(0xFFE3B857),
    Color(0xFF2E8B57),
    Color(0xFF3E6E9E),
    Color(0xFF7A6A70)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LeadSourceChipPicker(
    selectedSource: String,
    knownSource: String = "",
    otherText: String = "",
    referredByText: String = "",
    leadSources: List<LeadSourceItem> = DefaultLeadSources.defaultItems,
    allRecords: List<CrmRecord> = emptyList(),
    collapseWhenKnown: Boolean = true,
    onSelectSource: (String) -> Unit,
    onOtherTextChange: (String) -> Unit = {},
    onReferredByChange: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val activeSources = remember(leadSources) {
        (leadSources.ifEmpty { DefaultLeadSources.defaultItems })
            .filter { it.enabled }
            .sortedBy { it.order }
    }
    val hasKnown = knownSource.isNotBlank() && !knownSource.equals(DefaultLeadSources.UNKNOWN, true)
    var expanded by remember(knownSource, collapseWhenKnown) {
        mutableStateOf(!(collapseWhenKnown && hasKnown))
    }

    val effectiveValue = selectedSource.ifBlank { if (hasKnown) knownSource else "" }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(
            1.dp,
            if (effectiveValue.isBlank()) StatusAmber.copy(alpha = 0.45f) else GoldAccent.copy(alpha = 0.45f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Campaign,
                        contentDescription = null,
                        tint = if (effectiveValue.isBlank()) StatusAmber else GoldAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "How did you find us?",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = DefaultLeadSources.SINHALA_PROMPT,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (effectiveValue.isBlank()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = StatusAmber.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "Ask source",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusAmber,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else if (!expanded) {
                    TextButton(
                        onClick = { expanded = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("lead_source_change_button")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Change", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (!expanded && hasKnown) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = GoldAccent.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.55f)),
                    modifier = Modifier.clickable { expanded = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = brandAccentText(), modifier = Modifier.size(15.dp))
                        Text(
                            text = "Source: $effectiveValue, tap to change",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = brandAccentText()
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeSources.forEach { item ->
                            val selected = effectiveValue.equals(item.label, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onSelectSource(if (selected) "" else item.label)
                                },
                                label = {
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                shape = RoundedCornerShape(999.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldAccent,
                                    selectedLabelColor = Color(0xFF1E1216)
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    selectedBorderColor = MaroonPrimary.copy(alpha = 0.45f),
                                    borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier.testTag("lead_source_chip_${item.id}")
                            )
                        }
                    }

                    if (effectiveValue.equals("Other", ignoreCase = true)) {
                        OutlinedTextField(
                            value = otherText,
                            onValueChange = onOtherTextChange,
                            label = { Text("Specify source") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (effectiveValue.contains("Referral", ignoreCase = true) ||
                        effectiveValue.contains("Friend", ignoreCase = true)
                    ) {
                        var query by remember(referredByText) { mutableStateOf(referredByText) }
                        val matches = remember(query, allRecords) {
                            if (query.trim().length < 2) emptyList()
                            else {
                                allRecords
                                    .filter {
                                        it.customerName.contains(query.trim(), true) ||
                                            it.phone.contains(query.trim())
                                    }
                                    .distinctBy { FormatUtils.normalizePhoneKey(it.phone).ifBlank { it.customerName } }
                                    .take(4)
                            }
                        }
                        OutlinedTextField(
                            value = query,
                            onValueChange = {
                                query = it
                                onReferredByChange(it)
                            },
                            label = { Text("Referred by (optional customer search)") },
                            leadingIcon = { Icon(Icons.Rounded.PersonSearch, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (matches.isNotEmpty() && matches.none { it.customerName.equals(query, true) }) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                matches.forEach { m ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            val label = "${m.customerName.ifBlank { "Customer" }} (${m.phone})"
                                            query = label
                                            onReferredByChange(label)
                                        },
                                        label = { Text(m.customerName.ifBlank { m.phone }, maxLines = 1) }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExistingCustomerCheckBanner(
    phone: String,
    customerName: String,
    records: List<CrmRecord>,
    targetDate: String = FormatUtils.todayDate(),
    onAutoFillExisting: (CustomerProfile) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val digitsCount = phone.count { it.isDigit() }
    val existingProfile = remember(phone, records, targetDate) {
        if (digitsCount >= 9) CustomerIntelligence.findProfileByPhone(phone, records, targetDate) else null
    }
    var dismissedSoftMatchKey by remember(customerName, phone) { mutableStateOf("") }
    val softMatches = remember(customerName, phone, records, existingProfile, dismissedSoftMatchKey) {
        if (existingProfile != null || customerName.trim().length < 4) emptyList()
        else CustomerIntelligence.findSoftNameMatches(customerName, phone, records, targetDate)
            .filterNot { it.profile.phoneKey == dismissedSoftMatchKey }
    }
    val todayCompanies = remember(phone, records, targetDate) {
        if (digitsCount >= 9) CustomerIntelligence.companiesContactedOnDate(phone, records, targetDate)
        else emptyList()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (existingProfile != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaroonPrimary.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("existing_customer_banner")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Existing customer: ${existingProfile.primaryName.ifBlank { existingProfile.primaryPhone }}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = brandAccentText()
                            )
                            val last = existingProfile.lastInteraction
                            if (last != null) {
                                Text(
                                    text = "Last: ${last.callType.ifBlank { last.status }} • ${last.company.ifBlank { last.showroom }} • ${last.callDate.ifBlank { existingProfile.lastContactDate }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (existingProfile.primaryName.isNotBlank() &&
                            !customerName.equals(existingProfile.primaryName, ignoreCase = true)
                        ) {
                            TextButton(
                                onClick = { onAutoFillExisting(existingProfile) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Auto-fill", fontWeight = FontWeight.Bold, color = brandAccentText())
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (existingProfile.isRegularCustomer) {
                            SmallStatusBadge("Regular buyer", StatusGreen)
                        } else if (existingProfile.isPreviousBuyer) {
                            SmallStatusBadge("Previous buyer", StatusGreen)
                        } else if (existingProfile.isRegularCaller) {
                            SmallStatusBadge("Regular caller", StatusBlue)
                        }
                        if (existingProfile.hasPendingFollowUp) {
                            SmallStatusBadge("Pending follow-up", StatusAmber)
                        }
                        existingProfile.contactedCompanies.take(4).forEach { code ->
                            SmallStatusBadge(code, MaroonPrimary)
                        }
                    }

                    if (todayCompanies.size >= 2) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StatusAmber.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = "Multi-company today • Called ${todayCompanies.size} companies today: ${todayCompanies.joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusAmber,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Text(
                        text = "Saving adds a new interaction to this customer profile (no duplicate created).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (softMatches.isNotEmpty()) {
            val top = softMatches.first()
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StatusAmber.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("possible_match_banner")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = StatusAmber)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Possible match: ${top.profile.primaryName}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = StatusAmber
                        )
                        Text(
                            text = "Existing phone: ${top.profile.primaryPhone} • ${(top.similarity * 100).toInt()}% similar name (never auto-merged)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = { onAutoFillExisting(top.profile) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Use", fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { dismissedSoftMatchKey = top.profile.phoneKey }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Ignore possible match")
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallStatusBadge(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(0.5.dp, color.copy(alpha = 0.35f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LeadSourceReportCard(
    records: List<CrmRecord>,
    startDate: String,
    endDate: String,
    availableCompanies: List<String>,
    availableShowrooms: List<String> = listOf("Nawala", "Mount Lavinia"),
    onExportCsv: (LeadSourceAnalytics) -> Unit = {},
    onOpenMultiCompanyReport: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var newCustomersOnly by remember { mutableStateOf(true) }
    var companyFilter by remember { mutableStateOf("") }
    var showroomFilter by remember { mutableStateOf("") }
    var selectedRowForDetail by remember { mutableStateOf<LeadSourceBreakdownRow?>(null) }

    val analytics = remember(records, startDate, endDate, newCustomersOnly, companyFilter, showroomFilter) {
        CustomerIntelligence.computeLeadSourceAnalytics(
            records = records,
            startDate = startDate,
            endDate = endDate,
            newCustomersOnly = newCustomersOnly,
            companyFilter = companyFilter,
            showroomFilter = showroomFilter
        )
    }

    GoldBorderCard(
        contentPadding = PaddingValues(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("lead_source_report_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Where customers come from",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaroonPrimary
                    )
                    Text(
                        text = "${DefaultLeadSources.SINHALA_PROMPT} • ${analytics.totalCount} total",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { onExportCsv(analytics) },
                    modifier = Modifier.testTag("lead_source_export_csv_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Export lead sources CSV",
                        tint = GoldAccent
                    )
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = newCustomersOnly,
                    onClick = { newCustomersOnly = true },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaroonPrimary,
                        activeContentColor = Color.White
                    )
                ) {
                    Text("New customers", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                SegmentedButton(
                    selected = !newCustomersOnly,
                    onClick = { newCustomersOnly = false },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaroonPrimary,
                        activeContentColor = Color.White
                    )
                ) {
                    Text("All calls", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = showroomFilter.isBlank(),
                    onClick = { showroomFilter = "" },
                    label = { Text("All showrooms") }
                )
                availableShowrooms.forEach { sr ->
                    FilterChip(
                        selected = showroomFilter.equals(sr, true),
                        onClick = { showroomFilter = if (showroomFilter.equals(sr, true)) "" else sr },
                        label = { Text(sr) }
                    )
                }
                if (availableCompanies.isNotEmpty()) {
                    FilterChip(
                        selected = companyFilter.isNotBlank(),
                        onClick = {
                            companyFilter = if (companyFilter.isBlank()) availableCompanies.first() else {
                                val idx = availableCompanies.indexOfFirst { it.equals(companyFilter, true) }
                                if (idx < 0 || idx == availableCompanies.lastIndex) "" else availableCompanies[idx + 1]
                            }
                        },
                        label = {
                            Text(
                                if (companyFilter.isBlank()) "All brands"
                                else FormatUtils.extractCompanyCode(companyFilter)
                            )
                        }
                    )
                }
            }

            if (analytics.rows.isEmpty()) {
                Text(
                    text = "No customer records found for this filter and period.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                // Animated horizontal stacked % bar (maroon -> gold spectrum)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    analytics.rows.forEachIndexed { idx, row ->
                        val targetWeight = (row.percentInt / 100f).coerceAtLeast(0.01f)
                        val animatedWeight by animateFloatAsState(
                            targetValue = targetWeight,
                            animationSpec = tween(durationMillis = 550),
                            label = "leadBar_$idx"
                        )
                        val barColor = if (row.source.equals(DefaultLeadSources.UNKNOWN, true)) {
                            Color(0xFFB5A8AE)
                        } else {
                            LeadSourceSpectrum[idx % LeadSourceSpectrum.size]
                        }
                        Box(
                            modifier = Modifier
                                .weight(animatedWeight)
                                .height(18.dp)
                                .background(barColor)
                                .clickable { selectedRowForDetail = row }
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    analytics.rows.forEachIndexed { idx, row ->
                        val dotColor = if (row.source.equals(DefaultLeadSources.UNKNOWN, true)) {
                            Color(0xFFB5A8AE)
                        } else {
                            LeadSourceSpectrum[idx % LeadSourceSpectrum.size]
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (row.isTop) GoldAccent.copy(alpha = 0.12f) else Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { selectedRowForDetail = row }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Text(
                                    text = row.source,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (row.isTop) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                if (row.isTop) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = GoldAccent
                                    ) {
                                        Text(
                                            text = "Top",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF1E1216),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${row.count}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${row.percentInt}%",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.Bold,
                                    color = MaroonPrimary
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = GoldAccent.copy(alpha = 0.3f))

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaroonPrimary.copy(alpha = 0.08f),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { onOpenMultiCompanyReport() }
                    .testTag("open_multi_company_report_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Group, contentDescription = null, tint = MaroonPrimary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Contacted more than one company: ${analytics.multiCompanyCustomerCount} customers (${analytics.multiCompanyPercentInt}%)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaroonPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "View →",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = GoldAccent
                    )
                }
            }
        }
    }

    selectedRowForDetail?.let { row ->
        AlertDialog(
            onDismissRequest = { selectedRowForDetail = null },
            title = { Text("${row.source} • ${row.count} (${row.percentInt}%)") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(row.sampleRecords.take(30), key = { it.id }) { rec ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = rec.customerName.ifBlank { rec.phone.ifBlank { "Unnamed" } },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${rec.phone} • ${rec.company.ifBlank { rec.showroom }} • ${rec.callDate}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { onExportCsv(analytics) }) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export CSV")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedRowForDetail = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiCompanyReportDialog(
    records: List<CrmRecord>,
    startDate: String,
    endDate: String,
    onDismiss: () -> Unit,
    onExportCsv: (List<CustomerProfile>) -> Unit
) {
    val profiles = remember(records, startDate, endDate) {
        CustomerIntelligence.findMultiCompanyCustomers(records, startDate, endDate)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Storefront, contentDescription = null, tint = MaroonPrimary)
                Text("Multi-Company Customers (${profiles.size})")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Period: $startDate to $endDate",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (profiles.isEmpty()) {
                    Text(
                        text = "No customers contacted more than one company in this period.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(profiles, key = { it.phoneKey }) { profile ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = profile.primaryName.ifBlank { profile.primaryPhone },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${profile.primaryPhone} • ${profile.firstContactDate} → ${profile.lastContactDate}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        profile.contactedCompanies.forEach { code ->
                                            SmallStatusBadge(code, MaroonPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onExportCsv(profiles) },
                enabled = profiles.isNotEmpty()
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export CSV")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun DuplicateMergeToolDialog(
    records: List<CrmRecord>,
    onDismiss: () -> Unit,
    onConfirmMerge: (List<DuplicateGroup>) -> Unit
) {
    val groups = remember(records) { CustomerIntelligence.findDuplicateGroups(records) }
    var confirmed by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.MergeType, contentDescription = null, tint = MaroonPrimary)
                Text("Duplicate Merge Tool")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (groups.isEmpty()) {
                        "No duplicate phone-number groups detected."
                    } else {
                        "Found ${groups.size} customer phone group(s) with duplicate entries. Keeps oldest record, combines all notes and alt numbers, and flags duplicates as merged without deleting server history."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                if (groups.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(groups, key = { it.phoneKey }) { g ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "${g.keepRecord.customerName.ifBlank { g.keepRecord.phone }} (${g.duplicateRecords.size + 1} entries)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Keep oldest: ${g.keepRecord.callDate} • Merge ${g.duplicateRecords.size} duplicate(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    if (!confirmed) {
                        Text(
                            text = "Tap 'Merge Now' to review and apply.",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusAmber,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Text(
                            text = "Are you sure? This will overlay merged metadata onto duplicate records.",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusRed,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (groups.isNotEmpty()) {
                Button(
                    onClick = {
                        if (!confirmed) confirmed = true else onConfirmMerge(groups)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (confirmed) StatusRed else MaroonPrimary
                    )
                ) {
                    Text(if (confirmed) "Confirm Merge" else "Merge Now")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
