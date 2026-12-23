package com.hardcode.rangebuddy.logic

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.hardcode.rangebuddy.models.DataRepository
import com.hardcode.rangebuddy.models.SavedLoadout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Persists the user's weapon setup (Platform, Caliber, Ammunition, Optic, Zero Range, Sight Height),
 * saved rifle profiles, and precomputed meter-based trajectory tables via DataStore Preferences.
 */
class LoadoutManager private constructor(private val context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    companion object {
        private val ACTIVE_LOADOUT_JSON = stringPreferencesKey("active_loadout_json")
        private val SAVED_PROFILES_JSON = stringPreferencesKey("saved_loadout_profiles_json")
        private val SETUP_COMPLETED = booleanPreferencesKey("weapon_setup_completed")

        @Volatile
        private var instance: LoadoutManager? = null

        fun getInstance(context: Context): LoadoutManager {
            return instance ?: synchronized(this) {
                instance ?: LoadoutManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private fun buildDefaultLoadout(): SavedLoadout {
        val defaultPlatform = DataRepository.platforms.first() // M4 / M4A1 Carbine (14.5")
        val defaultCaliber = defaultPlatform.compatibleCalibers.first()
        val defaultAmmo = DataRepository.ammunitionMap[defaultCaliber]!!.first()
        val defaultOptic = DataRepository.optics.first()
        val sightHeightMm = UnitConverter.inchesToMm(defaultPlatform.defaultSightHeightInches)
        val table = BallisticsEngine.generateTrajectoryTable(
            platform = defaultPlatform,
            ammo = defaultAmmo,
            zeroRangeMeters = defaultPlatform.defaultZeroMeters,
            sightHeightMm = sightHeightMm
        )
        return SavedLoadout(
            id = "default",
            profileName = defaultPlatform.name,
            platformName = defaultPlatform.name,
            caliber = defaultCaliber,
            ammoName = defaultAmmo.name,
            opticName = defaultOptic.name,
            zeroRangeMeters = defaultPlatform.defaultZeroMeters,
            sightHeightMm = sightHeightMm,
            trajectoryTable = table
        )
    }

    val isSetupCompleted: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[SETUP_COMPLETED] ?: false
    }

    val activeLoadout: Flow<SavedLoadout> = context.dataStore.data.map { prefs ->
        val raw = prefs[ACTIVE_LOADOUT_JSON]
        if (raw.isNullOrBlank()) {
            buildDefaultLoadout()
        } else {
            try {
                val parsed = json.decodeFromString<SavedLoadout>(raw)
                // Re-populate trajectory if missing
                if (parsed.trajectoryTable.isEmpty()) {
                    withComputedTrajectory(parsed)
                } else {
                    parsed
                }
            } catch (_: Exception) {
                buildDefaultLoadout()
            }
        }
    }

    val savedProfiles: Flow<List<SavedLoadout>> = context.dataStore.data.map { prefs ->
        val raw = prefs[SAVED_PROFILES_JSON]
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            try {
                json.decodeFromString<List<SavedLoadout>>(raw)
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    private fun withComputedTrajectory(loadout: SavedLoadout): SavedLoadout {
        val platform = DataRepository.findPlatform(loadout.platformName)
        val ammo = DataRepository.findAmmo(loadout.caliber, loadout.ammoName)
        val table = BallisticsEngine.generateTrajectoryTable(
            platform = platform,
            ammo = ammo,
            zeroRangeMeters = loadout.zeroRangeMeters,
            sightHeightMm = loadout.sightHeightMm
        )
        return loadout.copy(
            trajectoryTable = table,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    /**
     * Saves the loadout as active, generates & saves its full meter trajectory table,
     * and upserts it into the saved profiles list.
     */
    suspend fun saveAndActivateLoadout(
        profileName: String,
        platformName: String,
        caliber: String,
        ammoName: String,
        opticName: String,
        zeroRangeMeters: Double,
        sightHeightMm: Double,
        existingId: String? = null
    ): SavedLoadout {
        val id = existingId ?: UUID.randomUUID().toString()
        val resolvedName = profileName.trim().ifEmpty { "$platformName • $ammoName" }
        val completed = withComputedTrajectory(
            SavedLoadout(
                id = id,
                profileName = resolvedName,
                platformName = platformName,
                caliber = caliber,
                ammoName = ammoName,
                opticName = opticName,
                zeroRangeMeters = zeroRangeMeters,
                sightHeightMm = sightHeightMm
            )
        )

        context.dataStore.edit { prefs ->
            prefs[ACTIVE_LOADOUT_JSON] = json.encodeToString(completed)
            prefs[SETUP_COMPLETED] = true

            val existing = prefs[SAVED_PROFILES_JSON]?.let {
                try {
                    json.decodeFromString<List<SavedLoadout>>(it)
                } catch (_: Exception) {
                    emptyList()
                }
            } ?: emptyList()

            val updatedList = existing.filterNot { it.id == completed.id } + completed
            prefs[SAVED_PROFILES_JSON] = json.encodeToString(updatedList)
        }
        return completed
    }

    suspend fun selectSavedProfile(profile: SavedLoadout) {
        val ensured = if (profile.trajectoryTable.isEmpty()) withComputedTrajectory(profile) else profile
        context.dataStore.edit { prefs ->
            prefs[ACTIVE_LOADOUT_JSON] = json.encodeToString(ensured)
            prefs[SETUP_COMPLETED] = true
        }
    }

    suspend fun deleteSavedProfile(profileId: String) {
        context.dataStore.edit { prefs ->
            val existing = prefs[SAVED_PROFILES_JSON]?.let {
                try {
                    json.decodeFromString<List<SavedLoadout>>(it)
                } catch (_: Exception) {
                    emptyList()
                }
            } ?: emptyList()

            val updated = existing.filterNot { it.id == profileId }
            prefs[SAVED_PROFILES_JSON] = json.encodeToString(updated)
        }
    }
}
