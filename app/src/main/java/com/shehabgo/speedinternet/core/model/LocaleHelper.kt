package com.shehabgo.speedinternet.core.model

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import android.text.TextUtils
import android.view.View
import androidx.core.os.ConfigurationCompat
import androidx.core.os.LocaleListCompat
import java.util.Locale

private val SUPPORTED_LANGUAGE_PREFIXES = setOf(
    "ar", "en", "es", "pt", "fr", "de", "tr", "ru", "hi", "id", "in", "ur",
    "fa", "bn", "it", "vi", "fil", "tl", "ms", "th", "pl", "ja", "ko", "zh",
)

/**
 * Walks the user's ordered [LocaleListCompat] and returns the first locale whose language
 * is natively translated by the app, preserving regional tags where applicable
 * (e.g. `ar-EG`, `ar-SA`, `en-GB`, `es-MX`, `pt-BR`, `zh-CN`).
 * Falls back to English when no supported language appears.
 */
fun resolveBestSupportedLocale(locales: LocaleListCompat): Locale {
    for (index in 0 until locales.size()) {
        val candidate = locales[index] ?: continue
        val lang = candidate.language.lowercase(Locale.ROOT)
        if (lang in SUPPORTED_LANGUAGE_PREFIXES) {
            return when (lang) {
                "in", "id" -> Locale.forLanguageTag("id")
                "tl", "fil" -> Locale.forLanguageTag("fil")
                "pt" -> Locale.forLanguageTag("pt-BR")
                "zh" -> Locale.forLanguageTag("zh-CN")
                else -> candidate
            }
        }
    }
    return Locale.forLanguageTag("en")
}

/**
 * Resolves the effective [Locale] for the given [appLanguage].
 *
 * When [appLanguage] is [AppLanguage.SYSTEM], prefers the Activity/Context's own
 * [baseConfiguration] locale list (which respects Android 13+ per-app locales, OEM overrides,
 * and multi-language fallback lists) rather than the process-global `Resources.getSystem()`.
 */
fun resolveAppLocale(
    appLanguage: AppLanguage,
    baseConfiguration: Configuration? = null,
): Locale = if (appLanguage == AppLanguage.SYSTEM) {
    val baseLocales = baseConfiguration?.let { ConfigurationCompat.getLocales(it) }
    val effectiveList = if (baseLocales != null && !baseLocales.isEmpty) {
        baseLocales
    } else {
        LocaleListCompat.getAdjustedDefault()
    }
    resolveBestSupportedLocale(effectiveList)
} else {
    Locale.forLanguageTag(appLanguage.code)
}

fun isRtlLocale(locale: Locale): Boolean {
    return TextUtils.getLayoutDirectionFromLocale(locale) == View.LAYOUT_DIRECTION_RTL
}

fun Context.createLocalizedContext(appLanguage: AppLanguage): Context {
    val baseConfig = resources.configuration
    val locale = resolveAppLocale(appLanguage, baseConfig)
    val config = Configuration(baseConfig).apply {
        setLocales(LocaleList(locale))
        setLayoutDirection(locale)
    }
    return createConfigurationContext(config)
}
