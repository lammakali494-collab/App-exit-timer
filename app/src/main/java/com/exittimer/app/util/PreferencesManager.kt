package com.exittimer.app.util

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.exittimer.app.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "app_exit_timer_prefs")

/**
 * Persists two things across process death / reboot:
 *  - whether monitoring was active (so the BootReceiver can decide whether to restart the
 *    foreground service after device reboot, satisfying "sistem dapat memulihkan status
 *    pemantauan secara aman" — Room already persists the per-app timer configuration
 *    itself, this only persists the on/off switch).
 *  - the selected theme mode (Dark / Light / Follow System).
 */
class PreferencesManager(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val MONITORING_ACTIVE = booleanPreferencesKey("monitoring_active")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val monitoringActiveFlow: Flow<Boolean> =
        appContext.dataStore.data.map { it[Keys.MONITORING_ACTIVE] ?: false }

    val themeModeFlow: Flow<ThemeMode> =
        appContext.dataStore.data.map { prefs ->
            prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.FOLLOW_SYSTEM
        }

    suspend fun setMonitoringActive(active: Boolean) {
        appContext.dataStore.edit { it[Keys.MONITORING_ACTIVE] = active }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        appContext.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }
}
