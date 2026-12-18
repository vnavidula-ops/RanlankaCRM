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
        "company": "CMG",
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
    assertEquals("Cash My Gold (CMG)", extracted.company)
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
}
