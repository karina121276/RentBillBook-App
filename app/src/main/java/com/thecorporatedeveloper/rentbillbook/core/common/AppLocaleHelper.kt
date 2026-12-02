package com.thecorporatedeveloper.rentbillbook.core.common

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.domain.model.PaymentMethod
import com.thecorporatedeveloper.rentbillbook.domain.model.TenantType
import com.thecorporatedeveloper.rentbillbook.domain.model.UnitType
import java.util.Locale

enum class AppLanguage(val code: String, val nativeName: String, val englishName: String, val samplePreview: String) {
    ENGLISH("en", "English", "English", "Manage properties, bills & payments easily."),
    HINDI("hi", "हिन्दी", "Hindi", "संपत्तियां, बिल और भुगतान आसानी से संभालें।"),
    MARATHI("mr", "मराठी", "Marathi", "मालमत्ता, बिले आणि पेमेंट्स सहज व्यवस्थापित करा.");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

object AppLocaleState {
    @Volatile
    var currentDateLocale: Locale = Locale.ENGLISH
}

val LocalAppLocale = compositionLocalOf<Locale> { Locale.ENGLISH }

fun appDateLocaleFor(languageCode: String?): Locale = when (AppLanguage.fromCode(languageCode)) {
    AppLanguage.ENGLISH -> Locale.ENGLISH
    AppLanguage.HINDI -> Locale.forLanguageTag("hi-IN")
    AppLanguage.MARATHI -> Locale.forLanguageTag("mr-IN")
}

private class LocaleContextWrapper(
    base: Context,
    private val localizedResources: Resources
) : ContextWrapper(base) {
    override fun getResources(): Resources = localizedResources
    override fun getAssets(): AssetManager = localizedResources.assets
}

fun Context.withLocale(languageCode: String): Context {
    var unwrapped: Context = this
    while (unwrapped is LocaleContextWrapper) {
        unwrapped = unwrapped.baseContext
    }
    val normalized = AppLanguage.fromCode(languageCode).code
    val locale = Locale.forLanguageTag(normalized)
    val config = Configuration(unwrapped.resources.configuration)
    config.setLocale(locale)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        config.setLocales(LocaleList(locale))
    }
    val localized = unwrapped.createConfigurationContext(config)
    return LocaleContextWrapper(unwrapped, localized.resources)
}

@Composable
fun ProvideAppLocale(languageCode: String, content: @Composable () -> Unit) {
    val baseContext = LocalContext.current
    val dateLocale = remember(languageCode) {
        appDateLocaleFor(languageCode)
    }
    AppLocaleState.currentDateLocale = dateLocale
    val localizedContext = remember(baseContext, languageCode) {
        baseContext.withLocale(languageCode)
    }
    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedContext.resources.configuration,
        LocalAppLocale provides dateLocale
    ) {
        content()
    }
}

@Composable
fun UnitType.localizedLabel(): String = when (this) {
    UnitType.ROOM -> stringResource(R.string.unit_type_room)
    UnitType.FLAT -> stringResource(R.string.unit_type_flat)
    UnitType.SHOP -> stringResource(R.string.unit_type_shop)
    UnitType.OFFICE -> stringResource(R.string.unit_type_office)
}

@Composable
fun TenantType.localizedLabel(): String = when (this) {
    TenantType.INDIVIDUAL -> stringResource(R.string.tenant_type_individual)
    TenantType.FAMILY -> stringResource(R.string.tenant_type_family)
    TenantType.BACHELORS -> stringResource(R.string.tenant_type_bachelors)
    TenantType.OFFICIALS -> stringResource(R.string.tenant_type_officials)
    TenantType.BUSINESS -> stringResource(R.string.tenant_type_business)
}

@Composable
fun PaymentMethod.localizedLabel(): String = when (this) {
    PaymentMethod.UPI -> stringResource(R.string.payment_method_upi)
    PaymentMethod.CASH -> stringResource(R.string.payment_method_cash)
    PaymentMethod.BANK_TRANSFER -> stringResource(R.string.payment_method_bank_transfer)
    PaymentMethod.CHEQUE -> stringResource(R.string.payment_method_cheque)
    PaymentMethod.OTHER -> stringResource(R.string.payment_method_other)
}

@Composable
fun localizedPaymentDisplayStatus(payment: PaymentEntity): String = when {
    payment.paymentStatus == "REVERSED" -> stringResource(R.string.payment_status_reversed)
    payment.paymentStatus == "REJECTED" -> stringResource(R.string.payment_status_rejected)
    payment.syncStatus != "SYNCED" || payment.paymentStatus == "PENDING" ->
        stringResource(R.string.sync_pending)
    else -> stringResource(R.string.payment_status_confirmed)
}

@Composable
fun localizedAuditAction(actionType: String): String = when (actionType.uppercase(Locale.US)) {
    "CREATE" -> stringResource(R.string.audit_action_create)
    "UPDATE" -> stringResource(R.string.audit_action_update)
    "DELETE" -> stringResource(R.string.audit_action_delete)
    "BILL_GENERATED" -> stringResource(R.string.audit_action_bill_generated)
    "BILL_CORRECTED" -> stringResource(R.string.audit_action_bill_corrected)
    else -> actionType
}
