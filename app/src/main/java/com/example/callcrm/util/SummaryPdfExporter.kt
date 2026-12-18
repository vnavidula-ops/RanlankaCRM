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
    APPOINTMENT_WILL_COME,
    WATCH,
    SILVER,
    COIN_BUY,
    COIN_SELL,
    BROKEN_JEWELLERY,
    JEWELLERY_AVAILABILITY_CHECK,
    OTHER_POSITIVE,
    LONG_DISTANCE,
    MONEY_EX,
    TESTING_REPORT,
    WRONG,
    GEM,
    PAWN,
    DIAMOND_ONLY,
    OTHER_NEGATIVE;

    fun isPositive(): Boolean = when (this) {
        PRICE_ASKING,
        APPOINTMENT_WILL_COME,
        WATCH,
        SILVER,
        COIN_BUY,
        COIN_SELL,
        JEWELLERY_AVAILABILITY_CHECK,
        OTHER_POSITIVE -> true
        else -> false
    }

    fun isNegative(): Boolean = !isPositive() && this != BROKEN_JEWELLERY
}

data class SpecialItemCallsData(
    val startDate: String,
    val endDate: String,
    val period: SummaryPeriod,
    val watchCalls: Int = 0,
    val silverCalls: Int = 0,
    val coinBuyCalls: Int = 0,
    val coinSellCalls: Int = 0,
    val jewelleryAvailabilityCalls: Int = 0,
    val diamondCalls: Int = 0,
    val gemCalls: Int = 0
) {
    val totalSpecialCalls: Int
        get() = watchCalls + silverCalls + coinBuyCalls + coinSellCalls +
            jewelleryAvailabilityCalls + diamondCalls + gemCalls
}

