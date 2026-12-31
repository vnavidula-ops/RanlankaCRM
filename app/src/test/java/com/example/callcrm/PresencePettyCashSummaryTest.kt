package com.example.callcrm

import com.example.callcrm.data.PettyCashCodec
import com.example.callcrm.data.TeamPresenceCodec
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmUserAccount
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.model.PettyCashEntry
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
class PresencePettyCashSummaryTest {

    @Test
    fun presenceCodecTracksOnlineOffAndMonthlyActiveDaysWithoutAudioDate() {
        val morning = TeamPresenceCodec.recordHeartbeat(
            existing = null,
            ownerUid = "u1",
            ownerEmail = "staff@example.com",
            ownerName = "Kasun",
            ownerRole = "STAFF",
            nowDate = "2026-12-05",
            nowTime = "09:10",
            nowMs = 1_000L,
            isOnline = true
        )
        val offline = TeamPresenceCodec.recordHeartbeat(
            existing = morning,
            ownerUid = "u1",
            ownerEmail = "staff@example.com",
            ownerName = "Kasun",
            ownerRole = "STAFF",
            nowDate = "2026-12-05",
            nowTime = "17:45",
            nowMs = 2_000L,
            isOnline = false
        )
        val nextDay = TeamPresenceCodec.recordHeartbeat(
            existing = offline,
            ownerUid = "u1",
            ownerEmail = "staff@example.com",
            ownerName = "Kasun",
            ownerRole = "STAFF",
            nowDate = "2026-12-06",
            nowTime = "09:05",
            nowMs = 3_000L,
            isOnline = true
        )
        assertEquals("09:10", offline.firstOnlineAtToday)
        assertEquals("17:45", offline.lastOfflineAtToday)
        assertEquals(2, nextDay.monthlyActiveDaysCount("2026-12"))

        val json = TeamPresenceCodec.buildPatchBody(nextDay)
        assertFalse("Presence docs must never emit audioDate", json.contains("\"audioDate\""))

        val parsed = TeamPresenceCodec.parseDocumentJson("""{"name":"projects/p/databases/(default)/documents/crm_records/presence_u1","fields":${json.substringAfter("\"fields\":").removeSuffix("}")}}""")
        assertNotNull(parsed)
        assertEquals("09:05", parsed!!.firstOnlineAtToday)
        assertEquals(2, parsed.monthlyActiveDaysCount("2026-12"))

        val stripped = TeamPresenceCodec.stripForManagerialViewer(nextDay, nowMs = 3_500L, today = "2026-12-06")
        assertTrue(stripped.isOnline)
        assertEquals("", stripped.firstOnlineAtToday)
        assertEquals("", stripped.lastOfflineAtToday)
        assertTrue(stripped.activeDates.isEmpty())
    }

    @Test
    fun pettyCashCodecRoundTripsAndComputesTotalsWithoutAudioDate() {
        val deposit = PettyCashEntry(
            id = "pc_1",
            date = "2026-12-06",
            time = "10:00",
            type = PettyCashEntry.TYPE_DEPOSIT,
            amountLkr = 50_000.0,
            company = "Cash My Gold (CMG)",
            branch = "Nawala",
            description = "Opening cash float",
            ownerUid = "s1",
            ownerName = "Nimal",
            ownerEmail = "nimal@example.com",
            ownerRole = "STAFF",
            createdAtMs = 100L
        )
        val expense = deposit.copy(
            id = "pc_2",
            type = PettyCashEntry.TYPE_EXPENSE,
            amountLkr = 12_500.0,
            description = "Courier delivery",
            createdAtMs = 200L
        )
        val totals = PettyCashCodec.computeTotals(listOf(deposit, expense))
        assertEquals(50_000.0, totals.totalDepositsLkr, 0.01)
        assertEquals(12_500.0, totals.totalExpensesLkr, 0.01)
        assertEquals(37_500.0, totals.netBalanceLkr, 0.01)

        val json = PettyCashCodec.buildPatchBody(expense)
        assertFalse("Petty cash docs must never emit audioDate", json.contains("\"audioDate\""))

        val parsed = PettyCashCodec.parseDocumentJson("""{"name":"projects/p/databases/(default)/documents/crm_records/petty_cash_pc_2","fields":${json.substringAfter("\"fields\":").removeSuffix("}")}}""")
        assertNotNull(parsed)
        assertTrue(parsed!!.isExpense)
        assertEquals(12_500.0, parsed.amountLkr, 0.01)
    }

