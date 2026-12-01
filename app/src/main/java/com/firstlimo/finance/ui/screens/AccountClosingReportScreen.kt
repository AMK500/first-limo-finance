package com.firstlimo.finance.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.firstlimo.finance.data.model.ClosingReportData
import com.firstlimo.finance.data.model.FinancialTransaction
import com.firstlimo.finance.data.model.TransactionType
import com.firstlimo.finance.ui.theme.*
import com.firstlimo.finance.ui.viewmodel.FinancialViewModel
import com.firstlimo.finance.utils.ClosingReportPdfHelper
import java.text.DecimalFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountClosingReportScreen(
    viewModel: FinancialViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val report by viewModel.activeClosingReport.collectAsState()
    val formatter = remember { DecimalFormat("#,##0.00") }

    var showConfirmDialog by remember { mutableStateOf(false) }
    var closingNotes by remember { mutableStateOf("") }

    if (report == null) {
        LaunchedEffect(Unit) {
            onBack()
        }
        return
    }

    val currentReport = report!!

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "تقفيل حساب فرست ليموزين",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        viewModel.clearActiveClosingReport()
                        onBack()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع",
                            tint = TextPrimary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { ClosingReportPdfHelper.sharePdf(context, currentReport) }) {
                        Icon(
                            imageVector = Icons.Default.PictureAsPdf,
                            contentDescription = "مشاركة التقرير PDF",
                            tint = AccentGold
                        )
                    }
                    IconButton(onClick = { ClosingReportPdfHelper.printReport(context, currentReport) }) {
                        Icon(
                            imageVector = Icons.Default.Print,
                            contentDescription = "طباعة التقرير",
                            tint = AccentBlue
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkSurface)
            )
        },
        bottomBar = {
            Surface(
                color = DarkSurface,
                tonalElevation = 8.dp,
                border = BorderStroke(1.dp, DarkCardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!currentReport.isAlreadyClosed) {
                        Button(
                            onClick = { showConfirmDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldCollection)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "تم تقفيل الحساب اليوم",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { ClosingReportPdfHelper.sharePdf(context, currentReport) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, tint = DarkBackground)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("مشاركة PDF", color = DarkBackground, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { ClosingReportPdfHelper.printReport(context, currentReport) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AccentGold)
                            ) {
                                Icon(Icons.Default.Print, contentDescription = null, tint = DarkBackground)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("طباعة", color = DarkBackground, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        },
        containerColor = DarkBackground
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { Spacer(modifier = Modifier.height(6.dp)) }

            // 1. بطاقة العنوان الرئيسي وحالة التقرير
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    border = BorderStroke(1.dp, AccentGold.copy(alpha = 0.45f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF1E293B),
                                        Color(0xFF0F172A)
                                    )
                                )
                            )
                            .padding(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "تقفيل حساب فرست ليموزين",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = AccentGold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (currentReport.isAlreadyClosed) {
                                    EmeraldCollection.copy(alpha = 0.2f)
                                } else {
                                    AccentBlue.copy(alpha = 0.2f)
                                }
                            ) {
                                Text(
                                    text = if (currentReport.isAlreadyClosed) {
                                        "سجل تقفيل محفوظ ومعتمد ✓"
                                    } else {
                                        "جاهز للمراجعة والتقفيل • ${currentReport.includedTransactions.size} عملية"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (currentReport.isAlreadyClosed) EmeraldCollection else AccentBlue,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 2. بطاقة الفترة الزمنية
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
                    border = BorderStroke(1.dp, DarkCardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.DateRange,
                                contentDescription = null,
                                tint = AccentBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "الفترة الزمنية",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        }

                        HorizontalDivider(color = DarkCardBorder)

                        PeriodRow(
                            label = "من تاريخ / ساعة:",
                            value = "${currentReport.startDateString}  •  ${currentReport.startTimeString}"
                        )
                        PeriodRow(
                            label = "إلى تاريخ / ساعة:",
                            value = "${currentReport.endDateString}  •  ${currentReport.endTimeString}"
                        )
                        if (currentReport.startReferenceTitle.isNotBlank()) {
                            Text(
                                text = "نقطة البداية: ${currentReport.startReferenceTitle}",
                                fontSize = 12.sp,
                                color = AccentGold.copy(alpha = 0.9f),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // 3. بطاقات المجاميع: إجمالي التحصيل، إجمالي المصاريف، إجمالي الكوميسيون
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ClosingMetricRowCard(
                        title = "إجمالي التحصيل",
                        amountText = "+ ${formatter.format(currentReport.totalCollection)} ج.م",
                        color = EmeraldCollection,
                        icon = Icons.Default.ArrowDownward
                    )
                    ClosingMetricRowCard(
                        title = "إجمالي المصاريف",
                        amountText = "− ${formatter.format(currentReport.totalExpense)} ج.م",
                        color = CrimsonExpense,
                        icon = Icons.Default.ArrowUpward
                    )
                    ClosingMetricRowCard(
                        title = "إجمالي الكوميسيون (العمولة)",
                        amountText = "− ${formatter.format(currentReport.totalCommission)} ج.م",
                        color = PurpleCommission,
                        icon = Icons.Default.Stars
                    )
                }
            }

            // 4. ملخص الحساب والمعادلة وإبراز الصافي النهائي
            item {
                val netPositive = currentReport.netAmount >= 0
                val netColor = if (netPositive) BlueLimoNet else CrimsonExpense

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
                    border = BorderStroke(1.5.dp, netColor.copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "ملخص الحساب والصافي",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = DarkBackground.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, DarkCardBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "معادلة الحساب: مبلغ التحصيل − المصاريف − الكوميسيون",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextSecondary
                                )
                                Text(
                                    text = "${formatter.format(currentReport.totalCollection)} − ${formatter.format(currentReport.totalExpense)} − ${formatter.format(currentReport.totalCommission)}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AccentGold
                                )
                            }
                        }

                        HorizontalDivider(color = DarkCardBorder)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "الصافي النهائي",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = TextPrimary
                            )
                            Text(
                                text = "${formatter.format(currentReport.netAmount)} ج.م",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = netColor
                            )
                        }
                    }
                }
            }

            // 5. جدول العمليات المسجلة ضمن الفترة
            item {
                Text(
                    text = "العمليات المشمولة في التقرير (${currentReport.includedTransactions.size})",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (currentReport.includedTransactions.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = DarkCardSurface,
                        border = BorderStroke(1.dp, DarkCardBorder)
                    ) {
                        Text(
                            text = "لا توجد عمليات تحصيل أو مصاريف أو كوميسيون مسجلة في هذه الفترة.",
                            fontSize = 13.sp,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(currentReport.includedTransactions, key = { it.id }) { tx ->
                    ClosingReportTransactionRow(tx = tx, formatter = formatter)
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    // نافذة تأكيد التقفيل والتصفير لتجنب الضغط بالخطأ
    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            containerColor = DarkSurface,
            shape = RoundedCornerShape(20.dp),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = null,
                        tint = EmeraldCollection,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "تأكيد تقفيل الحساب اليوم",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "عند التأكيد سيتم تنفيذ الآتي:",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentGold
                    )
                    Text(
                        text = "1. حفظ التقفيلة في سجل التقفيلات بالتاريخ والوقت الحالي والمبالغ المسجلة (الصافي النهائي: ${formatter.format(currentReport.netAmount)} ج.م).\n2. تصفير العدادات الحالية لكل من: التحصيل، المصاريف، الكوميسيون، وصافي فرست ليموزين لتبدأ دورة جديدة من الصفر.",
                        fontSize = 13.sp,
                        color = TextSecondary,
                        lineHeight = 20.sp
                    )
                    OutlinedTextField(
                        value = closingNotes,
                        onValueChange = { closingNotes = it },
                        label = { Text("ملاحظة للتقفيلة (اختياري)", color = TextSecondary, fontSize = 12.sp) },
                        placeholder = { Text("مثال: تقفيل حساب اليوم", color = TextTertiary, fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentBlue,
                            unfocusedBorderColor = DarkCardBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = DarkCardSurface,
                            unfocusedContainerColor = DarkCardSurface
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        viewModel.confirmAccountClosing(notes = closingNotes) {
                            onBack()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldCollection),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("تأكيد التقفيل والتصفير", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("إلغاء", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun PeriodRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 13.sp, color = TextSecondary)
        Text(text = value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
    }
}

@Composable
private fun ClosingMetricRowCard(
    title: String,
    amountText: String,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(color.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }
            Text(
                text = amountText,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = color
            )
        }
    }
}

@Composable
private fun ClosingReportTransactionRow(
    tx: FinancialTransaction,
    formatter: DecimalFormat
) {
    val (color, sign) = when (tx.type) {
        TransactionType.COLLECTION -> EmeraldCollection to "+"
        TransactionType.EXPENSE -> CrimsonExpense to "−"
        TransactionType.COMMISSION -> PurpleCommission to "−"
        else -> TextSecondary to ""
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
        border = BorderStroke(1.dp, DarkCardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(color)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = tx.type.titleArabic,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    if (tx.notes.isNotBlank()) {
                        Text(
                            text = tx.notes,
                            fontSize = 12.sp,
                            color = TextSecondary,
                            maxLines = 2
                        )
                    }
                    Text(
                        text = "${tx.dateString} • ${tx.timeString}",
                        fontSize = 11.sp,
                        color = TextTertiary
                    )
                }
            }
            Text(
                text = "$sign ${formatter.format(tx.amount)} ج.م",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}
