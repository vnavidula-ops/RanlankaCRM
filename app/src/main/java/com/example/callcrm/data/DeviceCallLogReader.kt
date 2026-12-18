package com.example.callcrm.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.CallLog
import android.provider.ContactsContract
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.example.callcrm.model.CallAttempt
import com.example.callcrm.model.CapturedCall
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.model.MemberNumber
import com.example.callcrm.util.FormatUtils

object DeviceCallLogReader {

    fun hasCallLogPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasContactsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasPhoneStatePermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun lookupContactName(context: Context, phone: String): String {
        if (phone.isBlank() || !hasContactsPermission(context)) return ""
        return runCatching {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phone)
            )
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0).orEmpty()
                } else ""
            } ?: ""
        }.getOrDefault("")
    }

    @SuppressLint("MissingPermission")
    private fun buildAccountIdToSimSlotMap(context: Context): Map<String, Int> {
        if (!hasPhoneStatePermission(context)) return emptyMap()
        return runCatching {
            val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
                ?: return@runCatching emptyMap()
            val list = subMgr.activeSubscriptionInfoList ?: return@runCatching emptyMap()
            val map = mutableMapOf<String, Int>()
            list.forEach { info ->
                val slot = info.simSlotIndex
                if (slot >= 0) {
                    map[info.subscriptionId.toString()] = slot
                    val icc = info.iccId?.trim().orEmpty()
                    if (icc.isNotEmpty()) {
                        map[icc] = slot
                        map[icc.lowercase()] = slot
                    }
                }
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun resolveSimSlot(accountId: String, slotMap: Map<String, Int>): Int {
        val clean = accountId.trim()
        if (clean.isEmpty()) return -1

        slotMap[clean]?.let { return it }
        slotMap[clean.lowercase()]?.let { return it }

        // Prefix/substring match against ICCIDs or subscription IDs
        val lower = clean.lowercase()
        for ((key, slot) in slotMap) {
            if (key.length >= 6 && (lower.contains(key.lowercase()) || key.lowercase().contains(lower))) {
                return slot
            }
        }

        // Common vendor heuristics for CallLog PHONE_ACCOUNT_ID
        return when {
            lower == "0" || lower.contains("sim1") || lower.contains("sim_1") ||
                lower.contains("slot0") || lower.contains("slot_0") || lower.contains("sub1") -> 0
            lower == "1" || lower.contains("sim2") || lower.contains("sim_2") ||
                lower.contains("slot1") || lower.contains("slot_1") || lower.contains("sub2") -> 1
            else -> -1
        }
    }

    fun simCompanyHintForSlot(simSlot: Int): String {
        return when (simSlot) {
            0 -> "CMG"
            1 -> "JE"
            else -> ""
        }
    }

    fun readLatestCall(
        context: Context,
        crmRecords: List<CrmRecord> = emptyList(),
        suggestedCallerNames: Map<String, String> = emptyMap()
    ): CapturedCall? {
        if (!hasCallLogPermission(context)) return null
        val slotMap = buildAccountIdToSimSlotMap(context)
        return runCatching {
            val projection = arrayOf(
                CallLog.Calls._ID,
                CallLog.Calls.NUMBER,
                CallLog.Calls.CACHED_NAME,
                CallLog.Calls.TYPE,
                CallLog.Calls.DURATION,
                CallLog.Calls.DATE,
                CallLog.Calls.PHONE_ACCOUNT_ID
            )
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val id = cursor.getString(0).orEmpty()
                val number = cursor.getString(1).orEmpty()
                val cachedName = cursor.getString(2).orEmpty()
                val typeInt = cursor.getInt(3)
                val durationSec = cursor.getLong(4)
                val dateMillis = cursor.getLong(5)
                val phoneAccountId = cursor.getString(6).orEmpty()

                val simSlot = resolveSimSlot(phoneAccountId, slotMap)
                val simHint = simCompanyHintForSlot(simSlot)
                val phoneKey = FormatUtils.normalizePhoneKey(number)
                val contactName = cachedName.ifBlank { lookupContactName(context, number) }
                val truecallerName = if (phoneKey.isNotEmpty()) suggestedCallerNames[phoneKey].orEmpty() else ""
                val crmName = if (phoneKey.isNotEmpty()) {
                    crmRecords.firstOrNull {
                        it.customerName.isNotBlank() && FormatUtils.normalizePhoneKey(it.phone) == phoneKey
                    }?.customerName.orEmpty()
                } else ""

                val resolvedName = FormatUtils.capitalizeWordsStart(
                    contactName.ifBlank { truecallerName.ifBlank { crmName } }
                )
                val resolvedNameSource = when {
                    contactName.isNotBlank() -> "Contact"
                    truecallerName.isNotBlank() -> "Truecaller"
                    crmName.isNotBlank() -> "CRM"
                    else -> ""
                }
                val source = if (contactName.isNotBlank()) "phone_contact" else "android"

                CapturedCall(
                    callLogId = id,
                    customerName = resolvedName,
                    phone = number,
                    direction = callTypeLabel(typeInt),
                    callDate = FormatUtils.formatDateFromMillis(dateMillis),
                    time = FormatUtils.formatTimeFromMillis(dateMillis),
                    callDuration = FormatUtils.formatDurationSeconds(durationSec),
                    simSlot = simSlot,
                    simCompanyHint = simHint,
                    source = source,
                    nameSource = resolvedNameSource
                )
            }
        }.getOrNull()
    }

    private data class RawCallRow(
        val id: String,
        val phone: String,
        val cachedName: String,
        val direction: String,
        val durationSec: Long,
        val timestampMillis: Long,
        val callDate: String,
        val time: String,
        val simSlot: Int,
        val simHint: String
    )

    fun readRecentCalls(
        context: Context,
        crmRecords: List<CrmRecord>,
        showAllLogs: Boolean = false,
        memberNumbers: List<MemberNumber> = emptyList(),
        suggestedCallerNames: Map<String, String> = emptyMap(),
        limit: Int = 250
    ): List<DeviceCallLogEntry> {
        if (!hasCallLogPermission(context)) return emptyList()

        val today = FormatUtils.todayDate()
        val slotMap = buildAccountIdToSimSlotMap(context)
        val memberKeys = memberNumbers
            .map { FormatUtils.normalizePhoneKey(it.phone) }
            .filter { it.isNotEmpty() }
            .toSet()

        val closedKeys = CrmRepository.regularPhoneKeys(crmRecords)
        val crmNamesByPhone = linkedMapOf<String, String>()
        for (rec in crmRecords) {
            val key = FormatUtils.normalizePhoneKey(rec.phone)
            if (key.isNotEmpty() && rec.customerName.isNotBlank() && key !in crmNamesByPhone) {
                crmNamesByPhone[key] = rec.customerName
            }
        }
        val crmByPhoneAndDate = crmRecords
            .mapNotNull { rec ->
                val key = FormatUtils.normalizePhoneKey(rec.phone)
                if (key.isEmpty()) null else "$key|${rec.callDate}"
            }
            .toSet()
        val crmAllPhoneKeys = crmRecords
            .map { FormatUtils.normalizePhoneKey(it.phone) }
            .filter { it.isNotEmpty() }
            .toSet()

        return runCatching {
            val rawRows = mutableListOf<RawCallRow>()
            val projection = arrayOf(
                CallLog.Calls._ID,
                CallLog.Calls.NUMBER,
                CallLog.Calls.CACHED_NAME,
                CallLog.Calls.TYPE,
                CallLog.Calls.DURATION,
                CallLog.Calls.DATE,
                CallLog.Calls.PHONE_ACCOUNT_ID
            )
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val maxRowsToScan = if (showAllLogs) limit * 2 else 400
                var scanned = 0
                while (cursor.moveToNext() && scanned < maxRowsToScan) {
                    scanned++
                    val id = cursor.getString(0).orEmpty()
                    val number = cursor.getString(1).orEmpty()
                    val cachedName = cursor.getString(2).orEmpty()
                    val typeInt = cursor.getInt(3)
                    val durationSec = cursor.getLong(4)
                    val dateMillis = cursor.getLong(5)
                    val phoneAccountId = cursor.getString(6).orEmpty()

                    val callDate = FormatUtils.formatDateFromMillis(dateMillis)
                    if (!showAllLogs && callDate != today) {
                        // Cursor is sorted DESC by date; once we move earlier than today, stop scanning.
                        if (callDate < today) break else continue
                    }

                    val phoneKey = FormatUtils.normalizePhoneKey(number)
                    if (phoneKey.isNotEmpty() && phoneKey in memberKeys) {
                        continue // Excluded internal member/staff number
                    }

                    val simSlot = resolveSimSlot(phoneAccountId, slotMap)
                    val simHint = simCompanyHintForSlot(simSlot)

                    rawRows.add(
                        RawCallRow(
                            id = id,
                            phone = number,
                            cachedName = cachedName,
                            direction = callTypeLabel(typeInt),
                            durationSec = durationSec,
                            timestampMillis = dateMillis,
                            callDate = callDate,
                            time = FormatUtils.formatTimeFromMillis(dateMillis),
                            simSlot = simSlot,
                            simHint = simHint
                        )
                    )
                }
            }

            // Group by normalized phone key (preserving newest-first order for last call)
            val grouped = linkedMapOf<String, MutableList<RawCallRow>>()
            for (row in rawRows) {
                val key = FormatUtils.normalizePhoneKey(row.phone).ifBlank { "id_${row.id}" }
                grouped.getOrPut(key) { mutableListOf() }.add(row)
            }

            val out = mutableListOf<DeviceCallLogEntry>()
            var contactLookupBudget = 30
            for ((phoneKey, attempts) in grouped) {
                if (out.size >= limit) break
                val lastCall = attempts.first() // newest call first -> LAST call direction & timestamp
                val longestDurationSec = attempts.maxOf { it.durationSec }
                val simAttempt = attempts.firstOrNull { it.simSlot >= 0 } ?: lastCall

                val cached = attempts.firstOrNull { it.cachedName.isNotBlank() }?.cachedName.orEmpty()
                val contactName = cached.ifBlank {
                    if (contactLookupBudget > 0) {
                        contactLookupBudget--
                        lookupContactName(context, lastCall.phone)
                    } else ""
                }
                val truecallerName = if (phoneKey.isNotEmpty()) suggestedCallerNames[phoneKey].orEmpty() else ""
                val crmName = if (phoneKey.isNotEmpty()) crmNamesByPhone[phoneKey].orEmpty() else ""

                val resolvedName = FormatUtils.capitalizeWordsStart(
                    contactName.ifBlank { truecallerName.ifBlank { crmName } }
                )
                val nameSource = when {
                    contactName.isNotBlank() -> "Contact"
                    truecallerName.isNotBlank() -> "Truecaller"
                    crmName.isNotBlank() -> "CRM"
                    else -> ""
                }

                val isClosed = phoneKey in closedKeys
                val savedOnCallDate = lastCall.callDate.isNotBlank() && "$phoneKey|${lastCall.callDate}" in crmByPhoneAndDate
                val hasPriorCrmHistory = phoneKey in crmAllPhoneKeys
                val isRegularCaller = !isClosed && hasPriorCrmHistory

                out.add(
                    DeviceCallLogEntry(
                        id = lastCall.id,
                        name = resolvedName,
                        phone = lastCall.phone,
                        direction = lastCall.direction, // LAST call's direction
                        durationText = FormatUtils.formatDurationSeconds(longestDurationSec), // LONGEST call duration
                        durationSeconds = longestDurationSec,
                        timestampMillis = lastCall.timestampMillis,
                        callDate = lastCall.callDate,
                        time = lastCall.time,
                        callCount = attempts.size,
                        calls = attempts.map { row ->
                            CallAttempt(
                                id = row.id,
                                direction = row.direction,
                                durationText = FormatUtils.formatDurationSeconds(row.durationSec),
                                durationSeconds = row.durationSec,
                                timestampMillis = row.timestampMillis,
                                callDate = row.callDate,
                                time = row.time,
                                simSlot = row.simSlot,
                                simCompanyHint = row.simHint
                            )
                        },
                        simSlot = simAttempt.simSlot,
                        simCompanyHint = simAttempt.simHint,
                        nameSource = nameSource,
                        isInCrm = savedOnCallDate,
                        isSavedOnCallDate = savedOnCallDate,
                        isClosedCustomer = isClosed,
                        isRegularCustomer = isClosed,
                        isRegularCaller = isRegularCaller
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun callTypeLabel(typeInt: Int): String {
        return when (typeInt) {
            CallLog.Calls.INCOMING_TYPE -> "Incoming"
            CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
            CallLog.Calls.MISSED_TYPE -> "Missed"
            CallLog.Calls.REJECTED_TYPE -> "Rejected"
            CallLog.Calls.VOICEMAIL_TYPE -> "Voicemail"
            CallLog.Calls.BLOCKED_TYPE -> "Blocked"
            else -> "Call"
        }
    }
}
