package com.example.callcrm.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.ui.components.CustomDateRangePickerModal
import com.example.callcrm.ui.components.LuxuryBlue
import com.example.callcrm.ui.components.LuxuryCompanyBreakdownCard
import com.example.callcrm.ui.components.LuxuryEmerald
import com.example.callcrm.ui.components.LuxuryObsidianCardBg
import com.example.callcrm.ui.components.LuxuryOrange
import com.example.callcrm.ui.components.LuxuryRoseRed
import com.example.callcrm.ui.components.LuxuryStatGridCard
import com.example.callcrm.ui.components.OverallSnapshotKpiCard
import com.example.callcrm.ui.components.RanLankaSummaryHeroHeader
import com.example.callcrm.ui.components.RoleSwitcherAndAdminLoginDialog
import com.example.callcrm.ui.components.SummarySectionHeader
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.GoldBright
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonDark
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.util.FormatUtils
import com.example.callcrm.util.SummaryPdfExporter
import com.example.callcrm.util.SummaryPeriod
import com.example.callcrm.util.SummaryReportCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SummaryScreen(
    records: List<CrmRecord>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onShowMessage: (String) -> Unit,
    accessControl: CrmAccessControlConfig = CrmAccessControlConfig(),
    authSession: AuthSessionState = AuthSessionState(),
    onSelectNonAdminRole: (CrmUserRole) -> Unit = {},
    onSignInAdmin: (email: String, password: String, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _, cb ->
        cb(Result.failure(IllegalStateException("Unavailable")))
    }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = remember { FormatUtils.todayDate() }
    val activeRole = authSession.effectiveRole

    var selectedDate by remember { mutableStateOf(today) }
    var selectedPeriod by remember { mutableStateOf(SummaryPeriod.TODAY) }
    var customStartDate by remember { mutableStateOf(today) }
    var customEndDate by remember { mutableStateOf(today) }
    var selectedCompanies by remember { mutableStateOf<Set<String>>(emptySet()) }
    var customHeader by remember { mutableStateOf("") }

    // Independent Special Item Calls filter synced whenever main filter changes
    var specialPeriod by remember { mutableStateOf(SummaryPeriod.TODAY) }
    var specialAnchorDate by remember { mutableStateOf(today) }
    var specialCustomStart by remember { mutableStateOf(today) }
    var specialCustomEnd by remember { mutableStateOf(today) }

    var snapshotAllTime by remember { mutableStateOf(true) }
    var showMainDatePicker by remember { mutableStateOf(false) }
    var showMainRangePicker by remember { mutableStateOf(false) }
    var showSpecialCustomDatePicker by remember { mutableStateOf(false) }
    var showRoleSwitcher by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }

    LaunchedEffect(selectedPeriod, selectedDate, customStartDate, customEndDate) {
        specialPeriod = selectedPeriod
        specialAnchorDate = selectedDate
        specialCustomStart = customStartDate
        specialCustomEnd = customEndDate
    }

    val visibleCompanyNames = remember(accessControl, activeRole) {
        accessControl.companiesForRole(activeRole)
    }

    val roleScopedRecords = remember(records, activeRole, accessControl) {
        SummaryReportCalculator.filterRecordsByRoleCompanies(
            records = records,
            role = activeRole,
            accessControl = accessControl
        )
    }

    // Clear selected company chips if role changed and removed that company
    LaunchedEffect(visibleCompanyNames) {
        selectedCompanies = selectedCompanies.filter { sel ->
            visibleCompanyNames.any { it.equals(sel, ignoreCase = true) }
        }.toSet()
    }

    val summary = remember(
        roleScopedRecords,
        selectedDate,
        selectedPeriod,
        customStartDate,
        customEndDate,
        selectedCompanies,
        visibleCompanyNames
    ) {
        SummaryReportCalculator.calculate(
            records = roleScopedRecords,
            selectedDate = selectedDate,
            period = selectedPeriod,
            selectedCompanyCodes = selectedCompanies,
            customStartDate = customStartDate,
            customEndDate = customEndDate,
            configuredCompanies = visibleCompanyNames
        )
    }

    val specialItems = remember(
        roleScopedRecords,
        specialAnchorDate,
        specialPeriod,
        specialCustomStart,
        specialCustomEnd,
        selectedCompanies
    ) {
        SummaryReportCalculator.calculateSpecialItems(
            records = roleScopedRecords,
            selectedDate = specialAnchorDate,
            period = specialPeriod,
            selectedCompanyCodes = selectedCompanies,
            customStartDate = specialCustomStart,
            customEndDate = specialCustomEnd
        )
    }

    val overallSnapshot = remember(roleScopedRecords, summary, snapshotAllTime) {
        SummaryReportCalculator.calculateOverallSnapshot(
            records = roleScopedRecords,
            summaryForFiltered = summary,
            allTime = snapshotAllTime
        )
    }

    val periodDisplay = remember(summary, today) {
        when {
            summary.period == SummaryPeriod.TODAY && summary.startDate == today -> "${summary.startDate} (Today)"
            summary.period == SummaryPeriod.YESTERDAY -> "${summary.startDate} (Yesterday)"
            summary.startDate == summary.endDate -> summary.startDate
            summary.period == SummaryPeriod.THIS_MONTH -> FormatUtils.formatMonthLabel(summary.startDate)
            else -> "${summary.startDate} to ${summary.endDate}"
        }
    }

    val specialRangeDisplay = remember(specialItems, today) {
        when {
            specialItems.startDate == today && specialItems.endDate == today -> "${specialItems.startDate} (Today)"
            specialItems.startDate == specialItems.endDate -> specialItems.startDate
            else -> "${specialItems.startDate} to ${specialItems.endDate}"
        }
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

    Box(modifier = Modifier.fillMaxSize()) {
        // Subtle Ran Lanka Watermark Logo centered behind dashboard
        Image(
            painter = painterResource(id = R.drawable.img_ran_lanka_logo_1797593008386),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(280.dp)
                .align(Alignment.Center)
                .alpha(0.055f)
        )

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .align(Alignment.TopCenter)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Branded Hero Banner + Role Badge
                RanLankaSummaryHeroHeader(
                    periodDisplay = periodDisplay,
                    dealTotalLkr = summary.dealTotalLkr,
                    closedDealsCount = summary.closedBusinessCount,
                    totalWeightGrams = summary.totalWeightGrams,
                    activeRole = activeRole,
                    onOpenRoleSwitcher = { showRoleSwitcher = true }
                )

                // Top Date-Filter Bar (Today, Yesterday, This Week, This Month, Custom Date Range)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = LuxuryObsidianCardBg,
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "📅 Filter Period (Asia/Colombo)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = GoldBright
                            )
                            Text(
                                text = "${summary.totalCalls} calls • ${summary.closedUniqueCustomersCount} closed",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                SummaryPeriod.TODAY to "Today",
                                SummaryPeriod.YESTERDAY to "Yesterday",
                                SummaryPeriod.THIS_WEEK to "This Week",
                                SummaryPeriod.THIS_MONTH to "This Month",
                                SummaryPeriod.CUSTOM_RANGE to "Custom Range"
                            ).forEach { (period, label) ->
                                val isSelected = selectedPeriod == period
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        if (period == SummaryPeriod.CUSTOM_RANGE) {
                                            selectedPeriod = SummaryPeriod.CUSTOM_RANGE
                                            showMainRangePicker = true
                                        } else {
                                            selectedDate = today
                                            selectedPeriod = period
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaroonPrimary,
                                        selectedLabelColor = GoldBright,
                                        containerColor = Color.White.copy(alpha = 0.07f),
                                        labelColor = Color.White.copy(alpha = 0.85f)
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = Color.White.copy(alpha = 0.16f),
                                        selectedBorderColor = GoldBright
                                    ),
                                    modifier = Modifier.testTag("summary_period_${period.name.lowercase()}")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = {
                                    when (selectedPeriod) {
                                        SummaryPeriod.TODAY, SummaryPeriod.YESTERDAY -> {
                                            selectedPeriod = SummaryPeriod.TODAY
                                            selectedDate = FormatUtils.shiftDate(summary.startDate, -1)
                                        }
                                        SummaryPeriod.THIS_WEEK -> selectedDate = FormatUtils.shiftDate(selectedDate, -7)
                                        SummaryPeriod.THIS_MONTH -> selectedDate = FormatUtils.shiftMonth(selectedDate, -1)
                                        SummaryPeriod.CUSTOM_RANGE -> {
                                            customStartDate = FormatUtils.shiftDate(customStartDate, -1)
                                            customEndDate = FormatUtils.shiftDate(customEndDate, -1)
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = "Previous period",
                                    tint = GoldBright
                                )
                            }

                            Surface(
                                onClick = {
                                    if (selectedPeriod == SummaryPeriod.CUSTOM_RANGE) {
                                        showMainRangePicker = true
                                    } else {
                                        showMainDatePicker = true
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = MaroonPrimary.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.55f)),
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
                                        tint = GoldBright,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = periodDisplay,
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    when (selectedPeriod) {
                                        SummaryPeriod.TODAY, SummaryPeriod.YESTERDAY -> {
                                            selectedPeriod = SummaryPeriod.TODAY
                                            selectedDate = FormatUtils.shiftDate(summary.startDate, 1)
                                        }
                                        SummaryPeriod.THIS_WEEK -> selectedDate = FormatUtils.shiftDate(selectedDate, 7)
                                        SummaryPeriod.THIS_MONTH -> selectedDate = FormatUtils.shiftMonth(selectedDate, 1)
                                        SummaryPeriod.CUSTOM_RANGE -> {
                                            customStartDate = FormatUtils.shiftDate(customStartDate, 1)
                                            customEndDate = FormatUtils.shiftDate(customEndDate, 1)
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Next period",
                                    tint = GoldBright
                                )
                            }
                        }

                        // Company filter chips (scoped strictly to assigned companies for current role)
                        if (visibleCompanyNames.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = selectedCompanies.isEmpty(),
                                    onClick = { selectedCompanies = emptySet() },
                                    label = { Text("All (${visibleCompanyNames.size})") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GoldAccent,
                                        selectedLabelColor = Color.Black,
                                        containerColor = Color.White.copy(alpha = 0.06f),
                                        labelColor = Color.White.copy(alpha = 0.8f)
                                    ),
                                    modifier = Modifier.testTag("summary_company_all")
                                )
                                visibleCompanyNames.forEach { companyName ->
                                    val code = FormatUtils.extractCompanyCode(companyName)
                                    val isSelected = companyName in selectedCompanies
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            selectedCompanies = if (isSelected) {
                                                selectedCompanies - companyName
                                            } else {
                                                selectedCompanies + companyName
                                            }
                                        },
                                        label = { Text(code) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = GoldAccent,
                                            selectedLabelColor = Color.Black,
                                            containerColor = Color.White.copy(alpha = 0.06f),
                                            labelColor = Color.White.copy(alpha = 0.8f)
                                        ),
                                        modifier = Modifier.testTag("summary_company_$code")
                                    )
                                }
                            }
                        }
                    }
                }

                // Report Export & Custom Header Card
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = customHeader,
                            onValueChange = { customHeader = FormatUtils.capitalizeFirst(it) },
                            label = { Text("Report Title Header (PDF / WhatsApp)") },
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
                                        contentDescription = "Auto-fill header"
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val reportText = SummaryReportCalculator.buildWhatsAppReport(
                                        summary = summary,
                                        specialItems = specialItems,
                                        overallSnapshot = overallSnapshot,
                                        customHeader = customHeader
                                    )
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("Ran Lanka CRM Summary", reportText))
                                    onShowMessage("WhatsApp report copied ($periodDisplay)")
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("copy_whatsapp_report_button")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(" WhatsApp", fontWeight = FontWeight.Bold)
                            }

                            Button(
                                enabled = !isExporting,
                                onClick = {
                                    isExporting = true
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) {
                                            SummaryPdfExporter.exportDailySummaryPdf(
                                                context = context,
                                                summary = summary,
                                                specialItems = specialItems,
                                                overallSnapshot = overallSnapshot,
                                                roleLabel = activeRole.displayName,
                                                customHeader = customHeader
                                            )
                                        }
                                        isExporting = false
                                        res.onSuccess { export ->
                                            val msg = if (export.savedToDownloads) {
                                                "Saved PDF to Downloads: ${export.fileName}"
                                            } else {
                                                "Generated PDF: ${export.fileName}"
                                            }
                                            onShowMessage(msg)
                                        }.onFailure { err ->
                                            onShowMessage("Export failed: ${err.message ?: "unknown error"}")
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("download_summary_pdf_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (isExporting) " ..." else " PDF",
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            OutlinedButton(
                                enabled = !isExporting,
                                onClick = {
                                    isExporting = true
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) {
                                            SummaryPdfExporter.exportDailySummaryPdf(
                                                context = context,
                                                summary = summary,
                                                specialItems = specialItems,
                                                overallSnapshot = overallSnapshot,
                                                roleLabel = activeRole.displayName,
                                                customHeader = customHeader
                                            )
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
                                border = BorderStroke(1.dp, GoldAccent),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("share_summary_pdf_button")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share PDF", tint = GoldAccent)
                            }
                        }
                    }
                }

                // =========================================================================
                // SECTION 2: 🟢 Positive Calls Breakdown (Exact 8 categories)
                // =========================================================================
                SummarySectionHeader(
                    title = "🟢 Positive Calls Breakdown",
                    subtitle = "Individual category totals • Never combined",
                    badgeText = "Total: ${summary.positiveCalls}",
                    badgeColor = LuxuryEmerald
                )
                val positiveGradient = listOf(Color(0xFF0A2E20), Color(0xFF141815))
                val positiveCards = listOf(
                    Triple("💰", "Price Asking", "${summary.priceAskingCount}"),
                    Triple("📅", "Appointment / Will Come", "${summary.appointmentWillComeCount}"),
                    Triple("⌚", "Watch", "${summary.watchCount}"),
                    Triple("🥈", "Silver", "${summary.silverCount}"),
                    Triple("🪙", "Coin Buy", "${summary.coinBuyCount}"),
                    Triple("🪙", "Coin Sell", "${summary.coinSellCount}"),
                    Triple("💎", "Jewellery Availability Check", "${summary.jewelleryAvailabilityCount}"),
                    Triple("✨", "Other Positive", "${summary.otherPositiveCount}")
                )
                StatGrid2Cols(
                    items = positiveCards,
                    accentColor = LuxuryEmerald,
                    containerGradient = positiveGradient
                )

                // =========================================================================
                // SECTION 3: 🔴 Negative / Other Calls Breakdown
                // =========================================================================
                SummarySectionHeader(
                    title = "🔴 Negative / Other Calls Breakdown",
                    subtitle = "Each call counted strictly once",
                    badgeText = "Total: ${summary.negativeCalls}",
                    badgeColor = LuxuryRoseRed
                )
                val negativeGradient = listOf(Color(0xFF3A0C18), Color(0xFF180C11))
                val negativeCards = listOf(
                    Triple("📍", "Long Distance", "${summary.longDistanceCount}"),
                    Triple("💵", "Moneyex", "${summary.moneyExCount}"),
                    Triple("📄", "Testing Report", "${summary.testingReportCount}"),
                    Triple("❌", "Wrong", "${summary.wrongCount}"),
                    Triple("💎", "Gem", "${summary.gemCount}"),
                    Triple("🏦", "Pawn", "${summary.pawnCount}"),
                    Triple("💠", "Diamond Only", "${summary.diamondOnlyCount}"),
                    Triple("🔴", "Total Negative / Other", "${summary.negativeCalls}")
                )
                StatGrid2Cols(
                    items = negativeCards,
                    accentColor = LuxuryRoseRed,
                    containerGradient = negativeGradient
                )

                // =========================================================================
                // SECTION 4: 💎 Special Item Calls (With own Today/Yesterday/Week/Month/Custom filter)
                // =========================================================================
                SummarySectionHeader(
                    title = "💎 Special Item Calls",
                    subtitle = "Report Date: $specialRangeDisplay",
                    badgeText = "Total: ${specialItems.totalSpecialCalls}",
                    badgeColor = GoldBright
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = LuxuryObsidianCardBg,
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FlowRow(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            SummaryPeriod.TODAY to "Today",
                            SummaryPeriod.YESTERDAY to "Yesterday",
                            SummaryPeriod.THIS_WEEK to "This Week",
                            SummaryPeriod.THIS_MONTH to "This Month",
                            SummaryPeriod.CUSTOM_RANGE to "Custom Date"
                        ).forEach { (p, lbl) ->
                            val active = specialPeriod == p
                            FilterChip(
                                selected = active,
                                onClick = {
                                    if (p == SummaryPeriod.CUSTOM_RANGE) {
                                        specialPeriod = SummaryPeriod.CUSTOM_RANGE
                                        showSpecialCustomDatePicker = true
                                    } else {
                                        specialAnchorDate = today
                                        specialPeriod = p
                                    }
                                },
                                label = { Text(lbl) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldAccent,
                                    selectedLabelColor = Color.Black,
                                    containerColor = Color.White.copy(alpha = 0.06f),
                                    labelColor = Color.White.copy(alpha = 0.85f)
                                ),
                                modifier = Modifier.testTag("special_filter_${p.name.lowercase()}")
                            )
                        }
                    }
                }
                val specialGradient = listOf(Color(0xFF2F0823), LuxuryObsidianCardBg)
                val specialCards = listOf(
                    Triple("⌚", "Watch Calls", "${specialItems.watchCalls}"),
                    Triple("🥈", "Silver Calls", "${specialItems.silverCalls}"),
                    Triple("🪙", "Coin Buy Calls", "${specialItems.coinBuyCalls}"),
                    Triple("🪙", "Coin Sell Calls", "${specialItems.coinSellCalls}"),
                    Triple("💎", "Jewellery Availability Check", "${specialItems.jewelleryAvailabilityCalls}"),
                    Triple("💠", "Diamond Calls", "${specialItems.diamondCalls}"),
                    Triple("✨", "Gem Calls", "${specialItems.gemCalls}")
                )
                StatGrid2Cols(
                    items = specialCards,
                    accentColor = GoldBright,
                    containerGradient = specialGradient
                )

                // =========================================================================
                // SECTION 5: 🔄 Follow-Up Customers Outcomes
                // =========================================================================
                SummarySectionHeader(
                    title = "🔄 Follow-Up Customers Outcomes",
                    subtitle = "Period: $periodDisplay",
                    badgeText = "Total: ${summary.followUpTotalCount}",
                    badgeColor = GoldBright
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LuxuryStatGridCard(
                        emoji = "🟢",
                        label = "Closed Business",
                        countText = "${summary.followUpClosedCount}",
                        accentColor = LuxuryEmerald,
                        containerGradient = listOf(Color(0xFF0A2E20), Color(0xFF121814)),
                        modifier = Modifier.weight(1f)
                    )
                    LuxuryStatGridCard(
                        emoji = "🏬",
                        label = "Visited Only",
                        countText = "${summary.followUpVisitedOnlyCount}",
                        accentColor = LuxuryBlue,
                        containerGradient = listOf(Color(0xFF0F2142), Color(0xFF111520)),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LuxuryStatGridCard(
                        emoji = "📞",
                        label = "Not Visited / Not Answer",
                        countText = "${summary.followUpNotVisitedNoAnswerCount}",
                        accentColor = LuxuryRoseRed,
                        containerGradient = listOf(Color(0xFF3A0C18), Color(0xFF180C11)),
                        modifier = Modifier.weight(1f)
                    )
                    LuxuryStatGridCard(
                        emoji = "📅",
                        label = "Rescheduled",
                        countText = "${summary.followUpRescheduledCount}",
                        accentColor = LuxuryOrange,
                        containerGradient = listOf(Color(0xFF3D1A08), Color(0xFF1A120C)),
                        modifier = Modifier.weight(1f)
                    )
                }
                LuxuryStatGridCard(
                    emoji = "⏳",
                    label = "Pending Follow-Up",
                    countText = "${summary.followUpPendingCount}",
                    accentColor = GoldBright,
                    containerGradient = listOf(Color(0xFF382906), LuxuryObsidianCardBg),
                    modifier = Modifier.fillMaxWidth()
                )

                // =========================================================================
                // SECTION 6: 🏆 Closed Customers Breakdown (Unique customers)
                // =========================================================================
                SummarySectionHeader(
                    title = "🏆 Closed Customers Breakdown",
                    subtitle = "Unique customers without duplicate counting",
                    badgeText = "Unique: ${summary.closedUniqueCustomersCount}",
                    badgeColor = GoldBright
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LuxuryStatGridCard(
                        emoji = "👑",
                        label = "Total Closed Customers",
                        countText = "${summary.closedUniqueCustomersCount}",
                        subtitle = "${summary.closedBusinessCount} deals in period",
                        accentColor = GoldBright,
                        containerGradient = listOf(Color(0xFF3F0629), LuxuryObsidianCardBg),
                        modifier = Modifier.weight(1f)
                    )
                    LuxuryStatGridCard(
                        emoji = "🔁",
                        label = "Regular Customers (Repeat Closed)",
                        countText = "${summary.closedRegularCustomerCount}",
                        subtitle = "2+ closed businesses",
                        accentColor = GoldAccent,
                        containerGradient = listOf(Color(0xFF342404), LuxuryObsidianCardBg),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LuxuryStatGridCard(
                        emoji = "📞",
                        label = "Regular Callers (Prior Calls)",
                        countText = "${summary.closedRegularCallerCount}",
                        subtitle = "Prior CRM calls before closing",
                        accentColor = LuxuryBlue,
                        containerGradient = listOf(Color(0xFF102243), LuxuryObsidianCardBg),
                        modifier = Modifier.weight(1f)
                    )
                    LuxuryStatGridCard(
                        emoji = "🆕",
                        label = "New Customers (First Time)",
                        countText = "${summary.closedNewCustomerCount}",
                        subtitle = "1st interaction closed",
                        accentColor = LuxuryEmerald,
                        containerGradient = listOf(Color(0xFF0A2E20), LuxuryObsidianCardBg),
                        modifier = Modifier.weight(1f)
                    )
                }

                // =========================================================================
                // SECTION 7: 🏢 Breakdown by Company
                // =========================================================================
                SummarySectionHeader(
                    title = "🏢 Breakdown by Company",
                    subtitle = "Selected Date: $periodDisplay • Role: ${activeRole.displayName}",
                    badgeText = "${summary.companyBreakdowns.size} companies",
                    badgeColor = GoldBright
                )
                if (summary.companyBreakdowns.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = LuxuryObsidianCardBg,
                        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No companies assigned to ${activeRole.displayName} yet. Ask Admin to assign companies.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    summary.companyBreakdowns.forEach { companyStats ->
                        LuxuryCompanyBreakdownCard(
                            company = companyStats,
                            dateLabel = periodDisplay
                        )
                    }
                }

                // =========================================================================
                // SECTION 8: 📊 Overall CRM Snapshot (All-Time default + Filtered toggle)
                // =========================================================================
                SummarySectionHeader(
                    title = "📊 Overall CRM Snapshot",
                    subtitle = if (snapshotAllTime) "All-Time Firebase Totals" else "Filtered Snapshot ($periodDisplay)",
                    badgeText = if (snapshotAllTime) "All-Time" else "Filtered",
                    badgeColor = GoldBright
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = snapshotAllTime,
                        onClick = { snapshotAllTime = true },
                        label = { Text("All-Time Snapshot") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaroonPrimary,
                            selectedLabelColor = GoldBright
                        ),
                        modifier = Modifier.testTag("snapshot_mode_all_time")
                    )
                    FilterChip(
                        selected = !snapshotAllTime,
                        onClick = { snapshotAllTime = false },
                        label = { Text("Filtered Period Snapshot") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaroonPrimary,
                            selectedLabelColor = GoldBright
                        ),
                        modifier = Modifier.testTag("snapshot_mode_filtered")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OverallSnapshotKpiCard(
                        emoji = "📋",
                        title = "Total CRM Records",
                        value = "${overallSnapshot.totalRecords}",
                        subtitle = if (snapshotAllTime) "Valid Firebase CRM records" else "Records in period",
                        accent = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    OverallSnapshotKpiCard(
                        emoji = "🏆",
                        title = if (snapshotAllTime) "All-Time Closed Business" else "Period Closed Business",
                        value = "${overallSnapshot.closedUniqueCustomers}",
                        subtitle = "${overallSnapshot.closedDealsCount} closed deals",
                        accent = LuxuryEmerald,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OverallSnapshotKpiCard(
                        emoji = "💰",
                        title = if (snapshotAllTime) "All-Time Deal Volume (LKR)" else "Period Deal Volume (LKR)",
                        value = FormatUtils.formatLkr(overallSnapshot.dealVolumeLkr),
                        subtitle = "Actual transaction value",
                        accent = GoldBright,
                        modifier = Modifier.weight(1f)
                    )
                    OverallSnapshotKpiCard(
                        emoji = "👑",
                        title = "Regular Customers (2+ Closed)",
                        value = "${overallSnapshot.regularCustomersCount}",
                        subtitle = "Repeat closed customers",
                        accent = GoldAccent,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showMainDatePicker) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showMainDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val millis = pickerState.selectedDateMillis
                        if (millis != null) {
                            selectedDate = FormatUtils.formatDateFromMillis(millis)
                            if (selectedPeriod == SummaryPeriod.YESTERDAY) {
                                selectedPeriod = SummaryPeriod.TODAY
                            }
                        }
                        showMainDatePicker = false
                    }
                ) {
                    Text("Select")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMainDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showMainRangePicker) {
        CustomDateRangePickerModal(
            onDismiss = { showMainRangePicker = false },
            onRangeSelected = { s, e ->
                customStartDate = s
                customEndDate = e
                selectedPeriod = SummaryPeriod.CUSTOM_RANGE
            }
        )
    }

    if (showSpecialCustomDatePicker) {
        CustomDateRangePickerModal(
            onDismiss = { showSpecialCustomDatePicker = false },
            onRangeSelected = { s, e ->
                specialCustomStart = s
                specialCustomEnd = e
                specialPeriod = SummaryPeriod.CUSTOM_RANGE
            }
        )
    }

    if (showRoleSwitcher) {
        RoleSwitcherAndAdminLoginDialog(
            authSession = authSession,
            accessControl = accessControl,
            onDismiss = { showRoleSwitcher = false },
            onSelectNonAdminRole = onSelectNonAdminRole,
            onSignInAdmin = onSignInAdmin
        )
    }
}

@Composable
private fun StatGrid3Rows(
    items: List<Triple<String, String, String>>,
    accentColor: Color,
    containerGradient: List<Color>
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(3).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { (emoji, label, value) ->
                    LuxuryStatGridCard(
                        emoji = emoji,
                        label = label,
                        countText = value,
                        accentColor = accentColor,
                        containerGradient = containerGradient,
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(3 - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun StatGrid2Cols(
    items: List<Triple<String, String, String>>,
    accentColor: Color,
    containerGradient: List<Color>
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { (emoji, label, value) ->
                    LuxuryStatGridCard(
                        emoji = emoji,
                        label = label,
                        countText = value,
                        accentColor = accentColor,
                        containerGradient = containerGradient,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowItems.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}
