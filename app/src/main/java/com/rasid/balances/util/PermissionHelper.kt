package com.rasid.balances.util

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import com.rasid.balances.automation.WhatsAppAccessibilityService
import com.rasid.balances.data.prefs.WhatsAppAppMode

object PermissionHelper {

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expectedComponent = ComponentName(context, WhatsAppAccessibilityService::class.java)
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val enabledList = am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        if (enabledList?.any {
                it.resolveInfo?.serviceInfo?.let { si ->
                    si.packageName == context.packageName && si.name == expectedComponent.className
                } == true
            } == true
        ) {
            return true
        }

        val enabledSetting = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false

        val full = expectedComponent.flattenToString()
        val short = expectedComponent.flattenToShortString()
        return enabledSetting.split(':').any { entry ->
            entry.equals(full, ignoreCase = true) || entry.equals(short, ignoreCase = true)
        }
    }

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    /**
     * Opens this app's system App Info page where Android 13+ users can tap
     * the top-right 3-dot menu -> "Allow restricted settings" if Accessibility was blocked.
     */
    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openOverlaySettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            val fallback = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun resolveWhatsAppPackage(context: Context, mode: WhatsAppAppMode): String? {
        val officialInstalled = isPackageInstalled(context, "com.whatsapp")
        val businessInstalled = isPackageInstalled(context, "com.whatsapp.w4b")
        return when (mode) {
            WhatsAppAppMode.OFFICIAL -> if (officialInstalled) "com.whatsapp" else if (businessInstalled) "com.whatsapp.w4b" else null
            WhatsAppAppMode.BUSINESS -> if (businessInstalled) "com.whatsapp.w4b" else if (officialInstalled) "com.whatsapp" else null
            WhatsAppAppMode.AUTO -> when {
                officialInstalled -> "com.whatsapp"
                businessInstalled -> "com.whatsapp.w4b"
                else -> null
            }
        }
    }
}
