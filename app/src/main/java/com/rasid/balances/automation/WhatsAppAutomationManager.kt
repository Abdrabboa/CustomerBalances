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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class QueuedRecipient(
    val customer: CustomerEntity,
    val cleanWhatsAppDigits: String,
    val renderedMessage: String,
)

enum class StepOutcome {
    SENT,
    NOT_ON_WHATSAPP,
    INVALID_PHONE,
    OFFLINE_PAUSED,
    FAILED,
    SKIPPED,
    CANCELLED,
}

/**
 * Orchestrates sequential campaigns across:
 * - FULL_AUTO (WhatsApp Accessibility + optional SMS fallback for non-WhatsApp numbers)
 * - FLOATING_ASSIST (WhatsApp + 1-tap Next floating overlay)
 * - SMS_DIRECT (Silent multi-part background SMS via selected SIM card with live progress & report)
 */
object WhatsAppAutomationManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _snapshot = MutableStateFlow(AutomationSnapshot())
    val snapshot: StateFlow<AutomationSnapshot> = _snapshot.asStateFlow()

    private var campaignJob: Job? = null
    private var activeAttemptId: Long = 0L
    private var stepSignal: CompletableDeferred<StepOutcome>? = null
    private var lastQueue: List<QueuedRecipient> = emptyList()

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
        val waPackage = if (mode != AutomationMode.SMS_DIRECT) {
            PermissionHelper.resolveWhatsAppPackage(appContext, settings.whatsAppAppMode) ?: return false
        } else {
            if (!PermissionHelper.hasSendSmsPermission(appContext)) return false
            "sms"
        }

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

        launchPreparedQueue(appContext, queue, waPackage, settings, mode)
        return true
    }

    fun retryFailedFromLastCampaign(
        context: Context,
        settings: AppSettings,
    ): Boolean {
        val appContext = context.applicationContext
        val failedIds = _snapshot.value.reportItems.filter { !it.success }.map { it.customerId }.toSet()
        val retryQueue = lastQueue.filter { it.customer.id in failedIds }
        if (retryQueue.isEmpty()) return false
        val mode = _snapshot.value.mode
        val waPackage = if (mode != AutomationMode.SMS_DIRECT) {
            PermissionHelper.resolveWhatsAppPackage(appContext, settings.whatsAppAppMode) ?: return false
        } else {
            if (!PermissionHelper.hasSendSmsPermission(appContext)) return false
            "sms"
        }
        launchPreparedQueue(appContext, retryQueue, waPackage, settings, mode)
        return true
    }

    private fun launchPreparedQueue(
        appContext: Context,
        queue: List<QueuedRecipient>,
        waPackage: String,
        settings: AppSettings,
        mode: AutomationMode,
    ) {
        lastQueue = queue
        campaignJob?.cancel()
        pausedFlag = false
        stoppedFlag = false
        activeAttemptId = 0L

        if (mode == AutomationMode.SMS_DIRECT) {
            startSmsService(appContext)
        } else {
            stopSmsService(appContext)
            if (PermissionHelper.canDrawOverlays(appContext)) {
                startOverlayService(appContext)
            }
        }

        campaignJob = scope.launch {
            if (mode == AutomationMode.SMS_DIRECT) {
                runSmsCampaignLoop(appContext, queue, settings)
            } else {
                runWhatsAppCampaignLoop(appContext, queue, waPackage, settings, mode)
            }
        }
    }

    private suspend fun runSmsCampaignLoop(
        context: Context,
        queue: List<QueuedRecipient>,
        settings: AppSettings,
    ) {
        val repo = RasidApplication.instance.customerRepository
        val simLabel = DirectSmsSender.resolveActiveSimLabel(context, settings.preferredSmsSubscriptionId)
        val startedAt = System.currentTimeMillis()
        var smsSentCount = 0
        var failedCount = 0
        val reports = mutableListOf<CampaignItemReport>()

        _snapshot.value = AutomationSnapshot(
            mode = AutomationMode.SMS_DIRECT,
            phase = AutomationPhase.SMS_SENDING,
            isRunning = true,
            totalCount = queue.size,
            activeSimLabel = simLabel,
            campaignStartedAt = startedAt,
            targetPackage = "sms",
            statusText = "جاري بدء الإرسال المباشر عبر SMS...",
        )

        for ((index, item) in queue.withIndex()) {
            waitWhilePaused()
            if (stoppedFlag) break

            val phoneFormatted = "+${item.cleanWhatsAppDigits}"
            _snapshot.update {
                it.copy(
                    phase = AutomationPhase.SMS_SENDING,
                    currentIndex = index + 1,
                    currentCustomerName = item.customer.name,
                    currentPhone = phoneFormatted,
                    currentMessagePreview = item.renderedMessage,
                    activeSimLabel = simLabel,
                    statusText = "جاري إرسال SMS إلى ${item.customer.name}...",
                    lastError = null,
                )
            }

            val smsResult = withContext(Dispatchers.IO) {
                DirectSmsSender.sendDirectSms(
                    context = context,
                    phone = phoneFormatted,
                    message = item.renderedMessage,
                    preferredSubscriptionId = settings.preferredSmsSubscriptionId,
                )
            }

            if (stoppedFlag) break

            val reportItem: CampaignItemReport
            if (smsResult.success) {
                smsSentCount++
                val detail = "أُرسل عبر ${smsResult.simLabel} (${smsResult.partsCount} جزء)"
                repo.recordSendAttempt(
                    customerId = item.customer.id,
                    customerName = item.customer.name,
                    phone = phoneFormatted,
                    renderedMessage = item.renderedMessage,
                    status = "SMS_SENT",
                    errorReason = detail,
                )
                reportItem = CampaignItemReport(
                    customerId = item.customer.id,
                    customerName = item.customer.name,
                    phone = phoneFormatted,
                    channel = "SMS",
                    success = true,
                    partsCount = smsResult.partsCount,
                    detail = detail,
                )
                reports.add(reportItem)
                _snapshot.update {
                    it.copy(
                        smsSentCount = smsSentCount,
                        statusText = "تم إرسال SMS بنجاح ($detail)",
                        reportItems = reports.toList(),
                    )
                }
            } else {
                failedCount++
                val err = smsResult.errorMessage ?: "تعذر إرسال SMS"
                repo.recordSendAttempt(
                    customerId = item.customer.id,
                    customerName = item.customer.name,
                    phone = phoneFormatted,
                    renderedMessage = item.renderedMessage,
                    status = "FAILED",
                    errorReason = "SMS (${smsResult.simLabel}): $err",
                )
                reportItem = CampaignItemReport(
                    customerId = item.customer.id,
                    customerName = item.customer.name,
                    phone = phoneFormatted,
                    channel = "SMS",
                    success = false,
                    partsCount = smsResult.partsCount,
                    detail = err,
                )
                reports.add(reportItem)
                _snapshot.update {
                    it.copy(
                        failedCount = failedCount,
                        statusText = err,
                        lastError = err,
                        reportItems = reports.toList(),
                    )
                }
            }

            if (index < queue.lastIndex && !stoppedFlag) {
                // Short safe pacing between direct SMS carrier submissions
                val delaySec = settings.delayBetweenMessagesSec.coerceIn(1, 5)
                for (sec in delaySec downTo 1) {
                    waitWhilePaused()
                    if (stoppedFlag) break
                    _snapshot.update {
                        it.copy(
                            phase = AutomationPhase.COUNTDOWN_NEXT,
                            countdownSeconds = sec,
                            statusText = "الانتقال للعميل التالي خلال $sec ث...",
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
                    "تم إيقاف حملة SMS (تم الإرسال: $smsSentCount | فشل: $failedCount)"
                } else {
                    "اكتملت حملة SMS المباشرة (ناجح: $smsSentCount | فشل: $failedCount)"
                },
                reportItems = reports.toList(),
            )
        }
        stopSmsService(context)
    }

    private suspend fun runWhatsAppCampaignLoop(
        context: Context,
        queue: List<QueuedRecipient>,
        waPackage: String,
        settings: AppSettings,
        mode: AutomationMode,
    ) {
        val repo = RasidApplication.instance.customerRepository
        val simLabel = DirectSmsSender.resolveActiveSimLabel(context, settings.preferredSmsSubscriptionId)
        val startedAt = System.currentTimeMillis()
        var sentCount = 0
        var smsSentCount = 0
        var failedCount = 0
        var skippedCount = 0
        val reports = mutableListOf<CampaignItemReport>()

        _snapshot.value = AutomationSnapshot(
            mode = mode,
            phase = AutomationPhase.LAUNCHING_WHATSAPP,
            isRunning = true,
            totalCount = queue.size,
            activeSimLabel = simLabel,
            campaignStartedAt = startedAt,
            targetPackage = waPackage,
            statusText = "بدء حملة الإرسال...",
        )

        var index = 0
        while (index < queue.size && !stoppedFlag) {
            waitWhilePaused()
            if (stoppedFlag) break

            if (!PermissionHelper.hasInternetConnection(context)) {
                pausedFlag = true
                _snapshot.update {
                    it.copy(
                        isPaused = true,
                        phase = AutomationPhase.PAUSED,
                        lastError = "لا يوجد اتصال بالإنترنت",
                        statusText = "لا يوجد اتصال بالإنترنت — أُوقفت الحملة مؤقتاً؛ استئنف بعد عودة الاتصال",
                    )
                }
                waitWhilePaused()
                continue
            }

            val item = queue[index]
            val attemptId = ++activeAttemptId
            val deferred = CompletableDeferred<StepOutcome>()
            stepSignal = deferred
            val phoneFormatted = "+${item.cleanWhatsAppDigits}"

            _snapshot.update {
                it.copy(
                    mode = mode,
                    phase = AutomationPhase.LAUNCHING_WHATSAPP,
                    currentIndex = index + 1,
                    currentCustomerName = item.customer.name,
                    currentPhone = phoneFormatted,
                    currentMessagePreview = item.renderedMessage,
                    statusText = "جاري فتح محادثة واتساب...",
                    countdownSeconds = 0,
                    lastError = null,
                )
            }

            val launched = launchWhatsAppChat(context, waPackage, item.cleanWhatsAppDigits, item.renderedMessage)
            if (!launched) {
                failedCount++
                val err = "تعذر فتح تطبيق واتساب"
                repo.recordSendAttempt(
                    customerId = item.customer.id,
                    customerName = item.customer.name,
                    phone = phoneFormatted,
                    renderedMessage = item.renderedMessage,
                    status = "FAILED",
                    errorReason = err,
                )
                reports.add(CampaignItemReport(item.customer.id, item.customer.name, phoneFormatted, "واتساب", false, detail = err))
                _snapshot.update {
                    it.copy(failedCount = failedCount, statusText = err, reportItems = reports.toList())
                }
                delay(1200L)
                index++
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

            if (outcome == StepOutcome.OFFLINE_PAUSED) {
                pausedFlag = true
                _snapshot.update {
                    it.copy(
                        isPaused = true,
                        phase = AutomationPhase.PAUSED,
                        lastError = "لا يوجد اتصال بالإنترنت",
                        statusText = "انقطع الإنترنت — أُوقفت الحملة مؤقتاً؛ استئنف بعد عودة الاتصال",
                    )
                }
                waitWhilePaused()
                continue
            }

            when (outcome) {
                StepOutcome.SENT -> {
                    sentCount++
                    repo.recordSendAttempt(
                        customerId = item.customer.id,
                        customerName = item.customer.name,
                        phone = phoneFormatted,
                        renderedMessage = item.renderedMessage,
                        status = "SENT",
                    )
                    reports.add(CampaignItemReport(item.customer.id, item.customer.name, phoneFormatted, "واتساب", true, detail = "أُرسل عبر واتساب"))
                    _snapshot.update {
                        it.copy(sentCount = sentCount, statusText = "تم الإرسال بنجاح", reportItems = reports.toList())
                    }
                }
                StepOutcome.INVALID_PHONE -> {
                    failedCount++
                    val err = _snapshot.value.lastError ?: "رقم الهاتف غير صالح — تحقق من طول الرقم"
                    repo.recordSendAttempt(
                        customerId = item.customer.id,
                        customerName = item.customer.name,
                        phone = phoneFormatted,
                        renderedMessage = item.renderedMessage,
                        status = "FAILED",
                        errorReason = err,
                    )
                    reports.add(CampaignItemReport(item.customer.id, item.customer.name, phoneFormatted, "واتساب", false, detail = err))
                    _snapshot.update {
                        it.copy(failedCount = failedCount, statusText = err, reportItems = reports.toList())
                    }
                }
                StepOutcome.NOT_ON_WHATSAPP -> {
                    if (settings.smsFallbackWhenNotOnWhatsApp) {
                        _snapshot.update {
                            it.copy(statusText = "الرقم ليس في واتساب — جاري إرسال SMS تلقائياً...")
                        }
                        val smsResult = withContext(Dispatchers.IO) {
                            DirectSmsSender.sendDirectSms(
                                context = context,
                                phone = phoneFormatted,
                                message = item.renderedMessage,
                                preferredSubscriptionId = settings.preferredSmsSubscriptionId,
                            )
                        }
                        if (smsResult.success) {
                            smsSentCount++
                            val detail = "غير مسجل في واتساب • أُرسل SMS (${smsResult.simLabel} • ${smsResult.partsCount} جزء)"
                            repo.recordSendAttempt(
                                customerId = item.customer.id,
                                customerName = item.customer.name,
                                phone = phoneFormatted,
                                renderedMessage = item.renderedMessage,
                                status = "SMS_SENT",
                                errorReason = detail,
                            )
                            reports.add(
                                CampaignItemReport(
                                    customerId = item.customer.id,
                                    customerName = item.customer.name,
                                    phone = phoneFormatted,
                                    channel = "SMS (بديل)",
                                    success = true,
                                    partsCount = smsResult.partsCount,
                                    detail = detail,
                                ),
                            )
                            _snapshot.update {
                                it.copy(
                                    smsSentCount = smsSentCount,
                                    statusText = "تم إرسال SMS تلقائياً بدلاً من واتساب ✓",
                                    reportItems = reports.toList(),
                                )
                            }
                        } else {
                            failedCount++
                            val err = "الرقم ليس في واتساب • فشل SMS: ${smsResult.errorMessage ?: "تعذر الإرسال"}"
                            repo.recordSendAttempt(
                                customerId = item.customer.id,
                                customerName = item.customer.name,
                                phone = phoneFormatted,
                                renderedMessage = item.renderedMessage,
                                status = "FAILED",
                                errorReason = err,
                            )
                            reports.add(CampaignItemReport(item.customer.id, item.customer.name, phoneFormatted, "SMS (بديل)", false, detail = err))
                            _snapshot.update {
                                it.copy(failedCount = failedCount, statusText = err, reportItems = reports.toList())
                            }
                        }
                    } else {
                        failedCount++
                        val err = _snapshot.value.lastError ?: "الرقم غير مسجل في واتساب"
                        repo.recordSendAttempt(
                            customerId = item.customer.id,
                            customerName = item.customer.name,
                            phone = phoneFormatted,
                            renderedMessage = item.renderedMessage,
                            status = "FAILED",
                            errorReason = err,
                        )
                        reports.add(CampaignItemReport(item.customer.id, item.customer.name, phoneFormatted, "واتساب", false, detail = err))
                        _snapshot.update {
                            it.copy(failedCount = failedCount, statusText = err, reportItems = reports.toList())
                        }
                    }
                }
                StepOutcome.SKIPPED -> {
                    skippedCount++
                    repo.recordSendAttempt(
                        customerId = item.customer.id,
                        customerName = item.customer.name,
                        phone = phoneFormatted,
                        renderedMessage = item.renderedMessage,
                        status = "SKIPPED",
                        errorReason = "تم التخطي يدوياً",
                    )
                    reports.add(CampaignItemReport(item.customer.id, item.customer.name, phoneFormatted, "واتساب", false, detail = "تم التخطي يدوياً"))
                    _snapshot.update {
                        it.copy(skippedCount = skippedCount, statusText = "تم تخطي العميل", reportItems = reports.toList())
                    }
                }
                StepOutcome.OFFLINE_PAUSED -> Unit
                StepOutcome.CANCELLED -> break
                StepOutcome.FAILED, null -> {
                    failedCount++
                    val err = _snapshot.value.lastError ?: "انتهت مهلة العثور على زر الإرسال"
                    repo.recordSendAttempt(
                        customerId = item.customer.id,
                        customerName = item.customer.name,
                        phone = phoneFormatted,
                        renderedMessage = item.renderedMessage,
                        status = "FAILED",
                        errorReason = err,
                    )
                    reports.add(CampaignItemReport(item.customer.id, item.customer.name, phoneFormatted, "واتساب", false, detail = err))
                    _snapshot.update {
                        it.copy(failedCount = failedCount, statusText = err, reportItems = reports.toList())
                    }
                }
            }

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
            index++
        }

        val finalPhase = if (stoppedFlag) AutomationPhase.STOPPED else AutomationPhase.COMPLETED
        val smsSummary = if (smsSentCount > 0) " | SMS: $smsSentCount" else ""
        _snapshot.update {
            it.copy(
                phase = finalPhase,
                isRunning = false,
                isPaused = false,
                countdownSeconds = 0,
                statusText = if (stoppedFlag) {
                    "تم إيقاف الحملة (واتساب: $sentCount$smsSummary | فشل: $failedCount)"
                } else {
                    "اكتمل الإرسال (واتساب: $sentCount$smsSummary | فشل: $failedCount)"
                },
                reportItems = reports.toList(),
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

    fun onErrorDetectedByAccessibility(
        attemptId: Long,
        reason: String,
        isNotOnWhatsApp: Boolean = false,
    ) {
        if (attemptId != activeAttemptId) return
        _snapshot.update { it.copy(lastError = reason) }
        stepSignal?.complete(if (isNotOnWhatsApp) StepOutcome.NOT_ON_WHATSAPP else StepOutcome.INVALID_PHONE)
    }

    fun onNetworkOfflineDetectedByAccessibility(attemptId: Long) {
        if (attemptId != activeAttemptId) return
        stepSignal?.complete(StepOutcome.OFFLINE_PAUSED)
    }

    fun togglePause() {
        if (!_snapshot.value.isRunning) return
        pausedFlag = !pausedFlag
        _snapshot.update {
            it.copy(
                isPaused = pausedFlag,
                phase = if (pausedFlag) AutomationPhase.PAUSED else {
                    when (it.mode) {
                        AutomationMode.FLOATING_ASSIST -> AutomationPhase.WAITING_USER_NEXT
                        AutomationMode.SMS_DIRECT -> AutomationPhase.SMS_SENDING
                        AutomationMode.FULL_AUTO -> AutomationPhase.WAITING_FOR_SEND
                    }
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
        context?.let {
            stopOverlayService(it)
            stopSmsService(it)
        }
    }

    fun dismissCompletedBanner(context: Context) {
        _snapshot.value = AutomationSnapshot()
        stopOverlayService(context)
        stopSmsService(context)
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

    private fun startSmsService(context: Context) {
        runCatching {
            val intent = Intent(context, SmsCampaignService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private fun stopSmsService(context: Context) {
        runCatching {
            context.stopService(Intent(context, SmsCampaignService::class.java))
        }
    }
}
