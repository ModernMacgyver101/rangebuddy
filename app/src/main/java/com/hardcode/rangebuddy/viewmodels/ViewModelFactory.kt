package com.hardcode.rangebuddy.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.hardcode.rangebuddy.logic.LoadoutManager
import com.hardcode.rangebuddy.logic.SettingsManager

class ViewModelFactory(
    private val settingsManager: SettingsManager,
    private val loadoutManager: LoadoutManager
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
                SettingsViewModel(settingsManager) as T
            modelClass.isAssignableFrom(LoadoutViewModel::class.java) ->
                LoadoutViewModel(loadoutManager) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
