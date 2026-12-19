package com.example.callcrm.util

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.random.Random

object FormatUtils {

    val COLOMBO_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Colombo")
    private val lkrFormatter = DecimalFormat("#,##0.##")
    private val lkrWholeFormatter = DecimalFormat("#,##0")
    private val weightFormatter = DecimalFormat("0.##")

    private fun colomboSdf(pattern: String): SimpleDateFormat {
        return SimpleDateFormat(pattern, Locale.US).apply {
            timeZone = COLOMBO_TIME_ZONE
        }
    }

    private fun colomboCalendar(date: Date? = null): Calendar {
        return Calendar.getInstance(COLOMBO_TIME_ZONE, Locale.US).apply {
            if (date != null) time = date
        }
    }

    fun generateRecordId(): String {
        val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
        val suffix = buildString {
            repeat(4) {
                append(chars[Random.nextInt(chars.length)])
            }
        }
        return "rec_${System.currentTimeMillis()}_$suffix"
    }

    fun normalizePhoneKey(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        return if (digits.length >= 9) digits.takeLast(9) else digits
    }

    fun phonesMatch(a: String, b: String): Boolean {
        val keyA = normalizePhoneKey(a)
        val keyB = normalizePhoneKey(b)
        return keyA.isNotEmpty() && keyA == keyB
    }

    fun capitalizeFirst(input: String): String {
        if (input.isEmpty()) return input
        val first = input[0]
        return if (first.isLowerCase()) {
            first.uppercaseChar() + input.substring(1)
        } else {
            input
        }
    }

    fun capitalizeWordsStart(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        var capNext = true
        for (ch in input) {
            if (capNext && ch.isLetter()) {
                sb.append(ch.uppercaseChar())
                capNext = false
            } else {
                sb.append(ch)
                capNext = ch == ' '
            }
        }
        return sb.toString()
    }

    fun todayDate(): String {
        return colomboSdf("yyyy-MM-dd").format(Date())
    }

    fun yesterdayDate(): String {
        val cal = colomboCalendar()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        return colomboSdf("yyyy-MM-dd").format(cal.time)
    }

    fun tomorrowDate(): String {
        val cal = colomboCalendar()
        cal.add(Calendar.DAY_OF_YEAR, 1)
        return colomboSdf("yyyy-MM-dd").format(cal.time)
    }

    fun shiftDate(dateStr: String, deltaDays: Int): String {
        return try {
            val sdf = colomboSdf("yyyy-MM-dd")
            val parsed = sdf.parse(dateStr.take(10)) ?: Date()
            val cal = colomboCalendar(parsed).apply {
                add(Calendar.DAY_OF_YEAR, deltaDays)
            }
            sdf.format(cal.time)
        } catch (_: Exception) {
            todayDate()
        }
    }

    fun formatDateFromMillis(millis: Long): String {
        return colomboSdf("yyyy-MM-dd").format(Date(millis))
    }

    fun currentTimeHm(): String {
        return colomboSdf("HH:mm").format(Date())
    }

    fun formatTimeFromMillis(millis: Long): String {
        return colomboSdf("HH:mm").format(Date(millis))
    }

    fun formatFriendlyTime(millis: Long): String {
        return colomboSdf("hh:mm a").format(Date(millis))
    }

    fun formatDurationSeconds(seconds: Long): String {
        if (seconds <= 0L) return "0s"
        val mins = seconds / 60L
        val secs = seconds % 60L
        return when {
            mins >= 60L -> {
                val hrs = mins / 60L
                val remMins = mins % 60L
                "${hrs}h ${remMins}m"
            }
            mins > 0L -> "${mins}m ${secs}s"
            else -> "${secs}s"
        }
    }

    fun formatLkr(amount: Double): String {
        val safe = if (amount.isFinite()) amount else 0.0
        return if (safe % 1.0 == 0.0) {
            "LKR ${lkrWholeFormatter.format(safe)}"
        } else {
            "LKR ${lkrFormatter.format(safe)}"
        }
    }

    fun formatWeight(grams: Double): String {
        return "${weightFormatter.format(grams)} g"
    }

    fun isDateTodayOrOverdue(dateStr: String, today: String = todayDate()): Boolean {
        val clean = dateStr.trim()
        if (clean.length < 10) return false
        val normalized = clean.take(10)
        return normalized <= today
    }

    fun isDateOverdue(dateStr: String, today: String = todayDate()): Boolean {
        val clean = dateStr.trim()
        if (clean.length < 10) return false
        val normalized = clean.take(10)
        return normalized < today
    }

