package com.hardcode.rangebuddy.models

import kotlinx.serialization.Serializable

@Serializable
data class ElevationResponse(
    val elevation: List<Double>
)

data class ElevationPoint(
    val latitude: Double,
    val longitude: Double,
    val elevation: Double
)

enum class VisibilityState {
    /** Ground surface is directly visible from the shooter's eye height. */
    VISIBLE,
    /** Ground is occluded by terrain, but a standing target (e.g. 1.7m) clears the horizon. */
    PARTIAL_DEFILADE,
    /** Complete dead space: even a standing target is concealed behind intervening terrain. */
    DEAD_SPACE
}

data class DeadSpaceCellResult(
    val point: ElevationPoint,
    val distanceMeters: Double,
    val state: VisibilityState,
    val hiddenDepthMeters: Double
)
