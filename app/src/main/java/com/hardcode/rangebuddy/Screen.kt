package com.hardcode.rangebuddy

import kotlinx.serialization.Serializable

sealed interface Screen {
    @Serializable
    data object Main : Screen

    @Serializable
    data object WeaponSetup : Screen

    @Serializable
    data object Tools : Screen

    @Serializable
    data object MOACalculator : Screen

    @Serializable
    data object GPS : Screen

    @Serializable
    data object Settings : Screen

    @Serializable
    data object Weather : Screen
}
