package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.AppLanguage
import com.example.core.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "otg_print_prefs")

class AppPreferences(private val context: Context) {
  private val keyLanguage = stringPreferencesKey("app_language")
  private val keyTheme = stringPreferencesKey("theme_mode")

  /** Default language is Persian RTL per user selection. */
  val language: Flow<AppLanguage> =
    context.settingsDataStore.data.map { prefs ->
      val code = prefs[keyLanguage] ?: AppLanguage.PERSIAN.code
      AppLanguage.entries.firstOrNull { it.code == code } ?: AppLanguage.PERSIAN
    }

  val themeMode: Flow<ThemeMode> =
    context.settingsDataStore.data.map { prefs ->
      val raw = prefs[keyTheme] ?: ThemeMode.SYSTEM.name
      runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)
    }

  suspend fun setLanguage(language: AppLanguage) {
    context.settingsDataStore.edit { prefs -> prefs[keyLanguage] = language.code }
  }

  suspend fun setThemeMode(mode: ThemeMode) {
    context.settingsDataStore.edit { prefs -> prefs[keyTheme] = mode.name }
  }
}
