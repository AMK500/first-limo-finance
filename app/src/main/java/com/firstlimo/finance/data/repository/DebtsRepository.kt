package com.firstlimo.finance.data.repository

import android.content.Context
import com.firstlimo.finance.data.local.*
import com.firstlimo.finance.data.model.CustomerWithBalance
import com.firstlimo.finance.data.model.DebtsSummary
import com.firstlimo.finance.data.model.FinancialSummary
import com.firstlimo.finance.data.model.FinancialTransaction
import com.firstlimo.finance.data.model.TransactionType
import com.firstlimo.finance.data.remote.FirestoreSyncService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.util.UUID

class DebtsRepository(
    private val customerDao: CustomerDao,
    private val transactionDao: TransactionDao,
    private val context: Context? = null,
    private val syncService: FirestoreSyncService = FirestoreSyncService(),
    private val cashCarryOverDao: CashCarryOverDao? = null
) {
    companion object {
        const val SYSTEM_CUSTOMER_NAME = "فرست ليموزين 🚖"
    }

    /**
     * التأكد من وجود العميل الأساسي "فرست ليموزين" (داخل قسم العملاء)
     */
    suspend fun ensureSystemCustomerExists(userId: String): CustomerEntity {
        val existing = customerDao.getSystemCustomer(userId)
        if (existing != null) {
            if (existing.category != CustomerCategory.CUSTOMER) {
                val fixed = existing.copy(category = CustomerCategory.CUSTOMER, updatedAt = System.currentTimeMillis())
                customerDao.insertCustomer(fixed)
                return fixed
            }
            return existing
        }

        val systemCustomer = CustomerEntity(
            id = "sys_first_limo_$userId",
            userId = userId,
            name = SYSTEM_CUSTOMER_NAME,
            phone = null,
            address = "الشركة الرئيسية",
            notes = "حساب الشركة المالي المربوط بالمالية والمصاريف تلقائياً",
            isSystem = true,
            category = CustomerCategory.CUSTOMER
        )
        customerDao.insertCustomer(systemCustomer)
        return systemCustomer
    }

    /**
     * مزامنة معاملات الكوميسيون القديمة غير المربوطة، وتنظيف أي معاملات مربوطة بمحذوف في دفتر النقدية
     */
    suspend fun backfillSystemCommissions(userId: String) {
        if (userId.isBlank()) return
        try {
            val sysCustomer = ensureSystemCustomerExists(userId)
            val now = System.currentTimeMillis()

            // 1. تنظيف أي معاملة في فرست ليموزين مربوطة بمعاملة مالية تم حذفها من دفتر النقدية
            val sysDebts = customerDao.getDebtTransactionsForCustomerList(sysCustomer.id)
            val orphanedDebts = mutableListOf<DebtTransactionEntity>()
            for (d in sysDebts) {
                val linkedId = d.linkedFinancialTransactionId
                if (!linkedId.isNullOrBlank()) {
                    val linkedFin = transactionDao.getTransactionById(linkedId)
                    if (linkedFin == null || linkedFin.isDeleted) {
                        customerDao.softDeleteDebtTransaction(d.id, now)
                        orphanedDebts.add(d.copy(isDeleted = true, updatedAt = now))
                    }
                }
            }
            if (orphanedDebts.isNotEmpty()) {
                try {
                    syncService.uploadBatchDebtTransactions(userId, orphanedDebts)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            // 2. ربط معاملات الكوميسيون السابقة غير المربوطة
            val allFinTxs = transactionDao.getTransactionsListForUser(userId)
            val addedDebts = mutableListOf<DebtTransactionEntity>()
            for (fin in allFinTxs) {
                if (!fin.isDeleted && fin.type == TransactionType.COMMISSION.name) {
                    val alreadyLinkedCount = customerDao.countAnyDebtByLinkedId(fin.id)
                    if (alreadyLinkedCount == 0) {
                        val noteText = if (fin.notes.isBlank()) "كوميسيون" else "كوميسيون: ${fin.notes}"
                        val debtEntity = DebtTransactionEntity(
                            id = UUID.randomUUID().toString(),
                            userId = userId,
                            customerId = sysCustomer.id,
                            type = DebtType.GAVE.name,
                            amount = fin.amount,
                            dateString = fin.dateString,
                            timeString = fin.timeString,
                            notes = noteText,
                            receiptImagePath = fin.receiptImagePath,
                            linkedFinancialTransactionId = fin.id,
                            createdAt = fin.createdAt,
                            updatedAt = System.currentTimeMillis(),
                            isDeleted = false
                        )
                        customerDao.insertDebtTransaction(debtEntity)
                        addedDebts.add(debtEntity)
                    }
                }
            }
            if (addedDebts.isNotEmpty()) {
                try {
                    syncService.uploadBatchDebtTransactions(userId, addedDebts)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * جلب قائمة العملاء مع أرصدتهم المحسوبة (أخذت، أعطيت، الصافي) مع احتساب الرصيد المرحّل
     * لفرست ليموزين: يُحسب الرصيد مباشرة من دفتر النقدية المفتوح (التحصيل - المصاريف - الكوميسيون)
     * لضمان التطابق التام دائماً مع صافي حساب فرست ليموزين في دفتر النقدية.
     */
    fun getCustomersWithBalance(userId: String): Flow<List<CustomerWithBalance>> {
        val carryFlow = cashCarryOverDao?.getCarryOverFlow(userId) ?: flowOf(null)
        return combine(
            customerDao.getCustomers(userId),
            customerDao.getAllDebtTransactions(userId),
            transactionDao.getAllTransactions(userId),
            carryFlow
        ) { customers, transactions, finTransactions, carryOver ->
            val transByCustomer = transactions.groupBy { it.customerId }
            val activeFin = finTransactions.filter { !it.isDeleted }
            val settledFinIds = activeFin.filter { it.isSettled }.map { it.id }.toSet()
            val limoSummary = FinancialSummary.calculate(activeFin.map { it.toDomain() }, carryOver)

            customers.map { customer ->
                if (customer.isSystem) {
                    val openList = (transByCustomer[customer.id] ?: emptyList()).filter { tx ->
                        tx.linkedFinancialTransactionId == null || tx.linkedFinancialTransactionId !in settledFinIds
                    }
                    val totalTook = limoSummary.totalCollection
                    val totalGave = limoSummary.totalExpense + limoSummary.totalCommission
                    val netBalance = limoSummary.netLimoBalance
                    val lastDate = openList.firstOrNull()?.dateString ?: activeFin.firstOrNull {
                        !it.isSettled && (
                            it.type == TransactionType.COLLECTION.name ||
                            it.type == TransactionType.EXPENSE.name ||
                            it.type == TransactionType.COMMISSION.name
                        )
                    }?.dateString
                    CustomerWithBalance(
                        customer = customer,
                        totalTook = totalTook,
                        totalGave = totalGave,
                        netBalance = netBalance,
                        lastTransactionDate = lastDate,
                        transactionsCount = openList.size
                    )
                } else {
                    val list = transByCustomer[customer.id] ?: emptyList()
                    val rawTook = list.filter { it.type == DebtType.TOOK.name }.sumOf { it.amount }
                    val rawGave = list.filter { it.type == DebtType.GAVE.name }.sumOf { it.amount }
                    val carry = customer.carriedOverBalance
                    val totalTook = rawTook + (if (carry > 0) carry else 0.0)
                    val totalGave = rawGave + (if (carry < 0) -carry else 0.0)
                    val netBalance = totalTook - totalGave
                    val lastDate = list.firstOrNull()?.dateString
                    CustomerWithBalance(
                        customer = customer,
                        totalTook = totalTook,
                        totalGave = totalGave,
                        netBalance = netBalance,
                        lastTransactionDate = lastDate,
                        transactionsCount = list.size
                    )
                }
            }
        }
    }

    /**
     * جلب الملخص الإجمالي للديون بناءً على صافي رصيد كل عميل نشط
     */
    fun getDebtsSummary(userId: String): Flow<DebtsSummary> {
        return getCustomersWithBalance(userId).combine(kotlinx.coroutines.flow.flowOf(Unit)) { list, _ ->
            calculateSummaryFromCustomers(list)
        }
    }

    fun calculateSummaryFromCustomers(customers: List<CustomerWithBalance>): DebtsSummary {
        var totalTook = 0.0
        var totalGave = 0.0
        for (item in customers) {
            if (item.netBalance > 0) {
                totalTook += item.netBalance
            } else if (item.netBalance < 0) {
                totalGave += kotlin.math.abs(item.netBalance)
            }
        }
        return DebtsSummary(
            totalTookAll = totalTook,
            totalGaveAll = totalGave,
            netBalanceAll = totalTook - totalGave,
            customersCount = customers.size
        )
    }

    /**
     * جلب معاملات عميل معين
     */
    fun getTransactionsForCustomer(customerId: String): Flow<List<DebtTransactionEntity>> {
        return customerDao.getDebtTransactionsForCustomer(customerId)
    }

    /**
     * حفظ أو تعديل عميل (الاسم فقط هو الإجباري)
     */
    suspend fun saveCustomer(customer: CustomerEntity) {
        val updated = customer.copy(updatedAt = System.currentTimeMillis())
        customerDao.insertCustomer(updated)
        try {
            syncService.uploadCustomer(customer.userId, updated)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * تثبيت أو إلغاء تثبيت عميل في أعلى قائمة الديون
     */
    suspend fun togglePinCustomer(customer: CustomerEntity) {
        val newPinned = !customer.isPinned
        val updated = customer.copy(isPinned = newPinned, updatedAt = System.currentTimeMillis())
        customerDao.updatePinnedStatus(customer.id, newPinned, updated.updatedAt)
        try {
            syncService.uploadCustomer(customer.userId, updated)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * حذف عميل وجميع معاملاته محلياً وسحابياً
     */
    suspend fun deleteCustomer(customerId: String, userId: String = "") {
        val now = System.currentTimeMillis()
        val existingTxs = customerDao.getDebtTransactionsForCustomerList(customerId)

        customerDao.softDeleteCustomer(customerId, now)
        customerDao.softDeleteDebtTransactionsForCustomer(customerId, now)

        // حذف المعاملات المالية المربوطة إن وجدت
        for (tx in existingTxs) {
            if (!tx.linkedFinancialTransactionId.isNullOrBlank()) {
                transactionDao.softDeleteTransaction(tx.linkedFinancialTransactionId, now)
            }
        }

        if (userId.isNotBlank()) {
            try {
                syncService.uploadCustomer(
                    userId,
                    CustomerEntity(id = customerId, userId = userId, name = "", isDeleted = true, updatedAt = now)
                )
                if (existingTxs.isNotEmpty()) {
                    val deletedTxs = existingTxs.map { it.copy(isDeleted = true, updatedAt = now) }
                    syncService.uploadBatchDebtTransactions(userId, deletedTxs)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * حفظ معاملة ديون مع الربط التلقائي بفرست ليموزين
     */
    suspend fun saveDebtTransaction(
        transaction: DebtTransactionEntity,
        isSystemCustomer: Boolean
    ) {
        var linkedFinId = transaction.linkedFinancialTransactionId
        if (linkedFinId == null && transaction.id.isNotBlank()) {
            linkedFinId = customerDao.getDebtTransactionById(transaction.id)?.linkedFinancialTransactionId
        }
        var savedFinEntity: TransactionEntity? = null

        // إذا كان العميل هو "فرست ليموزين"، نربط العملية تلقائياً بالمالية
        if (isSystemCustomer) {
            val finType = if (transaction.type == DebtType.TOOK.name) {
                TransactionType.COLLECTION // أخذت من ليموزين = تحصيل
            } else {
                TransactionType.EXPENSE    // أعطيت لـ ليموزين = مصروف
            }

            val finId = linkedFinId ?: UUID.randomUUID().toString()
            linkedFinId = finId
            val existingFin = transactionDao.getTransactionById(finId)
            val resolvedFinType = if (existingFin != null && existingFin.type == TransactionType.COMMISSION.name && transaction.type == DebtType.GAVE.name) {
                TransactionType.COMMISSION
            } else {
                finType
            }

            val finEntity = TransactionEntity(
                id = finId,
                userId = transaction.userId,
                type = resolvedFinType.name,
                amount = transaction.amount,
                timestamp = existingFin?.timestamp ?: System.currentTimeMillis(),
                dateString = transaction.dateString,
                timeString = transaction.timeString,
                notes = transaction.notes,
                receiptImagePath = transaction.receiptImagePath,
                createdAt = existingFin?.createdAt ?: transaction.createdAt,
                updatedAt = System.currentTimeMillis(),
                isDeleted = false,
                isSynced = false,
                isSettled = existingFin?.isSettled ?: false,
                settlementId = existingFin?.settlementId
            )
            transactionDao.insertTransaction(finEntity)
            savedFinEntity = finEntity
        }

        val updatedTx = transaction.copy(
            linkedFinancialTransactionId = linkedFinId,
            updatedAt = System.currentTimeMillis()
        )
        customerDao.insertDebtTransaction(updatedTx)

        try {
            syncService.uploadDebtTransaction(transaction.userId, updatedTx)
            if (savedFinEntity != null) {
                syncService.uploadTransaction(transaction.userId, savedFinEntity.toDomain())
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * حذف معاملة ديون (وإلغاء المعاملة المالية المربوطة بها محلياً وسحابياً)
     */
    suspend fun deleteDebtTransaction(transaction: DebtTransactionEntity) {
        val now = System.currentTimeMillis()
        customerDao.softDeleteDebtTransaction(transaction.id, now)
        var deletedFin: TransactionEntity? = null
        if (!transaction.linkedFinancialTransactionId.isNullOrBlank()) {
            deletedFin = transactionDao.getTransactionById(transaction.linkedFinancialTransactionId)
            transactionDao.softDeleteTransaction(transaction.linkedFinancialTransactionId, now)
        }
        try {
            syncService.uploadDebtTransaction(transaction.userId, transaction.copy(isDeleted = true, updatedAt = now))
            if (deletedFin != null) {
                syncService.uploadTransaction(
                    transaction.userId,
                    deletedFin.toDomain().copy(isDeleted = true, updatedAt = now)
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * حذف سجل المعاملات داخل عميل/مورد مع الإبقاء على الناتج النهائي أو حذفه معاً
     */
    suspend fun clearCustomerHistory(
        customer: CustomerEntity,
        transactionsToClear: List<DebtTransactionEntity>,
        newCarriedOverBalance: Double
    ) {
        val now = System.currentTimeMillis()
        customerDao.softDeleteDebtTransactionsForCustomer(customer.id, now)
        customerDao.updateCarriedOverBalance(customer.id, newCarriedOverBalance, now)

        val deletedFinList = mutableListOf<TransactionEntity>()
        if (customer.isSystem) {
            for (tx in transactionsToClear) {
                val linkedId = tx.linkedFinancialTransactionId
                if (!linkedId.isNullOrBlank()) {
                    val fin = transactionDao.getTransactionById(linkedId)
                    if (fin != null && !fin.isDeleted) {
                        deletedFinList.add(fin)
                    }
                    transactionDao.softDeleteTransaction(linkedId, now)
                }
            }
            if (cashCarryOverDao != null && customer.userId.isNotBlank()) {
                val currentCarry = cashCarryOverDao.getCarryOver(customer.userId)
                    ?: CashCarryOverEntity(userId = customer.userId)
                val updatedCarry = if (newCarriedOverBalance == 0.0) {
                    currentCarry.copy(
                        collectionOffset = 0.0,
                        expenseOffset = 0.0,
                        commissionOffset = 0.0,
                        updatedAt = now
                    )
                } else {
                    val clearedOpenFin = deletedFinList.filter { !it.isSettled }
                    val addCol = clearedOpenFin.filter { it.type == TransactionType.COLLECTION.name }.sumOf { it.amount }
                    val addExp = clearedOpenFin.filter { it.type == TransactionType.EXPENSE.name }.sumOf { it.amount }
                    val addCom = clearedOpenFin.filter { it.type == TransactionType.COMMISSION.name }.sumOf { it.amount }
                    currentCarry.copy(
                        collectionOffset = currentCarry.collectionOffset + addCol,
                        expenseOffset = currentCarry.expenseOffset + addExp,
                        commissionOffset = currentCarry.commissionOffset + addCom,
                        updatedAt = now
                    )
                }
                cashCarryOverDao.upsertCarryOver(updatedCarry)
            }
        }

        val updatedCustomer = customer.copy(carriedOverBalance = newCarriedOverBalance, updatedAt = now)
        if (customer.userId.isNotBlank()) {
            try {
                syncService.uploadCustomer(customer.userId, updatedCustomer)
                if (transactionsToClear.isNotEmpty()) {
                    val deletedList = transactionsToClear.map { it.copy(isDeleted = true, updatedAt = now) }
                    syncService.uploadBatchDebtTransactions(customer.userId, deletedList)
                }
                for (fin in deletedFinList) {
                    syncService.uploadTransaction(customer.userId, fin.toDomain().copy(isDeleted = true, updatedAt = now))
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * التراجع عن آخر حذف (استعادة المعاملات المحذوفة والرصيد المرحّل السابق)
     */
    suspend fun restoreAfterUndo(
        customer: CustomerEntity,
        previousCarriedOverBalance: Double,
        transactionsToRestore: List<DebtTransactionEntity>
    ) {
        val now = System.currentTimeMillis()
        customerDao.updateCarriedOverBalance(customer.id, previousCarriedOverBalance, now)

        val restoredList = transactionsToRestore.map { it.copy(isDeleted = false, updatedAt = now) }
        if (restoredList.isNotEmpty()) {
            customerDao.insertAllDebtTransactions(restoredList)
            for (tx in restoredList) {
                if (!tx.linkedFinancialTransactionId.isNullOrBlank()) {
                    transactionDao.restoreSoftDeletedTransaction(tx.linkedFinancialTransactionId, now)
                }
            }
        }

        val updatedCustomer = customer.copy(carriedOverBalance = previousCarriedOverBalance, updatedAt = now)
        if (customer.userId.isNotBlank()) {
            try {
                syncService.uploadCustomer(customer.userId, updatedCustomer)
                if (restoredList.isNotEmpty()) {
                    syncService.uploadBatchDebtTransactions(customer.userId, restoredList)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * استرجاع العملاء ومعاملات الديون من النسخة الاحتياطية
     */
    suspend fun restoreFromBackup(
        customers: List<CustomerEntity>,
        debtTransactions: List<DebtTransactionEntity>
    ) {
        if (customers.isNotEmpty()) {
            customerDao.insertAllCustomers(customers)
        }
        if (debtTransactions.isNotEmpty()) {
            customerDao.insertAllDebtTransactions(debtTransactions)
        }
    }

    /**
     * جلب كافة العملاء والديون من سحابة Firebase وحفظها محلياً فوراً
     */
    suspend fun syncFromCloud(userId: String) {
        if (userId.isBlank()) return
        try {
            val remoteCustomers = syncService.fetchAllCustomers(userId)
            if (remoteCustomers.isNotEmpty()) {
                customerDao.insertAllCustomers(remoteCustomers)
            }
            val remoteDebts = syncService.fetchAllDebtTransactions(userId)
            if (remoteDebts.isNotEmpty()) {
                customerDao.insertAllDebtTransactions(remoteDebts)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * الاستماع الحي واللحظي لتحديثات العملاء والديون في السحابة
     */
    fun startCloudListener(userId: String, scope: kotlinx.coroutines.CoroutineScope) {
        if (userId.isBlank()) return
        scope.launch {
            syncService.listenToUserCustomers(userId)
                .catch { e -> e.printStackTrace() }
                .collect { list ->
                    if (list.isNotEmpty()) {
                        customerDao.insertAllCustomers(list)
                    }
                }
        }
        scope.launch {
            syncService.listenToUserDebtTransactions(userId)
                .catch { e -> e.printStackTrace() }
                .collect { list ->
                    if (list.isNotEmpty()) {
                        customerDao.insertAllDebtTransactions(list)
                    }
                }
        }
    }

    /**
     * ترحيل كافة العملاء والديون المسجلة محلياً أو بحساب ضيف/هاتف إلى حساب Google الجديد
     */
    suspend fun migrateLocalDataToUser(newUserId: String) {
        if (newUserId.isBlank()) return
        try {
            customerDao.migrateCustomersToUser(newUserId)
            customerDao.migrateSystemCustomerToUser(newUserId)
            customerDao.migrateDebtTransactionsToUser(newUserId)
            customerDao.updateLinkedSystemCustomerId(newUserId)
            ensureSystemCustomerExists(newUserId)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * رفع كافة العملاء والديون المحلية إلى سحابة Google Cloud (Firestore) فوراً
     */
    suspend fun uploadAllLocalDataToCloud(userId: String) {
        if (userId.isBlank()) return
        try {
            val customers = customerDao.getCustomersList(userId)
            for (cust in customers) {
                try {
                    syncService.uploadCustomer(userId, cust)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            val debts = customerDao.getAllDebtTransactionsList(userId)
            for (debt in debts) {
                try {
                    syncService.uploadDebtTransaction(userId, debt)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
