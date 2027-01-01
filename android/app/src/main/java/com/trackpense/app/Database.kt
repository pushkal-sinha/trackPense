package com.trackpense.app

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.UUID
import kotlinx.coroutines.flow.Flow



@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey val transactionId: String = UUID.randomUUID().toString(),
    val transactionDate: String,
    val transactionTime: String,
    val createdAt: String,
    val updatedAt: String,
    val transactionType: String,
    val amount: Double,
    val currency: String = "INR",
    val accountId: String = "default",
    val accountName: String = "Cash",
    val category: String = "Other",
    val subcategory: String = "",
    val merchantOrPayee: String = "",
    val paymentMethod: String = "",
    val referenceNumber: String = "",
    val description: String = "",
    val notes: String = "",
    val tags: String = "",
    val isRecurring: Boolean = false,
    val recurrenceRule: String = "",
    val source: String = "manual",
    val syncVersion: Int = 1,
    val synced: Boolean = false,
    val investmentId: String? = null
)

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val accountId: String = "default",
    val accountName: String = "Cash",
    val institution: String = "",
    val accountType: String = "cash",
    val accountNickname: String = "",
    val currency: String = "INR",
    val openingBalance: Double = 0.0,
    val isActive: Boolean = true,
    val createdAt: String,
    val updatedAt: String,
    val notes: String = ""
)

@Entity(tableName = "assets")
data class AssetEntity(
    @PrimaryKey val assetId: String = UUID.randomUUID().toString(),
    val name: String,
    val category: String,
    val purchaseDate: String = "",
    val purchaseValue: Double = 0.0,
    val currentValue: Double = 0.0,
    val ownership: String = "Self",
    val location: String = "",
    val notes: String = "",
    val currency: String = "INR",
    val isArchived: Boolean = false,
    val createdAt: String,
    val updatedAt: String
)

@Entity(tableName = "investments")
data class InvestmentEntity(
    @PrimaryKey val investmentId: String = UUID.randomUUID().toString(),
    val name: String,
    val category: String,
    val platform: String = "",
    val purchaseDate: String = "",
    val initialInvestedAmount: Double = 0.0,
    val currentValue: Double = 0.0,
    val notes: String = "",
    val currency: String = "INR",
    val isArchived: Boolean = false,
    val createdAt: String,
    val updatedAt: String
)

@Entity(tableName = "investment_valuations")
data class InvestmentValuationEntity(
    @PrimaryKey val valuationId: String = UUID.randomUUID().toString(),
    val investmentId: String,
    val asOnDate: String,
    val value: Double,
    val currency: String = "INR",
    val createdAt: String
)

@Entity(tableName = "debt_valuations")
data class DebtValuationEntity(
    @PrimaryKey val valuationId: String = UUID.randomUUID().toString(),
    val debtId: String,
    val asOnDate: String,
    val outstandingAmount: Double,
    val createdAt: String
)

@Entity(tableName = "debts")
data class DebtEntity(
    @PrimaryKey val debtId: String = UUID.randomUUID().toString(),
    val title: String,
    val direction: String,
    val debtType: String = "Other",
    val personOrInstitution: String = "",
    val originalAmount: Double,
    val outstandingAmount: Double,
    val startDate: String,
    val dueDate: String = "",
    val interestRate: Double = 0.0,
    val notes: String = "",
    val currency: String = "INR",
    val isClosed: Boolean = false,
    val createdAt: String,
    val updatedAt: String
)
@Entity(tableName = "deleted_transactions")
data class DeletedTransactionEntity(@PrimaryKey val transactionId: String, val deletedAt: String)

@Entity(tableName = "recurring_transactions")
data class RecurringTransactionEntity(
    @PrimaryKey val recurringId: String = UUID.randomUUID().toString(),
    val transactionType: String,
    val amount: Double,
    val currency: String = "INR",
    val accountId: String = "default",
    val accountName: String = "Cash",
    val targetAccount: String = "",
    val category: String = "Other",
    val notes: String = "",
    val startDate: String,
    val nextDueDate: String,
    val recurrenceDay: Int,
    val recurrenceFrequency: String = "monthly",
    val recurrenceTime: String = "09:00",
    val endDate: String? = null,
    val investmentId: String? = null,
    val investmentName: String = "",
    val isActive: Boolean = true,
    val createdAt: String,
    val updatedAt: String
)

