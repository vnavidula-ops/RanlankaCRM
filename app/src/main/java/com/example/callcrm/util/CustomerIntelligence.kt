package com.example.callcrm.util

import com.example.callcrm.data.CrmRepository
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.LeadSourceItem
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Metadata keys stored safely inside CrmRecord.customValues so existing Firestore
 * web CRM fields (including CrmRecord.source) and rawFieldsJson remain 100% intact.
 */
object CustomerMetaKeys {
    const val LEAD_SOURCE = "leadSource"
    const val FIRST_LEAD_SOURCE = "firstLeadSource"
    const val LAST_LEAD_SOURCE = "lastLeadSource"
    const val REFERRED_BY = "referredBy"
    const val LEAD_SOURCE_OTHER = "leadSourceOther"
    const val ALT_PHONES = "altPhones"
    const val RECORDING_URI = "recordingUri"
    const val RECORDING_DURATION_MS = "recordingDurationMs"
    const val RECORDING_NAME = "recordingName"
    const val RECORDING_STORAGE_BUCKET = "recordingStorageBucket"
    const val RECORDING_STORAGE_PATH = "recordingStoragePath"
    const val RECORDING_UPLOADED_REMOTE = "recordingUploadedRemote"
    const val RECORDING_MIME_TYPE = "recordingMimeType"
    const val RECORDING_SIZE_BYTES = "recordingSizeBytes"
    const val UNLABELLED = "unlabelled"
    const val MERGED_INTO = "mergedIntoRecordId"
    const val MERGED_NOTES = "mergedNotes"
    const val CUSTOMER_KEY = "customerKey"
}

object DefaultLeadSources {
    const val SINHALA_PROMPT = "අපිව දැනගත්තේ කොහෙන්ද?"
    const val UNKNOWN = "Unknown"

    val defaultItems: List<LeadSourceItem> = listOf(
        LeadSourceItem("facebook", "Facebook", enabled = true, order = 0),
        LeadSourceItem("google_search", "Google Search", enabled = true, order = 1),
        LeadSourceItem("google_maps", "Google Maps", enabled = true, order = 2),
        LeadSourceItem("tiktok", "TikTok", enabled = true, order = 3),
        LeadSourceItem("instagram", "Instagram", enabled = true, order = 4),
        LeadSourceItem("youtube", "YouTube", enabled = true, order = 5),
        LeadSourceItem("whatsapp", "WhatsApp", enabled = true, order = 6),
        LeadSourceItem("referral", "Friend / Referral", enabled = true, order = 7),
        LeadSourceItem("existing_customer", "Existing customer", enabled = true, order = 8),
        LeadSourceItem("newspaper", "Newspaper / Ad", enabled = true, order = 9),
        LeadSourceItem("signboard", "Signboard / Passing by", enabled = true, order = 10),
        LeadSourceItem("leaflet", "Leaflet / Flyer", enabled = true, order = 11),
        LeadSourceItem("other", "Other", enabled = true, order = 12)
    )
}

data class CustomerProfile(
    val phoneKey: String,
    val primaryName: String,
    val primaryPhone: String,
    val altPhones: Set<String> = emptySet(),
    val firstContactDate: String = "",
    val lastContactDate: String = "",
    val contactedCompanies: List<String> = emptyList(),
    val companiesContactedToday: List<String> = emptyList(),
    val companiesContactedYesterday: List<String> = emptyList(),
    val firstSource: String = DefaultLeadSources.UNKNOWN,
    val lastSource: String = DefaultLeadSources.UNKNOWN,
    val closedCount: Int = 0,
    val totalDealValue: Double = 0.0,
    val hasPendingFollowUp: Boolean = false,
    val lastInteraction: CrmRecord? = null,
    val records: List<CrmRecord> = emptyList()
) {
    val multiCompanyToday: Boolean
        get() = companiesContactedToday.size >= 2

    val multiCompanyAnyDay: Boolean
        get() = contactedCompanies.size >= 2

    val isRegularCustomer: Boolean
        get() = closedCount >= 2 || records.any { it.manualRegular }

    val isPreviousBuyer: Boolean
        get() = closedCount >= 1

    val isRegularCaller: Boolean
        get() = records.mapNotNull { CrmRepository.recordCallDateIso(it).takeIf { d -> d.length == 10 } }
            .distinct().size >= 2
}

