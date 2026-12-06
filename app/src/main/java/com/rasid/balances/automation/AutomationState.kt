package com.rasid.balances.automation

enum class AutomationMode {
    FULL_AUTO,
    FLOATING_ASSIST,
}

enum class AutomationPhase {
    IDLE,
    LAUNCHING_WHATSAPP,
    WAITING_FOR_SEND,
    WAITING_USER_NEXT,
    COUNTDOWN_NEXT,
    PAUSED,
    COMPLETED,
    STOPPED,
}

data class AutomationSnapshot(
    val mode: AutomationMode = AutomationMode.FULL_AUTO,
    val phase: AutomationPhase = AutomationPhase.IDLE,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentCustomerName: String = "",
    val currentPhone: String = "",
    val statusText: String = "",
    val countdownSeconds: Int = 0,
    val sentCount: Int = 0,
    val failedCount: Int = 0,
    val skippedCount: Int = 0,
    val targetPackage: String = "com.whatsapp",
    val lastError: String? = null,
)
