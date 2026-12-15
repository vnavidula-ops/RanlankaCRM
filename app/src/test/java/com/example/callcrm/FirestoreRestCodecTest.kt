package com.example.callcrm

import com.example.callcrm.call.CallerIdParser
import com.example.callcrm.data.CallRecordingScanner
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.model.CallAttempt
import com.example.callcrm.model.CallRecordingFile
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmWebSettings
import com.example.callcrm.model.CustomFieldTarget
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.util.FormatUtils
import com.example.callcrm.util.SummaryReportCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirestoreRestCodecTest {

    @Test
    fun `generated record id matches web CRM format`() {
        val id = FormatUtils.generateRecordId()
        assertTrue(id.startsWith("rec_"))
        val parts = id.split("_")
        assertEquals(3, parts.size)
        assertTrue(parts[1].toLongOrNull() != null)
        assertEquals(4, parts[2].length)
    }

    @Test
    fun `sri lanka phone normalization matches local and +94 formats`() {
        assertTrue(FormatUtils.phonesMatch("+94 77 123 4567", "0771234567"))
        assertTrue(FormatUtils.phonesMatch("94771234567", "077-123-4567"))
        assertFalse(FormatUtils.phonesMatch("0771234567", "0719876543"))
    }

    @Test
    fun `call types include Positive Price asking, Appointment, and all Other Negative categories`() {
        assertEquals(9, CrmWebSettings.CALL_TYPES.size)
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Positive / Price asking"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Appointment"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Long distance"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Money ex"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Testing report"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Wrong"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Gem"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Pawn"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Diamond only"))
        assertTrue(CrmWebSettings.DEFAULT_COMPANIES.contains("Gold Brothers"))
        assertEquals(listOf("Nawala", "Mount Lavinia"), CrmWebSettings.SHOWROOM_BRANCHES)
    }

    @Test
    fun `follow up rule includes only Positive, Appointment, Will Come, or explicitly flagged calls`() {
        val today = "2026-12-15"
        val dueToday = CrmRecord(
            id = "rec_1",
            status = "Will Come",
            apptDate = today,
            followUpDone = false,
            cancelled = false
        )
        val positiveCall = CrmRecord(
            id = "rec_pos",
            callType = "Positive",
            status = "Positive",
            callDate = today
        )
        val priceAskingOnly = CrmRecord(
            id = "rec_price",
            callType = "Price asking",
            status = "Price asking",
            callDate = today
        )
        val pendingLegacy = CrmRecord(
            id = "rec_pending",
            callType = "Pending",
            status = "Pending",
            callDate = today
        )
        val wrongCall = CrmRecord(
            id = "rec_wrong",
            callType = "Wrong",
            status = "Wrong",
            callDate = today
        )
        val pawnFlagged = CrmRecord(
            id = "rec_pawn_flagged",
            callType = "Pawn",
            status = "Follow-Up",
            callDate = today,
            customValues = mapOf("manualFollowUp" to "true")
        )
        val yesterday = dueToday.copy(id = "rec_2", apptDate = "2026-12-14")
        val done = dueToday.copy(id = "rec_3", followUpDone = true)
        val cancelled = dueToday.copy(id = "rec_4", status = "Appointment Cancelled", cancelled = true)
        val future = dueToday.copy(id = "rec_5", apptDate = "2026-12-16")
        val visited = dueToday.copy(id = "rec_6", status = "Visited Only")

        assertTrue(CrmRepository.needsFollowUp(dueToday, today))
        assertTrue(CrmRepository.needsFollowUp(positiveCall, today))
        assertTrue(CrmRepository.needsFollowUp(pawnFlagged, today))

        assertFalse(CrmRepository.needsFollowUp(priceAskingOnly, today))
        assertFalse(CrmRepository.needsFollowUp(pendingLegacy, today))
        assertFalse(CrmRepository.needsFollowUp(wrongCall, today))
        assertFalse(CrmRepository.needsFollowUp(yesterday, today))
        assertFalse(CrmRepository.needsFollowUp(done, today))
        assertFalse(CrmRepository.needsFollowUp(cancelled, today))
        assertFalse(CrmRepository.needsFollowUp(future, today))
        assertFalse(CrmRepository.needsFollowUp(visited, today))

        assertTrue(CrmRepository.isExpiredUncompletedAppointment(yesterday, today))
        assertFalse(CrmRepository.isExpiredUncompletedAppointment(dueToday, today))
    }

    @Test
    fun `regular customer rule applies ONLY to saved closed business records`() {
        val openCall = CrmRecord(id = "r1", phone = "0771111111", status = "Visited Only", manualRegular = true)
        val closedCall = CrmRecord(id = "r2", phone = "0772222222", status = "Business Closed")
        val legacyClosed = CrmRecord(id = "r3", phone = "0773333333", status = "Closed")

        val regularKeys = CrmRepository.regularPhoneKeys(listOf(openCall, closedCall, legacyClosed))
        assertFalse(FormatUtils.normalizePhoneKey("0771111111") in regularKeys)
        assertTrue(FormatUtils.normalizePhoneKey("0772222222") in regularKeys)
        assertTrue(FormatUtils.normalizePhoneKey("0773333333") in regularKeys)
    }

    @Test
    fun `auto capitalization and SIM company hint resolution`() {
        assertEquals("Kamal Perera", FormatUtils.capitalizeWordsStart("kamal perera"))
        assertEquals("Customer asked rate", FormatUtils.capitalizeFirst("customer asked rate"))
        assertEquals(
            "Cash My Gold (CMG)",
            FormatUtils.resolveCompanyForSimHint(CrmWebSettings.DEFAULT_COMPANIES, "CMG")
        )
        assertEquals(
            "Jewell Exchange (JE)",
            FormatUtils.resolveCompanyForSimHint(CrmWebSettings.DEFAULT_COMPANIES, "JE")
        )
    }

    @Test
    fun `daily summary calculator separates Positive from all Other Negative categories without inflation`() {
        val date = "2026-12-15"
        val records = listOf(
            CrmRecord(id = "1", callDate = date, callType = "Price asking", status = "Price asking"),
            CrmRecord(id = "2", callDate = date, callType = "Appointment", status = "Will Come", apptDate = date, branch = "Nawala"),
            CrmRecord(id = "3", callDate = date, callType = "Long distance", status = "Long distance"),
            CrmRecord(id = "4", callDate = date, callType = "Money ex", status = "Money ex"),
            CrmRecord(id = "5", callDate = date, callType = "Testing report", status = "Testing report"),
            CrmRecord(id = "6", callDate = date, callType = "Wrong", status = "Wrong"),
            CrmRecord(id = "7", callDate = date, callType = "Gem", status = "Gem"),
            CrmRecord(id = "8", callDate = date, callType = "PWN", status = "Pawn"),
            CrmRecord(id = "9", callDate = date, callType = "Diamond only", status = "Diamond only"),
            CrmRecord(id = "10", callDate = date, callType = "Appointment", status = "Business Closed", apptDate = date, dealValue = 250000.0),
            CrmRecord(id = "11", callDate = date, callType = "Walk-In", status = "Visited Only", apptDate = date, isWalkIn = true),
            CrmRecord(id = "12", callDate = "2026-12-14", callType = "Price Asking Only", status = "Business Closed", dealValue = 99000.0)
        )
        val summary = SummaryReportCalculator.calculate(records, date)
        assertEquals(10, summary.totalCalls)
        assertEquals(3, summary.positiveCalls)
        assertEquals(7, summary.negativeCalls)
        assertEquals(1, summary.longDistanceCount)
        assertEquals(1, summary.moneyExCount)
        assertEquals(1, summary.testingReportCount)
        assertEquals(1, summary.wrongCount)
        assertEquals(1, summary.gemCount)
        assertEquals(1, summary.pawnCount)
        assertEquals(1, summary.diamondOnlyCount)
        assertEquals(0, summary.otherNegativeCount)
        assertEquals(1, summary.closedBusinessCount)
        assertEquals(1, summary.visitedOnlyCount)
        assertEquals(250000.0, summary.dealTotalLkr, 0.01)

        val expectedWhatsApp = """
            ran lanka kohuwala calls update* - (15/12/2026)

            Positive calls - 3
            (Price asking) 

            Other/Negative calls 👇
            Long distance - 1
            Money ex - 1
            Testing report - 1
            Wrong - 1
            Gem - 1
            Pawn - 1
            Diamond only - 1
            ------------------------------------
             *Total calls*- 10
             *Closed* - 1
             *Visited only* - 1
        """.trimIndent()
        assertEquals(expectedWhatsApp, SummaryReportCalculator.buildWhatsAppReport(summary))
    }

    @Test
    fun `custom field target matching handles all and both`() {
        assertTrue(CustomFieldTarget.ALL.matches(CustomFieldTarget.CLOSE_DEAL_FORM))
        assertTrue(CustomFieldTarget.BOTH.matches(CustomFieldTarget.CALL_ENTRY))
        assertTrue(CustomFieldTarget.BOTH.matches(CustomFieldTarget.WALKIN_FORM))
        assertFalse(CustomFieldTarget.BOTH.matches(CustomFieldTarget.CLOSE_DEAL_FORM))
        assertTrue(CustomFieldTarget.CLOSE_DEAL_FORM.matches(CustomFieldTarget.CLOSE_DEAL_FORM))
    }

    @Test
    fun `recording matcher rejects wrong phone numbers, WhatsApp files, and missed calls`() {
        assertFalse(
            CallRecordingScanner.isCallRecordingCandidate(
                displayName = "PTT-20261213-WA0001.opus",
                folderPath = "WhatsApp/Media/WhatsApp Voice Notes/"
            )
        )
        assertTrue(
            CallRecordingScanner.isCallRecordingCandidate(
                displayName = "Call recording 0771234567_261213_100512.m4a",
                folderPath = "Recordings/Call/"
            )
        )

        val baseTime = 1_765_600_000_000L
        val targetAttempt = CallAttempt(
            id = "c1",
            direction = "Incoming",
            durationText = "1m 0s",
            durationSeconds = 60L,
            timestampMillis = baseTime,
            callDate = "2026-12-13",
            time = "10:00"
        )
        val missedAttempt = CallAttempt(
            id = "c2",
            direction = "Missed",
            durationText = "0s",
            durationSeconds = 0L,
            timestampMillis = baseTime + 90_000L,
            callDate = "2026-12-13",
            time = "10:01"
        )
        val otherCustomerAttempt = CallAttempt(
            id = "c3",
            direction = "Outgoing",
            durationText = "2m 0s",
            durationSeconds = 120L,
            timestampMillis = baseTime + 120_000L,
            callDate = "2026-12-13",
            time = "10:02"
        )

        val allEntries = listOf(
            DeviceCallLogEntry(
                id = "c1",
                name = "Kamal Perera",
                phone = "0771234567",
                direction = "Incoming",
                durationText = "1m 0s",
                durationSeconds = 60L,
                timestampMillis = baseTime,
                callDate = "2026-12-13",
                time = "10:00",
                calls = listOf(targetAttempt)
            ),
            DeviceCallLogEntry(
                id = "c3",
                name = "Nimal Silva",
                phone = "0711234567",
                direction = "Outgoing",
                durationText = "2m 0s",
                durationSeconds = 120L,
                timestampMillis = baseTime + 120_000L,
                callDate = "2026-12-13",
                time = "10:02",
                calls = listOf(otherCustomerAttempt)
            )
        )

        val candidates = listOf(
            // Belongs to target phone 0771234567
            CallRecordingFile("u1", null, "Call recording 0771234567_261213_100100.m4a", baseTime + 60_000L, 60_000L),
            // Belongs to DIFFERENT phone 0711234567 even if within seconds of call
            CallRecordingFile("u2", null, "Call recording 0711234567_261213_100030.m4a", baseTime + 30_000L, 60_000L),
            // Generic filename belonging strictly to other customer's call at baseTime + 120s
            CallRecordingFile("u3", null, "Call_20261213_100400.m4a", baseTime + 240_000L, 120_000L)
        )

        val matchedForTarget = CallRecordingScanner.filterRecordingsForCustomer(
            candidates = candidates,
            phone = "0771234567",
            customerName = "Kamal Perera",
            calls = listOf(targetAttempt),
            allRecentCalls = allEntries
        )
        assertEquals(listOf("u1"), matchedForTarget.map { it.uriString })

        // Missed 0s call must NOT steal Nimal's recording u3
        val matchedForMissed = CallRecordingScanner.filterRecordingsForCustomer(
            candidates = candidates,
            phone = "0769998888",
            customerName = "Saman",
            calls = listOf(missedAttempt),
            allRecentCalls = allEntries
        )
        assertTrue(matchedForMissed.isEmpty())
    }

    @Test
    fun `truecaller parser extracts suggested name and phone and ignores status strings`() {
        val fromBanner = CallerIdParser.parseCallerIdFromTexts(
            title = "kamal perera • Mobile",
            text = "+94 77 456 7890 • Colombo"
        )
        assertEquals(FormatUtils.normalizePhoneKey("0774567890"), fromBanner?.phoneKey)
        assertEquals("Kamal Perera", fromBanner?.suggestedName)

        val fromMissedNotif = CallerIdParser.parseCallerIdFromTexts(
            title = "Missed call from Nimal Silva",
            text = "0719876543"
        )
        assertEquals(FormatUtils.normalizePhoneKey("0719876543"), fromMissedNotif?.phoneKey)
        assertEquals("Nimal Silva", fromMissedNotif?.suggestedName)

        val usingActivePhoneFallback = CallerIdParser.parseCallerIdFromTexts(
            title = "Ruwan Jewellery",
            text = "Identified by Truecaller",
            activePhoneFallback = "+94761112222"
        )
        assertEquals(FormatUtils.normalizePhoneKey("0761112222"), usingActivePhoneFallback?.phoneKey)
        assertEquals("Ruwan Jewellery", usingActivePhoneFallback?.suggestedName)

        assertNull(
            CallerIdParser.parseCallerIdFromTexts(
                title = "Searching...",
                text = "+94 77 123 4567"
            )
        )
        assertNull(
            CallerIdParser.parseCallerIdFromTexts(
                title = "0771234567",
                text = "Likely Spam"
            )
        )
    }
}
