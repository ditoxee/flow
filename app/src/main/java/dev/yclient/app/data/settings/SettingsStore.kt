package dev.yclient.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Настройки в DataStore Preferences. */
class SettingsStore(private val dataStore: DataStore<Preferences>) {
    /** Текущие настройки; отсутствующие ключи дают значения по умолчанию [AppSettings]. */
    val settings: Flow<AppSettings> =
        dataStore.data.map { prefs ->
            val defaults = AppSettings()
            AppSettings(
                libertyEnabled = prefs[LIBERTY_ENABLED] ?: defaults.libertyEnabled,
                coverAccentEnabled = prefs[COVER_ACCENT_ENABLED] ?: defaults.coverAccentEnabled,
                themeMode = prefs[THEME_MODE]?.let { ThemeMode.fromStored(it) } ?: defaults.themeMode,
            )
        }

    /** Включает или выключает замену треков из YM Liberty DB. */
    suspend fun setLibertyEnabled(enabled: Boolean) {
        dataStore.edit { it[LIBERTY_ENABLED] = enabled }
    }

    /** Включает или выключает акцент из обложки. */
    suspend fun setCoverAccentEnabled(enabled: Boolean) {
        dataStore.edit { it[COVER_ACCENT_ENABLED] = enabled }
    }

    /** Сохраняет режим темы. */
    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[THEME_MODE] = mode.name }
    }

    private companion object {
        val LIBERTY_ENABLED = booleanPreferencesKey("liberty_enabled")
        val COVER_ACCENT_ENABLED = booleanPreferencesKey("cover_accent_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }
}
