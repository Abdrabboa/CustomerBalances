package com.rasid.balances.automation

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.rasid.balances.RasidApplication
import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.data.prefs.AppSettings
import com.rasid.balances.util.BalanceDirection
import com.rasid.balances.util.NormalizationUtils
import com.rasid.balances.util.PermissionHelper
import com.rasid.balances.util.TemplateEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class QueuedRecipient(
    val customer: CustomerEntity,
    val cleanWhatsAppDigits: String,
    val renderedMessage: String,
)

enum class StepOutcome {
    SENT,
    FAILED,
    SKIPPED,
    CANCELLED,
}

/**
 * Orchestrates sequential WhatsApp dispatch in two modes:
 * - FULL_AUTO: AccessibilityService clicks Send and advances automatically.
 * - FLOATING_ASSIST: Requires only Display Over Other Apps; opens each chat pre-filled
 *   and advances on 1 tap of the floating "تم الإرسال ← التالي" button.
 */
object WhatsAppAutomationManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _snapshot = MutableStateFlow(AutomationSnapshot())
    val snapshot: StateFlow<AutomationSnapshot> = _snapshot.asStateFlow()

    private var campaignJob: Job? = null
    private var activeAttemptId: Long = 0L
    private var stepSignal: CompletableDeferred<StepOutcome>? = null

    @Volatile
    private var pausedFlag: Boolean = false

    @Volatile
    private var stoppedFlag: Boolean = false

    fun isAwaitingSend(): Boolean {
        val state = _snapshot.value
        return state.isRunning &&
            !state.isPaused &&
            state.mode == AutomationMode.FULL_AUTO &&
            state.phase == AutomationPhase.WAITING_FOR_SEND
    }

    fun currentAttemptId(): Long = activeAttemptId

    fun startCampaign(
        context: Context,
        recipients: List<CustomerEntity>,
        templateBody: String,
        debitTemplateBody: String? = null,
        creditTemplateBody: String? = null,
        settings: AppSettings,
        mode: AutomationMode,
    ): Boolean {
        val appContext = context.applicationContext
        val waPackage = PermissionHelper.resolveWhatsAppPackage(appContext, settings.whatsAppAppMode)
            ?: return false

        val queue = recipients.mapNotNull { customer ->
            val digits = NormalizationUtils.normalizePhone(
                customer.normalizedPhone.ifEmpty { customer.phone },
                settings.defaultCountryCode,
            )
            if (digits.isEmpty()) return@mapNotNull null
            val chosenBody = if (settings.useSeparateTemplatesByDirection) {
                when (NormalizationUtils.directionOf(customer.balance)) {
                    BalanceDirection.DEBIT_ON_CUSTOMER -> debitTemplateBody ?: templateBody
                    BalanceDirection.CREDIT_TO_CUSTOMER -> creditTemplateBody ?: templateBody
                    BalanceDirection.SETTLED -> templateBody
                }
            } else {
                templateBody
            }
            val message = TemplateEngine.render(chosenBody, customer, settings.companyName)
            QueuedRecipient(customer, digits, message)
        }
        if (queue.isEmpty()) return false

        campaignJob?.cancel()
        pausedFlag = false
        stoppedFlag = false
        activeAttemptId = 0L

        startOverlayService(appContext)

        campaignJob = scope.launch {
            runCampaignLoop(appContext, queue, waPackage, settings, mode)
        }
        return true
    }

    private suspend fun runCampaignLoop(
        context: Context,
        queue: List<QueuedRecipient>,
        waPackage: String,
        settings: AppSettings,
        mode: AutomationMode,
    ) {
        val repo = RasidApplication.instance.customerRepository
        var sentCount = 0
        var failedCount = 0
        var skippedCount = 0

        _snapshot.value = AutomationSnapshot(
            mode = mode,
            phase = AutomationPhase.LAUNCHING_WHATSAPP,
            isRunning = true,
            totalCount = queue.size,
            targetPackage = waPackage,
            statusText = "بدء حملة الإرسال...",
        )

        for ((index, item) in queue.withIndex()) {
            waitWhilePaused()
            if (stoppedFlag) break

            val attemptId = ++activeAttemptId
            val deferred = CompletableDeferred<StepOutcome>()
            stepSignal = deferred

            _snapshot.update {
                it.copy(
                    mode = mode,
                    phase = AutomationPhase.LAUNCHING_WHATSAPP,
                    currentIndex = index + 1,
                    currentCustomerName = item.customer.name,
                    currentPhone = "+${item.cleanWhatsAppDigits}",
                    statusText = "جاري فتح محادثة واتساب...",
                    countdownSeconds = 0,
                    lastError = null,
                )
            }

            val launched = launchWhatsAppChat(context, waPackage, item.cleanWhatsAppDigits, item.renderedMessage)
            if (!launched) {
                failedCount++
                repo.recordSendAttempt(
                    customerId = item.customer.id,
                    customerName = item.customer.name,
                    phone = "+${item.cleanWhatsAppDigits}",
                    renderedMessage = item.renderedMessage,
                    status = "FAILED",
                    errorReason = "تعذر فتح تطبيق واتساب",
                )
                _snapshot.update {
                    it.copy(failedCount = failedCount, statusText = "تعذر فتح واتساب لهذا الرقم")
                }
                delay(1200L)
                continue
            }

            delay(750L)
            if (stoppedFlag) break
            waitWhilePaused()
            if (stoppedFlag) break

            val outcome: StepOutcome? = if (mode == AutomationMode.FULL_AUTO) {
                _snapshot.update {
                    it.copy(
                        phase = AutomationPhase.WAITING_FOR_SEND,
                        statusText = "جاري الضغط تلقائياً على إرسال...",
                    )
                }
                WhatsAppAccessibilityService.instance?.triggerScanNow()

                val timeoutMs = settings.sendButtonTimeoutSec * 1000L
                withTimeoutOrNull(timeoutMs) {
                    var elapsed = 0L
                    while (!deferred.isCompleted && elapsed < timeoutMs && !stoppedFlag) {
                        if (!pausedFlag) {
                            WhatsAppAccessibilityService.instance?.triggerScanNow()
                        }
                        delay(450L)
                        if (!pausedFlag) {
                            elapsed += 450L
                        }
                    }
                    if (deferred.isCompleted) deferred.await() else null
                }
            } else {
                // Floating Assist mode: wait for user tap on floating "تم الإرسال ← التالي" button
                _snapshot.update {
                    it.copy(
                        phase = AutomationPhase.WAITING_USER_NEXT,
                        statusText = "اضغط إرسال في واتساب ثم التالي",
                    )
                }
                deferred.await()
            }

            if (activeAttemptId == attemptId && stepSignal == deferred) {
                stepSignal = null
            }

            if (stoppedFlag) break

            when (outcome) {
                StepOutcome.SENT -> {
                    sentCount++
                    repo.recordSendAttempt(
                        customerId = item.customer.id,
                        customerName = item.customer.name,
                        phone = "+${item.cleanWhatsAppDigits}",
                        renderedMessage = item.renderedMessage,
                        status = "SENT",
                    )
                    _snapshot.update {
                        it.copy(sentCount = sentCount, statusText = "تم الإرسال بنجاح")
                    }
                }
                StepOutcome.SKIPPED -> {
                    skippedCount++
                    repo.recordSendAttempt(
                        customerId = item.customer.id,
                        customerName = item.customer.name,
                        phone = "+${item.cleanWhatsAppDigits}",
                        renderedMessage = item.renderedMessage,
                        status = "SKIPPED",
                        errorReason = "تم التخطي يدوياً",
                    )
                    _snapshot.update {
                        it.copy(skippedCount = skippedCount, statusText = "تم تخطي العميل")
                    }
                }
                StepOutcome.CANCELLED -> break
                StepOutcome.FAILED, null -> {
                    failedCount++
                    val err = _snapshot.value.lastError ?: "انتهت مهلة العثور على زر الإرسال"
                    repo.recordSendAttempt(
                        customerId = item.customer.id,
                        customerName = item.customer.name,
                        phone = "+${item.cleanWhatsAppDigits}",
                        renderedMessage = item.renderedMessage,
                        status = "FAILED",
                        errorReason = err,
                    )
                    _snapshot.update {
                        it.copy(failedCount = failedCount, statusText = err)
                    }
                }
            }

            // In FULL_AUTO mode, honor configured delay between messages; in FLOATING_ASSIST, advance right away!
            if (index < queue.lastIndex && !stoppedFlag && mode == AutomationMode.FULL_AUTO) {
                val delaySec = settings.delayBetweenMessagesSec
                for (sec in delaySec downTo 1) {
                    waitWhilePaused()
                    if (stoppedFlag) break
                    _snapshot.update {
                        it.copy(
                            phase = AutomationPhase.COUNTDOWN_NEXT,
                            countdownSeconds = sec,
                            statusText = "الانتقال للعميل التالي خلال $sec ث",
                        )
                    }
                    delay(1000L)
                }
            }
        }

        val finalPhase = if (stoppedFlag) AutomationPhase.STOPPED else AutomationPhase.COMPLETED
        _snapshot.update {
            it.copy(
                phase = finalPhase,
                isRunning = false,
                isPaused = false,
                countdownSeconds = 0,
                statusText = if (stoppedFlag) {
                    "تم إيقاف الحملة (ناجح: $sentCount | فشل: $failedCount)"
                } else {
                    "اكتمل الإرسال (ناجح: $sentCount | فشل: $failedCount)"
                },
            )
        }
    }

    private suspend fun waitWhilePaused() {
        while (pausedFlag && !stoppedFlag) {
            delay(250L)
        }
    }

    fun onSendClickedByAccessibility(attemptId: Long) {
        if (attemptId != activeAttemptId) return
        stepSignal?.complete(StepOutcome.SENT)
    }

    fun confirmManualStepAndAdvance() {
        if (!_snapshot.value.isRunning) return
        pausedFlag = false
        _snapshot.update { it.copy(isPaused = false) }
        stepSignal?.complete(StepOutcome.SENT)
    }

    fun onErrorDetectedByAccessibility(attemptId: Long, reason: String) {
        if (attemptId != activeAttemptId) return
        _snapshot.update { it.copy(lastError = reason) }
        stepSignal?.complete(StepOutcome.FAILED)
    }

    fun togglePause() {
        if (!_snapshot.value.isRunning) return
        pausedFlag = !pausedFlag
        _snapshot.update {
            it.copy(
                isPaused = pausedFlag,
                phase = if (pausedFlag) AutomationPhase.PAUSED else {
                    if (it.mode == AutomationMode.FLOATING_ASSIST) AutomationPhase.WAITING_USER_NEXT else AutomationPhase.WAITING_FOR_SEND
                },
                statusText = if (pausedFlag) "متوقف مؤقتاً" else "تم الاستئناف...",
            )
        }
    }

    fun skipCurrent() {
        if (!_snapshot.value.isRunning) return
        pausedFlag = false
        _snapshot.update { it.copy(isPaused = false) }
        stepSignal?.complete(StepOutcome.SKIPPED)
    }

    fun stopCampaign(context: Context? = null) {
        stoppedFlag = true
        pausedFlag = false
        stepSignal?.complete(StepOutcome.CANCELLED)
        campaignJob?.cancel()
        _snapshot.update {
            it.copy(
                phase = AutomationPhase.STOPPED,
                isRunning = false,
                isPaused = false,
                countdownSeconds = 0,
                statusText = "تم إيقاف الإرسال",
            )
        }
        context?.let { stopOverlayService(it) }
    }

    fun dismissCompletedBanner(context: Context) {
        _snapshot.value = AutomationSnapshot()
        stopOverlayService(context)
    }

    private fun launchWhatsAppChat(
        context: Context,
        waPackage: String,
        digits: String,
        message: String,
    ): Boolean {
        val encoded = Uri.encode(message)
        val directUri = Uri.parse("whatsapp://send?phone=$digits&text=$encoded")
        val directIntent = Intent(Intent.ACTION_VIEW, directUri).apply {
            setPackage(waPackage)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        return runCatching {
            context.startActivity(directIntent)
            true
        }.getOrElse {
            val webUri = Uri.parse("https://api.whatsapp.com/send?phone=$digits&text=$encoded")
            val fallbackIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
                setPackage(waPackage)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            runCatching {
                context.startActivity(fallbackIntent)
                true
            }.getOrDefault(false)
        }
    }

    private fun startOverlayService(context: Context) {
        val intent = Intent(context, AutomationOverlayService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    fun stopOverlayService(context: Context) {
        runCatching {
            context.stopService(Intent(context, AutomationOverlayService::class.java))
        }
    }
}
