package com.example.core.config

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AccentPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.hisabNexaStore: DataStore<Preferences> by preferencesDataStore(name = "hisabnexa_prefs")

data class UserPreferences(
    val accessToken: String = "",
    val refreshToken: String = "",
    val userId: String = "",
    val phone: String = "",
    val activeBusinessId: String = "",
    val isDarkMode: Boolean = false,
    val accentPreset: AccentPreset = AccentPreset.DEEP_BLUE,
    val languageCode: String = "bn"
)

class PreferencesManager(private val context: Context) {

    private object Keys {
        val ACCESS_TOKEN = stringPreferencesKey("access_token")
        val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        val USER_ID = stringPreferencesKey("user_id")
        val PHONE = stringPreferencesKey("user_phone")
        val EMAIL_LEGACY = stringPreferencesKey("user_email")
        val BUSINESS_ID = stringPreferencesKey("active_business_id")
        val DARK_MODE = booleanPreferencesKey("is_dark_mode")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val LANGUAGE = stringPreferencesKey("language_code")
    }

    val preferencesFlow: Flow<UserPreferences> = context.hisabNexaStore.data.map { prefs ->
        val accentKey = prefs[Keys.ACCENT_COLOR] ?: AccentPreset.DEEP_BLUE.key
        UserPreferences(
            accessToken = prefs[Keys.ACCESS_TOKEN].orEmpty(),
            refreshToken = prefs[Keys.REFRESH_TOKEN].orEmpty(),
            userId = prefs[Keys.USER_ID].orEmpty(),
            phone = prefs[Keys.PHONE].orEmpty(),
            activeBusinessId = prefs[Keys.BUSINESS_ID].orEmpty(),
            isDarkMode = prefs[Keys.DARK_MODE] ?: false,
            accentPreset = AccentPreset.entries.find { it.key == accentKey } ?: AccentPreset.DEEP_BLUE,
            languageCode = prefs[Keys.LANGUAGE] ?: "bn"
        )
    }

    suspend fun current(): UserPreferences = preferencesFlow.first()

    suspend fun saveSession(accessToken: String, refreshToken: String, userId: String, phone: String) {
        context.hisabNexaStore.edit { prefs ->
            prefs[Keys.ACCESS_TOKEN] = accessToken
            prefs[Keys.REFRESH_TOKEN] = refreshToken
            prefs[Keys.USER_ID] = userId
            prefs[Keys.PHONE] = phone
            prefs.remove(Keys.EMAIL_LEGACY)
        }
    }

    suspend fun saveActiveBusiness(businessId: String) {
        context.hisabNexaStore.edit { prefs ->
            prefs[Keys.BUSINESS_ID] = businessId
        }
    }

    suspend fun clearSession() {
        context.hisabNexaStore.edit { prefs ->
            prefs.remove(Keys.ACCESS_TOKEN)
            prefs.remove(Keys.REFRESH_TOKEN)
            prefs.remove(Keys.USER_ID)
            prefs.remove(Keys.PHONE)
            prefs.remove(Keys.EMAIL_LEGACY)
            prefs.remove(Keys.BUSINESS_ID)
        }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.hisabNexaStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        context.hisabNexaStore.edit { it[Keys.ACCENT_COLOR] = preset.key }
    }

    suspend fun setLanguage(code: String) {
        context.hisabNexaStore.edit { it[Keys.LANGUAGE] = code }
    }
}
