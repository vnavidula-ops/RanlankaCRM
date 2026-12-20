package com.example.callcrm.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.R
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.model.CrmWebSettings
import java.io.File
import java.io.FileOutputStream

enum class SummaryPeriod(val label: String) {
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    THIS_WEEK("This Week"),
    THIS_MONTH("This Month"),
    CUSTOM_RANGE("Custom Date");

    companion object {
        val DAILY = TODAY
        val WEEKLY = THIS_WEEK
        val MONTHLY = THIS_MONTH
    }
}

enum class CallSummaryCategory {
    PRICE_ASKING,
    COIN_BUY,
    COIN_SELL,
    APPOINTMENT_WILL_COME,
    LOCATION_ASKING,
    OTHER_POSITIVE,
    LONG_DISTANCE,
    MONEY_EXCHANGE,
    PAWN,
    OTHER,
    JEWELLERY_AVAILABILITY_CHECK,
    GEM,
    WATCH,
    SILVER,
    DIAMOND;

    fun isPositive(): Boolean = when (this) {
        PRICE_ASKING,
        COIN_BUY,
        COIN_SELL,
        APPOINTMENT_WILL_COME,
        LOCATION_ASKING,
        OTHER_POSITIVE -> true
        else -> false
    }

    fun isNegative(): Boolean = when (this) {
        LONG_DISTANCE,
        MONEY_EXCHANGE,
        PAWN,
        OTHER -> true
        else -> false
    }

    fun isEnquiry(): Boolean = when (this) {
        JEWELLERY_AVAILABILITY_CHECK,
        GEM,
        WATCH,
        SILVER,
        DIAMOND -> true
        else -> false
    }
}

data class CompanySummaryBreakdown(
    val companyName: String,
    val companyCode: String,
    val totalCalls: Int = 0,
    val positiveCalls: Int = 0,
    val negativeCalls: Int = 0,
    val enquiriesCalls: Int = 0,
    val appointments: Int = 0,
    val visits: Int = 0,
    val closedBusiness: Int = 0,
    val dealVolumeLkr: Double = 0.0
) {
    val hasActivity: Boolean
        get() = totalCalls > 0 ||
            enquiriesCalls > 0 ||
            appointments > 0 ||
            visits > 0 ||
            closedBusiness > 0 ||
            dealVolumeLkr > 0.0
}

data class OverallSnapshotData(
    val isAllTime: Boolean = true,
    val totalRecords: Int = 0,
    val closedUniqueCustomers: Int = 0,
    val closedDealsCount: Int = 0,
    val dealVolumeLkr: Double = 0.0,
    val regularCustomersCount: Int = 0
)

data class DailySummaryData(
    val date: String,
    val startDate: String = date,
    val endDate: String = date,
    val period: SummaryPeriod = SummaryPeriod.TODAY,
    val selectedCompanies: List<String> = emptyList(),
    val totalCalls: Int,
    val positiveCalls: Int,
    val negativeCalls: Int,
    // Positive breakdown (zero-count auto-hide)
    val priceAskingCount: Int = 0,
    val coinBuyCount: Int = 0,
    val coinSellCount: Int = 0,
    val appointmentWillComeCount: Int = 0,
    val locationAskingCount: Int = 0,
    val otherPositiveCount: Int = 0,
    // Negative / Other breakdown (exact 4 categories)
    val longDistanceCount: Int = 0,
    val moneyExCount: Int = 0,
    val pawnCount: Int = 0,
    val otherNegativeCount: Int = 0,
    // Jewellery & Item Enquiries subsection (exact 5 categories; excluded from negativeCalls)
    val jewelleryAvailabilityCount: Int = 0,
    val gemCount: Int = 0,
    val watchCount: Int = 0,
    val silverCount: Int = 0,
    val diamondCount: Int = 0,
    val enquiriesTotal: Int = 0,
    // Closed customers breakdown (unique customer counts without duplicates)
    val closedBusinessCount: Int,
    val closedUniqueCustomersCount: Int = closedBusinessCount,
    val closedRegularCustomerCount: Int = 0,
    val closedRegularCallerCount: Int = 0,
    val closedNewCustomerCount: Int = 0,
    val visitedOnlyCount: Int,
    val dealTotalLkr: Double,
    val totalWeightGrams: Double,
    val appointmentsCount: Int,
    val cancelledCount: Int,
    val companyBreakdowns: List<CompanySummaryBreakdown> = emptyList(),
    val byCompany: List<Map.Entry<String, Int>>,
    val byBranch: List<Map.Entry<String, Int>>,
    val dayRecords: List<CrmRecord>
)

object SummaryReportCalculator {

    fun classifyCallCategory(record: CrmRecord): CallSummaryCategory {
        val rawType = record.callType.trim().lowercase()
        val rawStatus = record.status.trim().lowercase()

        fun matchCategory(token: String): CallSummaryCategory? {
            if (token.isBlank()) return null
            return when {
                token in setOf("coin buy", "coin_buy", "buy coin", "coins buy") ->
                    CallSummaryCategory.COIN_BUY
                token in setOf("coin sell", "coin_sell", "sell coin", "coins sell", "coin customer", "coin cus") ->
                    CallSummaryCategory.COIN_SELL
                token == "appointment" || token == "will come" || token == "positive / appointment" ->
                    CallSummaryCategory.APPOINTMENT_WILL_COME
                token in setOf(
                    "positive / price asking",
                    "positive/price asking",
                    "price asking",
                    "price asking only"
                ) || token.contains("price asking") ->
                    CallSummaryCategory.PRICE_ASKING
                token in setOf("location asking", "location_asking") ->
                    CallSummaryCategory.LOCATION_ASKING
                token in setOf("positive", "gold juwellary buy", "gold jewellery buy") ->
                    CallSummaryCategory.OTHER_POSITIVE
                token in setOf(
                    "jewellery availability check",
                    "jewelry availability check",
                    "juweleary availability chek",
                    "jewellery_availability_check",
                    "availability check"
                ) -> CallSummaryCategory.JEWELLERY_AVAILABILITY_CHECK
                token in setOf("gem", "gems", "gemstone") ->
                    CallSummaryCategory.GEM
                token in setOf("watch", "watches") ->
                    CallSummaryCategory.WATCH
                token in setOf("silver", "silver rate", "silver inquiry") ->
                    CallSummaryCategory.SILVER
                token in setOf("diamond only", "diamond_only", "diamond") ->
                    CallSummaryCategory.DIAMOND
                token in setOf("long distance", "long_distance", "longdistance", "outstation") ->
                    CallSummaryCategory.LONG_DISTANCE
                token in setOf("money ex", "money exchange", "moneyex", "money_ex", "currency exchange") ->
                    CallSummaryCategory.MONEY_EXCHANGE
                token in setOf("pawn", "pwn", "pawning") ->
                    CallSummaryCategory.PAWN
                token in setOf(
                    "other",
                    "testing report",
                    "testing_report",
                    "testing",
                    "test report",
                    "carat check",
                    "assay",
                    "wrong",
                    "wrong number",
                    "wrong_number",
                    "mistake",
                    "broken jewellery",
                    "broken jewelry",
                    "broken juwellary",
                    "broken_jewellery",
                    "not interested",
                    "pending",
                    "cancelled",
                    "appointment cancelled",
                    "not visited / not answer",
                    "not visited",
                    "not answer",
                    "no answer - completed",
                    "no answer"
                ) -> CallSummaryCategory.OTHER
                token in CrmWebSettings.POSITIVE_CALL_TYPES -> CallSummaryCategory.OTHER_POSITIVE
                else -> null
            }
        }

        return matchCategory(rawType)
            ?: matchCategory(rawStatus)
            ?: CallSummaryCategory.OTHER
    }

