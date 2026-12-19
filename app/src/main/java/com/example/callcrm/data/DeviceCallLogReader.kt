package com.example.callcrm.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.example.callcrm.model.AppSettingsState
import com.example.callcrm.model.CallAttempt
import com.example.callcrm.model.CapturedCall
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.model.MemberNumber
import com.example.callcrm.model.VoipCallLogEntry
import com.example.callcrm.util.FormatUtils
import kotlin.math.abs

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

    fun cleanCallNumber(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return trimmed
            .removePrefix("sip:")
            .removePrefix("tel:")
            .substringBefore("@")
            .trim()
    }

    fun lookupContactName(context: Context, phone: String): String {
        val cleaned = cleanCallNumber(phone)
        if (cleaned.isBlank() || !hasContactsPermission(context)) return ""
        return runCatching {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(cleaned)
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

    fun lookupPhoneByName(context: Context, name: String): String {
        val cleanName = name.trim()
        if (cleanName.length < 2 || !hasContactsPermission(context)) return ""
        return runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$cleanName%"),
                null
            )?.use { cursor ->
                var fallback = ""
                while (cursor.moveToNext()) {
                    val disp = cursor.getString(0).orEmpty().trim()
                    val num = cleanCallNumber(cursor.getString(1).orEmpty())
                    if (num.isNotBlank()) {
                        if (disp.equals(cleanName, ignoreCase = true)) {
                            return@use num
                        }
                        if (fallback.isBlank()) fallback = num
                    }
                }
                fallback
            }.orEmpty()
        }.getOrDefault("")
    }

    fun readMostRecentPhoneWithinWindow(context: Context, maxAgeMillis: Long = 30_000L): String {
        if (!hasCallLogPermission(context)) return ""
        val now = System.currentTimeMillis()
        return runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.DATE),
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val number = cleanCallNumber(cursor.getString(0).orEmpty())
                    val dateMillis = cursor.getLong(1)
                    if (number.isNotBlank() && (now - dateMillis) in 0L..maxAgeMillis) {
                        number
                    } else ""
                } else ""
            }.orEmpty()
        }.getOrDefault("")
    }

    @SuppressLint("MissingPermission")
    fun getActiveSimLabels(context: Context): Map<Int, String> {
        if (!hasPhoneStatePermission(context)) return emptyMap()
        return runCatching {
            val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
                ?: return@runCatching emptyMap()
            val list = subMgr.activeSubscriptionInfoList ?: return@runCatching emptyMap()
            val labels = linkedMapOf<Int, String>()
            list.forEach { info ->
                val slot = info.simSlotIndex
                if (slot >= 0) {
                    val label = info.displayName?.toString()?.trim().orEmpty()
                        .ifBlank { info.carrierName?.toString()?.trim().orEmpty() }
                    if (label.isNotBlank()) {
                        labels[slot] = label
                    }
                }
            }
            labels
        }.getOrDefault(emptyMap())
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

    fun detectCallSource(
        phoneAccountComponent: String,
        phoneAccountId: String,
        rawNumber: String
    ): String {
        val combined = "$phoneAccountComponent $phoneAccountId $rawNumber".lowercase()
        return when {
            combined.contains("whatsapp") -> "WhatsApp"
            combined.contains("tcx") || combined.contains("3cx") -> "3CX"
            else -> ""
        }
    }

    fun isSimSlotEnabled(
        simSlot: Int,
        sim1Enabled: Boolean = true,
        sim2Enabled: Boolean = true
    ): Boolean {
        return when (simSlot) {
            0 -> sim1Enabled
            1 -> sim2Enabled
            else -> true
        }
    }

    fun simCompanyHintForSlot(
        simSlot: Int,
        callSource: String = "",
        sim1Company: String = AppSettingsState.DEFAULT_SIM1_COMPANY,
        sim2Company: String = AppSettingsState.DEFAULT_SIM2_COMPANY
    ): String {
        if (callSource.equals("3CX", ignoreCase = true)) return "3CX"
        val raw = when (simSlot) {
            0 -> sim1Company
            1 -> sim2Company
            else -> return ""
        }.trim()
        if (raw.isEmpty()) return ""
        return FormatUtils.extractCompanyCode(raw)
    }

    fun readLatestCall(
        context: Context,
        crmRecords: List<CrmRecord> = emptyList(),
        suggestedCallerNames: Map<String, String> = emptyMap(),
        sim1Enabled: Boolean = true,
        sim2Enabled: Boolean = true,
        sim1Company: String = AppSettingsState.DEFAULT_SIM1_COMPANY,
        sim2Company: String = AppSettingsState.DEFAULT_SIM2_COMPANY
    ): CapturedCall? {
        if (!hasCallLogPermission(context)) return null
        val today = FormatUtils.todayDate()
        val slotMap = buildAccountIdToSimSlotMap(context)
        return runCatching {
            val projection = arrayOf(
                CallLog.Calls._ID,
                CallLog.Calls.NUMBER,
                CallLog.Calls.CACHED_NAME,
                CallLog.Calls.TYPE,
                CallLog.Calls.DURATION,
                CallLog.Calls.DATE,
                CallLog.Calls.PHONE_ACCOUNT_ID,
                CallLog.Calls.PHONE_ACCOUNT_COMPONENT_NAME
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
                val rawNumber = cursor.getString(1).orEmpty()
                val number = cleanCallNumber(rawNumber)
                val cachedName = cursor.getString(2).orEmpty()
                val typeInt = cursor.getInt(3)
                val latestDurSec = cursor.getLong(4)
                val dateMillis = cursor.getLong(5)
                val phoneAccountId = cursor.getString(6).orEmpty()
                val phoneAccountComp = cursor.getString(7).orEmpty()

                val callSource = detectCallSource(phoneAccountComp, phoneAccountId, rawNumber)
                val simSlot = if (callSource.isBlank()) resolveSimSlot(phoneAccountId, slotMap) else -1
                val simHint = simCompanyHintForSlot(simSlot, callSource, sim1Company, sim2Company)
                val phoneKey = FormatUtils.normalizePhoneKey(number)
                val callDate = FormatUtils.formatDateFromMillis(dateMillis)

                // Collect today's attempts for this same number to calculate today's total duration sum
                val todayAttempts = mutableListOf<CallAttempt>()
                if (callDate == today) {
                    todayAttempts.add(
                        CallAttempt(
                            id = id,
                            direction = callTypeLabel(typeInt),
                            durationText = FormatUtils.formatDurationSeconds(latestDurSec),
                            durationSeconds = latestDurSec,
                            timestampMillis = dateMillis,
                            callDate = callDate,
                            time = FormatUtils.formatTimeFromMillis(dateMillis),
                            simSlot = simSlot,
                            simCompanyHint = simHint,
                            callSource = callSource
                        )
                    )
                    var scanned = 1
                    while (cursor.moveToNext() && scanned < 200 && phoneKey.isNotEmpty()) {
                        scanned++
                        val rDateMillis = cursor.getLong(5)
                        val rCallDate = FormatUtils.formatDateFromMillis(rDateMillis)
                        if (rCallDate < today) break
                        if (rCallDate != today) continue
                        val rNum = cleanCallNumber(cursor.getString(1).orEmpty())
                        if (FormatUtils.normalizePhoneKey(rNum) == phoneKey) {
                            val rId = cursor.getString(0).orEmpty()
                            val rType = cursor.getInt(3)
                            val rDur = cursor.getLong(4)
                            val rAccId = cursor.getString(6).orEmpty()
                            val rAccComp = cursor.getString(7).orEmpty()
                            val rSource = detectCallSource(rAccComp, rAccId, cursor.getString(1).orEmpty())
                            val rSlot = if (rSource.isBlank()) resolveSimSlot(rAccId, slotMap) else -1
                            if (rSource.isBlank() && !isSimSlotEnabled(rSlot, sim1Enabled, sim2Enabled)) {
                                continue
                            }
                            todayAttempts.add(
                                CallAttempt(
                                    id = rId,
                                    direction = callTypeLabel(rType),
                                    durationText = FormatUtils.formatDurationSeconds(rDur),
                                    durationSeconds = rDur,
                                    timestampMillis = rDateMillis,
                                    callDate = rCallDate,
                                    time = FormatUtils.formatTimeFromMillis(rDateMillis),
                                    simSlot = rSlot,
                                    simCompanyHint = simCompanyHintForSlot(rSlot, rSource, sim1Company, sim2Company),
                                    callSource = rSource
                                )
                            )
                        }
                    }
                }

                val todayDurationSum = if (callDate == today && todayAttempts.isNotEmpty()) {
                    todayAttempts.sumOf { it.durationSeconds }
                } else {
                    0L
                }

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
                    callSource.isNotBlank() && resolvedName.isNotBlank() -> callSource
                    else -> ""
                }
                val source = if (contactName.isNotBlank()) "phone_contact" else "android"

                CapturedCall(
                    callLogId = id,
                    customerName = resolvedName,
                    phone = number,
                    direction = callTypeLabel(typeInt),
                    callDate = callDate,
                    time = FormatUtils.formatTimeFromMillis(dateMillis),
                    callDuration = FormatUtils.formatDurationSeconds(todayDurationSum),
                    simSlot = simSlot,
                    simCompanyHint = simHint,
                    source = source,
                    nameSource = resolvedNameSource,
                    callSource = callSource,
                    calls = todayAttempts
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
        val simHint: String,
        val callSource: String = ""
    )

    fun readRecentCalls(
        context: Context,
        crmRecords: List<CrmRecord>,
        showAllLogs: Boolean = false,
        memberNumbers: List<MemberNumber> = emptyList(),
        suggestedCallerNames: Map<String, String> = emptyMap(),
        voipCalls: List<VoipCallLogEntry> = emptyList(),
        pendingRecordIds: Set<String> = emptySet(),
        sim1Enabled: Boolean = true,
        sim2Enabled: Boolean = true,
        sim1Company: String = AppSettingsState.DEFAULT_SIM1_COMPANY,
        sim2Company: String = AppSettingsState.DEFAULT_SIM2_COMPANY,
        limit: Int = 250
    ): List<DeviceCallLogEntry> {
        val hasLogPerm = hasCallLogPermission(context)
        if (!hasLogPerm && voipCalls.isEmpty()) return emptyList()

        val today = FormatUtils.todayDate()
        val slotMap = buildAccountIdToSimSlotMap(context)
        val memberKeys = memberNumbers
            .map { FormatUtils.normalizePhoneKey(it.phone) }
            .filter { it.isNotEmpty() }
            .toSet()

        val regularCustomerKeys = CrmRepository.regularPhoneKeys(crmRecords)
        val newCustomerKeys = CrmRepository.newCustomerPhoneKeys(crmRecords)
        val crmNamesByPhone = linkedMapOf<String, String>()
        val crmPhoneByName = linkedMapOf<String, String>()
        for (rec in crmRecords) {
            val key = FormatUtils.normalizePhoneKey(rec.phone)
            if (key.isNotEmpty() && rec.customerName.isNotBlank()) {
                if (key !in crmNamesByPhone) crmNamesByPhone[key] = rec.customerName
                val nameLower = rec.customerName.trim().lowercase()
                if (nameLower !in crmPhoneByName) crmPhoneByName[nameLower] = key
            }
        }
        val crmByPhoneAndDate = crmRecords
            .mapNotNull { rec ->
                val key = FormatUtils.normalizePhoneKey(rec.phone)
                val dateIso = CrmRepository.recordCallDateIso(rec)
                if (key.length < 7 || dateIso.isEmpty()) null else "$key|$dateIso"
            }
            .toSet()
        val distinctCrmRecords = crmRecords.distinctBy {
            it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" }
        }

        return runCatching {
            val rawRows = mutableListOf<RawCallRow>()

            if (hasLogPerm) {
                val projection = arrayOf(
                    CallLog.Calls._ID,
                    CallLog.Calls.NUMBER,
                    CallLog.Calls.CACHED_NAME,
                    CallLog.Calls.TYPE,
                    CallLog.Calls.DURATION,
                    CallLog.Calls.DATE,
                    CallLog.Calls.PHONE_ACCOUNT_ID,
                    CallLog.Calls.PHONE_ACCOUNT_COMPONENT_NAME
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
                        val rawNumber = cursor.getString(1).orEmpty()
                        val number = cleanCallNumber(rawNumber)
                        val cachedName = cursor.getString(2).orEmpty()
                        val typeInt = cursor.getInt(3)
                        val durationSec = cursor.getLong(4)
                        val dateMillis = cursor.getLong(5)
                        val phoneAccountId = cursor.getString(6).orEmpty()
                        val phoneAccountComp = cursor.getString(7).orEmpty()

                        val callDate = FormatUtils.formatDateFromMillis(dateMillis)
                        if (!showAllLogs && callDate != today) {
                            if (callDate < today) break else continue
                        }

                        val phoneKey = FormatUtils.normalizePhoneKey(number)
                        if (phoneKey.isNotEmpty() && phoneKey in memberKeys) {
                            continue
                        }

                        val callSource = detectCallSource(phoneAccountComp, phoneAccountId, rawNumber)
                        val simSlot = if (callSource.isBlank()) resolveSimSlot(phoneAccountId, slotMap) else -1
                        if (callSource.isBlank() && !isSimSlotEnabled(simSlot, sim1Enabled, sim2Enabled)) {
                            continue
                        }
                        val simHint = simCompanyHintForSlot(simSlot, callSource, sim1Company, sim2Company)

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
                                simHint = simHint,
                                callSource = callSource
                            )
                        )
                    }
                }
            }

            // Merge captured WhatsApp & 3CX VoIP calls from notification listener
            for (voip in voipCalls) {
                val effectiveDate = voip.callDate.ifBlank { FormatUtils.formatDateFromMillis(voip.timestampMillis) }
                if (!showAllLogs && effectiveDate != today) continue

                val cleanVoipPhone = cleanCallNumber(voip.phone)
                val voipPhoneKey = FormatUtils.normalizePhoneKey(cleanVoipPhone)
                if (voipPhoneKey.isNotEmpty() && voipPhoneKey in memberKeys) continue

                val alreadyInSystemLog = rawRows.any { sys ->
                    abs(sys.timestampMillis - voip.timestampMillis) <= 60_000L &&
                        ((voipPhoneKey.isNotEmpty() && FormatUtils.normalizePhoneKey(sys.phone) == voipPhoneKey) ||
                            (voip.name.isNotBlank() && sys.cachedName.equals(voip.name, ignoreCase = true) &&
                                sys.callSource.equals(voip.appSource, ignoreCase = true)))
                }
                if (alreadyInSystemLog) continue

                rawRows.add(
                    RawCallRow(
                        id = voip.id,
                        phone = cleanVoipPhone,
                        cachedName = voip.name,
                        direction = voip.direction.ifBlank { "Incoming" },
                        durationSec = voip.durationSeconds,
                        timestampMillis = voip.timestampMillis,
                        callDate = effectiveDate,
                        time = voip.time.ifBlank { FormatUtils.formatTimeFromMillis(voip.timestampMillis) },
                        simSlot = -1,
                        simHint = if (voip.appSource.equals("3CX", ignoreCase = true)) "3CX" else "",
                        callSource = voip.appSource
                    )
                )
            }

            rawRows.sortByDescending { it.timestampMillis }

            // Build name -> phoneKey index from rows that have phone numbers so VoIP name-only rows merge cleanly
            val rowPhoneByName = linkedMapOf<String, String>()
            for (row in rawRows) {
                val pKey = FormatUtils.normalizePhoneKey(row.phone)
                val nLower = row.cachedName.trim().lowercase()
                if (pKey.length >= 7 && nLower.isNotBlank() && nLower !in rowPhoneByName) {
                    rowPhoneByName[nLower] = pKey
                }
            }

            // Group by normalized phone key (or resolved/cleaned name key so same customer never splits 2-3x)
            val grouped = linkedMapOf<String, MutableList<RawCallRow>>()
            for (row in rawRows) {
                val normPhone = FormatUtils.normalizePhoneKey(row.phone)
                val cleanNameLower = row.cachedName.trim().lowercase()
                val resolvedPhoneKey = when {
                    normPhone.isNotEmpty() -> normPhone
                    cleanNameLower.isNotBlank() ->
                        rowPhoneByName[cleanNameLower] ?: crmPhoneByName[cleanNameLower].orEmpty()
                    else -> ""
                }
                val key = when {
                    resolvedPhoneKey.isNotEmpty() -> resolvedPhoneKey
                    cleanNameLower.isNotBlank() -> "name_$cleanNameLower"
                    else -> "id_${row.id}"
                }
                grouped.getOrPut(key) { mutableListOf() }.add(row)
            }

            val out = mutableListOf<DeviceCallLogEntry>()
            var contactLookupBudget = 30
            for ((_, attempts) in grouped) {
                if (out.size >= limit) break
                val lastCall = attempts.first() // newest call first -> LAST call direction & timestamp
                val bestPhone = attempts.firstOrNull { FormatUtils.normalizePhoneKey(it.phone).isNotEmpty() }?.phone
                    ?: lastCall.phone
                val phoneKey = FormatUtils.normalizePhoneKey(bestPhone)

                // TODAY ONLY duration sum for this phone number / customer
                val todayDurationSumSec = attempts
                    .filter { it.callDate == today }
                    .sumOf { it.durationSec }

                val simAttempt = attempts.firstOrNull { it.simSlot >= 0 || it.simHint.isNotBlank() } ?: lastCall
                val effectiveSource = lastCall.callSource.ifBlank {
                    attempts.firstOrNull { it.callSource.isNotBlank() }?.callSource.orEmpty()
                }

                val cached = attempts.firstOrNull { it.cachedName.isNotBlank() }?.cachedName.orEmpty()
                val contactName = cached.ifBlank {
                    if (bestPhone.isNotBlank() && contactLookupBudget > 0) {
                        contactLookupBudget--
                        lookupContactName(context, bestPhone)
                    } else ""
                }
                val truecallerName = if (phoneKey.isNotEmpty()) suggestedCallerNames[phoneKey].orEmpty() else ""
                val crmName = if (phoneKey.isNotEmpty()) crmNamesByPhone[phoneKey].orEmpty() else ""

                val resolvedName = FormatUtils.capitalizeWordsStart(
                    contactName.ifBlank { truecallerName.ifBlank { crmName } }
                )
                val nameSource = when {
                    effectiveSource.isNotBlank() && cached.isNotBlank() -> effectiveSource
                    contactName.isNotBlank() -> "Contact"
                    truecallerName.isNotBlank() -> "Truecaller"
                    crmName.isNotBlank() -> "CRM"
                    else -> ""
                }

                val isRegularCustomer = phoneKey.length >= 7 && phoneKey in regularCustomerKeys
                val isNewCustomer = phoneKey.length >= 7 && phoneKey in newCustomerKeys
                val isClosed = isRegularCustomer || isNewCustomer
                val lastCallDateIso = FormatUtils.normalizeIsoDate(lastCall.callDate)
                val matchingCrm = if (phoneKey.length >= 7) {
                    distinctCrmRecords.filter { FormatUtils.normalizePhoneKey(it.phone) == phoneKey }
                } else if (resolvedName.isNotBlank()) {
                    distinctCrmRecords.filter { it.customerName.equals(resolvedName, ignoreCase = true) }
                } else emptyList()

                val todayMatchingCrm = if (lastCallDateIso.isNotBlank()) {
                    matchingCrm.filter { CrmRepository.recordCallDateIso(it) == lastCallDateIso }
                } else emptyList()

                val savedOnCallDate = if (phoneKey.length >= 7) {
                    lastCallDateIso.isNotBlank() && "$phoneKey|$lastCallDateIso" in crmByPhoneAndDate
                } else {
                    todayMatchingCrm.isNotEmpty()
                }
                val isPendingSync = savedOnCallDate && todayMatchingCrm.any { it.id in pendingRecordIds }

                val matchingDates = if (phoneKey.length >= 7) {
                    matchingCrm
                        .mapNotNull { CrmRepository.recordCallDateIso(it).takeIf { d -> d.length == 10 } }
                        .distinct()
                } else emptyList()
                val hasPriorHistory = (lastCallDateIso.length == 10 && matchingDates.any { it < lastCallDateIso }) ||
                    matchingDates.size >= 2
                val isRegularCaller = !isClosed && hasPriorHistory

                out.add(
                    DeviceCallLogEntry(
                        id = lastCall.id,
                        name = resolvedName,
                        phone = bestPhone,
                        direction = lastCall.direction,
                        durationText = FormatUtils.formatDurationSeconds(todayDurationSumSec),
                        durationSeconds = todayDurationSumSec,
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
                                simCompanyHint = row.simHint,
                                callSource = row.callSource
                            )
                        },
                        simSlot = simAttempt.simSlot,
                        simCompanyHint = simAttempt.simHint,
                        nameSource = nameSource,
                        callSource = effectiveSource,
                        isInCrm = savedOnCallDate,
                        isSavedOnCallDate = savedOnCallDate,
                        isPendingSync = isPendingSync,
                        isClosedCustomer = isClosed,
                        isNewCustomer = isNewCustomer,
                        isRegularCustomer = isRegularCustomer,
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
