package com.example.callcrm.call

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.example.callcrm.MainActivity
import com.example.callcrm.util.CustomerIntelligence
import com.example.callcrm.util.CustomerProfile
import com.example.callcrm.util.IncomingCallerCategory
import kotlin.math.abs

/**
 * Displays a clearly branded Ran Lanka CRM floating caller-info card on RINGING
 * and a compact live call timer bar on OFFHOOK, only when the user explicitly
 * grants SYSTEM_ALERT_WINDOW permission.
 */
object IncomingCallOverlayManager {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentView: View? = null
    private var currentMode: String = ""
    private var currentPhoneDisplayed: String = ""
    private var windowManager: WindowManager? = null
    private var timerRunnable: Runnable? = null
    private var callStartMillis: Long = 0L

    fun canDrawOverlays(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    fun openOverlayPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun showRingingCard(
        context: Context,
        phone: String,
        displayName: String,
        profile: CustomerProfile?
    ) {
        if (!canDrawOverlays(context)) return
        mainHandler.post {
            // Avoid overwriting an already-identified ringing card with an empty-number callback
            if (currentMode == "ringing" && currentPhoneDisplayed.isNotBlank() && phone.isBlank()) {
                return@post
            }
            dismissInternal()
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
            windowManager = wm

            val dp = { value: Float ->
                TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP,
                    value,
                    context.resources.displayMetrics
                ).toInt()
            }

            val summary = CustomerIntelligence.buildIncomingCallerSummary(profile)
            val isNewCaller = summary.category == IncomingCallerCategory.NEW_CALLER

            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#FBF6F0"))
                    cornerRadius = dp(20f).toFloat()
                    setStroke(dp(1.8f), Color.parseColor("#C29A2D"))
                }
                elevation = dp(10f).toFloat()
            }