data class SoftNameCandidate(
    val profile: CustomerProfile,
    val similarity: Double
)

enum class IncomingCallerCategory {
    NEW_CALLER,
    PREVIOUS_CALLER,
    BUSINESS_CUSTOMER,
    REGULAR_BUYER
}

data class IncomingCallerSummary(
    val category: IncomingCallerCategory,
    val badgeLabel: String,
    val relationshipLine: String,
    val lastReasonLine: String,
    val lastNoteSnippet: String,
    val appointmentLine: String,
    val alerts: List<String>
)

data class LeadSourceBreakdownRow(
    val source: String,
    val count: Int,
    val percentInt: Int,
    val exactPercent: Double,
    val isTop: Boolean,
    val sampleRecords: List<CrmRecord>
)

data class LeadSourceAnalytics(
    val totalCount: Int,
    val newCustomersOnly: Boolean,
    val rows: List<LeadSourceBreakdownRow>,
    val multiCompanyCustomerCount: Int,
    val totalUniqueCustomers: Int,
    val multiCompanyPercentInt: Int
)

data class DuplicateGroup(
    val phoneKey: String,
    val keepRecord: CrmRecord,
    val duplicateRecords: List<CrmRecord>,
    val combinedNotes: String,
    val altPhones: Set<String>
)

object CustomerIntelligence {

    fun parseAltPhones(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(',', ';', '|')
            .map { it.trim() }
            .filter { FormatUtils.normalizePhoneKey(it).length >= 7 }
            .toCollection(LinkedHashSet())
    }

    fun formatAltPhones(phones: Collection<String>): String {
        return phones
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { FormatUtils.normalizePhoneKey(it).ifBlank { it } }
            .joinToString(", ")
    }

