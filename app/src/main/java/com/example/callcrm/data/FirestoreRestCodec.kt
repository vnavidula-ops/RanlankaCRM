package com.example.callcrm.data

import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmSharedState
import com.example.callcrm.model.CrmWebSettings
import com.example.callcrm.model.CustomFieldConfig
import com.example.callcrm.model.CustomFieldTarget
import com.example.callcrm.util.FormatUtils
import org.json.JSONArray
import org.json.JSONObject

object FirestoreRestCodec {

    fun parseDocumentResponse(rawDocumentJson: String): CrmSharedState {
        if (rawDocumentJson.isBlank()) return CrmSharedState()
        val root = JSONObject(rawDocumentJson)
        val updateTime = root.optString("updateTime", "")
        val fields = root.optJSONObject("fields") ?: JSONObject()

        val records = parseRecordsArray(fields.optJSONObject("records"))
        val settings = parseSettings(fields.optJSONObject("settings"))
        val accessControl = parseAccessControl(fields.optJSONObject("accessControl"), settings)
        val customFields = parseCustomFieldsConfig(fields.optJSONObject("customFieldsConfig"))

        return CrmSharedState(
            records = records,
            settings = settings,
            accessControl = accessControl,
            customFieldsConfig = customFields,
            updateTime = updateTime
        )
    }

    private fun parseRecordsArray(recordsField: JSONObject?): List<CrmRecord> {
        val values = recordsField
            ?.optJSONObject("arrayValue")
            ?.optJSONArray("values")
            ?: return emptyList()

        val result = ArrayList<CrmRecord>(values.length())
        for (i in 0 until values.length()) {
            val item = values.optJSONObject(i) ?: continue
            val mapFields = item.optJSONObject("mapValue")?.optJSONObject("fields") ?: continue
            result.add(parseRecordFromFields(mapFields))
        }
        return result
    }

    fun parseRecordFromFields(fields: JSONObject): CrmRecord {
        val customValuesObj = fields.optJSONObject("customValues")
            ?.optJSONObject("mapValue")
            ?.optJSONObject("fields")
        val customMap = linkedMapOf<String, String>()
        if (customValuesObj != null) {
            val keys = customValuesObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                customMap[k] = readString(customValuesObj.optJSONObject(k))
            }
        }