    fun resolveCompanyForSimHint(companies: List<String>, simHint: String): String {
        if (simHint.isBlank()) return companies.firstOrNull().orEmpty()
        val trimmed = simHint.trim()
        val hintCode = extractCompanyCode(trimmed)
        return companies.firstOrNull { it.equals(trimmed, ignoreCase = true) }
            ?: companies.firstOrNull {
                extractCompanyCode(it).equals(hintCode, ignoreCase = true) ||
                    it.contains("($hintCode)", ignoreCase = true) ||
                    it.contains(trimmed, ignoreCase = true)
            }
            ?: companies.firstOrNull().orEmpty()
    }

    fun formatDdMmYyyy(isoDate: String): String {
        val clean = isoDate.trim().take(10)
        val parts = clean.split("-")
        return if (parts.size == 3 && parts[0].length == 4) {
            "${parts[2]}/${parts[1]}/${parts[0]}"
        } else {
            clean
        }
    }

    /**
     * Normalizes "yyyy-MM-dd", ISO timestamps ("yyyy-MM-ddTHH:mm..."), "yyyy/MM/dd",
     * and "dd/MM/yyyy" / "dd-MM-yyyy" into "yyyy-MM-dd", or "" if blank/invalid.
     */
    fun normalizeIsoDate(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val datePart = trimmed.substringBefore('T').substringBefore(' ').trim()
        val isoDash = Regex("""^(\d{4})[-/](\d{1,2})[-/](\d{1,2})$""").matchEntire(datePart)
        if (isoDash != null) {
            val (y, m, d) = isoDash.destructured
            return "${y.padStart(4, '0')}-${m.padStart(2, '0')}-${d.padStart(2, '0')}"
        }
        val dmy = Regex("""^(\d{1,2})[-/](\d{1,2})[-/](\d{4})$""").matchEntire(datePart)
        if (dmy != null) {
            val (d, m, y) = dmy.destructured
            return "${y.padStart(4, '0')}-${m.padStart(2, '0')}-${d.padStart(2, '0')}"
        }
        return ""
    }

    fun normalizeShowroom(branchOrShowroom: String): String {
        val lower = branchOrShowroom.trim().lowercase()
        return when {
            lower.contains("nawala") -> "Nawala"
            lower.contains("mount") -> "Mount Lavinia"
            else -> branchOrShowroom.trim()
        }
    }

    val REPORT_COMPANY_CODES = listOf("CMG", "JE", "RNLMLV", "RNLNWL", "C4G", "GB", "3CX")

    fun parseFlexibleDouble(raw: String): Double {
        val cleaned = raw.trim()
            .replace(",", "")
            .replace("Rs.", "", ignoreCase = true)
            .replace("LKR", "", ignoreCase = true)
            .trim()
        if (cleaned.isEmpty()) return 0.0
        cleaned.toDoubleOrNull()?.let { return if (it.isFinite() && it >= 0.0) it else 0.0 }
        val match = Regex("""(\d+(?:\.\d+)?)""").find(cleaned)?.groupValues?.getOrNull(1)
        val parsed = match?.toDoubleOrNull() ?: 0.0
        return if (parsed.isFinite() && parsed >= 0.0) parsed else 0.0
    }

    fun normalizeCompanyName(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val code = extractCompanyCode(trimmed)
        val lower = trimmed.lowercase()
        val compact = lower.replace(Regex("""[\s\-_–—/]+"""), "")
        val hasMount = lower.contains("mount") || Regex("""\bmlv\b""").containsMatchIn(lower) ||
            Regex("""\bmvl\b""").containsMatchIn(lower) || compact.contains("rnlmlv") || compact.contains("rnlmvl")
        val hasNawala = lower.contains("nawala") || Regex("""\bnwl\b""").containsMatchIn(lower) ||
            compact.contains("rnlnwl")
        return when {
            code == "CMG" || lower.contains("cash my gold") ->
                "Cash My Gold (CMG)"
            code == "JE" || lower.contains("jewell exchange") || lower.contains("jewel exchange") ->
                "Jewell Exchange (JE)"
            code == "C4G" || lower.contains("cash for gold") ->
                "Cash For Gold (C4G)"
            code == "GB" || lower.contains("gold brothers") ->
                "Gold Brothers (GB)"
            code == "3CX" || compact == "3cx" ->
                "3CX"
            code == "RNLMLV" || code == "RNLMVL" || code == "MLV" || code == "MVL" ||
                hasMount || compact == "mountlavinia" ->
                "Ran Lanka - Mount Lavinia (RNLMLV)"
            code == "RNLNWL" || code == "NWL" || hasNawala || compact == "nawala" ->
                "Ran Lanka - Nawala (RNLNWL)"
            code == "RNL" || compact == "ranlanka" || compact == "rnl" ->
                "Ran Lanka - Mount Lavinia (RNLMLV)"
            else -> trimmed
        }
    }

