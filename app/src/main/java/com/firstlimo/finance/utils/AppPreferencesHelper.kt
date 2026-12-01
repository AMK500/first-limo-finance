package com.firstlimo.finance.utils

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class AppUsageMode(val titleArabic: String, val description: String) {
    DRIVER_FULL(
        titleArabic = "وضع السائق (النظام الكامل)",
        description = "دفتر الديون + دفتر النقدية بحساب الشركة والكوميسيون وحاسبة المشاوير"
    ),
    PERSONAL_GENERAL(
        titleArabic = "حساب شخصي وتجاري عام",
        description = "دفتر الديون + النقدية الشخصية (بدون حساب الشركة والكوميسيون وحاسبة البنزين)"
    ),
    DEBTS_ONLY(
        titleArabic = "دفتر الديون فقط",
        description = "إغلاق دفتر النقدية بالكامل والتركيز على دفتر الديون والحسابات فقط"
    ),
    CUSTOM(
        titleArabic = "وضع مخصص",
        description = "تحكم يدوي مخصص في الأقسام الظاهرة"
    )
}

data class AppFeaturesConfig(
    val usageMode: AppUsageMode = AppUsageMode.DRIVER_FULL,
    val showCashLedger: Boolean = true,
    val showDebtsLedger: Boolean = true,
    val showDriverFeatures: Boolean = true
)

/**
 * مدير تفضيلات واجهة التطبيق وتخصيص الأقسام حسب طبيعة عمل المستخدم
 */
object AppPreferencesHelper {

    private const val PREFS_NAME = "app_customization_prefs"
    private const val KEY_SHOW_CASH_LEDGER = "show_cash_ledger"
    private const val KEY_SHOW_DEBTS_LEDGER = "show_debts_ledger"
    private const val KEY_SHOW_DRIVER_FEATURES = "show_driver_features"

    private val _configFlow = MutableStateFlow(AppFeaturesConfig())
    val configFlow: StateFlow<AppFeaturesConfig> = _configFlow

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var showCash = prefs.getBoolean(KEY_SHOW_CASH_LEDGER, true)
        var showDebts = prefs.getBoolean(KEY_SHOW_DEBTS_LEDGER, true)
        val showDriver = prefs.getBoolean(KEY_SHOW_DRIVER_FEATURES, true)

        // حماية: التأكد من بقاء دفتر واحد على الأقل مفعلاً
        if (!showCash && !showDebts) {
            showDebts = true
        }

        _configFlow.value = buildConfig(showCash, showDebts, showDriver)
    }

    fun applyUsageMode(context: Context, mode: AppUsageMode) {
        when (mode) {
            AppUsageMode.DRIVER_FULL -> saveAndEmit(context, showCash = true, showDebts = true, showDriver = true)
            AppUsageMode.PERSONAL_GENERAL -> saveAndEmit(context, showCash = true, showDebts = true, showDriver = false)
            AppUsageMode.DEBTS_ONLY -> saveAndEmit(context, showCash = false, showDebts = true, showDriver = false)
            AppUsageMode.CUSTOM -> Unit
        }
    }

    fun setShowCashLedger(context: Context, enabled: Boolean): Boolean {
        val current = _configFlow.value
        if (!enabled && !current.showDebtsLedger) {
            return false
        }
        saveAndEmit(
            context = context,
            showCash = enabled,
            showDebts = current.showDebtsLedger,
            showDriver = current.showDriverFeatures
        )
        return true
    }

    fun setShowDebtsLedger(context: Context, enabled: Boolean): Boolean {
        val current = _configFlow.value
        if (!enabled && !current.showCashLedger) {
            return false
        }
        saveAndEmit(
            context = context,
            showCash = current.showCashLedger,
            showDebts = enabled,
            showDriver = current.showDriverFeatures
        )
        return true
    }

    fun setShowDriverFeatures(context: Context, enabled: Boolean) {
        val current = _configFlow.value
        saveAndEmit(
            context = context,
            showCash = current.showCashLedger,
            showDebts = current.showDebtsLedger,
            showDriver = enabled
        )
    }

    private fun saveAndEmit(
        context: Context,
        showCash: Boolean,
        showDebts: Boolean,
        showDriver: Boolean
    ) {
        val safeDebts = if (!showCash && !showDebts) true else showDebts
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_SHOW_CASH_LEDGER, showCash)
            .putBoolean(KEY_SHOW_DEBTS_LEDGER, safeDebts)
            .putBoolean(KEY_SHOW_DRIVER_FEATURES, showDriver)
            .apply()
        _configFlow.value = buildConfig(showCash, safeDebts, showDriver)
    }

    private fun buildConfig(
        showCash: Boolean,
        showDebts: Boolean,
        showDriver: Boolean
    ): AppFeaturesConfig {
        val mode = when {
            !showCash && showDebts -> AppUsageMode.DEBTS_ONLY
            showCash && showDebts && showDriver -> AppUsageMode.DRIVER_FULL
            showCash && showDebts && !showDriver -> AppUsageMode.PERSONAL_GENERAL
            else -> AppUsageMode.CUSTOM
        }
        return AppFeaturesConfig(
            usageMode = mode,
            showCashLedger = showCash,
            showDebtsLedger = showDebts,
            showDriverFeatures = showDriver
        )
    }
}
