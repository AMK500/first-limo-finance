package com.firstlimo.finance.ui.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.firstlimo.finance.data.local.AccountClosingEntity
import com.firstlimo.finance.data.local.AppDatabase
import com.firstlimo.finance.data.local.CashCarryOverEntity
import com.firstlimo.finance.data.model.ClosingReportData
import com.firstlimo.finance.data.model.FinancialSummary
import com.firstlimo.finance.data.model.FinancialTransaction
import com.firstlimo.finance.data.model.GitHubRelease
import com.firstlimo.finance.data.model.TransactionType
import com.firstlimo.finance.data.remote.FirestoreSyncService
import com.firstlimo.finance.data.remote.GitHubUpdateService
import com.firstlimo.finance.data.repository.FinancialRepository
import com.firstlimo.finance.utils.BackupManager
import com.firstlimo.finance.utils.DateUtils
import com.firstlimo.finance.utils.InstallerUtils
import com.firstlimo.finance.utils.NetworkMonitor
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class FinancialViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getDatabase(application)
    private val firestoreSyncService = FirestoreSyncService()
    private val repository = FinancialRepository(
        transactionDao = database.transactionDao(),
        firestoreSyncService = firestoreSyncService,
        context = application,
        customerDao = database.customerDao(),
        accountClosingDao = database.accountClosingDao(),
        cashCarryOverDao = database.cashCarryOverDao()
    )
    private val networkMonitor = NetworkMonitor(application)
    private val updateService = GitHubUpdateService()
    private val prefs = application.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

    val currentAppVersion: String
        get() = try {
            val pInfo = getApplication<Application>().packageManager.getPackageInfo(getApplication<Application>().packageName, 0)
            pInfo.versionName ?: "2.16"
        } catch (e: Exception) {
            "2.16"
        }

    val currentVersionCode: Long
        get() = try {
            val pInfo = getApplication<Application>().packageManager.getPackageInfo(getApplication<Application>().packageName, 0)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                pInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode.toLong()
            }
        } catch (e: Exception) {
            28L
        }

    // هوية المستخدم الحالي
    private val _currentUserId = MutableStateFlow<String>("")
    val currentUserId: StateFlow<String> = _currentUserId

    // المعاملات والملخص المالي
    val transactions: StateFlow<List<FinancialTransaction>> = _currentUserId
        .flatMapLatest { userId ->
            if (userId.isEmpty()) flowOf(emptyList())
            else repository.getTransactions(userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val financialSummary: StateFlow<FinancialSummary> = _currentUserId
        .flatMapLatest { userId ->
            if (userId.isEmpty()) flowOf(FinancialSummary())
            else repository.getFinancialSummary(userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FinancialSummary())

    // سجل تقفيلات الحسابات السابقة
    val accountClosings: StateFlow<List<AccountClosingEntity>> = _currentUserId
        .flatMapLatest { userId ->
            if (userId.isEmpty()) flowOf(emptyList())
            else repository.getClosings(userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // بيانات تقرير التقفيل الحالي المفتوح للعرض أو التنفيذ
    private val _activeClosingReport = MutableStateFlow<ClosingReportData?>(null)
    val activeClosingReport: StateFlow<ClosingReportData?> = _activeClosingReport

    // الرصيد المرحّل لدفتر النقدية عند حذف السجل مع بقاء الناتج
    val cashCarryOver: StateFlow<CashCarryOverEntity?> = _currentUserId
        .flatMapLatest { userId ->
            if (userId.isEmpty()) flowOf(null)
            else repository.getCashCarryOver(userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    data class LastCashUndoSnapshot(
        val previousCarryOver: CashCarryOverEntity,
        val deletedTransactions: List<FinancialTransaction>,
        val description: String
    )

    private val _lastUndoSnapshot = MutableStateFlow<LastCashUndoSnapshot?>(null)
    val lastUndoSnapshot: StateFlow<LastCashUndoSnapshot?> = _lastUndoSnapshot

    // حالة الاتصال والمزامنة
    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing

    // حالة التحديثات الذاتية من داخل التطبيق
    private val _availableUpdate = MutableStateFlow<GitHubRelease?>(null)
    val availableUpdate: StateFlow<GitHubRelease?> = _availableUpdate

    private val _showUpToDateDialog = MutableStateFlow(false)
    val showUpToDateDialog: StateFlow<Boolean> = _showUpToDateDialog

    private val _downloadProgress = MutableStateFlow<Int?>(null)
    val downloadProgress: StateFlow<Int?> = _downloadProgress

    // حالة النسخ الاحتياطي
    private val _backupStatusMessage = MutableStateFlow<String?>(null)
    val backupStatusMessage: StateFlow<String?> = _backupStatusMessage

    fun setUserId(userId: String) {
        _currentUserId.value = userId
        if (userId.isNotEmpty()) {
            viewModelScope.launch {
                // 1. ترحيل كافة العمليات المالية المسجلة محلياً أو بحساب سابق إلى حساب Google الجديد
                repository.migrateLocalDataToUser(userId)
                // 2. مزامنة البيانات من السحابة
                repository.syncFromCloud(userId)
                // 3. رفع أي عمليات محلية أو مرحلة إلى السحابة فوراً
                repository.pushUnsyncedTransactionsToRemote(userId)
            }
            listenToRemoteSync(userId)
            syncUnsynced(userId)
            // فحص هل توجد نسخة احتياطية محلية لاستعادتها تلقائياً إذا كانت قاعدة البيانات فارغة
            checkAndRestoreInitialBackup(userId)
        }
    }

    private fun checkAndRestoreInitialBackup(userId: String) {
        viewModelScope.launch {
            val currentList = repository.getTransactions(userId).firstOrNull() ?: emptyList()
            if (currentList.isEmpty()) {
                val backup = BackupManager.restoreComprehensiveBackup(getApplication(), userId)
                if (backup != null && (backup.financialTransactions.isNotEmpty() || backup.accountClosings.isNotEmpty())) {
                    repository.restoreTransactionsFromBackup(
                        backup.financialTransactions,
                        backup.accountClosings
                    )
                }
            }
        }
    }

    private fun listenToRemoteSync(userId: String) {
        viewModelScope.launch {
            firestoreSyncService.listenToUserTransactions(userId)
                .catch { e -> e.printStackTrace() }
                .collect { remoteList ->
                    repository.syncRemoteTransactionsToLocal(remoteList)
                }
        }
        viewModelScope.launch {
            firestoreSyncService.listenToUserClosings(userId)
                .catch { e -> e.printStackTrace() }
                .collect { remoteClosings ->
                    repository.syncRemoteClosingsToLocal(remoteClosings)
                }
        }
    }

    fun syncUnsynced(userId: String = _currentUserId.value) {
        if (userId.isEmpty()) return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                repository.pushUnsyncedTransactionsToRemote(userId)
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun addTransaction(
        type: TransactionType,
        amount: Double,
        notes: String,
        date: String,
        time: String,
        receiptImagePath: String? = null
    ) {
        val userId = _currentUserId.value
        if (userId.isEmpty()) return

        val now = System.currentTimeMillis()
        val parsedTimestamp = DateUtils.parseDateTimeToMillis(date, time, now)

        val newTx = FinancialTransaction(
            userId = userId,
            type = type,
            amount = amount,
            timestamp = parsedTimestamp,
            dateString = date,
            timeString = time,
            notes = notes,
            receiptImagePath = receiptImagePath
        )

        viewModelScope.launch {
            repository.saveTransaction(newTx)
        }
    }

    fun updateTransaction(transaction: FinancialTransaction) {
        viewModelScope.launch {
            val parsedTs = DateUtils.parseDateTimeToMillis(
                transaction.dateString,
                transaction.timeString,
                transaction.timestamp
            )
            repository.saveTransaction(
                transaction.copy(
                    timestamp = parsedTs,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun deleteTransaction(transaction: FinancialTransaction) {
        val userId = _currentUserId.value
        if (userId.isEmpty()) return
        val currentCarry = cashCarryOver.value ?: CashCarryOverEntity(userId = userId)
        _lastUndoSnapshot.value = LastCashUndoSnapshot(
            previousCarryOver = currentCarry,
            deletedTransactions = listOf(transaction),
            description = "تم حذف عملية (${transaction.type.titleArabic})"
        )
        viewModelScope.launch {
            repository.deleteTransaction(transaction)
        }
    }

    /**
     * حذف سجل المعاملات في دفتر النقدية مع خيار الإبقاء على الناتج النهائي أو تصفيره معاً
     */
    fun clearCashHistory(keepNetTotals: Boolean) {
        val userId = _currentUserId.value
        if (userId.isEmpty()) return
        val activeTxs = transactions.value.filter { !it.isDeleted }
        val currentCarry = cashCarryOver.value ?: CashCarryOverEntity(userId = userId)

        if (activeTxs.isEmpty() && !currentCarry.hasNonZeroValues()) return

        _lastUndoSnapshot.value = LastCashUndoSnapshot(
            previousCarryOver = currentCarry,
            deletedTransactions = activeTxs,
            description = if (keepNetTotals) {
                "تم حذف السجل مع الإبقاء على الناتج النهائي"
            } else {
                "تم حذف السجل وتصفير الناتج النهائي"
            }
        )

        val nextCarry = if (keepNetTotals) {
            var col = currentCarry.collectionOffset
            var exp = currentCarry.expenseOffset
            var com = currentCarry.commissionOffset
            var pDep = currentCarry.personalDepositOffset
            var pExp = currentCarry.personalExpenseOffset
            for (tx in activeTxs) {
                when (tx.type) {
                    TransactionType.COLLECTION -> if (!tx.isSettled) col += tx.amount
                    TransactionType.EXPENSE -> if (!tx.isSettled) exp += tx.amount
                    TransactionType.COMMISSION -> com += tx.amount
                    TransactionType.PERSONAL_DEPOSIT -> pDep += tx.amount
                    TransactionType.PERSONAL_EXPENSE -> pExp += tx.amount
                }
            }
            CashCarryOverEntity(
                userId = userId,
                collectionOffset = col,
                expenseOffset = exp,
                commissionOffset = com,
                personalDepositOffset = pDep,
                personalExpenseOffset = pExp
            )
        } else {
            CashCarryOverEntity(userId = userId)
        }

        viewModelScope.launch {
            repository.clearCashHistory(userId, activeTxs, nextCarry)
        }
    }

    /**
     * حذف معاملات الحركة النقدية فقط (إيداع شخصي / مصروف شخصي) بدون حذف باقي المعاملات
     */
    fun clearPersonalCashHistory(keepPersonalBalance: Boolean) {
        val userId = _currentUserId.value
        if (userId.isEmpty()) return
        val activePersonalTxs = transactions.value.filter {
            !it.isDeleted &&
                (it.type == TransactionType.PERSONAL_DEPOSIT || it.type == TransactionType.PERSONAL_EXPENSE)
        }
        val currentCarry = cashCarryOver.value ?: CashCarryOverEntity(userId = userId)

        if (activePersonalTxs.isEmpty() &&
            currentCarry.personalDepositOffset == 0.0 &&
            currentCarry.personalExpenseOffset == 0.0
        ) return

        _lastUndoSnapshot.value = LastCashUndoSnapshot(
            previousCarryOver = currentCarry,
            deletedTransactions = activePersonalTxs,
            description = if (keepPersonalBalance) {
                "تم حذف سجل الحركة النقدية مع بقاء الرصيد"
            } else {
                "تم حذف معاملات الحركة النقدية بأرقامها"
            }
        )

        val nextCarry = if (keepPersonalBalance) {
            var pDep = currentCarry.personalDepositOffset
            var pExp = currentCarry.personalExpenseOffset
            for (tx in activePersonalTxs) {
                if (tx.type == TransactionType.PERSONAL_DEPOSIT) pDep += tx.amount
                else if (tx.type == TransactionType.PERSONAL_EXPENSE) pExp += tx.amount
            }
            currentCarry.copy(
                personalDepositOffset = pDep,
                personalExpenseOffset = pExp
            )
        } else {
            currentCarry.copy(
                personalDepositOffset = 0.0,
                personalExpenseOffset = 0.0
            )
        }

        viewModelScope.launch {
            repository.clearPersonalCashHistory(userId, activePersonalTxs, nextCarry)
        }
    }

    fun undoLastDelete() {
        val snapshot = _lastUndoSnapshot.value ?: return
        val userId = _currentUserId.value
        if (userId.isEmpty()) return
        _lastUndoSnapshot.value = null
        viewModelScope.launch {
            repository.restoreCashAfterUndo(
                userId = userId,
                previousCarryOver = snapshot.previousCarryOver,
                deletedTransactions = snapshot.deletedTransactions
            )
        }
    }

    fun dismissUndoBanner() {
        _lastUndoSnapshot.value = null
    }

    // ==========================================
    // منطق مراجعة وتقفيل حساب فرست ليموزين
    // ==========================================

    /**
     * فتح تقرير تقفيل حساب فرست ليموزين بدءاً من معاملة معينة وحتى الوقت الحالي اللحظي
     */
    fun openClosingFromTransaction(startTx: FinancialTransaction) {
        val now = System.currentTimeMillis()
        val startTs = startTx.timestamp
        val included = transactions.value.filter { tx ->
            !tx.isDeleted &&
                tx.timestamp >= startTs &&
                tx.timestamp <= now &&
                (tx.type == TransactionType.COLLECTION ||
                    tx.type == TransactionType.EXPENSE ||
                    tx.type == TransactionType.COMMISSION)
        }.sortedBy { it.timestamp }

        buildAndSetReport(
            startTimestamp = startTs,
            endTimestamp = now,
            startDateString = startTx.dateString.ifBlank { DateUtils.formatDate(startTs) },
            startTimeString = startTx.timeString.ifBlank { DateUtils.formatTime(startTs) },
            startReferenceTitle = "من معاملة: ${startTx.type.titleArabic}" +
                if (startTx.notes.isNotBlank()) " (${startTx.notes})" else "",
            included = included
        )
    }

    /**
     * فتح تقرير تقفيل الحساب بدءاً من بعد تقفيلة سابقة وحتى الوقت الحالي، أو عرض تقرير تقفيلة محفوظة
     */
    fun openClosingFromPreviousClosing(closing: AccountClosingEntity, viewSavedOnly: Boolean = false) {
        if (viewSavedOnly) {
            val included = transactions.value.filter { tx ->
                !tx.isDeleted &&
                    (tx.settlementId == closing.id ||
                        (tx.timestamp in closing.startTimestamp..closing.endTimestamp &&
                            (tx.type == TransactionType.COLLECTION ||
                                tx.type == TransactionType.EXPENSE ||
                                tx.type == TransactionType.COMMISSION)))
            }.sortedBy { it.timestamp }

            _activeClosingReport.value = ClosingReportData(
                startTimestamp = closing.startTimestamp,
                endTimestamp = closing.endTimestamp,
                startDateString = closing.startDateString,
                startTimeString = closing.startTimeString,
                endDateString = closing.endDateString,
                endTimeString = closing.endTimeString,
                startReferenceTitle = closing.startReferenceTitle.ifBlank { "تقفيلة حساب سابقة" },
                totalCollection = closing.totalCollection,
                totalExpense = closing.totalExpense,
                totalCommission = closing.totalCommission,
                netAmount = closing.netAmount,
                includedTransactions = included,
                isAlreadyClosed = true,
                existingClosingId = closing.id
            )
            return
        }

        val now = System.currentTimeMillis()
        val startTs = closing.endTimestamp
        val included = transactions.value.filter { tx ->
            !tx.isDeleted &&
                tx.timestamp > startTs &&
                tx.timestamp <= now &&
                (tx.type == TransactionType.COLLECTION ||
                    tx.type == TransactionType.EXPENSE ||
                    tx.type == TransactionType.COMMISSION)
        }.sortedBy { it.timestamp }

        buildAndSetReport(
            startTimestamp = startTs,
            endTimestamp = now,
            startDateString = closing.endDateString,
            startTimeString = closing.endTimeString,
            startReferenceTitle = "من بعد تقفيلة ${closing.endDateString} (${closing.endTimeString})",
            included = included
        )
    }

    /**
     * فتح تقرير تقفيل للدورة المفتوحة الحالية (كافة العمليات غير المقفلة حتى الآن)
     */
    fun openCurrentCycleClosing() {
        val now = System.currentTimeMillis()
        val unsettledLimo = transactions.value.filter { tx ->
            !tx.isDeleted &&
                !tx.isSettled &&
                (tx.type == TransactionType.COLLECTION ||
                    tx.type == TransactionType.EXPENSE ||
                    tx.type == TransactionType.COMMISSION)
        }.sortedBy { it.timestamp }

        val lastClosing = accountClosings.value.firstOrNull()
        val earliestTx = unsettledLimo.firstOrNull()
        val startTs = earliestTx?.timestamp ?: lastClosing?.endTimestamp ?: now
        val startDate = earliestTx?.dateString?.ifBlank { DateUtils.formatDate(startTs) }
            ?: lastClosing?.endDateString ?: DateUtils.formatDate(now)
        val startTime = earliestTx?.timeString?.ifBlank { DateUtils.formatTime(startTs) }
            ?: lastClosing?.endTimeString ?: DateUtils.formatTime(now)
        val refTitle = if (lastClosing != null) {
            "الدورة الحالية (منذ آخر تقفيلة ${lastClosing.endDateString})"
        } else {
            "الدورة الحالية (من أول معاملة مسجلة)"
        }

        buildAndSetReport(
            startTimestamp = startTs,
            endTimestamp = now,
            startDateString = startDate,
            startTimeString = startTime,
            startReferenceTitle = refTitle,
            included = unsettledLimo,
            extraCollectionOffset = cashCarryOver.value?.collectionOffset ?: 0.0,
            extraExpenseOffset = cashCarryOver.value?.expenseOffset ?: 0.0,
            extraCommissionOffset = cashCarryOver.value?.commissionOffset ?: 0.0
        )
    }

    private fun buildAndSetReport(
        startTimestamp: Long,
        endTimestamp: Long,
        startDateString: String,
        startTimeString: String,
        startReferenceTitle: String,
        included: List<FinancialTransaction>,
        extraCollectionOffset: Double = 0.0,
        extraExpenseOffset: Double = 0.0,
        extraCommissionOffset: Double = 0.0
    ) {
        var totalCollection = extraCollectionOffset
        var totalExpense = extraExpenseOffset
        var totalCommission = extraCommissionOffset

        for (tx in included) {
            when (tx.type) {
                TransactionType.COLLECTION -> totalCollection += tx.amount
                TransactionType.EXPENSE -> totalExpense += tx.amount
                TransactionType.COMMISSION -> totalCommission += tx.amount
                else -> {}
            }
        }
        val netAmount = totalCollection - totalExpense - totalCommission

        _activeClosingReport.value = ClosingReportData(
            startTimestamp = startTimestamp,
            endTimestamp = endTimestamp,
            startDateString = startDateString,
            startTimeString = startTimeString,
            endDateString = DateUtils.formatDate(endTimestamp),
            endTimeString = DateUtils.formatTime(endTimestamp),
            startReferenceTitle = startReferenceTitle,
            totalCollection = totalCollection,
            totalExpense = totalExpense,
            totalCommission = totalCommission,
            netAmount = netAmount,
            includedTransactions = included,
            isAlreadyClosed = false
        )
    }

    /**
     * تنفيذ وحفظ تقفيل الحساب اليوم وتصفير العدادات الحالية لبدء دورة جديدة من الصفر
     */
    fun confirmAccountClosing(notes: String = "", onCompleted: () -> Unit = {}) {
        val userId = _currentUserId.value
        val report = _activeClosingReport.value
        if (userId.isEmpty() || report == null || report.isAlreadyClosed) return

        val closeMoment = System.currentTimeMillis()
        val endTs = maxOf(report.endTimestamp, closeMoment)

        viewModelScope.launch {
            val entity = AccountClosingEntity(
                userId = userId,
                startTimestamp = report.startTimestamp,
                endTimestamp = endTs,
                startDateString = report.startDateString,
                startTimeString = report.startTimeString,
                endDateString = DateUtils.formatDate(endTs),
                endTimeString = DateUtils.formatTime(endTs),
                totalCollection = report.totalCollection,
                totalExpense = report.totalExpense,
                totalCommission = report.totalCommission,
                netAmount = report.netAmount,
                transactionCount = report.includedTransactions.size,
                startReferenceTitle = report.startReferenceTitle,
                notes = notes.trim()
            )
            repository.closeAccountAndResetCounters(entity)
            _activeClosingReport.value = null
            onCompleted()
        }
    }

    fun clearActiveClosingReport() {
        _activeClosingReport.value = null
    }

    // استرجاع النسخة الاحتياطية يدوياً
    fun restoreFromBackup() {
        viewModelScope.launch {
            val restored = BackupManager.restoreBackup(getApplication(), _currentUserId.value)
            if (!restored.isNullOrEmpty()) {
                repository.restoreTransactionsFromBackup(restored)
                _backupStatusMessage.value = "تم استرجاع ${restored.size} عملية بنجاح! ✅"
            } else {
                _backupStatusMessage.value = "لم يتم العثور على نسخة احتياطية سابقة."
            }
        }
    }

    // إنشاء نسخة احتياطية يدوية
    fun createBackup() {
        viewModelScope.launch {
            val list = transactions.value
            val file = BackupManager.autoSaveBackup(getApplication(), list, _currentUserId.value)
            if (file != null) {
                _backupStatusMessage.value = "تم حفظ النسخة الاحتياطية بنجاح على الهاتف! 📁"
            } else {
                _backupStatusMessage.value = "تعذر حفظ النسخة الاحتياطية."
            }
        }
    }

    fun clearBackupMessage() {
        _backupStatusMessage.value = null
    }

    // فحص التحديثات من GitHub
    fun checkForAppUpdates(isManualCheck: Boolean = false) {
        viewModelScope.launch {
            val release = updateService.checkForUpdate(currentAppVersion, currentVersionCode)
            if (release != null) {
                val dismissedVersion = prefs.getString("dismissed_update_version", null)
                if (!isManualCheck && dismissedVersion == release.getCleanVersion()) {
                    return@launch
                }
                _availableUpdate.value = release
                _showUpToDateDialog.value = false
            } else {
                _availableUpdate.value = null
                if (isManualCheck) {
                    _showUpToDateDialog.value = true
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        val release = _availableUpdate.value
        if (release != null) {
            prefs.edit().putString("dismissed_update_version", release.getCleanVersion()).apply()
        }
        _availableUpdate.value = null
        _downloadProgress.value = null
    }

    fun dismissUpToDateDialog() {
        _showUpToDateDialog.value = false
    }

    fun startInAppUpdate() {
        val release = _availableUpdate.value ?: return
        val downloadUrl = release.getApkDownloadUrl() ?: return

        viewModelScope.launch {
            _downloadProgress.value = 0
            val apkFile = updateService.downloadApk(
                context = getApplication(),
                downloadUrl = downloadUrl,
                onProgress = { progress ->
                    _downloadProgress.value = progress
                }
            )

            if (apkFile != null) {
                _downloadProgress.value = 100
                InstallerUtils.installApk(getApplication(), apkFile)
                _availableUpdate.value = null
                _downloadProgress.value = null
            }
        }
    }
}
