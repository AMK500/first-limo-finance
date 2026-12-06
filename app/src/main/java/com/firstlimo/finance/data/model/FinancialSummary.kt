package com.firstlimo.finance.data.model

import com.firstlimo.finance.data.local.CashCarryOverEntity

/**
 * الملخص المالي الإجمالي لكافة الحسابات
 */
data class FinancialSummary(
    val totalCollection: Double = 0.0,      // إجمالي التحصيل
    val totalExpense: Double = 0.0,         // إجمالي المصاريف
    val totalCommission: Double = 0.0,      // إجمالي الكوميسيون
    val netLimoBalance: Double = 0.0,       // صافي حساب فرست ليموزين
    val totalPersonalCash: Double = 0.0,    // إجمالي النقدية الشخصية
    val totalOverallLiquidity: Double = 0.0 // إجمالي الأموال في الحسابين معاً
) {
    companion object {
        /**
         * حساب الملخص المالي بناءً على القواعد والمعادلات المطلوبة:
         * 1. رصيد فرست ليموزين = التحصيل - المصاريف - الكوميسيون
         * 2. رصيد النقدية الشخصية = الكوميسيون + إيداعات شخصية - مصاريف شخصية
         * 3. إجمالي الحسابين = رصيد فرست ليموزين + النقدية الشخصية
         */
        fun calculate(
            transactions: List<FinancialTransaction>,
            carryOver: CashCarryOverEntity? = null
        ): FinancialSummary {
            val activeTransactions = transactions.filter { !it.isDeleted }

            var collections = carryOver?.collectionOffset ?: 0.0
            var expenses = carryOver?.expenseOffset ?: 0.0
            var commissions = carryOver?.commissionOffset ?: 0.0
            var allCommissions = carryOver?.commissionOffset ?: 0.0
            var personalDeposits = carryOver?.personalDepositOffset ?: 0.0
            var personalExpenses = carryOver?.personalExpenseOffset ?: 0.0

            for (tx in activeTransactions) {
                when (tx.type) {
                    TransactionType.COLLECTION -> if (!tx.isSettled) collections += tx.amount
                    TransactionType.EXPENSE -> if (!tx.isSettled) expenses += tx.amount
                    TransactionType.COMMISSION -> {
                        allCommissions += tx.amount
                        if (!tx.isSettled) commissions += tx.amount
                    }
                    TransactionType.PERSONAL_DEPOSIT -> personalDeposits += tx.amount
                    TransactionType.PERSONAL_EXPENSE -> personalExpenses += tx.amount
                }
            }

            // صافي فرست ليموزين للدورة المفتوحة الحالية: التحصيل - المصاريف - الكوميسيون
            val netLimo = collections - expenses - commissions

            // إجمالي النقدية الشخصية: كافة الكوميسيون المكتسب + الإيداعات الشخصية - المصاريف الشخصية
            val personalCash = allCommissions + personalDeposits - personalExpenses

            // إجمالي السيولة في الحسابين معاً
            val totalLiquidity = netLimo + personalCash

            return FinancialSummary(
                totalCollection = collections,
                totalExpense = expenses,
                totalCommission = commissions,
                netLimoBalance = netLimo,
                totalPersonalCash = personalCash,
                totalOverallLiquidity = totalLiquidity
            )
        }
    }
}
