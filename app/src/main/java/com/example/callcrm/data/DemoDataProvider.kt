package com.example.callcrm.data

import com.example.callcrm.model.CrmRecord
import com.example.callcrm.util.FormatUtils
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Generates and safely isolates realistic sample records from multiple Ran Lanka branches
 * for video demonstrations. Every generated record carries explicit markers (`demo_rec_*` ID,
 * `source = "demo_showcase"`, `customValues.isDemoData = "true"`) so Admin can add them
 * to the shared Firestore document (visible on both Android & Web) and cleanly remove ONLY
 * demo records without ever touching real customer data.
 */
object DemoDataProvider {

    const val DEMO_ID_PREFIX = "demo_rec_"
    const val DEMO_SOURCE = "demo_showcase"
    const val DEMO_CUSTOM_KEY = "isDemoData"
    const val DEMO_TAG_KEY = "demoTag"
    const val DEMO_TAG_VALUE = "INTRO_VIDEO"

    fun isDemoRecord(record: CrmRecord): Boolean {
        return record.id.startsWith(DEMO_ID_PREFIX) ||
            record.source.equals(DEMO_SOURCE, ignoreCase = true) ||
            record.customValues[DEMO_CUSTOM_KEY].equals("true", ignoreCase = true)
    }

    fun isDemoRecordJson(mapFields: JSONObject?): Boolean {
        if (mapFields == null) return false
        val id = FirestoreRestCodec.readString(mapFields.optJSONObject("id"))
        if (id.startsWith(DEMO_ID_PREFIX)) return true
        val source = FirestoreRestCodec.readString(mapFields.optJSONObject("source"))
        if (source.equals(DEMO_SOURCE, ignoreCase = true)) return true
        val customFields = mapFields.optJSONObject("customValues")
            ?.optJSONObject("mapValue")
            ?.optJSONObject("fields")
        val flag = FirestoreRestCodec.readString(customFields?.optJSONObject(DEMO_CUSTOM_KEY))
        return flag.equals("true", ignoreCase = true)
    }

    /**
     * Pure JSON array filter that removes ONLY demo entries while leaving every real
     * record's raw Firestore mapValue completely untouched. Returns (filteredArray, removedCount).
     */
    fun filterOutDemoValues(serverValues: JSONArray): Pair<JSONArray, Int> {
        val kept = JSONArray()
        var removed = 0
        for (i in 0 until serverValues.length()) {
            val item = serverValues.optJSONObject(i) ?: continue
            val mapFields = item.optJSONObject("mapValue")?.optJSONObject("fields")
            if (isDemoRecordJson(mapFields)) {
                removed++
            } else {
                kept.put(item)
            }
        }
        return kept to removed
    }

    /**
     * Pure JSON array merge that replaces existing demo entries (avoiding duplicates)
     * and appends the new demo entries without altering any real record.
     */
    fun mergeDemoValues(serverValues: JSONArray, demoRecords: List<CrmRecord>): JSONArray {
        val (realOnly, _) = filterOutDemoValues(serverValues)
        for (record in demoRecords) {
            realOnly.put(FirestoreRestCodec.recordToFirestoreMapValue(record))
        }
        return realOnly
    }

