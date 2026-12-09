package com.rasid.balances.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * AccessibilityService that automatically clicks WhatsApp's Send button ONLY when
 * an active broadcast campaign in WhatsAppAutomationManager is waiting for dispatch.
 */
class WhatsAppAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastHandledAttemptId: Long = -1L
    private var pendingClickRunnable: Runnable? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!WhatsAppAutomationManager.isAwaitingSend()) return
        val pkg = event?.packageName?.toString() ?: return
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return

        triggerScanNow()
    }

    override fun onInterrupt() {
        pendingClickRunnable?.let { mainHandler.removeCallbacks(it) }
    }

    override fun onDestroy() {
        pendingClickRunnable?.let { mainHandler.removeCallbacks(it) }
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun triggerScanNow() {
        mainHandler.post {
            scanAndAct()
        }
    }

    private fun scanAndAct() {
        if (!WhatsAppAutomationManager.isAwaitingSend()) return
        val attemptId = WhatsAppAutomationManager.currentAttemptId()
        if (attemptId <= 0L || attemptId == lastHandledAttemptId) return

        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return

        // 1. Check if WhatsApp displayed an error alert (e.g. number not on WhatsApp)
        if (detectAndDismissErrorDialog(root, attemptId)) {
            return
        }

        // 2. Locate Send button safely
        val sendNode = findSendButton(root) ?: return

        // Schedule short settle delay so WhatsApp completes rendering compose text before tap
        if (pendingClickRunnable != null) return
        val runnable = Runnable {
            pendingClickRunnable = null
            if (!WhatsAppAutomationManager.isAwaitingSend()) return@Runnable
            if (WhatsAppAutomationManager.currentAttemptId() != attemptId) return@Runnable
            if (lastHandledAttemptId == attemptId) return@Runnable

            val freshRoot = rootInActiveWindow ?: return@Runnable
            val freshSend = findSendButton(freshRoot) ?: return@Runnable

            lastHandledAttemptId = attemptId
            val clicked = performRobustClick(freshSend)
            if (clicked) {
                WhatsAppAutomationManager.onSendClickedByAccessibility(attemptId)
            } else {
                lastHandledAttemptId = -1L
            }
        }
        pendingClickRunnable = runnable
        mainHandler.postDelayed(runnable, 420L)
    }

    private fun detectAndDismissErrorDialog(root: AccessibilityNodeInfo, attemptId: Long): Boolean {
        val allNodes = collectNodes(root)
        var detectedError = WhatsAppDialogError.NONE
        for (node in allNodes) {
            val e1 = WhatsAppErrorDetector.detectDialogError(node.text?.toString().orEmpty())
            val e2 = WhatsAppErrorDetector.detectDialogError(node.contentDescription?.toString().orEmpty())
            val candidate = when {
                e1 == WhatsAppDialogError.NO_INTERNET || e2 == WhatsAppDialogError.NO_INTERNET -> WhatsAppDialogError.NO_INTERNET
                e1 == WhatsAppDialogError.INVALID_PHONE || e2 == WhatsAppDialogError.INVALID_PHONE -> WhatsAppDialogError.INVALID_PHONE
                e1 == WhatsAppDialogError.NOT_ON_WHATSAPP || e2 == WhatsAppDialogError.NOT_ON_WHATSAPP -> WhatsAppDialogError.NOT_ON_WHATSAPP
                else -> WhatsAppDialogError.NONE
            }
            if (candidate == WhatsAppDialogError.NO_INTERNET) {
                detectedError = candidate
                break
            }
            if (candidate != WhatsAppDialogError.NONE) {
                detectedError = candidate
            }
        }
        if (detectedError == WhatsAppDialogError.NONE) return false

        pendingClickRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingClickRunnable = null

        val okButton = allNodes.firstOrNull { node ->
            val id = node.viewIdResourceName.orEmpty()
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val isOkLabel = text.equals("OK", ignoreCase = true) ||
                text == "موافق" ||
                text == "تم" ||
                desc.equals("OK", ignoreCase = true) ||
                desc == "موافق"
            hasClickableTarget(node) && (
                id.endsWith(":id/ok_button") ||
                    id == "android:id/button1" ||
                    isOkLabel
                )
        }
        val dismissed = okButton?.let { performRobustClick(it) } ?: false
        if (!dismissed) {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
        lastHandledAttemptId = attemptId
        when (detectedError) {
            WhatsAppDialogError.NO_INTERNET -> {
                WhatsAppAutomationManager.onNetworkOfflineDetectedByAccessibility(attemptId)
            }
            WhatsAppDialogError.NOT_ON_WHATSAPP -> {
                WhatsAppAutomationManager.onErrorDetectedByAccessibility(
                    attemptId = attemptId,
                    reason = "الرقم غير مسجل في واتساب",
                    isNotOnWhatsApp = true,
                )
            }
            WhatsAppDialogError.INVALID_PHONE -> {
                WhatsAppAutomationManager.onErrorDetectedByAccessibility(
                    attemptId = attemptId,
                    reason = "رقم الهاتف غير صالح — تحقق من طول الرقم",
                    isNotOnWhatsApp = false,
                )
            }
            WhatsAppDialogError.NONE -> Unit
        }
        return true
    }

    private fun findSendButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        // Strategy 1: Standard WhatsApp & WhatsApp Business resource IDs
        val idCandidates = listOf(
            "com.whatsapp:id/send",
            "com.whatsapp.w4b:id/send",
        )
        for (id in idCandidates) {
            val matches = root.findAccessibilityNodeInfosByViewId(id)
            val valid = matches.firstOrNull { it.isVisibleToUser && it.isEnabled }
            if (valid != null) return valid
        }

        // Strategy 2: Any node ending with :id/send or explicit Send contentDescription with non-empty text field
        val allNodes = collectNodes(root)
        val bySuffixId = allNodes.firstOrNull { node ->
            val viewId = node.viewIdResourceName.orEmpty()
            node.isVisibleToUser && node.isEnabled && viewId.endsWith(":id/send")
        }
        if (bySuffixId != null) return bySuffixId

        val hasNonEmptyComposeInput = allNodes.any { node ->
            val cls = node.className?.toString().orEmpty()
            val id = node.viewIdResourceName.orEmpty()
            (cls.contains("EditText") || id.endsWith(":id/entry")) &&
                !node.text.isNullOrBlank()
        }
        if (!hasNonEmptyComposeInput) return null

        return allNodes.firstOrNull { node ->
            if (!node.isVisibleToUser || !node.isEnabled) return@firstOrNull false
            val viewId = node.viewIdResourceName.orEmpty().lowercase()
            if (viewId.contains("voice") || viewId.contains("mic") || viewId.contains("camera")) {
                return@firstOrNull false
            }
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val text = node.text?.toString()?.trim().orEmpty()
            val isSendLabel = desc.equals("Send", ignoreCase = true) ||
                desc == "إرسال" ||
                desc == "ارسال" ||
                text.equals("Send", ignoreCase = true) ||
                text == "إرسال"
            isSendLabel && hasClickableTarget(node)
        }
    }

    private fun hasClickableTarget(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 4) {
            if (cur.isClickable) return true
            cur = cur.parent
            depth++
        }
        return false
    }

    private fun performRobustClick(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 4) {
            if (cur.isClickable && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            cur = cur.parent
            depth++
        }

        // Fallback: dispatch tap gesture at node screen bounds
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.isEmpty) return false
        val path = Path().apply {
            moveTo(rect.exactCenterX(), rect.exactCenterY())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 60L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    private fun collectNodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val list = ArrayList<AccessibilityNodeInfo>(64)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && list.size < 250) {
            val current = queue.removeFirst()
            list.add(current)
            for (i in 0 until current.childCount) {
                current.getChild(i)?.let { queue.addLast(it) }
            }
        }
        return list
    }

    companion object {
        @Volatile
        var instance: WhatsAppAccessibilityService? = null
            private set
    }
}
