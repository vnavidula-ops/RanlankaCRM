package com.example.callcrm

import com.example.callcrm.data.CrmRepository
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmWebSettings
import com.example.callcrm.model.CustomFieldTarget
import com.example.callcrm.util.FormatUtils
import com.example.callcrm.util.SummaryReportCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun `strict call types list contains exact 11 types`() {
        assertEquals(11, CrmWebSettings.STRICT_CALL_TYPES.size)
        assertEquals(11, CrmWebSettings.STRICT_CALL_TYPES.distinct().size)
        assertFalse(CrmWebSettings.STRICT_CALL_TYPES.contains("Will Come"))
        assertTrue(CrmWebSettings.DEFAULT_COMPANIES.contains("Gold Brothers"))
    }

    @Test
    fun `follow up rule matches ONLY today scheduled Will Come or Appointment`() {
        val today = "2026-12-12"
        val dueToday = CrmRecord(
            id = "rec_1",
            status = "Will Come",
            apptDate = "2026-12-12",
            followUpDone = false,
            cancelled = false
        )
        val yesterday = dueToday.copy(id = "rec_2", apptDate = "2026-12-11")
        val done = dueToday.copy(id = "rec_3", followUpDone = true)
        val cancelled = dueToday.copy(id = "rec_4", status = "Appointment Cancelled", cancelled = true)
        val future = dueToday.copy(id = "rec_5", apptDate = "2026-12-13")
        val visited = dueToday.copy(id = "rec_6", status = "Visited Only")

        assertTrue(CrmRepository.needsFollowUp(dueToday, today))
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
    fun `daily summary calculator separates positive, negative, closed, visited, and deal total`() {
        val date = "2026-12-12"
        val records = listOf(
            CrmRecord(id = "1", callDate = date, callType = "Price Asking Only", status = "Pending"),
            CrmRecord(id = "2", callDate = date, callType = "Wrong", status = "Pending"),
            CrmRecord(id = "3", callDate = date, callType = "Not Interested", status = "Pending"),
            CrmRecord(id = "4", callDate = date, callType = "Appointment", status = "Visited Only"),
            CrmRecord(id = "5", callDate = date, callType = "Appointment", status = "Business Closed", dealValue = 250000.0),
            CrmRecord(id = "6", callDate = "2026-12-11", callType = "Price Asking Only", status = "Business Closed", dealValue = 99000.0)
        )
        val summary = SummaryReportCalculator.calculate(records, date)
        assertEquals(5, summary.totalCalls)
        assertEquals(3, summary.positiveCalls)
        assertEquals(2, summary.negativeCalls)
        assertEquals(1, summary.closedBusinessCount)
        assertEquals(1, summary.visitedOnlyCount)
        assertEquals(250000.0, summary.dealTotalLkr, 0.01)
    }

    @Test
    fun `custom field target matching handles all and both`() {
        assertTrue(CustomFieldTarget.ALL.matches(CustomFieldTarget.CLOSE_DEAL_FORM))
        assertTrue(CustomFieldTarget.BOTH.matches(CustomFieldTarget.CALL_ENTRY))
        assertTrue(CustomFieldTarget.BOTH.matches(CustomFieldTarget.WALKIN_FORM))
        assertFalse(CustomFieldTarget.BOTH.matches(CustomFieldTarget.CLOSE_DEAL_FORM))
        assertTrue(CustomFieldTarget.CLOSE_DEAL_FORM.matches(CustomFieldTarget.CLOSE_DEAL_FORM))
    }
}
