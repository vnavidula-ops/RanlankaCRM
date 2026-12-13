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

data class DailySummaryData(
    val date: String,
    val totalCalls: Int,
    val positiveCalls: Int,
    val negativeCalls: Int,
    val closedBusinessCount: Int,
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

    fun isNegativeCall(record: CrmRecord): Boolean {
        val type = record.callType.trim().lowercase()
        return type in CrmWebSettings.NEGATIVE_CALL_TYPES || record.isCancelledStatus()
    }

    fun calculate(records: List<CrmRecord>, selectedDate: String): DailySummaryData {
        val target = selectedDate.take(10)
        val recordsForDate = records.filter {
            it.callDate.take(10) == target || it.apptDate.take(10) == target
        }.distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }

        val callsForDate = records.filter { !it.isWalkIn && it.callDate.take(10) == target }
        val negativeCalls = callsForDate.count { isNegativeCall(it) }
        val positiveCalls = callsForDate.size - negativeCalls

        val closedForDate = recordsForDate.filter { it.isClosedBusiness() }
        val visitedOnlyCount = recordsForDate.count {
            it.status.equals("Visited Only", ignoreCase = true) ||
                it.status.equals("Without Call Visit", ignoreCase = true)
        }
        val dealTotalLkr = closedForDate.sumOf { it.dealValue }
        val totalWeightGrams = closedForDate.sumOf { it.weightGrams }

        val appointmentsCount = records.count {
            !it.isCancelledStatus() &&
                (it.status.equals("Appointment", true) || it.status.equals("Will Come", true) ||
                    it.callType.equals("Appointment", true) || it.callType.equals("Will Come", true)) &&
                it.apptDate.take(10) == target
        }
        val cancelledCount = recordsForDate.count { it.isCancelledStatus() }

        val byCompany = recordsForDate
            .groupBy { it.company.ifBlank { "Other" } }
            .mapValues { it.value.size }
            .entries
            .sortedByDescending { it.value }

        val byBranch = recordsForDate
            .filter { it.branch.isNotBlank() }
            .groupBy { it.branch }
            .mapValues { it.value.size }
            .entries
            .sortedByDescending { it.value }

        return DailySummaryData(
            date = target,
            totalCalls = callsForDate.size,
            positiveCalls = positiveCalls,
            negativeCalls = negativeCalls,
            closedBusinessCount = closedForDate.size,
            visitedOnlyCount = visitedOnlyCount,
            dealTotalLkr = dealTotalLkr,
            totalWeightGrams = totalWeightGrams,
            appointmentsCount = appointmentsCount,
            cancelledCount = cancelledCount,
            byCompany = byCompany,
            byBranch = byBranch,
            dayRecords = recordsForDate.sortedBy { it.time }
        )
    }
}

object SummaryPdfExporter {

    data class ExportResult(
        val fileName: String,
        val shareUri: Uri?,
        val savedToDownloads: Boolean
    )

    fun exportDailySummaryPdf(context: Context, summary: DailySummaryData): Result<ExportResult> {
        return runCatching {
            val fileName = "CallCRM_Summary_${summary.date}.pdf"
            val document = buildPdfDocument(summary)

            // 1. Save a shareable copy in app cache/exports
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

            // 2. Save to public Downloads folder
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

    private fun buildPdfDocument(summary: DailySummaryData): PdfDocument {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f

        val maroon = Color.parseColor("#650632")
        val gold = Color.parseColor("#D4AF37")
        val green = Color.parseColor("#166534")
        val red = Color.parseColor("#B91C1C")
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
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gold
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = maroon
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 10.5f
        }
        val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val kpiValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val kpiLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            textSize = 9.5f
        }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        // Header banner
        fillPaint.color = maroon
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 88f, fillPaint)
        fillPaint.color = gold
        canvas.drawRect(0f, 84f, pageWidth.toFloat(), 88f, fillPaint)

        canvas.drawText("CallCRM Daily Summary Report", margin, 40f, titlePaint)
        canvas.drawText("Report Date: ${summary.date}", margin, 62f, subHeaderPaint)
        canvas.drawText(
            "Generated: ${FormatUtils.todayDate()} ${FormatUtils.currentTimeHm()}",
            pageWidth - margin - 170f,
            62f,
            Paint(subHeaderPaint).apply { color = Color.WHITE }
        )

        var y = 110f

        // Deal Total Highlight Box
        fillPaint.color = lightBg
        val heroRect = RectF(margin, y, pageWidth - margin, y + 60f)
        canvas.drawRoundRect(heroRect, 8f, 8f, fillPaint)
        canvas.drawRoundRect(heroRect, 8f, 8f, strokePaint)