    fun normalizeRanLankaCompanyList(
        rawCompanies: List<String>,
        fallbackToDefaults: Boolean = true
    ): List<String> {
        val seenKeys = LinkedHashSet<String>()
        val result = ArrayList<String>()
        for (raw in rawCompanies) {
            val normalized = normalizeCompanyName(raw)
            if (normalized.isEmpty()) continue
            val dedupKey = normalized.lowercase()
            if (seenKeys.add(dedupKey)) {
                result.add(normalized)
            }
        }
        return if (result.isEmpty() && fallbackToDefaults) {
            listOf(
                "Cash My Gold (CMG)",
                "Jewell Exchange (JE)",
                "Ran Lanka - Mount Lavinia (RNLMLV)",
                "Ran Lanka - Nawala (RNLNWL)",
                "Cash For Gold (C4G)",
                "Gold Brothers (GB)",
                "3CX"
            )
        } else {
            result
        }
    }

    fun extractCompanyCode(companyDisplay: String): String {
        val parenMatch = Regex("""\(([A-Za-z0-9]+)\)""").find(companyDisplay)
        if (parenMatch != null) {
            val code = parenMatch.groupValues[1].uppercase()
            return when (code) {
                "RNLMVL", "MLV", "MVL" -> "RNLMLV"
                "NWL" -> "RNLNWL"
                "RNL" -> {
                    val lower = companyDisplay.trim().lowercase()
                    when {
                        lower.contains("nawala") || lower.contains("nwl") -> "RNLNWL"
                        lower.contains("mount") || lower.contains("mlv") || lower.contains("mvl") -> "RNLMLV"
                        else -> "RNL"
                    }
                }
                else -> code
            }
        }
        val lower = companyDisplay.trim().lowercase()
        val compact = lower.replace(Regex("""[\s\-_–—/]+"""), "")
        return when {
            lower.contains("cash my gold") || lower.contains("cmg") -> "CMG"
            lower.contains("jewell exchange") || lower.contains("jewel exchange") -> "JE"
            lower.contains("cash for gold") || lower.contains("c4g") -> "C4G"
            lower.contains("gold brothers") || lower == "gb" -> "GB"
            compact.contains("rnlnwl") || (lower.contains("ran") && (lower.contains("nawala") || Regex("""\bnwl\b""").containsMatchIn(lower))) ||
                compact == "nwl" || compact == "nawala" -> "RNLNWL"
            compact.contains("rnlmlv") || compact.contains("rnlmvl") ||
                (lower.contains("ran") && (lower.contains("mount") || Regex("""\bmlv\b|\bmvl\b""").containsMatchIn(lower))) ||
                compact == "mlv" || compact == "mvl" || compact == "mountlavinia" -> "RNLMLV"
            compact == "ranlanka" || compact == "rnl" -> "RNL"
            lower.contains("3cx") -> "3CX"
            else -> companyDisplay.trim().uppercase()
        }
    }

    fun matchesCompanyEntry(
        company: String,
        branch: String = "",
        showroom: String = "",
        companyFilter: String
    ): Boolean {
        val cleanFilter = companyFilter.trim()
        if (cleanFilter.isEmpty()) return true
        if (company.trim().equals(cleanFilter, ignoreCase = true)) return true

        val code = extractCompanyCode(cleanFilter)
        val filterLower = cleanFilter.lowercase()
        val compLower = company.trim().lowercase()
        val locLower = "${branch.trim()} ${showroom.trim()} $compLower".lowercase()

        if ((filterLower.contains("ran lanka") || code == "RNL" || code == "RNLMLV") &&
            (filterLower.contains("mount") || code == "RNL")
        ) {
            val isRanLanka = compLower.contains("ran lanka") ||
                compLower.contains("ranlanka") ||
                Regex("""\brnl\b""").containsMatchIn(compLower) ||
                compLower.contains("(rnl)") ||
                compLower.contains("rnlmlv") ||
                compLower.contains("rnlmvl")
            val isNawala = locLower.contains("nawala") || locLower.contains("rnlnwl")
            if (isRanLanka && !isNawala) return true
        }

        if (matchesCompanyCode(company, branch, showroom, code)) return true

        // Fallback name match for custom Admin-added companies
        val strippedName = cleanFilter.replace(Regex("""\([^)]+\)"""), "").trim().lowercase()
        return strippedName.length >= 3 && compLower.contains(strippedName)
    }