@Entity(tableName = "deleted_accounts")
data class DeletedAccountEntity(@PrimaryKey val accountId: String, val deletedAt: String)

@Entity(tableName = "deleted_investments")
data class DeletedInvestmentEntity(@PrimaryKey val investmentId: String, val deletedAt: String)

@Entity(tableName = "deleted_recurring")
data class DeletedRecurringEntity(@PrimaryKey val recurringId: String, val deletedAt: String)

@Dao
interface TrackPenseDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordDeletedRecurring(item: DeletedRecurringEntity)

    @Query("SELECT recurringId FROM deleted_recurring")
    suspend fun deletedRecurringIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecurringTransaction(item: RecurringTransactionEntity)

    @Query("SELECT * FROM recurring_transactions ORDER BY isActive DESC, nextDueDate")
    fun observeRecurringTransactions(): Flow<List<RecurringTransactionEntity>>

    @Query("SELECT * FROM recurring_transactions ORDER BY nextDueDate")
    suspend fun allRecurringTransactions(): List<RecurringTransactionEntity>

    @Query("DELETE FROM recurring_transactions WHERE recurringId = :id")
    suspend fun deleteRecurringTransaction(id: String)

    @Query("SELECT * FROM transactions WHERE recurrenceRule = :recurringId")
    suspend fun transactionsForRecurrence(recurringId: String): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(item: TransactionEntity)

    @Query("SELECT * FROM transactions ORDER BY transactionDate DESC, transactionTime DESC")
    fun observeTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE synced = 0")
    suspend fun pendingTransactions(): List<TransactionEntity>
    @Query("DELETE FROM transactions WHERE transactionId = :id")
    suspend fun deleteTransaction(id: String)

    @Query("SELECT * FROM transactions WHERE accountId = :accountId OR (transactionType = 'transfer' AND notes LIKE :destinationPattern)")
    suspend fun transactionsForAccount(accountId: String, destinationPattern: String): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordDeletedTransaction(item: DeletedTransactionEntity)

    @Query("SELECT transactionId FROM deleted_transactions")
    suspend fun deletedTransactionIds(): List<String>

    // Re-send the complete local history on manual sync. The sheet uses stable IDs to upsert safely.
    @Query("SELECT * FROM transactions ORDER BY transactionDate, transactionTime")
    suspend fun allTransactions(): List<TransactionEntity>

    @Query("UPDATE transactions SET synced = 1 WHERE transactionId IN (:ids)")
    suspend fun markSynced(ids: List<String>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordDeletedAccount(item: DeletedAccountEntity)

    @Query("SELECT accountId FROM deleted_accounts")
    suspend fun deletedAccountIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccount(item: AccountEntity)

    @Query("SELECT * FROM accounts ORDER BY accountName")
    fun observeAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY accountName")
    suspend fun allAccounts(): List<AccountEntity>
    @Query("DELETE FROM accounts WHERE accountId = :id")
    suspend fun deleteAccount(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAsset(item: AssetEntity)

    @Query("SELECT * FROM assets WHERE isArchived = 0 ORDER BY name")
    fun observeAssets(): Flow<List<AssetEntity>>

    @Query("SELECT * FROM assets ORDER BY name")
    suspend fun allAssets(): List<AssetEntity>

    @Query("UPDATE assets SET isArchived = 1, updatedAt = :stamp WHERE assetId = :id")
    suspend fun archiveAsset(id: String, stamp: String)
    @Query("DELETE FROM assets WHERE assetId = :id")
    suspend fun deleteAsset(id: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvestment(item: InvestmentEntity)
    @Query("SELECT * FROM investments WHERE isArchived = 0 ORDER BY name")
    fun observeInvestments(): Flow<List<InvestmentEntity>>
    @Query("SELECT * FROM investments ORDER BY name")
    suspend fun allInvestments(): List<InvestmentEntity>
    @Query("UPDATE investments SET currentValue = :value, updatedAt = :stamp WHERE investmentId = :id")
    suspend fun updateInvestmentValue(id: String, value: Double, stamp: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvestmentValuation(item: InvestmentValuationEntity)
    @Query("SELECT * FROM investment_valuations ORDER BY asOnDate")
    fun observeInvestmentValuations(): Flow<List<InvestmentValuationEntity>>
    @Query("SELECT * FROM investment_valuations ORDER BY asOnDate")
    suspend fun allInvestmentValuations(): List<InvestmentValuationEntity>
    @Query("UPDATE investments SET isArchived = 1, updatedAt = :stamp WHERE investmentId = :id")
    suspend fun archiveInvestment(id: String, stamp: String)
    @Query("DELETE FROM investments WHERE investmentId = :id")
    suspend fun deleteInvestment(id: String)
    @Query("DELETE FROM investment_valuations WHERE investmentId = :id")
    suspend fun deleteInvestmentValuations(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordDeletedInvestment(item: DeletedInvestmentEntity)

    @Query("SELECT investmentId FROM deleted_investments")
    suspend fun deletedInvestmentIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebt(item: DebtEntity)
    @Query("SELECT * FROM debts WHERE isClosed = 0 ORDER BY dueDate, title")
    fun observeDebts(): Flow<List<DebtEntity>>
    @Query("SELECT * FROM debts ORDER BY dueDate, title")
    suspend fun allDebts(): List<DebtEntity>
    @Query("UPDATE debts SET outstandingAmount = :amount, isClosed = :closed, updatedAt = :stamp WHERE debtId = :id")
    suspend fun updateDebtBalance(id: String, amount: Double, closed: Boolean, stamp: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebtValuation(item: DebtValuationEntity)
    @Query("SELECT * FROM debt_valuations ORDER BY asOnDate")
    fun observeDebtValuations(): Flow<List<DebtValuationEntity>>
    @Query("SELECT * FROM debt_valuations ORDER BY asOnDate")
    suspend fun allDebtValuations(): List<DebtValuationEntity>
    @Query("UPDATE debts SET isClosed = 1, updatedAt = :stamp WHERE debtId = :id")
    suspend fun closeDebt(id: String, stamp: String)
    @Query("DELETE FROM debts WHERE debtId = :id")
    suspend fun deleteDebt(id: String)
}

@Database(
    entities = [TransactionEntity::class, AccountEntity::class, AssetEntity::class, InvestmentEntity::class, DebtEntity::class, InvestmentValuationEntity::class, DebtValuationEntity::class, DeletedTransactionEntity::class, DeletedAccountEntity::class, DeletedInvestmentEntity::class, DeletedRecurringEntity::class, RecurringTransactionEntity::class],
    version = 18,
    exportSchema = false
)
abstract class TrackPenseDatabase : RoomDatabase() {
    abstract fun dao(): TrackPenseDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """CREATE TABLE IF NOT EXISTS assets (
                        assetId TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        category TEXT NOT NULL,
                        purchaseDate TEXT NOT NULL,
                        purchaseValue REAL NOT NULL,
                        currentValue REAL NOT NULL,
                        ownership TEXT NOT NULL,
                        location TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        isArchived INTEGER NOT NULL,
                        createdAt TEXT NOT NULL,
                        updatedAt TEXT NOT NULL
                    )"""
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS investments (investmentId TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, category TEXT NOT NULL, platform TEXT NOT NULL, purchaseDate TEXT NOT NULL, initialInvestedAmount REAL NOT NULL, currentValue REAL NOT NULL, notes TEXT NOT NULL, isArchived INTEGER NOT NULL, createdAt TEXT NOT NULL, updatedAt TEXT NOT NULL)")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS debts (debtId TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, direction TEXT NOT NULL, personOrInstitution TEXT NOT NULL, originalAmount REAL NOT NULL, outstandingAmount REAL NOT NULL, startDate TEXT NOT NULL, dueDate TEXT NOT NULL, interestRate REAL NOT NULL, notes TEXT NOT NULL, isClosed INTEGER NOT NULL, createdAt TEXT NOT NULL, updatedAt TEXT NOT NULL)")
            }
        }
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS investment_valuations (valuationId TEXT NOT NULL PRIMARY KEY, investmentId TEXT NOT NULL, asOnDate TEXT NOT NULL, value REAL NOT NULL, createdAt TEXT NOT NULL)")
                database.execSQL("CREATE TABLE IF NOT EXISTS debt_valuations (valuationId TEXT NOT NULL PRIMARY KEY, debtId TEXT NOT NULL, asOnDate TEXT NOT NULL, outstandingAmount REAL NOT NULL, createdAt TEXT NOT NULL)")
                database.execSQL("INSERT INTO investment_valuations (valuationId, investmentId, asOnDate, value, createdAt) SELECT investmentId || '-initial', investmentId, substr(updatedAt,1,10), currentValue, updatedAt FROM investments")
                database.execSQL("INSERT INTO debt_valuations (valuationId, debtId, asOnDate, outstandingAmount, createdAt) SELECT debtId || '-initial', debtId, substr(updatedAt,1,10), outstandingAmount, updatedAt FROM debts")
            }
        }
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS deleted_transactions (transactionId TEXT NOT NULL PRIMARY KEY, deletedAt TEXT NOT NULL)")
            }
        }
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE debts ADD COLUMN debtType TEXT NOT NULL DEFAULT 'Other'")
            }
        }
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS deleted_accounts (accountId TEXT NOT NULL PRIMARY KEY, deletedAt TEXT NOT NULL)")
            }
        }
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS recurring_transactions (recurringId TEXT NOT NULL PRIMARY KEY, transactionType TEXT NOT NULL, amount REAL NOT NULL, currency TEXT NOT NULL, accountId TEXT NOT NULL, accountName TEXT NOT NULL, targetAccount TEXT NOT NULL, category TEXT NOT NULL, notes TEXT NOT NULL, startDate TEXT NOT NULL, nextDueDate TEXT NOT NULL, recurrenceDay INTEGER NOT NULL, isActive INTEGER NOT NULL, createdAt TEXT NOT NULL, updatedAt TEXT NOT NULL)")
            }
        }
        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS recurring_transactions (recurringId TEXT NOT NULL PRIMARY KEY, transactionType TEXT NOT NULL, amount REAL NOT NULL, currency TEXT NOT NULL, accountId TEXT NOT NULL, accountName TEXT NOT NULL, targetAccount TEXT NOT NULL, category TEXT NOT NULL, notes TEXT NOT NULL, startDate TEXT NOT NULL, nextDueDate TEXT NOT NULL, recurrenceDay INTEGER NOT NULL, isActive INTEGER NOT NULL, createdAt TEXT NOT NULL, updatedAt TEXT NOT NULL)")
            }
        }
        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE transactions ADD COLUMN investmentId TEXT")
            }
        }
        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE assets ADD COLUMN currency TEXT NOT NULL DEFAULT 'INR'")
                database.execSQL("ALTER TABLE investments ADD COLUMN currency TEXT NOT NULL DEFAULT 'INR'")
                database.execSQL("ALTER TABLE debts ADD COLUMN currency TEXT NOT NULL DEFAULT 'INR'")
            }
        }
        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE investment_valuations ADD COLUMN currency TEXT NOT NULL DEFAULT 'INR'")
            }
        }
        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE recurring_transactions ADD COLUMN investmentId TEXT")
                database.execSQL("ALTER TABLE recurring_transactions ADD COLUMN investmentName TEXT NOT NULL DEFAULT ''")
            }
        }
        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS deleted_investments (investmentId TEXT NOT NULL PRIMARY KEY, deletedAt TEXT NOT NULL)")
            }
        }
        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE recurring_transactions ADD COLUMN recurrenceFrequency TEXT NOT NULL DEFAULT 'monthly'")
                database.execSQL("ALTER TABLE recurring_transactions ADD COLUMN recurrenceTime TEXT NOT NULL DEFAULT '09:00'")
            }
        }
        private val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE recurring_transactions ADD COLUMN endDate TEXT")
            }
        }
        private val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS deleted_recurring (recurringId TEXT NOT NULL PRIMARY KEY, deletedAt TEXT NOT NULL)")
            }
        }
        @Volatile
        private var INSTANCE: TrackPenseDatabase? = null

        fun get(context: Context): TrackPenseDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TrackPenseDatabase::class.java,
                    "trackpense.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18).build().also { INSTANCE = it }
            }
    }
}
