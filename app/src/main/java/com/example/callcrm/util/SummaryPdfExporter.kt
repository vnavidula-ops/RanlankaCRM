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
