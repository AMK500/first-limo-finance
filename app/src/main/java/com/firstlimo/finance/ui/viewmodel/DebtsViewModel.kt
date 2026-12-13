package com.firstlimo.finance.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.firstlimo.finance.data.local.AppDatabase
import com.firstlimo.finance.data.local.CustomerCategory
import com.firstlimo.finance.data.local.CustomerEntity
import com.firstlimo.finance.data.local.DebtTransactionEntity
import com.firstlimo.finance.data.local.DebtType
import com.firstlimo.finance.data.model.CustomerWithBalance
import com.firstlimo.finance.data.model.DebtsSummary
import com.firstlimo.finance.data.repository.DebtsRepository
import com.firstlimo.finance.utils.AppPreferencesHelper
import com.firstlimo.finance.utils.BackupManager
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class DebtsViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getDatabase(application)
    private val debtsRepository = DebtsRepository(
        customerDao = database.customerDao(),
        transactionDao = database.transactionDao(),
        context = application,
        cashCarryOverDao = database.cashCarryOverDao()
    )

    private val _currentUserId = MutableStateFlow("")
    val currentUserId: StateFlow<String> = _currentUserId

    val searchQuery = MutableStateFlow("")

    // القسم المحدد حالياً: العملاء (CUSTOMER) أو الموردين (SUPPLIER)
    val selectedCategory = MutableStateFlow(CustomerCategory.CUSTOMER)

    // كافة العملاء النشطين مفلترين حسب وضع الاستخدام (إخفاء حساب فرست ليموزين لغير السائقين)
    private val allVisibleCustomersFlow: StateFlow<List<CustomerWithBalance>> = combine(
        _currentUserId.flatMapLatest { userId ->
            if (userId.isEmpty()) flowOf(emptyList())
            else debtsRepository.getCustomersWithBalance(userId)
        },
        AppPreferencesHelper.configFlow
    ) { list, config ->
        if (config.showDriverFeatures) {
            list
        } else {
            list.filter { !it.customer.isSystem }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // عملاء القسم المحدد فقط (العملاء منفصلين تماماً عن الموردين)
    private val categoryCustomersFlow: StateFlow<List<CustomerWithBalance>> = combine(
        allVisibleCustomersFlow,
        selectedCategory
    ) { list, category ->
        list.filter { item ->
            val itemCat = item.customer.category.ifBlank { CustomerCategory.CUSTOMER }
            if (item.customer.isSystem) {
                // فرست ليموزين يظهر في العملاء فقط وليس في الموردين
                category == CustomerCategory.CUSTOMER
            } else {
                itemCat == category
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // قائمة العملاء/الموردين مع أرصدتهم مع دعم البحث الفوري
    val customersWithBalance: StateFlow<List<CustomerWithBalance>> = combine(
        categoryCustomersFlow,
        searchQuery
    ) { list, query ->
        val cleanQuery = query.trim().lowercase()
        if (cleanQuery.isEmpty()) {
            list
        } else {
            list.filter { item ->
                item.customer.name.lowercase().contains(cleanQuery) ||
                        (item.customer.phone?.contains(cleanQuery) == true) ||
                        (item.customer.notes?.lowercase()?.contains(cleanQuery) == true)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // الملخص الإجمالي للديون محسوباً بدقة من صافي أرصدة القسم المحدد فقط
    val debtsSummary: StateFlow<DebtsSummary> = categoryCustomersFlow
        .map { visibleList ->
            debtsRepository.calculateSummaryFromCustomers(visibleList)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DebtsSummary())

    // كافة العملاء والموردين لاستخدام شاشة التفاصيل
    val allCustomersWithBalance: StateFlow<List<CustomerWithBalance>> = allVisibleCustomersFlow

    data class LastDebtUndoSnapshot(
        val customer: CustomerEntity,
        val previousCarriedOverBalance: Double,
        val deletedTransactions: List<DebtTransactionEntity>,
        val description: String
    )

    private val _lastUndoSnapshot = MutableStateFlow<LastDebtUndoSnapshot?>(null)
    val lastUndoSnapshot: StateFlow<LastDebtUndoSnapshot?> = _lastUndoSnapshot

    // العميل المحدد حالياً لعرض تفاصيله
    private val _selectedCustomerId = MutableStateFlow<String?>(null)
    val selectedCustomerId: StateFlow<String?> = _selectedCustomerId

    val selectedCustomerTransactions: StateFlow<List<DebtTransactionEntity>> = _selectedCustomerId
        .flatMapLatest { customerId ->
            if (customerId.isNullOrEmpty()) flowOf(emptyList())
            else debtsRepository.getTransactionsForCustomer(customerId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settledFinancialIds: StateFlow<Set<String>> = _currentUserId
        .flatMapLatest { userId ->
            database.transactionDao().getAllTransactions(userId).map { list ->
                list.filter { !it.isDeleted && it.isSettled }.map { it.id }.toSet()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    fun setUserId(userId: String) {
        _currentUserId.value = userId
        if (userId.isNotEmpty()) {
            viewModelScope.launch {
                // 1. ترحيل أي عملاء وديون محلية مسجلة سابقاً إلى حساب Google الجديد
                debtsRepository.migrateLocalDataToUser(userId)
                debtsRepository.ensureSystemCustomerExists(userId)
                // ربط أي كوميسيون سابق مسجل في المالية بحساب فرست ليموزين
                debtsRepository.backfillSystemCommissions(userId)
                // 2. مزامنة فورية وجلب لكافة العملاء والديون من السحابة
                debtsRepository.syncFromCloud(userId)
                // 3. رفع كافة البيانات المحلية والمرحلة إلى سحابة Google Cloud فوراً
                debtsRepository.uploadAllLocalDataToCloud(userId)
                // 4. بدء الاستماع المباشر للتعديلات اللحظية
                debtsRepository.startCloudListener(userId, viewModelScope)
                // فحص النسخ الاحتياطية كخطة طوارئ
                checkAndRestoreDebtsBackup(userId)
            }
        }
    }

    fun selectCustomer(customerId: String?) {
        _selectedCustomerId.value = customerId
    }

    private fun checkAndRestoreDebtsBackup(userId: String) {
        viewModelScope.launch {
            val currentList = debtsRepository.getCustomersWithBalance(userId).firstOrNull() ?: emptyList()
            if (currentList.size <= 1) { // فقط النظام أو لا يوجد
                val backup = BackupManager.restoreComprehensiveBackup(getApplication(), userId)
                if (backup != null && (backup.customers.isNotEmpty() || backup.debtTransactions.isNotEmpty())) {
                    debtsRepository.restoreFromBackup(backup.customers, backup.debtTransactions)
                }
            }
        }
    }

    fun addCustomer(
        name: String,
        phone: String?,
        address: String?,
        notes: String?,
        category: String = selectedCategory.value
    ) {
        viewModelScope.launch {
            val customer = CustomerEntity(
                userId = _currentUserId.value,
                name = name.trim(),
                phone = phone?.trim()?.ifBlank { null },
                address = address?.trim()?.ifBlank { null },
                notes = notes?.trim()?.ifBlank { null },
                isSystem = false,
                category = category
            )
            debtsRepository.saveCustomer(customer)
        }
    }

    fun updateCustomer(
        customer: CustomerEntity,
        name: String,
        phone: String?,
        address: String?,
        notes: String?
    ) {
        viewModelScope.launch {
            val updated = customer.copy(
                name = name.trim(),
                phone = phone?.trim()?.ifBlank { null },
                address = address?.trim()?.ifBlank { null },
                notes = notes?.trim()?.ifBlank { null },
                updatedAt = System.currentTimeMillis()
            )
            debtsRepository.saveCustomer(updated)
        }
    }

    fun deleteCustomer(customerId: String) {
        viewModelScope.launch {
            debtsRepository.deleteCustomer(customerId, _currentUserId.value)
        }
    }

    fun deleteCustomer(customer: CustomerEntity) {
        viewModelScope.launch {
            debtsRepository.deleteCustomer(customer.id, customer.userId)
        }
    }

    fun togglePinCustomer(customer: CustomerEntity) {
        viewModelScope.launch {
            debtsRepository.togglePinCustomer(customer)
        }
    }

    fun addDebtTransaction(
        customerId: String,
        isSystemCustomer: Boolean,
        type: String, // "TOOK" or "GAVE"
        amount: Double,
        notes: String,
        date: String,
        time: String,
        receiptPath: String?,
        editingId: String? = null,
        dueDate: String? = null
    ) {
        viewModelScope.launch {
            val existing = if (editingId != null) {
                selectedCustomerTransactions.value.firstOrNull { it.id == editingId }
            } else null
            val transaction = DebtTransactionEntity(
                id = editingId ?: java.util.UUID.randomUUID().toString(),
                userId = _currentUserId.value,
                customerId = customerId,
                type = type,
                amount = amount,
                dateString = date,
                timeString = time,
                notes = notes,
                receiptImagePath = receiptPath,
                linkedFinancialTransactionId = existing?.linkedFinancialTransactionId,
                createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                dueDateString = dueDate
            )
            debtsRepository.saveDebtTransaction(transaction, isSystemCustomer)
        }
    }

    fun deleteDebtTransaction(transaction: DebtTransactionEntity) {
        val currentCust = allVisibleCustomersFlow.value.firstOrNull { it.customer.id == transaction.customerId }?.customer
        if (currentCust != null) {
            _lastUndoSnapshot.value = LastDebtUndoSnapshot(
                customer = currentCust,
                previousCarriedOverBalance = currentCust.carriedOverBalance,
                deletedTransactions = listOf(transaction),
                description = "تم حذف معاملة (${if (transaction.type == DebtType.TOOK.name) "أخذت" else "أعطيت"})"
            )
        }
        viewModelScope.launch {
            debtsRepository.deleteDebtTransaction(transaction)
        }
    }

    /**
     * حذف سجل المعاملات داخل العميل/المورد مع الإبقاء على الناتج النهائي أو تصفيره بالكامل
     */
    fun clearCustomerHistory(customer: CustomerEntity, keepNetBalance: Boolean) {
        val currentList = selectedCustomerTransactions.value.filter { it.customerId == customer.id && !it.isDeleted }
        if (currentList.isEmpty() && customer.carriedOverBalance == 0.0) return

        val rawTook = currentList.filter { it.type == DebtType.TOOK.name }.sumOf { it.amount }
        val rawGave = currentList.filter { it.type == DebtType.GAVE.name }.sumOf { it.amount }
        val currentNet = customer.carriedOverBalance + rawTook - rawGave

        _lastUndoSnapshot.value = LastDebtUndoSnapshot(
            customer = customer,
            previousCarriedOverBalance = customer.carriedOverBalance,
            deletedTransactions = currentList,
            description = if (keepNetBalance) {
                "تم حذف السجل مع الإبقاء على الناتج النهائي"
            } else {
                "تم حذف السجل وتصفير الناتج النهائي"
            }
        )

        val newCarry = if (keepNetBalance) currentNet else 0.0
        viewModelScope.launch {
            debtsRepository.clearCustomerHistory(
                customer = customer,
                transactionsToClear = currentList,
                newCarriedOverBalance = newCarry
            )
        }
    }

    fun undoLastDelete() {
        val snapshot = _lastUndoSnapshot.value ?: return
        _lastUndoSnapshot.value = null
        viewModelScope.launch {
            debtsRepository.restoreAfterUndo(
                customer = snapshot.customer,
                previousCarriedOverBalance = snapshot.previousCarriedOverBalance,
                transactionsToRestore = snapshot.deletedTransactions
            )
        }
    }

    fun dismissUndoBanner() {
        _lastUndoSnapshot.value = null
    }
}
