package com.firstlimo.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.firstlimo.finance.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

/**
 * حقل قابل للضغط لاختيار التاريخ أو الوقت بدون فتح لوحة المفاتيح
 */
@Composable
fun PickerFieldBox(
    label: String,
    value: String,
    placeholder: String = "",
    icon: ImageVector,
    accentColor: Color = AccentBlue,
    onClick: () -> Unit,
    onClear: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = DarkCardSurface,
        border = BorderStroke(1.dp, DarkCardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = value.ifBlank { placeholder },
                        fontSize = 13.sp,
                        fontWeight = if (value.isNotBlank()) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (value.isNotBlank()) TextPrimary else TextTertiary,
                        maxLines = 1
                    )
                }
            }
            if (onClear != null && value.isNotBlank()) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "مسح",
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * نافذة تقويم لاختيار التاريخ (yyyy-MM-dd)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDatePickerDialog(
    initialDateString: String,
    onDismiss: () -> Unit,
    onDateSelected: (String) -> Unit
) {
    val initialUtcMillis = remember(initialDateString) {
        parseDateToUtcMillis(initialDateString) ?: todayUtcMillis()
    }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = DatePickerDefaults.colors(
            containerColor = DarkSurface
        ),
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = datePickerState.selectedDateMillis ?: initialUtcMillis
                    onDateSelected(formatUtcMillisToDate(millis))
                }
            ) {
                Text("تأكيد", color = AccentBlue, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = TextSecondary)
            }
        }
    ) {
        DatePicker(
            state = datePickerState,
            colors = DatePickerDefaults.colors(
                containerColor = DarkSurface,
                titleContentColor = TextPrimary,
                headlineContentColor = TextPrimary,
                weekdayContentColor = TextSecondary,
                subheadContentColor = TextSecondary,
                navigationContentColor = TextPrimary,
                yearContentColor = TextPrimary,
                currentYearContentColor = AccentBlue,
                selectedYearContentColor = Color.White,
                selectedYearContainerColor = AccentBlue,
                dayContentColor = TextPrimary,
                selectedDayContentColor = Color.White,
                selectedDayContainerColor = AccentBlue,
                todayContentColor = AccentBlue,
                todayDateBorderColor = AccentBlue
            )
        )
    }
}

/**
 * نافذة اختيار الوقت (ساعات، دقائق، AM / PM) مع إمكانية التبديل بين الساعة الدائرية والإدخال الرقمي
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTimePickerDialog(
    initialTimeString: String,
    onDismiss: () -> Unit,
    onTimeSelected: (String) -> Unit
) {
    val (initHour, initMinute) = remember(initialTimeString) {
        parseTimeToHourMinute(initialTimeString)
    }
    val timePickerState = rememberTimePickerState(
        initialHour = initHour,
        initialMinute = initMinute,
        is24Hour = false
    )
    var showDial by remember { mutableStateOf(true) }

    val pickerColors = TimePickerDefaults.colors(
        clockDialColor = DarkCardSurface,
        clockDialSelectedContentColor = Color.White,
        clockDialUnselectedContentColor = TextPrimary,
        selectorColor = AccentBlue,
        containerColor = DarkSurface,
        periodSelectorBorderColor = DarkCardBorder,
        periodSelectorSelectedContainerColor = AccentBlue,
        periodSelectorUnselectedContainerColor = DarkCardSurface,
        periodSelectorSelectedContentColor = Color.White,
        periodSelectorUnselectedContentColor = TextSecondary,
        timeSelectorSelectedContainerColor = AccentBlue.copy(alpha = 0.22f),
        timeSelectorUnselectedContainerColor = DarkCardSurface,
        timeSelectorSelectedContentColor = AccentBlue,
        timeSelectorUnselectedContentColor = TextPrimary
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkSurface,
        titleContentColor = TextPrimary,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "اختر الوقت",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                IconButton(onClick = { showDial = !showDial }) {
                    Icon(
                        imageVector = if (showDial) Icons.Default.Keyboard else Icons.Default.Schedule,
                        contentDescription = if (showDial) "إدخال رقمي" else "الساعة",
                        tint = AccentBlue
                    )
                }
            }
        },
        text = {
            // نثبت اتجاه LTR للساعة حتى تظهر الأرقام و AM/PM بشكل صحيح
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    if (showDial) {
                        TimePicker(
                            state = timePickerState,
                            colors = pickerColors
                        )
                    } else {
                        TimeInput(
                            state = timePickerState,
                            colors = pickerColors
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onTimeSelected(formatHourMinuteToTime(timePickerState.hour, timePickerState.minute))
                }
            ) {
                Text("تأكيد", color = AccentBlue, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = TextSecondary)
            }
        }
    )
}

private fun parseDateToUtcMillis(dateString: String): Long? {
    val clean = dateString.trim()
    if (clean.isEmpty()) return null
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        sdf.parse(clean)?.time
    } catch (_: Exception) {
        null
    }
}

private fun todayUtcMillis(): Long {
    val localCal = Calendar.getInstance()
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(
            localCal.get(Calendar.YEAR),
            localCal.get(Calendar.MONTH),
            localCal.get(Calendar.DAY_OF_MONTH)
        )
    }
    return utcCal.timeInMillis
}

private fun formatUtcMillisToDate(utcMillis: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return sdf.format(Date(utcMillis))
}

private fun parseTimeToHourMinute(timeString: String): Pair<Int, Int> {
    val clean = timeString.trim()
    if (clean.isNotEmpty()) {
        val formats = listOf("hh:mm a", "h:mm a", "HH:mm", "H:mm")
        for (pattern in formats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.ENGLISH)
                val parsed = sdf.parse(clean)
                if (parsed != null) {
                    val cal = Calendar.getInstance().apply { time = parsed }
                    return cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
                }
            } catch (_: Exception) {
            }
        }
    }
    val now = Calendar.getInstance()
    return now.get(Calendar.HOUR_OF_DAY) to now.get(Calendar.MINUTE)
}

private fun formatHourMinuteToTime(hour24: Int, minute: Int): String {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour24)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(cal.time)
}
