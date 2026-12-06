package com.firstlimo.finance.data.repository

import android.content.Context
import com.firstlimo.finance.data.local.AccountClosingDao
import com.firstlimo.finance.data.local.AccountClosingEntity
import com.firstlimo.finance.data.local.CashCarryOverDao
import com.firstlimo.finance.data.local.CashCarryOverEntity
import com.firstlimo.finance.data.local.CustomerDao
import com.firstlimo.finance.data.local.DebtTransactionEntity
import com.firstlimo.finance.data.local.DebtType
import com.firstlimo.finance.data.local.TransactionDao
import com.firstlimo.finance.data.local.TransactionEntity
import com.firstlimo.finance.data.model.FinancialSummary
import com.firstlimo.finance.data.model.FinancialTransaction
import com.firstlimo.finance.data.model.TransactionType
import com.firstlimo.finance.data.remote.FirestoreSyncService
import com.firstlimo.finance.utils.BackupManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.util.UUID

class FinancialRepository(
    private val transactionDao: TransactionDao,
    private val firestoreSyncService: FirestoreSyncService,
    private val context: Context? = null,
    private val customerDao: CustomerDao? = null,
    private val accountClosingDao: AccountClosingDao? = null,
    private val cashCarryOverDao: CashCarryOverDao? = null
) {

    /**
     * جلب كافة المعاملات المحلية للمستخدم
     */
    fun getTransactions(userId: String): Flow<List<FinancialTransaction>> {
        return transactionDao.getAllTransactions(userId).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    fun getCashCarryOver(userId: String): Flow<CashCarryOverEntity?> {
        return cashCarryOverDao?.getCarryOverFlow(userId) ?: flowOf(null)
    }

    /**
     * جلب الملخص المالي المحسوب لحظياً شاملاً الأرصدة المرحّلة
     */
    fun getFinancialSummary(userId: String): Flow<FinancialSummary> {
        return combine(
            getTransactions(userId),
            getCashCarryOver(userId)
        ) { transactions, carryOver ->
            FinancialSummary.calculate(transactions, carryOver)
        }
    }

    /**
     * إضافة أو تعديل عملية مالية (Offline-First)
     * يتم حفظها محلياً فوراً ثم عمل نسخة احتياطية فورية على الذاكرة الخارجية لمنع فقدانها نهائياً
     */
    suspend fun saveTransaction(transaction: FinancialTransaction) {
        val entity = TransactionEntity.fromDomain(transaction.copy(isSynced = false))
        transactionDao.insertTransaction(entity)

        // الربط التلقائي بدفتر ديون فرست ليموزين (التحصيل والمصاريف والكوميسيون)
        if (customerDao != null && (
                transaction.type == TransactionType.COLLECTION ||
                    transaction.type == TransactionType.EXPENSE ||
                    transaction.type == TransactionType.COMMISSION
                )
        ) {
            try {
                val sysCustomer = customerDao.getSystemCustomer(transaction.userId)
                if (sysCustomer != null) {
                    val existingDebt = customerDao.getDebtTransactionByLinkedId(transaction.id)
                    val debtType = if (transaction.type == TransactionType.COLLECTION) {
                        DebtType.TOOK.name
                    } else {
                        DebtType.GAVE.name // المصاريف والكوميسيون تخصم من حساب فرست ليموزين
                    }
                    val debtNotes = if (transaction.type == TransactionType.COMMISSION) {
                        when {
                            transaction.notes.isBlank() -> "كوميسيون"
                            transaction.notes.startsWith("كوميسيون") -> transaction.notes
                            else -> "كوميسيون: ${transaction.notes}"
                        }
                    } else {
                        transaction.notes
                    }
                    val debtEntity = DebtTransactionEntity(
                        id = existingDebt?.id ?: UUID.randomUUID().toString(),
                        userId = transaction.userId,
                        customerId = sysCustomer.id,
                        type = debtType,
                        amount = transaction.amount,
                        dateString = transaction.dateString,
                        timeString = transaction.timeString,
                        notes = debtNotes,
                        receiptImagePath = transaction.receiptImagePath,
                        linkedFinancialTransactionId = transaction.id,
                        createdAt = transaction.createdAt,
                        updatedAt = System.currentTimeMillis(),
                        isDeleted = false
                    )
                    customerDao.insertDebtTransaction(debtEntity)
                    try {
                        firestoreSyncService.uploadDebtTransaction(transaction.userId, debtEntity)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // حفظ نسخة احتياطية فورية على ذاكرة الهاتف العامة
        autoSaveWithClosings(transaction.userId)

        try {
            firestoreSyncService.uploadTransaction(transaction.userId, transaction)
            transactionDao.markAsSynced(transaction.id)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * حذف عملية (Soft Delete محلياً وسحابياً وحفظ نسخة احتياطية)
     */
    suspend fun deleteTransaction(transaction: FinancialTransaction) {
        val now = System.currentTimeMillis()
        transactionDao.softDeleteTransaction(transaction.id, now)

        var linkedDebtToDelete: DebtTransactionEntity? = null
        if (customerDao != null) {
            try {
                linkedDebtToDelete = customerDao.getDebtTransactionByLinkedId(transaction.id)
                customerDao.softDeleteByLinkedId(transaction.id, now)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        autoSaveWithClosings(transaction.userId)

        try {
            firestoreSyncService.uploadTransaction(
                transaction.userId,
                transaction.copy(isDeleted = true, updatedAt = now)
            )
            transactionDao.markAsSynced(transaction.id)
            if (linkedDebtToDelete != null) {
                firestoreSyncService.uploadDebtTransaction(
                    transaction.userId,
                    linkedDebtToDelete.copy(isDeleted = true, updatedAt = now)
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * جلب سجل تقفيلات الحسابات السابقة للمستخدم
     */
    fun getClosings(userId: String): Flow<List<AccountClosingEntity>> {
        return accountClosingDao?.getAllClosings(userId) ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }

    /**
     * تنفيذ تقفيل الحساب وتصفير عدادات فرست ليموزين للدورة الحالية
     */
    suspend fun closeAccountAndResetCounters(closing: AccountClosingEntity) {
        val now = System.currentTimeMillis()
        val finalClosing = closing.copy(
            createdAt = now,
            updatedAt = now,
            isSynced = false
        )

        // 1. حفظ سجل التقفيلة محلياً في قاعدة البيانات
        accountClosingDao?.insertClosing(finalClosing)

        // 2. جلب العمليات المفتوحة لفرست ليموزين حتى وقت التقفيل لتحديدها كمقفلة وتحديث السحابة
        val unsettledToSync = transactionDao.getUnsettledLimoTransactionsUpTo(closing.userId, closing.endTimestamp)
        transactionDao.markLimoTransactionsSettledUpTo(
            userId = closing.userId,
            endTimestamp = closing.endTimestamp,
            settlementId = finalClosing.id,
            updatedAt = now
        )

        // تصفير أي أرصدة مرحلة خاصة بفرست ليموزين ضمن نفس التقفيلة
        val currentCarry = cashCarryOverDao?.getCarryOver(closing.userId)
        if (currentCarry != null && currentCarry.hasNonZeroLimoValues()) {
            val clearedLimoCarry = currentCarry.copy(
                collectionOffset = 0.0,
                expenseOffset = 0.0,
                commissionOffset = 0.0,
                updatedAt = now
            )
            cashCarryOverDao?.upsertCarryOver(clearedLimoCarry)
            try {
                firestoreSyncService.uploadCashCarryOver(closing.userId, clearedLimoCarry)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // 3. حفظ نسخة احتياطية فورية على الهاتف
        autoSaveWithClosings(closing.userId)

        // 4. المزامنة الفورية مع السحابة
        try {
            firestoreSyncService.uploadClosing(closing.userId, finalClosing)
            accountClosingDao?.markAsSynced(finalClosing.id)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        if (unsettledToSync.isNotEmpty()) {
            try {
                val updatedDomains = unsettledToSync.map {
                    it.toDomain().copy(
                        isSettled = true,
                        settlementId = finalClosing.id,
                        updatedAt = now
                    )
                }
                firestoreSyncService.uploadBatchTransactions(closing.userId, updatedDomains)
                for (tx in unsettledToSync) {
                    transactionDao.markAsSynced(tx.id)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private suspend fun autoSaveWithClosings(userId: String) {
        if (context == null) return
        try {
            val all = transactionDao.getAllTransactions(userId).firstOrNull()?.map { it.toDomain() } ?: emptyList()
            val closings = accountClosingDao?.getClosingsListForUser(userId) ?: emptyList()
            BackupManager.autoSaveBackup(
                context = context,
                transactions = all,
                phoneNumber = userId,
                accountClosings = closings
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * حفظ نسخة احتياطية فورية عند تعديل العمليات
     */
    suspend fun restoreTransactionsFromBackup(transactions: List<FinancialTransaction>, closings: List<AccountClosingEntity> = emptyList()) {
        if (transactions.isNotEmpty()) {
            val entities = transactions.map { TransactionEntity.fromDomain(it) }
            transactionDao.insertAll(entities)
        }
        if (closings.isNotEmpty()) {
            accountClosingDao?.insertAll(closings)
        }
    }

    /**
     * جلب كافة المعاملات المالية والتقفيلات من سحابة Firebase فوراً
     */
    suspend fun syncFromCloud(userId: String) {
        if (userId.isBlank()) return
        try {
            val remoteTransactions = firestoreSyncService.fetchAllTransactions(userId)
            if (remoteTransactions.isNotEmpty()) {
                syncRemoteTransactionsToLocal(remoteTransactions)
            }
            val remoteClosings = firestoreSyncService.fetchAllClosings(userId)
            if (remoteClosings.isNotEmpty()) {
                accountClosingDao?.insertAll(remoteClosings)
            }
            val remoteCarry = firestoreSyncService.fetchCashCarryOver(userId)
            if (remoteCarry != null) {
                cashCarryOverDao?.upsertCarryOver(remoteCarry)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * حذف سجل المعاملات في دفتر النقدية مع الإبقاء على الناتج النهائي أو تصفيره بالكامل
     */
    suspend fun clearCashHistory(
        userId: String,
        transactionsToClear: List<FinancialTransaction>,
        newCarryOver: CashCarryOverEntity
    ) {
        val now = System.currentTimeMillis()
        val linkedDebtsToDelete = mutableListOf<DebtTransactionEntity>()
        if (customerDao != null) {
            for (tx in transactionsToClear) {
                val linkedDebt = customerDao.getDebtTransactionByLinkedId(tx.id)
                if (linkedDebt != null) {
                    linkedDebtsToDelete.add(linkedDebt.copy(isDeleted = true, updatedAt = now))
                }
                customerDao.softDeleteByLinkedId(tx.id, now)
            }
            // تنظيف أي معاملات مربوطة أخرى داخل حساب فرست ليموزين لتتطابق تماماً مع دفتر النقدية
            val sysCustomer = customerDao.getSystemCustomer(userId)
            if (sysCustomer != null) {
                val remainingSysTxs = customerDao.getDebtTransactionsForCustomerList(sysCustomer.id)
                for (d in remainingSysTxs) {
                    if (!d.linkedFinancialTransactionId.isNullOrBlank()) {
                        linkedDebtsToDelete.add(d.copy(isDeleted = true, updatedAt = now))
                        customerDao.softDeleteDebtTransaction(d.id, now)
                    }
                }
                if (!newCarryOver.hasNonZeroLimoValues()) {
                    customerDao.updateCarriedOverBalance(sysCustomer.id, 0.0, now)
                }
            }
        }

        transactionDao.softDeleteAllForUser(userId, now)
        cashCarryOverDao?.upsertCarryOver(newCarryOver.copy(updatedAt = now))

        autoSaveWithClosings(userId)

        try {
            firestoreSyncService.uploadCashCarryOver(userId, newCarryOver.copy(updatedAt = now))
            if (transactionsToClear.isNotEmpty()) {
                val deletedList = transactionsToClear.map { it.copy(isDeleted = true, updatedAt = now) }
                firestoreSyncService.uploadBatchTransactions(userId, deletedList)
                for (tx in deletedList) {
                    transactionDao.markAsSynced(tx.id)
                }
            }
            if (linkedDebtsToDelete.isNotEmpty()) {
                firestoreSyncService.uploadBatchDebtTransactions(userId, linkedDebtsToDelete.distinctBy { it.id })
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * حذف معاملات الحركة النقدية فقط (إيداع/مصروف شخصي) بدون المساس بباقي المعاملات
     */
    suspend fun clearPersonalCashHistory(
        userId: String,
        personalTxsToClear: List<FinancialTransaction>,
        newCarryOver: CashCarryOverEntity
    ) {
        val now = System.currentTimeMillis()
        transactionDao.softDeletePersonalCashForUser(userId, now)
        cashCarryOverDao?.upsertCarryOver(newCarryOver.copy(updatedAt = now))

        autoSaveWithClosings(userId)

        try {
            firestoreSyncService.uploadCashCarryOver(userId, newCarryOver.copy(updatedAt = now))
            if (personalTxsToClear.isNotEmpty()) {
                val deletedList = personalTxsToClear.map { it.copy(isDeleted = true, updatedAt = now) }
                firestoreSyncService.uploadBatchTransactions(userId, deletedList)
                for (tx in deletedList) {
                    transactionDao.markAsSynced(tx.id)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * التراجع عن آخر حذف في دفتر النقدية
     */
    suspend fun restoreCashAfterUndo(
        userId: String,
        previousCarryOver: CashCarryOverEntity,
        deletedTransactions: List<FinancialTransaction>
    ) {
        val now = System.currentTimeMillis()
        cashCarryOverDao?.upsertCarryOver(previousCarryOver.copy(updatedAt = now))

        val restoredList = deletedTransactions.map { it.copy(isDeleted = false, updatedAt = now, isSynced = false) }
        if (restoredList.isNotEmpty()) {
            transactionDao.insertAll(restoredList.map { TransactionEntity.fromDomain(it) })
            for (tx in restoredList) {
                val linkedDebt = customerDao?.getDebtTransactionByLinkedId(tx.id)
                if (linkedDebt == null && (
                        tx.type == TransactionType.COLLECTION ||
                            tx.type == TransactionType.EXPENSE ||
                            tx.type == TransactionType.COMMISSION
                        )
                ) {
                    // التأكد من عدم ضياع الربط مع فرست ليموزين عند الاسترجاع
                    saveTransaction(tx)
                }
            }
        }

        autoSaveWithClosings(userId)

        try {
            firestoreSyncService.uploadCashCarryOver(userId, previousCarryOver.copy(updatedAt = now))
            if (restoredList.isNotEmpty()) {
                firestoreSyncService.uploadBatchTransactions(userId, restoredList)
                for (tx in restoredList) {
                    transactionDao.markAsSynced(tx.id)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * مزامنة التقفيلات الواردة من السحابة مع قاعدة البيانات المحلية
     */
    suspend fun syncRemoteClosingsToLocal(remoteClosings: List<AccountClosingEntity>) {
        if (remoteClosings.isEmpty()) return
        accountClosingDao?.insertAll(remoteClosings.map { it.copy(isSynced = true) })
    }

    /**
     * مزامنة السجلات القادمة من السحابة وحفظها في قاعدة البيانات المحلية
     */
    suspend fun syncRemoteTransactionsToLocal(remoteTransactions: List<FinancialTransaction>) {
        if (remoteTransactions.isEmpty()) return
        val entities = remoteTransactions.map { TransactionEntity.fromDomain(it.copy(isSynced = true)) }
        transactionDao.insertAll(entities)

        if (context != null && remoteTransactions.isNotEmpty()) {
            val userId = remoteTransactions.first().userId
            autoSaveWithClosings(userId)
        }
    }

    /**
     * رفع كافة المعاملات والتقفيلات المعلقة التي تم إنشاؤها بدون إنترنت
     */
    suspend fun pushUnsyncedTransactionsToRemote(userId: String) {
        val unsyncedEntities = transactionDao.getUnsyncedTransactions()
        if (unsyncedEntities.isNotEmpty()) {
            val domainList = unsyncedEntities.map { it.toDomain() }
            firestoreSyncService.uploadBatchTransactions(userId, domainList)
            for (item in unsyncedEntities) {
                transactionDao.markAsSynced(item.id)
            }
        }

        val unsyncedClosings = accountClosingDao?.getUnsyncedClosings() ?: emptyList()
        if (unsyncedClosings.isNotEmpty()) {
            firestoreSyncService.uploadBatchClosings(userId, unsyncedClosings)
            for (c in unsyncedClosings) {
                accountClosingDao?.markAsSynced(c.id)
            }
        }
    }

    /**
     * ترحيل كافة العمليات المالية والتقفيلات المسجلة محلياً أو بحساب سابق إلى حساب Google الجديد
     */
    suspend fun migrateLocalDataToUser(newUserId: String) {
        if (newUserId.isBlank()) return
        try {
            transactionDao.migrateTransactionsToUser(newUserId)
            accountClosingDao?.migrateClosingsToUser(newUserId)
            cashCarryOverDao?.migrateCarryOverToUser(newUserId)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
