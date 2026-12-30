package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "smart_pdf_prefs")

data class UserPreferences(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val languageCode: String = "en",
    val autoCleanTemp: Boolean = true,
    val defaultTargetKb: Int = 200
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language_code")
        val AUTO_CLEAN = booleanPreferencesKey("auto_clean_temp")
        val DEFAULT_TARGET_KB = stringPreferencesKey("default_target_kb")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val theme = runCatching {
            AppThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: AppThemeMode.SYSTEM.name)
        }.getOrDefault(AppThemeMode.SYSTEM)
        UserPreferences(
            themeMode = theme,
            languageCode = prefs[Keys.LANGUAGE] ?: "en",
            autoCleanTemp = prefs[Keys.AUTO_CLEAN] ?: true,
            defaultTargetKb = prefs[Keys.DEFAULT_TARGET_KB]?.toIntOrNull() ?: 200
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLanguage(code: String) {
        context.dataStore.edit { it[Keys.LANGUAGE] = code }
    }

    suspend fun setAutoCleanTemp(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CLEAN] = enabled }
    }
}