        canvas.drawText("DEAL TOTAL (LKR)", margin + 14f, y + 20f, kpiLabelPaint)
        kpiValuePaint.color = green
        canvas.drawText(FormatUtils.formatLkr(summary.dealTotalLkr), margin + 14f, y + 44f, kpiValuePaint)
        canvas.drawText(
            "Gold Weight: ${FormatUtils.formatWeight(summary.totalWeightGrams)}",
            pageWidth - margin - 180f,
            y + 42f,
            boldBodyPaint
        )
        y += 76f

        // 5 KPI Cards (2 rows)
        val colWidth = (pageWidth - margin * 2 - 20f) / 3f
        val kpis = listOf(
            Triple("Total Calls", "${summary.totalCalls}", maroon),
            Triple("Positive Calls", "${summary.positiveCalls}", green),
            Triple("Negative Calls", "${summary.negativeCalls}", red),
            Triple("Closed Business", "${summary.closedBusinessCount}", green),
            Triple("Visited Only", "${summary.visitedOnlyCount}", maroon),
            Triple("Appointments", "${summary.appointmentsCount}", Color.parseColor("#1D4ED8"))
        )

        kpis.chunked(3).forEach { row ->
            row.forEachIndexed { idx, (label, value, color) ->
                val left = margin + idx * (colWidth + 10f)
                val rect = RectF(left, y, left + colWidth, y + 54f)
                fillPaint.color = Color.WHITE
                canvas.drawRoundRect(rect, 8f, 8f, fillPaint)
                canvas.drawRoundRect(rect, 8f, 8f, strokePaint)
                canvas.drawText(label, left + 10f, y + 18f, kpiLabelPaint)
                kpiValuePaint.color = color
                canvas.drawText(value, left + 10f, y + 42f, kpiValuePaint)
            }
            y += 64f
        }

        // Company & Branch Breakdown
        if (summary.byCompany.isNotEmpty() || summary.byBranch.isNotEmpty()) {
            y += 6f
            canvas.drawText("Breakdown", margin, y, sectionPaint)
            y += 16f
            if (summary.byCompany.isNotEmpty()) {
                val companiesText = summary.byCompany.joinToString("  |  ") { "${it.key}: ${it.value}" }
                canvas.drawText("Companies: $companiesText", margin, y, bodyPaint)
                y += 15f
            }
            if (summary.byBranch.isNotEmpty()) {
                val branchText = summary.byBranch.joinToString("  |  ") { "${it.key}: ${it.value}" }
                canvas.drawText("Branches: $branchText", margin, y, bodyPaint)
                y += 18f
            }
        }

        // Records Table
        y += 8f
        canvas.drawText("Activity Log for ${summary.date} (${summary.dayRecords.size} records)", margin, y, sectionPaint)
        y += 14f

        fun drawTableHeader() {
            fillPaint.color = lightBg
            canvas.drawRect(margin, y, pageWidth - margin, y + 20f, fillPaint)
            canvas.drawLine(margin, y + 20f, pageWidth - margin, y + 20f, strokePaint)
            canvas.drawText("Time", margin + 4f, y + 14f, boldBodyPaint)
            canvas.drawText("Customer / Phone", margin + 48f, y + 14f, boldBodyPaint)
            canvas.drawText("Company", margin + 215f, y + 14f, boldBodyPaint)
            canvas.drawText("Type / Status", margin + 325f, y + 14f, boldBodyPaint)
            canvas.drawText("Deal", pageWidth - margin - 72f, y + 14f, boldBodyPaint)
            y += 24f
        }

        drawTableHeader()

        if (summary.dayRecords.isEmpty()) {
            canvas.drawText("No CRM records logged on ${summary.date}.", margin + 4f, y + 14f, bodyPaint)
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
                val custLabel = buildString {
                    append(rec.customerName.ifBlank { "Unnamed" })
                    if (rec.phone.isNotBlank()) append(" (${rec.phone})")
                }.take(30)
                val compLabel = rec.company.take(18)
                val typeStatus = "${rec.callType.ifBlank { "Call" }} / ${rec.status}".take(24)
                val dealLabel = if (rec.dealValue > 0.0) FormatUtils.formatLkr(rec.dealValue) else "-"

                canvas.drawText(rec.time.ifBlank { "-" }, margin + 4f, y + 12f, bodyPaint)
                canvas.drawText(custLabel, margin + 48f, y + 12f, bodyPaint)
                canvas.drawText(compLabel, margin + 215f, y + 12f, bodyPaint)
                canvas.drawText(typeStatus, margin + 325f, y + 12f, bodyPaint)
                canvas.drawText(dealLabel, pageWidth - margin - 72f, y + 12f, bodyPaint)
                canvas.drawLine(margin, y + 17f, pageWidth - margin, y + 17f, strokePaint)
                y += 19f
            }
        }

        doc.finishPage(page)
        return doc
    }
}
