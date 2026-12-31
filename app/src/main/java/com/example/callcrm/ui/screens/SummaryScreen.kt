package com.example.callcrm.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.model.PettyCashEntry
import com.example.callcrm.model.TeamMemberPresence
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.ui.components.AdminCompactOverviewSection
import com.example.callcrm.ui.components.CustomDateRangePickerModal
import com.example.callcrm.ui.components.StaffAndPettyCashPerformanceSection
import com.example.callcrm.ui.components.SuperAdminPresenceCardsSection
import com.example.callcrm.ui.components.EditorialLedgerCard
import com.example.callcrm.ui.components.EditorialQuadGridCard
import com.example.callcrm.ui.components.GoldAmbientAuraBackground
import com.example.callcrm.ui.components.LedgerItemData
import com.example.callcrm.ui.components.LuxuryBlue
import com.example.callcrm.ui.components.LuxuryCompanyBreakdownCard
import com.example.callcrm.ui.components.LuxuryEmerald
import com.example.callcrm.ui.components.LuxuryRoseRed
import com.example.callcrm.ui.components.QuadStatData
import com.example.callcrm.ui.components.RanLankaSummaryHeroHeader
import com.example.callcrm.ui.components.RoleSwitcherAndAdminLoginDialog
import com.example.callcrm.ui.components.ShimmerSkeleton
import com.example.callcrm.ui.components.StaggeredReveal
import com.example.callcrm.ui.components.SummaryCallMixDonutCard
import com.example.callcrm.ui.components.SummaryEmptyStateCard
import com.example.callcrm.ui.components.SummarySectionHeader
import com.example.callcrm.ui.components.summaryBlue
import com.example.callcrm.ui.components.summaryCardSurface
import com.example.callcrm.ui.components.summaryEmerald
import com.example.callcrm.ui.components.summaryGoldText
import com.example.callcrm.ui.components.summaryHairlineGold
import com.example.callcrm.ui.components.summaryMaroonText
import com.example.callcrm.ui.components.summaryPageBg
import com.example.callcrm.ui.components.summaryRoseRed
import com.example.callcrm.ui.components.summarySoftEmerald
import com.example.callcrm.ui.components.summarySoftGold
import com.example.callcrm.ui.components.summaryTextMuted
import com.example.callcrm.ui.components.summaryTextPrimary
import com.example.callcrm.ui.motion.pressScale
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.components.FollowUpConversionCard
import com.example.callcrm.ui.components.LeadSourceReportCard
import com.example.callcrm.ui.components.MultiCompanyReportDialog
import com.example.callcrm.util.FormatUtils
import com.example.callcrm.util.SummaryCsvExporter
import com.example.callcrm.util.SummaryPdfExporter
import com.example.callcrm.util.SummaryPeriod
import com.example.callcrm.util.SummaryReportCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
    onSignOutAccount: () -> Unit = {},
    allRecords: List<CrmRecord> = records,
    teamPresence: List<TeamMemberPresence> = emptyList(),
    todayPettyCash: List<PettyCashEntry> = emptyList(),
    onRefreshPresence: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = remember { FormatUtils.todayDate() }
    val activeRole = authSession.effectiveRole
    val isSuperAdmin = authSession.isSuperAdmin
    val isManagerial = remember(accessControl, authSession) { accessControl.isManagerialSession(authSession) }
    val canSeeFullSummary = remember(accessControl, authSession, isSuperAdmin) {
        isSuperAdmin || accessControl.canSessionViewAllSummary(authSession)
    }
    val showDetailedCards = canSeeFullSummary || !isManagerial

    var selectedDate by remember { mutableStateOf(today) }
    var selectedPeriod by remember { mutableStateOf(SummaryPeriod.TODAY) }
    var customStartDate by remember { mutableStateOf(today) }
    var customEndDate by remember { mutableStateOf(today) }
    var selectedCompanies by remember { mutableStateOf<Set<String>>(emptySet()) }
    var customHeader by remember { mutableStateOf("") }
    var showCustomTitleEditor by remember { mutableStateOf(false) }
    var copiedFlash by remember { mutableStateOf(false) }

    var snapshotAllTime by remember { mutableStateOf(true) }
    var hideZerosForRange by remember { mutableStateOf(true) }
    var showMainDatePicker by remember { mutableStateOf(false) }
    var showMainRangePicker by remember { mutableStateOf(false) }
    var showRoleSwitcher by remember { mutableStateOf(false) }
    var showMultiCompanyDialog by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }

    val isDailyPeriod = selectedPeriod == SummaryPeriod.TODAY || selectedPeriod == SummaryPeriod.YESTERDAY
    val effectiveHideZeros = if (isDailyPeriod) true else hideZerosForRange

    LaunchedEffect(copiedFlash) {
        if (copiedFlash) {
            delay(1800)
            copiedFlash = false
        }
    }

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
        visibleCompanyNames,
        effectiveHideZeros
    ) {
        SummaryReportCalculator.calculate(
            records = roleScopedRecords,
            selectedDate = selectedDate,
            period = selectedPeriod,
            selectedCompanyCodes = selectedCompanies,
            customStartDate = customStartDate,
            customEndDate = customEndDate,
            configuredCompanies = visibleCompanyNames,
            hideZeros = effectiveHideZeros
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

    val categorizedTotal = summary.positiveCalls + summary.enquiriesTotal + summary.negativeCalls
    val positiveRatePct = if (categorizedTotal > 0) {
        (summary.positiveCalls * 100f) / categorizedTotal
    } else {
        0f
    }

    val hasPeriodActivity = summary.totalCalls > 0 ||
        summary.closedBusinessCount > 0 ||
        summary.enquiriesTotal > 0 ||
        summary.appointmentsCount > 0 ||
        summary.visitedOnlyCount > 0

    val pageBg = summaryPageBg()
    val cardBg = summaryCardSurface()
    val hairline = summaryHairlineGold()
    val textPrimary = summaryTextPrimary()
    val textMuted = summaryTextMuted()
    val goldTxt = summaryGoldText()
    val maroonTxt = summaryMaroonText()
    val emerald = summaryEmerald()
    val roseRed = summaryRoseRed()
    val blue = summaryBlue()
    val softGold = summarySoftGold()
    val softEmerald = summarySoftEmerald()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
    ) {
        // Breathing light-luxury gold & blush ambient silk background
        GoldAmbientAuraBackground()

        // Delicate centered Ran Lanka wordmark watermark
        Image(
            painter = painterResource(id = R.drawable.ranlanka_watermark),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .align(Alignment.Center)
                .alpha(0.042f)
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
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Signature Ran Lanka Executive Masthead
                StaggeredReveal(delayMillis = 0) {
                    RanLankaSummaryHeroHeader(
                        periodDisplay = periodDisplay,
                        dealTotalLkr = summary.dealTotalLkr,
                        closedDealsCount = summary.closedBusinessCount,
                        totalWeightGrams = summary.totalWeightGrams,
                        positiveRatePercent = positiveRatePct,
                        totalCalls = categorizedTotal,
                        activeRole = activeRole,
                        onOpenRoleSwitcher = { showRoleSwitcher = true }
                    )
                }

                // 1A. SUPER ADMIN ONLY: Daily online/off time & monthly active days cards
                if (isSuperAdmin) {
                    StaggeredReveal(delayMillis = 25) {
                        SuperAdminPresenceCardsSection(
                            presenceList = teamPresence,
                            accessControl = accessControl,
                            onRefresh = onRefreshPresence
                        )
                    }
                } else if (isManagerial) {
                    // 1B. Admin / Boss / Manager default view: Staff online + total saved + closed deals ONLY
                    StaggeredReveal(delayMillis = 25) {
                        AdminCompactOverviewSection(
                            presenceList = teamPresence,
                            totalSavedCalls = summary.totalCalls,
                            closedDealsCount = summary.closedBusinessCount,
                            closedVolumeLkr = summary.dealTotalLkr,
                            todayPettyCash = todayPettyCash,
                            periodDisplay = periodDisplay,
                            canSeeFullSummary = canSeeFullSummary,
                            onRefreshPresence = onRefreshPresence
                        )
                    }
                }

                // Detailed Lead Source & Follow-Up Health (Super Admin + selected canViewAllSummary Admins + Staff own scope)
                if (showDetailedCards) {
                    // TOP CARD: "Where customers come from" (Lead Source Analytics)
                    StaggeredReveal(delayMillis = 40) {
                        LeadSourceReportCard(
                            records = roleScopedRecords,
                            startDate = summary.startDate,
                            endDate = summary.endDate,
                            availableCompanies = visibleCompanyNames,
                            onExportCsv = { analytics ->
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        SummaryCsvExporter.exportLeadSourceCsv(
                                            context = context,
                                            analytics = analytics,
                                            startDate = summary.startDate,
                                            endDate = summary.endDate
                                        )
                                    }
                                    res.onSuccess { exp ->
                                        onShowMessage("Saved ${exp.fileName}")
                                        exp.shareUri?.let { SummaryCsvExporter.launchShareCsv(context, it, exp.fileName) }
                                    }.onFailure { err ->
                                        onShowMessage("CSV export failed: ${err.message}")
                                    }
                                }
                            },
                            onOpenMultiCompanyReport = { showMultiCompanyDialog = true }
                        )
                    }

                    // Follow-Up & Conversion Health Card (unified follow-up rule)
                    StaggeredReveal(delayMillis = 50) {
                        FollowUpConversionCard(
                            scopedRecords = roleScopedRecords,
                            allRecords = allRecords,
                            today = today
                        )
                    }
                }

                // 2. Refined Period, Date & Company Controls (clean airy strip — no nested clutter)
                StaggeredReveal(delayMillis = 60) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Clean wrapping Period Tabs (never slices labels at screen edge)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                SummaryPeriod.TODAY to "Today",
                                SummaryPeriod.YESTERDAY to "Yesterday",
                                SummaryPeriod.THIS_WEEK to "This Week",
                                SummaryPeriod.THIS_MONTH to "This Month",
                                SummaryPeriod.CUSTOM_RANGE to "Custom"
                            ).forEach { (period, label) ->
                                val isSelected = selectedPeriod == period
                                Surface(
                                    onClick = {
                                        if (period == SummaryPeriod.CUSTOM_RANGE) {
                                            selectedPeriod = SummaryPeriod.CUSTOM_RANGE
                                            showMainRangePicker = true
                                        } else {
                                            selectedDate = today
                                            selectedPeriod = period
                                        }
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isSelected) MaroonPrimary else cardBg,
                                    border = BorderStroke(
                                        0.9.dp,
                                        if (isSelected) GoldAccent.copy(alpha = 0.72f) else hairline
                                    ),
                                    shadowElevation = if (isSelected) 2.dp else 0.dp,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("summary_period_${period.name.lowercase()}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) Color.White else textPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        // Compact Date Stepper Bar
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cardBg,
                            border = BorderStroke(0.9.dp, hairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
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
                                        tint = maroonTxt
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
                                    shape = RoundedCornerShape(999.dp),
                                    color = softGold,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("summary_date_selector")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CalendarToday,
                                            contentDescription = "Pick summary date",
                                            tint = goldTxt,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = periodDisplay,
                                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                                            fontWeight = FontWeight.Bold,
                                            color = textPrimary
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
                                        tint = maroonTxt
                                    )
                                }
                            }
                        }

                        // Clean wrapping Company Filter Pills (all companies visible at a glance)
                        if (visibleCompanyNames.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                val allSelected = selectedCompanies.isEmpty()
                                Surface(
                                    onClick = { selectedCompanies = emptySet() },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (allSelected) GoldAccent else cardBg,
                                    border = BorderStroke(
                                        0.9.dp,
                                        if (allSelected) GoldAccent else hairline
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("summary_company_all")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = "All (${visibleCompanyNames.size})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (allSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (allSelected) Color(0xFF1E1400) else textPrimary
                                        )
                                    }
                                }
                                visibleCompanyNames.forEach { companyName ->
                                    val code = FormatUtils.extractCompanyCode(companyName)
                                    val isSelected = companyName in selectedCompanies
                                    Surface(
                                        onClick = {
                                            selectedCompanies = if (isSelected) {
                                                selectedCompanies - companyName
                                            } else {
                                                selectedCompanies + companyName
                                            }
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (isSelected) GoldAccent else cardBg,
                                        border = BorderStroke(
                                            0.9.dp,
                                            if (isSelected) GoldAccent else hairline
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("summary_company_$code")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = code,
                                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) Color(0xFF1E1400) else textPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Hide-0 Option: Auto-hidden on Daily; clean checkbox on Weekly / Monthly / Custom
                        AnimatedVisibility(
                            visible = !isDailyPeriod,
                            enter = fadeIn(tween(220)) + expandVertically(tween(220)),
                            exit = fadeOut(tween(180)) + shrinkVertically(tween(180))
                        ) {
                            Surface(
                                onClick = { hideZerosForRange = !hideZerosForRange },
                                shape = RoundedCornerShape(14.dp),
                                color = if (hideZerosForRange) softEmerald else cardBg,
                                border = BorderStroke(
                                    0.9.dp,
                                    if (hideZerosForRange) emerald.copy(alpha = 0.42f) else hairline
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("summary_hide_zeros_toggle")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = hideZerosForRange,
                                        onCheckedChange = { hideZerosForRange = it },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = emerald,
                                            uncheckedColor = goldTxt
                                        ),
                                        modifier = Modifier.testTag("summary_hide_zeros_checkbox")
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Hide 0 items (Clean summary)",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = textPrimary
                                        )
                                        Text(
                                            text = if (hideZerosForRange) {
                                                "Applied to screen, WhatsApp copy & PDF"
                                            } else {
                                                "Showing all categories & companies including 0"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = textMuted
                                        )
                                    }
                                }
                            }
                        }

                        if (isDailyPeriod) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = emerald,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Daily view hides 0-value items automatically",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = textMuted
                                )
                            }
                        }
                    }
                }

                // 3. Sleek Primary Export Bar (WhatsApp Copy, Download PDF, Share PDF)
                if (showDetailedCards) {
                    StaggeredReveal(delayMillis = 100) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val reportText = SummaryReportCalculator.buildWhatsAppReport(
                                        summary = summary,
                                        overallSnapshot = overallSnapshot,
                                        customHeader = customHeader,
                                        hideZeros = effectiveHideZeros
                                    )
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("Ran Lanka CRM Summary", reportText))
                                    copiedFlash = true
                                    onShowMessage("WhatsApp report copied ($periodDisplay)")
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = LuxuryEmerald),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1.05f)
                                    .height(48.dp)
                                    .pressScale()
                                    .testTag("copy_whatsapp_report_button")
                            ) {
                                Icon(
                                    imageVector = if (copiedFlash) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (copiedFlash) "Copied!" else "WhatsApp",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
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
                                                customHeader = customHeader,
                                                hideZeros = effectiveHideZeros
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
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .pressScale()
                                    .testTag("download_summary_pdf_button")
                            ) {
                                if (isExporting) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isExporting) "Saving..." else "Save PDF",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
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
                                                customHeader = customHeader,
                                                hideZeros = effectiveHideZeros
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
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = cardBg),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .width(48.dp)
                                    .height(48.dp)
                                    .pressScale()
                                    .testTag("share_summary_pdf_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = "Share PDF",
                                    tint = goldTxt,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Subtle toggle for custom report title (keeps layout airy until needed)
                        TextButton(
                            onClick = { showCustomTitleEditor = !showCustomTitleEditor },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = goldTxt,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = when {
                                    showCustomTitleEditor -> "Hide report title editor"
                                    customHeader.isNotBlank() -> "Title: ${customHeader.take(22)}"
                                    else -> "Customize report title"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = goldTxt
                            )
                        }

                        AnimatedVisibility(
                            visible = showCustomTitleEditor,
                            enter = fadeIn(tween(200)) + expandVertically(tween(200)),
                            exit = fadeOut(tween(150)) + shrinkVertically(tween(150))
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
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("summary_custom_header_input")
                            )
                        }
                    }
                }
                }

                // 4. Visual Call Activity Pulse (Shimmer while initial loading, then Animated Live Donut Chart)
                if (showDetailedCards) StaggeredReveal(delayMillis = 140) {
                    if (isRefreshing && records.isEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ShimmerSkeleton(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(176.dp),
                                cornerRadius = 22.dp
                            )
                            ShimmerSkeleton(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp),
                                cornerRadius = 20.dp
                            )
                        }
                    } else if (hasPeriodActivity || !effectiveHideZeros) {
                        SummaryCallMixDonutCard(
                            totalCalls = summary.totalCalls,
                            positiveCalls = summary.positiveCalls,
                            enquiriesCalls = summary.enquiriesTotal,
                            negativeCalls = summary.negativeCalls,
                            appointmentsCount = summary.appointmentsCount,
                            visitsCount = summary.visitedOnlyCount
                        )
                    } else {
                        SummaryEmptyStateCard(periodDisplay = periodDisplay)
                    }
                }

                // 5. Positive Calls Editorial Ledger Card
                val positiveItems = listOf(
                    LedgerItemData("Price Asking", summary.priceAskingCount),
                    LedgerItemData("Appointment / Will Come", summary.appointmentWillComeCount),
                    LedgerItemData("Coin Buy", summary.coinBuyCount),
                    LedgerItemData("Coin Sell", summary.coinSellCount),
                    LedgerItemData("Location Asking", summary.locationAskingCount),
                    LedgerItemData("Other Positive", summary.otherPositiveCount)
                ).let { if (effectiveHideZeros) it.filter { item -> item.count > 0 } else it }

                AnimatedVisibility(
                    visible = showDetailedCards && positiveItems.isNotEmpty(),
                    enter = fadeIn(tween(260)) + expandVertically(tween(260)),
                    exit = fadeOut(tween(180)) + shrinkVertically(tween(180))
                ) {
                    EditorialLedgerCard(
                        title = "Positive Calls",
                        subtitle = "Price, appointments, coins & inquiries",
                        icon = Icons.Rounded.TrendingUp,
                        totalBadge = "Total ${summary.positiveCalls}",
                        accentColor = emerald,
                        items = positiveItems
                    )
                }

                // 6. Other Calls Editorial Ledger Card
                val negativeItems = listOf(
                    LedgerItemData("Long Distance", summary.longDistanceCount),
                    LedgerItemData("Money Exchange", summary.moneyExCount),
                    LedgerItemData("Pawn", summary.pawnCount),
                    LedgerItemData("Other", summary.otherNegativeCount)
                ).let { if (effectiveHideZeros) it.filter { item -> item.count > 0 } else it }

                AnimatedVisibility(
                    visible = showDetailedCards && negativeItems.isNotEmpty(),
                    enter = fadeIn(tween(260)) + expandVertically(tween(260)),
                    exit = fadeOut(tween(180)) + shrinkVertically(tween(180))
                ) {
                    EditorialLedgerCard(
                        title = "Other Calls",
                        subtitle = "Non-gold or out-of-range calls",
                        icon = Icons.Rounded.CallReceived,
                        totalBadge = "Total ${summary.negativeCalls}",
                        accentColor = roseRed,
                        items = negativeItems
                    )
                }

                // 7. Jewellery & Item Enquiries (Warm Champagne Gold Card)
                val enquiryItems = listOf(
                    LedgerItemData("Jewellery Availability Check", summary.jewelleryAvailabilityCount),
                    LedgerItemData("Gem", summary.gemCount),
                    LedgerItemData("Watch", summary.watchCount),
                    LedgerItemData("Silver", summary.silverCount),
                    LedgerItemData("Diamond", summary.diamondCount)
                ).let { if (effectiveHideZeros) it.filter { item -> item.count > 0 } else it }

                AnimatedVisibility(
                    visible = showDetailedCards && enquiryItems.isNotEmpty(),
                    enter = fadeIn(tween(260)) + expandVertically(tween(260)),
                    exit = fadeOut(tween(180)) + shrinkVertically(tween(180))
                ) {
                    EditorialLedgerCard(
                        title = "Jewellery & Item Enquiries",
                        subtitle = "Tracked separately from gold calls",
                        icon = Icons.Rounded.Diamond,
                        totalBadge = "Total ${summary.enquiriesTotal}",
                        accentColor = goldTxt,
                        items = enquiryItems,
                        warmGoldTint = true,
                        modifier = Modifier.testTag("jewellery_item_enquiries_subsection")
                    )
                }

                // 8. Closed Customers Breakdown (Clean Hairline Quad Card)
                val closedQuadItems = listOf(
                    QuadStatData(
                        label = "Closed Customers",
                        value = "${summary.closedUniqueCustomersCount}",
                        subtitle = "${summary.closedBusinessCount} total deals",
                        icon = Icons.Rounded.WorkspacePremium,
                        accent = maroonTxt
                    ),
                    QuadStatData(
                        label = "Regular Customers",
                        value = "${summary.closedRegularCustomerCount}",
                        subtitle = "Repeat or marked Regular",
                        icon = Icons.Rounded.Repeat,
                        accent = goldTxt
                    ),
                    QuadStatData(
                        label = "Regular Callers",
                        value = "${summary.closedRegularCallerCount}",
                        subtitle = "Prior calls before closing",
                        icon = Icons.Rounded.PhoneInTalk,
                        accent = blue
                    ),
                    QuadStatData(
                        label = "New Customers",
                        value = "${summary.closedNewCustomerCount}",
                        subtitle = "First-time closed",
                        icon = Icons.Rounded.PersonAdd,
                        accent = emerald
                    )
                ).let { list ->
                    if (effectiveHideZeros) list.filter { (it.value.toIntOrNull() ?: 0) > 0 } else list
                }

                AnimatedVisibility(
                    visible = showDetailedCards && closedQuadItems.isNotEmpty(),
                    enter = fadeIn(tween(240)) + expandVertically(tween(240)),
                    exit = fadeOut(tween(180)) + shrinkVertically(tween(180))
                ) {
                    EditorialQuadGridCard(
                        title = "Closed Customers",
                        subtitle = "Unique customers without duplicate counts",
                        headerIcon = Icons.Rounded.Verified,
                        headerAccent = maroonTxt,
                        headerBadge = "${summary.closedUniqueCustomersCount} Unique",
                        items = closedQuadItems
                    )
                }

                // 8B. Staff Performance & Petty Cash (Super Admin + selected canViewAllSummary Admins ONLY)
                if (canSeeFullSummary) {
                    val periodRecords = remember(roleScopedRecords, summary.startDate, summary.endDate) {
                        roleScopedRecords.filter { rec ->
                            val d = CrmRepository.recordCallDateIso(rec)
                            d.length == 10 && d >= summary.startDate && d <= summary.endDate
                        }
                    }
                    StaggeredReveal(delayMillis = 155) {
                        StaffAndPettyCashPerformanceSection(
                            periodRecords = periodRecords,
                            todayPettyCash = todayPettyCash,
                            periodDisplay = periodDisplay
                        )
                    }
                }

                // 9. Company Performance Cards
                AnimatedVisibility(
                    visible = showDetailedCards && summary.companyBreakdowns.isNotEmpty(),
                    enter = fadeIn(tween(260)) + expandVertically(tween(260)),
                    exit = fadeOut(tween(180)) + shrinkVertically(tween(180))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SummarySectionHeader(
                            title = "By Company",
                            subtitle = "Role view: ${activeRole.displayName} • $periodDisplay",
                            badgeText = if (effectiveHideZeros) "${summary.companyBreakdowns.size} Active" else "${summary.companyBreakdowns.size} Total",
                            badgeColor = maroonTxt
                        )
                        summary.companyBreakdowns.forEach { companyStats ->
                            LuxuryCompanyBreakdownCard(
                                company = companyStats,
                                dateLabel = periodDisplay,
                                hideZeros = effectiveHideZeros
                            )
                        }
                    }
                }

                // 10. Overall CRM Snapshot (Clean Executive Closing Card)
                if (showDetailedCards) StaggeredReveal(delayMillis = 180) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "CRM Snapshot",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = textPrimary
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = cardBg,
                                border = BorderStroke(0.9.dp, hairline)
                            ) {
                                Row(modifier = Modifier.padding(3.dp)) {
                                    Surface(
                                        onClick = { snapshotAllTime = true },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (snapshotAllTime) MaroonPrimary else Color.Transparent,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("snapshot_mode_all_time")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = "All-Time",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (snapshotAllTime) Color.White else textMuted
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = { snapshotAllTime = false },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (!snapshotAllTime) MaroonPrimary else Color.Transparent,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("snapshot_mode_filtered")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = "Period",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (!snapshotAllTime) Color.White else textMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        EditorialQuadGridCard(
                            title = if (snapshotAllTime) "All-Time Totals" else "Period Totals",
                            subtitle = if (snapshotAllTime) "Complete Firebase CRM records" else periodDisplay,
                            headerIcon = Icons.Rounded.FolderShared,
                            headerAccent = goldTxt,
                            items = listOf(
                                QuadStatData(
                                    label = "CRM Records",
                                    value = "${overallSnapshot.totalRecords}",
                                    subtitle = if (snapshotAllTime) "All saved records" else "Records in period",
                                    icon = Icons.Rounded.FolderShared,
                                    accent = textPrimary
                                ),
                                QuadStatData(
                                    label = "Closed Customers",
                                    value = "${overallSnapshot.closedUniqueCustomers}",
                                    subtitle = "${overallSnapshot.closedDealsCount} closed deals",
                                    icon = Icons.Rounded.Verified,
                                    accent = emerald
                                ),
                                QuadStatData(
                                    label = "Deal Volume",
                                    value = FormatUtils.formatLkr(overallSnapshot.dealVolumeLkr),
                                    subtitle = "Actual transaction value",
                                    icon = Icons.Rounded.Payments,
                                    accent = goldTxt
                                ),
                                QuadStatData(
                                    label = "Regular Customers",
                                    value = "${overallSnapshot.regularCustomersCount}",
                                    subtitle = "2+ closed or marked",
                                    icon = Icons.Rounded.Star,
                                    accent = maroonTxt
                                )
                            )
                        )
                    }
                }

                Spacer(Modifier.height(96.dp))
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

    if (showMultiCompanyDialog) {
        MultiCompanyReportDialog(
            records = roleScopedRecords,
            startDate = summary.startDate,
            endDate = summary.endDate,
            onDismiss = { showMultiCompanyDialog = false },
            onExportCsv = { profiles ->
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        SummaryCsvExporter.exportMultiCompanyCsv(
                            context = context,
                            profiles = profiles,
                            startDate = summary.startDate,
                            endDate = summary.endDate
                        )
                    }
                    res.onSuccess { exp ->
                        onShowMessage("Saved ${exp.fileName}")
                        exp.shareUri?.let { SummaryCsvExporter.launchShareCsv(context, it, exp.fileName) }
                    }.onFailure { err ->
                        onShowMessage("CSV export failed: ${err.message}")
                    }
                }
            }
        )
    }
}
