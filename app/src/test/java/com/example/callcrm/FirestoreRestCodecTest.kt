package com.example.callcrm

import com.example.callcrm.call.CallerIdParser
import com.example.callcrm.data.CallRecordingScanner
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.data.DemoDataProvider
import com.example.callcrm.data.DeviceCallLogReader
import com.example.callcrm.data.FirebaseAuthRestClient
import com.example.callcrm.data.FirebaseStorageRestClient
import com.example.callcrm.data.FirestoreRestCodec
import com.example.callcrm.model.CallAttempt
import com.example.callcrm.model.CallRecordingFile
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.model.CrmWebSettings
import com.example.callcrm.model.CustomFieldTarget
import com.example.callcrm.model.CustomerHistoryTag
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.update.AppUpdateManager
import com.example.callcrm.update.GitHubReleaseInfo
import com.example.callcrm.util.FormatUtils
import com.example.callcrm.util.SummaryPeriod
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
    fun `call types include Positive Price asking, Watch, Silver, Coin Buy, Coin Sell, Broken Jewellery, Availability Check, and Negative categories`() {
        assertEquals(15, CrmWebSettings.CALL_TYPES.size)
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Positive / Price asking"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Appointment"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Watch"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Silver"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Coin Buy"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Coin Sell"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Broken Jewellery"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Jewellery Availability Check"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Long distance"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Money ex"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Testing report"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Wrong"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Gem"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Pawn"))
        assertTrue(CrmWebSettings.CALL_TYPES.contains("Diamond only"))
        val expectedCompanies = listOf(
            "Cash My Gold (CMG)",
            "Jewell Exchange (JE)",
            "Ran Lanka - Mount Lavinia (RNLMLV)",
            "Ran Lanka - Nawala (RNLNWL)",
            "Cash For Gold (C4G)",
            "Gold Brothers (GB)",
            "3CX"
        )
        assertEquals(expectedCompanies, CrmWebSettings.DEFAULT_COMPANIES)
        assertEquals(expectedCompanies, CrmAccessControlConfig.DEFAULT_COMPANIES_CONFIG)
        assertEquals(listOf("Nawala", "Mount Lavinia"), CrmWebSettings.SHOWROOM_BRANCHES)
    }

    @Test
    fun `follow up rule keeps today and previous day uncompleted items visible until resolved`() {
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
        val yesterday = dueToday.copy(id = "rec_2", apptDate = "2026-12-14", callDate = "2026-12-14")
        val done = dueToday.copy(id = "rec_3", followUpDone = true)
        val cancelled = dueToday.copy(id = "rec_4", status = "Appointment Cancelled", cancelled = true)
        val future = dueToday.copy(id = "rec_5", apptDate = "2026-12-16")
        val visited = dueToday.copy(id = "rec_6", status = "Visited Only")
        val notVisited = dueToday.copy(id = "rec_7", status = "Not Visited / Not Answer")
        val rescheduledToday = dueToday.copy(id = "rec_8", status = "Rescheduled", apptDate = today)

        val notInterested = pawnFlagged.copy(id = "rec_not_int", status = "Not Interested", followUpDone = true, cancelled = true)
        val noAnswerCompleted = pawnFlagged.copy(id = "rec_no_ans_done", status = "No Answer - Completed", followUpDone = true, cancelled = true)
        val futureFollowBack = pawnFlagged.copy(id = "rec_future_fb", status = "Follow-Up", apptDate = "2026-12-17", followUpDone = false)

        assertTrue(CrmRepository.isAppointmentOrWillCome(dueToday))
        assertTrue(CrmRepository.isAppointmentOrWillCome(rescheduledToday))
        assertFalse(CrmRepository.isAppointmentOrWillCome(positiveCall))
        assertFalse(CrmRepository.isAppointmentOrWillCome(pawnFlagged))

        assertTrue(CrmRepository.needsFollowUp(dueToday, today))
        assertTrue(CrmRepository.needsFollowUp(positiveCall, today))
        assertTrue(CrmRepository.needsFollowUp(pawnFlagged, today))
        assertTrue(CrmRepository.needsFollowUp(yesterday, today))
        assertTrue(CrmRepository.isPreviousDayFollowUp(yesterday, today))
        assertFalse(CrmRepository.isPreviousDayFollowUp(dueToday, today))
        assertTrue(CrmRepository.needsFollowUp(rescheduledToday, today))

        assertFalse(CrmRepository.needsFollowUp(priceAskingOnly, today))
        assertFalse(CrmRepository.needsFollowUp(pendingLegacy, today))
        assertFalse(CrmRepository.needsFollowUp(wrongCall, today))
        assertFalse(CrmRepository.needsFollowUp(done, today))
        assertFalse(CrmRepository.needsFollowUp(cancelled, today))
        assertFalse(CrmRepository.needsFollowUp(future, today))
        assertFalse(CrmRepository.needsFollowUp(visited, today))
        assertFalse(CrmRepository.needsFollowUp(notVisited, today))
        assertFalse(CrmRepository.needsFollowUp(notInterested, today))
        assertFalse(CrmRepository.needsFollowUp(noAnswerCompleted, today))
        assertFalse(CrmRepository.needsFollowUp(futureFollowBack, today))
    }

    @Test
    fun `customer history distinguishes Regular Customer (2+ closed), New Customer (1 closed), Regular Caller, New Caller, and dedup keys`() {
        val openPreviousDay = CrmRecord(
            id = "r1",
            phone = "0771111111",
            callDate = "2026-12-14",
            status = "Visited Only",
            manualRegular = true
        )
        val closedOnce = CrmRecord(
            id = "r2",
            phone = "0772222222",
            callDate = "2026-12-15",
            status = "Business Closed"
        )
        val closedTwiceFirst = CrmRecord(
            id = "r3",
            phone = "0773333333",
            callDate = "2026-12-10",
            status = "Closed"
        )
        val closedTwiceSecond = CrmRecord(
            id = "r4",
            phone = "+94 77 333 3333",
            callDate = "2026-12-15",
            status = "Business Closed"
        )

        val records = listOf(openPreviousDay, closedOnce, closedTwiceFirst, closedTwiceSecond)
        val regularKeys = CrmRepository.regularPhoneKeys(records)
        val newCustomerKeys = CrmRepository.newCustomerPhoneKeys(records)

        assertFalse(FormatUtils.normalizePhoneKey("0771111111") in regularKeys)
        assertFalse(FormatUtils.normalizePhoneKey("0772222222") in regularKeys)
        assertTrue(FormatUtils.normalizePhoneKey("0772222222") in newCustomerKeys)
        assertTrue(FormatUtils.normalizePhoneKey("0773333333") in regularKeys)
        assertFalse(FormatUtils.normalizePhoneKey("0773333333") in newCustomerKeys)

        val callerOnToday = CrmRepository.customerHistoryInfo("0771111111", records, "2026-12-15")
        assertEquals(CustomerHistoryTag.REGULAR_CALLER, callerOnToday.tag)
        assertFalse(callerOnToday.savedOnTargetDate)

        val callerOnCallDay = CrmRepository.customerHistoryInfo("0771111111", records, "2026-12-14")
        assertEquals(CustomerHistoryTag.NEW_CALLER, callerOnCallDay.tag)
        assertTrue(callerOnCallDay.savedOnTargetDate)

        val singleRecordView = CrmRepository.customerHistoryInfo(
            phone = "0771111111",
            records = records,
            targetDate = "2026-12-14",
            currentRecordId = "r1"
        )
        assertEquals(CustomerHistoryTag.NEW_CALLER, singleRecordView.tag)

        val newCustToday = CrmRepository.customerHistoryInfo("+94 77 222 2222", records, "2026-12-15")
        assertEquals(CustomerHistoryTag.NEW_CUSTOMER, newCustToday.tag)
        assertEquals(1, newCustToday.closedDealCount)
        assertTrue(newCustToday.savedOnTargetDate)

        val regCustToday = CrmRepository.customerHistoryInfo("0773333333", records, "2026-12-15")
        assertEquals(CustomerHistoryTag.REGULAR_CUSTOMER, regCustToday.tag)
        assertEquals(2, regCustToday.closedDealCount)
        assertTrue(regCustToday.savedOnTargetDate)

        val freshNumber = CrmRepository.customerHistoryInfo("0779999999", records, "2026-12-15")
        assertEquals(CustomerHistoryTag.NEW_CALLER, freshNumber.tag)
        assertFalse(freshNumber.savedOnTargetDate)

        // Same-day duplicate records or blank/non-ISO callDate must NOT falsely mark 1st-day caller as Regular Caller
        val sameDayDupRecords = listOf(
            CrmRecord(id = "d1", phone = "0774444444", callDate = "2026-12-17", status = "Price asking"),
            CrmRecord(id = "d2", phone = "0774444444", callDate = "17/12/2026", status = "Will Come"),
            CrmRecord(id = "d3", phone = "0775555555", callDate = "", status = "Price asking")
        )
        assertEquals(
            CustomerHistoryTag.NEW_CALLER,
            CrmRepository.customerHistoryInfo("0774444444", sameDayDupRecords, "2026-12-17").tag
        )
        assertEquals(
            CustomerHistoryTag.NEW_CALLER,
            CrmRepository.customerHistoryInfo("0774444444", sameDayDupRecords, "2026-12-17", currentRecordId = "d1").tag
        )
        assertEquals(
            CustomerHistoryTag.NEW_CALLER,
            CrmRepository.customerHistoryInfo("0775555555", sameDayDupRecords, "2026-12-17").tag
        )
        assertEquals("2026-12-17", FormatUtils.normalizeIsoDate("2026-12-17T09:30:00Z"))
        assertEquals("2026-12-17", FormatUtils.normalizeIsoDate("17/12/2026"))
        assertEquals("", FormatUtils.normalizeIsoDate(""))

        // Customer deduplication matches local and +94 phones, or falls back to lowercase name
        assertEquals(
            CrmRepository.customerDedupKey(closedTwiceFirst),
            CrmRepository.customerDedupKey(closedTwiceSecond)
        )
        assertEquals(
            CrmRepository.customerDedupKey(CrmRecord(id = "a", customerName = "Kasun")),
            CrmRepository.customerDedupKey(CrmRecord(id = "b", customerName = " kasun "))
        )
    }

    @Test
    fun `auto capitalization and SIM company hint resolution`() {
        assertEquals("Kamal Perera", FormatUtils.capitalizeWordsStart("kamal perera"))
        assertEquals("Customer asked rate", FormatUtils.capitalizeFirst("customer asked rate"))
        assertEquals(
            "Ran Lanka - Mount Lavinia (RNLMLV)",
            FormatUtils.resolveCompanyForSimHint(CrmWebSettings.DEFAULT_COMPANIES, "RNLMLV")
        )
        assertEquals(
            "Ran Lanka - Nawala (RNLNWL)",
            FormatUtils.resolveCompanyForSimHint(CrmWebSettings.DEFAULT_COMPANIES, "RNLNWL")
        )
        assertEquals(
            listOf(
                "Cash My Gold (CMG)",
                "Ran Lanka - Mount Lavinia (RNLMLV)",
                "Ran Lanka - Nawala (RNLNWL)",
                "Jewell Exchange (JE)",
                "Gold Brothers (GB)",
                "3CX"
            ),
            FormatUtils.normalizeRanLankaCompanyList(
                listOf(
                    "Cash My Gold (CMG)",
                    "Ran Lanka – Mount Lavinia (RNL)",
                    "Ran Lanka - Nawala (RNLNWL)",
                    "Jewell Exchange (JE)",
                    "Gold Brothers",
                    "3CX"
                )
            )
        )
        assertEquals(150_000.5, FormatUtils.parseFlexibleDouble("Rs. 150,000.50"), 0.001)
        assertEquals(12.5, FormatUtils.parseFlexibleDouble("12.5 g"), 0.001)
        assertEquals(0.0, FormatUtils.parseFlexibleDouble("invalid"), 0.001)
        assertTrue(FormatUtils.matchesCompanyCode("Cash My Gold (CMG)", code = "CMG"))
        assertTrue(FormatUtils.matchesCompanyCode("Jewell Exchange (JE)", code = "JE"))
        assertTrue(FormatUtils.matchesCompanyCode("Gold Brothers (GB)", code = "GB"))
        assertFalse(FormatUtils.matchesCompanyCode("Jewellery Co", code = "JE"))
        assertTrue(FormatUtils.matchesCompanyCode("Ran Lanka", branch = "Nawala", code = "RNLNWL"))
        assertTrue(FormatUtils.matchesCompanyCode("Ran Lanka", showroom = "Mount Lavinia", code = "RNLMLV"))
    }

    @Test
    fun `daily summary calculator separates Positive, Negative, Jewellery Enquiries, Closed tiers, and company filters`() {
        val prevDate = "2026-12-14"
        val date = "2026-12-15"
        val records = listOf(
            // Earlier history records on prevDate
            CrmRecord(
                id = "rec_1000_aaaa",
                callDate = prevDate,
                company = "Cash My Gold (CMG)",
                phone = "0771000001",
                callType = "Price asking",
                status = "Price asking"
            ),
            CrmRecord(
                id = "rec_1001_aaab",
                callDate = prevDate,
                company = "Jewell Exchange (JE)",
                phone = "0772000002",
                callType = "Appointment",
                status = "Business Closed",
                apptDate = prevDate,
                dealValue = 99000.0
            ),
            // Target date calls (16 calls + 1 walk-in)
            CrmRecord(id = "rec_2001_a", callDate = date, company = "Cash My Gold (CMG)", phone = "0773000001", callType = "Price asking", status = "Price asking"),
            CrmRecord(id = "rec_2002_b", callDate = date, company = "Cash My Gold (CMG)", phone = "0773000002", callType = "Appointment", status = "Will Come", apptDate = date, branch = "Nawala"),
            CrmRecord(id = "rec_2003_c", callDate = date, company = "Jewell Exchange (JE)", phone = "0773000003", callType = "Watch", status = "Watch"),
            CrmRecord(id = "rec_2004_d", callDate = date, company = "Jewell Exchange (JE)", phone = "0773000004", callType = "Silver", status = "Silver"),
            CrmRecord(id = "rec_2005_e", callDate = date, company = "Cash For Gold (C4G)", phone = "0773000005", callType = "Coin Buy", status = "Coin Buy"),
            CrmRecord(id = "rec_2006_f", callDate = date, company = "3CX", phone = "0773000006", callType = "Coin Sell", status = "Coin Sell"),
            CrmRecord(id = "rec_2007_g", callDate = date, company = "Cash My Gold (CMG)", phone = "0773000007", callType = "Long distance", status = "Long distance"),
            CrmRecord(id = "rec_2008_h", callDate = date, company = "Cash My Gold (CMG)", phone = "0773000008", callType = "Money ex", status = "Money ex"),
            CrmRecord(id = "rec_2009_i", callDate = date, company = "Cash My Gold (CMG)", phone = "0773000009", callType = "Testing report", status = "Testing report"),
            CrmRecord(id = "rec_2010_j", callDate = date, company = "Cash My Gold (CMG)", phone = "0773000010", callType = "Wrong", status = "Wrong"),
            CrmRecord(id = "rec_2011_k", callDate = date, company = "Ran Lanka - Nawala (RNLNWL)", phone = "0773000011", callType = "Gem", status = "Gem"),
            CrmRecord(id = "rec_2012_l", callDate = date, company = "Ran Lanka - Mount Lavinia (RNLMLV)", phone = "0773000012", callType = "PWN", status = "Pawn"),
            CrmRecord(id = "rec_2013_m", callDate = date, company = "Cash My Gold (CMG)", phone = "0773000013", callType = "Diamond only", status = "Diamond only"),
            // 3 closed deals / outcomes on target date (Regular Caller, Regular Customer, Visited/NotVisited)
            CrmRecord(
                id = "rec_2014_n",
                callDate = date,
                company = "Cash My Gold (CMG)",
                phone = "0771000001", // called prevDate -> Regular Caller
                callType = "Appointment",
                status = "Business Closed",
                apptDate = date,
                dealValue = 150000.0,
                customValues = mapOf("followUpOutcome" to "Closed Business", "outcomeDate" to date)
            ),
            CrmRecord(
                id = "rec_2015_o",
                callDate = date,
                company = "Jewell Exchange (JE)",
                phone = "0772000002", // closed prevDate -> Regular Customer
                callType = "Walk-In",
                status = "Business Closed",
                apptDate = date,
                isWalkIn = true,
                dealValue = 100000.0
            ),
            CrmRecord(
                id = "rec_2016_p",
                callDate = date,
                company = "Cash My Gold (CMG)",
                phone = "0779990000",
                callType = "Appointment",
                status = "Visited Only",
                apptDate = date,
                customValues = mapOf("followUpOutcome" to "Visited Only", "outcomeDate" to date)
            ),
            CrmRecord(
                id = "rec_2017_q",
                callDate = date,
                company = "Cash My Gold (CMG)",
                phone = "0778880000",
                callType = "Appointment",
                status = "Not Visited / Not Answer",
                apptDate = date,
                cancelled = true,
                customValues = mapOf("followUpOutcome" to "Not Visited / Not Answer", "outcomeDate" to date)
            )
        )

        val summary = SummaryReportCalculator.calculate(records, date, SummaryPeriod.DAILY)
        assertEquals(16, summary.totalCalls)
        // Positive = Coin Buy (1) + Coin Sell (1) + Appointment (4) + Price Asking (1) = 7
        assertEquals(7, summary.positiveCalls)
        assertEquals(1, summary.priceAskingCount)
        assertEquals(1, summary.coinBuyCount)
        assertEquals(1, summary.coinSellCount)
        assertEquals(4, summary.appointmentWillComeCount)
        assertEquals(0, summary.locationAskingCount)
        assertEquals(0, summary.otherPositiveCount)
        // Negative = Long Distance (1) + Money Exchange (1) + Pawn (1) + Other [Testing report + Wrong] (2) = 5
        assertEquals(5, summary.negativeCalls)
        assertEquals(1, summary.longDistanceCount)
        assertEquals(1, summary.moneyExCount)
        assertEquals(1, summary.pawnCount)
        assertEquals(2, summary.otherNegativeCount)
        // Enquiries = Watch (1) + Silver (1) + Gem (1) + Diamond (1) = 4 (NOT added to negativeCalls)
        assertEquals(4, summary.enquiriesTotal)
        assertEquals(1, summary.watchCount)
        assertEquals(1, summary.silverCount)
        assertEquals(1, summary.diamondCount)
        assertEquals(1, summary.gemCount)

        // Closed customer tiers
        assertEquals(2, summary.closedBusinessCount)
        assertEquals(1, summary.closedRegularCustomerCount)
        assertEquals(1, summary.closedRegularCallerCount)
        assertEquals(0, summary.closedNewCustomerCount)
        assertEquals(250000.0, summary.dealTotalLkr, 0.01)

        // Weekly range aggregates both prevDate and targetDate
        val weekly = SummaryReportCalculator.calculate(records, date, SummaryPeriod.WEEKLY)
        assertEquals(18, weekly.totalCalls)
        assertEquals(3, weekly.closedBusinessCount)

        // Company filter for CMG only
        val cmgSummary = SummaryReportCalculator.calculate(
            records = records,
            selectedDate = date,
            period = SummaryPeriod.DAILY,
            selectedCompanyCodes = setOf("CMG")
        )
        assertEquals(10, cmgSummary.totalCalls)
        assertEquals(5, cmgSummary.positiveCalls)
        assertEquals(4, cmgSummary.negativeCalls)
        assertEquals(1, cmgSummary.enquiriesTotal)
        assertEquals(1, cmgSummary.closedBusinessCount)
        assertEquals(1, cmgSummary.closedRegularCallerCount)

        val whatsAppText = SummaryReportCalculator.buildWhatsAppReport(
            summary = cmgSummary,
            customHeader = "CMG Daily Desk Report - (15/12/2026)"
        )
        assertTrue(whatsAppText.startsWith("CMG Daily Desk Report - (15/12/2026)"))
        assertTrue(whatsAppText.contains("Companies: CMG"))
        assertTrue(whatsAppText.contains("*Total calls* - 10"))
        assertTrue(whatsAppText.contains("JEWELLERY & ITEM ENQUIRIES"))
        assertTrue(whatsAppText.contains("Diamond - 1"))
        assertFalse(whatsAppText.contains("Coin Buy")) // 0-count auto-hidden
        assertFalse(whatsAppText.contains("Pawn")) // 0-count auto-hidden
        assertFalse(whatsAppText.contains("Follow-Up"))
        assertFalse(whatsAppText.contains("Special Item"))
        assertTrue(whatsAppText.contains("Regular Caller: 1"))
        assertFalse(whatsAppText.contains("New Customer: 0"))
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

    @Test
    fun `github release updater detects newer versions cleanly`() {
        assertEquals(
            "vnavidula-ops/RanlankaCRM",
            AppUpdateManager.sanitizeRepo("https://github.com/vnavidula-ops/RanlankaCRM.git")
        )
        assertTrue(AppUpdateManager.compareVersionStrings("v1.1.12", "1.1.0") > 0)
        assertTrue(AppUpdateManager.compareVersionStrings("v1.1.12", "1.1.12") == 0)
        assertTrue(AppUpdateManager.compareVersionStrings("v1.1.11", "1.1.12") < 0)
        assertEquals(
            115,
            AppUpdateManager.extractVersionCodeFromNotes("versionCode:115\n\nLatest changes:\nAdded auto-updater")
        )

        val release = GitHubReleaseInfo(
            tagName = "v1.1.15",
            title = "CallCRM v1.1.15",
            releaseNotes = "Added auto-updater",
            remoteVersionCode = 115,
            apkDownloadUrl = "https://github.com/vnavidula-ops/RanlankaCRM/releases/download/v1.1.15/CallCRM-v1.1.15.apk",
            apkFileName = "CallCRM-v1.1.15.apk",
            apkSizeBytes = 12_500_000L,
            publishedAt = "2026-12-18T00:00:00Z"
        )
        assertTrue(AppUpdateManager.isUpdateAvailable(release, currentVersionCode = 2, currentVersionName = "1.1.0"))
        assertFalse(AppUpdateManager.isUpdateAvailable(release, currentVersionCode = 115, currentVersionName = "1.1.15"))
        assertFalse(AppUpdateManager.isUpdateAvailable(release, currentVersionCode = 120, currentVersionName = "1.1.20"))

        assertTrue(AppUpdateManager.signaturesMatch(setOf("AA:BB"), setOf("AA:BB")))
        assertFalse(AppUpdateManager.signaturesMatch(setOf("AA:BB"), setOf("CC:DD")))
        assertTrue(AppUpdateManager.signaturesMatch(emptySet(), setOf("CC:DD")))
        assertTrue(AppUpdateManager.isVersionDowngrade(incomingCode = 107, installedCode = 108))
        assertFalse(AppUpdateManager.isVersionDowngrade(incomingCode = 108, installedCode = 107))
        assertFalse(AppUpdateManager.isVersionDowngrade(incomingCode = 108, installedCode = 108))
    }

    @Test
    fun `broken jewellery is excluded from positive calls and enquiries while availability check is counted in enquiries only`() {
        val date = "2026-12-15"
        val records = listOf(
            CrmRecord(
                id = "rec_bj",
                callDate = date,
                customerName = "Saman",
                phone = "0775551111",
                callType = "Broken Jewellery",
                status = "Broken Jewellery"
            ),
            CrmRecord(
                id = "rec_avail",
                callDate = date,
                customerName = "Nadeesha",
                phone = "0775552222",
                callType = "Jewellery Availability Check",
                status = "Jewellery Availability Check"
            )
        )
        val summary = SummaryReportCalculator.calculate(records, date, SummaryPeriod.DAILY)
        assertEquals(2, summary.totalCalls)
        assertEquals(0, summary.positiveCalls) // Neither Availability Check nor Broken Jewellery are in Positive
        assertEquals(1, summary.negativeCalls) // Broken Jewellery falls under Negative Other; Availability Check excluded
        assertEquals(1, summary.otherNegativeCount)
        assertEquals(1, summary.enquiriesTotal)
        assertEquals(1, summary.jewelleryAvailabilityCount)

        val reportText = SummaryReportCalculator.buildWhatsAppReport(summary)
        assertFalse(reportText.contains("Positive Calls Breakdown", ignoreCase = true)) // Hidden because positiveCalls == 0
        assertFalse(reportText.contains("Coin Buy"))
        assertTrue(reportText.contains("Other - 1"))
        assertTrue(reportText.contains("JEWELLERY & ITEM ENQUIRIES"))
        assertTrue(reportText.contains("Jewellery Availability Check - 1"))

        val dupMatch = CrmRepository.findSameDayDuplicateRecord(
            records = records,
            phone = "+94 77 555 1111",
            customerName = "Saman",
            callDate = date
        )
        assertEquals("rec_bj", dupMatch?.id)
        assertNull(CrmRepository.findSameDayDuplicateRecord(records, "0775551111", "Saman", "2026-12-16"))
    }

    @Test
    fun `voip notification parser extracts WhatsApp and 3CX calls accurately`() {
        val waCall = CallerIdParser.parseVoipCallNotification(
            packageName = "com.whatsapp",
            category = "call",
            isOngoing = true,
            title = "Kasun Fernando",
            text = "Ongoing voice call"
        )
        assertEquals("WhatsApp", waCall?.appSource)
        assertEquals("Kasun Fernando", waCall?.callerName)

        val tcxCall = CallerIdParser.parseVoipCallNotification(
            packageName = "com.tcx.sipphone",
            category = "call",
            isOngoing = true,
            title = "3CX Call",
            text = "Incoming call from +94 77 888 9999"
        )
        assertEquals("3CX", tcxCall?.appSource)
        assertEquals("+94 77 888 9999", tcxCall?.phone)
    }

    @Test
    fun `recording matcher isolates recordings when two customers share the same name`() {
        val t1 = 1_765_600_000_000L
        val t2 = t1 + 3_600_000L // 1 hour later, same name "Kamal" different phone
        val recForKamal1 = CallRecordingFile("u_k1", null, "Call recording Kamal_261213_100030.m4a", t1 + 30_000L, 30_000L)
        val recForKamal2 = CallRecordingFile("u_k2", null, "Call recording Kamal_261213_110030.m4a", t2 + 30_000L, 30_000L)

        val kamal1Attempt = CallAttempt("a1", "Incoming", "30s", 30L, t1, "2026-12-13", "10:00")
        val kamal2Attempt = CallAttempt("a2", "Incoming", "30s", 30L, t2, "2026-12-13", "11:00")

        val allEntries = listOf(
            DeviceCallLogEntry("a1", "Kamal", "0771112222", "Incoming", "30s", 30L, t1, "2026-12-13", "10:00", calls = listOf(kamal1Attempt)),
            DeviceCallLogEntry("a2", "Kamal", "0713334444", "Incoming", "30s", 30L, t2, "2026-12-13", "11:00", calls = listOf(kamal2Attempt))
        )

        val filteredForKamal1 = CallRecordingScanner.filterRecordingsForCustomer(
            candidates = listOf(recForKamal1, recForKamal2),
            phone = "0771112222",
            customerName = "Kamal",
            calls = listOf(kamal1Attempt),
            allRecentCalls = allEntries,
            duplicateNameExists = true
        )
        assertEquals(listOf("u_k1"), filteredForKamal1.map { it.uriString })
    }

    @Test
    fun `same-day duplicate detector never merges phone-less generic caller names`() {
        val date = "2026-12-17"
        val existingUnknown = CrmRecord(
            id = "rec_unk_1",
            callDate = date,
            customerName = "Unknown",
            phone = "",
            callType = "Price asking",
            status = "Price asking"
        )
        val existingCustomer = CrmRecord(
            id = "rec_cust_1",
            callDate = date,
            customerName = "Customer",
            phone = "",
            callType = "Watch",
            status = "Watch"
        )
        val existingNamedVoip = CrmRecord(
            id = "rec_named_1",
            callDate = date,
            customerName = "Kasun Fernando",
            phone = "",
            callType = "Silver",
            status = "Silver"
        )
        val existingPhoneRecord = CrmRecord(
            id = "rec_phone_1",
            callDate = date,
            customerName = "Unknown",
            phone = "0771234567",
            callType = "Price asking",
            status = "Price asking"
        )
        val records = listOf(existingUnknown, existingCustomer, existingNamedVoip, existingPhoneRecord)

        // Generic names without phone must NOT collapse into one record
        assertNull(CrmRepository.findSameDayDuplicateRecord(records, "", "Unknown", date))
        assertNull(CrmRepository.findSameDayDuplicateRecord(records, "", "Customer", date))
        assertNull(CrmRepository.findSameDayDuplicateRecord(records, "", "Caller", date))
        assertNull(CrmRepository.findSameDayDuplicateRecord(records, "", "", date))

        // Specific VoIP caller name without phone still deduplicates same day
        assertEquals(
            "rec_named_1",
            CrmRepository.findSameDayDuplicateRecord(records, "", "kasun fernando", date)?.id
        )

        // Phone match still deduplicates same day regardless of generic name
        assertEquals(
            "rec_phone_1",
            CrmRepository.findSameDayDuplicateRecord(records, "+94 77 123 4567", "Unknown", date)?.id
        )
    }

    @Test
    fun `advanced summary deduplicates closed customers, computes company KPIs, Colombo timezone, and role scoping`() {
        assertEquals("Asia/Colombo", FormatUtils.COLOMBO_TIME_ZONE.id)
        assertEquals("LKR 11,971,808", FormatUtils.formatLkr(11971808.0))

        val day1 = "2026-12-16"
        val day2 = "2026-12-17"
        val records = listOf(
            // Same customer (0771234567) closed twice on day2 -> counts as 1 unique closed customer (Regular Customer), 2 deals
            CrmRecord(
                id = "r_c1",
                callDate = day2,
                company = "Cash My Gold (CMG)",
                customerName = "Amal",
                phone = "0771234567",
                callType = "Appointment",
                status = "Business Closed",
                apptDate = day2,
                dealValue = 500_000.0
            ),
            CrmRecord(
                id = "r_c2",
                callDate = day2,
                company = "Cash My Gold (CMG)",
                customerName = "Amal",
                phone = "+94 77 123 4567",
                callType = "Walk-In",
                status = "Business Closed",
                apptDate = day2,
                isWalkIn = true,
                dealValue = 700_000.0
            ),
            // Ran Lanka Mount Lavinia Watch + Appointment + Testing Report
            CrmRecord(
                id = "r_rnl1",
                callDate = day2,
                company = "Ran Lanka – Mount Lavinia (RNL)",
                customerName = "Ruwan",
                phone = "0714445555",
                callType = "Watch",
                status = "Watch"
            ),
            CrmRecord(
                id = "r_rnl2",
                callDate = day1,
                company = "Ran Lanka - Mount Lavinia (RNLMLV)",
                customerName = "Kamani",
                phone = "0768889999",
                callType = "Gem",
                status = "Gem"
            )
        )

        val configuredCompanies = listOf(
            "Cash My Gold (CMG)",
            "Ran Lanka – Mount Lavinia (RNL)"
        )
        val summary = SummaryReportCalculator.calculate(
            records = records,
            selectedDate = day2,
            period = SummaryPeriod.TODAY,
            configuredCompanies = configuredCompanies
        )

        // Unique closed customers = 1 (Amal), even though Amal has 2 closed deals totaling 1,200,000
        assertEquals(1, summary.closedUniqueCustomersCount)
        assertEquals(2, summary.closedBusinessCount)
        assertEquals(1, summary.closedRegularCustomerCount)
        assertEquals(0, summary.closedRegularCallerCount)
        assertEquals(0, summary.closedNewCustomerCount)
        assertEquals(1_200_000.0, summary.dealTotalLkr, 0.01)

        val cmg = summary.companyBreakdowns.first { it.companyCode == "CMG" }
        assertEquals(1, cmg.totalCalls) // r_c2 is Walk-In
        assertEquals(2, cmg.closedBusiness)
        assertEquals(1_200_000.0, cmg.dealVolumeLkr, 0.01)

        val rnl = summary.companyBreakdowns.first { it.companyCode == "RNLMLV" }
        assertEquals(1, rnl.totalCalls)
        assertEquals(1, rnl.enquiriesCalls)
        assertEquals(0, rnl.negativeCalls)

        // Zero-activity companies are hidden automatically for day1 (only RNLMLV had activity)
        val summaryDay1 = SummaryReportCalculator.calculate(
            records = records,
            selectedDate = day1,
            period = SummaryPeriod.TODAY,
            configuredCompanies = configuredCompanies
        )
        assertEquals(listOf("RNLMLV"), summaryDay1.companyBreakdowns.map { it.companyCode })
        assertEquals(1, summaryDay1.gemCount)
        assertEquals(1, summaryDay1.enquiriesTotal)
        assertEquals(0, summaryDay1.negativeCalls)

        // Role scoping restricts Staff to assigned company only
        val accessConfig = CrmAccessControlConfig(
            companies = configuredCompanies,
            bossCompanies = configuredCompanies,
            managerCompanies = listOf("Cash My Gold (CMG)"),
            staffCompanies = listOf("Ran Lanka – Mount Lavinia (RNL)"),
            configured = true
        )
        val staffRecords = SummaryReportCalculator.filterRecordsByRoleCompanies(
            records = records,
            role = CrmUserRole.STAFF,
            accessControl = accessConfig
        )
        assertEquals(2, staffRecords.size)
        assertTrue(staffRecords.all { it.company.contains("Ran Lanka", ignoreCase = true) })

        val adminRecords = SummaryReportCalculator.filterRecordsByRoleCompanies(
            records = records,
            role = CrmUserRole.ADMIN,
            accessControl = accessConfig
        )
        assertEquals(4, adminRecords.size)

        // Snapshot all-time totals
        val snapshotAll = SummaryReportCalculator.calculateOverallSnapshot(records, summary, allTime = true)
        assertEquals(4, snapshotAll.totalRecords)
        assertEquals(1, snapshotAll.closedUniqueCustomers)
        assertEquals(1, snapshotAll.regularCustomersCount)
        assertEquals(1_200_000.0, snapshotAll.dealVolumeLkr, 0.01)

        // Initial bootstrap password digest check
        assertTrue(FirebaseAuthRestClient.matchesInitialSetupPassword("123"))
        assertFalse(FirebaseAuthRestClient.matchesInitialSetupPassword("1234"))
    }

    @Test
    fun `photo closed business duplicate blocker and role-based private storage access work accurately`() {
        val existingClosed = CrmRecord(
            id = "rec_9001_ab12",
            callDate = "2026-12-18",
            apptDate = "2026-12-18",
            company = "Cash My Gold (CMG)",
            customerName = "Kamal Perera",
            phone = "0771234567",
            status = "Business Closed",
            dealValue = 450_000.0,
            customValues = mapOf(
                "transactionDate" to "2026-12-18",
                "photoSha256" to "abc123deadbeef",
                "photoStoragePath" to "closed_business_slips/CMG/rec_9001_ab12.jpg"
            )
        )
        val records = listOf(existingClosed)

        // Exact photo hash blocks duplicate even if customer text edited
        assertEquals(
            "rec_9001_ab12",
            CrmRepository.findDuplicateClosedBusiness(
                records = records,
                phone = "0719999999",
                customerName = "Different Name",
                transactionDate = "2026-12-19",
                totalAmountLkr = 100_000.0,
                slipSha256 = "abc123deadbeef"
            )?.id
        )

        // Matching customer (+94 format) + date + same deal amount blocks duplicate
        assertEquals(
            "rec_9001_ab12",
            CrmRepository.findDuplicateClosedBusiness(
                records = records,
                phone = "+94 77 123 4567",
                customerName = "Kamal Perera",
                transactionDate = "2026-12-18",
                totalAmountLkr = 450_000.0,
                slipSha256 = "different_hash"
            )?.id
        )

        // Different amount on same day (2nd transaction by same customer) is allowed
        assertNull(
            CrmRepository.findDuplicateClosedBusiness(
                records = records,
                phone = "0771234567",
                customerName = "Kamal Perera",
                transactionDate = "2026-12-18",
                totalAmountLkr = 225_000.0,
                slipSha256 = "different_hash"
            )
        )

        // Private Storage path uses company code + record ID, never public URLs
        val objectPath = FirebaseStorageRestClient.buildObjectPath("Cash My Gold (CMG)", "rec_9001_ab12")
        assertEquals("closed_business_slips/CMG/rec_9001_ab12.jpg", objectPath)
        assertFalse(objectPath.contains("http"))

        // Role-based access check for private slip viewing
        val accessConfig = CrmAccessControlConfig(
            companies = listOf("Cash My Gold (CMG)", "Ran Lanka – Mount Lavinia (RNL)"),
            bossCompanies = listOf("Cash My Gold (CMG)", "Ran Lanka – Mount Lavinia (RNL)"),
            managerCompanies = listOf("Cash My Gold (CMG)"),
            staffCompanies = listOf("Ran Lanka – Mount Lavinia (RNL)"),
            configured = true
        )
        assertTrue(SummaryReportCalculator.canUserAccessRecord(existingClosed, CrmUserRole.ADMIN, accessConfig))
        assertTrue(SummaryReportCalculator.canUserAccessRecord(existingClosed, CrmUserRole.MANAGER, accessConfig))
        assertFalse(SummaryReportCalculator.canUserAccessRecord(existingClosed, CrmUserRole.STAFF, accessConfig))
    }

    @Test
    fun `hideZeros toggle keeps zero items and inactive companies when unchecked for weekly summary`() {
        val records = listOf(
            CrmRecord(
                id = "rec_w1",
                customerName = "Nimal",
                phone = "0771112222",
                company = "CMG",
                callType = "Coin Buy",
                status = "Appointment",
                callDate = "2026-12-16"
            )
        )
        val cleanSummary = SummaryReportCalculator.calculate(
            records = records,
            selectedDate = "2026-12-18",
            period = SummaryPeriod.WEEKLY,
            hideZeros = true
        )
        val cleanWa = SummaryReportCalculator.buildWhatsAppReport(cleanSummary, hideZeros = true)
        assertTrue(cleanSummary.companyBreakdowns.all { it.hasActivity })
        assertFalse(cleanWa.contains("Pawn - 0"))

        val fullSummary = SummaryReportCalculator.calculate(
            records = records,
            selectedDate = "2026-12-18",
            period = SummaryPeriod.WEEKLY,
            hideZeros = false
        )
        val fullWa = SummaryReportCalculator.buildWhatsAppReport(fullSummary, hideZeros = false)
        assertTrue(fullSummary.companyBreakdowns.size >= 7)
        assertTrue(fullSummary.companyBreakdowns.any { it.totalCalls == 0 })
        assertTrue(fullWa.contains("Pawn - 0"))
        assertTrue(fullWa.contains("Filter: Showing all items (including 0)"))
    }

    @Test
    fun `manualRegular flag promotes New Customer to Regular Customer and reverts cleanly`() {
        val singleClosedNew = CrmRecord(
            id = "rec_new_1",
            customerName = "Kasun",
            phone = "0774445555",
            company = "RNLMLV",
            status = "Business Closed",
            callDate = "2026-12-18",
            manualRegular = false
        )
        assertEquals(
            CustomerHistoryTag.NEW_CUSTOMER,
            CrmRepository.customerHistoryInfo("0774445555", listOf(singleClosedNew), "2026-12-18").tag
        )
        assertTrue("774445555" in CrmRepository.newCustomerPhoneKeys(listOf(singleClosedNew)))
        assertFalse("774445555" in CrmRepository.regularPhoneKeys(listOf(singleClosedNew)))

        val promoted = singleClosedNew.copy(manualRegular = true)
        assertEquals(
            CustomerHistoryTag.REGULAR_CUSTOMER,
            CrmRepository.customerHistoryInfo("0774445555", listOf(promoted), "2026-12-18").tag
        )
        assertTrue("774445555" in CrmRepository.regularPhoneKeys(listOf(promoted)))
        assertFalse("774445555" in CrmRepository.newCustomerPhoneKeys(listOf(promoted)))

        val reverted = promoted.copy(manualRegular = false)
        assertEquals(
            CustomerHistoryTag.NEW_CUSTOMER,
            CrmRepository.customerHistoryInfo("0774445555", listOf(reverted), "2026-12-18").tag
        )
    }

    @Test
    fun `per-phone SIM filter hides disabled slots, preserves unknown slot and 3CX, and maps custom companies`() {
        // Default both enabled
        assertTrue(DeviceCallLogReader.isSimSlotEnabled(0, sim1Enabled = true, sim2Enabled = true))
        assertTrue(DeviceCallLogReader.isSimSlotEnabled(1, sim1Enabled = true, sim2Enabled = true))
        assertTrue(DeviceCallLogReader.isSimSlotEnabled(-1, sim1Enabled = true, sim2Enabled = true))

        // SIM 2 turned OFF -> hides slot 1, keeps slot 0 and unknown slot -1
        assertTrue(DeviceCallLogReader.isSimSlotEnabled(0, sim1Enabled = true, sim2Enabled = false))
        assertFalse(DeviceCallLogReader.isSimSlotEnabled(1, sim1Enabled = true, sim2Enabled = false))
        assertTrue(DeviceCallLogReader.isSimSlotEnabled(-1, sim1Enabled = true, sim2Enabled = false))

        // SIM 1 turned OFF -> hides slot 0, keeps slot 1 and unknown slot -1
        assertFalse(DeviceCallLogReader.isSimSlotEnabled(0, sim1Enabled = false, sim2Enabled = true))
        assertTrue(DeviceCallLogReader.isSimSlotEnabled(1, sim1Enabled = false, sim2Enabled = true))

        // Custom per-phone company mapping normalizes display names to codes and keeps 3CX intact
        assertEquals(
            "RNLMLV",
            DeviceCallLogReader.simCompanyHintForSlot(
                simSlot = 0,
                sim1Company = "Ran Lanka - Mount Lavinia (RNLMLV)",
                sim2Company = "Gold Brothers (GB)"
            )
        )
        assertEquals(
            "GB",
            DeviceCallLogReader.simCompanyHintForSlot(
                simSlot = 1,
                sim1Company = "Ran Lanka - Mount Lavinia (RNLMLV)",
                sim2Company = "Gold Brothers (GB)"
            )
        )
        assertEquals(
            "3CX",
            DeviceCallLogReader.simCompanyHintForSlot(
                simSlot = 0,
                callSource = "3CX",
                sim1Company = "C4G",
                sim2Company = "RNLNWL"
            )
        )
        assertEquals(
            "",
            DeviceCallLogReader.simCompanyHintForSlot(simSlot = -1, sim1Company = "CMG", sim2Company = "JE")
        )

        // All 7 canonical companies resolve cleanly from SIM hint code or full display name
        val all = CrmWebSettings.DEFAULT_COMPANIES
        for (expected in all) {
            val code = FormatUtils.extractCompanyCode(expected)
            assertEquals(expected, FormatUtils.resolveCompanyForSimHint(all, code))
            assertEquals(expected, FormatUtils.resolveCompanyForSimHint(all, expected))
        }
    }

    @Test
    fun `video demo records cover all 7 companies and both branches and remove cleanly without touching real records`() {
        val baseDate = "2026-12-19"
        val demoRecords = DemoDataProvider.buildDemoRecords(baseDate)
        assertEquals(18, demoRecords.size)
        assertEquals(18, demoRecords.map { it.id }.toSet().size)
        assertTrue(demoRecords.all { DemoDataProvider.isDemoRecord(it) })

        // Verify all 7 companies and both branches appear in demo records
        val codes = demoRecords.map { FormatUtils.extractCompanyCode(it.company) }.toSet()
        assertEquals(setOf("CMG", "JE", "RNLMLV", "RNLNWL", "C4G", "GB", "3CX"), codes)
        assertTrue(demoRecords.any { it.branch.equals("Nawala", ignoreCase = true) })
        assertTrue(demoRecords.any { it.branch.equals("Mount Lavinia", ignoreCase = true) })

        // Real records are NEVER flagged as demo
        val real1 = CrmRecord(
            id = "rec_1765600001_real",
            customerName = "Real Customer One",
            phone = "0771234567",
            company = "Cash My Gold (CMG)",
            callDate = baseDate,
            status = "Business Closed",
            dealValue = 500_000.0
        )
        val real2 = CrmRecord(
            id = "rec_1765600002_real",
            customerName = "Real Customer Two",
            phone = "0719876543",
            company = "Jewell Exchange (JE)",
            callDate = baseDate,
            status = "Price asking"
        )
        assertFalse(DemoDataProvider.isDemoRecord(real1))
        assertFalse(DemoDataProvider.isDemoRecord(real2))

        // Summary calculator produces rich non-zero demo totals cleanly
        val demoSummary = SummaryReportCalculator.calculate(demoRecords, baseDate, SummaryPeriod.TODAY)
        assertTrue(demoSummary.totalCalls > 0)
        assertEquals(4, demoSummary.closedBusinessCount)
        assertTrue(demoSummary.dealTotalLkr > 1_000_000.0)
        assertEquals(1, demoSummary.closedRegularCustomerCount)
        assertEquals(1, demoSummary.closedRegularCallerCount)
        assertEquals(2, demoSummary.closedNewCustomerCount)
    }

    @Test
    fun `enrichBossCallsWithCrm marks saved, pending sync, regular customer, and new caller accurately`() {
        val bossCalls = listOf(
            DeviceCallLogEntry(
                id = "b1",
                name = "Ruwan Silva",
                phone = "0771112222",
                direction = "Incoming",
                durationText = "2m 10s",
                durationSeconds = 130L,
                timestampMillis = 1_765_700_000_000L,
                callDate = "2026-12-19",
                time = "10:15",
                simSlot = 0,
                simCompanyHint = "CMG"
            ),
            DeviceCallLogEntry(
                id = "b2",
                name = "",
                phone = "+94 71 333 4444",
                direction = "Outgoing",
                durationText = "1m 05s",
                durationSeconds = 65L,
                timestampMillis = 1_765_700_100_000L,
                callDate = "2026-12-19",
                time = "10:20",
                simSlot = 1,
                simCompanyHint = "JE"
            )
        )
        val records = listOf(
            CrmRecord(
                id = "r_old_closed",
                customerName = "Ruwan Silva",
                phone = "0771112222",
                callDate = "2026-12-10",
                status = "Business Closed"
            ),
            CrmRecord(
                id = "r_today_saved",
                customerName = "Ruwan Silva",
                phone = "+94 77 111 2222",
                callDate = "2026-12-19",
                status = "Business Closed"
            ),
            CrmRecord(
                id = "r_prev_name",
                customerName = "Hashini Perera",
                phone = "0713334444",
                callDate = "2026-12-15",
                status = "Price asking"
            )
        )
        val enriched = CrmRepository.enrichBossCallsWithCrm(
            rawCalls = bossCalls,
            records = records,
            pendingRecordIds = setOf("r_today_saved")
        )
        assertEquals(2, enriched.size)

        val ruwan = enriched[0]
        assertTrue(ruwan.isSavedOnCallDate)
        assertTrue(ruwan.isPendingSync)
        assertTrue(ruwan.isRegularCustomer)

        val hashini = enriched[1]
        assertEquals("Hashini Perera", hashini.name)
        assertEquals("CRM", hashini.nameSource)
        assertFalse(hashini.isSavedOnCallDate)
        assertTrue(hashini.isRegularCaller)
    }

    @Test
    fun `isDemoRecord catches rewritten demo records while protecting real customers`() {
        val rewrittenByCreator = CrmRecord(
            id = "web_12345",
            customerName = "Edited Name",
            phone = "0779998888",
            source = "web",
            createdById = "demo_nawala",
            createdByName = "Staff"
        )
        val rewrittenByCreatorName = CrmRecord(
            id = "web_12346",
            customerName = "Edited Name",
            phone = "0779998889",
            source = "web",
            createdByName = "Demo • Mount Lavinia"
        )
        val rewrittenBySignature = CrmRecord(
            id = "web_12347",
            customerName = "Nadeesha Perera",
            phone = "+94 70 000 1001",
            source = "web",
            createdById = "u_admin",
            createdByName = "Admin"
        )
        val realSameNameDifferentPhone = CrmRecord(
            id = "real_1",
            customerName = "Nadeesha Perera",
            phone = "0771234567",
            source = "android_call_crm",
            createdById = "u_staff_1",
            createdByName = "Nimal"
        )
        val realDifferentNameSameFakePhone = CrmRecord(
            id = "real_2",
            customerName = "Real Customer",
            phone = "0700001001",
            source = "web",
            createdById = "u_staff_1",
            createdByName = "Nimal"
        )
        assertTrue(com.example.callcrm.data.DemoDataProvider.isDemoRecord(rewrittenByCreator))
        assertTrue(com.example.callcrm.data.DemoDataProvider.isDemoRecord(rewrittenByCreatorName))
        assertTrue(com.example.callcrm.data.DemoDataProvider.isDemoRecord(rewrittenBySignature))
        assertFalse(com.example.callcrm.data.DemoDataProvider.isDemoRecord(realSameNameDifferentPhone))
        assertFalse(com.example.callcrm.data.DemoDataProvider.isDemoRecord(realDifferentNameSameFakePhone))
    }
}
