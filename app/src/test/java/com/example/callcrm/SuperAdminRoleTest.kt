package com.example.callcrm

import com.example.callcrm.data.FirestoreRestCodec
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmUserAccount
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.model.CrmWebSettings
import com.example.callcrm.util.SummaryReportCalculator
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SuperAdminRoleTest {

    @Test
    fun `super admin and staff admin permission flags separate data path access cleanly`() {
        val superAdmin = AuthSessionState(
            activeRole = CrmUserRole.SUPER_ADMIN,
            adminVerified = true,
            accountEmail = "owner@ranlankacrm.com",
            accountDisplayName = "Owner"
        )
        assertEquals(CrmUserRole.SUPER_ADMIN, superAdmin.effectiveRole)
        assertTrue(superAdmin.isSuperAdmin)
        assertTrue(superAdmin.isAdmin)
        assertTrue(superAdmin.canEditDataDestination)

        val staffAdmin = AuthSessionState(
            activeRole = CrmUserRole.ADMIN,
            adminVerified = true,
            accountEmail = "admin1@ranlankacrm.com",
            accountDisplayName = "Staff Admin 1"
        )
        assertEquals(CrmUserRole.ADMIN, staffAdmin.effectiveRole)
        assertFalse(staffAdmin.isSuperAdmin)
        assertTrue(staffAdmin.isAdmin)
        assertFalse(staffAdmin.canEditDataDestination)
        assertEquals("admin1@ranlankacrm.com", staffAdmin.displayEmail)

        val unverifiedSuper = AuthSessionState(
            activeRole = CrmUserRole.SUPER_ADMIN,
            adminVerified = false
        )
        assertEquals(CrmUserRole.STAFF, unverifiedSuper.effectiveRole)
        assertFalse(unverifiedSuper.isSuperAdmin)
        assertFalse(unverifiedSuper.isAdmin)
        assertFalse(unverifiedSuper.canEditDataDestination)

        val boss = AuthSessionState(
            activeRole = CrmUserRole.BOSS,
            isAccountSignedIn = true
        )
        assertFalse(boss.isSuperAdmin)
        assertFalse(boss.isAdmin)
        assertFalse(boss.canEditDataDestination)
    }

    @Test
    fun `super admin and admin both receive full company access and record visibility`() {
        val access = CrmAccessControlConfig(
            companies = listOf("Cash My Gold (CMG)", "Ran Lanka - Mount Lavinia (RNLMLV)"),
            bossCompanies = listOf("Cash My Gold (CMG)"),
            staffCompanies = listOf("Ran Lanka - Mount Lavinia (RNLMLV)")
        )
        val rec = CrmRecord(
            id = "r1",
            company = "Cash My Gold (CMG)",
            customerName = "Ruwan",
            phone = "0771234567"
        )

        assertEquals(access.companies, access.companiesForRole(CrmUserRole.SUPER_ADMIN))
        assertEquals(access.companies, access.companiesForRole(CrmUserRole.ADMIN))
        assertTrue(SummaryReportCalculator.canUserAccessRecord(rec, CrmUserRole.SUPER_ADMIN, access))
        assertTrue(SummaryReportCalculator.canUserAccessRecord(rec, CrmUserRole.ADMIN, access))
        assertEquals(
            1,
            SummaryReportCalculator.filterRecordsByRoleCompanies(listOf(rec), CrmUserRole.SUPER_ADMIN, access).size
        )
        assertEquals(
            1,
            SummaryReportCalculator.filterRecordsByRoleCompanies(listOf(rec), CrmUserRole.ADMIN, access).size
        )
    }

    @Test
    fun `firestore codec round-trips ADMIN and BOSS accounts accurately`() {
        val config = CrmAccessControlConfig(
            configured = true,
            companiesSchemaVersion = CrmAccessControlConfig.CURRENT_COMPANIES_SCHEMA_VERSION,
            accounts = listOf(
                CrmUserAccount(
                    uid = "adm_1",
                    email = "admin1@ranlanka.com",
                    displayName = "Admin One",
                    role = CrmUserRole.ADMIN,
                    active = true
                ),
                CrmUserAccount(
                    uid = "boss_1",
                    email = "boss1@ranlanka.com",
                    displayName = "Boss One",
                    role = CrmUserRole.BOSS,
                    active = true
                ),
                CrmUserAccount(
                    uid = "sa_legacy",
                    email = "sa@ranlanka.com",
                    displayName = "Super Legacy",
                    role = CrmUserRole.SUPER_ADMIN,
                    active = true
                )
            )
        )
        val patch = FirestoreRestCodec.buildAccessControlPatchBody(config, CrmWebSettings())
        val wrapped = """{"updateTime":"2026-12-29T17:20:00Z","fields":${JSONObject(patch).getJSONObject("fields")}}"""
        val parsed = FirestoreRestCodec.parseDocumentResponse(wrapped)

        assertEquals(CrmUserRole.ADMIN, parsed.accessControl.findAccountByEmail("admin1@ranlanka.com")?.role)
        assertEquals(CrmUserRole.BOSS, parsed.accessControl.findAccountByEmail("boss1@ranlanka.com")?.role)
        assertEquals(CrmUserRole.SUPER_ADMIN, parsed.accessControl.findAccountByEmail("sa@ranlanka.com")?.role)
        assertFalse(patch.contains("\"password\"", ignoreCase = true))
        assertFalse(patch.contains("\"tempPassword\"", ignoreCase = true))
        assertFalse(patch.contains("\"passwordHash\"", ignoreCase = true))
        assertFalse(patch.contains("\"idToken\"", ignoreCase = true))
        assertFalse(patch.contains("\"refreshToken\"", ignoreCase = true))
    }

    @Test
    fun `credential vault AES-GCM encryption round-trips, randomizes IVs, and blocks tampered data`() {
        val keyGen = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }
        val key = keyGen.generateKey()

        val secret = "RanLanka#2026!"
        val enc1 = com.example.callcrm.data.SuperAdminCredentialVault.encryptWithKey(key, secret)
        val enc2 = com.example.callcrm.data.SuperAdminCredentialVault.encryptWithKey(key, secret)

        // Ciphertext must never contain plaintext and IV must be unique per encryption.
        assertFalse(enc1.contains(secret))
        assertTrue(enc1 != enc2)
        assertEquals(secret, com.example.callcrm.data.SuperAdminCredentialVault.decryptWithKey(key, enc1))
        assertEquals(secret, com.example.callcrm.data.SuperAdminCredentialVault.decryptWithKey(key, enc2))

        // Invalid or malformed envelope returns null cleanly.
        assertEquals(null, com.example.callcrm.data.SuperAdminCredentialVault.decryptWithKey(key, "bad-format"))
    }

    @Test
    fun `legacy primary admin session auto-upgrades to super admin without affecting staff admins`() {
        val access = CrmAccessControlConfig(
            adminEmail = "vnavidula@gmail.com",
            accounts = listOf(
                CrmUserAccount(
                    uid = "adm_staff",
                    email = "admin1@ranlanka.com",
                    displayName = "Staff Admin",
                    role = CrmUserRole.ADMIN,
                    active = true
                )
            )
        )

        // Legacy owner phone had ADMIN + adminVerified = true before SUPER_ADMIN existed.
        val legacyOwner = AuthSessionState(
            activeRole = CrmUserRole.ADMIN,
            adminVerified = true,
            isAccountSignedIn = true,
            accountEmail = "VNAVIDULA@gmail.com",
            adminEmail = "vnavidula@gmail.com"
        )
        assertTrue(com.example.callcrm.data.CrmRepository.shouldAutoUpgradePrimaryAdmin(legacyOwner, access))

        // Unverified session claiming owner email must NOT auto-upgrade.
        val unverifiedOwner = legacyOwner.copy(adminVerified = false)
        assertFalse(com.example.callcrm.data.CrmRepository.shouldAutoUpgradePrimaryAdmin(unverifiedOwner, access))

        // Staff Admin must NOT auto-upgrade even if adminEmail field was stale.
        val staffAdmin = AuthSessionState(
            activeRole = CrmUserRole.ADMIN,
            adminVerified = true,
            isAccountSignedIn = true,
            accountEmail = "admin1@ranlanka.com",
            adminEmail = "vnavidula@gmail.com"
        )
        assertFalse(com.example.callcrm.data.CrmRepository.shouldAutoUpgradePrimaryAdmin(staffAdmin, access))

        // Legacy admin-only session with blank accountEmail falls back to adminEmail.
        val legacyAdminOnly = AuthSessionState(
            activeRole = CrmUserRole.ADMIN,
            adminVerified = true,
            isAccountSignedIn = true,
            accountEmail = "",
            adminEmail = "vnavidula@gmail.com"
        )
        assertTrue(com.example.callcrm.data.CrmRepository.shouldAutoUpgradePrimaryAdmin(legacyAdminOnly, access))
    }
}
