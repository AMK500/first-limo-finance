package com.firstlimo.finance.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * كيان حفظ الأرصدة المرحّلة لدفتر النقدية عند حذف سجل المعاملات دون حذف الناتج النهائي
 */
@Entity(tableName = "cash_carry_over")
data class CashCarryOverEntity(
    @PrimaryKey
    val userId: String,
    val collectionOffset: Double = 0.0,
    val expenseOffset: Double = 0.0,
    val commissionOffset: Double = 0.0,
    val personalDepositOffset: Double = 0.0,
    val personalExpenseOffset: Double = 0.0,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun hasNonZeroValues(): Boolean {
        return collectionOffset != 0.0 ||
            expenseOffset != 0.0 ||
            commissionOffset != 0.0 ||
            personalDepositOffset != 0.0 ||
            personalExpenseOffset != 0.0
    }

    fun hasNonZeroLimoValues(): Boolean {
        return collectionOffset != 0.0 || expenseOffset != 0.0 || commissionOffset != 0.0
    }

    fun toMap(): Map<String, Any?> {
        return mapOf(
            "userId" to userId,
            "collectionOffset" to collectionOffset,
            "expenseOffset" to expenseOffset,
            "commissionOffset" to commissionOffset,
            "personalDepositOffset" to personalDepositOffset,
            "personalExpenseOffset" to personalExpenseOffset,
            "updatedAt" to updatedAt
        )
    }

    companion object {
        fun fromMap(userId: String, map: Map<String, Any?>): CashCarryOverEntity {
            return CashCarryOverEntity(
                userId = map["userId"] as? String ?: userId,
                collectionOffset = (map["collectionOffset"] as? Number)?.toDouble() ?: 0.0,
                expenseOffset = (map["expenseOffset"] as? Number)?.toDouble() ?: 0.0,
                commissionOffset = (map["commissionOffset"] as? Number)?.toDouble() ?: 0.0,
                personalDepositOffset = (map["personalDepositOffset"] as? Number)?.toDouble() ?: 0.0,
                personalExpenseOffset = (map["personalExpenseOffset"] as? Number)?.toDouble() ?: 0.0,
                updatedAt = (map["updatedAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
            )
        }
    }
}
