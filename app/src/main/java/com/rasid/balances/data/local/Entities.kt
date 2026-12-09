package com.rasid.balances.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Customer balance ledger record supporting two-sided accounting ("عليه" and "له"),
 * phone-change audit flags, and safe soft-archiving.
 *
 * Sign convention for net balance = debitBalance - creditBalance:
 * - balance > 0 : Customer owes the business ("عليه")
 * - balance < 0 : Business owes the customer ("له")
 * - balance == 0: Settled ("مسدّد")
 */
@Entity(
    tableName = "customers",
    indices = [
        Index(value = ["normalizedName"], unique = false),
        Index(value = ["normalizedPhone"]),
        Index(value = ["isArchived"]),
    ],
)
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val normalizedName: String,
    val phone: String = "",
    val normalizedPhone: String = "",
    val arrearsAmount: Double = 0.0,
    val currentDebtAmount: Double = 0.0,
    val balance: Double = 0.0,
    val debitBalance: Double = if (balance > 0.0) balance else 0.0,
    val creditBalance: Double = if (balance < 0.0) -balance else 0.0,
    val currency: String = "ريال يمني",
    val notes: String = "",
    val excludedFromBroadcast: Boolean = false,
    val lastMessagedAt: Long? = null,
    val lastMessageStatus: String? = null,
    val previousPhone: String = "",
    val phoneChangedAt: Long? = null,
    val pendingPhoneConfirmation: Boolean = false,
    val isArchived: Boolean = false,
    val archivedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val hasDualSides: Boolean
        get() = debitBalance > 0.004 && creditBalance > 0.004
}

/**
 * Audit trail of customer phone number changes to avoid silent overwrites.
 */
@Entity(
    tableName = "customer_phone_history",
    indices = [Index(value = ["customerId"])],
)
data class CustomerPhoneHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val customerId: Long,
    val oldPhone: String,
    val newPhone: String,
    val sourceLabel: String,
    val confirmed: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
)

/**
 * Reusable WhatsApp message template with optional debit/credit targeting ("BOTH", "DEBIT", "CREDIT").
 */
@Entity(tableName = "message_templates")
data class MessageTemplateEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val body: String,
    val isDefault: Boolean = false,
    val targetDirection: String = "BOTH",
    val createdAt: Long = System.currentTimeMillis(),
)

/**
 * Log record of an automated or single WhatsApp message dispatch.
 */
@Entity(
    tableName = "send_logs",
    indices = [Index(value = ["timestamp"])],
)
data class SendLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val customerId: Long,
    val customerName: String,
    val phone: String,
    val renderedMessage: String,
    val status: String,
    val errorReason: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
)

/**
 * Balance adjustment history for auditing manual payments, charges, offsets, and import updates.
 */
@Entity(
    tableName = "balance_transactions",
    indices = [Index(value = ["customerId"])],
)
data class BalanceTransactionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val customerId: Long,
    val deltaAmount: Double,
    val previousBalance: Double,
    val newBalance: Double,
    val type: String,
    val note: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)

/**
 * Persisted snapshot summary for comparing changes across CSV / Excel / PDF imports,
 * detecting duplicate file imports via SHA-256 fingerprint, and supporting safe atomic rollback.
 */
@Entity(
    tableName = "import_batches",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["fileHashSha256"]),
    ],
)
data class ImportBatchEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val fileName: String,
    val sourceLabel: String,
    val currency: String,
    val totalInFile: Int,
    val insertedCount: Int,
    val updatedCount: Int,
    val phonesAddedCount: Int,
    val skippedCount: Int,
    val totalReceivable: Double,
    val totalPayable: Double,
    val deltaReceivable: Double,
    val deltaPayable: Double,
    val increasedCount: Int,
    val decreasedCount: Int,
    val fileHashSha256: String = "",
    val isRolledBack: Boolean = false,
    val rolledBackAt: Long? = null,
    val timestamp: Long = System.currentTimeMillis(),
)

/**
 * Per-customer recorded balance delta and pre-import snapshot inside an import batch.
 */
@Entity(
    tableName = "import_batch_changes",
    indices = [Index(value = ["batchId"])],
)
data class ImportBatchChangeEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val batchId: Long,
    val customerName: String,
    val changeType: String,
    val previousBalance: Double,
    val newBalance: Double,
    val deltaAmount: Double,
    val targetCustomerId: Long = 0L,
    val prevDebitBalance: Double = 0.0,
    val prevCreditBalance: Double = 0.0,
    val prevArrearsAmount: Double = 0.0,
    val prevCurrentDebtAmount: Double = 0.0,
    val prevPhone: String = "",
    val prevNormalizedPhone: String = "",
    val prevPreviousPhone: String = "",
    val prevNotes: String = "",
)
