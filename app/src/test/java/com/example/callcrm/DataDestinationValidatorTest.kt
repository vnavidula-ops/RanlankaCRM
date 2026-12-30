package com.example.callcrm

import com.example.callcrm.data.DataDestinationValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DataDestinationValidatorTest {

    @Test
    fun validFirestoreSegments_areAcceptedAndTrimmed() {
        assertEquals("crm_records", DataDestinationValidator.validateFirestoreSegment("  crm_records  ", "Collection").getOrThrow())
        assertEquals("shared-state_v2", DataDestinationValidator.validateFirestoreSegment("shared-state_v2", "State Doc").getOrThrow())
        assertEquals("crm_records_list", DataDestinationValidator.sanitizeFirestoreSegmentOrDefault("crm_records_list", "fallback"))
    }

    @Test
    fun invalidFirestoreSegments_areRejectedOrFallbackToDefault() {
        val invalid = listOf("", "   ", "crm_records/bad", "../secret", "has space", "a?b=1", "a".repeat(65))
        for (value in invalid) {
            assertTrue("Expected rejection for '$value'", DataDestinationValidator.validateFirestoreSegment(value, "Path").isFailure)
            assertEquals("crm_records", DataDestinationValidator.sanitizeFirestoreSegmentOrDefault(value, "crm_records"))
        }
    }

    @Test
    fun validProjectId_isAccepted_andInvalidRejected() {
        assertEquals("call-and-visit-crm", DataDestinationValidator.validateProjectId("call-and-visit-crm").getOrThrow())
        assertTrue(DataDestinationValidator.validateProjectId("").isFailure)
        assertTrue(DataDestinationValidator.validateProjectId("bad/project").isFailure)
    }

    @Test
    fun validHttpsServerUrl_isAccepted() {
        assertEquals(
            "https://crm.ranlanka.com/api/records",
            DataDestinationValidator.validateHttpsEndpointUrl("  https://crm.ranlanka.com/api/records  ").getOrThrow()
        )
        assertEquals(
            "https://api.example.org:8443/v1/webhook",
            DataDestinationValidator.validateHttpsEndpointUrl("https://api.example.org:8443/v1/webhook").getOrThrow()
        )
    }

    @Test
    fun insecureOrDisallowedServerUrls_areRejected() {
        val blocked = listOf(
            "",
            "http://crm.ranlanka.com/api/records",
            "ftp://crm.ranlanka.com/file",
            "javascript:alert(1)",
            "https://user:pass@crm.ranlanka.com/api",
            "https://localhost/api",
            "https://sub.localhost/api",
            "https://printer.local/api",
            "https://127.0.0.1/api",
            "https://0.0.0.0/api",
            "https://169.254.169.254/latest/meta-data",
            "https://10.0.0.5/api",
            "https://172.16.0.1/api",
            "https://172.31.255.254/api",
            "https://192.168.1.10/api",
            "https://[::1]/api",
            "https://[fe80::1]/api",
            "https://[fd00::1]/api",
            "https://[fc00::1]/api"
        )
        for (url in blocked) {
            assertTrue("Expected URL to be blocked: '$url'", DataDestinationValidator.validateHttpsEndpointUrl(url).isFailure)
        }
    }
}