    fun buildAltPhoneToPrimaryKeyMap(records: List<CrmRecord>): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val oldestFirst = records.sortedWith(recordChronologicalComparator())
        for (rec in oldestFirst) {
            val primaryKey = FormatUtils.normalizePhoneKey(rec.phone)
            if (primaryKey.length < 7) continue
            map.putIfAbsent(primaryKey, primaryKey)
            val alts = parseAltPhones(rec.customValues[CustomerMetaKeys.ALT_PHONES])
            for (alt in alts) {
                val altKey = FormatUtils.normalizePhoneKey(alt)
                if (altKey.length >= 7 && altKey != primaryKey) {
                    map.putIfAbsent(altKey, primaryKey)
                }
            }
        }
        return map
    }

    fun canonicalCustomerKey(
        record: CrmRecord,
        altPhoneMap: Map<String, String> = emptyMap()
    ): String {
        val rawKey = FormatUtils.normalizePhoneKey(record.phone)
        if (rawKey.length >= 7) {
            return altPhoneMap[rawKey] ?: rawKey
        }
        val cleanName = record.customerName.trim().lowercase()
        return if (cleanName.isNotBlank()) "n_$cleanName" else "id_${record.id}"
    }

    fun recordChronologicalComparator(): Comparator<CrmRecord> {
        return compareBy<CrmRecord>(
            { CrmRepository.recordCallDateIso(it).ifBlank { "9999-99-99" } },
            { it.createdAtMs.takeIf { ms -> ms > 0L } ?: Long.MAX_VALUE },
            { it.time.ifBlank { "23:59" } },
            { it.id }
        )
    }

    fun buildProfiles(
        records: List<CrmRecord>,
        today: String = FormatUtils.todayDate()
    ): List<CustomerProfile> {
        val active = records
            .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
            .filter { it.customValues[CustomerMetaKeys.MERGED_INTO].isNullOrBlank() }

        val altMap = buildAltPhoneToPrimaryKeyMap(active)
        val yesterday = FormatUtils.shiftDate(today, -1)

        return active
            .groupBy { canonicalCustomerKey(it, altMap) }
            .entries
            .map { (key, group) ->
                val chrono = group.sortedWith(recordChronologicalComparator())
                val newestFirst = chrono.reversed()
                val primaryName = newestFirst.firstOrNull { it.customerName.isNotBlank() }?.customerName.orEmpty()
                val primaryPhone = chrono.firstOrNull { it.phone.isNotBlank() }?.phone.orEmpty()
                val allAltPhones = linkedSetOf<String>()
                for (r in group) {
                    val rKey = FormatUtils.normalizePhoneKey(r.phone)
                    if (rKey.length >= 7 && rKey != key && r.phone.isNotBlank()) {
                        allAltPhones.add(r.phone.trim())
                    }
                    allAltPhones.addAll(parseAltPhones(r.customValues[CustomerMetaKeys.ALT_PHONES]))
                }
                val dates = chrono.mapNotNull {
                    CrmRepository.recordCallDateIso(it).takeIf { d -> d.length == 10 }
                }
                val allCompanies = chrono.mapNotNull {
                    companyShortCodeForRecord(it).takeIf { c -> c.isNotBlank() }
                }.distinct()
                val todayCompanies = chrono.filter {
                    CrmRepository.recordCallDateIso(it) == today
                }.mapNotNull { companyShortCodeForRecord(it).takeIf { c -> c.isNotBlank() } }.distinct()
                val yesterdayCompanies = chrono.filter {
                    CrmRepository.recordCallDateIso(it) == yesterday
                }.mapNotNull { companyShortCodeForRecord(it).takeIf { c -> c.isNotBlank() } }.distinct()

                val firstSource = chrono.firstNotNullOfOrNull {
                    it.customValues[CustomerMetaKeys.FIRST_LEAD_SOURCE]?.takeIf { s -> s.isNotBlank() && !s.equals(DefaultLeadSources.UNKNOWN, true) }
                        ?: it.customValues[CustomerMetaKeys.LEAD_SOURCE]?.takeIf { s -> s.isNotBlank() && !s.equals(DefaultLeadSources.UNKNOWN, true) }
                } ?: DefaultLeadSources.UNKNOWN

                val lastSource = newestFirst.firstNotNullOfOrNull {
                    it.customValues[CustomerMetaKeys.LAST_LEAD_SOURCE]?.takeIf { s -> s.isNotBlank() && !s.equals(DefaultLeadSources.UNKNOWN, true) }
                        ?: it.customValues[CustomerMetaKeys.LEAD_SOURCE]?.takeIf { s -> s.isNotBlank() && !s.equals(DefaultLeadSources.UNKNOWN, true) }
                } ?: firstSource

                val closed = group.filter { it.isClosedBusiness() }
                CustomerProfile(
                    phoneKey = key,
                    primaryName = primaryName,
                    primaryPhone = primaryPhone,
                    altPhones = allAltPhones,
                    firstContactDate = dates.firstOrNull().orEmpty(),
                    lastContactDate = dates.lastOrNull().orEmpty(),
                    contactedCompanies = allCompanies,
                    companiesContactedToday = todayCompanies,
                    companiesContactedYesterday = yesterdayCompanies,
                    firstSource = firstSource,
                    lastSource = lastSource,
                    closedCount = closed.size,
                    totalDealValue = closed.sumOf { it.dealValue },
                    hasPendingFollowUp = group.any { CrmRepository.needsFollowUp(it, active, today) },
                    lastInteraction = newestFirst.firstOrNull(),
                    records = newestFirst
                )
            }
            .sortedByDescending { it.lastContactDate }
    }

    fun buildIncomingCallerSummary(
        profile: CustomerProfile?,
        maxNoteLength: Int = 110
    ): IncomingCallerSummary {
        if (profile == null || profile.records.isEmpty()) {
            return IncomingCallerSummary(
                category = IncomingCallerCategory.NEW_CALLER,
                badgeLabel = "★ NEW CALLER",
                relationshipLine = "First time calling • Ask how they found us",
                lastReasonLine = "",
                lastNoteSnippet = "",
                appointmentLine = "",
                alerts = emptyList()
            )
        }

        val callCount = profile.records.size
        val category = when {
            profile.isRegularCustomer -> IncomingCallerCategory.REGULAR_BUYER
            profile.isPreviousBuyer -> IncomingCallerCategory.BUSINESS_CUSTOMER
            else -> IncomingCallerCategory.PREVIOUS_CALLER
        }
        val badgeLabel = when (category) {
            IncomingCallerCategory.REGULAR_BUYER -> "REGULAR BUYER"
            IncomingCallerCategory.BUSINESS_CUSTOMER -> "BUSINESS CUSTOMER"
            IncomingCallerCategory.PREVIOUS_CALLER -> "PREVIOUS CALLER"
            IncomingCallerCategory.NEW_CALLER -> "★ NEW CALLER"
        }

        val relationshipLine = buildList {
            if (profile.closedCount > 0) {
                val dealWord = if (profile.closedCount == 1) "deal" else "deals"
                add("${profile.closedCount} $dealWord")
                if (profile.totalDealValue > 0.0) {
                    add(FormatUtils.formatLkr(profile.totalDealValue))
                }
            }
            val callWord = if (callCount == 1) "call" else "calls"
            add("$callCount $callWord")
            if (profile.firstSource.isNotBlank() && !profile.firstSource.equals(DefaultLeadSources.UNKNOWN, true)) {
                add("via ${profile.firstSource}")
            }
        }.joinToString(" • ")

        val last = profile.lastInteraction ?: profile.records.first()
        val lastCompany = companyShortCodeForRecord(last)
        val lastDate = CrmRepository.recordCallDateIso(last).ifBlank { last.callDate }
        val lastReasonParts = buildList {
            val typeOrStatus = last.callType.ifBlank { last.status }.trim()
            if (typeOrStatus.isNotBlank()) add(typeOrStatus)
            if (lastCompany.isNotBlank()) add(lastCompany)
            if (lastDate.isNotBlank()) add(lastDate)
        }
        val lastReasonLine = lastReasonParts.joinToString(" • ")

        // Prefer latest note; fall back to most recent record with a meaningful note/reason
        val rawNote = profile.records.firstNotNullOfOrNull { rec ->
            rec.note.trim().takeIf { it.isNotBlank() }
                ?: rec.cancelReason.trim().takeIf { it.isNotBlank() }
                ?: rec.location.trim().takeIf { it.isNotBlank() }?.let { "Location: $it" }
        }.orEmpty()
        val singleLineNote = rawNote.replace(Regex("\\s+"), " ").trim()
        val lastNoteSnippet = if (singleLineNote.length > maxNoteLength) {
            singleLineNote.take(maxNoteLength - 1).trimEnd() + "…"
        } else {
            singleLineNote
        }

        val pendingApptRecord = profile.records.firstOrNull {
            !it.cancelled && !it.followUpDone && it.apptDate.isNotBlank()
        }
        val appointmentLine = pendingApptRecord?.let { rec ->
            buildList {
                add("Appt: ${rec.apptDate}")
                if (rec.apptTime.isNotBlank()) add(rec.apptTime)
                val place = rec.showroom.ifBlank { rec.branch }.trim()
                if (place.isNotBlank()) add(place)
            }.joinToString(" • ")
        }.orEmpty()

        val alerts = buildList {
            if (profile.hasPendingFollowUp) add("Pending follow-up")
            if (profile.companiesContactedToday.size >= 2) {
                add("Multi-company today: ${profile.companiesContactedToday.joinToString(", ")}")
            } else if (profile.companiesContactedYesterday.isNotEmpty()) {
                add("Yesterday: ${profile.companiesContactedYesterday.joinToString(", ")}")
            }
        }

        return IncomingCallerSummary(
            category = category,
            badgeLabel = badgeLabel,
            relationshipLine = relationshipLine,
            lastReasonLine = lastReasonLine,
            lastNoteSnippet = lastNoteSnippet,
            appointmentLine = appointmentLine,
            alerts = alerts
        )
    }

    fun findProfileByPhone(
        phone: String,
        records: List<CrmRecord>,
        today: String = FormatUtils.todayDate()
    ): CustomerProfile? {
        val key = FormatUtils.normalizePhoneKey(phone)
        if (key.length < 9) return null
        val profiles = buildProfiles(records, today)
        return profiles.firstOrNull { profile ->
            profile.phoneKey == key ||
                profile.altPhones.any { FormatUtils.normalizePhoneKey(it) == key }
        }
    }

    fun companiesContactedOnDate(
        phone: String,
        records: List<CrmRecord>,
        targetDate: String = FormatUtils.todayDate()
    ): List<String> {
        val key = FormatUtils.normalizePhoneKey(phone)
        if (key.length < 7) return emptyList()
        val altMap = buildAltPhoneToPrimaryKeyMap(records)
        val canonical = altMap[key] ?: key
        return records
            .filter {
                canonicalCustomerKey(it, altMap) == canonical &&
                    CrmRepository.recordCallDateIso(it) == targetDate
            }
            .mapNotNull { companyShortCodeForRecord(it).takeIf { c -> c.isNotBlank() } }
            .distinct()
    }

    fun companyShortCodeForRecord(record: CrmRecord): String {
        val raw = record.company.ifBlank { record.showroom.ifBlank { record.branch } }
        if (raw.isBlank()) return ""
        return FormatUtils.extractCompanyCode(raw).ifBlank { raw.take(6).uppercase() }
    }

    /**
     * Soft name similarity check (never auto-merges). Returns up to 3 candidates
     * with similarity >= 0.72 when phone is new.
     */
    fun findSoftNameMatches(
        name: String,
        phone: String,
        records: List<CrmRecord>,
        today: String = FormatUtils.todayDate()
    ): List<SoftNameCandidate> {
        val cleanInput = name.trim().lowercase()
        if (cleanInput.length < 4) return emptyList()
        val inputKey = FormatUtils.normalizePhoneKey(phone)
        val profiles = buildProfiles(records, today)
        return profiles.mapNotNull { profile ->
            if (profile.primaryName.isBlank()) return@mapNotNull null
            if (inputKey.length >= 9 && (profile.phoneKey == inputKey ||
                    profile.altPhones.any { FormatUtils.normalizePhoneKey(it) == inputKey })
            ) {
                return@mapNotNull null
            }
            val score = nameSimilarity(cleanInput, profile.primaryName.trim().lowercase())
            if (score >= 0.72) SoftNameCandidate(profile, score) else null
        }
            .sortedByDescending { it.similarity }
            .take(3)
    }

    fun nameSimilarity(a: String, b: String): Double {
        val s1 = a.trim().lowercase().replace(Regex("\\s+"), " ")
        val s2 = b.trim().lowercase().replace(Regex("\\s+"), " ")
        if (s1.isEmpty() || s2.isEmpty()) return 0.0
        if (s1 == s2) return 1.0
        val dist = levenshteinDistance(s1, s2)
        val maxLen = max(s1.length, s2.length)
        val levSim = 1.0 - dist.toDouble() / maxLen.toDouble()
        val t1 = s1.split(' ').filter { it.length >= 2 }.toSet()
        val t2 = s2.split(' ').filter { it.length >= 2 }.toSet()
        val jaccard = if (t1.isEmpty() || t2.isEmpty()) 0.0 else {
            val inter = t1.intersect(t2).size.toDouble()
            val union = t1.union(t2).size.toDouble()
            if (union == 0.0) 0.0 else inter / union
        }
        return max(levSim, jaccard * 0.95)
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        if (m == 0) return n
        if (n == 0) return m
        val prev = IntArray(n + 1) { it }
        val curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            System.arraycopy(curr, 0, prev, 0, n + 1)
        }
        return prev[n]
    }

    /**
     * Computes "Where customers come from" breakdown using largest-remainder rounding
     * so integer percentages always sum strictly to 100% when totalCount > 0.
     */
    fun computeLeadSourceAnalytics(
        records: List<CrmRecord>,
        startDate: String,
        endDate: String,
        newCustomersOnly: Boolean = true,
        companyFilter: String = "",
        showroomFilter: String = "",
        today: String = FormatUtils.todayDate()
    ): LeadSourceAnalytics {
        val active = records
            .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
            .filter { it.customValues[CustomerMetaKeys.MERGED_INTO].isNullOrBlank() }

        val filteredByScope = active.filter { rec ->
            val recDate = CrmRepository.recordCallDateIso(rec)
            val dateOk = recDate.length == 10 && recDate >= startDate && recDate <= endDate
            if (!dateOk) return@filter false
            val companyOk = companyFilter.isBlank() || FormatUtils.matchesCompanyEntry(
                company = rec.company,
                branch = rec.branch,
                showroom = rec.showroom,
                companyFilter = companyFilter
            )
            val srOk = showroomFilter.isBlank() ||
                FormatUtils.normalizeShowroom(rec.showroom.ifBlank { rec.branch })
                    .equals(FormatUtils.normalizeShowroom(showroomFilter), ignoreCase = true)
            companyOk && srOk
        }

        val allProfilesInScope = buildProfiles(filteredByScope, today)
        val multiCompanyCustomers = allProfilesInScope.count { it.multiCompanyAnyDay }
        val totalUniqueCustomers = allProfilesInScope.size
        val multiCompanyPct = if (totalUniqueCustomers > 0) {
            ((multiCompanyCustomers * 100.0) / totalUniqueCustomers).toInt()
        } else 0

        val bucketRecords: List<Pair<String, CrmRecord>> = if (newCustomersOnly) {
            val allProfiles = buildProfiles(active, today)
            val inPeriodNew = allProfiles.filter { p ->
                p.firstContactDate.length == 10 && p.firstContactDate in startDate..endDate &&
                    (companyFilter.isBlank() || p.records.any {
                        FormatUtils.matchesCompanyEntry(it.company, it.branch, it.showroom, companyFilter)
                    }) &&
                    (showroomFilter.isBlank() || p.records.any {
                        FormatUtils.normalizeShowroom(it.showroom.ifBlank { it.branch })
                            .equals(FormatUtils.normalizeShowroom(showroomFilter), ignoreCase = true)
                    })
            }
            inPeriodNew.mapNotNull { profile ->
                val sample = profile.records.firstOrNull() ?: return@mapNotNull null
                val src = profile.firstSource.ifBlank { DefaultLeadSources.UNKNOWN }
                src to sample
            }
        } else {
            filteredByScope.map { rec ->
                val src = rec.customValues[CustomerMetaKeys.LEAD_SOURCE]
                    ?.takeIf { it.isNotBlank() }
                    ?: DefaultLeadSources.UNKNOWN
                src to rec
            }
        }

        val total = bucketRecords.size
        if (total == 0) {
            return LeadSourceAnalytics(
                totalCount = 0,
                newCustomersOnly = newCustomersOnly,
                rows = emptyList(),
                multiCompanyCustomerCount = multiCompanyCustomers,
                totalUniqueCustomers = totalUniqueCustomers,
                multiCompanyPercentInt = multiCompanyPct
            )
        }

        val grouped = bucketRecords
            .groupBy { it.first }
            .entries
            .sortedWith(
                compareByDescending<Map.Entry<String, List<Pair<String, CrmRecord>>>> {
                    if (it.key.equals(DefaultLeadSources.UNKNOWN, true)) -1 else it.value.size
                }.thenBy { it.key }
            )

        // Largest-remainder rounding summing to 100
        val exactPcts = grouped.map { (it.value.size * 100.0) / total }
        val floorPcts = exactPcts.map { it.toInt() }.toMutableList()
        var remainder = 100 - floorPcts.sum()
        val fracIndices = exactPcts.indices.sortedByDescending { exactPcts[it] - floorPcts[it] }
        var idx = 0
        while (remainder > 0 && fracIndices.isNotEmpty()) {
            floorPcts[fracIndices[idx % fracIndices.size]] += 1
            remainder--
            idx++
        }

        val topNonUnknownCount = grouped
            .filterNot { it.key.equals(DefaultLeadSources.UNKNOWN, true) }
            .maxOfOrNull { it.value.size } ?: 0

        val rows = grouped.mapIndexed { i, entry ->
            val count = entry.value.size
            val isTop = topNonUnknownCount > 0 &&
                !entry.key.equals(DefaultLeadSources.UNKNOWN, true) &&
                count == topNonUnknownCount
            LeadSourceBreakdownRow(
                source = entry.key,
                count = count,
                percentInt = floorPcts[i],
                exactPercent = exactPcts[i],
                isTop = isTop,
                sampleRecords = entry.value.map { it.second }
            )
        }.sortedWith(
            compareByDescending<LeadSourceBreakdownRow> {
                if (it.source.equals(DefaultLeadSources.UNKNOWN, true)) -1 else it.count
            }.thenBy { it.source }
        )

        return LeadSourceAnalytics(
            totalCount = total,
            newCustomersOnly = newCustomersOnly,
            rows = rows,
            multiCompanyCustomerCount = multiCompanyCustomers,
            totalUniqueCustomers = totalUniqueCustomers,
            multiCompanyPercentInt = multiCompanyPct
        )
    }

    /**
     * Multi-company customers report (customers who contacted 2+ companies within date range).
     */
    fun findMultiCompanyCustomers(
        records: List<CrmRecord>,
        startDate: String,
        endDate: String,
        today: String = FormatUtils.todayDate()
    ): List<CustomerProfile> {
        val scoped = records
            .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
            .filter { it.customValues[CustomerMetaKeys.MERGED_INTO].isNullOrBlank() }
            .filter { rec ->
                val d = CrmRepository.recordCallDateIso(rec)
                d.length == 10 && d in startDate..endDate
            }
        return buildProfiles(scoped, today)
            .filter { it.contactedCompanies.size >= 2 }
            .sortedByDescending { it.contactedCompanies.size }
    }

    /**
     * Identifies duplicate customer records sharing the same normalised phone number
     * on the same day or with conflicting duplicate records for one-time cleanup/merge.
     */
    fun findDuplicateGroups(records: List<CrmRecord>): List<DuplicateGroup> {
        val active = records
            .distinctBy { it.id.ifBlank { "${it.phone}_${it.callDate}_${it.time}" } }
            .filter { it.customValues[CustomerMetaKeys.MERGED_INTO].isNullOrBlank() }

        return active
            .filter { FormatUtils.normalizePhoneKey(it.phone).length >= 9 }
            .groupBy { FormatUtils.normalizePhoneKey(it.phone) }
            .entries
            .mapNotNull { (key, list) ->
                // Flag only groups with 2+ records for the SAME customer where same-day or name-split duplicates exist
                if (list.size < 2) return@mapNotNull null
                val chrono = list.sortedWith(recordChronologicalComparator())
                val distinctNames = chrono.map { it.customerName.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
                val sameDayDups = chrono.groupBy {
                    "${CrmRepository.recordCallDateIso(it)}_${companyShortCodeForRecord(it)}"
                }.any { it.value.size >= 2 }
                if (!sameDayDups && distinctNames.size <= 1) return@mapNotNull null

                val keep = chrono.first()
                val duplicates = chrono.drop(1)
                val notes = chrono
                    .mapNotNull { rec -> rec.note.trim().takeIf { it.isNotEmpty() } }
                    .distinct()
                    .joinToString("\n• ")
                val altPhones = chrono.mapNotNull { it.phone.trim().takeIf { p -> p.isNotBlank() } }
                    .distinctBy { FormatUtils.normalizePhoneKey(it) }
                    .filter { FormatUtils.normalizePhoneKey(it) != key }
                    .toCollection(LinkedHashSet())
                DuplicateGroup(
                    phoneKey = key,
                    keepRecord = keep,
                    duplicateRecords = duplicates,
                    combinedNotes = notes,
                    altPhones = altPhones
                )
            }
            .sortedByDescending { it.duplicateRecords.size }
    }

    /**
     * Checks if a record is marked Unlabelled (dismissed after call ended, needs details).
     */
    fun isUnlabelled(record: CrmRecord): Boolean {
        if (record.customValues[CustomerMetaKeys.UNLABELLED].equals("true", ignoreCase = true)) {
            return true
        }
        return record.status.equals("Unlabelled", ignoreCase = true) ||
            record.callType.equals("Unlabelled", ignoreCase = true)
    }
}
