package com.hardcode.rangebuddy.models

import kotlinx.serialization.Serializable

@Serializable
data class WeatherResponse(
    val main: MainWeatherData,
    val wind: WindData,
    val name: String
)

@Serializable
data class MainWeatherData(
    val temp: Double,
    val pressure: Double,
    val humidity: Double
)

@Serializable
data class WindData(
    val speed: Double,
    val deg: Double
)

@Serializable
data class OpenMeteoResponse(
    val elevation: Double? = null,
    val current: OpenMeteoCurrent,
    val daily: OpenMeteoDaily
)

@Serializable
data class OpenMeteoCurrent(
    val temperature_2m: Double,
    val relative_humidity_2m: Double,
    val pressure_msl: Double,
    val surface_pressure: Double? = null,
    val wind_speed_10m: Double,
    val wind_direction_10m: Double,
    val weather_code: Int,
    val time: String
)

@Serializable
data class OpenMeteoDaily(
    val time: List<String>,
    val weather_code: List<Int>,
    val temperature_2m_max: List<Double>,
    val temperature_2m_min: List<Double>,
    val sunrise: List<String>,
    val sunset: List<String>
)

data class DailyForecast(
    val date: String,
    val weatherType: String,
    val tempMax: Double,
    val tempMin: Double,
    val sunrise: String,
    val sunset: String
)

data class CurrentWeather(
    val temperature: Double,          // Celsius
    val pressure: Double,             // Local station pressure in hPa (for ballistics)
    val seaLevelPressure: Double = pressure, // Mean sea-level pressure in hPa
    val humidity: Double,             // %
    val windSpeed: Double,            // m/s
    val windDirection: Double,        // Degrees meteorological (direction wind blows FROM, True North)
    val weatherType: String,
    val locationName: String,
    val elevationMeters: Double? = null,
    val sunrise: String = "",
    val sunset: String = "",
    val tempMaxToday: Double = 0.0,
    val tempMinToday: Double = 0.0,
    val dailyForecasts: List<DailyForecast> = emptyList(),
    val providerName: String = "Unknown",
    val timestamp: Long = System.currentTimeMillis()
)