    fun isNegativeCall(record: CrmRecord): Boolean {
        return classifyCallCategory(record).isNegative()
    }

    fun resolveDateRange(
        selectedDate: String,
        period: SummaryPeriod,
        customStartDate: String = selectedDate,
        customEndDate: String = selectedDate
    ): Pair<String, String> {
        val anchor = FormatUtils.normalizeIsoDate(selectedDate).ifBlank { FormatUtils.todayDate() }
        return when (period) {
            SummaryPeriod.TODAY -> anchor to anchor
            SummaryPeriod.YESTERDAY -> {
                val y = FormatUtils.shiftDate(anchor, -1)
                y to y
            }
            SummaryPeriod.THIS_WEEK -> FormatUtils.weekRangeForDate(anchor)
            SummaryPeriod.THIS_MONTH -> FormatUtils.monthRangeForDate(anchor)
            SummaryPeriod.CUSTOM_RANGE -> {
                val s = FormatUtils.normalizeIsoDate(customStartDate).ifBlank { anchor }
                val e = FormatUtils.normalizeIsoDate(customEndDate).ifBlank { s }
                if (s <= e) s to e else e to s
            }
        }
    }

    fun canUserAccessRecord(
        record: CrmRecord,
        role: CrmUserRole,
        accessControl: CrmAccessControlConfig,
        allowedCompaniesOverride: List<String>? = null
    ): Boolean {
        if (role == CrmUserRole.ADMIN) return true
        val allowed = allowedCompaniesOverride ?: accessControl.companiesForRole(role)
        if (allowed.isEmpty()) return false
        if (record.company.isBlank() && record.branch.isBlank() && record.showroom.isBlank()) {
            return false
        }
        return allowed.any { companyName ->
            FormatUtils.matchesCompanyEntry(
                company = record.company,
                branch = record.branch,
                showroom = record.showroom,
                companyFilter = companyName
            )
        }
    }

    fun canUserAccessRecord(
        record: CrmRecord,
        session: com.example.callcrm.model.AuthSessionState,
        accessControl: CrmAccessControlConfig
    ): Boolean = canUserAccessRecord(
        record = record,
        role = session.effectiveRole,
        accessControl = accessControl,
        allowedCompaniesOverride = accessControl.companiesForSession(session)
    )

    fun filterRecordsByRoleCompanies(
        records: List<CrmRecord>,
        role: CrmUserRole,
        accessControl: CrmAccessControlConfig,
        allowedCompaniesOverride: List<String>? = null
    ): List<CrmRecord> {
        if (role == CrmUserRole.ADMIN) return records
        val allowed = allowedCompaniesOverride ?: accessControl.companiesForRole(role)
        if (allowed.isEmpty()) return emptyList()
        if (allowed.size >= accessControl.companies.size &&
            accessControl.companies.all { c -> allowed.any { it.equals(c, ignoreCase = true) } }
        ) {
            return records
        }
        return records.filter { rec ->
            canUserAccessRecord(rec, role, accessControl, allowedCompaniesOverride = allowed)
        }
    }

    fun filterRecordsBySessionCompanies(
        records: List<CrmRecord>,
        session: com.example.callcrm.model.AuthSessionState,
        accessControl: CrmAccessControlConfig
    ): List<CrmRecord> = filterRecordsByRoleCompanies(
        records = records,
        role = session.effectiveRole,
        accessControl = accessControl,
        allowedCompaniesOverride = accessControl.companiesForSession(session)
    )

    private fun recordOrderKey(record: CrmRecord): Pair<String, Long> {
        val datePart = FormatUtils.normalizeIsoDate(record.callDate)
            .ifBlank { FormatUtils.normalizeIsoDate(record.apptDate) }
        val idMillis = record.id.split("_").getOrNull(1)?.toLongOrNull() ?: 0L
        return datePart to idMillis
    }

    private fun isBefore(candidate: CrmRecord, target: CrmRecord): Boolean {
        val (d1, m1) = recordOrderKey(candidate)
        val (d2, m2) = recordOrderKey(target)
        return when {
            d1.isNotBlank() && d2.isNotBlank() && d1 != d2 -> d1 < d2
            m1 > 0L && m2 > 0L && m1 != m2 -> m1 < m2
            else -> candidate.time < target.time
        }
    }

    private fun effectiveRecordDate(record: CrmRecord): String {
        return FormatUtils.normalizeIsoDate(record.callDate)
            .ifBlank { FormatUtils.normalizeIsoDate(record.apptDate) }
            .ifBlank { CrmRepository.recordCallDateIso(record) }
    }

    private fun inDateRange(dateStr: String, startDate: String, endDate: String): Boolean {
        val clean = FormatUtils.normalizeIsoDate(dateStr)
        return clean.length == 10 && clean >= startDate && clean <= endDate
    }

