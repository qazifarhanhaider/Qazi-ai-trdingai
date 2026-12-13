package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ai.AiEngineMode
import com.example.ai.AppLanguage
import com.example.ai.LogoPositionPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "smart_chart_settings"
)

data class UserSettings(
    val demoModeEnabled: Boolean = false,
    val saveHistoryLocally: Boolean = true,
    val autoHideLogoOnCapture: Boolean = true,
    val strictPrivacyMode: Boolean = true,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val aiEngineMode: AiEngineMode = AiEngineMode.AUTO_FREE,
    val logoPositionPreset: LogoPositionPreset = LogoPositionPreset.MID_RIGHT,
    val customLogoX: Int = -1,
    val customLogoY: Int = -1,
    val logoSizeScale: Float = 1.0f
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DEMO_MODE = booleanPreferencesKey("demo_mode_enabled")
        val SAVE_HISTORY = booleanPreferencesKey("save_history_locally")
        val AUTO_HIDE_CAPTURE = booleanPreferencesKey("auto_hide_logo_on_capture")
        val STRICT_PRIVACY = booleanPreferencesKey("strict_privacy_mode")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val AI_ENGINE_MODE = stringPreferencesKey("ai_engine_mode")
        val LOGO_PRESET = stringPreferencesKey("logo_position_preset")
        val LOGO_X = intPreferencesKey("custom_logo_x")
        val LOGO_Y = intPreferencesKey("custom_logo_y")
        val LOGO_SCALE = floatPreferencesKey("logo_size_scale")
    }

    val settingsFlow: Flow<UserSettings> = context.settingsDataStore.data.map { prefs ->
        UserSettings(
            demoModeEnabled = prefs[Keys.DEMO_MODE] ?: false,
            saveHistoryLocally = prefs[Keys.SAVE_HISTORY] ?: true,
            autoHideLogoOnCapture = prefs[Keys.AUTO_HIDE_CAPTURE] ?: true,
            strictPrivacyMode = prefs[Keys.STRICT_PRIVACY] ?: true,
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE_CODE]),
            aiEngineMode = AiEngineMode.fromName(prefs[Keys.AI_ENGINE_MODE]),
            logoPositionPreset = LogoPositionPreset.fromName(prefs[Keys.LOGO_PRESET]),
            customLogoX = prefs[Keys.LOGO_X] ?: -1,
            customLogoY = prefs[Keys.LOGO_Y] ?: -1,
            logoSizeScale = prefs[Keys.LOGO_SCALE] ?: 1.0f
        )
    }

    suspend fun setDemoMode(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DEMO_MODE] = enabled }
    }

    suspend fun setSaveHistoryLocally(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SAVE_HISTORY] = enabled }
    }

    suspend fun setAutoHideLogoOnCapture(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_HIDE_CAPTURE] = enabled }
    }

    suspend fun setStrictPrivacyMode(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.STRICT_PRIVACY] = enabled }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { it[Keys.LANGUAGE_CODE] = language.code }
    }

    suspend fun setAiEngineMode(mode: AiEngineMode) {
        context.settingsDataStore.edit { it[Keys.AI_ENGINE_MODE] = mode.name }
    }

    suspend fun setLogoPositionPreset(preset: LogoPositionPreset) {
        context.settingsDataStore.edit {
            it[Keys.LOGO_PRESET] = preset.name
            if (preset != LogoPositionPreset.CUSTOM) {
                it[Keys.LOGO_X] = -1
                it[Keys.LOGO_Y] = -1
            }
        }
    }

    suspend fun setCustomLogoCoordinates(x: Int, y: Int) {
        context.settingsDataStore.edit {
            it[Keys.LOGO_PRESET] = LogoPositionPreset.CUSTOM.name
            it[Keys.LOGO_X] = x
            it[Keys.LOGO_Y] = y
        }
    }

    suspend fun setLogoSizeScale(scale: Float) {
        context.settingsDataStore.edit {
            it[Keys.LOGO_SCALE] = scale.coerceIn(0.85f, 1.25f)
        }
    }
}