data class CompanySummaryBreakdown(
    val companyName: String,
    val companyCode: String,
    val totalCalls: Int = 0,
    val positiveCalls: Int = 0,
    val negativeCalls: Int = 0,
    val specialItemCalls: Int = 0,
    val appointments: Int = 0,
    val visits: Int = 0,
    val closedBusiness: Int = 0,
    val dealVolumeLkr: Double = 0.0
)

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
    // Positive breakdown (8 exact categories; Broken Jewellery excluded)
    val priceAskingCount: Int = 0,
    val appointmentWillComeCount: Int = 0,
    val watchCount: Int = 0,
    val silverCount: Int = 0,
    val coinBuyCount: Int = 0,
    val coinSellCount: Int = 0,
    val brokenJewelleryCount: Int = 0,
    val jewelleryAvailabilityCount: Int = 0,
    val otherPositiveCount: Int = 0,
    // Negative breakdown (7 categories + legacy fallback)
    val longDistanceCount: Int,
    val moneyExCount: Int,
    val testingReportCount: Int,
    val wrongCount: Int,
    val gemCount: Int,
    val pawnCount: Int,
    val diamondOnlyCount: Int,
    val otherNegativeCount: Int,
    // Follow-up outcomes in period
    val followUpTotalCount: Int = 0,
    val followUpVisitedOnlyCount: Int = 0,
    val followUpClosedCount: Int = 0,
    val followUpNotVisitedNoAnswerCount: Int = 0,
    val followUpRescheduledCount: Int = 0,
    val followUpPendingCount: Int = 0,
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
            return when {
                token in setOf("long distance", "long_distance", "longdistance", "outstation") ->
                    CallSummaryCategory.LONG_DISTANCE
                token in setOf("money ex", "money exchange", "moneyex", "money_ex", "currency exchange") ->
                    CallSummaryCategory.MONEY_EX
                token in setOf("testing report", "testing_report", "testing", "test report", "carat check", "assay") ->
                    CallSummaryCategory.TESTING_REPORT
                token in setOf("wrong", "wrong number", "wrong_number", "mistake") ->
                    CallSummaryCategory.WRONG
                token in setOf("gem", "gems", "gemstone") ->
                    CallSummaryCategory.GEM
                token in setOf("pawn", "pwn", "pawning") ->
                    CallSummaryCategory.PAWN
                token in setOf("diamond only", "diamond_only", "diamond") ->
                    CallSummaryCategory.DIAMOND_ONLY
                token in setOf("watch", "watches") ->
                    CallSummaryCategory.WATCH
                token in setOf("silver", "silver rate", "silver inquiry") ->
                    CallSummaryCategory.SILVER
                token in setOf("coin buy", "coin_buy", "buy coin", "coins buy") ->
                    CallSummaryCategory.COIN_BUY
                token in setOf("coin sell", "coin_sell", "sell coin", "coins sell", "coin customer") ->
                    CallSummaryCategory.COIN_SELL
                token in setOf("broken jewellery", "broken jewelry", "broken juwellary", "broken_jewellery") ->
                    CallSummaryCategory.BROKEN_JEWELLERY
                token in setOf(
                    "jewellery availability check",
                    "jewelry availability check",
                    "juweleary availability chek",
                    "jewellery_availability_check",
                    "availability check"
                ) -> CallSummaryCategory.JEWELLERY_AVAILABILITY_CHECK
                token == "appointment" || token == "will come" || token == "positive / appointment" ->
                    CallSummaryCategory.APPOINTMENT_WILL_COME
                token in setOf("positive / price asking", "positive/price asking", "price asking", "price asking only") ||
                    token.contains("price asking") ->
                    CallSummaryCategory.PRICE_ASKING
                token in setOf("positive", "location asking") ||
                    token in CrmWebSettings.POSITIVE_CALL_TYPES ->
                    CallSummaryCategory.OTHER_POSITIVE
                token in setOf(
                    "not interested",
                    "pending",
                    "cancelled",
                    "appointment cancelled",
                    "not visited / not answer",
                    "not visited",
                    "not answer",
                    "no answer - completed",
                    "no answer",
                    "other"
                ) -> CallSummaryCategory.OTHER_NEGATIVE
                else -> null
            }
        }

        return matchCategory(rawType)
            ?: matchCategory(rawStatus)
            ?: CallSummaryCategory.OTHER_NEGATIVE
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
        accessControl: CrmAccessControlConfig
    ): Boolean {
        if (role == CrmUserRole.ADMIN) return true
        val allowed = accessControl.companiesForRole(role)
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

    fun filterRecordsByRoleCompanies(
        records: List<CrmRecord>,
        role: CrmUserRole,
        accessControl: CrmAccessControlConfig
    ): List<CrmRecord> {
        if (role == CrmUserRole.ADMIN) return records
        val allowed = accessControl.companiesForRole(role)
        if (allowed.isEmpty()) return emptyList()
        if (allowed.size >= accessControl.companies.size &&
            accessControl.companies.all { c -> allowed.any { it.equals(c, ignoreCase = true) } }
        ) {
            return records
        }
        return records.filter { rec -> canUserAccessRecord(rec, role, accessControl) }
    }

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
        configuredCompanies: List<String> = CrmAccessControlConfig.DEFAULT_COMPANIES_CONFIG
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

        var priceAskingCount = 0
        var appointmentWillComeCount = 0
        var watchCount = 0
        var silverCount = 0
        var coinBuyCount = 0
        var coinSellCount = 0
        var brokenJewelleryCount = 0
        var jewelleryAvailabilityCount = 0
        var otherPositiveCount = 0

        var longDistanceCount = 0
        var moneyExCount = 0
        var testingReportCount = 0
        var wrongCount = 0
        var gemCount = 0
        var pawnCount = 0
        var diamondOnlyCount = 0
        var otherNegativeCount = 0

        for (call in callsForPeriod) {
            when (classifyCallCategory(call)) {
                CallSummaryCategory.PRICE_ASKING -> priceAskingCount++
                CallSummaryCategory.APPOINTMENT_WILL_COME -> appointmentWillComeCount++
                CallSummaryCategory.WATCH -> watchCount++
                CallSummaryCategory.SILVER -> silverCount++
                CallSummaryCategory.COIN_BUY -> coinBuyCount++
                CallSummaryCategory.COIN_SELL -> coinSellCount++
                CallSummaryCategory.BROKEN_JEWELLERY -> brokenJewelleryCount++
                CallSummaryCategory.JEWELLERY_AVAILABILITY_CHECK -> jewelleryAvailabilityCount++
                CallSummaryCategory.OTHER_POSITIVE -> otherPositiveCount++
                CallSummaryCategory.LONG_DISTANCE -> longDistanceCount++
                CallSummaryCategory.MONEY_EX -> moneyExCount++
                CallSummaryCategory.TESTING_REPORT -> testingReportCount++
                CallSummaryCategory.WRONG -> wrongCount++
                CallSummaryCategory.GEM -> gemCount++
                CallSummaryCategory.PAWN -> pawnCount++
                CallSummaryCategory.DIAMOND_ONLY -> diamondOnlyCount++
                CallSummaryCategory.OTHER_NEGATIVE -> otherNegativeCount++
            }
        }

        val positiveCalls = priceAskingCount +
            appointmentWillComeCount +
            watchCount +
            silverCount +
            coinBuyCount +
            coinSellCount +
            jewelleryAvailabilityCount +
            otherPositiveCount

        val negativeCalls = longDistanceCount +
            moneyExCount +
            testingReportCount +
            wrongCount +
            gemCount +
            pawnCount +
            diamondOnlyCount +
            otherNegativeCount

        // Follow-up cohort & outcomes in period
        val followUpCohort = companyFiltered.filter { rec ->
            val outcomeDate = rec.customValues["outcomeDate"].orEmpty()
            val hasFollowUpOrigin = rec.customValues["manualFollowUp"].equals("true", true) ||
                rec.customValues.containsKey("followUpOutcome") ||
                rec.callType.equals("Appointment", true) ||
                rec.callType.equals("Will Come", true) ||
                rec.callType.equals("Positive", true) ||
                rec.status.equals("Appointment", true) ||
                rec.status.equals("Will Come", true) ||
                rec.status.equals("Rescheduled", true) ||
                rec.status.equals("Positive", true) ||
                rec.status.equals("Follow-Up", true) ||
                rec.status.equals("Not Visited / Not Answer", true)

            if (!hasFollowUpOrigin) return@filter false
            val dateToCheck = outcomeDate.ifBlank { rec.apptDate.ifBlank { effectiveRecordDate(rec) } }
            inDateRange(dateToCheck, startDate, endDate)
        }

        var followUpVisitedOnlyCount = 0
        var followUpClosedCount = 0
        var followUpNotVisitedNoAnswerCount = 0
        var followUpRescheduledCount = 0
        var followUpPendingCount = 0

        for (rec in followUpCohort) {
            val outcomeTag = rec.customValues["followUpOutcome"].orEmpty().trim().lowercase()
            val statusLower = rec.status.trim().lowercase()
            when {
                rec.isClosedBusiness() || outcomeTag == "closed business" -> followUpClosedCount++
                statusLower == "visited only" || statusLower == "without call visit" || outcomeTag == "visited only" ->
                    followUpVisitedOnlyCount++
                statusLower == "rescheduled" ||
                    outcomeTag == "rescheduled" ||
                    rec.customValues["rescheduled"].equals("true", true) ->
                    followUpRescheduledCount++
                rec.isCancelledStatus() ||
                    statusLower == "not visited / not answer" ||
                    statusLower == "not visited" ||
                    statusLower == "not answer" ||
                    statusLower == "not interested" ||
                    statusLower == "no answer - completed" ||
                    outcomeTag == "not visited / not answer" ||
                    outcomeTag == "not interested" ->
                    followUpNotVisitedNoAnswerCount++
                else -> followUpPendingCount++
            }
        }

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
            }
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
            totalCalls = positiveCalls + negativeCalls + brokenJewelleryCount,
            positiveCalls = positiveCalls,
            negativeCalls = negativeCalls,
            priceAskingCount = priceAskingCount,
            appointmentWillComeCount = appointmentWillComeCount,
            watchCount = watchCount,
            silverCount = silverCount,
            coinBuyCount = coinBuyCount,
            coinSellCount = coinSellCount,
            brokenJewelleryCount = brokenJewelleryCount,
            jewelleryAvailabilityCount = jewelleryAvailabilityCount,
            otherPositiveCount = otherPositiveCount,
            longDistanceCount = longDistanceCount,
            moneyExCount = moneyExCount,
            testingReportCount = testingReportCount,
            wrongCount = wrongCount,
            gemCount = gemCount,
            pawnCount = pawnCount,
            diamondOnlyCount = diamondOnlyCount,
            otherNegativeCount = otherNegativeCount,
            followUpTotalCount = followUpCohort.size,
            followUpVisitedOnlyCount = followUpVisitedOnlyCount,
            followUpClosedCount = followUpClosedCount,
            followUpNotVisitedNoAnswerCount = followUpNotVisitedNoAnswerCount,
            followUpRescheduledCount = followUpRescheduledCount,
            followUpPendingCount = followUpPendingCount,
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

    fun calculateSpecialItems(
        records: List<CrmRecord>,
        selectedDate: String,
        period: SummaryPeriod,
        selectedCompanyCodes: Set<String> = emptySet(),
        customStartDate: String = selectedDate,
        customEndDate: String = selectedDate
    ): SpecialItemCallsData {
        val (startDate, endDate) = resolveDateRange(
            selectedDate = selectedDate,
            period = period,
            customStartDate = customStartDate,
            customEndDate = customEndDate
        )
        val filtered = records
            .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
            .filter { rec ->
                if (rec.isWalkIn) return@filter false
                if (!inDateRange(effectiveRecordDate(rec), startDate, endDate)) return@filter false
                if (selectedCompanyCodes.isEmpty()) true
                else selectedCompanyCodes.any { codeOrName ->
                    FormatUtils.matchesCompanyEntry(rec.company, rec.branch, rec.showroom, codeOrName)
                }
            }

        var watch = 0
        var silver = 0
        var coinBuy = 0
        var coinSell = 0
        var avail = 0
        var diamond = 0
        var gem = 0

        for (call in filtered) {
            when (classifyCallCategory(call)) {
                CallSummaryCategory.WATCH -> watch++
                CallSummaryCategory.SILVER -> silver++
                CallSummaryCategory.COIN_BUY -> coinBuy++
                CallSummaryCategory.COIN_SELL -> coinSell++
                CallSummaryCategory.JEWELLERY_AVAILABILITY_CHECK -> avail++
                CallSummaryCategory.DIAMOND_ONLY -> diamond++
                CallSummaryCategory.GEM -> gem++
                else -> Unit
            }
        }

        return SpecialItemCallsData(
            startDate = startDate,
            endDate = endDate,
            period = period,
            watchCalls = watch,
            silverCalls = silver,
            coinBuyCalls = coinBuy,
            coinSellCalls = coinSell,
            jewelleryAvailabilityCalls = avail,
            diamondCalls = diamond,
            gemCalls = gem
        )
    }

    fun computeCompanyBreakdowns(
        records: List<CrmRecord>,
        startDate: String,
        endDate: String,
        configuredCompanies: List<String>
    ): List<CompanySummaryBreakdown> {
        val distinct = records.distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
        return configuredCompanies.map { companyDisplay ->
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
            var special = 0
            for (c in calls) {
                val cat = classifyCallCategory(c)
                if (cat.isPositive()) positive++ else if (cat.isNegative()) negative++
                if (cat in SPECIAL_CATEGORIES) special++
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
                specialItemCalls = special,
                appointments = appointments,
                visits = visits,
                closedBusiness = closed.size,
                dealVolumeLkr = closed.sumOf { it.dealValue }
            )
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
        val periodClosed = periodRecords.filter { it.isClosedBusiness() }
        return OverallSnapshotData(
            isAllTime = false,
            totalRecords = periodRecords.size,
            closedUniqueCustomers = summaryForFiltered.closedUniqueCustomersCount,
            closedDealsCount = summaryForFiltered.closedBusinessCount,
            dealVolumeLkr = summaryForFiltered.dealTotalLkr,
            regularCustomersCount = summaryForFiltered.closedRegularCustomerCount
        )
    }

    private val SPECIAL_CATEGORIES = setOf(
        CallSummaryCategory.WATCH,
        CallSummaryCategory.SILVER,
        CallSummaryCategory.COIN_BUY,
        CallSummaryCategory.COIN_SELL,
        CallSummaryCategory.JEWELLERY_AVAILABILITY_CHECK,
        CallSummaryCategory.DIAMOND_ONLY,
        CallSummaryCategory.GEM
    )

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
        specialItems: SpecialItemCallsData? = null,
        overallSnapshot: OverallSnapshotData? = null,
        customHeader: String = ""
    ): String {
        val headerLine = customHeader.trim().ifBlank {
            defaultHeaderText(
                period = summary.period,
                startDate = summary.startDate,
                endDate = summary.endDate,
                selectedCompanies = summary.selectedCompanies
            )
        }
        val spec = specialItems ?: SpecialItemCallsData(
            startDate = summary.startDate,
            endDate = summary.endDate,
            period = summary.period,
            watchCalls = summary.watchCount,
            silverCalls = summary.silverCount,
            coinBuyCalls = summary.coinBuyCount,
            coinSellCalls = summary.coinSellCount,
            jewelleryAvailabilityCalls = summary.jewelleryAvailabilityCount,
            diamondCalls = summary.diamondOnlyCount,
            gemCalls = summary.gemCount
        )
        return buildString {
            appendLine(headerLine)
            if (summary.selectedCompanies.isNotEmpty()) {
                appendLine("Companies: ${summary.selectedCompanies.joinToString(", ")}")
            }
            appendLine()
            appendLine("Positive calls - ${summary.positiveCalls}")
            appendLine("  Price asking - ${summary.priceAskingCount}")
            appendLine("  Appointment / Will come - ${summary.appointmentWillComeCount}")
            appendLine("  Watch - ${summary.watchCount}")
            appendLine("  Silver - ${summary.silverCount}")
            appendLine("  Coin buy - ${summary.coinBuyCount}")
            appendLine("  Coin sell - ${summary.coinSellCount}")
            appendLine("  Jewellery availability check - ${summary.jewelleryAvailabilityCount}")
            if (summary.otherPositiveCount > 0) {
                appendLine("  Other positive - ${summary.otherPositiveCount}")
            }
            appendLine()
            appendLine("Other/Negative calls \uD83D\uDC47 - ${summary.negativeCalls}")
            appendLine("  Long distance - ${summary.longDistanceCount}")
            appendLine("  Moneyex - ${summary.moneyExCount}")
            appendLine("  Testing report - ${summary.testingReportCount}")
            appendLine("  Wrong - ${summary.wrongCount}")
            appendLine("  Gem - ${summary.gemCount}")
            appendLine("  Pawn - ${summary.pawnCount}")
            appendLine("  Diamond only - ${summary.diamondOnlyCount}")
            if (summary.otherNegativeCount > 0) {
                appendLine("  Other - ${summary.otherNegativeCount}")
            }
            appendLine()
            appendLine("Special Item Calls (${spec.startDate}${if (spec.endDate != spec.startDate) " to ${spec.endDate}" else ""}):")
            appendLine("  Watch: ${spec.watchCalls} | Silver: ${spec.silverCalls} | Coin Buy: ${spec.coinBuyCalls} | Coin Sell: ${spec.coinSellCalls} | Avail. Check: ${spec.jewelleryAvailabilityCalls} | Diamond: ${spec.diamondCalls} | Gem: ${spec.gemCalls}")
            appendLine()
            appendLine("Follow-Up Summary (${summary.followUpTotalCount}):")
            appendLine("  Closed business - ${summary.followUpClosedCount}")
            appendLine("  Visited only - ${summary.followUpVisitedOnlyCount}")
            appendLine("  Not visited / Not answer - ${summary.followUpNotVisitedNoAnswerCount}")
            appendLine("  Rescheduled - ${summary.followUpRescheduledCount}")
            appendLine("  Pending - ${summary.followUpPendingCount}")
            appendLine("------------------------------------")
            appendLine(" *Total calls* - ${summary.totalCalls}")
            appendLine(" *Closed* - ${summary.closedUniqueCustomersCount} customers (${summary.closedBusinessCount} deals)")
            appendLine("   (Regular Customer: ${summary.closedRegularCustomerCount} | Regular Caller: ${summary.closedRegularCallerCount} | New Customer: ${summary.closedNewCustomerCount})")
            if (overallSnapshot != null) {
                appendLine(" *Deal Volume* - ${FormatUtils.formatLkr(summary.dealTotalLkr)} (All-Time: ${FormatUtils.formatLkr(overallSnapshot.dealVolumeLkr)})")
            }
            append(" *Visited only* - ${summary.visitedOnlyCount}")
        }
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
        specialItems: SpecialItemCallsData? = null,
        overallSnapshot: OverallSnapshotData? = null,
        roleLabel: String = "",
        customHeader: String = ""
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
                BitmapFactory.decodeResource(context.resources, R.drawable.img_ran_lanka_logo_1797593008386)
            }.getOrNull()

            val effectiveSpecial = specialItems ?: SpecialItemCallsData(
                startDate = summary.startDate,
                endDate = summary.endDate,
                period = summary.period,
                watchCalls = summary.watchCount,
                silverCalls = summary.silverCount,
                coinBuyCalls = summary.coinBuyCount,
                coinSellCalls = summary.coinSellCount,
                jewelleryAvailabilityCalls = summary.jewelleryAvailabilityCount,
                diamondCalls = summary.diamondOnlyCount,
                gemCalls = summary.gemCount
            )
            val effectiveSnapshot = overallSnapshot ?: SummaryReportCalculator.calculateOverallSnapshot(
                records = summary.dayRecords,
                summaryForFiltered = summary,
                allTime = false
            )

            val document = buildPdfDocument(
                summary = summary,
                specialItems = effectiveSpecial,
                overallSnapshot = effectiveSnapshot,
                roleLabel = roleLabel,
                customHeader = customHeader,
                logoBitmap = logoBitmap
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
        specialItems: SpecialItemCallsData,
        overallSnapshot: OverallSnapshotData,
        roleLabel: String,
        customHeader: String,
        logoBitmap: Bitmap?
    ): PdfDocument {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 34f

        val maroon = Color.parseColor("#5A0438")
        val obsidian = Color.parseColor("#1D1018")
        val gold = Color.parseColor("#D4AF37")
        val softGoldBg = Color.parseColor("#FDF8EA")
        val green = Color.parseColor("#15803D")
        val red = Color.parseColor("#B91C1C")
        val blue = Color.parseColor("#1D4ED8")
        val orange = Color.parseColor("#C2410C")
        val muted = Color.parseColor("#64748B")
        val borderGold = Color.parseColor("#E5CF8B")
        val borderGray = Color.parseColor("#E2E8F0")
        val lightBg = Color.parseColor("#FAF6F8")

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
            color = borderGray
        }
        val goldStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
            color = borderGold
        }
        val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            alpha = 18
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gold
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = maroon
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = obsidian
            textSize = 9.2f
        }
        val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = obsidian
            textSize = 9.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val kpiValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = obsidian
            textSize = 13.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val kpiLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            textSize = 8.4f
        }

        fun drawWatermark(c: Canvas) {
            if (logoBitmap != null) {
                val wmSize = 240f
                val left = (pageWidth - wmSize) / 2f
                val top = (pageHeight - wmSize) / 2f + 20f
                c.drawBitmap(
                    logoBitmap,
                    Rect(0, 0, logoBitmap.width, logoBitmap.height),
                    RectF(left, top, left + wmSize, top + wmSize),
                    watermarkPaint
                )
            }
        }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        drawWatermark(canvas)

        val headerTitle = customHeader.trim().ifBlank {
            "Ran Lanka Gem & Jewellery (Pvt) Ltd."
        }.take(52)
        val rangeLabel = if (summary.startDate == summary.endDate) {
            "Report Date: ${summary.startDate}"
        } else {
            "Report Period: ${summary.startDate} to ${summary.endDate}"
        }
        val compLabel = if (summary.selectedCompanies.isEmpty()) "All Assigned Companies" else summary.selectedCompanies.joinToString(", ")

        fillPaint.color = maroon
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 88f, fillPaint)
        fillPaint.color = gold
        canvas.drawRect(0f, 84f, pageWidth.toFloat(), 88f, fillPaint)

        val textLeft = if (logoBitmap != null) {
            val dst = RectF(margin, 14f, margin + 56f, 70f)
            canvas.drawBitmap(logoBitmap, Rect(0, 0, logoBitmap.width, logoBitmap.height), dst, null)
            margin + 68f
        } else {
            margin
        }

        canvas.drawText(headerTitle, textLeft, 33f, titlePaint)
        canvas.drawText("$rangeLabel  |  $compLabel", textLeft, 51f, subHeaderPaint)
        val metaLine = buildString {
            append("Generated (Asia/Colombo): ${FormatUtils.todayDate()} ${FormatUtils.currentTimeHm()}")
            if (roleLabel.isNotBlank()) append("  |  Role: $roleLabel")
        }
        canvas.drawText(
            metaLine,
            textLeft,
            67f,
            Paint(subHeaderPaint).apply { color = Color.WHITE; textSize = 8.5f }
        )

        var y = 104f

        fun ensureSpace(needed: Float) {
            if (y + needed > pageHeight - 40f) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                drawWatermark(canvas)
                y = margin
            }
        }

        fun drawStatBoxRow(items: List<Triple<String, String, Int>>, cols: Int) {
            val gap = 8f
            val colW = (pageWidth - margin * 2 - gap * (cols - 1)) / cols
            items.chunked(cols).forEach { row ->
                ensureSpace(44f)
                row.forEachIndexed { idx, (label, value, tintColor) ->
                    val left = margin + idx * (colW + gap)
                    val rect = RectF(left, y, left + colW, y + 38f)
                    fillPaint.color = lightBg
                    canvas.drawRoundRect(rect, 6f, 6f, fillPaint)
                    canvas.drawRoundRect(rect, 6f, 6f, goldStrokePaint)
                    canvas.drawText(label.take(26), left + 8f, y + 14f, kpiLabelPaint)
                    kpiValuePaint.color = tintColor
                    kpiValuePaint.textSize = 12f
                    canvas.drawText(value.take(22), left + 8f, y + 31f, kpiValuePaint)
                }
                y += 44f
            }
        }

        // 1. Positive Calls Breakdown (8 exact categories; Broken Jewellery excluded)
        ensureSpace(120f)
        canvas.drawText("1. Positive Calls Breakdown (${summary.positiveCalls})", margin, y, sectionPaint)
        y += 8f
        drawStatBoxRow(
            listOf(
                Triple("Price Asking", "${summary.priceAskingCount}", green),
                Triple("Appt / Will Come", "${summary.appointmentWillComeCount}", green),
                Triple("Watch", "${summary.watchCount}", green),
                Triple("Silver", "${summary.silverCount}", green),
                Triple("Coin Buy", "${summary.coinBuyCount}", green),
                Triple("Coin Sell", "${summary.coinSellCount}", green),
                Triple("Availability Check", "${summary.jewelleryAvailabilityCount}", green),
                Triple("Other Positive", "${summary.otherPositiveCount}", green)
            ),
            cols = 4
        )
        y += 6f

        // 2. Negative / Other Calls Breakdown
        ensureSpace(100f)
        canvas.drawText("2. Negative / Other Calls Breakdown (Total: ${summary.negativeCalls})", margin, y, sectionPaint)
        y += 8f
        drawStatBoxRow(
            listOf(
                Triple("Long Distance", "${summary.longDistanceCount}", red),
                Triple("Moneyex", "${summary.moneyExCount}", red),
                Triple("Testing Report", "${summary.testingReportCount}", red),
                Triple("Wrong", "${summary.wrongCount}", red),
                Triple("Gem", "${summary.gemCount}", red),
                Triple("Pawn", "${summary.pawnCount}", red),
                Triple("Diamond Only", "${summary.diamondOnlyCount}", red),
                Triple("Total Negative", "${summary.negativeCalls}", maroon)
            ),
            cols = 4
        )
        y += 6f

        // 3. Special Item Calls (7 categories; Broken Jewellery excluded)
        val specialRangeLabel = if (specialItems.startDate == specialItems.endDate) {
            specialItems.startDate
        } else {
            "${specialItems.startDate} to ${specialItems.endDate}"
        }
        ensureSpace(100f)
        canvas.drawText("3. Special Item Calls ($specialRangeLabel)", margin, y, sectionPaint)
        y += 8f
        drawStatBoxRow(
            listOf(
                Triple("Watch Calls", "${specialItems.watchCalls}", maroon),
                Triple("Silver Calls", "${specialItems.silverCalls}", maroon),
                Triple("Coin Buy Calls", "${specialItems.coinBuyCalls}", maroon),
                Triple("Coin Sell Calls", "${specialItems.coinSellCalls}", maroon),
                Triple("Availability Check", "${specialItems.jewelleryAvailabilityCalls}", maroon),
                Triple("Diamond Calls", "${specialItems.diamondCalls}", maroon),
                Triple("Gem Calls", "${specialItems.gemCalls}", maroon)
            ),
            cols = 4
        )
        y += 6f

        // 4. Follow-Up Customers Outcomes
        ensureSpace(70f)
        canvas.drawText("4. Follow-Up Customers Outcomes (${summary.followUpTotalCount})", margin, y, sectionPaint)
        y += 8f
        drawStatBoxRow(
            listOf(
                Triple("Closed Business", "${summary.followUpClosedCount}", green),
                Triple("Visited Only", "${summary.followUpVisitedOnlyCount}", blue),
                Triple("Not Visited/No Ans", "${summary.followUpNotVisitedNoAnswerCount}", red),
                Triple("Rescheduled", "${summary.followUpRescheduledCount}", orange),
                Triple("Pending Follow-Up", "${summary.followUpPendingCount}", Color.parseColor("#B45309"))
            ),
            cols = 5
        )
        y += 6f

        // 5. Closed Customers Breakdown
        ensureSpace(70f)
        canvas.drawText("5. Closed Customers Breakdown", margin, y, sectionPaint)
        y += 8f
        drawStatBoxRow(
            listOf(
                Triple("Total Closed Cust.", "${summary.closedUniqueCustomersCount}", green),
                Triple("Regular Customers", "${summary.closedRegularCustomerCount}", maroon),
                Triple("Regular Callers", "${summary.closedRegularCallerCount}", blue),
                Triple("New Customers", "${summary.closedNewCustomerCount}", green)
            ),
            cols = 4
        )
        y += 6f

        // 6. Breakdown by Company
        if (summary.companyBreakdowns.isNotEmpty()) {
            ensureSpace(70f)
            canvas.drawText("6. Breakdown by Company ($rangeLabel)", margin, y, sectionPaint)
            y += 10f
            for (comp in summary.companyBreakdowns) {
                ensureSpace(48f)
                val rect = RectF(margin, y, pageWidth - margin, y + 40f)
                fillPaint.color = softGoldBg
                canvas.drawRoundRect(rect, 6f, 6f, fillPaint)
                canvas.drawRoundRect(rect, 6f, 6f, goldStrokePaint)
                canvas.drawText(comp.companyName, margin + 10f, y + 14f, boldBodyPaint)
                canvas.drawText(
                    "Volume: ${FormatUtils.formatLkr(comp.dealVolumeLkr)}",
                    pageWidth - margin - 145f,
                    y + 14f,
                    Paint(boldBodyPaint).apply { color = green }
                )
                canvas.drawText(
                    "Calls: ${comp.totalCalls} | Pos: ${comp.positiveCalls} | Neg: ${comp.negativeCalls} | Special: ${comp.specialItemCalls} | Appts: ${comp.appointments} | Visits: ${comp.visits} | Closed: ${comp.closedBusiness}",
                    margin + 10f,
                    y + 30f,
                    bodyPaint
                )
                y += 46f
            }
            y += 4f
        }

        // 7. Overall CRM Snapshot
        ensureSpace(72f)
        val snapLabel = if (overallSnapshot.isAllTime) "All-Time" else "Selected Period"
        canvas.drawText("7. Overall CRM Snapshot ($snapLabel)", margin, y, sectionPaint)
        y += 8f
        drawStatBoxRow(
            listOf(
                Triple("Total CRM Records", "${overallSnapshot.totalRecords}", maroon),
                Triple("Closed Business", "${overallSnapshot.closedUniqueCustomers}", green),
                Triple("Deal Volume (LKR)", FormatUtils.formatLkr(overallSnapshot.dealVolumeLkr), green),
                Triple("Regular Cust. (2+)", "${overallSnapshot.regularCustomersCount}", maroon)
            ),
            cols = 4
        )
        y += 8f

        // Activity Log
        ensureSpace(48f)
        canvas.drawText("Activity Log (${summary.dayRecords.size} records)", margin, y, sectionPaint)
        y += 12f

        fun drawTableHeader() {
            fillPaint.color = lightBg
            canvas.drawRect(margin, y, pageWidth - margin, y + 19f, fillPaint)
            canvas.drawLine(margin, y + 19f, pageWidth - margin, y + 19f, strokePaint)
            canvas.drawText("Date/Time", margin + 4f, y + 13f, boldBodyPaint)
            canvas.drawText("Customer / Phone", margin + 74f, y + 13f, boldBodyPaint)
            canvas.drawText("Company", margin + 235f, y + 13f, boldBodyPaint)
            canvas.drawText("Type / Status", margin + 335f, y + 13f, boldBodyPaint)
            canvas.drawText("Deal", pageWidth - margin - 68f, y + 13f, boldBodyPaint)
            y += 23f
        }

        drawTableHeader()

        if (summary.dayRecords.isEmpty()) {
            canvas.drawText("No CRM records logged for this period.", margin + 4f, y + 14f, bodyPaint)
        } else {
            for (rec in summary.dayRecords) {
                if (y > pageHeight - 48f) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    drawWatermark(canvas)
                    y = margin
                    drawTableHeader()
                }
                val dateTimeLabel = "${rec.callDate.drop(5)} ${rec.time}".trim().take(12)
                val custLabel = buildString {
                    append(rec.customerName.ifBlank { "Unnamed" })
                    if (rec.phone.isNotBlank()) append(" (${rec.phone})")
                }.take(28)
                val compLabel = rec.company.take(16)
                val typeStatus = "${rec.callType.ifBlank { "Call" }} / ${rec.status}".take(22)
                val dealLabel = if (rec.dealValue > 0.0) FormatUtils.formatLkr(rec.dealValue) else "-"

                canvas.drawText(dateTimeLabel, margin + 4f, y + 12f, bodyPaint)
                canvas.drawText(custLabel, margin + 74f, y + 12f, bodyPaint)
                canvas.drawText(compLabel, margin + 235f, y + 12f, bodyPaint)
                canvas.drawText(typeStatus, margin + 335f, y + 12f, bodyPaint)
                canvas.drawText(dealLabel, pageWidth - margin - 68f, y + 12f, bodyPaint)
                canvas.drawLine(margin, y + 16f, pageWidth - margin, y + 16f, strokePaint)
                y += 18f
            }
        }

        doc.finishPage(page)
        return doc
    }
}
