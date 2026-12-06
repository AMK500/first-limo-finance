package com.firstlimo.finance.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CashCarryOverDao {

    @Query("SELECT * FROM cash_carry_over WHERE userId = :userId LIMIT 1")
    fun getCarryOverFlow(userId: String): Flow<CashCarryOverEntity?>

    @Query("SELECT * FROM cash_carry_over WHERE userId = :userId LIMIT 1")
    suspend fun getCarryOver(userId: String): CashCarryOverEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCarryOver(carryOver: CashCarryOverEntity)

    @Query("UPDATE cash_carry_over SET userId = :newUserId WHERE userId != :newUserId")
    suspend fun migrateCarryOverToUser(newUserId: String): Int
}