    fun calculate(
        records: List<CrmRecord>,
        selectedDate: String,
        period: SummaryPeriod = SummaryPeriod.TODAY,
        selectedCompanyCodes: Set<String> = emptySet(),
        customStartDate: String = selectedDate,
        customEndDate: String = selectedDate,
        configuredCompanies: List<String> = CrmAccessControlConfig.DEFAULT_COMPANIES_CONFIG,
        hideZeros: Boolean = true
    ): DailySummaryData {
        val target = FormatUtils.normalizeIsoDate(selectedDate).ifBlank { FormatUtils.todayDate() }
        val (startDate, endDate) = resolveDateRange(
            selectedDate = target,
            period = period,
            customStartDate = customStartDate,
            customEndDate = customEndDate
        )

        val allDistinct = records.distinctBy {
            it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" }
        }

        val companyFiltered = if (selectedCompanyCodes.isEmpty()) {
            allDistinct
        } else {
            allDistinct.filter { rec ->
                selectedCompanyCodes.any { codeOrName ->
                    FormatUtils.matchesCompanyEntry(
                        company = rec.company,
                        branch = rec.branch,
                        showroom = rec.showroom,
                        companyFilter = codeOrName
                    )
                }
            }
        }

        val recordsForPeriod = companyFiltered.filter { rec ->
            inDateRange(rec.callDate, startDate, endDate) ||
                inDateRange(rec.apptDate, startDate, endDate) ||
                inDateRange(rec.customValues["outcomeDate"].orEmpty(), startDate, endDate)
        }

        val callsForPeriod = companyFiltered.filter {
            !it.isWalkIn && inDateRange(effectiveRecordDate(it), startDate, endDate)
        }

        // Positive categories
        var priceAskingCount = 0
        var coinBuyCount = 0
        var coinSellCount = 0
        var appointmentWillComeCount = 0
        var locationAskingCount = 0
        var otherPositiveCount = 0

        // Exact 4 Negative / Other categories
        var longDistanceCount = 0
        var moneyExCount = 0
        var pawnCount = 0
        var otherNegativeCount = 0

        // Exact 5 Jewellery & Item Enquiries categories (NOT counted in negativeCalls)
        var jewelleryAvailabilityCount = 0
        var gemCount = 0
        var watchCount = 0
        var silverCount = 0
        var diamondCount = 0

        for (call in callsForPeriod) {
            when (classifyCallCategory(call)) {
                CallSummaryCategory.PRICE_ASKING -> priceAskingCount++
                CallSummaryCategory.COIN_BUY -> coinBuyCount++
                CallSummaryCategory.COIN_SELL -> coinSellCount++
                CallSummaryCategory.APPOINTMENT_WILL_COME -> appointmentWillComeCount++
                CallSummaryCategory.LOCATION_ASKING -> locationAskingCount++
                CallSummaryCategory.OTHER_POSITIVE -> otherPositiveCount++
                CallSummaryCategory.LONG_DISTANCE -> longDistanceCount++
                CallSummaryCategory.MONEY_EXCHANGE -> moneyExCount++
                CallSummaryCategory.PAWN -> pawnCount++
                CallSummaryCategory.OTHER -> otherNegativeCount++
                CallSummaryCategory.JEWELLERY_AVAILABILITY_CHECK -> jewelleryAvailabilityCount++
                CallSummaryCategory.GEM -> gemCount++
                CallSummaryCategory.WATCH -> watchCount++
                CallSummaryCategory.SILVER -> silverCount++
                CallSummaryCategory.DIAMOND -> diamondCount++
            }
        }

        val positiveCalls = priceAskingCount +
            coinBuyCount +
            coinSellCount +
            appointmentWillComeCount +
            locationAskingCount +
            otherPositiveCount

        val negativeCalls = longDistanceCount +
            moneyExCount +
            pawnCount +
            otherNegativeCount

        val enquiriesTotal = jewelleryAvailabilityCount +
            gemCount +
            watchCount +
            silverCount +
            diamondCount

        // Closed business in period
        val closedForPeriod = companyFiltered.filter { rec ->
            val effectiveCloseDate = rec.customValues["outcomeDate"].orEmpty()
                .ifBlank { rec.apptDate.ifBlank { effectiveRecordDate(rec) } }
            rec.isClosedBusiness() && inDateRange(effectiveCloseDate, startDate, endDate)
        }

        // Unique Closed Customers Breakdown (zero duplicate counting per unique customer)
        val closedCustomersGrouped = closedForPeriod.groupBy { CrmRepository.customerDedupKey(it) }
        var closedRegularCustomerCount = 0
        var closedRegularCallerCount = 0
        var closedNewCustomerCount = 0

        for ((custKey, custClosedList) in closedCustomersGrouped) {
            val firstClosedInPeriod = custClosedList.minWithOrNull { a, b ->
                when {
                    isBefore(a, b) -> -1
                    isBefore(b, a) -> 1
                    else -> 0
                }
            } ?: continue
            val allMatchingForCustomer = allDistinct.filter { other ->
                CrmRepository.customerDedupKey(other) == custKey
            }
            val totalClosedAllTimeForCustomer = allMatchingForCustomer.count { it.isClosedBusiness() }
            val hasPriorRecords = allMatchingForCustomer.any { other ->
                other.id != firstClosedInPeriod.id &&
                    !other.isClosedBusiness() &&
                    isBefore(other, firstClosedInPeriod)
            }
            when {
                totalClosedAllTimeForCustomer >= 2 || custClosedList.any { it.manualRegular } ->
                    closedRegularCustomerCount++
                hasPriorRecords ->
                    closedRegularCallerCount++
                else ->
                    closedNewCustomerCount++
            }
        }
        val closedUniqueCustomersCount = closedCustomersGrouped.size

        val visitedOnlyCount = companyFiltered.count { rec ->
            val isVisited = rec.status.equals("Visited Only", ignoreCase = true) ||
                rec.status.equals("Without Call Visit", ignoreCase = true)
            val effectiveVisitDate = rec.customValues["outcomeDate"].orEmpty()
                .ifBlank { rec.apptDate.ifBlank { effectiveRecordDate(rec) } }
            isVisited && inDateRange(effectiveVisitDate, startDate, endDate)
        }

        val dealTotalLkr = closedForPeriod.sumOf { it.dealValue }
        val totalWeightGrams = closedForPeriod.sumOf { it.weightGrams }

        val appointmentsCount = companyFiltered.count {
            !it.isCancelledStatus() &&
                (it.status.equals("Appointment", true) || it.status.equals("Will Come", true) ||
                    it.status.equals("Rescheduled", true) ||
                    it.callType.equals("Appointment", true) || it.callType.equals("Will Come", true)) &&
                inDateRange(it.apptDate.ifBlank { it.callDate }, startDate, endDate)
        }
        val cancelledCount = recordsForPeriod.count {
            it.isCancelledStatus() ||
                it.status.equals("Not Visited / Not Answer", true)
        }

        val companyBreakdowns = computeCompanyBreakdowns(
            records = companyFiltered,
            startDate = startDate,
            endDate = endDate,
            configuredCompanies = if (selectedCompanyCodes.isNotEmpty()) {
                configuredCompanies.filter { name ->
                    selectedCompanyCodes.any { sel ->
                        name.equals(sel, ignoreCase = true) ||
                            FormatUtils.extractCompanyCode(name).equals(sel, ignoreCase = true)
                    }
                }.ifEmpty { selectedCompanyCodes.toList() }
            } else {
                configuredCompanies
            },
            hideZeros = hideZeros
        )

        val byCompany = recordsForPeriod
            .groupBy { it.company.ifBlank { "Other" } }
            .mapValues { it.value.size }
            .entries
            .sortedByDescending { it.value }

        val byBranch = recordsForPeriod
            .filter { it.branch.isNotBlank() }
            .groupBy { FormatUtils.normalizeShowroom(it.branch).ifBlank { it.branch } }
            .mapValues { it.value.size }
            .entries
            .sortedByDescending { it.value }

        return DailySummaryData(
            date = target,
            startDate = startDate,
            endDate = endDate,
            period = period,
            selectedCompanies = selectedCompanyCodes.toList(),
            totalCalls = positiveCalls + negativeCalls + enquiriesTotal,
            positiveCalls = positiveCalls,
            negativeCalls = negativeCalls,
            priceAskingCount = priceAskingCount,
            coinBuyCount = coinBuyCount,
            coinSellCount = coinSellCount,
            appointmentWillComeCount = appointmentWillComeCount,
            locationAskingCount = locationAskingCount,
            otherPositiveCount = otherPositiveCount,
            longDistanceCount = longDistanceCount,
            moneyExCount = moneyExCount,
            pawnCount = pawnCount,
            otherNegativeCount = otherNegativeCount,
            jewelleryAvailabilityCount = jewelleryAvailabilityCount,
            gemCount = gemCount,
            watchCount = watchCount,
            silverCount = silverCount,
            diamondCount = diamondCount,
            enquiriesTotal = enquiriesTotal,
            closedBusinessCount = closedForPeriod.size,
            closedUniqueCustomersCount = closedUniqueCustomersCount,
            closedRegularCustomerCount = closedRegularCustomerCount,
            closedRegularCallerCount = closedRegularCallerCount,
            closedNewCustomerCount = closedNewCustomerCount,
            visitedOnlyCount = visitedOnlyCount,
            dealTotalLkr = dealTotalLkr,
            totalWeightGrams = totalWeightGrams,
            appointmentsCount = appointmentsCount,
            cancelledCount = cancelledCount,
            companyBreakdowns = companyBreakdowns,
            byCompany = byCompany,
            byBranch = byBranch,
            dayRecords = recordsForPeriod.sortedWith(compareBy({ it.callDate }, { it.time }))
        )
    }

