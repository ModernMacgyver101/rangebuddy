package com.hardcode.rangebuddy.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hardcode.rangebuddy.logic.LoadoutManager
import com.hardcode.rangebuddy.models.DataRepository
import com.hardcode.rangebuddy.models.SavedLoadout
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LoadoutViewModel(private val loadoutManager: LoadoutManager) : ViewModel() {

    val isSetupCompleted: StateFlow<Boolean?> = loadoutManager.isSetupCompleted
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeLoadout: StateFlow<SavedLoadout> = loadoutManager.activeLoadout
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            SavedLoadout(
                platformName = DataRepository.platforms.first().name,
                caliber = DataRepository.platforms.first().compatibleCalibers.first(),
                ammoName = DataRepository.ammunitionMap[DataRepository.platforms.first().compatibleCalibers.first()]!!.first().name,
                opticName = DataRepository.optics.first().name
            )
        )

    val savedProfiles: StateFlow<List<SavedLoadout>> = loadoutManager.savedProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun saveAndActivate(
        profileName: String,
        platformName: String,
        caliber: String,
        ammoName: String,
        opticName: String,
        zeroRangeMeters: Double,
        sightHeightMm: Double,
        existingId: String? = null,
        onSaved: (() -> Unit)? = null
    ) {
        viewModelScope.launch {
            loadoutManager.saveAndActivateLoadout(
                profileName = profileName,
                platformName = platformName,
                caliber = caliber,
                ammoName = ammoName,
                opticName = opticName,
                zeroRangeMeters = zeroRangeMeters,
                sightHeightMm = sightHeightMm,
                existingId = existingId
            )
            onSaved?.invoke()
        }
    }

    fun selectProfile(profile: SavedLoadout) {
        viewModelScope.launch {
            loadoutManager.selectSavedProfile(profile)
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            loadoutManager.deleteSavedProfile(profileId)
        }
    }
}