    fun matchesCompanyCode(
        company: String,
        branch: String = "",
        showroom: String = "",
        code: String
    ): Boolean {
        val c = company.trim().lowercase()
        val loc = "${branch.trim()} ${showroom.trim()} $c".lowercase()
        return when (code.trim().uppercase()) {
            "CMG" -> c.contains("cmg") || c.contains("cash my gold")
            "JE" -> Regex("""\bje\b""").containsMatchIn(c) ||
                c.contains("(je)") ||
                c.contains("jewell exchange") ||
                c.contains("jewel exchange")
            "RNL" -> (c.contains("ran lanka") || c.contains("ranlanka") || Regex("""\brnl\b""").containsMatchIn(c) || c.contains("(rnl)") || c.contains("rnlmlv") || c.contains("rnlmvl")) &&
                !loc.contains("nawala") && !c.contains("rnlnwl")
            "RNLMLV", "RNLMVL" -> c.contains("rnlmlv") || c.contains("rnlmvl") ||
                ((c.contains("ran lanka") || c.contains("ranlanka") || Regex("""\brnl\b""").containsMatchIn(c) || c.contains("(rnl)")) &&
                    (loc.contains("mount") || loc.contains("mlv") || (!loc.contains("nawala") && !loc.contains("nwl") && !c.contains("rnlnwl"))))
            "RNLNWL" -> c.contains("rnlnwl") ||
                ((c.contains("ran lanka") || c.contains("ranlanka") || Regex("""\brnl\b""").containsMatchIn(c) || c.contains("(rnl)")) &&
                    (loc.contains("nawala") || loc.contains("nwl")))
            "C4G" -> c.contains("c4g") || c.contains("cash for gold")
            "GB" -> c.contains("gold brothers") || c.contains("(gb)") || Regex("""\bgb\b""").containsMatchIn(c)
            "3CX" -> c.contains("3cx")
            else -> c == code.trim().lowercase() || c.contains("(${code.trim().lowercase()})")
        }
    }

    fun weekRangeForDate(dateStr: String): Pair<String, String> {
        return try {
            val sdf = colomboSdf("yyyy-MM-dd")
            val parsed = sdf.parse(dateStr.take(10)) ?: Date()
            val cal = colomboCalendar(parsed).apply {
                firstDayOfWeek = Calendar.MONDAY
                val dow = get(Calendar.DAY_OF_WEEK)
                val diff = if (dow == Calendar.SUNDAY) -6 else (Calendar.MONDAY - dow)
                add(Calendar.DAY_OF_YEAR, diff)
            }
            val start = sdf.format(cal.time)
            cal.add(Calendar.DAY_OF_YEAR, 6)
            val end = sdf.format(cal.time)
            start to end
        } catch (_: Exception) {
            val d = todayDate()
            d to d
        }
    }

    fun monthRangeForDate(dateStr: String): Pair<String, String> {
        return try {
            val sdf = colomboSdf("yyyy-MM-dd")
            val parsed = sdf.parse(dateStr.take(10)) ?: Date()
            val cal = colomboCalendar(parsed).apply {
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val start = sdf.format(cal.time)
            cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
            val end = sdf.format(cal.time)
            start to end
        } catch (_: Exception) {
            val d = todayDate()
            d to d
        }
    }

    fun shiftMonth(dateStr: String, deltaMonths: Int): String {
        return try {
            val sdf = colomboSdf("yyyy-MM-dd")
            val parsed = sdf.parse(dateStr.take(10)) ?: Date()
            val cal = colomboCalendar(parsed).apply {
                add(Calendar.MONTH, deltaMonths)
            }
            sdf.format(cal.time)
        } catch (_: Exception) {
            todayDate()
        }
    }

    fun formatMonthLabel(dateStr: String): String {
        return try {
            val sdf = colomboSdf("yyyy-MM-dd")
            val parsed = sdf.parse(dateStr.take(10)) ?: Date()
            colomboSdf("MMMM yyyy").format(parsed)
        } catch (_: Exception) {
            dateStr.take(7)
        }
    }
}
