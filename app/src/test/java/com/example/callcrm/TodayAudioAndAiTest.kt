package com.example.callcrm

import com.example.callcrm.ai.CallRecordingAnalyzer
import com.example.callcrm.data.FirebaseStorageRestClient
import com.example.callcrm.data.TodayTempAudioCodec
import com.example.callcrm.model.TodayTempRecording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TodayAudioAndAiTest {

    @Test
    fun `filterTodayOnly drops expired items, deduplicates, and sorts newest first`() {
        val today = "2026-12-29"
        val items = listOf(
            TodayTempRecording(id = "old_1", callDate = "2026-12-28", uploadedAtMs = 5000L, storagePath = "today_temp_recordings/2026-12-28/old.m4a"),
            TodayTempRecording(id = "t_1", callDate = today, uploadedAtMs = 1000L, storagePath = "today_temp_recordings/2026-12-29/a.m4a"),
            TodayTempRecording(id = "t_2", callDate = today, uploadedAtMs = 3000L, storagePath = "today_temp_recordings/2026-12-29/b.m4a"),
            TodayTempRecording(id = "t_1", callDate = today, uploadedAtMs = 1000L, storagePath = "today_temp_recordings/2026-12-29/a.m4a")
        )

        val (active, expired) = TodayTempAudioCodec.filterTodayOnly(items, today)
        assertEquals(2, active.size)
        assertEquals("t_2", active[0].id)
        assertEquals("t_1", active[1].id)
        assertEquals(1, expired.size)
        assertEquals("old_1", expired[0].id)
    }

    @Test
    fun `isSafeRecordingStoragePath allows today_temp_recordings and blocks traversal`() {
        assertTrue(FirebaseStorageRestClient.isSafeRecordingStoragePath("today_temp_recordings/2026-12-29/staff_1_call.m4a"))
        assertTrue(FirebaseStorageRestClient.isSafeRecordingStoragePath("boss_temp_recordings/2026-12-29/boss_call.m4a"))
        assertTrue(FirebaseStorageRestClient.isSafeRecordingStoragePath("call_recordings/2026-12-29/rec.m4a"))
        assertFalse(FirebaseStorageRestClient.isSafeRecordingStoragePath("today_temp_recordings/../secret.txt"))
        assertFalse(FirebaseStorageRestClient.isSafeRecordingStoragePath("today_temp_recordings\\bad.m4a"))
        assertFalse(FirebaseStorageRestClient.isSafeRecordingStoragePath("unknown_folder/file.m4a"))
    }

    @Test
    fun `today temp audio document patch round-trips without crm records field`() {
        val today = "2026-12-29"
        val items = listOf(
            TodayTempRecording(
                id = "rec_today_1",
                callDate = today,
                time = "10:15",
                ownerUid = "uid_staff_1",
                ownerName = "Nimal Perera",
                ownerRole = "Staff",
                customerName = "Kasun Silva",
                phone = "0771234567",
                company = "Cash My Gold (CMG)",
                direction = "Incoming",
                durationText = "2m 10s",
                storageBucket = "call-and-visit-crm.firebasestorage.app",
                storagePath = "today_temp_recordings/2026-12-29/rec_today_1.m4a",
                fileName = "rec_today_1.m4a",
                mimeType = "audio/mp4",
                sizeBytes = 245_000L,
                uploadedAtMs = 1_767_000_000_000L
            )
        )

        val patchJson = TodayTempAudioCodec.buildPatchBody(today, items)
        assertFalse(patchJson.contains("\"records\""))
        assertFalse(patchJson.contains("\"shared_state\""))

        val parsed = TodayTempAudioCodec.parseDocumentJson(patchJson)
        assertEquals(1, parsed.size)
        val r = parsed.first()
        assertEquals("rec_today_1", r.id)
        assertEquals(today, r.callDate)
        assertEquals("Nimal Perera", r.ownerName)
        assertEquals("Kasun Silva", r.customerName)
        assertEquals("0771234567", r.phone)
        assertEquals(245_000L, r.sizeBytes)
        assertEquals(1_767_000_000_000L, r.uploadedAtMs)
    }

    @Test
    fun `parseAnalysisJson handles full JSON, markdown fences, score clamping, and errors`() {
        val fullJson = """
            {
              "summary": "Customer asked for 22K gold buying rate and agreed to visit Mount Lavinia showroom.",
              "customerIntent": "Price Inquiry",
              "sentiment": "Positive",
              "quotedRateOrAmount": "Rs. 24,500 per gram",
              "itemsDiscussed": "22K chain",
              "leadSourceMentioned": "Facebook",
              "followUpNeeded": true,
              "recommendedAction": "Send showroom location on WhatsApp",
              "staffQualityScore": 5,
              "staffFeedback": "Polite greeting and clear rate explanation.",
              "keyPoints": ["Asked 22K rate", "Will visit tomorrow"]
            }
        """.trimIndent()

        val full = CallRecordingAnalyzer.parseAnalysisJson(fullJson)
        assertEquals("Price Inquiry", full.customerIntent)
        assertEquals("Positive", full.sentiment)
        assertEquals(5, full.staffQualityScore)
        assertTrue(full.followUpNeeded)
        assertEquals(2, full.keyPoints.size)
        assertEquals("Facebook", full.leadSourceMentioned)

        val wrapped = """
            ```json
            {
              "summary": "Short unclear call.",
              "customerIntent": "Other",
              "sentiment": "Neutral",
              "followUpNeeded": false,
              "staffQualityScore": 9
            }
            ```
        """.trimIndent()
        val parsedWrapped = CallRecordingAnalyzer.parseAnalysisJson(wrapped)
        assertEquals(5, parsedWrapped.staffQualityScore)
        assertEquals("", parsedWrapped.quotedRateOrAmount)
        assertTrue(parsedWrapped.keyPoints.isEmpty())

        val lowScore = CallRecordingAnalyzer.parseAnalysisJson(
            """{"summary":"Bad","customerIntent":"Complaint","sentiment":"Frustrated","followUpNeeded":true,"staffQualityScore":0}"""
        )
        assertEquals(1, lowScore.staffQualityScore)

        assertTrue(
            CallRecordingAnalyzer.toUserFriendlyErrorMessage(
                IllegalStateException("403 App Check token rejected")
            ).contains("App Check 403")
        )
        assertTrue(
            CallRecordingAnalyzer.toUserFriendlyErrorMessage(
                IllegalStateException("HTTP 429 quota exceeded")
            ).contains("busy")
        )
    }
}