    fun computeCompanyBreakdowns(
        records: List<CrmRecord>,
        startDate: String,
        endDate: String,
        configuredCompanies: List<String>,
        hideZeros: Boolean = true
    ): List<CompanySummaryBreakdown> {
        val distinct = records.distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
        return configuredCompanies.mapNotNull { companyDisplay ->
            val compRecords = distinct.filter { rec ->
                FormatUtils.matchesCompanyEntry(
                    company = rec.company,
                    branch = rec.branch,
                    showroom = rec.showroom,
                    companyFilter = companyDisplay
                )
            }
            val calls = compRecords.filter { !it.isWalkIn && inDateRange(effectiveRecordDate(it), startDate, endDate) }
            var positive = 0
            var negative = 0
            var enquiries = 0
            for (c in calls) {
                val cat = classifyCallCategory(c)
                when {
                    cat.isPositive() -> positive++
                    cat.isNegative() -> negative++
                    cat.isEnquiry() -> enquiries++
                }
            }
            val appointments = compRecords.count { rec ->
                !rec.isCancelledStatus() &&
                    (rec.status.equals("Appointment", true) || rec.status.equals("Will Come", true) ||
                        rec.status.equals("Rescheduled", true) ||
                        rec.callType.equals("Appointment", true) || rec.callType.equals("Will Come", true)) &&
                    inDateRange(rec.apptDate.ifBlank { effectiveRecordDate(rec) }, startDate, endDate)
            }
            val visits = compRecords.count { rec ->
                val isVisit = rec.status.equals("Visited Only", true) ||
                    rec.status.equals("Without Call Visit", true) ||
                    rec.isWalkIn ||
                    rec.isClosedBusiness()
                val eff = rec.customValues["outcomeDate"].orEmpty()
                    .ifBlank { rec.apptDate.ifBlank { effectiveRecordDate(rec) } }
                isVisit && inDateRange(eff, startDate, endDate)
            }
            val closed = compRecords.filter { rec ->
                val eff = rec.customValues["outcomeDate"].orEmpty()
                    .ifBlank { rec.apptDate.ifBlank { effectiveRecordDate(rec) } }
                rec.isClosedBusiness() && inDateRange(eff, startDate, endDate)
            }
            CompanySummaryBreakdown(
                companyName = companyDisplay,
                companyCode = FormatUtils.extractCompanyCode(companyDisplay),
                totalCalls = calls.size,
                positiveCalls = positive,
                negativeCalls = negative,
                enquiriesCalls = enquiries,
                appointments = appointments,
                visits = visits,
                closedBusiness = closed.size,
                dealVolumeLkr = closed.sumOf { it.dealValue }
            ).takeIf { !hideZeros || it.hasActivity }
        }
    }

    fun calculateOverallSnapshot(
        records: List<CrmRecord>,
        summaryForFiltered: DailySummaryData? = null,
        allTime: Boolean = true
    ): OverallSnapshotData {
        val distinctValid = records
            .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
            .filter {
                it.id.isNotBlank() || it.phone.isNotBlank() || it.customerName.isNotBlank()
            }

        if (allTime || summaryForFiltered == null) {
            val allClosed = distinctValid.filter { it.isClosedBusiness() }
            val grouped = allClosed.groupBy { CrmRepository.customerDedupKey(it) }
            val regularCount = grouped.count { (_, deals) ->
                deals.size >= 2 || deals.any { it.manualRegular }
            }
            return OverallSnapshotData(
                isAllTime = true,
                totalRecords = distinctValid.size,
                closedUniqueCustomers = grouped.size,
                closedDealsCount = allClosed.size,
                dealVolumeLkr = allClosed.sumOf { it.dealValue },
                regularCustomersCount = regularCount
            )
        }

        val periodRecords = summaryForFiltered.dayRecords
        return OverallSnapshotData(
            isAllTime = false,
            totalRecords = periodRecords.size,
            closedUniqueCustomers = summaryForFiltered.closedUniqueCustomersCount,
            closedDealsCount = summaryForFiltered.closedBusinessCount,
            dealVolumeLkr = summaryForFiltered.dealTotalLkr,
            regularCustomersCount = summaryForFiltered.closedRegularCustomerCount
        )
    }

    fun defaultHeaderText(
        period: SummaryPeriod,
        startDate: String,
        endDate: String,
        selectedCompanies: List<String>
    ): String {
        val companyPrefix = if (selectedCompanies.isEmpty()) {
            "Ran Lanka Gem & Jewellery"
        } else {
            selectedCompanies.joinToString(" / ")
        }
        val dateLabel = when (period) {
            SummaryPeriod.TODAY, SummaryPeriod.YESTERDAY -> "(${FormatUtils.formatDdMmYyyy(startDate)})"
            SummaryPeriod.THIS_WEEK -> "Weekly (${FormatUtils.formatDdMmYyyy(startDate)} - ${FormatUtils.formatDdMmYyyy(endDate)})"
            SummaryPeriod.THIS_MONTH -> "Monthly (${FormatUtils.formatMonthLabel(startDate)})"
            SummaryPeriod.CUSTOM_RANGE -> if (startDate == endDate) {
                "(${FormatUtils.formatDdMmYyyy(startDate)})"
            } else {
                "Range (${FormatUtils.formatDdMmYyyy(startDate)} - ${FormatUtils.formatDdMmYyyy(endDate)})"
            }
        }
        return "$companyPrefix Summary - $dateLabel"
    }

