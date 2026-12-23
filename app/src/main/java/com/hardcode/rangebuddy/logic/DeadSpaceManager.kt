package com.hardcode.rangebuddy.logic

import androidx.compose.runtime.mutableStateOf
import org.osmdroid.views.overlay.FolderOverlay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class DeadSpaceManager private constructor() {
    private val _deadSpaceOverlay = MutableStateFlow<FolderOverlay?>(null)
    val deadSpaceOverlay: StateFlow<FolderOverlay?> = _deadSpaceOverlay.asStateFlow()

    fun updateOverlay(overlay: FolderOverlay?) {
        _deadSpaceOverlay.value = overlay
    }

    companion object {
        @Volatile
        private var instance: DeadSpaceManager? = null
        fun getInstance(): DeadSpaceManager {
            return instance ?: synchronized(this) {
                instance ?: DeadSpaceManager().also { instance = it }
            }
        }
    }
}