    private fun shiftIsoDate(baseDate: String, deltaDays: Int): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = FormatUtils.COLOMBO_TIME_ZONE
            }
            val parsed = sdf.parse(baseDate.take(10)) ?: Date()
            val cal = Calendar.getInstance(FormatUtils.COLOMBO_TIME_ZONE).apply {
                time = parsed
                add(Calendar.DAY_OF_YEAR, deltaDays)
            }
            sdf.format(cal.time)
        } catch (_: Exception) {
            baseDate
        }
    }

    private fun demoMeta(branch: String, extra: Map<String, String> = emptyMap()): Map<String, String> {
        return linkedMapOf<String, String>().apply {
            put(DEMO_CUSTOM_KEY, "true")
            put(DEMO_TAG_KEY, DEMO_TAG_VALUE)
            put("demoBranch", branch)
            putAll(extra)
        }
    }

    private fun demoRawJson(
        @Suppress("UNUSED_PARAMETER") createdByRole: String = "Staff",
        @Suppress("UNUSED_PARAMETER") extra: Map<String, String> = emptyMap()
    ): String? = null

    fun buildDemoRecords(baseDate: String = FormatUtils.todayDate()): List<CrmRecord> {
        val today = FormatUtils.normalizeIsoDate(baseDate).ifBlank { FormatUtils.todayDate() }
        val yesterday = shiftIsoDate(today, -1)
        val twoDaysAgo = shiftIsoDate(today, -2)

        return listOf(
            // ── Earlier Closed Deal for Repeat Customer (makes today's deal show "Regular Customer") ──
            CrmRecord(
                id = "${DEMO_ID_PREFIX}01_cmg_prev_closed",
                callDate = twoDaysAgo,
                time = "11:15",
                company = "Cash My Gold (CMG)",
                customerName = "Nadeesha Perera",
                phone = "070 000 1001",
                location = "Nugegoda",
                callType = "Appointment",
                status = "Business Closed",
                branch = "Nawala",
                showroom = "Nawala",
                apptDate = twoDaysAgo,
                apptTime = "14:00",
                callDuration = "2m 18s",
                note = "22K bangle exchange completed at Nawala counter.",
                weightGrams = 12.40,
                ratePerGram = 24500.0,
                dealValue = 303800.0,
                detailsShared = true,
                followUpDone = true,
                createdById = "demo_nawala",
                createdByName = "Demo • Nawala Branch",
                source = DEMO_SOURCE,
                customValues = demoMeta("Nawala", mapOf("followUpOutcome" to "Closed Business", "outcomeDate" to twoDaysAgo)),
                rawFieldsJson = demoRawJson(extra = mapOf("outcomeDate" to twoDaysAgo))
            ),
            // ── Earlier Enquiry for Regular Caller history ──
            CrmRecord(
                id = "${DEMO_ID_PREFIX}02_je_prev_enquiry",
                callDate = yesterday,
                time = "10:05",
                company = "Jewell Exchange (JE)",
                customerName = "Kasun Fernando",
                phone = "070 000 1002",
                location = "Dehiwala",
                callType = "Positive / Price asking",
                status = "Price asking",
                branch = "Mount Lavinia",
                showroom = "Mount Lavinia",
                callDuration = "1m 42s",
                note = "Asked today 22K rate for 2 sovereign necklace.",
                detailsShared = true,
                followUpDone = true,
                createdById = "demo_mlv",
                createdByName = "Demo • Mount Lavinia",
                source = DEMO_SOURCE,
                customValues = demoMeta("Mount Lavinia"),
                rawFieldsJson = demoRawJson()
            ),
            // ── Yesterday Closed Deals (boosts Weekly & Monthly Summary) ──
            CrmRecord(
                id = "${DEMO_ID_PREFIX}03_rnlmlv_yest_closed",
                callDate = yesterday,
                time = "15:20",
                company = "Ran Lanka - Mount Lavinia (RNLMLV)",
                customerName = "Chaminda Silva",
                phone = "070 000 1003",
                location = "Moratuwa",
                callType = "Appointment",
                status = "Business Closed",
                branch = "Mount Lavinia",
                showroom = "Mount Lavinia",
                apptDate = yesterday,
                apptTime = "16:30",
                callDuration = "3m 05s",
                note = "22K chain and pendant purchased.",
                weightGrams = 18.20,
                ratePerGram = 24700.0,
                dealValue = 449540.0,
                detailsShared = true,
                followUpDone = true,
                createdById = "demo_mlv",
                createdByName = "Demo • Mount Lavinia",
                source = DEMO_SOURCE,
                customValues = demoMeta("Mount Lavinia", mapOf("followUpOutcome" to "Closed Business", "outcomeDate" to yesterday)),
                rawFieldsJson = demoRawJson(extra = mapOf("outcomeDate" to yesterday))
            ),
            CrmRecord(
                id = "${DEMO_ID_PREFIX}04_rnlnwl_yest_watch",
                callDate = yesterday,
                time = "12:10",
                company = "Ran Lanka - Nawala (RNLNWL)",
                customerName = "Tharushi Mendis",
                phone = "070 000 1004",
                location = "Rajagiriya",
                callType = "Watch",
                status = "Watch",
                branch = "Nawala",
                showroom = "Nawala",
                callDuration = "1m 15s",
                note = "Enquired about vintage gold watch valuation.",
                createdById = "demo_nawala",
                createdByName = "Demo • Nawala Branch",
                source = DEMO_SOURCE,
                customValues = demoMeta("Nawala"),
                rawFieldsJson = demoRawJson()
            ),
            // ── TODAY: Closed Business (Regular Customer, New Customer, Walk-In) ──
            CrmRecord(
                id = "${DEMO_ID_PREFIX}05_cmg_today_closed_reg",
                callDate = today,
                time = "09:40",
                company = "Cash My Gold (CMG)",
                customerName = "Nadeesha Perera",
                phone = "070 000 1001",
                location = "Nugegoda",
                callType = "Appointment",
                status = "Business Closed",
                branch = "Nawala",
                showroom = "Nawala",
                apptDate = today,
                apptTime = "10:15",
                callDuration = "2m 45s",
                note = "Repeat customer — sold 22K ear studs and ring.",
                weightGrams = 10.80,
                ratePerGram = 24800.0,
                dealValue = 267840.0,
                detailsShared = true,
                followUpDone = true,
                createdById = "demo_nawala",
                createdByName = "Demo • Nawala Branch",
                source = DEMO_SOURCE,
                customValues = demoMeta("Nawala", mapOf("followUpOutcome" to "Closed Business", "outcomeDate" to today)),
                rawFieldsJson = demoRawJson(extra = mapOf("outcomeDate" to today))
            ),
            CrmRecord(
                id = "${DEMO_ID_PREFIX}06_je_today_closed_new",
                callDate = today,
                time = "10:25",
                company = "Jewell Exchange (JE)",
                customerName = "Kasun Fernando",
                phone = "070 000 1002",
                location = "Dehiwala",
                callType = "Appointment",
                status = "Business Closed",
                branch = "Mount Lavinia",
                showroom = "Mount Lavinia",
                apptDate = today,
                apptTime = "11:30",
                callDuration = "3m 12s",
                note = "Followed up from yesterday call — closed 22K necklace.",
                weightGrams = 16.50,
                ratePerGram = 24850.0,
                dealValue = 410025.0,
                detailsShared = true,
                followUpDone = true,
                createdById = "demo_mlv",
                createdByName = "Demo • Mount Lavinia",
                source = DEMO_SOURCE,
                customValues = demoMeta("Mount Lavinia", mapOf("followUpOutcome" to "Closed Business", "outcomeDate" to today)),
                rawFieldsJson = demoRawJson(extra = mapOf("outcomeDate" to today))
            ),
            CrmRecord(
                id = "${DEMO_ID_PREFIX}07_c4g_today_walkin_closed",
                callDate = today,
                time = "11:05",
                company = "Cash For Gold (C4G)",
                customerName = "Dilini Jayawardena",
                phone = "070 000 1005",
                location = "Colombo 05",
                callType = "Walk-In",
                status = "Business Closed",
                branch = "Nawala",
                showroom = "Nawala",
                apptDate = today,
                apptTime = "11:05",
                note = "Walk-in gold biscuit valuation completed.",
                weightGrams = 8.00,
                ratePerGram = 27200.0,
                dealValue = 217600.0,
                isWalkIn = true,
                followUpDone = true,
                createdById = "demo_nawala",
                createdByName = "Demo • Nawala Branch",
                source = DEMO_SOURCE,
                customValues = demoMeta("Nawala", mapOf("followUpOutcome" to "Closed Business", "outcomeDate" to today)),
                rawFieldsJson = demoRawJson(extra = mapOf("outcomeDate" to today))
            ),
            CrmRecord(
                id = "${DEMO_ID_PREFIX}08_gb_today_closed",
                callDate = today,
                time = "12:30",
                company = "Gold Brothers (GB)",
                customerName = "Roshan De Silva",
                phone = "070 000 1006",
                location = "Ratmalana",
                callType = "Appointment",
                status = "Business Closed",
                branch = "Mount Lavinia",
                showroom = "Mount Lavinia",
                apptDate = today,
                apptTime = "13:00",
                callDuration = "4m 02s",
                note = "24K sovereign coins & broken bracelet closed.",
                weightGrams = 24.00,
                ratePerGram = 26500.0,
                dealValue = 636000.0,
                detailsShared = true,
                followUpDone = true,
                createdById = "demo_mlv",
                createdByName = "Demo • Mount Lavinia",
                source = DEMO_SOURCE,
                customValues = demoMeta("Mount Lavinia", mapOf("followUpOutcome" to "Closed Business", "outcomeDate" to today)),
                rawFieldsJson = demoRawJson(extra = mapOf("outcomeDate" to today))
            ),
            // ── TODAY: Active Appointments / Follow-Up Queue ──
            CrmRecord(
                id = "${DEMO_ID_PREFIX}09_rnlmlv_today_appt",
                callDate = today,
                time = "09:15",
                company = "Ran Lanka - Mount Lavinia (RNLMLV)",
                customerName = "Nuwan Bandara",
                phone = "070 000 1007",
                location = "Panadura",
                callType = "Appointment",
                status = "Will Come",
                branch = "Mount Lavinia",
                showroom = "Mount Lavinia",
                apptDate = today,
                apptTime = "15:30",
                callDuration = "1m 58s",
                note = "Bringing 3 bangles (approx 20g) after work.",
                detailsShared = true,
                createdById = "demo_mlv",
                createdByName = "Demo • Mount Lavinia",
                source = DEMO_SOURCE,
                customValues = demoMeta("Mount Lavinia"),
                rawFieldsJson = demoRawJson()
            ),
            CrmRecord(
                id = "${DEMO_ID_PREFIX}10_rnlnwl_today_appt",
                callDate = today,
                time = "10:50",
                company = "Ran Lanka - Nawala (RNLNWL)",
                customerName = "Hashini Wijesinghe",
                phone = "070 000 1008",
                location = "Battaramulla",
                callType = "Appointment",
                status = "Will Come",
                branch = "Nawala",
                showroom = "Nawala",
                apptDate = today,
                apptTime = "16:15",
                callDuration = "2m 08s",
                note = "Shared Nawala showroom location on WhatsApp.",
                detailsShared = true,
                createdById = "demo_nawala",
                createdByName = "Demo • Nawala Branch",
                source = DEMO_SOURCE,
                customValues = demoMeta("Nawala"),
                rawFieldsJson = demoRawJson()
            ),
            CrmRecord(
                id = "${DEMO_ID_PREFIX}11_3cx_today_appt",
                callDate = today,
                time = "11:45",
                company = "3CX",
                customerName = "Priyantha Gamage",
                phone = "070 000 1009",
                location = "Maharagama",
                callType = "Appointment",
                status = "Appointment",
                branch = "Nawala",
                showroom = "Nawala",
                apptDate = today,
                apptTime = "17:00",
                callDuration = "2m 30s",
                note = "Received via 3CX hotline — wants live karat check.",
                detailsShared = true,
                createdById = "demo_3cx",
                createdByName = "Demo • 3CX Desk",
                source = DEMO_SOURCE,
                customValues = demoMeta("Nawala"),
                rawFieldsJson = demoRawJson()
            ),
            // ── TODAY: Positive Calls (Price Asking, Coin Buy, Coin Sell) ──
            CrmRecord(
                id = "${DEMO_ID_PREFIX}12_cmg_today_price",
                callDate = today,
                time = "09:55",
                company = "Cash My Gold (CMG)",
                customerName = "Saman Kumara",
                phone = "070 000 1010",
                location = "Kotte",
                callType = "Positive / Price asking",
                status = "Price asking",
                branch = "Nawala",
                callDuration = "1m 10s",
                note = "Asked 18K and 22K buying rate for today.",
                createdById = "demo_nawala",
                createdByName = "Demo • Nawala Branch",
                source = DEMO_SOURCE,
                customValues = demoMeta("Nawala"),
                rawFieldsJson = demoRawJson()
            ),
            CrmRecord(
                id = "${DEMO_ID_PREFIX}13_c4g_today_coin_buy",
                callDate = today,
                time = "12:05",
                company = "Cash For Gold (C4G)",
                customerName = "Malini Rajapakse",
                phone = "070 000 1011",
                location = "Colombo 07",
                callType = "Coin Buy",
                status = "Coin Buy",
                branch = "Nawala",
                callDuration = "1m 48s",
                note = "Looking to buy 1 sovereign 24K coin.",
                createdById = "demo_nawala",
                createdByName = "Demo • Nawala Branch",
                source = DEMO_SOURCE,
                customValues = demoMeta("Nawala"),
                rawFieldsJson = demoRawJson()
            ),
            CrmRecord(
                id = "${DEMO_ID_PREFIX}14_gb_today_coin_sell",
                callDate = today,
                time = "13:15",
                company = "Gold Brothers (GB)",
                customerName = "Lakmal Perera",
                phone = "070 000 1012",
                location = "Wellawatte",
                callType = "Coin Sell",
                status = "Coin Sell",
                branch = "Mount Lavinia",
                callDuration = "1m 25s",
                note = "Wants quote for 2 British sovereign coins.",
                createdById = "demo_mlv",
                createdByName = "Demo • Mount Lavinia",
                source = DEMO_SOURCE,
                customValues = demoMeta("Mount Lavinia"),
                rawFieldsJson = demoRawJson()
            ),
            // ── TODAY: Jewellery & Item Enquiries ──
            CrmRecord(
                id = "${DEMO_ID_PREFIX}15_je_today_gem",
                callDate = today,
                time = "13:40",
                company = "Jewell Exchange (JE)",
                customerName = "Amali Wickramasinghe",
                phone = "070 000 1013",
                location = "Colombo 03",
                callType = "Gem",
                status = "Gem",
                branch = "Mount Lavinia",
                callDuration = "2m 02s",
                note = "Blue sapphire ring valuation enquiry.",
                createdById = "demo_mlv",
                createdByName = "Demo • Mount Lavinia",
                source = DEMO_SOURCE,
                customValues = demoMeta("Mount Lavinia"),
                rawFieldsJson = demoRawJson()
            ),
            CrmRecord(
                id = "${DEMO_ID_PREFIX}16_rnlnwl_today_silver",
                callDate = today,
                time = "14:10",
                company = "Ran Lanka - Nawala (RNLNWL)",
                customerName = "Dinesh Jayasinghe",
                phone = "070 000 1014",
                location = "Kelaniya",
                callType = "Silver",
                status = "Silver",
                branch = "Nawala",
                callDuration = "55s",
                note = "Asked silver chain buying price.",
                createdById = "demo_nawala",
                createdByName = "Demo • Nawala Branch",
                source = DEMO_SOURCE,
                customValues = demoMeta("Nawala"),
                rawFieldsJson = demoRawJson()
            ),
            // ── TODAY: Negative / Other Outcome Examples ──
            CrmRecord(
                id = "${DEMO_ID_PREFIX}17_3cx_today_longdist",
                callDate = today,
                time = "14:35",
                company = "3CX",
                customerName = "Ruwan Senanayake",
                phone = "070 000 1015",
                location = "Kandy",
                callType = "Long distance",
                status = "Long distance",
                branch = "Nawala",
                callDuration = "48s",
                note = "Calling from Kandy — shared Colombo branch hours.",
                createdById = "demo_3cx",
                createdByName = "Demo • 3CX Desk",
                source = DEMO_SOURCE,
                customValues = demoMeta("Nawala"),
                rawFieldsJson = demoRawJson()
            ),
            CrmRecord(
                id = "${DEMO_ID_PREFIX}18_cmg_today_visited_only",
                callDate = today,
                time = "14:55",
                company = "Cash My Gold (CMG)",
                customerName = "Kavindi Rathnayake",
                phone = "070 000 1016",
                location = "Boralesgamuwa",
                callType = "Appointment",
                status = "Visited Only",
                branch = "Mount Lavinia",
                showroom = "Mount Lavinia",
                apptDate = today,
                apptTime = "14:20",
                cancelReason = "Customer wants to check with family",
                note = "Checked karat purity; expected to return tomorrow.",
                followUpDone = true,
                createdById = "demo_mlv",
                createdByName = "Demo • Mount Lavinia",
                source = DEMO_SOURCE,
                customValues = demoMeta(
                    "Mount Lavinia",
                    mapOf("followUpOutcome" to "Visited Only", "outcomeDate" to today)
                ),
                rawFieldsJson = demoRawJson(extra = mapOf("outcomeDate" to today))
            )
        )
    }
}
