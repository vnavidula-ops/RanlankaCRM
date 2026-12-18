package com.example.callcrm.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
    },
    onSignInAccount: (email: String, password: String, onResult: (Result<CrmUserRole>) -> Unit) -> Unit = { _, _, cb ->
        cb(Result.failure(IllegalStateException("Unavailable")))
    },
    onSignOutAccount: () -> Unit = {}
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

    var snapshotAllTime by remember { mutableStateOf(true) }
    var showMainDatePicker by remember { mutableStateOf(false) }
    var showMainRangePicker by remember { mutableStateOf(false) }
    var showRoleSwitcher by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }

    val visibleCompanyNames = remember(accessControl, authSession) {
        accessControl.companiesForSession(authSession)
    }

    val roleScopedRecords = remember(records, authSession, accessControl) {
        SummaryReportCalculator.filterRecordsBySessionCompanies(
            records = records,
            session = authSession,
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
        // Subtle Ran Lanka Wordmark Watermark centered behind Summary dashboard
        Image(
            painter = painterResource(id = R.drawable.ranlanka_watermark),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .align(Alignment.Center)
                .alpha(0.06f)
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
                                text = "📅 Period & Branch Filter",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = GoldBright
                            )
                            Text(
                                text = "${summary.totalCalls} calls • ${summary.closedUniqueCustomersCount} closed",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = Color.White.copy(alpha = 0.78f)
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                                        labelColor = Color.White.copy(alpha = 0.85f)
                                    ),
                                    modifier = Modifier.testTag("summary_company_all")
                                )
                                visibleCompanyNames.forEach { companyName ->
                                    val code = FormatUtils.extractCompanyCode(companyName)
                                    val chipLabel = when (code) {
                                        "RNLMLV" -> "Mount Lavinia (RNLMLV)"
                                        "RNLNWL" -> "Nawala (RNLNWL)"
                                        else -> code
                                    }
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
                                        label = { Text(chipLabel) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = GoldAccent,
                                            selectedLabelColor = Color.Black,
                                            containerColor = Color.White.copy(alpha = 0.06f),
                                            labelColor = Color.White.copy(alpha = 0.85f)
                                        ),
                                        modifier = Modifier.testTag("summary_company_$code")
                                    )
                                }
                            }
                        }
                    }
                }

                // Friendly Report Export & Custom Title Card
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = customHeader,
                            onValueChange = { customHeader = FormatUtils.capitalizeFirst(it) },
                            label = { Text("Custom Report Title (Optional)") },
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
                // SECTION 1: 🟢 Positive Calls Breakdown (zero auto-hide)
                // =========================================================================
                val positiveItems = listOf(
                    Triple("💰", "Price Asking", summary.priceAskingCount),
                    Triple("📅", "Appointment / Will Come", summary.appointmentWillComeCount),
                    Triple("🪙", "Coin Buy", summary.coinBuyCount),
                    Triple("🪙", "Coin Sell", summary.coinSellCount),
                    Triple("📍", "Location Asking", summary.locationAskingCount),
                    Triple("✨", "Other Positive", summary.otherPositiveCount)
                ).filter { it.third > 0 }
                    .map { Triple(it.first, it.second, "${it.third}") }

                AnimatedVisibility(
                    visible = positiveItems.isNotEmpty(),
                    enter = fadeIn(tween(260)) + expandVertically(tween(260)),
                    exit = fadeOut(tween(180)) + shrinkVertically(tween(180))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SummarySectionHeader(
                            title = "🟢 Positive Calls",
                            subtitle = "Price, appointments, coins, location & positive calls",
                            badgeText = "Total: ${summary.positiveCalls}",
                            badgeColor = LuxuryEmerald
                        )
                        StatGrid2Cols(
                            items = positiveItems,
                            accentColor = LuxuryEmerald,
                            containerGradient = listOf(Color(0xFF0A2E20), Color(0xFF141815))
                        )
                    }
                }

                // =========================================================================
                // SECTION 2: 🔴 Negative / Other Calls Breakdown + Nested 💎 JEWELLERY & ITEM ENQUIRIES
                // =========================================================================
                val negativeItems = listOf(
                    Triple("📍", "Long Distance", summary.longDistanceCount),
                    Triple("💱", "Money Exchange", summary.moneyExCount),
                    Triple("🏦", "Pawn", summary.pawnCount),
                    Triple("📋", "Other", summary.otherNegativeCount)
                ).filter { it.third > 0 }
                    .map { Triple(it.first, it.second, "${it.third}") }

                val enquiryItems = listOf(
                    Triple("💎", "Jewellery Availability Check", summary.jewelleryAvailabilityCount),
                    Triple("💠", "Gem", summary.gemCount),
                    Triple("⌚", "Watch", summary.watchCount),
                    Triple("🥈", "Silver", summary.silverCount),
                    Triple("💍", "Diamond", summary.diamondCount)
                ).filter { it.third > 0 }
                    .map { Triple(it.first, it.second, "${it.third}") }

                AnimatedVisibility(
                    visible = negativeItems.isNotEmpty() || enquiryItems.isNotEmpty(),
                    enter = fadeIn(tween(260)) + expandVertically(tween(260)),
                    exit = fadeOut(tween(180)) + shrinkVertically(tween(180))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SummarySectionHeader(
                            title = "🔴 Other Calls & Enquiries",
                            subtitle = "Item enquiries counted separately",
                            badgeText = "Negative: ${summary.negativeCalls}",
                            badgeColor = LuxuryRoseRed
                        )
                        if (negativeItems.isNotEmpty()) {
                            StatGrid2Cols(
                                items = negativeItems,
                                accentColor = LuxuryRoseRed,
                                containerGradient = listOf(Color(0xFF3A0C18), Color(0xFF180C11))
                            )
                        }

                        if (enquiryItems.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = LuxuryObsidianCardBg,
                                border = BorderStroke(1.2.dp, GoldAccent.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("jewellery_item_enquiries_subsection")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    SummarySectionHeader(
                                        title = "💎 Jewellery & Item Enquiries",
                                        subtitle = "Separate enquiry totals",
                                        badgeText = "Total: ${summary.enquiriesTotal}",
                                        badgeColor = GoldBright
                                    )
                                    StatGrid2Cols(
                                        items = enquiryItems,
                                        accentColor = GoldBright,
                                        containerGradient = listOf(Color(0xFF2F0823), LuxuryObsidianCardBg)
                                    )
                                }
                            }
                        }
                    }
                }

                // =========================================================================
                // SECTION 3: 🏆 Closed Customers Breakdown (Unique customers, zero auto-hide)
                // =========================================================================
                data class ClosedCardItem(
                    val emoji: String,
                    val label: String,
                    val count: Int,
                    val subtitle: String,
                    val accent: Color,
                    val gradient: List<Color>
                )
                val closedItems = listOf(
                    ClosedCardItem(
                        emoji = "👑",
                        label = "Total Closed Customers",
                        count = summary.closedUniqueCustomersCount,
                        subtitle = "${summary.closedBusinessCount} deals in period",
                        accent = GoldBright,
                        gradient = listOf(Color(0xFF3F0629), LuxuryObsidianCardBg)
                    ),
                    ClosedCardItem(
                        emoji = "🔁",
                        label = "Regular Customers (Repeat Closed)",
                        count = summary.closedRegularCustomerCount,
                        subtitle = "2+ closed businesses",
                        accent = GoldAccent,
                        gradient = listOf(Color(0xFF342404), LuxuryObsidianCardBg)
                    ),
                    ClosedCardItem(
                        emoji = "📞",
                        label = "Regular Callers (Prior Calls)",
                        count = summary.closedRegularCallerCount,
                        subtitle = "Prior CRM calls before closing",
                        accent = LuxuryBlue,
                        gradient = listOf(Color(0xFF102243), LuxuryObsidianCardBg)
                    ),
                    ClosedCardItem(
                        emoji = "🆕",
                        label = "New Customers (First Time)",
                        count = summary.closedNewCustomerCount,
                        subtitle = "1st interaction closed",
                        accent = LuxuryEmerald,
                        gradient = listOf(Color(0xFF0A2E20), LuxuryObsidianCardBg)
                    )
                ).filter { it.count > 0 }

                AnimatedVisibility(
                    visible = closedItems.isNotEmpty(),
                    enter = fadeIn(tween(240)) + expandVertically(tween(240)),
                    exit = fadeOut(tween(180)) + shrinkVertically(tween(180))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SummarySectionHeader(
                            title = "🏆 Closed Customers Breakdown",
                            subtitle = "Unique customers without duplicate counting",
                            badgeText = "Unique: ${summary.closedUniqueCustomersCount}",
                            badgeColor = GoldBright
                        )
                        closedItems.chunked(2).forEach { rowCards ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowCards.forEach { card ->
                                    LuxuryStatGridCard(
                                        emoji = card.emoji,
                                        label = card.label,
                                        countText = "${card.count}",
                                        subtitle = card.subtitle,
                                        accentColor = card.accent,
                                        containerGradient = card.gradient,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // =========================================================================
                // SECTION 4: 🏢 Breakdown by Company (Zero-record companies hidden automatically)
                // =========================================================================
                AnimatedVisibility(
                    visible = summary.companyBreakdowns.isNotEmpty(),
                    enter = fadeIn(tween(260)) + expandVertically(tween(260)),
                    exit = fadeOut(tween(180)) + shrinkVertically(tween(180))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SummarySectionHeader(
                            title = "🏢 Breakdown by Company",
                            subtitle = "Selected Date: $periodDisplay • Role: ${activeRole.displayName}",
                            badgeText = "${summary.companyBreakdowns.size} active",
                            badgeColor = GoldBright
                        )
                        summary.companyBreakdowns.forEach { companyStats ->
                            LuxuryCompanyBreakdownCard(
                                company = companyStats,
                                dateLabel = periodDisplay
                            )
                        }
                    }
                }

                // =========================================================================
                // SECTION 5: 📊 Overall CRM Snapshot (Always visible even when values are 0)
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

    if (showRoleSwitcher) {
        RoleSwitcherAndAdminLoginDialog(
            authSession = authSession,
            accessControl = accessControl,
            onDismiss = { showRoleSwitcher = false },
            onSelectNonAdminRole = onSelectNonAdminRole,
            onSignInAdmin = onSignInAdmin,
            onSignInAccount = onSignInAccount,
            onSignOut = onSignOutAccount
        )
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
            }
        }
    }
}
