package com.thecorporatedeveloper.rentbillbook.core.common

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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

private class LocaleContextWrapper(
    base: Context,
    private val localizedResources: Resources
) : ContextWrapper(base) {
    override fun getResources(): Resources = localizedResources
}

fun Context.withLocale(languageCode: String): Context {
    val locale = Locale.forLanguageTag(languageCode)
    val config = Configuration(resources.configuration)
    config.setLocale(locale)
    val localized = createConfigurationContext(config)
    return LocaleContextWrapper(this, localized.resources)
}

@Composable
fun ProvideAppLocale(languageCode: String, content: @Composable () -> Unit) {
    val baseContext = LocalContext.current
    val localizedContext = remember(baseContext, languageCode) {
        baseContext.withLocale(languageCode)
    }
    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedContext.resources.configuration
    ) {
        content()
    }
}
