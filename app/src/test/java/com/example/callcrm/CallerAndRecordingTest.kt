package com.example.callcrm

import com.example.callcrm.data.FirebaseStorageRestClient
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.util.CustomerIntelligence
import com.example.callcrm.util.CustomerMetaKeys
import com.example.callcrm.util.IncomingCallerCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallerAndRecordingTest {

    @Test
    fun newCaller_returnsNewCallerBadgeAndPrompt() {
        val summary = CustomerIntelligence.buildIncomingCallerSummary(null)
        assertEquals(IncomingCallerCategory.NEW_CALLER, summary.category)
        assertEquals("★ NEW CALLER", summary.badgeLabel)
        assertTrue(summary.relationshipLine.contains("First time calling"))
        assertEquals("", summary.lastNoteSnippet)
    }

    @Test
    fun previousCaller_fallsBackToOlderNoteWhenLatestIsBlank() {
        val older = CrmRecord(
            id = "r1",
            callDate = "2026-12-20",
            time = "10:15",
            company = "Cash My Gold (CMG)",
            customerName = "Nimal Perera",
            phone = "0771234567",
            callType = "Price Inquiry",
            status = "Follow-Up",
            note = "Asked about 22k chain rate, said will call back next week",
            createdAtMs = 1_000L,
            customValues = mapOf(CustomerMetaKeys.LEAD_SOURCE to "Facebook")
        )
        val latest = CrmRecord(
            id = "r2",
            callDate = "2026-12-28",
            time = "14:00",
            company = "Cash My Gold (CMG)",
            customerName = "Nimal Perera",
            phone = "0771234567",
            callType = "Follow-Up",
            status = "No Answer",
            note = "",
            apptDate = "2026-12-30",
            apptTime = "11:00",
            showroom = "Nawala",
            createdAtMs = 2_000L
        )
        val profile = CustomerIntelligence.findProfileByPhone(
            phone = "0771234567",
            records = listOf(older, latest),
            today = "2026-12-29"
        )
        val summary = CustomerIntelligence.buildIncomingCallerSummary(profile)
        assertEquals(IncomingCallerCategory.PREVIOUS_CALLER, summary.category)
        assertTrue(summary.relationshipLine.contains("2 calls"))
        assertTrue(summary.relationshipLine.contains("Facebook"))
        assertTrue(summary.lastReasonLine.contains("Follow-Up"))
        assertTrue(summary.lastNoteSnippet.contains("22k chain rate"))
        assertTrue(summary.appointmentLine.contains("2026-12-30"))
        assertTrue(summary.appointmentLine.contains("Nawala"))
    }

    @Test
    fun businessCustomer_showsDealCountAndValue() {
        val deal = CrmRecord(
            id = "d1",
            callDate = "2026-12-10",
            company = "Ran Lanka - Nawala (RNLNWL)",
            customerName = "Kumari Silva",
            phone = "0719998887",
            callType = "Appointment",
            status = "Business Closed",
            dealValue = 250000.0,
            note = "Sold 2 sovereign bangles",
            createdAtMs = 1_000L
        )
        val profile = CustomerIntelligence.findProfileByPhone(
            phone = "0719998887",
            records = listOf(deal),
            today = "2026-12-29"
        )
        val summary = CustomerIntelligence.buildIncomingCallerSummary(profile)
        assertEquals(IncomingCallerCategory.BUSINESS_CUSTOMER, summary.category)
        assertEquals("BUSINESS CUSTOMER", summary.badgeLabel)
        assertTrue(summary.relationshipLine.contains("1 deal"))
        assertTrue(summary.relationshipLine.contains("250,000"))
        assertTrue(summary.lastNoteSnippet.contains("bangles"))
    }

    @Test
    fun recordingObjectPathAndMimeHelpers_sanitizeAndDetectFormats() {
        val path = FirebaseStorageRestClient.buildRecordingObjectPath(
            company = "Cash My Gold (CMG)",
            recordId = "rec/123 bad",
            extension = ".M4A!"
        )
        assertEquals("call_recordings/CMG/rec_123_bad.m4a", path)
        assertEquals("audio/mpeg", FirebaseStorageRestClient.inferAudioMimeType("call_077.mp3"))
        assertEquals("audio/amr", FirebaseStorageRestClient.inferAudioMimeType("voice.amr"))
        assertEquals("audio/mp4", FirebaseStorageRestClient.inferAudioMimeType("call.m4a"))
        assertEquals("mp3", FirebaseStorageRestClient.extensionForAudio("clip", "audio/mpeg"))
        assertEquals("m4a", FirebaseStorageRestClient.extensionForAudio("clip.m4a", "application/octet-stream"))
    }

    @Test
    fun bossTempRecordingPath_andPathSafetyCheck() {
        val bossPath = FirebaseStorageRestClient.buildRecordingObjectPath(
            company = "BOSS",
            recordId = "boss_call_99",
            extension = "mp3",
            prefix = "boss_temp_recordings"
        )
        assertEquals("boss_temp_recordings/BOSS/boss_call_99.mp3", bossPath)
        assertTrue(FirebaseStorageRestClient.isSafeRecordingStoragePath(bossPath))
        assertTrue(FirebaseStorageRestClient.isSafeRecordingStoragePath("call_recordings/CMG/r1.m4a"))
        assertTrue(!FirebaseStorageRestClient.isSafeRecordingStoragePath("../secret.mp3"))
        assertTrue(!FirebaseStorageRestClient.isSafeRecordingStoragePath("boss_temp_recordings/../other.mp3"))
        assertTrue(!FirebaseStorageRestClient.isSafeRecordingStoragePath("closed_business_slips/CMG/r1.jpg"))
        assertTrue(!FirebaseStorageRestClient.isSafeRecordingStoragePath(""))
    }
}
