package com.trackpense.app

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.util.UUID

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
    val synced: Boolean = false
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

@Dao
interface TrackPenseDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(item: TransactionEntity)

    @Query("SELECT * FROM transactions ORDER BY transactionDate DESC, transactionTime DESC")
    fun observeTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE synced = 0")
    suspend fun pendingTransactions(): List<TransactionEntity>

    @Query("UPDATE transactions SET synced = 1 WHERE transactionId IN (:ids)")
    suspend fun markSynced(ids: List<String>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccount(item: AccountEntity)

    @Query("SELECT * FROM accounts")
    suspend fun allAccounts(): List<AccountEntity>
}

@Database(entities = [TransactionEntity::class, AccountEntity::class], version = 1, exportSchema = false)
abstract class TrackPenseDatabase : RoomDatabase() {
    abstract fun dao(): TrackPenseDao()
    companion object {
        @Volatile private var INSTANCE: TrackPenseDatabase? = null
        fun get(context: Context): TrackPenseDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext, TrackPenseDatabase::class.java, "trackpense.db"
                ).build().also { INSTANCE = it }
            }
    }
}
