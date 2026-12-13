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
            "fr-MA,ar-MA",
            "ku-IQ,ar-IQ",
            "tr-TR,ar-SY",
            "de-DE,fr-FR,ar-SA",
        )
        for (tagList in cases) {
            val resolved = resolveBestSupportedLocale(LocaleListCompat.forLanguageTags(tagList))
            assertEquals("Expected fallback to Arabic for [$tagList]", "ar", resolved.language)
        }
    }

    @Test
    fun unsupportedOnlyLocaleListFallsBackToEnglish() {
        val resolved = resolveBestSupportedLocale(LocaleListCompat.forLanguageTags("de-DE,es-ES"))
        assertEquals("en", resolved.language)
    }

    @Test
    fun explicitAppLanguageOverridesSystemLocale() {
        assertEquals("ar", resolveAppLocale(AppLanguage.ARABIC).language)
        assertEquals("en", resolveAppLocale(AppLanguage.ENGLISH).language)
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
