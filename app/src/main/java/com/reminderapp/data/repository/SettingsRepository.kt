package com.reminderapp.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.reminderapp.domain.model.NotificationMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class ThemePalette(val label: String) {
    GLASS("Liquid Glass"),
    OCEAN("Ocean Teal"),
    INDIGO("Indigo"),
    COASTAL("Terracotta"),
    DYNAMIC("Dynamic")
}

data class AppSettings(
    val defaultNotificationMode: NotificationMode = NotificationMode.NOTIFICATION,
    val defaultSnoozeDuration: Int = 10, // minutes
    val speechLanguage: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themePalette: ThemePalette = ThemePalette.GLASS
)

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val DEFAULT_MODE = stringPreferencesKey("default_notification_mode")
    private val DEFAULT_SNOZE = intPreferencesKey("default_snooze_duration")
    private val SPEECH_LANGUAGE = stringPreferencesKey("speech_language")
    private val THEME_MODE = stringPreferencesKey("theme_mode")
    private val THEME_PALETTE = stringPreferencesKey("theme_palette")

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val mode = prefs[DEFAULT_MODE]?.let { raw ->
            runCatching { NotificationMode.valueOf(raw) }.getOrNull()
        } ?: NotificationMode.NOTIFICATION
        val themeMode = prefs[THEME_MODE]?.let { raw ->
            runCatching { ThemeMode.valueOf(raw) }.getOrNull()
        } ?: ThemeMode.SYSTEM
        val themePalette = prefs[THEME_PALETTE]?.let { raw ->
            runCatching { ThemePalette.valueOf(raw) }.getOrNull()
        } ?: ThemePalette.GLASS
        AppSettings(
            defaultNotificationMode = mode,
            defaultSnoozeDuration = prefs[DEFAULT_SNOZE] ?: 10,
            speechLanguage = prefs[SPEECH_LANGUAGE] ?: "",
            themeMode = themeMode,
            themePalette = themePalette
        )
    }

    suspend fun setDefaultNotificationMode(mode: NotificationMode) {
        context.dataStore.edit { it[DEFAULT_MODE] = mode.name }
    }

    suspend fun setDefaultSnoozeDuration(minutes: Int) {
        context.dataStore.edit { it[DEFAULT_SNOZE] = minutes }
    }

    suspend fun setSpeechLanguage(languageTag: String) {
        context.dataStore.edit { it[SPEECH_LANGUAGE] = languageTag }
    }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        context.dataStore.edit { it[THEME_MODE] = themeMode.name }
    }

    suspend fun setThemePalette(themePalette: ThemePalette) {
        context.dataStore.edit { it[THEME_PALETTE] = themePalette.name }
    }
}
