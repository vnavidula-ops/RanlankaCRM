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
import com.example.callcrm.data.DeviceCallLogReader
import com.example.callcrm.model.VoipCallLogEntry
import com.example.callcrm.util.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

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

    @Volatile
    private var lastPendingTruecallerName: String = ""

    @Volatile
    private var lastPendingTruecallerAtMillis: Long = 0L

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

    fun recordPendingTruecallerName(name: String) {
        if (name.isBlank()) return
        lastPendingTruecallerName = name.trim()
        lastPendingTruecallerAtMillis = System.currentTimeMillis()
    }

    fun consumePendingTruecallerName(maxAgeMillis: Long = 240_000L): String {
        val now = System.currentTimeMillis()
        val cached = lastPendingTruecallerName
        return if (cached.isNotBlank() && (now - lastPendingTruecallerAtMillis) <= maxAgeMillis) {
            lastPendingTruecallerName = ""
            cached
        } else {
            ""
        }
    }
}

data class ParsedCallerId(
    val phoneKey: String,
    val suggestedName: String
)

data class ParsedVoipCallNotification(
    val appSource: String, // "WhatsApp" or "3CX"
    val callerName: String,
    val phone: String,
    val direction: String,
    val isOngoingOrEnded: Boolean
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
        "blocked call",
        "whatsapp",
        "whatsapp business",
        "whatsapp voice call",
        "whatsapp video call",
        "3cx",
        "3cx call"
    )

    private val prefixRegexes = listOf(
        Regex("""(?i)^missed call(s)? from\s+"""),
        Regex("""(?i)^missed voice call(s)? from\s+"""),
        Regex("""(?i)^missed video call(s)? from\s+"""),
        Regex("""(?i)^incoming voice call from\s+"""),
        Regex("""(?i)^incoming video call from\s+"""),
        Regex("""(?i)^incoming call from\s+"""),
        Regex("""(?i)^ongoing voice call with\s+"""),
        Regex("""(?i)^ongoing call with\s+"""),
        Regex("""(?i)^outgoing call to\s+"""),
        Regex("""(?i)^call from\s+"""),
        Regex("""(?i)^identified by truecaller[:\s\-]*"""),
        Regex("""(?i)^truecaller[:\s\-]+""")
    )

    fun extractPhoneNumber(allStrings: List<String>): String {
        for (raw in allStrings) {
            val match = phoneRegex.find(raw)
            if (match != null) {
                val digits = match.value.filter { it.isDigit() }
                if (digits.length in 7..15) {
                    return match.value.trim()
                }
            }
        }
        return ""
    }

    fun parseSuggestedNameOnly(
        title: String,
        text: String,
        bigText: String = "",
        subText: String = "",
        infoText: String = ""
    ): String {
        val candidateStrings = listOf(title, text, bigText, subText, infoText)
        for (candidate in candidateStrings) {
            val cleaned = cleanSuggestedName(candidate)
            if (cleaned.isNotEmpty()) {
                return FormatUtils.capitalizeWordsStart(cleaned)
            }
        }
        return ""
    }

    fun parseCallerIdFromTexts(
        title: String,
        text: String,
        bigText: String = "",
        subText: String = "",
        infoText: String = "",
        activePhoneFallback: String = ""
    ): ParsedCallerId? {
        val allStrings = listOf(title, text, bigText, subText, infoText).filter { it.isNotBlank() }
        if (allStrings.isEmpty()) return null

        val extractedPhone = extractPhoneNumber(allStrings).ifBlank { activePhoneFallback }
        val foundPhoneKey = FormatUtils.normalizePhoneKey(extractedPhone)
        if (foundPhoneKey.length < 7) return null

        val suggested = parseSuggestedNameOnly(title, text, bigText, subText, infoText)
        if (suggested.isBlank()) return null

        return ParsedCallerId(
            phoneKey = foundPhoneKey,
            suggestedName = suggested
        )
    }

    fun detectVoipAppSource(packageName: String): String? {
        val pkg = packageName.trim().lowercase()
        return when {
            pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b" -> "WhatsApp"
            pkg.contains("tcx") || pkg.contains("3cx") -> "3CX"
            else -> null
        }
    }

    fun parseVoipCallNotification(
        packageName: String,
        category: String?,
        isOngoing: Boolean,
        title: String,
        text: String,
        bigText: String = "",
        subText: String = ""
    ): ParsedVoipCallNotification? {
        val appSource = detectVoipAppSource(packageName) ?: return null
        val combined = listOf(title, text, bigText, subText).joinToString(" ").lowercase()
        val isCallCategory = category == Notification.CATEGORY_CALL
        val looksLikeCall = isCallCategory ||
            combined.contains("voice call") ||
            combined.contains("video call") ||
            combined.contains("audio call") ||
            combined.contains("incoming call") ||
            combined.contains("outgoing call") ||
            combined.contains("ongoing call") ||
            combined.contains("missed call") ||
            combined.contains("missed voice") ||
            combined.contains("missed video") ||
            combined.contains("calling") ||
            combined.contains("ringing") ||
            (appSource == "3CX" && (isOngoing || combined.contains("call") || extractPhoneNumber(listOf(title, text, bigText)).isNotBlank()))

        if (!looksLikeCall) return null

        val direction = when {
            combined.contains("missed") -> "Missed"
            combined.contains("outgoing") || combined.contains("dialing") || combined.contains("calling...") -> "Outgoing"
            else -> "Incoming"
        }

        val allStrings = listOf(title, text, bigText, subText).filter { it.isNotBlank() }
        val extractedPhone = extractPhoneNumber(allStrings)
        val rawName = parseSuggestedNameOnly(title, text, bigText, subText)

        // Ignore generic service idle notifications like "3CX Registered / Connected"
        val isIdle3cxService = appSource == "3CX" && !isCallCategory &&
            (combined.contains("registered") || combined.contains("connected") || combined.contains("ready") || combined.contains("account"))
        if (isIdle3cxService && extractedPhone.isBlank() && !combined.contains("call")) return null

        if (rawName.isBlank() && extractedPhone.isBlank()) return null

        return ParsedVoipCallNotification(
            appSource = appSource,
            callerName = rawName,
            phone = extractedPhone,
            direction = direction,
            isOngoingOrEnded = isOngoing || isCallCategory || direction == "Missed"
        )
    }

    internal fun cleanSuggestedName(rawInput: String): String {
        var s = rawInput.trim()
        if (s.isEmpty()) return ""

        for (rx in prefixRegexes) {
            s = s.replace(rx, "")
        }

        // Split on bullet/pipe if left half looks like a real person/business name
        if (s.contains("•") || s.contains("|")) {
            val firstSegment = s.split("•", "|").firstOrNull().orEmpty().trim()
            if (firstSegment.count { it.isLetter() } >= 2 && firstSegment.lowercase() !in ignoredExactPhrases) {
                s = firstSegment
            }
        }

        // Remove trailing "(+9477...)" or " - +9477..." or "Identified by Truecaller"
        s = s.replace(Regex("""\(\s*\+?\d[\d\s\-]{6,18}\s*\)"""), " ")
        s = s.replace(Regex("""(?i)\s*[•|\-]\s*identified by truecaller.*$"""), "")
        s = s.replace(Regex("""\s*[•|]\s*\+?\d[\d\s\-]{5,18}.*$"""), "")
        s = s.replace(Regex("""(?i)\s*[•|]\s*(mobile|home|work|incoming|outgoing|missed|spam|colombo|sri lanka|whatsapp|3cx).*$"""), "")
        s = s.replace(Regex("""\s+\+?\d[\d\s\-]{6,18}$"""), "")
        s = s.trim(' ', '-', ':', '|', '•', ',', '.')

        if (s.isEmpty()) return ""
        val lower = s.lowercase()
        if (lower in ignoredExactPhrases) return ""
        if (lower.startsWith("you have ") ||
            lower.contains("new message") ||
            lower.contains("missed calls") ||
            lower.contains("tap to return to call") ||
            lower.contains("return to call")
        ) {
            return ""
        }
        if (s.count { it.isLetter() } < 2) return ""
        if (s.length > 60) return ""
        return s
    }
}

