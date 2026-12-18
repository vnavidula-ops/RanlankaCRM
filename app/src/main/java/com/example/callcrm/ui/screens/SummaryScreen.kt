package com.example.callcrm.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonDark
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.StatusBlue
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.util.FormatUtils
import com.example.callcrm.util.SummaryPdfExporter
import com.example.callcrm.util.SummaryPeriod
import com.example.callcrm.util.SummaryReportCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SummaryScreen(
    records: List<CrmRecord>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = remember { FormatUtils.todayDate() }
    var selectedDate by remember { mutableStateOf(today) }
    var selectedPeriod by remember { mutableStateOf(SummaryPeriod.DAILY) }
    var selectedCompanies by remember { mutableStateOf<Set<String>>(emptySet()) }
    var customHeader by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }

    val summary = remember(records, selectedDate, selectedPeriod, selectedCompanies) {
        SummaryReportCalculator.calculate(
            records = records,
            selectedDate = selectedDate,
            period = selectedPeriod,
            selectedCompanyCodes = selectedCompanies
        )
    }

    val effectiveHeader = remember(summary, customHeader) {
        customHeader.trim().ifBlank {
            SummaryReportCalculator.defaultHeaderText(
                period = summary.period,
                startDate = summary.startDate,
                endDate = summary.endDate,
                selectedCompanies = summary.selectedCompanies
            )
        }
    }

    val periodDisplay = remember(summary, today) {
        when (summary.period) {
            SummaryPeriod.DAILY -> if (summary.date == today) "${summary.date} (Today)" else summary.date
            SummaryPeriod.WEEKLY -> "${summary.startDate} to ${summary.endDate}"
            SummaryPeriod.MONTHLY -> FormatUtils.formatMonthLabel(summary.date)
        }
    }

    val allTimeClosed = remember(records) { records.count { it.isClosedBusiness() } }
    val allTimeValue = remember(records) { records.filter { it.isClosedBusiness() }.sumOf { it.dealValue } }
    val regularCount = remember(records) { CrmRepository.regularPhoneKeys(records).size }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "📊 Summary & Reports",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // Period Selector: Daily / Weekly / Monthly
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SummaryPeriod.entries.forEachIndexed { idx, period ->
                    SegmentedButton(
                        selected = selectedPeriod == period,
                        onClick = { selectedPeriod = period },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = SummaryPeriod.entries.size),
                        modifier = Modifier.testTag("summary_period_${period.name.lowercase()}")
                    ) {
                        Text(period.label)
                    }
                }
            }

            // Selected Date / Range Selector Bar
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = {
                            selectedDate = when (selectedPeriod) {
                                SummaryPeriod.DAILY -> FormatUtils.shiftDate(selectedDate, -1)
                                SummaryPeriod.WEEKLY -> FormatUtils.shiftDate(selectedDate, -7)
                                SummaryPeriod.MONTHLY -> FormatUtils.shiftMonth(selectedDate, -1)
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Previous period"
                        )
                    }

                    Surface(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.testTag("summary_date_selector")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = "Pick summary date",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = periodDisplay,
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            selectedDate = when (selectedPeriod) {
                                SummaryPeriod.DAILY -> FormatUtils.shiftDate(selectedDate, 1)
                                SummaryPeriod.WEEKLY -> FormatUtils.shiftDate(selectedDate, 7)
                                SummaryPeriod.MONTHLY -> FormatUtils.shiftMonth(selectedDate, 1)
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Next period"
                        )
                    }
                }
            }

            // Company Filter + Editable Report Header Card
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Company Filter & Report Header",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (selectedCompanies.isNotEmpty() || customHeader.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    selectedCompanies = emptySet()
                                    customHeader = ""
                                }
                            ) {
                                Text("Reset")
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedCompanies.isEmpty(),
                            onClick = { selectedCompanies = emptySet() },
                            label = { Text("All") },
                            modifier = Modifier.testTag("summary_company_all")
                        )
                        FormatUtils.REPORT_COMPANY_CODES.forEach { code ->
                            val isSelected = code in selectedCompanies
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedCompanies = if (isSelected) {
                                        selectedCompanies - code
                                    } else {
                                        selectedCompanies + code
                                    }
                                },
                                label = { Text(code) },
                                modifier = Modifier.testTag("summary_company_$code")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = customHeader,
                        onValueChange = { customHeader = FormatUtils.capitalizeFirst(it) },
                        label = { Text("Custom Report Header (optional)") },
                        placeholder = { Text(effectiveHeader) },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    customHeader = SummaryReportCalculator.defaultHeaderText(
                                        period = summary.period,
                                        startDate = summary.startDate,
                                        endDate = summary.endDate,
                                        selectedCompanies = summary.selectedCompanies
                                    )
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoFixHigh,
                                    contentDescription = "Auto-fill header with selected companies"
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("summary_custom_header_input")
                    )

                    if (selectedCompanies.isNotEmpty()) {
                        Text(
                            text = "Showing stats ONLY for: ${selectedCompanies.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Hero Deal Total Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(MaroonPrimary, MaroonDark)
                        )
                    )
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Payments,
                            contentDescription = null,
                            tint = GoldAccent
                        )
                        Text(
                            text = "Deal Total ($periodDisplay)",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    Text(
                        text = FormatUtils.formatLkr(summary.dealTotalLkr),
                        style = MaterialTheme.typography.displaySmall.copy(fontFamily = JetBrainsMono),
                        color = GoldAccent,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${summary.closedBusinessCount} closed business • ${FormatUtils.formatWeight(summary.totalWeightGrams)} gold purchased",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }

            // KPI Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiCard(
                    title = "Total Calls",
                    value = summary.totalCalls.toString(),
                    icon = Icons.Rounded.Call,
                    tint = MaroonPrimary,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Closed Business",
                    value = summary.closedBusinessCount.toString(),
                    icon = Icons.Rounded.CheckCircle,
                    tint = StatusGreen,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiCard(
                    title = "Positive Calls",
                    value = summary.positiveCalls.toString(),
                    icon = Icons.Rounded.ThumbUp,
                    tint = StatusGreen,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Negative / Other Calls",
                    value = summary.negativeCalls.toString(),
                    icon = Icons.Rounded.ThumbDown,
                    tint = StatusRed,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiCard(
                    title = "Visited Only",
                    value = summary.visitedOnlyCount.toString(),
                    icon = Icons.Rounded.Storefront,
                    tint = GoldAccent,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Follow-Ups",
                    value = summary.followUpTotalCount.toString(),
                    icon = Icons.Rounded.Star,
                    tint = StatusBlue,
                    modifier = Modifier.weight(1f)
                )
            }

            // Copy WhatsApp Report Button
            Button(
                onClick = {
                    val reportText = SummaryReportCalculator.buildWhatsAppReport(summary, customHeader)
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("CallCRM WhatsApp Summary", reportText))
                    onShowMessage("WhatsApp report copied ($periodDisplay)")
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("copy_whatsapp_report_button")
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                Text("  Copy WhatsApp Report", fontWeight = FontWeight.Bold)
            }

            // Download / Share PDF Report Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    enabled = !isExporting,
                    onClick = {
                        isExporting = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                SummaryPdfExporter.exportDailySummaryPdf(context, summary, customHeader)
                            }
                            isExporting = false
                            res.onSuccess { export ->
                                val msg = if (export.savedToDownloads) {
                                    "Saved PDF to Downloads: ${export.fileName}"
                                } else {
                                    "Generated report: ${export.fileName}"
                                }
                                onShowMessage(msg)
                            }.onFailure { err ->
                                onShowMessage("Export failed: ${err.message ?: "unknown error"}")
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(50.dp)
                        .testTag("download_summary_pdf_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null)
                    Text(
                        text = if (isExporting) " Exporting..." else " Download PDF",
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    enabled = !isExporting,
                    onClick = {
                        isExporting = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                SummaryPdfExporter.exportDailySummaryPdf(context, summary, customHeader)
                            }
                            isExporting = false
                            res.onSuccess { export ->
                                if (export.shareUri != null) {
                                    SummaryPdfExporter.launchSharePdf(context, export.shareUri, export.fileName)
                                }
                            }.onFailure { err ->
                                onShowMessage("Share failed: ${err.message ?: "unknown error"}")
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("share_summary_pdf_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Text(" Share")
                }
            }

            // Positive Calls Breakdown
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "✅ Positive Calls Breakdown (${summary.positiveCalls})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    StatLineRow("Price asking", "${summary.priceAskingCount}")
                    StatLineRow("Appointment / Will Come", "${summary.appointmentWillComeCount}")
                    StatLineRow("Watch", "${summary.watchCount}")
                    StatLineRow("Silver", "${summary.silverCount}")
                    StatLineRow("Coin Buy", "${summary.coinBuyCount}")
                    StatLineRow("Coin Sell", "${summary.coinSellCount}")
                    StatLineRow("Broken Jewellery", "${summary.brokenJewelleryCount}")
                    StatLineRow("Jewellery Availability Check", "${summary.jewelleryAvailabilityCount}")
                    if (summary.otherPositiveCount > 0) {
                        StatLineRow("Other Positive", "${summary.otherPositiveCount}")
                    }
                }
            }

            // Negative / Other Calls Breakdown
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "📋 Negative / Other Calls Breakdown (${summary.negativeCalls})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    StatLineRow("Long distance", "${summary.longDistanceCount}")
                    StatLineRow("Money ex", "${summary.moneyExCount}")
                    StatLineRow("Testing report", "${summary.testingReportCount}")
                    StatLineRow("Wrong", "${summary.wrongCount}")
                    StatLineRow("Gem", "${summary.gemCount}")
                    StatLineRow("Pawn", "${summary.pawnCount}")
                    StatLineRow("Diamond only", "${summary.diamondOnlyCount}")
                    if (summary.otherNegativeCount > 0) {
                        StatLineRow("Other / Legacy", "${summary.otherNegativeCount}")
                    }
                }
            }

            // Special Inquiries Card (Watch, Silver, Coin Buy, Coin Sell, Diamond, Gem)
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "💎 Special Item Calls ($periodDisplay)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    StatLineRow("Watch Calls", "${summary.watchCount}")
                    StatLineRow("Silver Calls", "${summary.silverCount}")
                    StatLineRow("Coin Buy Calls", "${summary.coinBuyCount}")
                    StatLineRow("Coin Sell Calls", "${summary.coinSellCount}")
                    StatLineRow("Broken Jewellery Calls", "${summary.brokenJewelleryCount}")
                    StatLineRow("Jewellery Availability Check", "${summary.jewelleryAvailabilityCount}")
                    StatLineRow("Diamond Calls", "${summary.diamondOnlyCount}")
                    StatLineRow("Gem Calls", "${summary.gemCount}")
                }
            }

            // Follow-Up Customers Outcomes Card
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "📌 Follow-Up Customers Outcomes (${summary.followUpTotalCount})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    StatLineRow("Closed Business", "${summary.followUpClosedCount}")
                    StatLineRow("Visited Only", "${summary.followUpVisitedOnlyCount}")
                    StatLineRow("Not Visited / Not Answer", "${summary.followUpNotVisitedNoAnswerCount}")
                    StatLineRow("Rescheduled", "${summary.followUpRescheduledCount}")
                    StatLineRow("Pending Follow-Up", "${summary.followUpPendingCount}")
                }
            }

            // Closed Customers Tier Breakdown Card
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "🤝 Closed Customers Breakdown (${summary.closedBusinessCount})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    StatLineRow("Total Closed Customers", "${summary.closedBusinessCount}")
                    StatLineRow("Regular Customers (Repeat Closed)", "${summary.closedRegularCustomerCount}")
                    StatLineRow("Regular Callers (Prior Calls)", "${summary.closedRegularCallerCount}")
                    StatLineRow("New Customers (First Time)", "${summary.closedNewCustomerCount}")
                }
            }

            if (summary.byCompany.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "🏢 Breakdown by Company ($periodDisplay)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        summary.byCompany.forEach { (company, count) ->
                            StatLineRow(company, "$count")
                        }
                    }
                }
            }

            if (summary.byBranch.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "📍 Breakdown by Branch ($periodDisplay)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        summary.byBranch.forEach { (branch, count) ->
                            StatLineRow(branch, "$count")
                        }
                    }
                }
            }

            // Overall CRM Snapshot
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "🏆 Overall CRM Snapshot",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    StatLineRow("Total CRM Records", "${records.size}")
                    StatLineRow("All-Time Closed Business", "$allTimeClosed")
                    StatLineRow("All-Time Deal Volume", FormatUtils.formatLkr(allTimeValue))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Star,
                                contentDescription = null,
                                tint = GoldAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text("Regular Customers (2+ Closed)", style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            text = "$regularCount",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val millis = pickerState.selectedDateMillis
                        if (millis != null) {
                            selectedDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Select")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun KpiCard(
    title: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = tint.copy(alpha = 0.14f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.padding(8.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StatLineRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
            fontWeight = FontWeight.Bold
        )
    }
}