    fun buildWhatsAppReport(
        summary: DailySummaryData,
        overallSnapshot: OverallSnapshotData? = null,
        customHeader: String = "",
        hideZeros: Boolean = true
    ): String {
        val headerLine = customHeader.trim().ifBlank {
            defaultHeaderText(
                period = summary.period,
                startDate = summary.startDate,
                endDate = summary.endDate,
                selectedCompanies = summary.selectedCompanies
            )
        }
        val positiveEntries = listOf(
            "Price Asking" to summary.priceAskingCount,
            "Appointment / Will Come" to summary.appointmentWillComeCount,
            "Coin Buy" to summary.coinBuyCount,
            "Coin Sell" to summary.coinSellCount,
            "Location Asking" to summary.locationAskingCount,
            "Other Positive" to summary.otherPositiveCount
        ).let { if (hideZeros) it.filter { item -> item.second > 0 } else it }

        val negativeEntries = listOf(
            "Long Distance" to summary.longDistanceCount,
            "Money Exchange" to summary.moneyExCount,
            "Pawn" to summary.pawnCount,
            "Other" to summary.otherNegativeCount
        ).let { if (hideZeros) it.filter { item -> item.second > 0 } else it }

        val enquiryEntries = listOf(
            "Jewellery Availability Check" to summary.jewelleryAvailabilityCount,
            "Gem" to summary.gemCount,
            "Watch" to summary.watchCount,
            "Silver" to summary.silverCount,
            "Diamond" to summary.diamondCount
        ).let { if (hideZeros) it.filter { item -> item.second > 0 } else it }

        val closedEntries = listOf(
            "Regular Customer" to summary.closedRegularCustomerCount,
            "Regular Caller" to summary.closedRegularCallerCount,
            "New Customer" to summary.closedNewCustomerCount
        ).let { if (hideZeros) it.filter { item -> item.second > 0 } else it }

        val divider = "━━━━━━━━━━━━━━━━━━━━"

        return buildString {
            appendLine(headerLine)
            if (summary.selectedCompanies.isNotEmpty()) {
                appendLine("Companies: ${summary.selectedCompanies.joinToString(", ")}")
            }
            if (!hideZeros) {
                appendLine("Filter: Showing all items (including 0)")
            }
            appendLine(divider)

            if (positiveEntries.isNotEmpty()) {
                appendLine()
                appendLine("🟢 *Positive calls - ${summary.positiveCalls}*")
                positiveEntries.forEach { (label, count) ->
                    appendLine("  • $label - $count")
                }
            }

            if (negativeEntries.isNotEmpty() || enquiryEntries.isNotEmpty()) {
                appendLine()
                appendLine("🔴 *Negative / Other calls - ${summary.negativeCalls}*")
                negativeEntries.forEach { (label, count) ->
                    appendLine("  • $label - $count")
                }
                if (enquiryEntries.isNotEmpty()) {
                    appendLine()
                    appendLine("  💎 *JEWELLERY & ITEM ENQUIRIES - ${summary.enquiriesTotal}*")
                    enquiryEntries.forEach { (label, count) ->
                        appendLine("    ◦ $label - $count")
                    }
                }
            }

            appendLine()
            appendLine(divider)
            appendLine("📞 *Total calls* - ${summary.totalCalls}")

            if (!hideZeros || summary.closedUniqueCustomersCount > 0 || summary.closedBusinessCount > 0) {
                appendLine("🏆 *Closed* - ${summary.closedUniqueCustomersCount} customers (${summary.closedBusinessCount} deals)")
                if (closedEntries.isNotEmpty()) {
                    appendLine("   ${closedEntries.joinToString("  |  ") { "${it.first}: ${it.second}" }}")
                }
                if (!hideZeros || summary.dealTotalLkr > 0.0) {
                    appendLine("💰 *Deal Volume* - ${FormatUtils.formatLkr(summary.dealTotalLkr)}")
                }
                if (!hideZeros || summary.totalWeightGrams > 0.0) {
                    appendLine("⚖️ *Gold Weight* - ${FormatUtils.formatWeight(summary.totalWeightGrams)}")
                }
            }

            if (!hideZeros || summary.visitedOnlyCount > 0) {
                appendLine("🏪 *Visited only* - ${summary.visitedOnlyCount}")
            }

            if (summary.companyBreakdowns.isNotEmpty()) {
                appendLine()
                appendLine("🏢 *Breakdown by Company*")
                summary.companyBreakdowns.forEach { comp ->
                    val parts = buildList {
                        if (!hideZeros || comp.totalCalls > 0) add("Calls: ${comp.totalCalls}")
                        if (!hideZeros || comp.positiveCalls > 0) add("Pos: ${comp.positiveCalls}")
                        if (!hideZeros || comp.negativeCalls > 0) add("Neg: ${comp.negativeCalls}")
                        if (!hideZeros || comp.enquiriesCalls > 0) add("Enq: ${comp.enquiriesCalls}")
                        if (!hideZeros || comp.appointments > 0) add("Appt: ${comp.appointments}")
                        if (!hideZeros || comp.visits > 0) add("Visits: ${comp.visits}")
                        if (!hideZeros || comp.closedBusiness > 0) add("Closed: ${comp.closedBusiness}")
                        if (!hideZeros || comp.dealVolumeLkr > 0.0) add(FormatUtils.formatLkr(comp.dealVolumeLkr))
                    }
                    appendLine("  • *${comp.companyCode}*: ${parts.joinToString(" | ")}")
                }
            }

            if (overallSnapshot != null) {
                appendLine()
                appendLine(divider)
                appendLine("📊 *Snapshot (${if (overallSnapshot.isAllTime) "All-Time" else "Period"})*")
                appendLine("  • Records: ${overallSnapshot.totalRecords}  |  Closed: ${overallSnapshot.closedUniqueCustomers}")
                appendLine("  • Volume: ${FormatUtils.formatLkr(overallSnapshot.dealVolumeLkr)}  |  Regular (2+): ${overallSnapshot.regularCustomersCount}")
            }
        }.trimEnd()
    }
}

object SummaryPdfExporter {

    data class ExportResult(
        val fileName: String,
        val shareUri: Uri?,
        val savedToDownloads: Boolean
    )

