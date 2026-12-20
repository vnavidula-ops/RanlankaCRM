package com.example.callcrm

import com.example.callcrm.model.CrmRecord
import com.example.callcrm.reminders.ReminderScheduler
import com.example.callcrm.util.CustomerIntelligence
import com.example.callcrm.util.CustomerMetaKeys
import com.example.callcrm.util.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class CustomerIntelligenceTest {

    private val today = "2026-12-21"

    private fun record(
        id: String,
        name: String,
        phone: String,
        company: String = "Cash My Gold",
        branch: String = "Nawala",
        callDate: String = today,
        time: String = "10:00",
        status: String = "Follow-Up",
        dealValue: Double = 0.0,
        note: String = "",
        createdAtMs: Long = 1000L,
        customValues: Map<String, String> = emptyMap()
    ) = CrmRecord(
        id = id,
        callDate = callDate,
        time = time,
        company = company,
        customerName = name,
        phone = phone,
        branch = branch,
        showroom = branch,
        status = status,
        dealValue = dealValue,
        note = note,
        createdAtMs = createdAtMs,
        customValues = customValues
    )

    @Test
    fun phoneNormalizationAndAltPhonesResolveToSingleProfile() {
        val r1 = record(
            id = "r1",
            name = "Kasun Perera",
            phone = "077 123 4567",
            company = "Cash My Gold",
            callDate = "2026-12-19",
            createdAtMs = 1000L,
            customValues = mapOf(CustomerMetaKeys.ALT_PHONES to "+94 71 987 6543")
        )
        val r2 = record(
            id = "r2",
            name = "Kasun Perera",
            phone = "+9477-123-4567",
            company = "Jewel Exchange",
            callDate = "2026-12-21",
            createdAtMs = 2000L
        )
        val r3 = record(
            id = "r3",
            name = "Kasun P.",
            phone = "0719876543",
            company = "RanLanka",
            callDate = "2026-12-21",
            createdAtMs = 3000L
        )

        val profiles = CustomerIntelligence.buildProfiles(listOf(r1, r2, r3), today = today)
        assertEquals(1, profiles.size)

        val matchByPrimary = CustomerIntelligence.findProfileByPhone("+94 771234567", listOf(r1, r2, r3), today)
        val matchByAlt = CustomerIntelligence.findProfileByPhone("071 987 6543", listOf(r1, r2, r3), today)
        assertNotNull(matchByPrimary)
        assertNotNull(matchByAlt)
        assertEquals(matchByPrimary?.phoneKey, matchByAlt?.phoneKey)
        assertEquals(3, matchByPrimary?.records?.size)
    }

    @Test
    fun multiCompanySameDayDetection() {
        val r1 = record(
            id = "m1",
            name = "Nimali Silva",
            phone = "0775551111",
            company = "Cash My Gold",
            callDate = today
        )
        val r2 = record(
            id = "m2",
            name = "Nimali Silva",
            phone = "+94775551111",
            company = "Jewel Exchange",
            callDate = today
        )
        val companiesToday = CustomerIntelligence.companiesContactedOnDate(
            phone = "077-555-1111",
            records = listOf(r1, r2),
            targetDate = today
        )
        assertEquals(2, companiesToday.size)

        val profile = CustomerIntelligence.findProfileByPhone("0775551111", listOf(r1, r2), today)
        assertNotNull(profile)
        assertTrue(profile!!.multiCompanyToday)
        assertTrue(profile.multiCompanyAnyDay)

        val report = CustomerIntelligence.findMultiCompanyCustomers(
            records = listOf(r1, r2),
            startDate = "2026-12-01",
            endDate = today,
            today = today
        )
        assertEquals(1, report.size)
    }

    @Test
    fun softNameMatchesDetectSimilarNamesWithoutMatchingSamePhone() {
        val existing = record(
            id = "s1",
            name = "Chamara Wickramasinghe",
            phone = "0771112222"
        )
        val matches = CustomerIntelligence.findSoftNameMatches(
            name = "Chamara Wickramasingha",
            phone = "0779998888",
            records = listOf(existing),
            today = today
        )
        assertEquals(1, matches.size)
        assertTrue(matches.first().similarity >= 0.72)

        // Same phone should be excluded from soft match (handled as exact match instead)
        val excluded = CustomerIntelligence.findSoftNameMatches(
            name = "Chamara Wickramasingha",
            phone = "0771112222",
            records = listOf(existing),
            today = today
        )
        assertTrue(excluded.isEmpty())
    }

    @Test
    fun leadSourceAnalyticsLargestRemainderSumsStrictlyTo100() {
        // 3 equal sources (1 each = 33.33% each) -> rounded ints MUST sum to 100
        val records = listOf(
            record(
                id = "l1",
                name = "A",
                phone = "0770000001",
                customValues = mapOf(CustomerMetaKeys.LEAD_SOURCE to "Facebook")
            ),
            record(
                id = "l2",
                name = "B",
                phone = "0770000002",
                customValues = mapOf(CustomerMetaKeys.LEAD_SOURCE to "TikTok")
            ),
            record(
                id = "l3",
                name = "C",
                phone = "0770000003",
                customValues = mapOf(CustomerMetaKeys.LEAD_SOURCE to "Google Search")
            )
        )
        val analytics = CustomerIntelligence.computeLeadSourceAnalytics(
            records = records,
            startDate = "2026-12-01",
            endDate = today,
            newCustomersOnly = true,
            today = today
        )
        assertEquals(3, analytics.totalCount)
        assertEquals(3, analytics.rows.size)
        assertEquals(100, analytics.rows.sumOf { it.percentInt })

        // 7 records across 4 uneven sources -> still strictly 100
        val uneven = (1..7).map { i ->
            val src = when (i) {
                1, 2 -> "Facebook"
                3, 4 -> "WhatsApp"
                5 -> "YouTube"
                else -> "Instagram"
            }
            record(
                id = "u$i",
                name = "Cust $i",
                phone = "077100000$i",
                customValues = mapOf(CustomerMetaKeys.LEAD_SOURCE to src)
            )
        }
        val unevenAnalytics = CustomerIntelligence.computeLeadSourceAnalytics(
            records = uneven,
            startDate = "2026-12-01",
            endDate = today,
            newCustomersOnly = false,
            today = today
        )
        assertEquals(7, unevenAnalytics.totalCount)
        assertEquals(100, unevenAnalytics.rows.sumOf { it.percentInt })
    }

    @Test
    fun duplicateGroupsKeepOldestAndCombineNotes() {
        val oldest = record(
            id = "d1",
            name = "Ruwan",
            phone = "0773334444",
            company = "Cash My Gold",
            callDate = today,
            note = "First inquiry",
            createdAtMs = 1000L
        )
        val dup = record(
            id = "d2",
            name = "Ruwan Fernando",
            phone = "+94773334444",
            company = "Cash My Gold",
            callDate = today,
            note = "Called back about 22k chain",
            createdAtMs = 2000L
        )
        val alreadyMerged = record(
            id = "d3",
            name = "Ruwan",
            phone = "0773334444",
            company = "Cash My Gold",
            callDate = today,
            createdAtMs = 3000L,
            customValues = mapOf(CustomerMetaKeys.MERGED_INTO to "d1")
        )

        val groups = CustomerIntelligence.findDuplicateGroups(listOf(dup, oldest, alreadyMerged))
        assertEquals(1, groups.size)
        val g = groups.first()
        assertEquals("d1", g.keepRecord.id)
        assertEquals(listOf("d2"), g.duplicateRecords.map { it.id })
        assertTrue(g.combinedNotes.contains("First inquiry"))
        assertTrue(g.combinedNotes.contains("Called back about 22k chain"))
    }

    @Test
    fun nextOccurrenceColomboSkipsSundaysWhenEnabled() {
        val tz = FormatUtils.COLOMBO_TIME_ZONE
        // Saturday 2026-12-19 at 15:00 Asia/Colombo
        val saturdayAfternoon = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 19, 15, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val nextSkip = ReminderScheduler.nextOccurrenceColomboMillis(
            hour = 9,
            minute = 0,
            skipSundays = true,
            nowMillis = saturdayAfternoon
        )
        val nextSkipCal = Calendar.getInstance(tz).apply { timeInMillis = nextSkip }
        assertEquals(Calendar.MONDAY, nextSkipCal.get(Calendar.DAY_OF_WEEK))
        assertEquals(21, nextSkipCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, nextSkipCal.get(Calendar.HOUR_OF_DAY))
        assertFalse(ReminderScheduler.isSundayInColombo(nextSkip))

        val nextInclude = ReminderScheduler.nextOccurrenceColomboMillis(
            hour = 9,
            minute = 0,
            skipSundays = false,
            nowMillis = saturdayAfternoon
        )
        val nextIncludeCal = Calendar.getInstance(tz).apply { timeInMillis = nextInclude }
        assertEquals(Calendar.SUNDAY, nextIncludeCal.get(Calendar.DAY_OF_WEEK))
        assertEquals(20, nextIncludeCal.get(Calendar.DAY_OF_MONTH))
        assertTrue(ReminderScheduler.isSundayInColombo(nextInclude))
    }

    @Test
    fun unlabelledCheckRecognizesFlagAndStatus() {
        val flagged = record(
            id = "u1",
            name = "Unknown",
            phone = "0771231234",
            customValues = mapOf(CustomerMetaKeys.UNLABELLED to "true")
        )
        val byStatus = record(
            id = "u2",
            name = "Unknown",
            phone = "0771231235",
            status = "Unlabelled"
        )
        val normal = record(
            id = "n1",
            name = "Amal",
            phone = "0771231236",
            status = "Follow-Up"
        )
        assertTrue(CustomerIntelligence.isUnlabelled(flagged))
        assertTrue(CustomerIntelligence.isUnlabelled(byStatus))
        assertFalse(CustomerIntelligence.isUnlabelled(normal))
    }

    @Test
    fun legacyTestRecordDetectorFlagsOnlyTestEntries() {
        val byPrefix = record(id = "demo_rec_1", name = "A", phone = "0771112222")
        val bySource = record(id = "r_web_1", name = "B", phone = "0771113333")
            .copy(source = "demo_showcase")
        val byPhone = record(id = "r_web_2", name = "C", phone = "+94 70 000 1004")
        val byRaw = record(id = "r_web_3", name = "D", phone = "0712223333")
            .copy(rawFieldsJson = """{"isDemoData":{"booleanValue":true}}""")
        val realRecord = record(id = "rec_real_1", name = "Nadeesha", phone = "0775556666")
            .copy(source = "android_call_crm")

        assertTrue(com.example.callcrm.ui.components.isLikelyLegacyTestRecord(byPrefix))
        assertTrue(com.example.callcrm.ui.components.isLikelyLegacyTestRecord(bySource))
        assertTrue(com.example.callcrm.ui.components.isLikelyLegacyTestRecord(byPhone))
        assertTrue(com.example.callcrm.ui.components.isLikelyLegacyTestRecord(byRaw))
        assertFalse(com.example.callcrm.ui.components.isLikelyLegacyTestRecord(realRecord))
    }
}