            // Maroon header bar
            val header = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16f), dp(4f), dp(4f), dp(4f))
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(Color.parseColor("#6E0840"), Color.parseColor("#8B0A50"))
                ).apply {
                    cornerRadii = floatArrayOf(
                        dp(20f).toFloat(), dp(20f).toFloat(),
                        dp(20f).toFloat(), dp(20f).toFloat(),
                        0f, 0f, 0f, 0f
                    )
                }
            }
            val brandTv = TextView(context).apply {
                text = "RAN LANKA CRM • INCOMING"
                setTextColor(Color.parseColor("#E8C25A"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val closeBtn = TextView(context).apply {
                text = "✕"
                contentDescription = "Dismiss caller popup"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                minWidth = dp(48f)
                minHeight = dp(48f)
                setOnClickListener { dismiss() }
            }
            header.addView(brandTv)
            header.addView(closeBtn)
            root.addView(header)

            // Body
            val body = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16f), dp(12f), dp(16f), dp(14f))
            }

            val topRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val resolvedName = displayName.ifBlank { profile?.primaryName.orEmpty() }
            val initials = if (isNewCaller && resolvedName.isBlank()) {
                "★"
            } else {
                resolvedName
                    .split(' ')
                    .filter { it.isNotBlank() }
                    .take(2)
                    .joinToString("") { it.first().uppercaseChar().toString() }
                    .ifBlank { "?" }
            }

            val avatarBg = when (summary.category) {
                IncomingCallerCategory.REGULAR_BUYER,
                IncomingCallerCategory.BUSINESS_CUSTOMER -> "#1B6B3A"
                IncomingCallerCategory.PREVIOUS_CALLER -> "#8B0A50"
                IncomingCallerCategory.NEW_CALLER -> "#B8860B"
            }
            val avatar = TextView(context).apply {
                text = initials
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor(avatarBg))
                    setStroke(dp(2f), Color.parseColor("#E8C25A"))
                }
                layoutParams = LinearLayout.LayoutParams(dp(46f), dp(46f)).apply {
                    marginEnd = dp(12f)
                }
            }

            val nameCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            nameCol.addView(TextView(context).apply {
                text = resolvedName.ifBlank { if (isNewCaller) "New Caller" else "Unknown number" }
                setTextColor(Color.parseColor("#1E1216"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            nameCol.addView(TextView(context).apply {
                text = phone.ifBlank { "Hidden number" }
                setTextColor(Color.parseColor("#6D5A65"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            })
            topRow.addView(avatar)
            topRow.addView(nameCol)

            // Prominent Caller Status Pill
            val (pillBg, pillText) = when (summary.category) {
                IncomingCallerCategory.REGULAR_BUYER -> "#DCF5E6" to "#145A32"
                IncomingCallerCategory.BUSINESS_CUSTOMER -> "#DCF5E6" to "#1B6B3A"
                IncomingCallerCategory.PREVIOUS_CALLER -> "#F6E2EB" to "#8B0A50"
                IncomingCallerCategory.NEW_CALLER -> "#FFF4D1" to "#9A6B00"
            }
            val badgePill = TextView(context).apply {
                text = summary.badgeLabel
                setTextColor(Color.parseColor(pillText))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setPadding(dp(10f), dp(5f), dp(10f), dp(5f))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(pillBg))
                    cornerRadius = dp(999f).toFloat()
                    setStroke(dp(1f), Color.parseColor(pillText).let { Color.argb(90, Color.red(it), Color.green(it), Color.blue(it)) })
                }
            }
            body.addView(topRow)

            val badgeRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(10f), 0, 0)
            }
            badgeRow.addView(badgePill)
            if (summary.alerts.isNotEmpty()) {
                val alertTv = TextView(context).apply {
                    text = summary.alerts.first()
                    setTextColor(Color.parseColor("#B45309"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(dp(8f), dp(4f), dp(8f), dp(4f))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#FEF3C7"))
                        cornerRadius = dp(999f).toFloat()
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginStart = dp(8f) }
                }
                badgeRow.addView(alertTv)
            }
            body.addView(badgeRow)

            // Relationship summary line (deals / call count / lead source)
            body.addView(TextView(context).apply {
                text = summary.relationshipLine
                setTextColor(Color.parseColor(if (isNewCaller) "#9A6B00" else "#3A2630"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setPadding(0, dp(8f), 0, 0)
            })

            // Additional alerts if more than one
            if (summary.alerts.size > 1) {
                body.addView(TextView(context).apply {
                    text = summary.alerts.drop(1).joinToString(" • ")
                    setTextColor(Color.parseColor("#8B0A50"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    setPadding(0, dp(4f), 0, 0)
                })
            }

            // Dedicated "Last Call / Note" context box for returning callers
            if (!isNewCaller && (summary.lastReasonLine.isNotBlank() || summary.lastNoteSnippet.isNotBlank() || summary.appointmentLine.isNotBlank())) {
                val noteCard = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12f), dp(9f), dp(12f), dp(9f))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#FFFFFF"))
                        cornerRadius = dp(12f).toFloat()
                        setStroke(dp(1f), Color.parseColor("#E3D4C2"))
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(8f) }
                }
                if (summary.lastReasonLine.isNotBlank()) {
                    noteCard.addView(TextView(context).apply {
                        text = "Last: ${summary.lastReasonLine}"
                        setTextColor(Color.parseColor("#6E0840"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                }
                if (summary.lastNoteSnippet.isNotBlank()) {
                    noteCard.addView(TextView(context).apply {
                        text = "\"${summary.lastNoteSnippet}\""
                        setTextColor(Color.parseColor("#2B1B23"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        setTypeface(Typeface.DEFAULT, Typeface.ITALIC)
                        maxLines = 3
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(0, if (summary.lastReasonLine.isNotBlank()) dp(3f) else 0, 0, 0)
                    })
                }
                if (summary.appointmentLine.isNotBlank()) {
                    noteCard.addView(TextView(context).apply {
                        text = summary.appointmentLine
                        setTextColor(Color.parseColor("#1B6B3A"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        setPadding(0, dp(4f), 0, 0)
                    })
                }
                body.addView(noteCard)
            }

            root.addView(body)
            attachSwipeToDismiss(root)

            val params = buildLayoutParams(dp(16f), dp(80f), WindowManager.LayoutParams.MATCH_PARENT)
            runCatching {
                wm.addView(root, params)
                currentView = root
                currentMode = "ringing"
                currentPhoneDisplayed = phone.trim()
            }
        }
    }

    fun showLiveCallBar(
        context: Context,
        phone: String,
        displayName: String,
        profile: CustomerProfile? = null
    ) {
        if (!canDrawOverlays(context)) return
        mainHandler.post {
            dismissInternal()
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
            windowManager = wm
            callStartMillis = System.currentTimeMillis()

            val dp = { value: Float ->
                TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP,
                    value,
                    context.resources.displayMetrics
                ).toInt()
            }

            val bar = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16f), dp(8f), dp(10f), dp(8f))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#6E0840"))
                    cornerRadius = dp(24f).toFloat()
                    setStroke(dp(1.2f), Color.parseColor("#E8C25A"))
                }
                elevation = dp(8f).toFloat()
            }

            val textCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8f)
                }
            }

            val label = displayName.ifBlank { phone.ifBlank { "Live call" } }
            val timerTv = TextView(context).apply {
                text = "Live call · $label · 00:00"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            textCol.addView(timerTv)

            val summary = CustomerIntelligence.buildIncomingCallerSummary(profile, maxNoteLength = 52)
            val subtitleText = when {
                summary.category == IncomingCallerCategory.NEW_CALLER -> "★ New Caller • Ask how they found us"
                summary.lastNoteSnippet.isNotBlank() -> "${summary.badgeLabel}: ${summary.lastNoteSnippet}"
                summary.lastReasonLine.isNotBlank() -> "${summary.badgeLabel}: ${summary.lastReasonLine}"
                else -> summary.relationshipLine
            }
            if (subtitleText.isNotBlank()) {
                textCol.addView(TextView(context).apply {
                    text = subtitleText
                    setTextColor(Color.parseColor("#F5DF98"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
            }

            val noteBtn = TextView(context).apply {
                text = "Open"
                contentDescription = "Open Ran Lanka CRM"
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#1E1216"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                minWidth = dp(56f)
                minHeight = dp(40f)
                setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#E8C25A"))
                    cornerRadius = dp(999f).toFloat()
                }
                setOnClickListener {
                    val intent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    runCatching { context.startActivity(intent) }
                }
            }

            bar.addView(textCol)
            bar.addView(noteBtn)
            attachSwipeToDismiss(bar)

            val params = buildLayoutParams(dp(16f), dp(44f), WindowManager.LayoutParams.MATCH_PARENT)
            runCatching {
                wm.addView(bar, params)
                currentView = bar
                currentMode = "live"
                currentPhoneDisplayed = phone.trim()
            }

            val tick = object : Runnable {
                override fun run() {
                    val elapsedSec = ((System.currentTimeMillis() - callStartMillis) / 1000L).coerceAtLeast(0L)
                    val mm = (elapsedSec / 60L).toString().padStart(2, '0')
                    val ss = (elapsedSec % 60L).toString().padStart(2, '0')
                    timerTv.text = "Live call · $label · $mm:$ss"
                    mainHandler.postDelayed(this, 1000L)
                }
            }
            timerRunnable = tick
            mainHandler.postDelayed(tick, 1000L)
        }
    }

    fun dismiss() {
        mainHandler.post { dismissInternal() }
    }

    private fun dismissInternal() {
        timerRunnable?.let { mainHandler.removeCallbacks(it) }
        timerRunnable = null
        val view = currentView
        if (view != null) {
            runCatching { windowManager?.removeView(view) }
            currentView = null
        }
        currentMode = ""
        currentPhoneDisplayed = ""
    }

    private fun buildLayoutParams(sideMarginPx: Int, yOffsetPx: Int, width: Int): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        return WindowManager.LayoutParams(
            width - sideMarginPx * 2,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = yOffsetPx
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachSwipeToDismiss(view: View) {
        var downX = 0f
        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    v.translationX = dx
                    v.alpha = (1f - abs(dx) / 500f).coerceIn(0.3f, 1f)
                    false
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val dx = event.rawX - downX
                    if (abs(dx) > 220f) {
                        dismiss()
                        true
                    } else {
                        v.animate().translationX(0f).alpha(1f).setDuration(150L).start()
                        false
                    }
                }
                else -> false
            }
        }
    }
}
