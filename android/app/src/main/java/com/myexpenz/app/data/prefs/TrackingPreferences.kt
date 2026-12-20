package com.myexpenz.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.myexpenz.app.domain.model.PermissionState
import com.myexpenz.app.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "my_expenz_prefs")

data class AppPreferences(
    val onboardingCompleted: Boolean = false,
    val isTrackingPaused: Boolean = false,
    val storedPermissionState: PermissionState = PermissionState.NOT_REQUESTED,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val currency: String = "INR",
)

class TrackingPreferences(private val context: Context) {

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val TRACKING_PAUSED = booleanPreferencesKey("tracking_paused")
        val PERMISSION_STATE = stringPreferencesKey("permission_state")
        val THEME_PREF = stringPreferencesKey("theme_preference")
        val CURRENCY = stringPreferencesKey("currency")
    }

    val preferencesFlow: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        val perm = runCatching {
            PermissionState.valueOf(prefs[Keys.PERMISSION_STATE] ?: PermissionState.NOT_REQUESTED.name)
        }.getOrDefault(PermissionState.NOT_REQUESTED)

        val theme = runCatching {
            ThemePreference.valueOf(prefs[Keys.THEME_PREF] ?: ThemePreference.SYSTEM.name)
        }.getOrDefault(ThemePreference.SYSTEM)

        AppPreferences(
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
            isTrackingPaused = prefs[Keys.TRACKING_PAUSED] ?: false,
            storedPermissionState = perm,
            themePreference = theme,
            currency = prefs[Keys.CURRENCY] ?: "INR",
        )
    }

    suspend fun getSnapshot(): AppPreferences = preferencesFlow.first()

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_DONE] = completed }
    }

    suspend fun setTrackingPaused(paused: Boolean) {
        context.dataStore.edit { it[Keys.TRACKING_PAUSED] = paused }
    }

    suspend fun setPermissionState(state: PermissionState) {
        context.dataStore.edit { it[Keys.PERMISSION_STATE] = state.name }
    }

    suspend fun setThemePreference(preference: ThemePreference) {
        context.dataStore.edit { it[Keys.THEME_PREF] = preference.name }
    }

    suspend fun setCurrency(currency: String) {
        context.dataStore.edit { it[Keys.CURRENCY] = currency }
    }
}
