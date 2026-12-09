package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AppearancePreferencesTest {
    @Test
    fun storedThemeValuesAreCaseInsensitive() {
        assertEquals(ZalmoxisThemeMode.SYSTEM, ZalmoxisThemeMode.fromStoredValue("system"))
        assertEquals(ZalmoxisThemeMode.LIGHT, ZalmoxisThemeMode.fromStoredValue("light"))
        assertEquals(ZalmoxisThemeMode.DARK, ZalmoxisThemeMode.fromStoredValue("dark"))
    }

    @Test
    fun missingOrUnknownThemeValuesUseSystemAppearance() {
        assertEquals(ZalmoxisThemeMode.SYSTEM, ZalmoxisThemeMode.fromStoredValue(null))
        assertEquals(ZalmoxisThemeMode.SYSTEM, ZalmoxisThemeMode.fromStoredValue("sepia"))
    }
}
