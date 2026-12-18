package com.example.callcrm.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmWebSettings
import java.io.File
import java.io.FileOutputStream

enum class SummaryPeriod(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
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
        BROKEN_JEWELLERY,
        JEWELLERY_AVAILABILITY_CHECK,
        OTHER_POSITIVE -> true
        else -> false
    }
}

data class DailySummaryData(
    val date: String,
    val startDate: String = date,
    val endDate: String = date,
    val period: SummaryPeriod = SummaryPeriod.DAILY,
    val selectedCompanies: List<String> = emptyList(),
    val totalCalls: Int,
    val positiveCalls: Int,
    val negativeCalls: Int,
    // Positive breakdown
    val priceAskingCount: Int = 0,
    val appointmentWillComeCount: Int = 0,
    val watchCount: Int = 0,
    val silverCount: Int = 0,
    val coinBuyCount: Int = 0,
    val coinSellCount: Int = 0,
    val brokenJewelleryCount: Int = 0,
    val jewelleryAvailabilityCount: Int = 0,
    val otherPositiveCount: Int = 0,
    // Negative breakdown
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
    // Closed customers breakdown
    val closedBusinessCount: Int,
    val closedRegularCustomerCount: Int = 0,
    val closedRegularCallerCount: Int = 0,
    val closedNewCustomerCount: Int = 0,
    val visitedOnlyCount: Int,
    val dealTotalLkr: Double,
    val totalWeightGrams: Double,
    val appointmentsCount: Int,
    val cancelledCount: Int,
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
        return !classifyCallCategory(record).isPositive()
    }

    private fun recordOrderKey(record: CrmRecord): Pair<String, Long> {
        val datePart = record.callDate.take(10).ifBlank { record.apptDate.take(10) }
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

    fun calculate(
        records: List<CrmRecord>,
        selectedDate: String,
        period: SummaryPeriod = SummaryPeriod.DAILY,
        selectedCompanyCodes: Set<String> = emptySet()
    ): DailySummaryData {
        val target = selectedDate.take(10)
        val (startDate, endDate) = when (period) {
            SummaryPeriod.DAILY -> target to target
            SummaryPeriod.WEEKLY -> FormatUtils.weekRangeForDate(target)
            SummaryPeriod.MONTHLY -> FormatUtils.monthRangeForDate(target)
        }

        fun inRange(dateStr: String): Boolean {
            val clean = dateStr.trim().take(10)
            return clean.length == 10 && clean >= startDate && clean <= endDate
        }

        val allDistinct = records.distinctBy {
            it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" }
        }

        val companyFiltered = if (selectedCompanyCodes.isEmpty()) {
            allDistinct
        } else {
            allDistinct.filter { rec ->
                selectedCompanyCodes.any { code ->
                    FormatUtils.matchesCompanyCode(
                        company = rec.company,
                        branch = rec.branch,
                        showroom = rec.showroom,
                        code = code
                    )
                }
            }
        }

        val recordsForPeriod = companyFiltered.filter { rec ->
            inRange(rec.callDate) ||
                inRange(rec.apptDate) ||
                inRange(rec.customValues["outcomeDate"].orEmpty())
        }

        val callsForPeriod = companyFiltered.filter { !it.isWalkIn && inRange(it.callDate) }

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
            brokenJewelleryCount +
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
            val dateToCheck = outcomeDate.ifBlank { rec.apptDate.ifBlank { rec.callDate } }
            inRange(dateToCheck)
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

        // Closed business & tier breakdown (Regular Customer vs Regular Caller vs New Customer)
        val closedForPeriod = companyFiltered.filter { rec ->
            val effectiveCloseDate = rec.customValues["outcomeDate"].orEmpty()
                .ifBlank { rec.apptDate.ifBlank { rec.callDate } }
            rec.isClosedBusiness() && inRange(effectiveCloseDate)
        }

        var closedRegularCustomerCount = 0
        var closedRegularCallerCount = 0
        var closedNewCustomerCount = 0

        for (rec in closedForPeriod) {
            val phoneKey = FormatUtils.normalizePhoneKey(rec.phone)
            if (phoneKey.isEmpty()) {
                closedNewCustomerCount++
                continue
            }
            val earlierMatches = allDistinct.filter { other ->
                other.id != rec.id &&
                    FormatUtils.normalizePhoneKey(other.phone) == phoneKey &&
                    isBefore(other, rec)
            }
            when {
                earlierMatches.any { it.isClosedBusiness() } -> closedRegularCustomerCount++
                earlierMatches.isNotEmpty() -> closedRegularCallerCount++
                else -> closedNewCustomerCount++
            }
        }

        val visitedOnlyCount = companyFiltered.count { rec ->
            val isVisited = rec.status.equals("Visited Only", ignoreCase = true) ||
                rec.status.equals("Without Call Visit", ignoreCase = true)
            val effectiveVisitDate = rec.customValues["outcomeDate"].orEmpty()
                .ifBlank { rec.apptDate.ifBlank { rec.callDate } }
            isVisited && inRange(effectiveVisitDate)
        }

        val dealTotalLkr = closedForPeriod.sumOf { it.dealValue }
        val totalWeightGrams = closedForPeriod.sumOf { it.weightGrams }

        val appointmentsCount = companyFiltered.count {
            !it.isCancelledStatus() &&
                (it.status.equals("Appointment", true) || it.status.equals("Will Come", true) ||
                    it.status.equals("Rescheduled", true) ||
                    it.callType.equals("Appointment", true) || it.callType.equals("Will Come", true)) &&
                inRange(it.apptDate)
        }
        val cancelledCount = recordsForPeriod.count {
            it.isCancelledStatus() ||
                it.status.equals("Not Visited / Not Answer", true)
        }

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
            totalCalls = positiveCalls + negativeCalls,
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
            closedRegularCustomerCount = closedRegularCustomerCount,
            closedRegularCallerCount = closedRegularCallerCount,
            closedNewCustomerCount = closedNewCustomerCount,
            visitedOnlyCount = visitedOnlyCount,
            dealTotalLkr = dealTotalLkr,
            totalWeightGrams = totalWeightGrams,
            appointmentsCount = appointmentsCount,
            cancelledCount = cancelledCount,
            byCompany = byCompany,
            byBranch = byBranch,
            dayRecords = recordsForPeriod.sortedWith(compareBy({ it.callDate }, { it.time }))
        )
    }

    fun defaultHeaderText(
        period: SummaryPeriod,
        startDate: String,
        endDate: String,
        selectedCompanies: List<String>
    ): String {
        val companyPrefix = if (selectedCompanies.isEmpty()) {
            "ran lanka kohuwala"
        } else {
            selectedCompanies.joinToString(" / ")
        }
        val dateLabel = when (period) {
            SummaryPeriod.DAILY -> "(${FormatUtils.formatDdMmYyyy(startDate)})"
            SummaryPeriod.WEEKLY -> "Weekly (${FormatUtils.formatDdMmYyyy(startDate)} - ${FormatUtils.formatDdMmYyyy(endDate)})"
            SummaryPeriod.MONTHLY -> "Monthly (${FormatUtils.formatMonthLabel(startDate)})"
        }
        return "$companyPrefix calls update* - $dateLabel"
    }

    fun buildWhatsAppReport(
        summary: DailySummaryData,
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
            appendLine("  Broken jewellery - ${summary.brokenJewelleryCount}")
            appendLine("  Jewellery availability check - ${summary.jewelleryAvailabilityCount}")
            if (summary.otherPositiveCount > 0) {
                appendLine("  Other positive - ${summary.otherPositiveCount}")
            }
            appendLine()
            appendLine("Other/Negative calls \uD83D\uDC47 - ${summary.negativeCalls}")
            appendLine("  Long distance - ${summary.longDistanceCount}")
            appendLine("  Money ex - ${summary.moneyExCount}")
            appendLine("  Testing report - ${summary.testingReportCount}")
            appendLine("  Wrong - ${summary.wrongCount}")
            appendLine("  Gem - ${summary.gemCount}")
            appendLine("  Pawn - ${summary.pawnCount}")
            appendLine("  Diamond only - ${summary.diamondOnlyCount}")
            if (summary.otherNegativeCount > 0) {
                appendLine("  Other - ${summary.otherNegativeCount}")
            }
            appendLine()
            appendLine("Special Item Calls:")
            appendLine("  Watch: ${summary.watchCount} | Silver: ${summary.silverCount} | Coin Buy: ${summary.coinBuyCount} | Coin Sell: ${summary.coinSellCount} | Broken: ${summary.brokenJewelleryCount} | Avail. Check: ${summary.jewelleryAvailabilityCount} | Diamond: ${summary.diamondOnlyCount} | Gem: ${summary.gemCount}")
            appendLine()
            appendLine("Follow-Up Summary (${summary.followUpTotalCount}):")
            appendLine("  Closed business - ${summary.followUpClosedCount}")
            appendLine("  Visited only - ${summary.followUpVisitedOnlyCount}")
            appendLine("  Not visited / Not answer - ${summary.followUpNotVisitedNoAnswerCount}")
            appendLine("  Rescheduled - ${summary.followUpRescheduledCount}")
            appendLine("  Pending - ${summary.followUpPendingCount}")
            appendLine("------------------------------------")
            appendLine(" *Total calls* - ${summary.totalCalls}")
            appendLine(" *Closed* - ${summary.closedBusinessCount}")
            appendLine("   (Regular Customer: ${summary.closedRegularCustomerCount} | Regular Caller: ${summary.closedRegularCallerCount} | New Customer: ${summary.closedNewCustomerCount})")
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
        customHeader: String = ""
    ): Result<ExportResult> {
        return runCatching {
            val tag = when (summary.period) {
                SummaryPeriod.DAILY -> summary.date
                SummaryPeriod.WEEKLY -> "${summary.startDate}_to_${summary.endDate}"
                SummaryPeriod.MONTHLY -> summary.startDate.take(7)
            }
            val fileName = "CallCRM_${summary.period.label}_Summary_$tag.pdf"
            val document = buildPdfDocument(summary, customHeader)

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
            } else {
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

            document.close()
            ExportResult(
                fileName = fileName,
                shareUri = shareUri,
                savedToDownloads = savedDownload
            )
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

    private fun buildPdfDocument(summary: DailySummaryData, customHeader: String): PdfDocument {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f

        val maroon = Color.parseColor("#650632")
        val gold = Color.parseColor("#D4AF37")
        val green = Color.parseColor("#166534")
        val red = Color.parseColor("#B91C1C")
        val blue = Color.parseColor("#1D4ED8")
        val muted = Color.parseColor("#64748B")
        val borderGray = Color.parseColor("#E2E8F0")
        val lightBg = Color.parseColor("#F8FAFC")

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
            color = borderGray
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gold
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = maroon
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 10f
        }
        val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val kpiValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val kpiLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            textSize = 9f
        }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        val headerTitle = customHeader.trim().ifBlank {
            "CallCRM ${summary.period.label} Summary Report"
        }.take(52)
        val rangeLabel = if (summary.startDate == summary.endDate) {
            "Date: ${summary.startDate}"
        } else {
            "Period: ${summary.startDate} to ${summary.endDate}"
        }
        val compLabel = if (summary.selectedCompanies.isEmpty()) "All Companies" else summary.selectedCompanies.joinToString(", ")

        fillPaint.color = maroon
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 92f, fillPaint)
        fillPaint.color = gold
        canvas.drawRect(0f, 88f, pageWidth.toFloat(), 92f, fillPaint)

        canvas.drawText(headerTitle, margin, 36f, titlePaint)
        canvas.drawText("$rangeLabel  |  $compLabel", margin, 58f, subHeaderPaint)
        canvas.drawText(
            "Generated: ${FormatUtils.todayDate()} ${FormatUtils.currentTimeHm()}",
            margin,
            75f,
            Paint(subHeaderPaint).apply { color = Color.WHITE; textSize = 9.5f }
        )

        var y = 110f

        fillPaint.color = lightBg
        val heroRect = RectF(margin, y, pageWidth - margin, y + 54f)
        canvas.drawRoundRect(heroRect, 8f, 8f, fillPaint)
        canvas.drawRoundRect(heroRect, 8f, 8f, strokePaint)

        canvas.drawText("DEAL TOTAL (LKR)", margin + 14f, y + 18f, kpiLabelPaint)
        kpiValuePaint.color = green
        canvas.drawText(FormatUtils.formatLkr(summary.dealTotalLkr), margin + 14f, y + 40f, kpiValuePaint)
        canvas.drawText(
            "Gold Weight: ${FormatUtils.formatWeight(summary.totalWeightGrams)}",
            pageWidth - margin - 180f,
            y + 38f,
            boldBodyPaint
        )
        y += 68f

        val colWidth = (pageWidth - margin * 2 - 20f) / 3f
        val kpis = listOf(
            Triple("Total Calls", "${summary.totalCalls}", maroon),
            Triple("Positive Calls", "${summary.positiveCalls}", green),
            Triple("Negative Calls", "${summary.negativeCalls}", red),
            Triple("Closed Business", "${summary.closedBusinessCount}", green),
            Triple("Visited Only", "${summary.visitedOnlyCount}", maroon),
            Triple("Follow-Ups", "${summary.followUpTotalCount}", blue)
        )

        kpis.chunked(3).forEach { row ->
            row.forEachIndexed { idx, (label, value, color) ->
                val left = margin + idx * (colWidth + 10f)
                val rect = RectF(left, y, left + colWidth, y + 48f)
                fillPaint.color = Color.WHITE
                canvas.drawRoundRect(rect, 8f, 8f, fillPaint)
                canvas.drawRoundRect(rect, 8f, 8f, strokePaint)
                canvas.drawText(label, left + 10f, y + 16f, kpiLabelPaint)
                kpiValuePaint.color = color
                canvas.drawText(value, left + 10f, y + 38f, kpiValuePaint)
            }
            y += 58f
        }

        y += 4f
        canvas.drawText("Positive Calls Breakdown (${summary.positiveCalls})", margin, y, sectionPaint)
        y += 15f
        canvas.drawText(
            "Price asking: ${summary.priceAskingCount}  |  Appt / Will Come: ${summary.appointmentWillComeCount}  |  Watch: ${summary.watchCount}  |  Silver: ${summary.silverCount}",
            margin, y, bodyPaint
        )
        y += 14f
        canvas.drawText(
            "Coin Buy: ${summary.coinBuyCount}  |  Coin Sell: ${summary.coinSellCount}  |  Broken Jewellery: ${summary.brokenJewelleryCount}  |  Avail. Check: ${summary.jewelleryAvailabilityCount}" +
                if (summary.otherPositiveCount > 0) "  |  Other: ${summary.otherPositiveCount}" else "",
            margin, y, bodyPaint
        )
        y += 18f

        canvas.drawText("Other / Negative Calls Breakdown (${summary.negativeCalls})", margin, y, sectionPaint)
        y += 15f
        canvas.drawText(
            "Long distance: ${summary.longDistanceCount}  |  Money ex: ${summary.moneyExCount}  |  Testing report: ${summary.testingReportCount}  |  Wrong: ${summary.wrongCount}",
            margin, y, bodyPaint
        )
        y += 14f
        canvas.drawText(
            "Gem: ${summary.gemCount}  |  Pawn: ${summary.pawnCount}  |  Diamond only: ${summary.diamondOnlyCount}" +
                if (summary.otherNegativeCount > 0) "  |  Other: ${summary.otherNegativeCount}" else "",
            margin, y, bodyPaint
        )
        y += 18f

        canvas.drawText("Special Inquiries & Follow-Up Outcomes", margin, y, sectionPaint)
        y += 15f
        canvas.drawText(
            "Watch: ${summary.watchCount}  |  Silver: ${summary.silverCount}  |  Coin Buy: ${summary.coinBuyCount}  |  Coin Sell: ${summary.coinSellCount}  |  Diamond: ${summary.diamondOnlyCount}  |  Gem: ${summary.gemCount}",
            margin, y, bodyPaint
        )
        y += 14f
        canvas.drawText(
            "Follow-Ups (${summary.followUpTotalCount}): Closed ${summary.followUpClosedCount}  |  Visited Only ${summary.followUpVisitedOnlyCount}  |  Not Visited/Ans ${summary.followUpNotVisitedNoAnswerCount}  |  Rescheduled ${summary.followUpRescheduledCount}",
            margin, y, bodyPaint
        )
        y += 14f
        canvas.drawText(
            "Closed Customers (${summary.closedBusinessCount}): Regular Customer ${summary.closedRegularCustomerCount}  |  Regular Caller ${summary.closedRegularCallerCount}  |  New Customer ${summary.closedNewCustomerCount}",
            margin, y, boldBodyPaint
        )
        y += 18f

        if (summary.byCompany.isNotEmpty()) {
            val companiesText = summary.byCompany.joinToString("  |  ") { "${it.key}: ${it.value}" }.take(95)
            canvas.drawText("Companies: $companiesText", margin, y, bodyPaint)
            y += 15f
        }
        if (summary.byBranch.isNotEmpty()) {
            val branchText = summary.byBranch.joinToString("  |  ") { "${it.key}: ${it.value}" }.take(95)
            canvas.drawText("Branches: $branchText", margin, y, bodyPaint)
            y += 16f
        }

        y += 6f
        canvas.drawText("Activity Log (${summary.dayRecords.size} records)", margin, y, sectionPaint)
        y += 14f

        fun drawTableHeader() {
            fillPaint.color = lightBg
            canvas.drawRect(margin, y, pageWidth - margin, y + 20f, fillPaint)
            canvas.drawLine(margin, y + 20f, pageWidth - margin, y + 20f, strokePaint)
            canvas.drawText("Date/Time", margin + 4f, y + 14f, boldBodyPaint)
            canvas.drawText("Customer / Phone", margin + 74f, y + 14f, boldBodyPaint)
            canvas.drawText("Company", margin + 235f, y + 14f, boldBodyPaint)
            canvas.drawText("Type / Status", margin + 335f, y + 14f, boldBodyPaint)
            canvas.drawText("Deal", pageWidth - margin - 68f, y + 14f, boldBodyPaint)
            y += 24f
        }

        drawTableHeader()

        if (summary.dayRecords.isEmpty()) {
            canvas.drawText("No CRM records logged for this period.", margin + 4f, y + 14f, bodyPaint)
        } else {
            for (rec in summary.dayRecords) {
                if (y > pageHeight - 54f) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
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
                canvas.drawLine(margin, y + 17f, pageWidth - margin, y + 17f, strokePaint)
                y += 19f
            }
        }

        doc.finishPage(page)
        return doc
    }
}
