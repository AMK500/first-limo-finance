package com.firstlimo.finance.data.model

/**
 * بيانات تقرير تقفيل حساب فرست ليموزين لفترة زمنية محددة
 */
data class ClosingReportData(
    val startTimestamp: Long,
    val endTimestamp: Long,
    val startDateString: String,
    val startTimeString: String,
    val endDateString: String,
    val endTimeString: String,
    val startReferenceTitle: String,
    val totalCollection: Double,
    val totalExpense: Double,
    val totalCommission: Double,
    val netAmount: Double,
    val includedTransactions: List<FinancialTransaction>,
    val isAlreadyClosed: Boolean = false,
    val existingClosingId: String? = null
)
