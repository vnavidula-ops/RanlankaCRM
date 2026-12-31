package com.example.callcrm.data

import com.example.callcrm.model.BossCallLogPayload
import com.example.callcrm.model.CallAttempt
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmSharedState
import com.example.callcrm.model.CrmWebSettings
import com.example.callcrm.model.CustomFieldConfig
import com.example.callcrm.model.CustomFieldTarget
import com.example.callcrm.model.DeviceCallLogEntry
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
        val accessMapFields = fields.optJSONObject("accessControl")?.optJSONObject("mapValue")?.optJSONObject("fields")
        val schemaVersion = accessMapFields?.let { readDouble(it.optJSONObject("companiesSchemaVersion")).toInt() } ?: 0
        val respectSavedCompanies = schemaVersion >= CrmAccessControlConfig.CURRENT_COMPANIES_SCHEMA_VERSION
        val settings = parseSettings(fields.optJSONObject("settings"), respectSavedCompanies = respectSavedCompanies)
        val accessControl = parseAccessControl(fields.optJSONObject("accessControl"), settings)
        val customFields = parseCustomFieldsConfig(fields.optJSONObject("customFieldsConfig"))
        val bossCallLogs = parseBossCallLogs(fields.optJSONObject("bossCallLogs"))

        return CrmSharedState(
            records = records,
            settings = settings,
            accessControl = accessControl,
            customFieldsConfig = customFields,
            bossCallLogs = bossCallLogs,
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
            addToFollowUps = readBoolean(fields.optJSONObject("addToFollowUps")) ||
                readString(fields.optJSONObject("addToFollowUps")).equals("true", ignoreCase = true),
            isWalkIn = readBoolean(fields.optJSONObject("isWalkIn")),
            cancelled = readBoolean(fields.optJSONObject("cancelled")),
            cancelReason = readString(fields.optJSONObject("cancelReason")),
            manualRegular = readBoolean(fields.optJSONObject("manualRegular")),
            createdById = readString(fields.optJSONObject("createdById")),
            createdByName = readString(fields.optJSONObject("createdByName")),
            source = readString(fields.optJSONObject("source")),
            createdAtMs = readDouble(fields.optJSONObject("createdAtMs")).toLong(),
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
        if (record.addToFollowUps || fields.has("addToFollowUps")) {
            fields.put("addToFollowUps", boolVal(record.addToFollowUps))
        }
        fields.put("isWalkIn", boolVal(record.isWalkIn))
        fields.put("cancelled", boolVal(record.cancelled))
        fields.put("cancelReason", stringVal(record.cancelReason))
        fields.put("manualRegular", boolVal(record.manualRegular))
        fields.put("createdById", stringVal(record.createdById))
        fields.put("createdByName", stringVal(record.createdByName))
        fields.put("source", stringVal(record.source))
        if (record.createdAtMs > 0L) {
            fields.put("createdAtMs", JSONObject().put("integerValue", record.createdAtMs.toString()))
        }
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
                configured = false,
                companiesSchemaVersion = 0
            )

        val configured = if (fields.has("configured")) readBoolean(fields.optJSONObject("configured")) else true
        val schemaVersion = readDouble(fields.optJSONObject("companiesSchemaVersion")).toInt()
        val respectAdminList = schemaVersion >= CrmAccessControlConfig.CURRENT_COMPANIES_SCHEMA_VERSION

        val parsedCompanies = readStringList(fields.optJSONObject("companies"))
        val normalizedParsed = if (parsedCompanies.isNotEmpty()) {
            FormatUtils.normalizeRanLankaCompanyList(parsedCompanies, fallbackToDefaults = false)
        } else {
            emptyList()
        }

        val companies: List<String>
        val missingDefaults: List<String>
        if (respectAdminList && normalizedParsed.isNotEmpty()) {
            // Admin explicitly saved this exact list (respect deletions and additions permanently)
            companies = normalizedParsed
            missingDefaults = emptyList()
        } else {
            // Legacy doc (schema < 2): merge the 7 defaults once and deduplicate Ran Lanka variants
            missingDefaults = defaultMerged.filter { def ->
                normalizedParsed.none { existing -> existing.equals(def, ignoreCase = true) }
            }
            companies = if (normalizedParsed.isNotEmpty()) {
                (normalizedParsed + missingDefaults).distinct()
            } else {
                defaultMerged
            }
        }

        val bossList = if (fields.has("bossCompanies")) {
            val raw = FormatUtils.normalizeRanLankaCompanyList(readStringList(fields.optJSONObject("bossCompanies")), fallbackToDefaults = false)
                .filter { r -> companies.any { it.equals(r, ignoreCase = true) } }
            if (raw.isEmpty()) companies else (raw + missingDefaults).distinct().filter { r -> companies.any { it.equals(r, ignoreCase = true) } }
        } else {
            companies
        }
        val managerList = if (fields.has("managerCompanies")) {
            val raw = FormatUtils.normalizeRanLankaCompanyList(readStringList(fields.optJSONObject("managerCompanies")), fallbackToDefaults = false)
                .filter { r -> companies.any { it.equals(r, ignoreCase = true) } }
            if (raw.isEmpty()) companies else (raw + missingDefaults).distinct().filter { r -> companies.any { it.equals(r, ignoreCase = true) } }
        } else {
            companies
        }
        val staffList = if (fields.has("staffCompanies")) {
            val raw = FormatUtils.normalizeRanLankaCompanyList(readStringList(fields.optJSONObject("staffCompanies")), fallbackToDefaults = false)
                .filter { r -> companies.any { it.equals(r, ignoreCase = true) } }
            if (raw.isEmpty()) companies else (raw + missingDefaults).distinct().filter { r -> companies.any { it.equals(r, ignoreCase = true) } }
        } else {
            companies
        }
        val adminEmail = readString(fields.optJSONObject("adminEmail"))
            .ifBlank { CrmAccessControlConfig.DEFAULT_ADMIN_EMAIL }
        val adminPasswordChanged = readBoolean(fields.optJSONObject("adminPasswordChanged"))
        val accounts = parseAccounts(fields.optJSONObject("accounts"))

        return CrmAccessControlConfig(
            companies = companies,
            bossCompanies = bossList,
            managerCompanies = managerList,
            staffCompanies = staffList,
            adminEmail = adminEmail,
            adminPasswordChanged = adminPasswordChanged,
            configured = configured,
            companiesSchemaVersion = schemaVersion,
            accounts = accounts
        )
    }

    fun buildAccessControlPatchBody(
        config: CrmAccessControlConfig,
        currentSettings: CrmWebSettings
    ): String {
        val cleanCompanies = FormatUtils.normalizeRanLankaCompanyList(
            config.companies,
            fallbackToDefaults = false
        ).ifEmpty {
            FormatUtils.normalizeRanLankaCompanyList(currentSettings.companies, fallbackToDefaults = true)
        }
        val allowedSet = cleanCompanies.map { it.lowercase() }.toSet()
        fun filterRoleList(items: List<String>): List<String> =
            FormatUtils.normalizeRanLankaCompanyList(items, fallbackToDefaults = false)
                .filter { it.lowercase() in allowedSet }

        val accessFields = JSONObject().apply {
            put("companies", stringArrayVal(cleanCompanies))
            put("bossCompanies", stringArrayVal(filterRoleList(config.bossCompanies)))
            put("managerCompanies", stringArrayVal(filterRoleList(config.managerCompanies)))
            put("staffCompanies", stringArrayVal(filterRoleList(config.staffCompanies)))
            put("adminEmail", stringVal(config.adminEmail.ifBlank { CrmAccessControlConfig.DEFAULT_ADMIN_EMAIL }))
            put("adminPasswordChanged", boolVal(config.adminPasswordChanged))
            put("configured", boolVal(true))
            put(
                "companiesSchemaVersion",
                JSONObject().put("integerValue", CrmAccessControlConfig.CURRENT_COMPANIES_SCHEMA_VERSION.toString())
            )
            put("accounts", encodeAccounts(config.accounts, allowedSet))
        }

        // Write exact saved company list to settings.companies too so deleted companies never resurrect
        val settingsFields = JSONObject().apply {
            put("companies", stringArrayVal(cleanCompanies))
        }

        val fields = JSONObject().apply {
            put("accessControl", JSONObject().put("mapValue", JSONObject().put("fields", accessFields)))
            put("settings", JSONObject().put("mapValue", JSONObject().put("fields", settingsFields)))
        }
        return JSONObject().put("fields", fields).toString()
    }

    private fun parseAccounts(field: JSONObject?): List<com.example.callcrm.model.CrmUserAccount> {
        val values = field?.optJSONObject("arrayValue")?.optJSONArray("values") ?: return emptyList()
        val result = mutableListOf<com.example.callcrm.model.CrmUserAccount>()
        val seenEmails = mutableSetOf<String>()
        for (i in 0 until values.length()) {
            val mapFields = values.optJSONObject(i)
                ?.optJSONObject("mapValue")
                ?.optJSONObject("fields") ?: continue
            val email = readString(mapFields.optJSONObject("email")).trim().lowercase()
            if (email.isBlank() || email in seenEmails) continue
            seenEmails.add(email)
            val roleStr = readString(mapFields.optJSONObject("role")).trim().uppercase()
            val role = when (roleStr) {
                "SUPER_ADMIN" -> com.example.callcrm.model.CrmUserRole.SUPER_ADMIN
                "ADMIN" -> com.example.callcrm.model.CrmUserRole.ADMIN
                "BOSS" -> com.example.callcrm.model.CrmUserRole.BOSS
                "MANAGER" -> com.example.callcrm.model.CrmUserRole.MANAGER
                else -> com.example.callcrm.model.CrmUserRole.STAFF
            }
            val active = if (mapFields.has("active")) readBoolean(mapFields.optJSONObject("active")) else true
            val rawAssigned = readStringList(mapFields.optJSONObject("assignedCompanies"))
            val assigned = if (rawAssigned.isNotEmpty()) {
                FormatUtils.normalizeRanLankaCompanyList(rawAssigned, fallbackToDefaults = false)
            } else {
                emptyList()
            }
            val rawViewable = readStringList(mapFields.optJSONObject("viewableCallLogEmails"))
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() && !it.equals(email, ignoreCase = true) }
                .distinct()
            result.add(
                com.example.callcrm.model.CrmUserAccount(
                    uid = readString(mapFields.optJSONObject("uid")).trim(),
                    email = email,
                    displayName = readString(mapFields.optJSONObject("displayName")).trim(),
                    role = role,
                    assignedCompanies = assigned,
                    viewableCallLogEmails = rawViewable,
                    canViewAllSummary = if (mapFields.has("canViewAllSummary")) {
                        readBoolean(mapFields.optJSONObject("canViewAllSummary"))
                    } else {
                        false
                    },
                    active = active,
                    createdAt = readString(mapFields.optJSONObject("createdAt")).trim()
                )
            )
        }
        return result
    }

    private fun encodeAccounts(
        accounts: List<com.example.callcrm.model.CrmUserAccount>,
        allowedCompaniesLower: Set<String>
    ): JSONObject {
        val arr = JSONArray()
        val seenEmails = mutableSetOf<String>()
        accounts.forEach { acc ->
            val cleanEmail = acc.email.trim().lowercase()
            if (cleanEmail.isBlank() || cleanEmail in seenEmails) return@forEach
            seenEmails.add(cleanEmail)
            val cleanAssigned = FormatUtils.normalizeRanLankaCompanyList(
                acc.assignedCompanies,
                fallbackToDefaults = false
            ).filter { it.lowercase() in allowedCompaniesLower }
            val cleanViewable = acc.viewableCallLogEmails
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() && !it.equals(cleanEmail, ignoreCase = true) }
                .distinct()
            // Never store passwords or auth tokens in Firestore — metadata only.
            val fields = JSONObject().apply {
                put("uid", stringVal(acc.uid.trim()))
                put("email", stringVal(cleanEmail))
                put("displayName", stringVal(acc.displayName.trim()))
                put("role", stringVal(acc.role.name))
                put("assignedCompanies", stringArrayVal(cleanAssigned))
                put("viewableCallLogEmails", stringArrayVal(cleanViewable))
                put("canViewAllSummary", boolVal(acc.canViewAllSummary))
                put("active", boolVal(acc.active))
                put("createdAt", stringVal(acc.createdAt.trim()))
            }
            arr.put(JSONObject().put("mapValue", JSONObject().put("fields", fields)))
        }
        return JSONObject().put("arrayValue", JSONObject().put("values", arr))
    }

    private fun stringArrayVal(items: List<String>): JSONObject {
        val arr = JSONArray()
        items.map { it.trim() }.filter { it.isNotBlank() }.distinct().forEach { item ->
            arr.put(stringVal(item))
        }
        return JSONObject().put("arrayValue", JSONObject().put("values", arr))
    }

    private fun parseSettings(
        settingsField: JSONObject?,
        respectSavedCompanies: Boolean = false
    ): CrmWebSettings {
        val fields = settingsField?.optJSONObject("mapValue")?.optJSONObject("fields")
            ?: return CrmWebSettings()

        val parsedCompanies = readStringList(fields.optJSONObject("companies"))
        val companies = if (respectSavedCompanies && parsedCompanies.isNotEmpty()) {
            FormatUtils.normalizeRanLankaCompanyList(parsedCompanies, fallbackToDefaults = false)
                .ifEmpty { CrmWebSettings.DEFAULT_COMPANIES }
        } else {
            FormatUtils.normalizeRanLankaCompanyList(parsedCompanies + CrmWebSettings.DEFAULT_COMPANIES)
        }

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

    private fun parseBossCallLogs(bossField: JSONObject?): BossCallLogPayload {
        val fields = bossField?.optJSONObject("mapValue")?.optJSONObject("fields")
            ?: return BossCallLogPayload()
        val callValues = fields.optJSONObject("calls")
            ?.optJSONObject("arrayValue")
            ?.optJSONArray("values")
            ?: JSONArray()
        val calls = ArrayList<DeviceCallLogEntry>(callValues.length())
        for (i in 0 until callValues.length()) {
            val itemFields = callValues.optJSONObject(i)
                ?.optJSONObject("mapValue")
                ?.optJSONObject("fields") ?: continue
            val attemptsArr = itemFields.optJSONObject("attempts")
                ?.optJSONObject("arrayValue")
                ?.optJSONArray("values")
            val attempts = mutableListOf<CallAttempt>()
            if (attemptsArr != null) {
                for (j in 0 until attemptsArr.length()) {
                    val af = attemptsArr.optJSONObject(j)
                        ?.optJSONObject("mapValue")
                        ?.optJSONObject("fields") ?: continue
                    attempts.add(
                        CallAttempt(
                            id = readString(af.optJSONObject("id")),
                            direction = readString(af.optJSONObject("direction")).ifBlank { "Incoming" },
                            durationText = readString(af.optJSONObject("durationText")).ifBlank { "0s" },
                            durationSeconds = readDouble(af.optJSONObject("durationSeconds")).toLong(),
                            timestampMillis = readDouble(af.optJSONObject("timestampMillis")).toLong(),
                            callDate = readString(af.optJSONObject("callDate")),
                            time = readString(af.optJSONObject("time")),
                            simSlot = readDouble(af.optJSONObject("simSlot")).toInt(),
                            simCompanyHint = readString(af.optJSONObject("simCompanyHint")),
                            callSource = readString(af.optJSONObject("callSource"))
                        )
                    )
                }
            }
            calls.add(
                DeviceCallLogEntry(
                    id = readString(itemFields.optJSONObject("id")),
                    name = readString(itemFields.optJSONObject("name")),
                    phone = readString(itemFields.optJSONObject("phone")),
                    direction = readString(itemFields.optJSONObject("direction")).ifBlank { "Incoming" },
                    durationText = readString(itemFields.optJSONObject("durationText")).ifBlank { "0s" },
                    durationSeconds = readDouble(itemFields.optJSONObject("durationSeconds")).toLong(),
                    timestampMillis = readDouble(itemFields.optJSONObject("timestampMillis")).toLong(),
                    callDate = readString(itemFields.optJSONObject("callDate")),
                    time = readString(itemFields.optJSONObject("time")),
                    callCount = readDouble(itemFields.optJSONObject("callCount")).toInt().coerceAtLeast(1),
                    calls = attempts,
                    simSlot = itemFields.optJSONObject("simSlot")?.let { readDouble(it).toInt() } ?: -1,
                    simCompanyHint = readString(itemFields.optJSONObject("simCompanyHint")),
                    nameSource = readString(itemFields.optJSONObject("nameSource")),
                    callSource = readString(itemFields.optJSONObject("callSource")),
                    recordingStorageBucket = readString(itemFields.optJSONObject("recordingStorageBucket")),
                    recordingStoragePath = readString(itemFields.optJSONObject("recordingStoragePath")),
                    recordingName = readString(itemFields.optJSONObject("recordingName")),
                    recordingMimeType = readString(itemFields.optJSONObject("recordingMimeType")),
                    recordingSizeBytes = readDouble(itemFields.optJSONObject("recordingSizeBytes")).toLong(),
                    recordingTimestampMillis = readDouble(itemFields.optJSONObject("recordingTimestampMillis")).toLong()
                )
            )
        }
        return BossCallLogPayload(
            ownerName = readString(fields.optJSONObject("ownerName")),
            ownerEmail = readString(fields.optJSONObject("ownerEmail")),
            ownerUid = readString(fields.optJSONObject("ownerUid")),
            lastSyncedAt = readString(fields.optJSONObject("lastSyncedAt")),
            lastSyncedMillis = readDouble(fields.optJSONObject("lastSyncedMillis")).toLong(),
            calls = calls
        )
    }

    fun buildBossCallLogsPatchBody(payload: BossCallLogPayload): String {
        val callsArray = JSONArray()
        for (entry in payload.calls.take(120)) {
            val attemptsArr = JSONArray()
            for (attempt in entry.calls.take(8)) {
                val af = JSONObject().apply {
                    put("id", stringVal(attempt.id))
                    put("direction", stringVal(attempt.direction))
                    put("durationText", stringVal(attempt.durationText))
                    put("durationSeconds", numberVal(attempt.durationSeconds.toDouble()))
                    put("timestampMillis", numberVal(attempt.timestampMillis.toDouble()))
                    put("callDate", stringVal(attempt.callDate))
                    put("time", stringVal(attempt.time))
                    put("simSlot", numberVal(attempt.simSlot.toDouble()))
                    put("simCompanyHint", stringVal(attempt.simCompanyHint))
                    put("callSource", stringVal(attempt.callSource))
                }
                attemptsArr.put(JSONObject().apply {
                    put("mapValue", JSONObject().apply { put("fields", af) })
                })
            }
            val itemFields = JSONObject().apply {
                put("id", stringVal(entry.id))
                put("name", stringVal(entry.name))
                put("phone", stringVal(entry.phone))
                put("direction", stringVal(entry.direction))
                put("durationText", stringVal(entry.durationText))
                put("durationSeconds", numberVal(entry.durationSeconds.toDouble()))
                put("timestampMillis", numberVal(entry.timestampMillis.toDouble()))
                put("callDate", stringVal(entry.callDate))
                put("time", stringVal(entry.time))
                put("callCount", numberVal(entry.callCount.coerceAtLeast(1).toDouble()))
                put("simSlot", numberVal(entry.simSlot.toDouble()))
                put("simCompanyHint", stringVal(entry.simCompanyHint))
                put("nameSource", stringVal(entry.nameSource))
                put("callSource", stringVal(entry.callSource))
                if (entry.recordingStoragePath.isNotBlank()) {
                    put("recordingStorageBucket", stringVal(entry.recordingStorageBucket))
                    put("recordingStoragePath", stringVal(entry.recordingStoragePath))
                    put("recordingName", stringVal(entry.recordingName))
                    put("recordingMimeType", stringVal(entry.recordingMimeType))
                    put("recordingSizeBytes", numberVal(entry.recordingSizeBytes.toDouble()))
                    put("recordingTimestampMillis", numberVal(entry.recordingTimestampMillis.toDouble()))
                }
                put("attempts", JSONObject().apply {
                    put("arrayValue", JSONObject().apply { put("values", attemptsArr) })
                })
            }
            callsArray.put(JSONObject().apply {
                put("mapValue", JSONObject().apply { put("fields", itemFields) })
            })
        }

        val bossFields = JSONObject().apply {
            put("ownerName", stringVal(payload.ownerName))
            put("ownerEmail", stringVal(payload.ownerEmail))
            put("ownerUid", stringVal(payload.ownerUid))
            put("lastSyncedAt", stringVal(payload.lastSyncedAt))
            put("lastSyncedMillis", numberVal(payload.lastSyncedMillis.toDouble()))
            put("calls", JSONObject().apply {
                put("arrayValue", JSONObject().apply { put("values", callsArray) })
            })
        }

        val fields = JSONObject().apply {
            put("bossCallLogs", JSONObject().apply {
                put("mapValue", JSONObject().apply { put("fields", bossFields) })
            })
        }
        return JSONObject().apply { put("fields", fields) }.toString()
    }
}
