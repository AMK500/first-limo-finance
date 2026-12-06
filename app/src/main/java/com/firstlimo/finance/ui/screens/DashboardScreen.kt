package com.firstlimo.finance.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.firstlimo.finance.data.model.FinancialTransaction
import com.firstlimo.finance.data.model.TransactionType
import com.firstlimo.finance.ui.components.*
import com.firstlimo.finance.ui.theme.*
import com.firstlimo.finance.ui.viewmodel.FinancialViewModel
import com.firstlimo.finance.utils.AppPreferencesHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: FinancialViewModel,
    onNavigateToHistory: () -> Unit,
    onNavigateToClosingReport: () -> Unit = {},
    onNavigateToAnalytics: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {}
) {
    val summary by viewModel.financialSummary.collectAsState()
    val transactions by viewModel.transactions.collectAsState()
    val accountClosings by viewModel.accountClosings.collectAsState()
    val cashCarryOver by viewModel.cashCarryOver.collectAsState()
    val lastUndo by viewModel.lastUndoSnapshot.collectAsState()
    val featuresConfig by AppPreferencesHelper.configFlow.collectAsState()
    val isDriverMode = featuresConfig.showDriverFeatures

    var showAddSheet by remember { mutableStateOf(false) }
    var selectedSheetType by remember {
        mutableStateOf(
            if (isDriverMode) TransactionType.COLLECTION else TransactionType.PERSONAL_DEPOSIT
        )
    }
    var editingTransaction by remember { mutableStateOf<FinancialTransaction?>(null) }
    var showClosingPickerModal by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var showClearPersonalCashDialog by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = DarkBackground
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { Spacer(modifier = Modifier.height(10.dp)) }

            if (isDriverMode) {
                // 1. بطاقة صافي حساب فرست ليموزين (الحساب النهائي للشركة - للسائقين فقط)
                item {
                    BalanceCard(
                        title = "صافي حساب فرست ليموزين",
                        subtitle = "التحصيل − المصاريف − الكوميسيون",
                        amount = summary.netLimoBalance,
                        cardColor = BlueLimoNet,
                        icon = Icons.Default.DirectionsCar,
                        isLarge = true
                    )
                }
            }

            // 2. إجمالي النقدية الشخصية
            item {
                BalanceCard(
                    title = "إجمالي النقدية الشخصية",
                    subtitle = if (isDriverMode) {
                        "الكوميسيون + الإيداعات − المصاريف الشخصية"
                    } else {
                        "الإيداعات والدخل − المصاريف الشخصية"
                    },
                    amount = summary.totalPersonalCash,
                    cardColor = AmberPersonalCash,
                    icon = Icons.Default.AccountBalanceWallet,
                    isLarge = true
                )
            }

            if (isDriverMode) {
                // 3. إجمالي السيولة الإجمالية (الحسابين معاً)
                item {
                    BalanceCard(
                        title = "إجمالي السيولة (الحسابين معاً)",
                        subtitle = "إجمالي النقدية المتاحة حالياً",
                        amount = summary.totalOverallLiquidity,
                        cardColor = IndigoTotalLiquidity,
                        icon = Icons.Default.Savings,
                        isLarge = false
                    )
                }

                // 4. شبكة البطاقات الثلاثة (التحصيل، المصاريف، الكوميسيون)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BalanceMiniCard(
                            title = "التحصيل",
                            amount = summary.totalCollection,
                            color = EmeraldCollection,
                            icon = Icons.Default.ArrowDownward,
                            modifier = Modifier.weight(1f)
                        )
                        BalanceMiniCard(
                            title = "المصاريف",
                            amount = summary.totalExpense,
                            color = CrimsonExpense,
                            icon = Icons.Default.ArrowUpward,
                            modifier = Modifier.weight(1f)
                        )
                        BalanceMiniCard(
                            title = "الكوميسيون",
                            amount = summary.totalCommission,
                            color = PurpleCommission,
                            icon = Icons.Default.Stars,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 5. قسم أزرار الإجراء السريع (Quick Actions)
            item {
                Text(
                    text = "تسجيل عملية سريعة",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            if (isDriverMode) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickActionButton(
                            title = "+ تحصيل",
                            color = EmeraldCollection,
                            modifier = Modifier.weight(1f)
                        ) {
                            selectedSheetType = TransactionType.COLLECTION
                            editingTransaction = null
                            showAddSheet = true
                        }
                        QuickActionButton(
                            title = "- مصروف",
                            color = CrimsonExpense,
                            modifier = Modifier.weight(1f)
                        ) {
                            selectedSheetType = TransactionType.EXPENSE
                            editingTransaction = null
                            showAddSheet = true
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickActionButton(
                            title = "+ كوميسيون",
                            color = PurpleCommission,
                            modifier = Modifier.weight(1f)
                        ) {
                            selectedSheetType = TransactionType.COMMISSION
                            editingTransaction = null
                            showAddSheet = true
                        }
                        QuickActionButton(
                            title = "حركة نقدية",
                            color = AmberPersonalCash,
                            modifier = Modifier.weight(1f)
                        ) {
                            selectedSheetType = TransactionType.PERSONAL_DEPOSIT
                            editingTransaction = null
                            showAddSheet = true
                        }
                    }
                }

                // زر مراجعة وتقفيل الحساب
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showClosingPickerModal = true },
                        shape = RoundedCornerShape(16.dp),
                        color = AccentGold.copy(alpha = 0.14f),
                        border = androidx.compose.foundation.BorderStroke(1.2.dp, AccentGold.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 13.dp, horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .background(AccentGold.copy(alpha = 0.22f), RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FactCheck,
                                        contentDescription = null,
                                        tint = AccentGold,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "مراجعة وتقفيل الحساب",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = AccentGold
                                    )
                                    Text(
                                        text = if (accountClosings.isNotEmpty()) {
                                            val last = accountClosings.first()
                                            "آخر تقفيلة: ${last.endDateString} • اضغط لاختيار نقطة البداية"
                                        } else {
                                            "اختيار نقطة البداية وحساب الصافي والتصفير اليومي"
                                        },
                                        fontSize = 11.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                tint = AccentGold,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            } else {
                // أزرار سريعة للوضع الشخصي العام (غير السائقين)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickActionButton(
                            title = "+ إيداع / دخل",
                            color = EmeraldCollection,
                            modifier = Modifier.weight(1f)
                        ) {
                            selectedSheetType = TransactionType.PERSONAL_DEPOSIT
                            editingTransaction = null
                            showAddSheet = true
                        }
                        QuickActionButton(
                            title = "- مصروف شخصي",
                            color = CrimsonExpense,
                            modifier = Modifier.weight(1f)
                        ) {
                            selectedSheetType = TransactionType.PERSONAL_EXPENSE
                            editingTransaction = null
                            showAddSheet = true
                        }
                    }
                }
            }

            // 6. آخر العمليات
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "آخر العمليات المسجلة",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // زر مستقل لحذف معاملات الحركة النقدية فقط (بدون باقي المعاملات)
                        IconButton(
                            onClick = { showClearPersonalCashDialog = true },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalanceWallet,
                                contentDescription = "حذف معاملات الحركة النقدية فقط",
                                tint = AmberPersonalCash,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        // زر حذف كافة السجل
                        IconButton(
                            onClick = { showClearHistoryDialog = true },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "حذف السجل أو تصفير الناتج",
                                tint = CrimsonExpense,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "عرض الكل (${transactions.size})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AccentBlue,
                            modifier = Modifier.clickable { onNavigateToHistory() }
                        )
                    }
                }
            }

            if (lastUndo != null) {
                item {
                    UndoDeleteBanner(
                        description = lastUndo!!.description,
                        onUndo = { viewModel.undoLastDelete() },
                        onDismiss = { viewModel.dismissUndoBanner() }
                    )
                }
            }

            val recentTransactions = transactions.take(5)
            if (recentTransactions.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "لا توجد عمليات مسجلة حتى الآن.\nاضغط على أي زر أعلاه لإضافة عملية.",
                            fontSize = 13.sp,
                            color = TextSecondary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
                items(recentTransactions, key = { it.id }) { tx ->
                    TransactionItem(
                        transaction = tx,
                        onEdit = {
                            editingTransaction = it
                            selectedSheetType = it.type
                            showAddSheet = true
                        },
                        onDelete = { viewModel.deleteTransaction(it) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    // نافذة إضافة/تعديل عملية
    if (showAddSheet) {
        AddTransactionSheet(
            initialType = selectedSheetType,
            editingTransaction = editingTransaction,
            showDriverFeatures = isDriverMode,
            onDismiss = {
                showAddSheet = false
                editingTransaction = null
            },
            onSave = { type, amount, notes, date, time, receiptPath ->
                if (editingTransaction != null) {
                    viewModel.updateTransaction(
                        editingTransaction!!.copy(
                            type = type,
                            amount = amount,
                            notes = notes,
                            dateString = date,
                            timeString = time,
                            receiptImagePath = receiptPath
                        )
                    )
                } else {
                    viewModel.addTransaction(type, amount, notes, date, time, receiptPath)
                }
                showAddSheet = false
                editingTransaction = null
            }
        )
    }

    // نافذة خيارات علامة السلة لدفتر النقدية
    if (showClearHistoryDialog) {
        ClearHistoryOptionsDialog(
            title = "خيارات حذف سجل النقدية",
            hasTransactions = transactions.isNotEmpty(),
            hasCarriedOverBalance = cashCarryOver?.hasNonZeroValues() == true,
            canUndoLastDelete = lastUndo != null,
            undoDescription = lastUndo?.description,
            onDismiss = { showClearHistoryDialog = false },
            onClearHistoryKeepNet = { viewModel.clearCashHistory(keepNetTotals = true) },
            onClearAllAndResetNet = { viewModel.clearCashHistory(keepNetTotals = false) },
            onUndoLastDelete = { viewModel.undoLastDelete() }
        )
    }

    // نافذة حذف معاملات الحركة النقدية فقط (بدون باقي المعاملات)
    if (showClearPersonalCashDialog) {
        val hasPersonalTxs = transactions.any {
            it.type == TransactionType.PERSONAL_DEPOSIT || it.type == TransactionType.PERSONAL_EXPENSE
        }
        val hasPersonalCarry = (cashCarryOver?.personalDepositOffset ?: 0.0) != 0.0 ||
            (cashCarryOver?.personalExpenseOffset ?: 0.0) != 0.0
        ClearHistoryOptionsDialog(
            title = "حذف معاملات الحركة النقدية فقط",
            hasTransactions = hasPersonalTxs,
            hasCarriedOverBalance = hasPersonalCarry,
            canUndoLastDelete = lastUndo != null,
            undoDescription = lastUndo?.description,
            keepNetTitle = "حذف سجل الحركة النقدية فقط (مع بقاء الرصيد)",
            keepNetSubtitle = "يحذف معاملات الإيداع والمصروف الشخصي من السجل فقط دون المساس برصيد النقدية أو معاملات فرست ليموزين",
            resetNetTitle = if (hasPersonalTxs) "حذف معاملات الحركة النقدية بأرقامها والرصيد" else "تصفير رصيد الحركة النقدية المرحّل",
            resetNetSubtitle = "يحذف معاملات الحركة النقدية ويُصفّر أرقامها ورصيدها بالكامل دون المساس بباقي المعاملات",
            onDismiss = { showClearPersonalCashDialog = false },
            onClearHistoryKeepNet = { viewModel.clearPersonalCashHistory(keepPersonalBalance = true) },
            onClearAllAndResetNet = { viewModel.clearPersonalCashHistory(keepPersonalBalance = false) },
            onUndoLastDelete = { viewModel.undoLastDelete() }
        )
    }

    // نافذة اختيار نقطة البداية لمراجعة وتقفيل الحساب
    if (showClosingPickerModal) {
        AccountClosingPickerModal(
            closings = accountClosings,
            transactions = transactions,
            onDismiss = { showClosingPickerModal = false },
            onSelectCurrentCycle = {
                showClosingPickerModal = false
                viewModel.openCurrentCycleClosing()
                onNavigateToClosingReport()
            },
            onSelectTransaction = { selectedTx ->
                showClosingPickerModal = false
                viewModel.openClosingFromTransaction(selectedTx)
                onNavigateToClosingReport()
            },
            onSelectClosingAsStart = { closing ->
                showClosingPickerModal = false
                viewModel.openClosingFromPreviousClosing(closing, viewSavedOnly = false)
                onNavigateToClosingReport()
            },
            onViewSavedClosing = { closing ->
                showClosingPickerModal = false
                viewModel.openClosingFromPreviousClosing(closing, viewSavedOnly = true)
                onNavigateToClosingReport()
            }
        )
    }
}

@Composable
fun BalanceMiniCard(
    title: String,
    amount: Double,
    color: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(color.copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                fontSize = 12.sp,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "${java.text.DecimalFormat("#,##0").format(amount)} ج.م",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = color,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun QuickActionButton(
    title: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color)
    ) {
        Text(
            text = title,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
    }
}