        val parsedCallType = readString(fields.optJSONObject("callType"))
        return CrmRecord(
            id = readString(fields.optJSONObject("id")),
            callDate = readString(fields.optJSONObject("callDate")),
            time = readString(fields.optJSONObject("time")),
            company = readString(fields.optJSONObject("company")),
            customerName = readString(fields.optJSONObject("customerName")),
            phone = readString(fields.optJSONObject("phone")),
            location = readString(fields.optJSONObject("location")),
            callType = parsedCallType,
            status = readString(fields.optJSONObject("status")).ifBlank {
                parsedCallType.ifBlank { "Logged" }
            },
            branch = readString(fields.optJSONObject("branch")),
            apptDate = readString(fields.optJSONObject("apptDate")),
            apptTime = readString(fields.optJSONObject("apptTime")),
            callDuration = readString(fields.optJSONObject("callDuration")),
            note = readString(fields.optJSONObject("note")),
            nic = readString(fields.optJSONObject("nic")),
            showroom = readString(fields.optJSONObject("showroom")),
            weightGrams = readDouble(fields.optJSONObject("weightGrams")),
            ratePerGram = readDouble(fields.optJSONObject("ratePerGram")),
            dealValue = readDouble(fields.optJSONObject("dealValue")),
            detailsShared = readBoolean(fields.optJSONObject("detailsShared")),
            followUpDone = readBoolean(fields.optJSONObject("followUpDone")),
            isWalkIn = readBoolean(fields.optJSONObject("isWalkIn")),
            cancelled = readBoolean(fields.optJSONObject("cancelled")),
            cancelReason = readString(fields.optJSONObject("cancelReason")),
            manualRegular = readBoolean(fields.optJSONObject("manualRegular")),
            createdById = readString(fields.optJSONObject("createdById")),
            createdByName = readString(fields.optJSONObject("createdByName")),
            source = readString(fields.optJSONObject("source")),
            customValues = customMap,
            rawFieldsJson = fields.toString()
        )
    }

    fun recordToFirestoreMapValue(record: CrmRecord): JSONObject {
        val fields = if (!record.rawFieldsJson.isNullOrBlank()) {
            JSONObject(record.rawFieldsJson)
        } else {
            JSONObject()
        }

        fields.put("id", stringVal(record.id))
        fields.put("callDate", stringVal(record.callDate))
        fields.put("time", stringVal(record.time))
        fields.put("company", stringVal(record.company))
        fields.put("customerName", stringVal(record.customerName))
        fields.put("phone", stringVal(record.phone))
        fields.put("location", stringVal(record.location))
        fields.put("callType", stringVal(record.callType))
        fields.put("status", stringVal(record.status))
        fields.put("branch", stringVal(record.branch))
        fields.put("apptDate", stringVal(record.apptDate))
        if (record.apptTime.isNotBlank()) {
            fields.put("apptTime", stringVal(record.apptTime))
        }
        fields.put("callDuration", stringVal(record.callDuration))
        fields.put("note", stringVal(record.note))
        fields.put("nic", stringVal(record.nic))
        fields.put("showroom", stringVal(record.showroom))
        fields.put("weightGrams", numberVal(record.weightGrams))
        fields.put("ratePerGram", numberVal(record.ratePerGram))
        fields.put("dealValue", numberVal(record.dealValue))
        fields.put("detailsShared", boolVal(record.detailsShared))
        fields.put("followUpDone", boolVal(record.followUpDone))
        fields.put("isWalkIn", boolVal(record.isWalkIn))
        fields.put("cancelled", boolVal(record.cancelled))
        fields.put("cancelReason", stringVal(record.cancelReason))
        fields.put("manualRegular", boolVal(record.manualRegular))
        fields.put("createdById", stringVal(record.createdById))
        fields.put("createdByName", stringVal(record.createdByName))
        fields.put("source", stringVal(record.source))
        fields.put("customValues", customValuesMapVal(record.customValues))

        return JSONObject().apply {
            put("mapValue", JSONObject().apply {
                put("fields", fields)
            })
        }
    }

    /**
     * Applies only the edited phone fields onto an existing raw Firestore record map,
     * leaving all web CRM fields (invoiceNo, invoiceDate, itemDetails, outcome, etc.) untouched.
     */
    fun applyOverlayToRawRecordFields(
        rawFields: JSONObject,
        overlayFields: Map<String, Any?>,
        customValuesOverlay: Map<String, String>? = null
    ): JSONObject {
        val merged = JSONObject(rawFields.toString())
        for ((key, value) in overlayFields) {
            when (value) {
                is Boolean -> merged.put(key, boolVal(value))
                is Int -> merged.put(key, numberVal(value.toDouble()))
                is Long -> merged.put(key, numberVal(value.toDouble()))
                is Float -> merged.put(key, numberVal(value.toDouble()))
                is Double -> merged.put(key, numberVal(value))
                is String -> merged.put(key, stringVal(value))
                null -> Unit
                else -> merged.put(key, stringVal(value.toString()))
            }
        }
        if (customValuesOverlay != null) {
            val existingCustomFields = merged.optJSONObject("customValues")
                ?.optJSONObject("mapValue")
                ?.optJSONObject("fields")
            val combinedCustom = linkedMapOf<String, String>()
            if (existingCustomFields != null) {
                val keys = existingCustomFields.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    combinedCustom[k] = readString(existingCustomFields.optJSONObject(k))
                }
            }
            combinedCustom.putAll(customValuesOverlay)
            merged.put("customValues", customValuesMapVal(combinedCustom))
        }
        return merged
    }

    fun encodeExtraRecordFieldsJson(extraStringFields: Map<String, String>): String? {
        val clean = extraStringFields.filterValues { it.isNotBlank() }
        if (clean.isEmpty()) return null
        val obj = JSONObject()
        for ((k, v) in clean) {
            obj.put(k, stringVal(v))
        }
        return obj.toString()
    }

    fun buildRecordsPatchBody(recordsArrayValues: JSONArray): String {
        val body = JSONObject()
        val fields = JSONObject()
        val recordsField = JSONObject()
        val arrayVal = JSONObject()
        arrayVal.put("values", recordsArrayValues)
        recordsField.put("arrayValue", arrayVal)
        fields.put("records", recordsField)
        body.put("fields", fields)
        return body.toString()
    }

    fun extractRawRecordsValuesArray(rawDocumentJson: String): Pair<String, JSONArray> {
        if (rawDocumentJson.isBlank()) return "" to JSONArray()
        val root = JSONObject(rawDocumentJson)
        val updateTime = root.optString("updateTime", "")
        val values = root.optJSONObject("fields")
            ?.optJSONObject("records")
            ?.optJSONObject("arrayValue")
            ?.optJSONArray("values")
            ?: JSONArray()
        return updateTime to JSONArray(values.toString())
    }

    private fun parseAccessControl(
        accessField: JSONObject?,
        webSettings: CrmWebSettings
    ): CrmAccessControlConfig {
        val defaultMerged = FormatUtils.normalizeRanLankaCompanyList(
            CrmAccessControlConfig.DEFAULT_COMPANIES_CONFIG + webSettings.companies
        )
        val fields = accessField?.optJSONObject("mapValue")?.optJSONObject("fields")
            ?: return CrmAccessControlConfig(
                companies = defaultMerged,
                bossCompanies = defaultMerged,
                managerCompanies = defaultMerged,
                staffCompanies = defaultMerged,
                configured = false
            )

        val configured = if (fields.has("configured")) readBoolean(fields.optJSONObject("configured")) else true
        val parsedCompanies = readStringList(fields.optJSONObject("companies"))
        val normalizedParsed = if (parsedCompanies.isNotEmpty()) {
            FormatUtils.normalizeRanLankaCompanyList(parsedCompanies, fallbackToDefaults = false)
        } else {
            emptyList()
        }
        val missingDefaults = defaultMerged.filter { def ->
            normalizedParsed.none { existing -> existing.equals(def, ignoreCase = true) }
        }
        val companies = if (normalizedParsed.isNotEmpty()) {
            // Preserve the configured order while restoring any default companies absent from legacy 2-company docs
            (normalizedParsed + missingDefaults).distinct()
        } else {
            defaultMerged
        }
        val bossList = if (fields.has("bossCompanies")) {
            val raw = FormatUtils.normalizeRanLankaCompanyList(readStringList(fields.optJSONObject("bossCompanies")), fallbackToDefaults = false)
            if (raw.isEmpty()) companies else (raw + missingDefaults).distinct()
        } else {
            companies
        }
        val managerList = if (fields.has("managerCompanies")) {
            val raw = FormatUtils.normalizeRanLankaCompanyList(readStringList(fields.optJSONObject("managerCompanies")), fallbackToDefaults = false)
            if (raw.isEmpty()) companies else (raw + missingDefaults).distinct()
        } else {
            companies
        }
        val staffList = if (fields.has("staffCompanies")) {
            val raw = FormatUtils.normalizeRanLankaCompanyList(readStringList(fields.optJSONObject("staffCompanies")), fallbackToDefaults = false)
            if (raw.isEmpty()) companies else (raw + missingDefaults).distinct()
        } else {
            companies
        }
        val adminEmail = readString(fields.optJSONObject("adminEmail"))
            .ifBlank { CrmAccessControlConfig.DEFAULT_ADMIN_EMAIL }
        val adminPasswordChanged = readBoolean(fields.optJSONObject("adminPasswordChanged"))

        return CrmAccessControlConfig(
            companies = companies,
            bossCompanies = bossList,
            managerCompanies = managerList,
            staffCompanies = staffList,
            adminEmail = adminEmail,
            adminPasswordChanged = adminPasswordChanged,
            configured = configured
        )
    }

    fun buildAccessControlPatchBody(
        config: CrmAccessControlConfig,
        currentSettings: CrmWebSettings
    ): String {
        val mergedCompanies = (config.companies + currentSettings.companies)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

        val accessFields = JSONObject().apply {
            put("companies", stringArrayVal(config.companies))
            put("bossCompanies", stringArrayVal(config.bossCompanies))
            put("managerCompanies", stringArrayVal(config.managerCompanies))
            put("staffCompanies", stringArrayVal(config.staffCompanies))
            put("adminEmail", stringVal(config.adminEmail.ifBlank { CrmAccessControlConfig.DEFAULT_ADMIN_EMAIL }))
            put("adminPasswordChanged", boolVal(config.adminPasswordChanged))
            put("configured", boolVal(true))
        }

        val settingsFields = JSONObject().apply {
            put("companies", stringArrayVal(mergedCompanies))
        }

        val fields = JSONObject().apply {
            put("accessControl", JSONObject().put("mapValue", JSONObject().put("fields", accessFields)))
            put("settings", JSONObject().put("mapValue", JSONObject().put("fields", settingsFields)))
        }
        return JSONObject().put("fields", fields).toString()
    }

    private fun stringArrayVal(items: List<String>): JSONObject {
        val arr = JSONArray()
        items.map { it.trim() }.filter { it.isNotBlank() }.distinct().forEach { item ->
            arr.put(stringVal(item))
        }
        return JSONObject().put("arrayValue", JSONObject().put("values", arr))
    }

    private fun parseSettings(settingsField: JSONObject?): CrmWebSettings {
        val fields = settingsField?.optJSONObject("mapValue")?.optJSONObject("fields")
            ?: return CrmWebSettings()

        val parsedCompanies = readStringList(fields.optJSONObject("companies"))
        val companies = FormatUtils.normalizeRanLankaCompanyList(
            parsedCompanies + CrmWebSettings.DEFAULT_COMPANIES
        )

        val callTypes = CrmWebSettings.CALL_TYPES

        val parsedStatuses = readStringList(fields.optJSONObject("statuses"))
            .ifEmpty { CrmWebSettings.DEFAULT_STATUSES }
        val statuses = (parsedStatuses + CrmWebSettings.DEFAULT_STATUSES).distinct()

        val parsedBranches = readStringList(fields.optJSONObject("branches"))
            .ifEmpty { CrmWebSettings.DEFAULT_BRANCHES }
        val branches = (CrmWebSettings.SHOWROOM_BRANCHES + parsedBranches).distinct()

        return CrmWebSettings(
            companies = companies,
            callTypes = callTypes,
            statuses = statuses,
            branches = branches
        )
    }

    private fun parseCustomFieldsConfig(configField: JSONObject?): List<CustomFieldConfig> {
        if (configField == null) return emptyList()
        val list = mutableListOf<CustomFieldConfig>()

        val arrayValues = configField.optJSONObject("arrayValue")?.optJSONArray("values")
        if (arrayValues != null) {
            for (i in 0 until arrayValues.length()) {
                val mapFields = arrayValues.optJSONObject(i)
                    ?.optJSONObject("mapValue")
                    ?.optJSONObject("fields") ?: continue
                parseSingleCustomField(null, mapFields)?.let { list.add(it) }
            }
            return list
        }

        val mapFields = configField.optJSONObject("mapValue")?.optJSONObject("fields")
        if (mapFields != null) {
            val keys = mapFields.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val itemFields = mapFields.optJSONObject(key)
                    ?.optJSONObject("mapValue")
                    ?.optJSONObject("fields") ?: continue
                parseSingleCustomField(key, itemFields)?.let { list.add(it) }
            }
        }

        return list
    }

    private fun parseSingleCustomField(fallbackKey: String?, fields: JSONObject): CustomFieldConfig? {
        val enabledObj = fields.optJSONObject("enabled")
        if (enabledObj != null && !readBoolean(enabledObj)) return null

        val label = readString(fields.optJSONObject("label"))
            .ifBlank { readString(fields.optJSONObject("name")) }
            .ifBlank { readString(fields.optJSONObject("title")) }
        val key = readString(fields.optJSONObject("key"))
            .ifBlank { readString(fields.optJSONObject("id")) }
            .ifBlank { fallbackKey.orEmpty() }
            .ifBlank { label.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_') }

        if (key.isBlank() || label.isBlank()) return null

        val type = readString(fields.optJSONObject("type")).ifBlank { "text" }.lowercase()
        val rawTarget = readString(fields.optJSONObject("target"))
            .ifBlank { readString(fields.optJSONObject("form")) }
            .ifBlank { "all" }
        val options = readStringList(fields.optJSONObject("options"))
        val required = readBoolean(fields.optJSONObject("required"))
        val placeholder = readString(fields.optJSONObject("placeholder"))

        return CustomFieldConfig(
            key = key,
            label = label,
            type = type,
            target = CustomFieldTarget.fromRaw(rawTarget),
            options = options,
            required = required,
            placeholder = placeholder
        )
    }

    private fun readStringList(field: JSONObject?): List<String> {
        val values = field?.optJSONObject("arrayValue")?.optJSONArray("values") ?: return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until values.length()) {
            val item = values.optJSONObject(i) ?: continue
            val direct = readString(item)
            if (direct.isNotBlank()) {
                out.add(direct)
            } else {
                val nested = item.optJSONObject("mapValue")?.optJSONObject("fields")
                if (nested != null) {
                    val label = readString(nested.optJSONObject("label"))
                        .ifBlank { readString(nested.optJSONObject("name")) }
                        .ifBlank { readString(nested.optJSONObject("value")) }
                    if (label.isNotBlank()) out.add(label)
                }
            }
        }
        return out
    }

    fun readString(valObj: JSONObject?): String {
        if (valObj == null) return ""
        if (valObj.has("stringValue")) return valObj.optString("stringValue", "")
        if (valObj.has("integerValue")) return valObj.optString("integerValue", "")
        if (valObj.has("doubleValue")) return valObj.optDouble("doubleValue").toString()
        if (valObj.has("booleanValue")) return valObj.optBoolean("booleanValue").toString()
        return ""
    }

    fun readDouble(valObj: JSONObject?): Double {
        if (valObj == null) return 0.0
        if (valObj.has("doubleValue")) return valObj.optDouble("doubleValue", 0.0)
        if (valObj.has("integerValue")) {
            return valObj.optString("integerValue", "0").toDoubleOrNull() ?: 0.0
        }
        if (valObj.has("stringValue")) {
            return valObj.optString("stringValue", "0").toDoubleOrNull() ?: 0.0
        }
        return 0.0
    }

    fun readBoolean(valObj: JSONObject?): Boolean {
        if (valObj == null) return false
        if (valObj.has("booleanValue")) return valObj.optBoolean("booleanValue", false)
        if (valObj.has("stringValue")) return valObj.optString("stringValue", "").equals("true", ignoreCase = true)
        return false
    }

    private fun stringVal(value: String): JSONObject =
        JSONObject().apply { put("stringValue", value) }

    private fun boolVal(value: Boolean): JSONObject =
        JSONObject().apply { put("booleanValue", value) }

    private fun numberVal(value: Double): JSONObject {
        val safe = if (value.isFinite()) value else 0.0
        return JSONObject().apply {
            if (safe % 1.0 == 0.0) {
                put("integerValue", safe.toLong().toString())
            } else {
                put("doubleValue", safe)
            }
        }
    }

    private fun customValuesMapVal(map: Map<String, String>): JSONObject {
        val fields = JSONObject()
        for ((k, v) in map) {
            fields.put(k, stringVal(v))
        }
        return JSONObject().apply {
            put("mapValue", JSONObject().apply {
                put("fields", fields)
            })
        }
    }
}
