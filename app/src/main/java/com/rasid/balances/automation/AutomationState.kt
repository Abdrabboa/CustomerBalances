package com.rasid.balances.automation

enum class AutomationMode {
    FULL_AUTO,
    FLOATING_ASSIST,
    SMS_DIRECT,
}

enum class AutomationPhase {
    IDLE,
    LAUNCHING_WHATSAPP,
    WAITING_FOR_SEND,
    WAITING_USER_NEXT,
    SMS_SENDING,
    COUNTDOWN_NEXT,
    PAUSED,
    COMPLETED,
    STOPPED,
}

data class CampaignItemReport(
    val customerId: Long,
    val customerName: String,
    val phone: String,
    val channel: String,
    val success: Boolean,
    val partsCount: Int = 1,
    val detail: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)

data class AutomationSnapshot(
    val mode: AutomationMode = AutomationMode.FULL_AUTO,
    val phase: AutomationPhase = AutomationPhase.IDLE,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentCustomerName: String = "",
    val currentPhone: String = "",
    val currentMessagePreview: String = "",
    val activeSimLabel: String = "",
    val statusText: String = "",
    val countdownSeconds: Int = 0,
    val sentCount: Int = 0,
    val smsSentCount: Int = 0,
    val failedCount: Int = 0,
    val skippedCount: Int = 0,
    val campaignStartedAt: Long = 0L,
    val targetPackage: String = "com.whatsapp",
    val lastError: String? = null,
    val reportItems: List<CampaignItemReport> = emptyList(),
)
