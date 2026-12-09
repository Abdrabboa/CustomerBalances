package com.rasid.balances.automation

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.rasid.balances.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Lightweight Foreground Service with live status notification so long direct-SMS campaigns
 * keep running reliably even if the screen locks or the user switches apps.
 */
class SmsCampaignService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        val initial = buildNotification(WhatsAppAutomationManager.snapshot.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, initial)
        }

        serviceScope.launch {
            WhatsAppAutomationManager.snapshot.collectLatest { snap ->
                val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                if (snap.mode == AutomationMode.SMS_DIRECT && snap.isRunning) {
                    nm.notify(NOTIFICATION_ID, buildNotification(snap))
                } else if (snap.mode == AutomationMode.SMS_DIRECT &&
                    (snap.phase == AutomationPhase.COMPLETED || snap.phase == AutomationPhase.STOPPED)
                ) {
                    stopSelf()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PAUSE -> WhatsAppAutomationManager.togglePause()
            ACTION_STOP -> {
                WhatsAppAutomationManager.stopCampaign(this)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(snap: AutomationSnapshot): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            101,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val pauseIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, SmsCampaignService::class.java).setAction(ACTION_TOGGLE_PAUSE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            103,
            Intent(this, SmsCampaignService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val title = if (snap.totalCount > 0) {
            "حملة SMS (${snap.currentIndex}/${snap.totalCount}) • تم ${snap.smsSentCount}"
        } else {
            "حملة SMS المباشرة"
        }
        val text = if (snap.currentCustomerName.isNotEmpty()) {
            "${snap.currentCustomerName}: ${snap.statusText}"
        } else {
            snap.statusText.ifEmpty { "جاري إرسال الرسائل..." }
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(snap.totalCount.coerceAtLeast(1), snap.currentIndex.coerceAtLeast(0), false)
            .setContentIntent(openIntent)
            .addAction(
                0,
                if (snap.isPaused) "استئناف" else "إيقاف مؤقت",
                pauseIntent,
            )
            .addAction(0, "إنهاء", stopIntent)
            .build()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "إرسال SMS المباشر",
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
    }

    companion object {
        private const val CHANNEL_ID = "hawel_sms_campaign"
        private const val NOTIFICATION_ID = 4402
        private const val ACTION_TOGGLE_PAUSE = "com.rasid.balances.SMS_TOGGLE_PAUSE"
        private const val ACTION_STOP = "com.rasid.balances.SMS_STOP"
    }
}
