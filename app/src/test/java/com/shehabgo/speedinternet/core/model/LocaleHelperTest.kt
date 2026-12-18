package com.shehabgo.speedinternet.core.model

import androidx.core.os.LocaleListCompat
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import org.junit.Assert.assertEquals
import org.junit.Test

class LocaleHelperTest {

    @Test
    fun arabicRegionalLocalesResolveToArabicPreservingRegion() {
        val tags = listOf("ar-SA", "ar-EG", "ar-YE", "ar-MA", "ar-IQ", "ar-EG-u-nu-latn")
        for (tag in tags) {
            val resolved = resolveBestSupportedLocale(LocaleListCompat.forLanguageTags(tag))
            assertEquals("Expected Arabic for $tag", "ar", resolved.language)
        }
    }

    @Test
    fun englishLocalesResolveToEnglish() {
        val resolved = resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("en-US,ar-EG"))
        assertEquals("en", resolved.language)
    }

    @Test
    fun multiLanguageListWithUnsupportedFirstFallsBackToArabic() {
        val cases = listOf(
            "ku-IQ,ar-IQ",
            "sv-SE,ar-SA",
            "nb-NO,fi-FI,ar-EG",
        )
        for (tagList in cases) {
            val resolved = resolveBestSupportedLocale(LocaleListCompat.forLanguageTags(tagList))
            assertEquals("Expected fallback to Arabic for [$tagList]", "ar", resolved.language)
        }
    }

    @Test
    fun unsupportedOnlyLocaleListFallsBackToEnglish() {
        val resolved = resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("sv-SE,fi-FI"))
        assertEquals("en", resolved.language)
    }

    @Test
    fun globalSupportedLanguagesResolveNatively() {
        assertEquals("es", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("es-MX")).language)
        assertEquals("pt", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("pt-PT")).language)
        assertEquals("fr", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("fr-MA,ar-MA")).language)
        assertEquals("de", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("de-DE")).language)
        assertEquals("tr", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("tr-TR")).language)
        assertEquals("ru", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("ru-RU")).language)
        assertEquals("hi", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("hi-IN")).language)
        assertEquals("ur", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("ur-PK")).language)
        assertEquals("fa", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("fa-IR")).language)
        assertEquals("bn", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("bn-BD")).language)
        assertEquals("it", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("it-IT")).language)
        assertEquals("vi", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("vi-VN")).language)
        assertEquals("fil", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("tl-PH")).language)
        assertEquals("ms", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("ms-MY")).language)
        assertEquals("th", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("th-TH")).language)
        assertEquals("pl", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("pl-PL")).language)
        assertEquals("ja", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("ja-JP")).language)
        assertEquals("ko", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("ko-KR")).language)
        assertEquals("zh", resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("zh-CN")).language)
        assertEquals(AppLanguage.INDONESIAN, AppLanguage.fromCode("in"))
        assertEquals(AppLanguage.INDONESIAN, AppLanguage.fromCode("id-ID"))
        assertEquals(AppLanguage.FILIPINO, AppLanguage.fromCode("tl-PH"))
        assertEquals(AppLanguage.PORTUGUESE_BR, AppLanguage.fromCode("pt_PT"))
        assertEquals(AppLanguage.CHINESE_SIMPLIFIED, AppLanguage.fromCode("zh-CN"))
    }

    @Test
    fun explicitAppLanguageOverridesSystemLocale() {
        assertEquals("ar", resolveAppLocale(AppLanguage.ARABIC).language)
        assertEquals("en", resolveAppLocale(AppLanguage.ENGLISH).language)
        assertEquals("de", resolveAppLocale(AppLanguage.GERMAN).language)
        assertEquals("ur", resolveAppLocale(AppLanguage.URDU).language)
    }

    @Test
    fun preferencesRespectsAndroid13PerAppLocaleWhenStoredIsSystem() {
        val emptyPrefs = emptyPreferences()
        val mapped = SpeedPreferencesRepository.mapPreferences(
            prefs = emptyPrefs,
            systemPerAppLanguage = AppLanguage.ARABIC,
        )
        assertEquals(AppLanguage.ARABIC, mapped.appLanguage)

        val explicitEnglish = mutablePreferencesOf(
            SpeedPreferencesRepository.Keys.APP_LANGUAGE to AppLanguage.ENGLISH.code,
        )
        val mappedExplicit = SpeedPreferencesRepository.mapPreferences(
            prefs = explicitEnglish,
            systemPerAppLanguage = AppLanguage.ARABIC,
        )
        assertEquals(AppLanguage.ENGLISH, mappedExplicit.appLanguage)
    }
}
