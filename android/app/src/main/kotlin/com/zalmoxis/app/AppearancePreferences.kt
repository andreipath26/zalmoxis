package com.zalmoxis.app

import android.content.Context
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf

/** User-selectable app appearance, persisted in one shared preference store. */
internal enum class ZalmoxisThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    companion object {
        fun fromStoredValue(value: String?): ZalmoxisThemeMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: SYSTEM
    }
}

/**
 * The app-wide appearance source of truth. Settings and the application shell must use
 * [get] so a change is immediately visible everywhere and survives process restarts.
 */
internal class ZalmoxisAppearancePreferences private constructor(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )
    private val mutableThemeMode = mutableStateOf(
        ZalmoxisThemeMode.fromStoredValue(preferences.getString(THEME_MODE_KEY, null)),
    )

    val themeMode: State<ZalmoxisThemeMode> = mutableThemeMode

    fun setThemeMode(mode: ZalmoxisThemeMode) {
        preferences.edit().putString(THEME_MODE_KEY, mode.name).apply()
        mutableThemeMode.value = mode
    }

    companion object {
        const val PREFERENCES_NAME = "zalmoxis_appearance"
        const val THEME_MODE_KEY = "theme_mode"

        @Volatile
        private var instance: ZalmoxisAppearancePreferences? = null

        fun get(context: Context): ZalmoxisAppearancePreferences =
            instance ?: synchronized(this) {
                instance ?: ZalmoxisAppearancePreferences(context).also { instance = it }
            }
    }
}
