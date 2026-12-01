package com.firstlimo.finance.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.firstlimo.finance.ui.components.UpToDateDialog
import com.firstlimo.finance.ui.components.UpdateAvailableDialog
import com.firstlimo.finance.ui.theme.*
import com.firstlimo.finance.ui.viewmodel.AuthViewModel
import com.firstlimo.finance.ui.viewmodel.FinancialViewModel
import com.firstlimo.finance.utils.AppPreferencesHelper
import com.firstlimo.finance.utils.AppUsageMode
import com.firstlimo.finance.utils.BiometricHelper
import com.firstlimo.finance.utils.ExportUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    financialViewModel: FinancialViewModel,
    authViewModel: AuthViewModel,
    onBack: () -> Unit,
    onNavigateToAnalytics: () -> Unit,
    onLoggedOut: () -> Unit
) {
    val context = LocalContext.current
    val transactions by financialViewModel.transactions.collectAsState()
    val summary by financialViewModel.financialSummary.collectAsState()
    val availableUpdate by financialViewModel.availableUpdate.collectAsState()
    val showUpToDate by financialViewModel.showUpToDateDialog.collectAsState()
    val downloadProgress by financialViewModel.downloadProgress.collectAsState()
    val backupMessage by financialViewModel.backupStatusMessage.collectAsState()

    var showSignOutConfirm by remember { mutableStateOf(false) }
    var isBiometricActive by remember { mutableStateOf(BiometricHelper.isBiometricEnabled(context)) }
    val featuresConfig by AppPreferencesHelper.configFlow.collectAsState()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "الإعدادات والحساب",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "رجوع",
                            tint = TextPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkSurface)
            )
        },
        containerColor = DarkBackground
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // كارت الحساب
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
                    border = BorderStroke(1.dp, DarkCardBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .background(AccentBlue.copy(alpha = 0.15f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = null,
                                tint = AccentBlue,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = "الحساب المتصل",
                                fontSize = 13.sp,
                                color = TextSecondary
                            )
                            Text(
                                text = authViewModel.currentUserEmail ?: authViewModel.currentUserName ?: "حساب Google متصل",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }

            // قسم تخصيص أقسام التطبيق (وضع الاستخدام)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
                    border = BorderStroke(1.dp, AccentGold.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(AccentGold.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = null,
                                    tint = AccentGold,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "تخصيص أقسام التطبيق",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "اختر طريقة استخدامك للبرنامج (بياناتك لا تُحذف أبداً)",
                                    fontSize = 11.sp,
                                    color = TextSecondary
                                )
                            }
                        }

                        HorizontalDivider(color = DarkCardBorder)

                        // أنماط جاهزة بضغطة واحدة
                        Text(
                            text = "أوضاع استخدام سريعة:",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextSecondary
                        )

                        val quickModes = listOf(
                            AppUsageMode.DRIVER_FULL,
                            AppUsageMode.PERSONAL_GENERAL,
                            AppUsageMode.DEBTS_ONLY
                        )
                        quickModes.forEach { mode ->
                            val isSelected = featuresConfig.usageMode == mode
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        AppPreferencesHelper.applyUsageMode(context, mode)
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) AccentBlue.copy(alpha = 0.14f) else DarkBackground.copy(alpha = 0.5f),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) AccentBlue else DarkCardBorder
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { AppPreferencesHelper.applyUsageMode(context, mode) },
                                        colors = RadioButtonDefaults.colors(
                                            selectedColor = AccentBlue,
                                            unselectedColor = TextTertiary
                                        ),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mode.titleArabic,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) AccentBlue else TextPrimary
                                        )
                                        Text(
                                            text = mode.description,
                                            fontSize = 11.sp,
                                            color = TextSecondary,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = DarkCardBorder)

                        // تحكم يدوي اختياري لكل قسم
                        Text(
                            text = "تحكم يدوي بالأقسام:",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextSecondary
                        )

                        FeatureToggleRow(
                            title = "تفعيل دفتر النقدية",
                            subtitle = "إظهار أو إغلاق تبويب دفتر النقدية بالكامل",
                            icon = Icons.Default.AccountBalanceWallet,
                            iconColor = AccentGold,
                            checked = featuresConfig.showCashLedger,
                            onCheckedChange = { checked ->
                                val ok = AppPreferencesHelper.setShowCashLedger(context, checked)
                                if (!ok) {
                                    Toast.makeText(
                                        context,
                                        "يجب بقاء دفتر واحد على الأقل مفعلاً",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )

                        if (featuresConfig.showCashLedger) {
                            FeatureToggleRow(
                                title = "إظهار أدوات السائقين (فرست ليموزين)",
                                subtitle = "حساب الشركة، الكوميسيون، التقفيل، وحاسبة البنزين",
                                icon = Icons.Default.DirectionsCar,
                                iconColor = BlueLimoNet,
                                checked = featuresConfig.showDriverFeatures,
                                onCheckedChange = { checked ->
                                    AppPreferencesHelper.setShowDriverFeatures(context, checked)
                                }
                            )
                        }

                        FeatureToggleRow(
                            title = "تفعيل دفتر الديون",
                            subtitle = "إظهار أو إغلاق تبويب دفتر الديون والعملاء",
                            icon = Icons.Default.MenuBook,
                            iconColor = AccentBlue,
                            checked = featuresConfig.showDebtsLedger,
                            onCheckedChange = { checked ->
                                val ok = AppPreferencesHelper.setShowDebtsLedger(context, checked)
                                if (!ok) {
                                    Toast.makeText(
                                        context,
                                        "يجب بقاء دفتر واحد على الأقل مفعلاً",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )
                    }
                }
            }

            // قائمة الإعدادات
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
                    border = BorderStroke(1.dp, DarkCardBorder)
                ) {
                    Column {
                        // الرسوم البيانية والإحصائيات
                        SettingsRow(
                            title = "الرسوم البيانية والإحصائيات",
                            subtitle = if (featuresConfig.showDriverFeatures) {
                                "تحليل مرئي للإيرادات، أوجه الصرف، والكوميسيون"
                            } else {
                                "تحليل مرئي للدخل وأوجه الصرف"
                            },
                            icon = Icons.Default.Analytics,
                            iconColor = AccentGold
                        ) {
                            onNavigateToAnalytics()
                        }

                        HorizontalDivider(color = DarkCardBorder)

                        // قفل التطبيق بالبصمة
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(Color(0xFF10B981).copy(alpha = 0.15f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Fingerprint,
                                    contentDescription = null,
                                    tint = EmeraldCollection,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "قفل التطبيق بالبصمة / PIN",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "طلب البصمة لحماية أموالك عند فتح التطبيق",
                                    fontSize = 12.sp,
                                    color = TextSecondary
                                )
                            }

                            Switch(
                                checked = isBiometricActive,
                                onCheckedChange = { checked ->
                                    isBiometricActive = checked
                                    BiometricHelper.setBiometricEnabled(context, checked)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = DarkBackground,
                                    checkedTrackColor = EmeraldCollection
                                )
                            )
                        }

                        HorizontalDivider(color = DarkCardBorder)

                        // فحص التحديثات
                        SettingsRow(
                            title = "التحقق من وجود تحديث جديد",
                            subtitle = "الإصدار الحالي (${financialViewModel.currentAppVersion}) • فحص عبر GitHub",
                            icon = Icons.Default.SystemUpdate,
                            iconColor = AccentBlue
                        ) {
                            financialViewModel.checkForAppUpdates(isManualCheck = true)
                        }

                        HorizontalDivider(color = DarkCardBorder)

                        // تسجيل الخروج
                        SettingsRow(
                            title = "تسجيل الخروج",
                            subtitle = "بياناتك محفوظة محلياً وسحابياً ويمكنك العودة في أي وقت",
                            icon = Icons.Default.Logout,
                            iconColor = CrimsonExpense,
                            isDestructive = true
                        ) {
                            showSignOutConfirm = true
                        }
                    }
                }
            }
        }
    }

    // تنبيه النسخة الاحتياطية
    if (backupMessage != null) {
        AlertDialog(
            onDismissRequest = { financialViewModel.clearBackupMessage() },
            containerColor = DarkSurface,
            title = { Text("النسخ الاحتياطي", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text(backupMessage!!, color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = { financialViewModel.clearBackupMessage() },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                ) {
                    Text("حسناً", color = DarkBackground, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // تنبيه: التطبيق على أحدث إصدار
    if (showUpToDate) {
        UpToDateDialog(
            currentVersion = financialViewModel.currentAppVersion,
            onDismiss = { financialViewModel.dismissUpToDateDialog() }
        )
    }

    // تنبيه: يوجد تحديث جديد
    if (availableUpdate != null) {
        UpdateAvailableDialog(
            release = availableUpdate!!,
            downloadProgress = downloadProgress,
            onUpdateClick = { financialViewModel.startInAppUpdate() },
            onDismiss = { financialViewModel.dismissUpdateDialog() }
        )
    }

    // تأكيد تسجيل الخروج
    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            containerColor = DarkSurface,
            title = { Text("تسجيل الخروج", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("هل ترغب في تسجيل الخروج؟ بياناتك محفوظة بأمان ولن تفقد أي عملية.", color = TextSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutConfirm = false
                        authViewModel.signOut()
                        onLoggedOut()
                    }
                ) {
                    Text("خروج", color = CrimsonExpense, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text("إلغاء", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
fun SettingsRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconColor: Color,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(iconColor.copy(alpha = 0.15f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (isDestructive) CrimsonExpense else TextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = TextSecondary
            )
        }

        Icon(
            imageVector = Icons.Default.ChevronLeft,
            contentDescription = null,
            tint = TextSecondary.copy(alpha = 0.4f)
        )
    }
}

@Composable
private fun FeatureToggleRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconColor: Color,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(iconColor.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = TextSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = DarkBackground,
                checkedTrackColor = iconColor
            )
        )
    }
}
