package com.example.callcrm.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.callcrm.model.CrmRecord
import java.io.File
import java.io.FileOutputStream

object SummaryCsvExporter {

    data class CsvExportResult(
        val fileName: String,
        val shareUri: Uri?,
        val savedToDownloads: Boolean
    )

    private fun csvEscape(value: String): String {
        val clean = value.replace("\r", " ").replace("\n", " ")
        return if (clean.contains(',') || clean.contains('"')) {
            "\"${clean.replace("\"", "\"\"")}\""
        } else {
            clean
        }
    }

    fun exportRecordsCsv(
        context: Context,
        records: List<CrmRecord>,
        fileNamePrefix: String = "RanLanka_CRM_Export"
    ): Result<CsvExportResult> {
        val sb = StringBuilder()
        sb.appendLine(
            listOf(
                "Date", "Time", "Customer Name", "Phone", "Company",
                "Showroom/Branch", "Call Type", "Status", "Lead Source",
                "First Source", "Deal Value (LKR)", "Weight (g)", "NIC",
                "Location", "Duration", "Follow-Up Done", "Details Shared", "Notes"
            ).joinToString(",")
        )
        for (rec in records) {
            sb.appendLine(
                listOf(
                    rec.callDate,
                    rec.time,
                    rec.customerName,
                    rec.phone,
                    rec.company,
                    rec.showroom.ifBlank { rec.branch },
                    rec.callType,
                    rec.status,
                    rec.customValues[CustomerMetaKeys.LEAD_SOURCE].orEmpty(),
                    rec.customValues[CustomerMetaKeys.FIRST_LEAD_SOURCE].orEmpty(),
                    if (rec.dealValue > 0) rec.dealValue.toString() else "",
                    if (rec.weightGrams > 0) rec.weightGrams.toString() else "",
                    rec.nic,
                    rec.location,
                    rec.callDuration,
                    if (rec.followUpDone) "Yes" else "No",
                    if (rec.detailsShared) "Yes" else "No",
                    rec.note
                ).joinToString(",") { csvEscape(it) }
            )
        }
        return saveAndPrepareCsv(context, "${fileNamePrefix}_${FormatUtils.todayDate()}.csv", sb.toString())
    }

    fun exportLeadSourceCsv(
        context: Context,
        analytics: LeadSourceAnalytics,
        startDate: String,
        endDate: String
    ): Result<CsvExportResult> {
        val mode = if (analytics.newCustomersOnly) "NewCustomers" else "AllCalls"
        val sb = StringBuilder()
        sb.appendLine("Lead Source,Count,Percentage (%),Top Source,Mode,Start Date,End Date")
        for (row in analytics.rows) {
            sb.appendLine(
                listOf(
                    row.source,
                    row.count.toString(),
                    row.percentInt.toString(),
                    if (row.isTop) "Yes" else "No",
                    mode,
                    startDate,
                    endDate
                ).joinToString(",") { csvEscape(it) }
            )
        }
        return saveAndPrepareCsv(
            context,
            "RanLanka_LeadSources_${mode}_${startDate}_to_${endDate}.csv",
            sb.toString()
        )
    }

    fun exportMultiCompanyCsv(
        context: Context,
        profiles: List<CustomerProfile>,
        startDate: String,
        endDate: String
    ): Result<CsvExportResult> {
        val sb = StringBuilder()
        sb.appendLine(
            "Customer Name,Primary Phone,Alt Phones,Companies Contacted,Company Count,First Contact,Last Contact,First Source,Closed Deals,Total Value (LKR)"
        )
        for (p in profiles) {
            sb.appendLine(
                listOf(
                    p.primaryName,
                    p.primaryPhone,
                    p.altPhones.joinToString(" | "),
                    p.contactedCompanies.joinToString(" | "),
                    p.contactedCompanies.size.toString(),
                    p.firstContactDate,
                    p.lastContactDate,
                    p.firstSource,
                    p.closedCount.toString(),
                    if (p.totalDealValue > 0) p.totalDealValue.toString() else "0"
                ).joinToString(",") { csvEscape(it) }
            )
        }
        return saveAndPrepareCsv(
            context,
            "RanLanka_MultiCompany_${startDate}_to_${endDate}.csv",
            sb.toString()
        )
    }

    private fun saveAndPrepareCsv(
        context: Context,
        fileName: String,
        content: String
    ): Result<CsvExportResult> = runCatching {
        val bytes = content.toByteArray(Charsets.UTF_8)
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val cacheFile = File(exportDir, fileName)
        FileOutputStream(cacheFile).use { it.write(bytes) }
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
                    put(MediaStore.Downloads.MIME_TYPE, "text/csv")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val downloadUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (downloadUri != null) {
                    resolver.openOutputStream(downloadUri)?.use { it.write(bytes) }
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
                    FileOutputStream(File(dlDir, fileName)).use { it.write(bytes) }
                    savedDownload = true
                }
            }
        }
        CsvExportResult(fileName, shareUri, savedDownload)
    }

    fun launchShareCsv(context: Context, shareUri: Uri, fileName: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, fileName.removeSuffix(".csv"))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share CSV Report").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }
}
