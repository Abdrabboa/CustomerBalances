package com.rasid.balances.automation

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.rasid.balances.util.NormalizationUtils
import com.rasid.balances.util.PermissionHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

data class DirectSmsResult(
    val success: Boolean,
    val partsCount: Int = 0,
    val errorMessage: String? = null,
    val simLabel: String = "الشريحة الافتراضية",
)

/**
 * Dispatches multi-part SMS messages directly in the background via Android [SmsManager]
 * supporting single & dual-SIM subscriptions without opening any external messaging UI.
 */
object DirectSmsSender {

    private val requestCodeGen = AtomicInteger(5000)

    fun formatSmsDestination(rawPhoneOrDigits: String): String {
        val ascii = NormalizationUtils.toAsciiDigits(rawPhoneOrDigits).trim()
        val digitsOnly = ascii.filter { it.isDigit() }
        if (digitsOnly.length < 4) return ""
        return "+$digitsOnly"
    }

    /**
     * Maps Android's [SmsManager] sent [resultCode] (or [Activity.RESULT_OK] = -1) to a concise
     * user-facing Arabic error message, or `null` on success.
     */
    fun mapSmsResultError(resultCode: Int): String? {
        return when (resultCode) {
            Activity.RESULT_OK -> null
            SmsManager.RESULT_ERROR_NO_SERVICE -> "لا توجد خدمة شبكة خلوي"
            SmsManager.RESULT_ERROR_RADIO_OFF -> "الشبكة مغلقة أو وضع الطيران مفعّل"
            SmsManager.RESULT_ERROR_NULL_PDU -> "تعذر ترميز رسالة SMS"
            SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "فشل إرسال SMS (تحقق من الشريحة أو الرصيد)"
            SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "تم تجاوز حد إرسال SMS في النظام"
            SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED,
            SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED,
            -> "إرسال SMS إلى هذا الرقم غير مسموح"
            else -> "تعذر تسليم رسالة SMS (رمز $resultCode)"
        }
    }

    fun resolveActiveSimLabel(context: Context, preferredSubscriptionId: Int): String {
        val sims = PermissionHelper.getActiveSimCards(context)
        if (preferredSubscriptionId > 0) {
            val match = sims.firstOrNull { it.subscriptionId == preferredSubscriptionId }
            if (match != null) return match.displayName
        }
        val defId = runCatching { SubscriptionManager.getDefaultSmsSubscriptionId() }.getOrDefault(-1)
        if (defId > 0) {
            val defMatch = sims.firstOrNull { it.subscriptionId == defId }
            if (defMatch != null) return defMatch.displayName
        }
        return if (sims.size >= 2) "الشريحة الافتراضية للرسائل" else sims.firstOrNull()?.displayName ?: "الشريحة الافتراضية"
    }

    suspend fun sendDirectSms(
        context: Context,
        phone: String,
        message: String,
        preferredSubscriptionId: Int = -1,
        timeoutMs: Long = 12_000L,
    ): DirectSmsResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val simLabel = resolveActiveSimLabel(appContext, preferredSubscriptionId)
        if (!PermissionHelper.hasSendSmsPermission(appContext)) {
            return@withContext DirectSmsResult(false, errorMessage = "إذن إرسال الرسائل SMS غير ممنوح", simLabel = simLabel)
        }

        val destination = formatSmsDestination(phone)
        val body = message.trim()
        if (destination.isEmpty() || body.isEmpty()) {
            return@withContext DirectSmsResult(false, errorMessage = "رقم الهاتف أو نص الرسالة غير صالح", simLabel = simLabel)
        }

        val smsManager = resolveSmsManager(appContext, preferredSubscriptionId)
            ?: return@withContext DirectSmsResult(
                false,
                errorMessage = "خدمة إرسال الرسائل SMS غير متوفرة على هذا الجهاز",
                simLabel = simLabel,
            )

        val parts = runCatching { ArrayList(smsManager.divideMessage(body)) }.getOrNull()
        if (parts.isNullOrEmpty()) {
            return@withContext DirectSmsResult(false, errorMessage = "تعذر تقسيم نص رسالة SMS", simLabel = simLabel)
        }

        val action = "${appContext.packageName}.ACTION_DIRECT_SMS_SENT.${UUID.randomUUID()}"
        val partCount = parts.size
        val remainingParts = AtomicInteger(partCount)
        val completion = CompletableDeferred<DirectSmsResult>()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val err = mapSmsResultError(resultCode)
                if (err != null) {
                    completion.complete(DirectSmsResult(false, partCount, err, simLabel))
                    return
                }
                if (remainingParts.decrementAndGet() <= 0) {
                    completion.complete(DirectSmsResult(true, partCount, null, simLabel))
                }
            }
        }

        val filter = IntentFilter(action)
        val sentIntents = ArrayList<PendingIntent>(partCount)
        for (i in 0 until partCount) {
            val reqCode = requestCodeGen.incrementAndGet()
            val intent = Intent(action).setPackage(appContext.packageName).putExtra("part_idx", i)
            val pi = PendingIntent.getBroadcast(
                appContext,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            sentIntents.add(pi)
        }

        return@withContext try {
            ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
            smsManager.sendMultipartTextMessage(destination, null, parts, sentIntents, null)
            withTimeoutOrNull(timeoutMs) { completion.await() }
                ?: DirectSmsResult(
                    success = false,
                    partsCount = partCount,
                    errorMessage = "انتهت مهلة تأكيد شبكة SMS (تحقق من الشريحة والأذونات)",
                    simLabel = simLabel,
                )
        } catch (_: SecurityException) {
            DirectSmsResult(false, partCount, "تم رفض إذن إرسال SMS من النظام", simLabel)
        } catch (t: Throwable) {
            DirectSmsResult(false, partCount, t.localizedMessage ?: "تعذر إرسال SMS", simLabel)
        } finally {
            runCatching { appContext.unregisterReceiver(receiver) }
        }
    }

    private fun resolveSmsManager(context: Context, preferredSubId: Int): SmsManager? {
        return try {
            val activeSims = PermissionHelper.getActiveSimCards(context)
            val targetSubId = when {
                preferredSubId > 0 && (activeSims.isEmpty() || activeSims.any { it.subscriptionId == preferredSubId }) -> preferredSubId
                else -> SubscriptionManager.getDefaultSmsSubscriptionId()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val base = context.getSystemService(SmsManager::class.java)
                if (base != null && targetSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && targetSubId > 0) {
                    runCatching { base.createForSubscriptionId(targetSubId) }.getOrDefault(base)
                } else {
                    base
                }
            } else {
                @Suppress("DEPRECATION")
                if (targetSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && targetSubId > 0) {
                    runCatching { SmsManager.getSmsManagerForSubscriptionId(targetSubId) }
                        .getOrElse { SmsManager.getDefault() }
                } else {
                    SmsManager.getDefault()
                }
            }
        } catch (_: Throwable) {
            null
        }
    }
}
