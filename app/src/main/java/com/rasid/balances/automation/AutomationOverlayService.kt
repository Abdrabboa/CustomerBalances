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
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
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

/**
 * Foreground service hosting a draggable HyperOS-inspired floating overlay panel
 * supporting both Full Auto (Accessibility) and Floating Assist ("التالي ✓") modes.
 */
class AutomationOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private lateinit var titleView: TextView
    private lateinit var counterView: TextView
    private lateinit var customerView: TextView
    private lateinit var statusView: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var primaryActionBtn: TextView
    private lateinit var skipBtn: TextView
    private lateinit var stopBtn: TextView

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

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F51A2027"))
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), Color.parseColor("#38FFFFFF"))
            }
            elevation = dp(12).toFloat()
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val boldFont: Typeface? = runCatching { ResourcesCompat.getFont(this, R.font.thmanyahsans_bold) }.getOrNull()
        val regularFont: Typeface? = runCatching { ResourcesCompat.getFont(this, R.font.thmanyahsans_regular) }.getOrNull()

        titleView = TextView(this).apply {
            text = "إرسال واتساب"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = boldFont ?: typeface
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        counterView = TextView(this).apply {
            text = "0 / 0"
            setTextColor(Color.parseColor("#2FD096"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = boldFont ?: typeface
            setTypeface(typeface, Typeface.BOLD)
        }

        headerRow.addView(titleView)
        headerRow.addView(counterView)
        root.addView(headerRow)

        customerView = TextView(this).apply {
            text = "..."
            setTextColor(Color.parseColor("#F2F4F8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = boldFont ?: typeface
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            setPadding(0, dp(4), 0, dp(2))
        }
        root.addView(customerView)

        statusView = TextView(this).apply {
            text = "جاري التحضير..."
            setTextColor(Color.parseColor("#A9B2C2"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = regularFont ?: typeface
            maxLines = 2
            setPadding(0, 0, 0, dp(8))
        }
        root.addView(statusView)

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(6),
            ).apply { bottomMargin = dp(10) }
        }
        root.addView(progressBar)

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        fun makeActionChip(label: String, bgHex: String, textHex: String, weight: Float): TextView {
            return TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor(textHex))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = boldFont ?: typeface
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(8), dp(7), dp(8), dp(7))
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

        primaryActionBtn = makeActionChip("إيقاف مؤقت", "#273342", "#FFFFFF", 1.35f)
        skipBtn = makeActionChip("تخطي", "#273342", "#FFD580", 0.85f)
        stopBtn = makeActionChip("إنهاء", "#4C2026", "#FF8A94", 0.8f)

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

        val params = WindowManager.LayoutParams(
            dp(304),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(44)
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        root.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    runCatching { wm.updateViewLayout(root, params) }
                    true
                }
                else -> false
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
        titleView.text = if (snap.mode == AutomationMode.FLOATING_ASSIST) {
            "إرسال سريع (نافذة عائمة)"
        } else {
            "الإرسال التلقائي"
        }
        counterView.text = "${snap.currentIndex} / ${snap.totalCount}"
        customerView.text = snap.currentCustomerName.ifEmpty { "حملة واتساب" }
        statusView.text = snap.statusText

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
                setButtonColor(primaryActionBtn, "#1EA954", "#FFFFFF")
            } else {
                primaryActionBtn.text = if (snap.isPaused) "استئناف" else "إيقاف مؤقت"
                setButtonColor(primaryActionBtn, "#273342", "#FFFFFF")
            }
            skipBtn.visibility = View.VISIBLE
            stopBtn.text = "إنهاء"
        } else {
            primaryActionBtn.text = "فتح التطبيق"
            setButtonColor(primaryActionBtn, "#273342", "#FFFFFF")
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
            .setContentTitle("أرصدة العملاء — الإرسال التلقائي")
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
