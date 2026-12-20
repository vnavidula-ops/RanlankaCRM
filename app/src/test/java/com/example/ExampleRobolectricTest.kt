package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.callcrm.ai.PhotoDealExtractor
import com.example.callcrm.data.FirestoreRestCodec
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmWebSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("CallCRM", appName)
  }

  @Test
  fun `accessControl patch json serializes dynamic companies without overwriting records`() {
    val accessConfig = CrmAccessControlConfig(
      companies = listOf("Cash My Gold (CMG)", "Ran Lanka – Mount Lavinia (RNL)"),
      bossCompanies = listOf("Cash My Gold (CMG)", "Ran Lanka – Mount Lavinia (RNL)"),
      managerCompanies = listOf("Cash My Gold (CMG)"),
      staffCompanies = listOf("Ran Lanka – Mount Lavinia (RNL)"),
      configured = true
    )
    val patchJson = FirestoreRestCodec.buildAccessControlPatchBody(accessConfig, CrmWebSettings())
    assertTrue(patchJson.contains("accessControl"))
    assertTrue(patchJson.contains("Ran Lanka - Mount Lavinia (RNLMLV)"))
    assertFalse(patchJson.contains("\"records\""))
  }

  @Test
  fun `photo deal extractor normalizes companies, branches, dates, and amounts`() {
    val sampleJson = """
      {
        "customerName": "ruwan jayasuriya",
        "phone": "0771234567",
        "nic": "951234567v",
        "company": "RNLMLV",
        "branch": "mount lavinia",
        "itemType": "Gold Jewellery",
        "jewelleryDetails": "22k chain and 2 bangles",
        "weightGrams": 16.5,
        "purityKarat": "22K",
        "pricePerGram": 25000.0,
        "totalAmountLkr": 412500.0,
        "transactionDate": "18/12/2026",
        "notes": "Receipt #RL-441",
        "staffMember": "nimal perera"
      }
    """.trimIndent()

    val extracted = PhotoDealExtractor.parseExtractedJson(
      rawJson = sampleJson,
      availableCompanies = CrmWebSettings.DEFAULT_COMPANIES,
      availableBranches = CrmWebSettings.SHOWROOM_BRANCHES
    )

    assertEquals("Ruwan Jayasuriya", extracted.customerName)
    assertEquals("0771234567", extracted.phone)
    assertEquals("951234567V", extracted.nic)
    assertEquals("Ran Lanka - Mount Lavinia (RNLMLV)", extracted.company)
    assertEquals("Mount Lavinia", extracted.branch)
    assertEquals("Gold Jewellery", extracted.itemType)
    assertEquals(16.5, extracted.weightGrams, 0.001)
    assertEquals("22K", extracted.purityKarat)
    assertEquals(25000.0, extracted.pricePerGram, 0.01)
    assertEquals(412500.0, extracted.totalAmountLkr, 0.01)
    assertEquals("2026-12-18", extracted.transactionDate)
    assertEquals("Receipt #RL-441", extracted.notes)
    assertEquals("Nimal Perera", extracted.staffMember)
  }

  @Test
  fun `photo deal extractor handles formatted currency strings, nulls, and friendly errors`() {
    val wrappedJson = """
      ```json
      {
        "customerName": "kasun silva",
        "phone": "0712223334",
        "weightGrams": "8.25g",
        "pricePerGram": null,
        "totalAmountLkr": "Rs. 210,500.50"
      }
      ```
    """.trimIndent()

    val parsed = PhotoDealExtractor.parseExtractedJson(
      rawJson = wrappedJson,
      availableCompanies = CrmWebSettings.DEFAULT_COMPANIES,
      availableBranches = CrmWebSettings.SHOWROOM_BRANCHES
    )
    assertEquals("Kasun Silva", parsed.customerName)
    assertEquals(8.25, parsed.weightGrams, 0.001)
    assertEquals(0.0, parsed.pricePerGram, 0.001)
    assertEquals(210500.50, parsed.totalAmountLkr, 0.01)

    val appCheckMsg = PhotoDealExtractor.toUserFriendlyErrorMessage(
      IllegalStateException("HTTP 403 Firebase App Check token invalid")
    )
    assertTrue(appCheckMsg.contains("App Check 403"))
  }

  @Test
  fun `app check helper commits intent debug token synchronously`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val intent = android.content.Intent().apply {
      putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", "test-debug-token-1234")
    }
    com.example.callcrm.ai.configureAppCheck(context, intent)
    val meta = context.getSharedPreferences("callcrm_appcheck_meta", Context.MODE_PRIVATE)
    assertTrue(meta.getBoolean("harness_debug_token_active", false))
  }

  @Test
  fun `legacy 2-company firestore accessControl restores all 7 companies while preserving intentional restrictions`() {
    val legacyDoc = """
      {
        "updateTime": "2026-12-18T00:00:00Z",
        "fields": {
          "settings": {
            "mapValue": {
              "fields": {
                "companies": {
                  "arrayValue": {
                    "values": [
                      {"stringValue": "Ran Lanka - Mount Lavinia (RNLMLV)"},
                      {"stringValue": "Ran Lanka - Nawala (RNLNWL)"}
                    ]
                  }
                }
              }
            }
          },
          "accessControl": {
            "mapValue": {
              "fields": {
                "configured": {"booleanValue": true},
                "companies": {
                  "arrayValue": {
                    "values": [
                      {"stringValue": "Ran Lanka - Mount Lavinia (RNLMLV)"},
                      {"stringValue": "Ran Lanka - Nawala (RNLNWL)"}
                    ]
                  }
                },
                "bossCompanies": {
                  "arrayValue": {
                    "values": [
                      {"stringValue": "Ran Lanka - Mount Lavinia (RNLMLV)"},
                      {"stringValue": "Ran Lanka - Nawala (RNLNWL)"}
                    ]
                  }
                },
                "managerCompanies": {
                  "arrayValue": {
                    "values": [
                      {"stringValue": "Ran Lanka - Mount Lavinia (RNLMLV)"},
                      {"stringValue": "Ran Lanka - Nawala (RNLNWL)"}
                    ]
                  }
                },
                "staffCompanies": {
                  "arrayValue": {
                    "values": [
                      {"stringValue": "Ran Lanka - Mount Lavinia (RNLMLV)"},
                      {"stringValue": "Ran Lanka - Nawala (RNLNWL)"}
                    ]
                  }
                }
              }
            }
          }
        }
      }
    """.trimIndent()

    val parsedLegacy = FirestoreRestCodec.parseDocumentResponse(legacyDoc)
    val expectedCodes = setOf("CMG", "JE", "RNLMLV", "RNLNWL", "C4G", "GB", "3CX")
    assertEquals(expectedCodes, parsedLegacy.settings.companies.map { com.example.callcrm.util.FormatUtils.extractCompanyCode(it) }.toSet())
    assertEquals(expectedCodes, parsedLegacy.accessControl.companies.map { com.example.callcrm.util.FormatUtils.extractCompanyCode(it) }.toSet())
    assertEquals(expectedCodes, parsedLegacy.accessControl.companiesForRole(com.example.callcrm.model.CrmUserRole.BOSS).map { com.example.callcrm.util.FormatUtils.extractCompanyCode(it) }.toSet())
    assertEquals(expectedCodes, parsedLegacy.accessControl.companiesForRole(com.example.callcrm.model.CrmUserRole.MANAGER).map { com.example.callcrm.util.FormatUtils.extractCompanyCode(it) }.toSet())
    assertEquals(expectedCodes, parsedLegacy.accessControl.companiesForRole(com.example.callcrm.model.CrmUserRole.STAFF).map { com.example.callcrm.util.FormatUtils.extractCompanyCode(it) }.toSet())

    val restrictedStaffDoc = """
      {
        "updateTime": "2026-12-18T00:00:00Z",
        "fields": {
          "accessControl": {
            "mapValue": {
              "fields": {
                "configured": {"booleanValue": true},
                "companies": {
                  "arrayValue": {
                    "values": [
                      {"stringValue": "Cash My Gold (CMG)"},
                      {"stringValue": "Jewell Exchange (JE)"},
                      {"stringValue": "Ran Lanka - Mount Lavinia (RNLMLV)"},
                      {"stringValue": "Ran Lanka - Nawala (RNLNWL)"},
                      {"stringValue": "Cash For Gold (C4G)"},
                      {"stringValue": "Gold Brothers (GB)"},
                      {"stringValue": "3CX"}
                    ]
                  }
                },
                "staffCompanies": {
                  "arrayValue": {
                    "values": [
                      {"stringValue": "Ran Lanka - Mount Lavinia (RNLMLV)"}
                    ]
                  }
                }
              }
            }
          }
        }
      }
    """.trimIndent()
    val parsedRestricted = FirestoreRestCodec.parseDocumentResponse(restrictedStaffDoc)
    assertEquals(
      listOf("Ran Lanka - Mount Lavinia (RNLMLV)"),
      parsedRestricted.accessControl.companiesForRole(com.example.callcrm.model.CrmUserRole.STAFF)
    )
  }

  @Test
  fun `ran lanka variants deduplicate to 2 entries and admin schema v2 persists deletes and custom branches`() {
    val messy = listOf(
      "RNLMLV",
      "rnlmvl",
      "Ran Lanka - Mount Lavinia (RNLMLV)",
      "Ran Lanka – Mount Lavinia (RNL)",
      "RNLNWL",
      "rnl - nwl",
      "Ran Lanka - Nawala (RNLNWL)",
      "Ran Lanka - Kandy (RNLKDY)",
      "Cash My Gold (CMG)",
      "CMG"
    )
    val cleaned = com.example.callcrm.util.FormatUtils.normalizeRanLankaCompanyList(messy, fallbackToDefaults = false)
    assertEquals(
      listOf(
        "Ran Lanka - Mount Lavinia (RNLMLV)",
        "Ran Lanka - Nawala (RNLNWL)",
        "Ran Lanka - Kandy (RNLKDY)",
        "Cash My Gold (CMG)"
      ),
      cleaned
    )

    // Schema v2 save where Admin deleted GB, C4G, 3CX and added Ran Lanka - Kandy (RNLKDY)
    val savedPatch = FirestoreRestCodec.buildAccessControlPatchBody(
      config = CrmAccessControlConfig(
        companies = listOf(
          "Cash My Gold (CMG)",
          "Jewell Exchange (JE)",
          "Ran Lanka - Mount Lavinia (RNLMLV)",
          "Ran Lanka - Nawala (RNLNWL)",
          "Ran Lanka - Kandy (RNLKDY)"
        ),
        bossCompanies = listOf(
          "Cash My Gold (CMG)",
          "Ran Lanka - Kandy (RNLKDY)"
        ),
        managerCompanies = listOf("Cash My Gold (CMG)"),
        staffCompanies = listOf("Ran Lanka - Nawala (RNLNWL)"),
        configured = true,
        companiesSchemaVersion = CrmAccessControlConfig.CURRENT_COMPANIES_SCHEMA_VERSION
      ),
      currentSettings = CrmWebSettings() // Still contains all 7 old companies
    )
    val wrappedDoc = """{"updateTime":"2026-12-18T00:00:00Z","fields":${org.json.JSONObject(savedPatch).getJSONObject("fields")}}"""
    val reparsed = FirestoreRestCodec.parseDocumentResponse(wrappedDoc)
    assertEquals(5, reparsed.accessControl.companies.size)
    assertEquals(5, reparsed.settings.companies.size)
    assertFalse(reparsed.accessControl.companies.any { it.contains("3CX") })
    assertFalse(reparsed.settings.companies.any { it.contains("Gold Brothers") })
    assertTrue(reparsed.accessControl.companies.contains("Ran Lanka - Kandy (RNLKDY)"))
    assertEquals(
      listOf("Ran Lanka - Nawala (RNLNWL)"),
      reparsed.accessControl.companiesForRole(com.example.callcrm.model.CrmUserRole.STAFF)
    )
  }

  @Test
  fun `team accounts round-trip through firestore without secrets and preserve on company saves`() {
    val config = CrmAccessControlConfig(
      companies = listOf(
        "Cash My Gold (CMG)",
        "Ran Lanka - Mount Lavinia (RNLMLV)",
        "Ran Lanka - Nawala (RNLNWL)"
      ),
      bossCompanies = listOf("Cash My Gold (CMG)", "Ran Lanka - Mount Lavinia (RNLMLV)"),
      managerCompanies = listOf("Ran Lanka - Mount Lavinia (RNLMLV)"),
      staffCompanies = listOf("Ran Lanka - Nawala (RNLNWL)"),
      configured = true,
      companiesSchemaVersion = CrmAccessControlConfig.CURRENT_COMPANIES_SCHEMA_VERSION,
      accounts = listOf(
        com.example.callcrm.model.CrmUserAccount(
          uid = "uid_boss_1",
          email = "Boss@RanLanka.com",
          displayName = "Ruwan Fernando",
          role = com.example.callcrm.model.CrmUserRole.BOSS,
          assignedCompanies = emptyList(),
          active = true,
          createdAt = "2026-12-18"
        ),
        com.example.callcrm.model.CrmUserAccount(
          uid = "uid_staff_1",
          email = "kasun@ranlanka.com",
          displayName = "Kasun Perera",
          role = com.example.callcrm.model.CrmUserRole.STAFF,
          assignedCompanies = listOf("Cash My Gold (CMG)"),
          active = false,
          createdAt = "2026-12-18"
        )
      )
    )

    val patchJson = FirestoreRestCodec.buildAccessControlPatchBody(config, CrmWebSettings())
    assertFalse(patchJson.contains("\"password\"", ignoreCase = true))
    assertFalse(patchJson.contains("\"tempPassword\"", ignoreCase = true))
    assertFalse(patchJson.contains("\"passwordHash\"", ignoreCase = true))
    assertFalse(patchJson.contains("\"idToken\"", ignoreCase = true))
    assertFalse(patchJson.contains("\"refreshToken\"", ignoreCase = true))

    val wrappedDoc = """{"updateTime":"2026-12-18T00:00:00Z","fields":${org.json.JSONObject(patchJson).getJSONObject("fields")}}"""
    val reparsed = FirestoreRestCodec.parseDocumentResponse(wrappedDoc)
    assertEquals(2, reparsed.accessControl.accounts.size)

    val boss = reparsed.accessControl.findAccountByEmail("boss@ranlanka.com")!!
    assertEquals("uid_boss_1", boss.uid)
    assertEquals("Ruwan Fernando", boss.displayName)
    assertEquals(com.example.callcrm.model.CrmUserRole.BOSS, boss.role)
    assertTrue(boss.active)
    assertTrue(boss.assignedCompanies.isEmpty())

    val staff = reparsed.accessControl.findAccountByEmail("kasun@ranlanka.com")!!
    assertEquals(com.example.callcrm.model.CrmUserRole.STAFF, staff.role)
    assertEquals(listOf("Cash My Gold (CMG)"), staff.assignedCompanies)
    assertFalse(staff.active)
  }

  @Test
  fun `companiesForSession respects per-user override and AuthSessionState tracks remembered identity`() {
    val access = CrmAccessControlConfig(
      companies = listOf("Cash My Gold (CMG)", "Ran Lanka - Mount Lavinia (RNLMLV)", "Ran Lanka - Nawala (RNLNWL)"),
      bossCompanies = listOf("Cash My Gold (CMG)", "Ran Lanka - Mount Lavinia (RNLMLV)"),
      staffCompanies = listOf("Ran Lanka - Nawala (RNLNWL)"),
      accounts = listOf(
        com.example.callcrm.model.CrmUserAccount(
          uid = "u1",
          email = "nimal@ranlanka.com",
          displayName = "Nimal Silva",
          role = com.example.callcrm.model.CrmUserRole.STAFF,
          assignedCompanies = listOf("Cash My Gold (CMG)")
        ),
        com.example.callcrm.model.CrmUserAccount(
          uid = "u2",
          email = "boss@ranlanka.com",
          displayName = "Boss Ranlanka",
          role = com.example.callcrm.model.CrmUserRole.BOSS,
          assignedCompanies = emptyList()
        )
      )
    )

    val staffSession = com.example.callcrm.model.AuthSessionState(
      activeRole = com.example.callcrm.model.CrmUserRole.STAFF,
      isAccountSignedIn = true,
      accountUid = "u1",
      accountEmail = "nimal@ranlanka.com",
      accountDisplayName = "Nimal Silva"
    )
    assertTrue(staffSession.isSignedIn)
    assertEquals("Nimal Silva", staffSession.effectiveDisplayName)
    assertEquals("u1", staffSession.effectiveUid())
    assertEquals(listOf("Cash My Gold (CMG)"), access.companiesForSession(staffSession))

    val bossSession = com.example.callcrm.model.AuthSessionState(
      activeRole = com.example.callcrm.model.CrmUserRole.BOSS,
      isAccountSignedIn = true,
      accountUid = "u2",
      accountEmail = "boss@ranlanka.com",
      accountDisplayName = "Boss Ranlanka"
    )
    assertEquals(
      listOf("Cash My Gold (CMG)", "Ran Lanka - Mount Lavinia (RNLMLV)"),
      access.companiesForSession(bossSession)
    )

    val signedOut = com.example.callcrm.model.AuthSessionState(deviceUid = "dev99")
    assertFalse(signedOut.isSignedIn)
    assertEquals("staff_dev99", signedOut.effectiveUid())
  }

  @Test
  fun `demo firestore JSON merge is idempotent and removes only demo entries while preserving real records`() {
    val baseDate = "2026-12-19"
    val demoRecords = com.example.callcrm.data.DemoDataProvider.buildDemoRecords(baseDate)
    val real1 = com.example.callcrm.model.CrmRecord(
      id = "rec_1765600001_real",
      customerName = "Real Customer One",
      phone = "0771234567",
      company = "Cash My Gold (CMG)",
      callDate = baseDate,
      status = "Business Closed",
      dealValue = 500_000.0
    )
    val real2 = com.example.callcrm.model.CrmRecord(
      id = "rec_1765600002_real",
      customerName = "Real Customer Two",
      phone = "0719876543",
      company = "Jewell Exchange (JE)",
      callDate = baseDate,
      status = "Price asking"
    )
    val initialArray = org.json.JSONArray().apply {
      put(FirestoreRestCodec.recordToFirestoreMapValue(real1))
      put(FirestoreRestCodec.recordToFirestoreMapValue(real2))
    }
    val withDemo = com.example.callcrm.data.DemoDataProvider.mergeDemoValues(initialArray, demoRecords)
    assertEquals(20, withDemo.length())

    val reMerged = com.example.callcrm.data.DemoDataProvider.mergeDemoValues(withDemo, demoRecords)
    assertEquals(20, reMerged.length())

    val (afterRemoval, removedCount) = com.example.callcrm.data.DemoDataProvider.filterOutDemoValues(reMerged)
    assertEquals(18, removedCount)
    assertEquals(2, afterRemoval.length())
    val remainingIds = (0 until afterRemoval.length()).map { i ->
      FirestoreRestCodec.readString(
        afterRemoval.getJSONObject(i)
          .getJSONObject("mapValue")
          .getJSONObject("fields")
          .getJSONObject("id")
      )
    }
    assertEquals(listOf(real1.id, real2.id), remainingIds)
  }

  @Test
  fun `bossCallLogs firestore patch serializes and round-trips cleanly without touching records`() {
    val payload = com.example.callcrm.model.BossCallLogPayload(
      ownerName = "Boss Ranlanka",
      ownerEmail = "boss@ranlanka.com",
      ownerUid = "uid_boss_1",
      lastSyncedAt = "2026-12-19 14:30",
      lastSyncedMillis = 1_765_700_000_000L,
      calls = listOf(
        com.example.callcrm.model.DeviceCallLogEntry(
          id = "call_101",
          name = "Kamal Perera",
          phone = "0771234567",
          direction = "Incoming",
          durationText = "2m 15s",
          durationSeconds = 135L,
          timestampMillis = 1_765_699_900_000L,
          callDate = "2026-12-19",
          time = "14:25",
          callCount = 2,
          simSlot = 0,
          simCompanyHint = "CMG",
          nameSource = "Contact",
          calls = listOf(
            com.example.callcrm.model.CallAttempt(
              id = "call_101",
              direction = "Incoming",
              durationText = "2m 15s",
              durationSeconds = 135L,
              timestampMillis = 1_765_699_900_000L,
              callDate = "2026-12-19",
              time = "14:25",
              simSlot = 0,
              simCompanyHint = "CMG"
            )
          )
        )
      )
    )

    val patchJson = FirestoreRestCodec.buildBossCallLogsPatchBody(payload)
    assertTrue(patchJson.contains("bossCallLogs"))
    assertFalse(patchJson.contains("\"records\""))
    assertFalse(patchJson.contains("\"accessControl\""))

    val wrappedDoc = """{"updateTime":"2026-12-19T14:30:00Z","fields":${org.json.JSONObject(patchJson).getJSONObject("fields")}}"""
    val reparsed = FirestoreRestCodec.parseDocumentResponse(wrappedDoc)
    assertEquals("Boss Ranlanka", reparsed.bossCallLogs.ownerName)
    assertEquals("boss@ranlanka.com", reparsed.bossCallLogs.ownerEmail)
    assertEquals("2026-12-19 14:30", reparsed.bossCallLogs.lastSyncedAt)
    assertEquals(1, reparsed.bossCallLogs.calls.size)
    val c = reparsed.bossCallLogs.calls.first()
    assertEquals("Kamal Perera", c.name)
    assertEquals("0771234567", c.phone)
    assertEquals(135L, c.durationSeconds)
    assertEquals(2, c.callCount)
    assertEquals("CMG", c.simCompanyHint)
    assertEquals(1, c.calls.size)
  }

  @Test
  fun `filterOutDemoValues strips web-rewritten demo records and preserves real ones`() {
    val realRecord = com.example.callcrm.model.CrmRecord(
      id = "real_web_99",
      customerName = "Nadeesha Perera",
      phone = "0771119999",
      company = "Cash My Gold (CMG)",
      callDate = "2026-12-19",
      status = "Business Closed",
      source = "web",
      createdById = "staff_real",
      createdByName = "Sahan"
    )
    val rewrittenDemoBySig = com.example.callcrm.model.CrmRecord(
      id = "web_copy_1",
      customerName = "Kasun Fernando",
      phone = "+94 70 000 1002",
      company = "Jewell Exchange (JE)",
      callDate = "2026-12-18",
      status = "Business Closed",
      source = "web",
      createdById = "admin_1",
      createdByName = "Admin"
    )
    val rewrittenDemoByTag = com.example.callcrm.model.CrmRecord(
      id = "web_copy_2",
      customerName = "Renamed Demo",
      phone = "0715556666",
      company = "3CX",
      callDate = "2026-12-18",
      status = "Price asking",
      source = "web",
      customValues = mapOf("demoTag" to "INTRO_VIDEO")
    )
    val arr = org.json.JSONArray().apply {
      put(FirestoreRestCodec.recordToFirestoreMapValue(realRecord))
      put(FirestoreRestCodec.recordToFirestoreMapValue(rewrittenDemoBySig))
      put(FirestoreRestCodec.recordToFirestoreMapValue(rewrittenDemoByTag))
      put(
        org.json.JSONObject().put(
          "mapValue",
          org.json.JSONObject().put(
            "fields",
            org.json.JSONObject()
              .put("id", org.json.JSONObject().put("stringValue", "web_copy_3"))
              .put("isDemoData", org.json.JSONObject().put("booleanValue", true))
          )
        )
      )
    }

    val (kept, removed) = com.example.callcrm.data.DemoDataProvider.filterOutDemoValues(arr)
    assertEquals(3, removed)
    assertEquals(1, kept.length())
    val keptId = FirestoreRestCodec.readString(
      kept.getJSONObject(0).getJSONObject("mapValue").getJSONObject("fields").getJSONObject("id")
    )
    assertEquals("real_web_99", keptId)
  }

  @Test
  fun `createdAtMs serializes as Firestore integerValue and preserves rawFieldsJson web fields`() {
    val ts = 1_766_199_155_432L
    val rawWebFields = org.json.JSONObject()
      .put("invoiceNo", org.json.JSONObject().put("stringValue", "INV-2026-009"))
      .put("customWebMeta", org.json.JSONObject().put("stringValue", "keep-me"))
      .toString()
    val rec = com.example.callcrm.model.CrmRecord(
      id = "rec_ts_1",
      callDate = "2026-12-19",
      time = "19:30",
      company = "Cash My Gold (CMG)",
      customerName = "Amal Perera",
      phone = "0771234567",
      status = "Business Closed",
      dealValue = 250000.0,
      createdAtMs = ts,
      rawFieldsJson = rawWebFields
    )
    val mapVal = FirestoreRestCodec.recordToFirestoreMapValue(rec)
    val fields = mapVal.getJSONObject("mapValue").getJSONObject("fields")
    assertEquals(ts.toString(), fields.getJSONObject("createdAtMs").getString("integerValue"))
    assertEquals("INV-2026-009", fields.getJSONObject("invoiceNo").getString("stringValue"))
    assertEquals("keep-me", fields.getJSONObject("customWebMeta").getString("stringValue"))

    val parsed = FirestoreRestCodec.parseRecordFromFields(fields)
    assertEquals(ts, parsed.createdAtMs)
    assertTrue(parsed.rawFieldsJson.orEmpty().contains("INV-2026-009"))
  }
}
