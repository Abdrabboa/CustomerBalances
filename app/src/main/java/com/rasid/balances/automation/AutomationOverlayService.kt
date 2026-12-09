package com.rasid.balances.automation

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.res.ResourcesCompat
import com.rasid.balances.MainActivity
import com.rasid.balances.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Foreground service hosting a sleek Obsidian floating overlay HUD
 * supporting Full Auto (Accessibility) and Floating Assist modes with collapse/drag controls.
 */
class AutomationOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private lateinit var statusDotView: View
    private lateinit var titleView: TextView
    private lateinit var counterView: TextView
    private lateinit var collapseBtn: TextView
    private lateinit var detailsContainer: LinearLayout
    private lateinit var customerView: TextView
    private lateinit var phoneView: TextView
    private lateinit var statusView: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var primaryActionBtn: TextView
    private lateinit var skipBtn: TextView
    private lateinit var stopBtn: TextView
    private var isCollapsed: Boolean = false

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        val notification = buildNotification("جاري تجهيز المراسلة...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (Settings.canDrawOverlays(this)) {
            attachOverlay()
        }

        serviceScope.launch {
            WhatsAppAutomationManager.snapshot.collectLatest { snap ->
                updateUi(snap)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (overlayView == null && Settings.canDrawOverlays(this)) {
            attachOverlay()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        detachOverlay()
        super.onDestroy()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachOverlay() {
        val wm = getSystemService(WINDOW_SERVICE) as? WindowManager ?: return
        windowManager = wm

        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val boldFont: Typeface? = runCatching { ResourcesCompat.getFont(this, R.font.thmanyahsans_bold) }.getOrNull()
        val regularFont: Typeface? = runCatching { ResourcesCompat.getFont(this, R.font.thmanyahsans_regular) }.getOrNull()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(14), dp(8), dp(14), dp(12))
            // Fully opaque Obsidian surface prevents WhatsApp background text from bleeding through
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF121620"))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.parseColor("#2A3447"))
            }
            elevation = dp(14).toFloat()
        }

        // Top drag handle bar
        val handleContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(6))
        }
        val dragPill = View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#475569"))
                cornerRadius = dp(4).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(4))
        }
        handleContainer.addView(dragPill)
        root.addView(handleContainer)

        // Header Row: [Live Dot + Title] ... [Counter Pill] [Collapse Toggle]
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        statusDotView = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#2FD096"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                marginEnd = dp(7)
            }
        }

        titleView = TextView(this).apply {
            text = "الإرسال التلقائي"
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = boldFont ?: typeface
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        counterView = TextView(this).apply {
            text = "0 / 0"
            setTextColor(Color.parseColor("#2FD096"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = boldFont ?: typeface
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(9), dp(3), dp(9), dp(3))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1D2636"))
                cornerRadius = dp(20).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginEnd = dp(6)
            }
        }

        collapseBtn = TextView(this).apply {
            text = "▴"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(8), dp(2), dp(8), dp(2))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1D2636"))
                cornerRadius = dp(20).toFloat()
            }
            setOnClickListener {
                isCollapsed = !isCollapsed
                detailsContainer.visibility = if (isCollapsed) View.GONE else View.VISIBLE
                text = if (isCollapsed) "▾" else "▴"
            }
        }

        headerRow.addView(statusDotView)
        headerRow.addView(titleView)
        headerRow.addView(counterView)
        headerRow.addView(collapseBtn)
        root.addView(headerRow)

        customerView = TextView(this).apply {
            text = "..."
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = boldFont ?: typeface
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(6), 0, dp(2))
        }
        root.addView(customerView)

        // Collapsible details section (phone + status + progress bar)
        detailsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        phoneView = TextView(this).apply {
            text = ""
            setTextColor(Color.parseColor("#8B95A7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = regularFont ?: typeface
            textDirection = View.TEXT_DIRECTION_LTR
            gravity = Gravity.START
            maxLines = 1
            visibility = View.GONE
            setPadding(0, 0, 0, dp(2))
        }
        detailsContainer.addView(phoneView)

        statusView = TextView(this).apply {
            text = "جاري التحضير..."
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = regularFont ?: typeface
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, 0, 0, dp(8))
        }
        detailsContainer.addView(statusView)

        val trackBg = GradientDrawable().apply {
            setColor(Color.parseColor("#232B3A"))
            cornerRadius = dp(4).toFloat()
        }
        val fillDrawable = GradientDrawable().apply {
            setColor(Color.parseColor("#2878EA"))
            cornerRadius = dp(4).toFloat()
        }
        val customProgress = LayerDrawable(
            arrayOf(
                trackBg,
                ClipDrawable(fillDrawable, Gravity.START, ClipDrawable.HORIZONTAL),
            ),
        ).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
        }

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressDrawable = customProgress
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(5),
            ).apply { bottomMargin = dp(10) }
        }
        detailsContainer.addView(progressBar)
        root.addView(detailsContainer)

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(0, dp(2), 0, 0)
        }

        fun makeActionChip(label: String, bgHex: String, textHex: String, weight: Float): TextView {
            return TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor(textHex))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = boldFont ?: typeface
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(bgHex))
                    cornerRadius = dp(12).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    weight,
                ).apply {
                    marginStart = dp(3)
                    marginEnd = dp(3)
                }
            }
        }

        primaryActionBtn = makeActionChip("إيقاف مؤقت", "#232C3B", "#FFFFFF", 1.35f)
        skipBtn = makeActionChip("تخطي", "#232C3B", "#E9B34D", 0.85f)
        stopBtn = makeActionChip("إنهاء", "#3D1F25", "#FF8A94", 0.8f)

        primaryActionBtn.setOnClickListener {
            val snap = WhatsAppAutomationManager.snapshot.value
            if (!snap.isRunning) {
                openMainApp()
            } else if (snap.mode == AutomationMode.FLOATING_ASSIST) {
                WhatsAppAutomationManager.confirmManualStepAndAdvance()
            } else {
                WhatsAppAutomationManager.togglePause()
            }
        }
        skipBtn.setOnClickListener {
            WhatsAppAutomationManager.skipCurrent()
        }
        stopBtn.setOnClickListener {
            val snap = WhatsAppAutomationManager.snapshot.value
            if (snap.isRunning) {
                WhatsAppAutomationManager.stopCampaign(this)
            } else {
                WhatsAppAutomationManager.dismissCompletedBanner(this)
            }
        }

        actionsRow.addView(primaryActionBtn)
        actionsRow.addView(skipBtn)
        actionsRow.addView(stopBtn)
        root.addView(actionsRow)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val screenWidth = resources.displayMetrics.widthPixels
        val panelWidth = minOf(dp(320), screenWidth - dp(24))
        val params = WindowManager.LayoutParams(
            panelWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(46)
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var dragging = false
        val touchSlop = dp(6)
        root.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    dragging = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        dragging = true
                    }
                    if (dragging) {
                        params.x = initialX + dx.toInt()
                        params.y = initialY + dy.toInt()
                        runCatching { wm.updateViewLayout(root, params) }
                        true
                    } else {
                        false
                    }
                }
                else -> dragging
            }
        }

        layoutParams = params
        overlayView = root
        runCatching { wm.addView(root, params) }
    }

    private fun updateUi(snap: AutomationSnapshot) {
        val manager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
        val notifText = if (snap.isRunning) {
            "${snap.currentIndex}/${snap.totalCount} - ${snap.currentCustomerName}"
        } else {
            snap.statusText.ifEmpty { "اكتمل الإرسال" }
        }
        manager?.notify(NOTIFICATION_ID, buildNotification(notifText))

        if (overlayView == null) return
        titleView.text = when {
            snap.isPaused && snap.lastError?.contains("الإنترنت") == true -> "توقف — لا يوجد إنترنت"
            snap.isPaused -> "متوقف مؤقتاً"
            snap.mode == AutomationMode.FLOATING_ASSIST -> "إرسال سريع"
            else -> "الإرسال التلقائي"
        }
        counterView.text = "${snap.currentIndex} / ${snap.totalCount}"
        customerView.text = snap.currentCustomerName.ifEmpty { "حملة واتساب" }

        if (snap.currentPhone.isNotEmpty() && snap.isRunning) {
            phoneView.text = snap.currentPhone
            phoneView.visibility = View.VISIBLE
        } else {
            phoneView.visibility = View.GONE
        }

        statusView.text = snap.statusText

        val isOfflineOrWarn = snap.isPaused || (snap.lastError?.contains("صالح") == true)
        val dotColor = when {
            isOfflineOrWarn -> "#E9B34D"
            !snap.isRunning && snap.failedCount > 0 && snap.sentCount == 0 -> "#D9485A"
            !snap.isRunning -> "#2FD096"
            else -> "#2FD096"
        }
        statusDotView.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(dotColor))
        }
        statusView.setTextColor(
            Color.parseColor(
                when {
                    isOfflineOrWarn -> "#FFD580"
                    snap.failedCount > 0 && !snap.isRunning -> "#FF8A94"
                    else -> "#CBD5E1"
                },
            ),
        )
        counterView.setTextColor(Color.parseColor(dotColor))

        val pct = if (snap.totalCount > 0) {
            ((snap.currentIndex * 100f) / snap.totalCount).toInt().coerceIn(0, 100)
        } else 0
        progressBar.progress = pct

        val density = resources.displayMetrics.density
        fun setButtonColor(btn: TextView, bgHex: String, textHex: String) {
            btn.setTextColor(Color.parseColor(textHex))
            btn.background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = 12 * density
            }
        }

        if (snap.isRunning) {
            if (snap.mode == AutomationMode.FLOATING_ASSIST) {
                primaryActionBtn.text = if (snap.currentIndex >= snap.totalCount) "تم ✓" else "التالي ←"
                setButtonColor(primaryActionBtn, "#15966A", "#FFFFFF")
            } else if (snap.isPaused) {
                primaryActionBtn.text = "استئناف"
                setButtonColor(primaryActionBtn, "#15966A", "#FFFFFF")
            } else {
                primaryActionBtn.text = "إيقاف مؤقت"
                setButtonColor(primaryActionBtn, "#232C3B", "#FFFFFF")
            }
            skipBtn.visibility = View.VISIBLE
            stopBtn.text = "إنهاء"
        } else {
            primaryActionBtn.text = "فتح التطبيق"
            setButtonColor(primaryActionBtn, "#2878EA", "#FFFFFF")
            skipBtn.visibility = View.GONE
            stopBtn.text = "إغلاق"
        }
    }

    private fun openMainApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
        WhatsAppAutomationManager.dismissCompletedBanner(this)
    }

    private fun detachOverlay() {
        val view = overlayView ?: return
        runCatching { windowManager?.removeView(view) }
        overlayView = null
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "أتمتة مراسلة واتساب",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "إظهار شريط التحكم العائم أثناء الإرسال عبر واتساب"
            }
            val nm = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle("حوّل — الإرسال التلقائي")
            .setContentText(contentText)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
    }

    private companion object {
        const val CHANNEL_ID = "whatsapp_automation_channel"
        const val NOTIFICATION_ID = 4102
    }
}
