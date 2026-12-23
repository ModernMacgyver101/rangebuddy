package com.hardcode.rangebuddy.logic

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsManager(private val context: Context) {

    companion object {
        val SHORT_DISTANCE_UNIT = stringPreferencesKey("short_distance_unit")
        val LONG_DISTANCE_UNIT = stringPreferencesKey("long_distance_unit")
        val TEMPERATURE_UNIT = stringPreferencesKey("temperature_unit")
        val WIND_SPEED_UNIT = stringPreferencesKey("wind_speed_unit")
        val BULLET_DROP_UNIT = stringPreferencesKey("bullet_drop_unit")
        val GUIDED_MODE = booleanPreferencesKey("guided_mode")

        @Volatile
        private var instance: SettingsManager? = null
        fun getInstance(context: Context): SettingsManager {
            return instance ?: synchronized(this) {
                instance ?: SettingsManager(context.applicationContext).also { instance = it }
            }
        }
    }

    // All distance measurements are standardized to meters
    val shortDistanceUnit: Flow<String> = context.dataStore.data.map { "meters" }
    val longDistanceUnit: Flow<String> = context.dataStore.data.map { "meters" }

    val temperatureUnit: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[TEMPERATURE_UNIT] ?: "C"
    }

    val windSpeedUnit: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[WIND_SPEED_UNIT] ?: "m/s"
    }

    val bulletDropUnit: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[BULLET_DROP_UNIT] ?: "cm"
    }

    /** True = Guided (Novice tips & plain-English turret instructions), False = Pro Compact HUD */
    val guidedMode: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[GUIDED_MODE] ?: true
    }

    suspend fun updateShortDistanceUnit(unit: String) {
        context.dataStore.edit { preferences ->
            preferences[SHORT_DISTANCE_UNIT] = unit
        }
    }

    suspend fun updateLongDistanceUnit(unit: String) {
        context.dataStore.edit { preferences ->
            preferences[LONG_DISTANCE_UNIT] = unit
        }
    }

    suspend fun updateTemperatureUnit(unit: String) {
        context.dataStore.edit { preferences ->
            preferences[TEMPERATURE_UNIT] = unit
        }
    }

    suspend fun updateWindSpeedUnit(unit: String) {
        context.dataStore.edit { preferences ->
            preferences[WIND_SPEED_UNIT] = unit
        }
    }

    suspend fun updateBulletDropUnit(unit: String) {
        context.dataStore.edit { preferences ->
            preferences[BULLET_DROP_UNIT] = unit
        }
    }

    suspend fun updateGuidedMode(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[GUIDED_MODE] = enabled
        }
    }
}
