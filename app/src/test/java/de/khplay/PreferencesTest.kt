package de.khplay

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class PreferencesTest {
    @Test fun followsSupportedDeviceLocalesAndDefaultsToEnglish() {
        for (tag in listOf("de-DE","de-AT","de-CH","en-US","en-GB")) {
            val locale = Locale.forLanguageTag(tag)
            assertEquals(locale,appLocale(null,locale))
        }
        assertEquals(Locale.ENGLISH,appLocale(null,Locale.JAPANESE))
        assertEquals(Locale.ENGLISH,appLocale(null,Locale.ROOT))
    }

    @Test fun explicitChoiceOverridesDevice() {
        assertEquals(Locale.ENGLISH,appLocale("en",Locale.GERMANY))
        assertEquals(Locale.GERMAN,appLocale("de",Locale.CANADA_FRENCH))
    }
}
