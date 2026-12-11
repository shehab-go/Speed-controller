package com.shehabgo.speedinternet.core.model

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.core.os.ConfigurationCompat
import java.util.Locale

fun resolveAppLocale(appLanguage: AppLanguage): Locale = when (appLanguage) {
    AppLanguage.ARABIC -> Locale.forLanguageTag("ar")
    AppLanguage.ENGLISH -> Locale.forLanguageTag("en")
    AppLanguage.SYSTEM -> {
        ConfigurationCompat.getLocales(Resources.getSystem().configuration)[0]
            ?: Locale.getDefault()
    }
}

fun Context.createLocalizedContext(appLanguage: AppLanguage): Context {
    val locale = resolveAppLocale(appLanguage)
    val baseConfig = resources.configuration
    val config = Configuration(baseConfig).apply {
        setLocale(locale)
        setLayoutDirection(locale)
    }
    return createConfigurationContext(config)
}
