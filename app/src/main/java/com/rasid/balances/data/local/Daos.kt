package com.rasid.balances.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerDao {
    @Query("SELECT * FROM customers ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllSnapshot(): List<CustomerEntity>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CustomerEntity?

    @Query("SELECT * FROM customers WHERE normalizedName = :normalizedName LIMIT 1")
    suspend fun findByNormalizedName(normalizedName: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE normalizedName = :normalizedName")
    suspend fun findAllByNormalizedName(normalizedName: String): List<CustomerEntity>

    @Query("SELECT * FROM customers WHERE normalizedPhone != '' AND normalizedPhone = :normalizedPhone LIMIT 1")
    suspend fun findByNormalizedPhone(normalizedPhone: String): CustomerEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(customer: CustomerEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(customers: List<CustomerEntity>)

    @Update
    suspend fun update(customer: CustomerEntity)

    @Query("DELETE FROM customers WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM customers")
    suspend fun deleteAll()

    @Query("UPDATE customers SET excludedFromBroadcast = :excluded, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setExcluded(id: Long, excluded: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE customers SET isArchived = :archived, archivedAt = :archivedAt, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean, archivedAt: Long?, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE customers SET pendingPhoneConfirmation = 0, updatedAt = :updatedAt WHERE id = :id")
    suspend fun confirmPhone(id: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE customers SET lastMessagedAt = :timestamp, lastMessageStatus = :status, updatedAt = :timestamp WHERE id = :id")
    suspend fun updateMessageStatus(id: Long, timestamp: Long, status: String)
}

@Dao
interface CustomerPhoneHistoryDao {
    @Query("SELECT * FROM customer_phone_history WHERE customerId = :customerId ORDER BY timestamp DESC LIMIT 25")
    fun observeForCustomer(customerId: Long): Flow<List<CustomerPhoneHistoryEntity>>

    @Query("SELECT * FROM customer_phone_history ORDER BY timestamp DESC")
    suspend fun getAllSnapshot(): List<CustomerPhoneHistoryEntity>

    @Insert
    suspend fun insert(entry: CustomerPhoneHistoryEntity): Long

    @Insert
    suspend fun insertAll(entries: List<CustomerPhoneHistoryEntity>)

    @Query("UPDATE customer_phone_history SET confirmed = 1 WHERE customerId = :customerId")
    suspend fun markConfirmedForCustomer(customerId: Long)

    @Query("DELETE FROM customer_phone_history WHERE customerId = :customerId")
    suspend fun deleteForCustomer(customerId: Long)

    @Query("DELETE FROM customer_phone_history")
    suspend fun clearAll()
}

@Dao
interface TemplateDao {
    @Query("SELECT * FROM message_templates ORDER BY isDefault DESC, id ASC")
    fun observeAll(): Flow<List<MessageTemplateEntity>>

    @Query("SELECT * FROM message_templates ORDER BY isDefault DESC, id ASC")
    suspend fun getAllSnapshot(): List<MessageTemplateEntity>

    @Query("SELECT COUNT(*) FROM message_templates")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(template: MessageTemplateEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(templates: List<MessageTemplateEntity>)

    @Update
    suspend fun update(template: MessageTemplateEntity)

    @Query("DELETE FROM message_templates WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM message_templates")
    suspend fun clearAll()

    @Query("UPDATE message_templates SET isDefault = (id = :id)")
    suspend fun setDefault(id: Long)
}

@Dao
interface SendLogDao {
    @Query("SELECT * FROM send_logs ORDER BY timestamp DESC LIMIT 300")
    fun observeRecent(): Flow<List<SendLogEntity>>

    @Query("SELECT * FROM send_logs WHERE customerId = :customerId ORDER BY timestamp DESC LIMIT 50")
    fun observeForCustomer(customerId: Long): Flow<List<SendLogEntity>>

    @Query("SELECT * FROM send_logs ORDER BY timestamp DESC")
    suspend fun getAllSnapshot(): List<SendLogEntity>

    @Insert
    suspend fun insert(log: SendLogEntity): Long

    @Insert
    suspend fun insertAll(logs: List<SendLogEntity>)

    @Query("DELETE FROM send_logs WHERE customerId = :customerId")
    suspend fun deleteForCustomer(customerId: Long)

    @Query("DELETE FROM send_logs")
    suspend fun clearAll()
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM balance_transactions WHERE customerId = :customerId ORDER BY timestamp DESC LIMIT 100")
    fun observeForCustomer(customerId: Long): Flow<List<BalanceTransactionEntity>>

    @Query("SELECT COUNT(*) FROM balance_transactions WHERE customerId = :customerId")
    suspend fun countForCustomer(customerId: Long): Int

    @Query("SELECT * FROM balance_transactions ORDER BY timestamp DESC")
    suspend fun getAllSnapshot(): List<BalanceTransactionEntity>

    @Insert
    suspend fun insert(transaction: BalanceTransactionEntity): Long

    @Insert
    suspend fun insertAll(transactions: List<BalanceTransactionEntity>)

    @Query("DELETE FROM balance_transactions WHERE customerId = :customerId")
    suspend fun deleteForCustomer(customerId: Long)

    @Query("DELETE FROM balance_transactions WHERE timestamp = :timestamp AND type = :type")
    suspend fun deleteForBatch(timestamp: Long, type: String)

    @Query("DELETE FROM balance_transactions")
    suspend fun clearAll()
}

@Dao
interface ImportBatchDao {
    @Query("SELECT * FROM import_batches ORDER BY timestamp DESC LIMIT 40")
    fun observeRecentBatches(): Flow<List<ImportBatchEntity>>

    @Query("SELECT * FROM import_batches ORDER BY timestamp DESC")
    suspend fun getAllBatchesSnapshot(): List<ImportBatchEntity>

    @Query("SELECT * FROM import_batches WHERE isRolledBack = 0 ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestActiveBatch(): ImportBatchEntity?

    @Query("SELECT * FROM import_batches WHERE fileHashSha256 != '' AND fileHashSha256 = :hash AND isRolledBack = 0 ORDER BY timestamp DESC LIMIT 1")
    suspend fun findLatestByFileHash(hash: String): ImportBatchEntity?

    @Query("SELECT * FROM import_batch_changes WHERE batchId = :batchId ORDER BY ABS(deltaAmount) DESC LIMIT 200")
    fun observeChangesForBatch(batchId: Long): Flow<List<ImportBatchChangeEntity>>

    @Query("SELECT * FROM import_batch_changes WHERE batchId = :batchId")
    suspend fun getChangesForBatchSnapshot(batchId: Long): List<ImportBatchChangeEntity>

    @Query("SELECT * FROM import_batch_changes ORDER BY id ASC")
    suspend fun getAllChangesSnapshot(): List<ImportBatchChangeEntity>

    @Insert
    suspend fun insertBatch(batch: ImportBatchEntity): Long

    @Insert
    suspend fun insertAllBatches(batches: List<ImportBatchEntity>)

    @Insert
    suspend fun insertChanges(changes: List<ImportBatchChangeEntity>)

    @Query("UPDATE import_batches SET isRolledBack = 1, rolledBackAt = :rolledBackAt WHERE id = :batchId")
    suspend fun markRolledBack(batchId: Long, rolledBackAt: Long)

    @Query("DELETE FROM import_batch_changes")
    suspend fun clearAllChanges()

    @Query("DELETE FROM import_batches")
    suspend fun clearAllBatches()
}
