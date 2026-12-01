package com.firstlimo.finance.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * كيان حفظ سجل تقفيلات الحسابات (تقفيل حساب فرست ليموزين)
 */
@Entity(tableName = "account_closings")
data class AccountClosingEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val userId: String = "",
    val startTimestamp: Long,
    val endTimestamp: Long,
    val startDateString: String,
    val startTimeString: String,
    val endDateString: String,
    val endTimeString: String,
    val totalCollection: Double,
    val totalExpense: Double,
    val totalCommission: Double,
    val netAmount: Double,
    val transactionCount: Int,
    val startReferenceTitle: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val isSynced: Boolean = false
) {
    fun toMap(): Map<String, Any?> {
        return mapOf(
            "id" to id,
            "userId" to userId,
            "startTimestamp" to startTimestamp,
            "endTimestamp" to endTimestamp,
            "startDateString" to startDateString,
            "startTimeString" to startTimeString,
            "endDateString" to endDateString,
            "endTimeString" to endTimeString,
            "totalCollection" to totalCollection,
            "totalExpense" to totalExpense,
            "totalCommission" to totalCommission,
            "netAmount" to netAmount,
            "transactionCount" to transactionCount,
            "startReferenceTitle" to startReferenceTitle,
            "notes" to notes,
            "createdAt" to createdAt,
            "updatedAt" to updatedAt,
            "isDeleted" to isDeleted
        )
    }

    companion object {
        fun fromMap(map: Map<String, Any?>): AccountClosingEntity {
            return AccountClosingEntity(
                id = map["id"] as? String ?: UUID.randomUUID().toString(),
                userId = map["userId"] as? String ?: "",
                startTimestamp = (map["startTimestamp"] as? Number)?.toLong() ?: 0L,
                endTimestamp = (map["endTimestamp"] as? Number)?.toLong() ?: System.currentTimeMillis(),
                startDateString = map["startDateString"] as? String ?: "",
                startTimeString = map["startTimeString"] as? String ?: "",
                endDateString = map["endDateString"] as? String ?: "",
                endTimeString = map["endTimeString"] as? String ?: "",
                totalCollection = (map["totalCollection"] as? Number)?.toDouble() ?: 0.0,
                totalExpense = (map["totalExpense"] as? Number)?.toDouble() ?: 0.0,
                totalCommission = (map["totalCommission"] as? Number)?.toDouble() ?: 0.0,
                netAmount = (map["netAmount"] as? Number)?.toDouble() ?: 0.0,
                transactionCount = (map["transactionCount"] as? Number)?.toInt() ?: 0,
                startReferenceTitle = map["startReferenceTitle"] as? String ?: "",
                notes = map["notes"] as? String ?: "",
                createdAt = (map["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis(),
                updatedAt = (map["updatedAt"] as? Number)?.toLong() ?: System.currentTimeMillis(),
                isDeleted = map["isDeleted"] as? Boolean ?: false,
                isSynced = true
            )
        }
    }
}