class CallerIdNotificationListener : NotificationListenerService() {

    private data class ActiveVoipSession(
        val id: String,
        val appSource: String,
        val name: String,
        val phone: String,
        val direction: String,
        val startedAtMillis: Long,
        val isOngoingCall: Boolean
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeVoipSessions = ConcurrentHashMap<String, ActiveVoipSession>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        // Inspect any currently active notifications (e.g. ongoing Truecaller / 3CX / WhatsApp notification)
        runCatching {
            activeNotifications?.forEach { onNotificationPosted(it) }
        }
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName.orEmpty().lowercase()
        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val titleBig = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
        val infoText = extras.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString().orEmpty()
        val linesText = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.joinToString(" | ") { it?.toString().orEmpty() }
            .orEmpty()

        val effectiveTitle = titleBig.ifBlank { title }
        val effectiveBig = listOf(bigText, linesText).filter { it.isNotBlank() }.joinToString(" | ")

        // 1. Check 3CX / WhatsApp VoIP calls
        val voipParsed = CallerIdParser.parseVoipCallNotification(
            packageName = pkg,
            category = notification.category,
            isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0,
            title = effectiveTitle,
            text = text,
            bigText = effectiveBig,
            subText = subText
        )
        if (voipParsed != null) {
            handleVoipNotificationPosted(sbn, notification, voipParsed)
            return
        }

        // 2. Check Truecaller / Dialer Caller-ID notifications
        val isSupportedCallerIdApp = pkg.contains("truecaller") ||
            pkg == "com.google.android.dialer" ||
            pkg == "com.samsung.android.incallui" ||
            pkg == "com.android.incallui"

        if (!isSupportedCallerIdApp) return

        val app = applicationContext as? CallCrmApplication ?: return
        val recentPhoneFromTracker = CallerIdTracker.getRecentActivePhone()

        scope.launch {
            val fallbackPhone = recentPhoneFromTracker.ifBlank {
                DeviceCallLogReader.readMostRecentPhoneWithinWindow(applicationContext, 30_000L)
            }
            val parsed = CallerIdParser.parseCallerIdFromTexts(
                title = effectiveTitle,
                text = text,
                bigText = effectiveBig,
                subText = subText,
                infoText = infoText,
                activePhoneFallback = fallbackPhone
            )
            if (parsed != null) {
                app.repository.preferences.saveSuggestedCallerName(
                    phoneKey = parsed.phoneKey,
                    suggestedName = parsed.suggestedName
                )
                CallerIdSuggestionBus.notifyUpdated()
            } else {
                // Even if phone wasn't in Truecaller notification yet, keep suggested name ready for CallEndHandler
                val nameOnly = CallerIdParser.parseSuggestedNameOnly(
                    title = effectiveTitle,
                    text = text,
                    bigText = effectiveBig,
                    subText = subText,
                    infoText = infoText
                )
                if (nameOnly.isNotBlank()) {
                    CallerIdTracker.recordPendingTruecallerName(nameOnly)
                }
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val key = sbn.key ?: return
        val session = activeVoipSessions.remove(key) ?: return
        val app = applicationContext as? CallCrmApplication ?: return

        val now = System.currentTimeMillis()
        val elapsedSec = if (session.isOngoingCall && session.direction != "Missed") {
            ((now - session.startedAtMillis) / 1000L).coerceAtLeast(1L)
        } else {
            0L
        }

        scope.launch {
            val resolvedPhone = resolvePhoneForVoip(app, session.name, session.phone)
            val entry = VoipCallLogEntry(
                id = session.id,
                appSource = session.appSource,
                name = FormatUtils.capitalizeWordsStart(session.name),
                phone = resolvedPhone,
                direction = session.direction,
                durationSeconds = elapsedSec,
                timestampMillis = session.startedAtMillis,
                callDate = FormatUtils.formatDateFromMillis(session.startedAtMillis),
                time = FormatUtils.formatTimeFromMillis(session.startedAtMillis)
            )
            app.repository.preferences.upsertVoipCall(entry)
            CallerIdSuggestionBus.notifyUpdated()
        }
    }

    private fun handleVoipNotificationPosted(
        sbn: StatusBarNotification,
        notification: Notification,
        parsed: ParsedVoipCallNotification
    ) {
        val app = applicationContext as? CallCrmApplication ?: return
        val notifKey = sbn.key ?: "${parsed.appSource}_${sbn.id}"
        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val now = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()

        val existing = activeVoipSessions[notifKey]
        val session = if (existing == null) {
            ActiveVoipSession(
                id = "voip_${parsed.appSource.lowercase()}_$now",
                appSource = parsed.appSource,
                name = parsed.callerName,
                phone = parsed.phone,
                direction = parsed.direction,
                startedAtMillis = now,
                isOngoingCall = isOngoing
            )
        } else {
            existing.copy(
                name = parsed.callerName.ifBlank { existing.name },
                phone = parsed.phone.ifBlank { existing.phone },
                direction = if (parsed.direction == "Missed") "Missed" else existing.direction,
                isOngoingCall = existing.isOngoingCall || isOngoing
            )
        }
        activeVoipSessions[notifKey] = session

        scope.launch {
            val resolvedPhone = resolvePhoneForVoip(app, session.name, session.phone)
            val entry = VoipCallLogEntry(
                id = session.id,
                appSource = session.appSource,
                name = FormatUtils.capitalizeWordsStart(session.name),
                phone = resolvedPhone,
                direction = session.direction,
                durationSeconds = if (isOngoing) ((System.currentTimeMillis() - session.startedAtMillis) / 1000L).coerceAtLeast(0L) else 0L,
                timestampMillis = session.startedAtMillis,
                callDate = FormatUtils.formatDateFromMillis(session.startedAtMillis),
                time = FormatUtils.formatTimeFromMillis(session.startedAtMillis)
            )
            app.repository.preferences.upsertVoipCall(entry)
            CallerIdSuggestionBus.notifyUpdated()
        }
    }

    private fun resolvePhoneForVoip(app: CallCrmApplication, name: String, rawPhone: String): String {
        if (FormatUtils.normalizePhoneKey(rawPhone).length >= 7) return rawPhone.trim()
        if (name.isBlank()) return ""
        val crmMatch = app.repository.sharedState.value.records.firstOrNull {
            it.phone.isNotBlank() && it.customerName.equals(name, ignoreCase = true)
        }?.phone
        if (!crmMatch.isNullOrBlank()) return crmMatch
        return DeviceCallLogReader.lookupPhoneByName(applicationContext, name)
    }

    companion object {
        @Volatile
        private var instance: CallerIdNotificationListener? = null

        fun refreshFromActiveNotifications() {
            val listener = instance ?: return
            runCatching {
                listener.activeNotifications?.forEach { listener.onNotificationPosted(it) }
            }
        }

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