    @Test
    fun canSessionViewAllSummaryHonorsExplicitSuperAdminGrantOnly() {
        val access = CrmAccessControlConfig(
            accounts = listOf(
                CrmUserAccount(uid = "a1", email = "selected@co.com", role = CrmUserRole.ADMIN, canViewAllSummary = true, active = true),
                CrmUserAccount(uid = "a2", email = "regular@co.com", role = CrmUserRole.ADMIN, canViewAllSummary = false, active = true),
                CrmUserAccount(uid = "b1", email = "boss@co.com", role = CrmUserRole.BOSS, canViewAllSummary = false, active = true),
                CrmUserAccount(uid = "s1", email = "staff@co.com", role = CrmUserRole.STAFF, canViewAllSummary = false, active = true)
            )
        )
        val superSession = AuthSessionState(activeRole = CrmUserRole.SUPER_ADMIN, adminVerified = true, isAccountSignedIn = true, accountEmail = "owner@co.com")
        val selectedAdmin = AuthSessionState(activeRole = CrmUserRole.ADMIN, adminVerified = true, isAccountSignedIn = true, accountUid = "a1", accountEmail = "selected@co.com")
        val regularAdmin = AuthSessionState(activeRole = CrmUserRole.ADMIN, adminVerified = true, isAccountSignedIn = true, accountUid = "a2", accountEmail = "regular@co.com")
        val boss = AuthSessionState(activeRole = CrmUserRole.BOSS, isAccountSignedIn = true, accountUid = "b1", accountEmail = "boss@co.com")
        val staff = AuthSessionState(activeRole = CrmUserRole.STAFF, isAccountSignedIn = true, accountUid = "s1", accountEmail = "staff@co.com")

        assertTrue(access.canSessionViewAllSummary(superSession))
        assertTrue(access.canSessionViewAllSummary(selectedAdmin))
        assertFalse(access.canSessionViewAllSummary(regularAdmin))
        assertFalse(access.canSessionViewAllSummary(boss))
        assertFalse(access.canSessionViewAllSummary(staff))

        assertTrue(access.isManagerialSession(superSession))
        assertTrue(access.isManagerialSession(regularAdmin))
        assertTrue(access.isManagerialSession(boss))
        assertFalse(access.isManagerialSession(staff))
    }

    @Test
    fun presenceFilterForViewer_scopesNormalAdminAndExcludesSuperAdmin() {
        val today = "2026-12-30"
        val nowMs = 1_000_000L
        val access = CrmAccessControlConfig(
            accounts = listOf(
                CrmUserAccount(
                    uid = "adm_je",
                    email = "adminje@co.com",
                    role = CrmUserRole.ADMIN,
                    assignedCompanies = listOf("Jewell Exchange (JE)"),
                    active = true
                ),
                CrmUserAccount(
                    uid = "st_je",
                    email = "staffje@co.com",
                    role = CrmUserRole.STAFF,
                    assignedCompanies = listOf("Jewell Exchange (JE)"),
                    active = true
                ),
                CrmUserAccount(
                    uid = "st_cmg",
                    email = "staffcmg@co.com",
                    role = CrmUserRole.STAFF,
                    assignedCompanies = listOf("Cash My Gold (CMG)"),
                    active = true
                )
            )
        )
        val raw = listOf(
            TeamPresenceCodec.recordHeartbeat(null, "super_1", "owner@co.com", "Owner", "SUPER_ADMIN", today, "08:30", nowMs, true),
            TeamPresenceCodec.recordHeartbeat(null, "st_je", "staffje@co.com", "Kasun JE", "STAFF", today, "09:00", nowMs, true),
            TeamPresenceCodec.recordHeartbeat(null, "st_cmg", "staffcmg@co.com", "Nimal CMG", "STAFF", today, "09:05", nowMs, true)
        )

        val superSession = AuthSessionState(activeRole = CrmUserRole.SUPER_ADMIN, adminVerified = true, isAccountSignedIn = true, accountEmail = "owner@co.com")
        val jeAdminSession = AuthSessionState(activeRole = CrmUserRole.ADMIN, adminVerified = true, isAccountSignedIn = true, accountUid = "adm_je", accountEmail = "adminje@co.com")
        val staffSession = AuthSessionState(activeRole = CrmUserRole.STAFF, isAccountSignedIn = true, accountUid = "st_je", accountEmail = "staffje@co.com")

        val superView = TeamPresenceCodec.filterForViewer(raw, superSession, access, nowMs, today)
        assertEquals(3, superView.size)
        assertEquals("09:00", superView.first { it.ownerUid == "st_je" }.firstOnlineAtToday)

        val adminJeView = TeamPresenceCodec.filterForViewer(raw, jeAdminSession, access, nowMs, today)
        assertEquals(1, adminJeView.size)
        assertEquals("st_je", adminJeView.first().ownerUid)
        assertEquals("", adminJeView.first().firstOnlineAtToday)
        assertTrue(adminJeView.first().activeDates.isEmpty())

        val staffView = TeamPresenceCodec.filterForViewer(raw, staffSession, access, nowMs, today)
        assertTrue(staffView.isEmpty())
    }
}
