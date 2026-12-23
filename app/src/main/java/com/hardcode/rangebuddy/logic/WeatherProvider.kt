package com.hardcode.rangebuddy.logic

import com.hardcode.rangebuddy.models.CurrentWeather

interface WeatherProvider {
    val name: String
    suspend fun fetchWeather(lat: Double, lon: Double): CurrentWeather?
}
