package com.firstlimo.finance.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountClosingDao {

    @Query("SELECT * FROM account_closings WHERE userId = :userId AND isDeleted = 0 ORDER BY endTimestamp DESC")
    fun getAllClosings(userId: String): Flow<List<AccountClosingEntity>>

    @Query("SELECT * FROM account_closings WHERE userId = :userId AND isDeleted = 0 ORDER BY endTimestamp DESC")
    suspend fun getClosingsListForUser(userId: String): List<AccountClosingEntity>

    @Query("SELECT * FROM account_closings WHERE isSynced = 0")
    suspend fun getUnsyncedClosings(): List<AccountClosingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClosing(closing: AccountClosingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(closings: List<AccountClosingEntity>)

    @Query("UPDATE account_closings SET isSynced = 1 WHERE id = :id")
    suspend fun markAsSynced(id: String)

    @Query("UPDATE account_closings SET userId = :newUserId, isSynced = 0 WHERE userId != :newUserId")
    suspend fun migrateClosingsToUser(newUserId: String): Int
}
