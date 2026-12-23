package com.hardcode.rangebuddy.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hardcode.rangebuddy.logic.SettingsManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val settingsManager: SettingsManager) : ViewModel() {

    val shortDistanceUnit: StateFlow<String> = settingsManager.shortDistanceUnit
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "meters")

    val longDistanceUnit: StateFlow<String> = settingsManager.longDistanceUnit
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "meters")

    val temperatureUnit: StateFlow<String> = settingsManager.temperatureUnit
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "C")

    val windSpeedUnit: StateFlow<String> = settingsManager.windSpeedUnit
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "m/s")

    val bulletDropUnit: StateFlow<String> = settingsManager.bulletDropUnit
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "cm")

    val guidedMode: StateFlow<Boolean> = settingsManager.guidedMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    fun updateTemperatureUnit(unit: String) {
        viewModelScope.launch {
            settingsManager.updateTemperatureUnit(unit)
        }
    }

    fun updateWindSpeedUnit(unit: String) {
        viewModelScope.launch {
            settingsManager.updateWindSpeedUnit(unit)
        }
    }

    fun updateBulletDropUnit(unit: String) {
        viewModelScope.launch {
            settingsManager.updateBulletDropUnit(unit)
        }
    }

    fun updateGuidedMode(enabled: Boolean) {
        viewModelScope.launch {
            settingsManager.updateGuidedMode(enabled)
        }
    }
}
