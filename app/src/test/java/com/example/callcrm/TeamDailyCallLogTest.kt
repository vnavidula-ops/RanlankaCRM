package com.example.callcrm

import com.example.callcrm.data.FirestoreRestCodec
import com.example.callcrm.data.TeamDailyCallLogCodec
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmUserAccount
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.model.CrmWebSettings
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.model.TeamMemberDailyLog
import com.example.callcrm.model.TodayTempRecording
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TeamDailyCallLogTest {

    @Test
    fun sanitizeOwnerDocId_handlesSpecialCharsAndBlank() {
        assertEquals("daily_log_user_123_abc", TeamDailyCallLogCodec.sanitizeOwnerDocId("user.123@abc"))
        assertEquals("daily_log_unknown_user", TeamDailyCallLogCodec.sanitizeOwnerDocId("   "))
        val veryLong = "a".repeat(90)
        val sanitized = TeamDailyCallLogCodec.sanitizeOwnerDocId(veryLong)
        assertTrue(sanitized.startsWith(TeamDailyCallLogCodec.DOC_PREFIX))
        assertEquals(TeamDailyCallLogCodec.DOC_PREFIX.length + 60, sanitized.length)
    }

    @Test
    fun buildFromDeviceCalls_filtersTodayCountsSavedAndLinksUploadedAudio() {
        val today = "2026-12-30"
        val ownerUid = "staff_01"
        val savedCall = DeviceCallLogEntry(
            id = "c1",
            name = "Nimal Perera",
            phone = "0771234567",
            direction = "Incoming",
            durationText = "2m 10s",
            durationSeconds = 130L,
            timestampMillis = 2000L,
            callDate = today,
            time = "10:15",
            simSlot = 0,
            simCompanyHint = "CMG",
            isSavedOnCallDate = true
        )
        val unsavedCall = DeviceCallLogEntry(
            id = "c2",
            name = "Kamal Silva",
            phone = "0719876543",
            direction = "Outgoing",
            durationText = "0m 45s",
            durationSeconds = 45L,
            timestampMillis = 3000L,
            callDate = today,
            time = "11:05",
            simSlot = 1,
            simCompanyHint = "JE",
            isSavedOnCallDate = false
        )
        val yesterdayCall = unsavedCall.copy(id = "c_old", callDate = "2026-12-29", timestampMillis = 1000L)

        val tempKey = TeamDailyCallLogCodec.buildTempRecordingKey(today, ownerUid, "c2", 3000L)
        val uploadedMeta = mapOf(
            tempKey to TodayTempRecording(
                id = tempKey,
                callDate = today,
                storageBucket = "call-and-visit-crm.firebasestorage.app",
                storagePath = "today_temp_recordings/JE/$tempKey.m4a",
                fileName = "kamal_call.m4a",
                mimeType = "audio/mp4",
                sizeBytes = 51200L,
                uploadedAtMs = 3500L
            )
        )

        val log = TeamDailyCallLogCodec.buildFromDeviceCalls(
            ownerUid = ownerUid,
            ownerName = "Ruwan",
            ownerEmail = "ruwan@ranlankacrm.com",
            ownerRole = "STAFF",
            today = today,
            lastSyncedAt = "$today 11:10",
            lastSyncedMillis = 4000L,
            deviceCalls = listOf(savedCall, unsavedCall, yesterdayCall),
            uploadedAudioByKey = uploadedMeta
        )

        assertEquals(2, log.totalRawCalls)
        assertEquals(1, log.savedCallsCount)
        assertEquals(1, log.notSavedCallsCount)
        assertEquals(1, log.recordingsCount)
        assertEquals("c2", log.calls.first().id)
        assertEquals("today_temp_recordings/JE/$tempKey.m4a", log.calls.first().recordingStoragePath)
        assertFalse(log.calls.first().isSaved)
        assertTrue(log.calls.last().isSaved)
    }

    @Test
    fun buildPatchBody_neverContainsAudioDateAndRoundTripsCleanly() {
        val today = "2026-12-30"
        val original = TeamDailyCallLogCodec.buildFromDeviceCalls(
            ownerUid = "mgr_02",
            ownerName = "Kasun",
            ownerEmail = "kasun@ranlankacrm.com",
            ownerRole = "MANAGER",
            today = today,
            lastSyncedAt = "$today 14:20",
            lastSyncedMillis = 9999L,
            deviceCalls = listOf(
                DeviceCallLogEntry(
                    id = "m1",
                    name = "Saman",
                    phone = "0775551111",
                    direction = "Incoming",
                    durationText = "1m 05s",
                    durationSeconds = 65L,
                    timestampMillis = 9000L,
                    callDate = today,
                    time = "14:15",
                    isSavedOnCallDate = true,
                    recordingStorageBucket = "call-and-visit-crm.firebasestorage.app",
                    recordingStoragePath = "today_temp_recordings/CMG/m1.m4a",
                    recordingName = "m1.m4a",
                    recordingMimeType = "audio/mp4",
                    recordingSizeBytes = 12345L,
                    recordingTimestampMillis = 9100L
                )
            ),
            uploadedAudioByKey = emptyMap()
        )

        val patchJson = TeamDailyCallLogCodec.buildPatchBody(original)
        // Must NEVER contain `audioDate` so legacy Web CRM chunk loader is unaffected
        assertFalse(patchJson.contains("\"audioDate\""))
        assertTrue(patchJson.contains(TeamDailyCallLogCodec.LOG_TYPE_VALUE))

        val parsed = TeamDailyCallLogCodec.parseDocumentJson(patchJson)
        assertNotNull(parsed)
        assertEquals("mgr_02", parsed!!.ownerUid)
        assertEquals("MANAGER", parsed.ownerRole)
        assertEquals(1, parsed.totalRawCalls)
        assertEquals(1, parsed.savedCallsCount)
        assertEquals(0, parsed.notSavedCallsCount)
        assertEquals(1, parsed.recordingsCount)
        assertEquals("today_temp_recordings/CMG/m1.m4a", parsed.calls.first().recordingStoragePath)
        assertTrue(parsed.calls.first().isSaved)

        val runQueryJson = JSONArray()
            .put(JSONObject().put("document", JSONObject(patchJson)))
            .toString()
        val queried = TeamDailyCallLogCodec.parseRunQueryResponse(runQueryJson)
        assertEquals(1, queried.size)
        assertEquals("Kasun", queried.first().ownerName)
    }

    @Test
    fun filterTodayLogs_separatesTodayFromExpired() {
        val today = "2026-12-30"
        val logs = listOf(
            TeamMemberDailyLog(ownerUid = "u1", ownerName = "A", logDate = today, totalRawCalls = 3, lastSyncedMillis = 200L),
            TeamMemberDailyLog(ownerUid = "u2", ownerName = "B", logDate = "2026-12-29", totalRawCalls = 5, lastSyncedMillis = 100L),
            TeamMemberDailyLog(ownerUid = "u3", ownerName = "C", logDate = today, totalRawCalls = 0, lastSyncedMillis = 500L)
        )
        val (active, expired) = TeamDailyCallLogCodec.filterTodayLogs(logs, today)
        assertEquals(listOf("u1", "u3"), active.map { it.ownerUid })
        assertEquals(listOf("u2"), expired.map { it.ownerUid })
    }

    @Test
    fun accessControl_allowsAssignedManagerToViewOnlyAssignedBossAndAdminLogs() {
        val bossA = CrmUserAccount(
            uid = "uid_boss_a",
            email = "bossa@ranlankacrm.com",
            displayName = "Boss A",
            role = CrmUserRole.ADMIN
        )
        val bossB = CrmUserAccount(
            uid = "uid_boss_b",
            email = "bossb@ranlankacrm.com",
            displayName = "Boss B",
            role = CrmUserRole.ADMIN
        )
        val managerA = CrmUserAccount(
            uid = "uid_mgr_a",
            email = "managera@ranlankacrm.com",
            displayName = "Manager A",
            role = CrmUserRole.ADMIN,
            viewableCallLogEmails = listOf("BOSSA@ranlankacrm.com", "managera@ranlankacrm.com")
        )
        val staffUnassigned = CrmUserAccount(
            uid = "uid_staff_1",
            email = "staff1@ranlankacrm.com",
            displayName = "Staff 1",
            role = CrmUserRole.STAFF
        )
        val config = CrmAccessControlConfig(accounts = listOf(bossA, bossB, managerA, staffUnassigned))

        val managerSession = AuthSessionState(
            activeRole = CrmUserRole.ADMIN,
            adminVerified = true,
            isAccountSignedIn = true,
            accountUid = "uid_mgr_a",
            accountEmail = "managera@ranlankacrm.com"
        )
        val superAdminSession = AuthSessionState(
            activeRole = CrmUserRole.SUPER_ADMIN,
            adminVerified = true,
            isAccountSignedIn = true,
            accountEmail = "admin@ranlankacrm.com"
        )
        val staffSession = AuthSessionState(
            activeRole = CrmUserRole.STAFF,
            isAccountSignedIn = true,
            accountUid = "uid_staff_1",
            accountEmail = "staff1@ranlankacrm.com"
        )

        // Manager A can view Boss A (self filtered out), NOT Boss B
        assertEquals(setOf("bossa@ranlankacrm.com"), config.assignedCallLogTargetEmailsForSession(managerSession))
        assertTrue(config.canViewAnyAssignedCallLogs(managerSession))
        assertTrue(config.canSessionViewMemberLog(managerSession, "bossa@ranlankacrm.com", "uid_boss_a"))
        assertTrue(config.canSessionViewMemberLog(managerSession, "", "uid_boss_a"))
        assertFalse(config.canSessionViewMemberLog(managerSession, "bossb@ranlankacrm.com", "uid_boss_b"))

        // Super Admin can view everyone
        assertTrue(config.canViewAnyAssignedCallLogs(superAdminSession))
        assertTrue(config.canSessionViewMemberLog(superAdminSession, "bossb@ranlankacrm.com", "uid_boss_b"))

        // Unassigned staff cannot view anyone
        assertFalse(config.canViewAnyAssignedCallLogs(staffSession))
        assertFalse(config.canSessionViewMemberLog(staffSession, "bossa@ranlankacrm.com", "uid_boss_a"))

        // Unassigned ADMIN cannot view other Admins' or Staff's raw call logs/recordings
        val unassignedAdminSession = AuthSessionState(
            activeRole = CrmUserRole.ADMIN,
            adminVerified = true,
            isAccountSignedIn = true,
            accountUid = "uid_boss_a",
            accountEmail = "bossa@ranlankacrm.com"
        )
        assertFalse(config.canViewAnyAssignedCallLogs(unassignedAdminSession))
        assertFalse(config.canSessionViewMemberLog(unassignedAdminSession, "bossb@ranlankacrm.com", "uid_boss_b"))
        assertFalse(config.canSessionViewMemberLog(unassignedAdminSession, "staff1@ranlankacrm.com", "uid_staff_1"))

        // Unassigned BOSS cannot view Admins' or Staff's raw call logs/recordings
        val unassignedBossSession = AuthSessionState(
            activeRole = CrmUserRole.BOSS,
            isAccountSignedIn = true,
            accountUid = "uid_boss_unassigned",
            accountEmail = "bossunassigned@ranlankacrm.com"
        )
        assertFalse(config.canViewAnyAssignedCallLogs(unassignedBossSession))
        assertFalse(config.canSessionViewMemberLog(unassignedBossSession, "bossa@ranlankacrm.com", "uid_boss_a"))
        assertFalse(config.canSessionViewMemberLog(unassignedBossSession, "staff1@ranlankacrm.com", "uid_staff_1"))

        // Round-trip through FirestoreRestCodec preserves viewableCallLogEmails
        val patch = FirestoreRestCodec.buildAccessControlPatchBody(config, CrmWebSettings())
        assertTrue(patch.contains("viewableCallLogEmails"))
        assertTrue(patch.contains("bossa@ranlankacrm.com"))
    }
}