    fun exportDailySummaryPdf(
        context: Context,
        summary: DailySummaryData,
        overallSnapshot: OverallSnapshotData? = null,
        roleLabel: String = "",
        customHeader: String = "",
        hideZeros: Boolean = true
    ): Result<ExportResult> {
        return runCatching {
            val tag = when (summary.period) {
                SummaryPeriod.TODAY, SummaryPeriod.YESTERDAY -> summary.startDate
                SummaryPeriod.THIS_WEEK -> "${summary.startDate}_to_${summary.endDate}"
                SummaryPeriod.THIS_MONTH -> summary.startDate.take(7)
                SummaryPeriod.CUSTOM_RANGE -> if (summary.startDate == summary.endDate) {
                    summary.startDate
                } else {
                    "${summary.startDate}_to_${summary.endDate}"
                }
            }
            val fileName = "RanLanka_${summary.period.name.lowercase()}_Summary_$tag.pdf"
            val logoBitmap = runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.ranlanka_logo)
            }.getOrNull()
            val watermarkBitmap = runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.ranlanka_watermark)
            }.getOrNull()
            val certifiedStampBitmap = runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.ranlanka_certified_stamp)
            }.getOrNull()

            val effectiveSnapshot = overallSnapshot ?: SummaryReportCalculator.calculateOverallSnapshot(
                records = summary.dayRecords,
                summaryForFiltered = summary,
                allTime = false
            )

            val document = buildPdfDocument(
                summary = summary,
                overallSnapshot = effectiveSnapshot,
                roleLabel = roleLabel,
                customHeader = customHeader,
                logoBitmap = logoBitmap,
                watermarkBitmap = watermarkBitmap,
                certifiedStampBitmap = certifiedStampBitmap,
                hideZeros = hideZeros
            )
            try {
                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val cacheFile = File(exportDir, fileName)
                FileOutputStream(cacheFile).use { out ->
                    document.writeTo(out)
                }
                val shareUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    cacheFile
                )

                var savedDownload = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching {
                        val values = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                            put(MediaStore.Downloads.IS_PENDING, 1)
                        }
                        val resolver = context.contentResolver
                        val downloadUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        if (downloadUri != null) {
                            resolver.openOutputStream(downloadUri)?.use { out ->
                                document.writeTo(out)
                            }
                            values.clear()
                            values.put(MediaStore.Downloads.IS_PENDING, 0)
                            resolver.update(downloadUri, values, null, null)
                            savedDownload = true
                        }
                    }
                } else {
                    runCatching {
                        @Suppress("DEPRECATION")
                        val dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                        if (dlDir != null) {
                            dlDir.mkdirs()
                            val outFile = File(dlDir, fileName)
                            FileOutputStream(outFile).use { out ->
                                document.writeTo(out)
                            }
                            savedDownload = true
                        }
                    }
                }

                ExportResult(
                    fileName = fileName,
                    shareUri = shareUri,
                    savedToDownloads = savedDownload
                )
            } finally {
                runCatching { document.close() }
                runCatching { logoBitmap?.recycle() }
                runCatching { watermarkBitmap?.recycle() }
                runCatching { certifiedStampBitmap?.recycle() }
            }
        }
    }

    fun launchSharePdf(context: Context, shareUri: Uri, fileName: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, fileName.removeSuffix(".pdf"))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share Summary Report PDF").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }

    private fun buildPdfDocument(
        summary: DailySummaryData,
        overallSnapshot: OverallSnapshotData,
        roleLabel: String,
        customHeader: String,
        logoBitmap: Bitmap?,
        watermarkBitmap: Bitmap?,
        certifiedStampBitmap: Bitmap? = null,
        hideZeros: Boolean = true
    ): PdfDocument {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 30f

        // Light Luxury Ran Lanka palette (clean, printable, boss-preferred bright styling)
        val pageBg = Color.parseColor("#FCFBF7")
        val maroon = Color.parseColor("#6D0A3A")
        val cardWhite = Color.parseColor("#FFFFFF")
        val headerTint = Color.parseColor("#F5EEF1")
        val zebraTint = Color.parseColor("#F9F7F2")
        val gold = Color.parseColor("#B8891E")
        val goldSoft = Color.parseColor("#E6D39A")
        val emerald = Color.parseColor("#0B7A55")
        val roseRed = Color.parseColor("#B42318")
        val skyBlue = Color.parseColor("#1D4ED8")
        val textDark = Color.parseColor("#1F1A1D")
        val textMuted = Color.parseColor("#665A60")
        val rowDivider = Color.parseColor("#E8E1DC")

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.75f
            color = rowDivider
        }
        val cardStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
            color = goldSoft
        }
        val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            alpha = 14
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F7DF9C")
            textSize = 9.3f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = maroon
            textSize = 11.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subSectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gold
            textSize = 9.6f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textDark
            textSize = 8.8f
        }
        val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = maroon
            textSize = 9.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val kpiValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textDark
            textSize = 13.0f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val kpiLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 8.1f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 7.6f
        }

        fun paintLightBackdrop(c: Canvas) {
            fillPaint.color = pageBg
            c.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), fillPaint)
            val wm = watermarkBitmap ?: logoBitmap
            if (wm != null && wm.width > 0 && wm.height > 0) {
                val wmWidth = if (watermarkBitmap != null) 340f else 220f
                val wmHeight = wmWidth * (wm.height.toFloat() / wm.width.toFloat())
                val left = (pageWidth - wmWidth) / 2f
                val top = (pageHeight - wmHeight) / 2f + 18f
                c.drawBitmap(
                    wm,
                    Rect(0, 0, wm.width, wm.height),
                    RectF(left, top, left + wmWidth, top + wmHeight),
                    watermarkPaint
                )
            }
        }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        paintLightBackdrop(canvas)

        fun drawFooter(c: Canvas, num: Int) {
            c.drawLine(margin, pageHeight - 26f, pageWidth - margin, pageHeight - 26f, strokePaint)
            c.drawText("Ran Lanka Gem & Jewellery (Pvt) Ltd. • Confidential Executive Report", margin, pageHeight - 14f, footerPaint)
            c.drawText("Page $num", pageWidth - margin - 34f, pageHeight - 14f, footerPaint)
        }

        val headerTitle = customHeader.trim().ifBlank {
            "Ran Lanka Gem & Jewellery (Pvt) Ltd."
        }.take(52)
        val rangeLabel = if (summary.startDate == summary.endDate) {
            "Report Date: ${summary.startDate}"
        } else {
            "Report Period: ${summary.startDate} to ${summary.endDate}"
        }
        val compLabel = if (summary.selectedCompanies.isEmpty()) {
            "All Assigned Companies"
        } else {
            summary.selectedCompanies.joinToString(", ")
        }

        // Clean Executive Header
        fillPaint.color = maroon
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 86f, fillPaint)
        fillPaint.color = Color.parseColor("#D4AF37")
        canvas.drawRect(0f, 82f, pageWidth.toFloat(), 86f, fillPaint)

        val textLeft = if (logoBitmap != null) {
            val dst = RectF(margin, 14f, margin + 54f, 68f)
            canvas.drawBitmap(logoBitmap, Rect(0, 0, logoBitmap.width, logoBitmap.height), dst, null)
            margin + 66f
        } else {
            margin
        }

        canvas.drawText(headerTitle, textLeft, 33f, titlePaint)
        canvas.drawText("$rangeLabel  |  $compLabel", textLeft, 50f, subHeaderPaint)
        val metaLine = buildString {
            append("Generated (Asia/Colombo): ${FormatUtils.todayDate()} ${FormatUtils.currentTimeHm()}")
            if (roleLabel.isNotBlank()) append("  |  Role: $roleLabel")
            if (!hideZeros) append("  |  Includes 0-count items")
        }
        canvas.drawText(
            metaLine,
            textLeft,
            66f,
            Paint(subHeaderPaint).apply { color = Color.parseColor("#F5EBF0"); textSize = 8.2f }
        )

        var y = 104f

        fun ensureSpace(needed: Float) {
            if (y + needed > pageHeight - 40f) {
                drawFooter(canvas, pageNum)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                paintLightBackdrop(canvas)
                y = margin + 4f
            }
        }

        fun drawSectionHeading(title: String, badge: String? = null, badgeColor: Int = maroon) {
            ensureSpace(26f)
            fillPaint.color = badgeColor
            canvas.drawRoundRect(RectF(margin, y - 10f, margin + 4f, y + 3f), 2f, 2f, fillPaint)
            canvas.drawText(title, margin + 10f, y, sectionPaint)
            if (!badge.isNullOrBlank()) {
                val bw = (badge.length * 5.6f + 16f).coerceAtLeast(56f)
                val bRect = RectF(pageWidth - margin - bw, y - 12f, pageWidth - margin, y + 4f)
                fillPaint.color = headerTint
                canvas.drawRoundRect(bRect, 8f, 8f, fillPaint)
                canvas.drawRoundRect(bRect, 8f, 8f, cardStrokePaint)
                canvas.drawText(
                    badge,
                    bRect.left + 8f,
                    y - 1f,
                    Paint(kpiLabelPaint).apply { color = badgeColor; textSize = 8.0f }
                )
            }
            y += 10f
        }

        fun drawStatBoxRow(items: List<Triple<String, String, Int>>, maxCols: Int = 4) {
            if (items.isEmpty()) return
            val gap = 8f
            val totalWidth = pageWidth - margin * 2
            items.chunked(maxCols).forEach { row ->
                val colsInRow = row.size.coerceAtLeast(1)
                val colW = (totalWidth - gap * (colsInRow - 1)) / colsInRow
                ensureSpace(46f)
                row.forEachIndexed { idx, (label, value, tintColor) ->
                    val left = margin + idx * (colW + gap)
                    val rect = RectF(left, y, left + colW, y + 40f)
                    fillPaint.color = cardWhite
                    canvas.drawRoundRect(rect, 8f, 8f, fillPaint)
                    canvas.drawRoundRect(rect, 8f, 8f, cardStrokePaint)
                    // Soft colored left accent strip
                    fillPaint.color = tintColor
                    canvas.drawRoundRect(RectF(left, y + 6f, left + 3.2f, y + 34f), 1.6f, 1.6f, fillPaint)

                    canvas.drawText(label.take(26), left + 10f, y + 14.5f, kpiLabelPaint)
                    kpiValuePaint.color = tintColor
                    kpiValuePaint.textSize = 12.2f
                    canvas.drawText(value.take(22), left + 10f, y + 32f, kpiValuePaint)
                }
                y += 46f
            }
        }

        // Top executive highlight strip
        drawStatBoxRow(
            listOf(
                Triple("TOTAL CALLS", "${summary.totalCalls}", maroon),
                Triple("CLOSED DEALS", "${summary.closedBusinessCount}", emerald),
                Triple("DEAL VOLUME", FormatUtils.formatLkr(summary.dealTotalLkr), gold),
                Triple("GOLD WEIGHT", FormatUtils.formatWeight(summary.totalWeightGrams), skyBlue)
            ),
            maxCols = 4
        )
        y += 8f

        // 1. Positive Calls Breakdown
        val positiveBoxes = listOf(
            Triple("Price Asking", "${summary.priceAskingCount}", emerald),
            Triple("Appt / Will Come", "${summary.appointmentWillComeCount}", emerald),
            Triple("Coin Buy", "${summary.coinBuyCount}", emerald),
            Triple("Coin Sell", "${summary.coinSellCount}", emerald),
            Triple("Location Asking", "${summary.locationAskingCount}", emerald),
            Triple("Other Positive", "${summary.otherPositiveCount}", emerald)
        ).let { list ->
            if (hideZeros) list.filter { it.second.toIntOrNull()?.let { n -> n > 0 } == true } else list
        }

        if (positiveBoxes.isNotEmpty()) {
            drawSectionHeading("1. Positive Calls Breakdown", "Total: ${summary.positiveCalls}", emerald)
            drawStatBoxRow(positiveBoxes, maxCols = 3)
            y += 6f
        }

        // 2. Negative / Other Calls Breakdown + Jewellery & Item Enquiries
        val negativeBoxes = listOf(
            Triple("Long Distance", "${summary.longDistanceCount}", roseRed),
            Triple("Money Exchange", "${summary.moneyExCount}", roseRed),
            Triple("Pawn", "${summary.pawnCount}", roseRed),
            Triple("Other", "${summary.otherNegativeCount}", roseRed)
        ).let { list ->
            if (hideZeros) list.filter { it.second.toIntOrNull()?.let { n -> n > 0 } == true } else list
        }

        val enquiryBoxes = listOf(
            Triple("Availability Check", "${summary.jewelleryAvailabilityCount}", gold),
            Triple("Gem", "${summary.gemCount}", gold),
            Triple("Watch", "${summary.watchCount}", gold),
            Triple("Silver", "${summary.silverCount}", gold),
            Triple("Diamond", "${summary.diamondCount}", gold)
        ).let { list ->
            if (hideZeros) list.filter { it.second.toIntOrNull()?.let { n -> n > 0 } == true } else list
        }

        if (negativeBoxes.isNotEmpty() || enquiryBoxes.isNotEmpty()) {
            drawSectionHeading("2. Other Calls & Enquiries", "Negative: ${summary.negativeCalls}", roseRed)
            if (negativeBoxes.isNotEmpty()) {
                drawStatBoxRow(negativeBoxes, maxCols = 4)
            }
            if (enquiryBoxes.isNotEmpty()) {
                ensureSpace(64f)
                y += 2f
                canvas.drawText("JEWELLERY & ITEM ENQUIRIES (${summary.enquiriesTotal})", margin + 4f, y, subSectionPaint)
                y += 8f
                drawStatBoxRow(enquiryBoxes, maxCols = 3)
            }
            y += 6f
        }

        // 3. Closed Customers Breakdown
        val closedBoxes = listOf(
            Triple("Total Closed Cust.", "${summary.closedUniqueCustomersCount}", emerald),
            Triple("Regular Customers", "${summary.closedRegularCustomerCount}", gold),
            Triple("Regular Callers", "${summary.closedRegularCallerCount}", skyBlue),
            Triple("New Customers", "${summary.closedNewCustomerCount}", emerald)
        ).let { list ->
            if (hideZeros) list.filter { it.second.toIntOrNull()?.let { n -> n > 0 } == true } else list
        }

        if (closedBoxes.isNotEmpty()) {
            drawSectionHeading("3. Closed Customers Breakdown", "Unique: ${summary.closedUniqueCustomersCount}", gold)
            drawStatBoxRow(closedBoxes, maxCols = 4)
            y += 6f
        }

        // 4. Breakdown by Company
        if (summary.companyBreakdowns.isNotEmpty()) {
            drawSectionHeading("4. Breakdown by Company", "${summary.companyBreakdowns.size} listed", maroon)
            for (comp in summary.companyBreakdowns) {
                ensureSpace(46f)
                val rect = RectF(margin, y, pageWidth - margin, y + 38f)
                fillPaint.color = cardWhite
                canvas.drawRoundRect(rect, 8f, 8f, fillPaint)
                canvas.drawRoundRect(rect, 8f, 8f, cardStrokePaint)
                fillPaint.color = maroon
                canvas.drawRoundRect(RectF(margin, y + 6f, margin + 3.5f, y + 32f), 1.8f, 1.8f, fillPaint)

                canvas.drawText(comp.companyName, margin + 12f, y + 14.5f, boldBodyPaint)
                if (!hideZeros || comp.dealVolumeLkr > 0.0) {
                    canvas.drawText(
                        FormatUtils.formatLkr(comp.dealVolumeLkr),
                        pageWidth - margin - 115f,
                        y + 14.5f,
                        Paint(boldBodyPaint).apply { color = emerald }
                    )
                }
                val metricsLine = buildList {
                    if (!hideZeros || comp.totalCalls > 0) add("Calls: ${comp.totalCalls}")
                    if (!hideZeros || comp.positiveCalls > 0) add("Pos: ${comp.positiveCalls}")
                    if (!hideZeros || comp.negativeCalls > 0) add("Neg: ${comp.negativeCalls}")
                    if (!hideZeros || comp.enquiriesCalls > 0) add("Enq: ${comp.enquiriesCalls}")
                    if (!hideZeros || comp.appointments > 0) add("Appts: ${comp.appointments}")
                    if (!hideZeros || comp.visits > 0) add("Visits: ${comp.visits}")
                    if (!hideZeros || comp.closedBusiness > 0) add("Closed: ${comp.closedBusiness}")
                }.joinToString("   |   ").ifBlank { "No activity recorded in this period" }
                canvas.drawText(metricsLine, margin + 12f, y + 29f, bodyPaint)
                y += 44f
            }
            y += 4f
        }

        // 5. Overall CRM Snapshot (Always visible)
        val snapLabel = if (overallSnapshot.isAllTime) "All-Time" else "Selected Period"
        drawSectionHeading("5. Overall CRM Snapshot", snapLabel, maroon)
        drawStatBoxRow(
            listOf(
                Triple("Total CRM Records", "${overallSnapshot.totalRecords}", textDark),
                Triple("Closed Business", "${overallSnapshot.closedUniqueCustomers}", emerald),
                Triple("Deal Volume (LKR)", FormatUtils.formatLkr(overallSnapshot.dealVolumeLkr), gold),
                Triple("Regular Cust. (2+)", "${overallSnapshot.regularCustomersCount}", maroon)
            ),
            maxCols = 4
        )
        y += 8f

        // Activity Log (clean zebra-striped light table)
        if (summary.dayRecords.isNotEmpty()) {
            drawSectionHeading("Activity Log", "${summary.dayRecords.size} records", maroon)

            fun drawTableHeader() {
                fillPaint.color = headerTint
                canvas.drawRoundRect(RectF(margin, y, pageWidth - margin, y + 20f), 4f, 4f, fillPaint)
                canvas.drawLine(margin, y + 20f, pageWidth - margin, y + 20f, cardStrokePaint)
                canvas.drawText("Date/Time", margin + 6f, y + 13.5f, boldBodyPaint)
                canvas.drawText("Customer / Phone", margin + 74f, y + 13.5f, boldBodyPaint)
                canvas.drawText("Company", margin + 235f, y + 13.5f, boldBodyPaint)
                canvas.drawText("Type / Status", margin + 335f, y + 13.5f, boldBodyPaint)
                canvas.drawText("Deal", pageWidth - margin - 68f, y + 13.5f, boldBodyPaint)
                y += 22f
            }

            drawTableHeader()

            summary.dayRecords.forEachIndexed { idx, rec ->
                if (y > pageHeight - 48f) {
                    drawFooter(canvas, pageNum)
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    paintLightBackdrop(canvas)
                    y = margin + 4f
                    drawTableHeader()
                }
                if (idx % 2 == 1) {
                    fillPaint.color = zebraTint
                    canvas.drawRect(margin, y - 1f, pageWidth - margin, y + 17f, fillPaint)
                }
                val dateTimeLabel = "${rec.callDate.drop(5)} ${rec.time}".trim().take(12)
                val custLabel = buildString {
                    append(rec.customerName.ifBlank { "Unnamed" })
                    if (rec.phone.isNotBlank()) append(" (${rec.phone})")
                }.take(28)
                val compCode = FormatUtils.extractCompanyCode(rec.company).ifBlank { rec.company.take(12) }
                val typeStatus = "${rec.callType.ifBlank { "Call" }} / ${rec.status}".take(22)
                val dealLabel = if (rec.dealValue > 0.0) FormatUtils.formatLkr(rec.dealValue) else "-"

                canvas.drawText(dateTimeLabel, margin + 6f, y + 11.5f, bodyPaint)
                canvas.drawText(custLabel, margin + 74f, y + 11.5f, bodyPaint)
                canvas.drawText(compCode.take(14), margin + 235f, y + 11.5f, bodyPaint)
                canvas.drawText(typeStatus, margin + 335f, y + 11.5f, bodyPaint)
                canvas.drawText(
                    dealLabel,
                    pageWidth - margin - 68f,
                    y + 11.5f,
                    if (rec.dealValue > 0.0) Paint(boldBodyPaint).apply { color = emerald; textSize = 8.4f } else bodyPaint
                )
                canvas.drawLine(margin, y + 16.5f, pageWidth - margin, y + 16.5f, strokePaint)
                y += 18f
            }
        }

        if (certifiedStampBitmap != null && certifiedStampBitmap.width > 0 && certifiedStampBitmap.height > 0) {
            val stampSize = 68f
            if (y > pageHeight - stampSize - 42f) {
                drawFooter(canvas, pageNum)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                paintLightBackdrop(canvas)
                y = margin + 12f
            }
            val stampLeft = pageWidth - margin - stampSize - 6f
            val stampTop = pageHeight - 36f - stampSize
            val stampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = 220 }
            canvas.save()
            canvas.rotate(-7f, stampLeft + stampSize / 2f, stampTop + stampSize / 2f)
            canvas.drawBitmap(
                certifiedStampBitmap,
                Rect(0, 0, certifiedStampBitmap.width, certifiedStampBitmap.height),
                RectF(stampLeft, stampTop, stampLeft + stampSize, stampTop + stampSize),
                stampPaint
            )
            canvas.restore()
            canvas.drawText(
                "Officially Certified • Ran Lanka Gem & Jewellery (Pvt) Ltd.",
                margin,
                pageHeight - 38f,
                footerPaint
            )
        }

        drawFooter(canvas, pageNum)
        doc.finishPage(page)
        return doc
    }
}
