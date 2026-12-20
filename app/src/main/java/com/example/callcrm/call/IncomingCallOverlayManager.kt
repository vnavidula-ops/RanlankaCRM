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
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.example.MainActivity
import com.example.callcrm.util.CustomerProfile
import com.example.callcrm.util.FormatUtils
import kotlin.math.abs

/**
 * Displays a clearly branded Ran Lanka CRM floating caller-info card on RINGING
 * and a compact live call timer bar on OFFHOOK, only when the user explicitly
 * grants SYSTEM_ALERT_WINDOW permission.
 */
object IncomingCallOverlayManager {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentView: View? = null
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

            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#FBF6F0"))
                    cornerRadius = dp(20f).toFloat()
                    setStroke(dp(1.5f), Color.parseColor("#C29A2D"))
                }
                elevation = dp(10f).toFloat()
            }

            // Maroon header bar
            val header = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16f), dp(10f), dp(12f), dp(10f))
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
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setPadding(dp(10f), dp(2f), dp(6f), dp(2f))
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
            val initials = resolvedName
                .split(' ')
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }
                .ifBlank { "?" }

            val avatar = TextView(context).apply {
                text = initials
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#8B0A50"))
                    setStroke(dp(2f), Color.parseColor("#C29A2D"))
                }
                layoutParams = LinearLayout.LayoutParams(dp(44f), dp(44f)).apply {
                    marginEnd = dp(12f)
                }
            }

            val nameCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            nameCol.addView(TextView(context).apply {
                text = resolvedName.ifBlank { "Unknown number" }
                setTextColor(Color.parseColor("#1E1216"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            })
            nameCol.addView(TextView(context).apply {
                text = phone.ifBlank { "Hidden number" }
                setTextColor(Color.parseColor("#6D5A65"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            })
            topRow.addView(avatar)
            topRow.addView(nameCol)
            body.addView(topRow)

            // Badges & history
            if (profile != null) {
                val badges = buildList {
                    if (profile.isRegularCustomer) add("Regular buyer")
                    else if (profile.isPreviousBuyer) add("Previous buyer")
                    else if (profile.isRegularCaller) add("Regular caller")
                    if (profile.hasPendingFollowUp) add("Pending follow-up")
                    if (profile.companiesContactedYesterday.isNotEmpty()) {
                        add("Also contacted: ${profile.companiesContactedYesterday.joinToString(", ")} yesterday")
                    }
                    if (profile.companiesContactedToday.size >= 2) {
                        add("Multi-company today: ${profile.companiesContactedToday.joinToString(", ")}")
                    }
                }
                if (badges.isNotEmpty()) {
                    body.addView(TextView(context).apply {
                        text = badges.joinToString(" • ")
                        setTextColor(Color.parseColor("#8B0A50"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        setPadding(0, dp(8f), 0, 0)
                    })
                }
                val last = profile.lastInteraction
                if (last != null) {
                    val valueStr = if (profile.totalDealValue > 0) " • ${FormatUtils.formatLkr(profile.totalDealValue)}" else ""
                    val src = profile.firstSource.takeIf { it.isNotBlank() && it != "Unknown" }?.let { " • Source: $it" }.orEmpty()
                    body.addView(TextView(context).apply {
                        text = "Last: ${last.callType.ifBlank { last.status }} (${last.callDate})$valueStr$src"
                        setTextColor(Color.parseColor("#6D5A65"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                        setPadding(0, dp(4f), 0, 0)
                    })
                }
            } else {
                body.addView(TextView(context).apply {
                    text = "New caller • Ask how they found us"
                    setTextColor(Color.parseColor("#C29A2D"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    setPadding(0, dp(8f), 0, 0)
                })
            }

            root.addView(body)
            attachSwipeToDismiss(root)

            val params = buildLayoutParams(dp(16f), dp(90f), WindowManager.LayoutParams.MATCH_PARENT)
            runCatching {
                wm.addView(root, params)
                currentView = root
            }
        }
    }

    fun showLiveCallBar(context: Context, phone: String, displayName: String) {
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
                setPadding(dp(14f), dp(8f), dp(10f), dp(8f))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#6E0840"))
                    cornerRadius = dp(999f).toFloat()
                    setStroke(dp(1.2f), Color.parseColor("#E8C25A"))
                }
                elevation = dp(8f).toFloat()
            }

            val timerTv = TextView(context).apply {
                val label = displayName.ifBlank { phone.ifBlank { "Live call" } }
                text = "Live call · $label · 00:00"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val noteBtn = TextView(context).apply {
                text = "Note"
                setTextColor(Color.parseColor("#1E1216"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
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

            bar.addView(timerTv)
            bar.addView(noteBtn)
            attachSwipeToDismiss(bar)

            val params = buildLayoutParams(dp(20f), dp(44f), WindowManager.LayoutParams.MATCH_PARENT)
            runCatching {
                wm.addView(bar, params)
                currentView = bar
            }

            val label = displayName.ifBlank { phone.ifBlank { "Live call" } }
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
