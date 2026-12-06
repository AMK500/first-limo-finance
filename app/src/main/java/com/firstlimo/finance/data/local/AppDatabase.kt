package com.firstlimo.finance.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TransactionEntity::class,
        CustomerEntity::class,
        DebtTransactionEntity::class,
        AccountClosingEntity::class,
        CashCarryOverEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun customerDao(): CustomerDao
    abstract fun accountClosingDao(): AccountClosingDao
    abstract fun cashCarryOverDao(): CashCarryOverDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `customers` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `userId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `phone` TEXT,
                        `address` TEXT,
                        `notes` TEXT,
                        `isSystem` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `debt_transactions` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `userId` TEXT NOT NULL,
                        `customerId` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `dateString` TEXT NOT NULL,
                        `timeString` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `receiptImagePath` TEXT,
                        `linkedFinancialTransactionId` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE `debt_transactions` ADD COLUMN `dueDateString` TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE `customers` ADD COLUMN `isPinned` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE `transactions` ADD COLUMN `isSettled` INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE `transactions` ADD COLUMN `settlementId` TEXT DEFAULT NULL")
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `account_closings` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `userId` TEXT NOT NULL,
                        `startTimestamp` INTEGER NOT NULL,
                        `endTimestamp` INTEGER NOT NULL,
                        `startDateString` TEXT NOT NULL,
                        `startTimeString` TEXT NOT NULL,
                        `endDateString` TEXT NOT NULL,
                        `endTimeString` TEXT NOT NULL,
                        `totalCollection` REAL NOT NULL,
                        `totalExpense` REAL NOT NULL,
                        `totalCommission` REAL NOT NULL,
                        `netAmount` REAL NOT NULL,
                        `transactionCount` INTEGER NOT NULL,
                        `startReferenceTitle` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        `isSynced` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE `customers` ADD COLUMN `category` TEXT NOT NULL DEFAULT 'CUSTOMER'")
                database.execSQL("ALTER TABLE `customers` ADD COLUMN `carriedOverBalance` REAL NOT NULL DEFAULT 0.0")
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cash_carry_over` (
                        `userId` TEXT NOT NULL PRIMARY KEY,
                        `collectionOffset` REAL NOT NULL,
                        `expenseOffset` REAL NOT NULL,
                        `commissionOffset` REAL NOT NULL,
                        `personalDepositOffset` REAL NOT NULL,
                        `personalExpenseOffset` REAL NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "first_limo_finance.db"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
