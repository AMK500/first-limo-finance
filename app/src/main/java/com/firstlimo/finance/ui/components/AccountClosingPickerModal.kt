package com.firstlimo.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.firstlimo.finance.data.local.AccountClosingEntity
import com.firstlimo.finance.data.model.FinancialTransaction
import com.firstlimo.finance.data.model.TransactionType
import com.firstlimo.finance.ui.theme.*
import java.text.DecimalFormat

private sealed class ClosingTimelineEntry(val sortTimestamp: Long) {
    data class ClosingItem(val closing: AccountClosingEntity) : ClosingTimelineEntry(closing.endTimestamp)
    data class TransactionEntry(val transaction: FinancialTransaction) : ClosingTimelineEntry(transaction.timestamp)
}

@Composable
fun AccountClosingPickerModal(
    closings: List<AccountClosingEntity>,
    transactions: List<FinancialTransaction>,
    onDismiss: () -> Unit,
    onSelectCurrentCycle: () -> Unit,
    onSelectTransaction: (FinancialTransaction) -> Unit,
    onSelectClosingAsStart: (AccountClosingEntity) -> Unit,
    onViewSavedClosing: (AccountClosingEntity) -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) } // 0: الكل، 1: التقفيلات السابقة، 2: سجل المعاملات
    val formatter = remember { DecimalFormat("#,##0.00") }

    val unsettledLimoCount = remember(transactions) {
        transactions.count {
            !it.isDeleted && !it.isSettled &&
                (it.type == TransactionType.COLLECTION ||
                    it.type == TransactionType.EXPENSE ||
                    it.type == TransactionType.COMMISSION)
        }
    }

    val timelineEntries = remember(closings, transactions, selectedTab) {
        when (selectedTab) {
            1 -> closings.filter { !it.isDeleted }
                .sortedByDescending { it.endTimestamp }
                .map { ClosingTimelineEntry.ClosingItem(it) }
            2 -> transactions.filter { !it.isDeleted }
                .sortedByDescending { it.timestamp }
                .map { ClosingTimelineEntry.TransactionEntry(it) }
            else -> {
                val cList = closings.filter { !it.isDeleted }.map { ClosingTimelineEntry.ClosingItem(it) }
                val tList = transactions.filter { !it.isDeleted }.map { ClosingTimelineEntry.TransactionEntry(it) }
                (cList + tList).sortedByDescending { it.sortTimestamp }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 12.dp)
                .navigationBarsPadding(),
            shape = RoundedCornerShape(24.dp),
            color = DarkSurface,
            border = BorderStroke(1.dp, DarkCardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // ترويسة النافذة
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(AccentGold.copy(alpha = 0.18f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.FactCheck,
                                contentDescription = null,
                                tint = AccentGold,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "مراجعة وتقفيل الحساب",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = "اختر نقطة البداية من التقفيلات أو المعاملات",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // بطاقة البدء السريع من الدورة المفتوحة حالياً
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectCurrentCycle() },
                    shape = RoundedCornerShape(16.dp),
                    color = BlueLimoNet.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, BlueLimoNet.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayCircleFilled,
                                contentDescription = null,
                                tint = BlueLimoNet,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "تقفيل الدورة الحالية (المفتوحة الآن)",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (closings.isNotEmpty()) {
                                        val last = closings.first()
                                        "منذ آخر تقفيلة (${last.endDateString} • ${last.endTimeString}) • $unsettledLimoCount عملية مفتوحة"
                                    } else {
                                        "حساب كافة العمليات الحالية ($unsettledLimoCount عملية مفتوحة)"
                                    },
                                    fontSize = 11.sp,
                                    color = TextSecondary
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronLeft,
                            contentDescription = null,
                            tint = BlueLimoNet
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // فلاتر القائمة الزمنية
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val tabs = listOf(
                        0 to "الكل (${closings.size + transactions.size})",
                        1 to "التقفيلات (${closings.size})",
                        2 to "المعاملات (${transactions.size})"
                    )
                    tabs.forEach { (idx, label) ->
                        val selected = selectedTab == idx
                        FilterChip(
                            selected = selected,
                            onClick = { selectedTab = idx },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentGold.copy(alpha = 0.2f),
                                selectedLabelColor = AccentGold,
                                containerColor = DarkCardSurface,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // القائمة المرتبة زمنياً لاختيار نقطة البداية
                if (timelineEntries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.HistoryToggleOff,
                                contentDescription = null,
                                tint = TextTertiary,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "لا توجد معاملات أو تقفيلات مسجلة بعد",
                                color = TextSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = timelineEntries,
                            key = { entry ->
                                when (entry) {
                                    is ClosingTimelineEntry.ClosingItem -> "c_${entry.closing.id}"
                                    is ClosingTimelineEntry.TransactionEntry -> "t_${entry.transaction.id}"
                                }
                            }
                        ) { entry ->
                            when (entry) {
                                is ClosingTimelineEntry.ClosingItem -> {
                                    ClosingHistoryCardItem(
                                        closing = entry.closing,
                                        formatter = formatter,
                                        onStartFromHere = { onSelectClosingAsStart(entry.closing) },
                                        onViewReport = { onViewSavedClosing(entry.closing) }
                                    )
                                }
                                is ClosingTimelineEntry.TransactionEntry -> {
                                    TransactionPickerCardItem(
                                        tx = entry.transaction,
                                        formatter = formatter,
                                        onSelect = { onSelectTransaction(entry.transaction) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClosingHistoryCardItem(
    closing: AccountClosingEntity,
    formatter: DecimalFormat,
    onStartFromHere: () -> Unit,
    onViewReport: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onStartFromHere() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
        border = BorderStroke(1.dp, AccentGold.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = AccentGold.copy(alpha = 0.2f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.LockClock,
                                contentDescription = null,
                                tint = AccentGold,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "تقفيلة حساب سابقة",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = AccentGold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${closing.endDateString} • ${closing.endTimeString}",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }

                TextButton(
                    onClick = onViewReport,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = "عرض التقرير",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentBlue
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "الفترة: ${closing.startDateString} (${closing.startTimeString}) ⟵ ${closing.endDateString}",
                        fontSize = 11.sp,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "تحصيل: ${formatter.format(closing.totalCollection)} | مصاريف: ${formatter.format(closing.totalExpense)} | كوميسيون: ${formatter.format(closing.totalCommission)}",
                        fontSize = 11.sp,
                        color = TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${formatter.format(closing.netAmount)} ج.م",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (closing.netAmount >= 0) AccentGold else CrimsonExpense
                    )
                    Text(
                        text = "ابدأ من بعدها",
                        fontSize = 10.sp,
                        color = BlueLimoNet,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun TransactionPickerCardItem(
    tx: FinancialTransaction,
    formatter: DecimalFormat,
    onSelect: () -> Unit
) {
    val badgeColor = when (tx.type) {
        TransactionType.COLLECTION -> EmeraldCollection
        TransactionType.EXPENSE -> CrimsonExpense
        TransactionType.COMMISSION -> PurpleCommission
        TransactionType.PERSONAL_DEPOSIT -> AmberPersonalCash
        TransactionType.PERSONAL_EXPENSE -> CrimsonExpense
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
        border = BorderStroke(1.dp, DarkCardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(badgeColor)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = tx.type.titleArabic,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        if (tx.isSettled) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = EmeraldCollection.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "مقفلة ✓",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldCollection,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    if (tx.notes.isNotBlank()) {
                        Text(
                            text = tx.notes,
                            fontSize = 12.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${tx.dateString} • ${tx.timeString}",
                        fontSize = 11.sp,
                        color = TextTertiary
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${formatter.format(tx.amount)} ج.م",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor
                )
                Text(
                    text = "اختر كبداية",
                    fontSize = 10.sp,
                    color = AccentBlue,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
