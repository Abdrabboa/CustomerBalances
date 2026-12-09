package com.rasid.balances.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CustomerEntity::class,
        CustomerPhoneHistoryEntity::class,
        MessageTemplateEntity::class,
        SendLogEntity::class,
        BalanceTransactionEntity::class,
        ImportBatchEntity::class,
        ImportBatchChangeEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun customerDao(): CustomerDao
    abstract fun phoneHistoryDao(): CustomerPhoneHistoryDao
    abstract fun templateDao(): TemplateDao
    abstract fun sendLogDao(): SendLogDao
    abstract fun transactionDao(): TransactionDao
    abstract fun importBatchDao(): ImportBatchDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `import_batches` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `sourceLabel` TEXT NOT NULL,
                        `currency` TEXT NOT NULL,
                        `totalInFile` INTEGER NOT NULL,
                        `insertedCount` INTEGER NOT NULL,
                        `updatedCount` INTEGER NOT NULL,
                        `phonesAddedCount` INTEGER NOT NULL,
                        `skippedCount` INTEGER NOT NULL,
                        `totalReceivable` REAL NOT NULL,
                        `totalPayable` REAL NOT NULL,
                        `deltaReceivable` REAL NOT NULL,
                        `deltaPayable` REAL NOT NULL,
                        `increasedCount` INTEGER NOT NULL,
                        `decreasedCount` INTEGER NOT NULL,
                        `timestamp` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_import_batches_timestamp` ON `import_batches` (`timestamp`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `import_batch_changes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `batchId` INTEGER NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `changeType` TEXT NOT NULL,
                        `previousBalance` REAL NOT NULL,
                        `newBalance` REAL NOT NULL,
                        `deltaAmount` REAL NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_import_batch_changes_batchId` ON `import_batch_changes` (`batchId`)")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `customers` ADD COLUMN `debitBalance` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `customers` ADD COLUMN `creditBalance` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `customers` ADD COLUMN `previousPhone` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `customers` ADD COLUMN `phoneChangedAt` INTEGER")
                db.execSQL("ALTER TABLE `customers` ADD COLUMN `pendingPhoneConfirmation` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `customers` ADD COLUMN `isArchived` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `customers` ADD COLUMN `archivedAt` INTEGER")
                db.execSQL(
                    """
                    UPDATE `customers`
                    SET `debitBalance` = CASE WHEN `balance` > 0 THEN `balance` ELSE 0.0 END,
                        `creditBalance` = CASE WHEN `balance` < 0 THEN -`balance` ELSE 0.0 END
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customers_isArchived` ON `customers` (`isArchived`)")

                db.execSQL("ALTER TABLE `message_templates` ADD COLUMN `targetDirection` TEXT NOT NULL DEFAULT 'BOTH'")

                db.execSQL("ALTER TABLE `import_batches` ADD COLUMN `fileHashSha256` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `import_batches` ADD COLUMN `isRolledBack` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `import_batches` ADD COLUMN `rolledBackAt` INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_import_batches_fileHashSha256` ON `import_batches` (`fileHashSha256`)")

                db.execSQL("ALTER TABLE `import_batch_changes` ADD COLUMN `targetCustomerId` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `import_batch_changes` ADD COLUMN `prevDebitBalance` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `import_batch_changes` ADD COLUMN `prevCreditBalance` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `import_batch_changes` ADD COLUMN `prevArrearsAmount` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `import_batch_changes` ADD COLUMN `prevCurrentDebtAmount` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `import_batch_changes` ADD COLUMN `prevPhone` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `import_batch_changes` ADD COLUMN `prevNormalizedPhone` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `import_batch_changes` ADD COLUMN `prevPreviousPhone` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `import_batch_changes` ADD COLUMN `prevNotes` TEXT NOT NULL DEFAULT ''")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `customer_phone_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `customerId` INTEGER NOT NULL,
                        `oldPhone` TEXT NOT NULL,
                        `newPhone` TEXT NOT NULL,
                        `sourceLabel` TEXT NOT NULL,
                        `confirmed` INTEGER NOT NULL,
                        `timestamp` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_phone_history_customerId` ON `customer_phone_history` (`customerId`)")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Allow multiple distinct customers sharing the same normalized name when phones differ
                db.execSQL("DROP INDEX IF EXISTS `index_customers_normalizedName`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customers_normalizedName` ON `customers` (`normalizedName`)")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "rasid_balances.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
