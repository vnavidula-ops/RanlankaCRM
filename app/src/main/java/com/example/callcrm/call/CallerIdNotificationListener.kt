package com.example.callcrm.call

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.callcrm.CallCrmApplication
import com.example.callcrm.util.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

object CallerIdSuggestionBus {
    private val _updates = MutableStateFlow(0L)
    val updates: StateFlow<Long> = _updates.asStateFlow()

    fun notifyUpdated() {
        _updates.value = _updates.value + 1L
    }
}

object CallerIdTracker {
    @Volatile
    private var lastActivePhone: String = ""

    @Volatile
    private var lastActiveAtMillis: Long = 0L

    fun recordActivePhone(phone: String) {
        val key = FormatUtils.normalizePhoneKey(phone)
        if (key.length >= 7) {
            lastActivePhone = phone.trim()
            lastActiveAtMillis = System.currentTimeMillis()
        }
    }

    fun getRecentActivePhone(maxAgeMillis: Long = 180_000L): String {
        val now = System.currentTimeMillis()
        return if (lastActivePhone.isNotBlank() && (now - lastActiveAtMillis) <= maxAgeMillis) {
            lastActivePhone
        } else {
            ""
        }
    }
}

data class ParsedCallerId(
    val phoneKey: String,
    val suggestedName: String
)

object CallerIdParser {

    private val phoneRegex = Regex("""\+?\d[\d\s\-().]{6,18}\d""")

    private val ignoredExactPhrases = setOf(
        "truecaller",
        "caller id",
        "searching",
        "searching...",
        "identifying",
        "identifying...",
        "identifying caller",
        "incoming call",
        "ongoing call",
        "call in progress",
        "call ended",
        "missed call",
        "missed calls",
        "spam",
        "likely spam",
        "scam",
        "fraud",
        "telemarketer",
        "unknown",
        "unknown number",
        "private number",
        "hidden number",
        "no caller id",
        "calling",
        "dialing",
        "calls",
        "messages",
        "backup",
        "premium",
        "upgrade",
        "blocked call"
    )

    private val prefixRegexes = listOf(
        Regex("""(?i)^missed call(s)? from\s+"""),
        Regex("""(?i)^incoming call from\s+"""),
        Regex("""(?i)^outgoing call to\s+"""),
        Regex("""(?i)^call from\s+"""),
        Regex("""(?i)^identified by truecaller[:\s\-]*"""),
        Regex("""(?i)^truecaller[:\s\-]+""")
    )

    fun parseCallerIdFromTexts(
        title: String,
        text: String,
        bigText: String = "",
        subText: String = "",
        activePhoneFallback: String = ""
    ): ParsedCallerId? {
        val allStrings = listOf(title, text, bigText, subText).filter { it.isNotBlank() }
        if (allStrings.isEmpty()) return null

        // 1. Extract phone number from notification text or active call fallback
        var foundPhoneKey = ""
        for (raw in allStrings) {
            val match = phoneRegex.find(raw)
            if (match != null) {
                val digits = match.value.filter { it.isDigit() }
                if (digits.length in 7..15) {
                    val key = FormatUtils.normalizePhoneKey(digits)
                    if (key.length >= 7) {
                        foundPhoneKey = key
                        break
                    }
                }
            }
        }
        if (foundPhoneKey.isEmpty() && activePhoneFallback.isNotBlank()) {
            val fallbackKey = FormatUtils.normalizePhoneKey(activePhoneFallback)
            if (fallbackKey.length >= 7) {
                foundPhoneKey = fallbackKey
            }
        }
        if (foundPhoneKey.isEmpty()) return null

        // 2. Extract suggested caller name (prefer title, then text/bigText)
        val candidateStrings = listOf(title, text, bigText)
        for (candidate in candidateStrings) {
            val cleaned = cleanSuggestedName(candidate)
            if (cleaned.isNotEmpty()) {
                return ParsedCallerId(
                    phoneKey = foundPhoneKey,
                    suggestedName = FormatUtils.capitalizeWordsStart(cleaned)
                )
            }
        }
        return null
    }

    internal fun cleanSuggestedName(rawInput: String): String {
        var s = rawInput.trim()
        if (s.isEmpty()) return ""

        for (rx in prefixRegexes) {
            s = s.replace(rx, "")
        }

        // Remove trailing " • +9477..." or " - 077..." or "(+9477...)"
        s = s.replace(Regex("""\(\s*\+?\d[\d\s\-]{6,18}\s*\)"""), " ")
        s = s.replace(Regex("""(?i)\s*[•|\-]\s*identified by truecaller.*$"""), "")
        s = s.replace(Regex("""\s*[•|]\s*\+?\d[\d\s\-]{5,18}.*$"""), "")
        s = s.replace(Regex("""(?i)\s*[•|]\s*(mobile|home|work|incoming|outgoing|missed|spam).*$"""), "")
        s = s.replace(Regex("""\s+\+?\d[\d\s\-]{6,18}$"""), "")
        s = s.trim(' ', '-', ':', '|', '•', ',', '.')

        if (s.isEmpty()) return ""
        val lower = s.lowercase()
        if (lower in ignoredExactPhrases) return ""
        if (lower.startsWith("you have ") || lower.contains("new message") || lower.contains("missed calls")) {
            return ""
        }
        // Must have at least 2 letters and not look like a raw phone number
        if (s.count { it.isLetter() } < 2) return ""
        if (s.length > 60) return ""
        return s
    }
}

class CallerIdNotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName.orEmpty().lowercase()
        val isSupportedCallerIdApp = pkg.startsWith("com.truecaller") ||
            pkg == "com.google.android.dialer" ||
            pkg == "com.samsung.android.incallui" ||
            pkg == "com.android.incallui"

        if (!isSupportedCallerIdApp) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()

        val activePhone = CallerIdTracker.getRecentActivePhone()
        val parsed = CallerIdParser.parseCallerIdFromTexts(
            title = title,
            text = text,
            bigText = bigText,
            subText = subText,
            activePhoneFallback = activePhone
        ) ?: return

        val app = applicationContext as? CallCrmApplication ?: return
        scope.launch {
            app.repository.preferences.saveSuggestedCallerName(
                phoneKey = parsed.phoneKey,
                suggestedName = parsed.suggestedName
            )
            CallerIdSuggestionBus.notifyUpdated()
        }
    }

    companion object {
        fun isTruecallerInstalled(context: Context): Boolean {
            return listOf("com.truecaller", "com.truecaller.debug").any { pkg ->
                runCatching {
                    context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                    true
                }.recoverCatching {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(pkg, 0)
                    true
                }.getOrDefault(false)
            }
        }

        fun isNotificationAccessEnabled(context: Context): Boolean {
            val flat = ComponentName(context, CallerIdNotificationListener::class.java).flattenToString()
            val enabled = runCatching {
                Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            }.getOrDefault("")
            return enabled.split(":").any { item ->
                item.equals(flat, ignoreCase = true) ||
                    (item.contains(context.packageName) && item.contains("CallerIdNotificationListener"))
            }
        }

        fun openNotificationAccessSettings(context: Context) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            runCatching { context.startActivity(intent) }
        }
    }
}
