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
    assertTrue(patchJson.contains("Ran Lanka – Mount Lavinia (RNL)"))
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
}
