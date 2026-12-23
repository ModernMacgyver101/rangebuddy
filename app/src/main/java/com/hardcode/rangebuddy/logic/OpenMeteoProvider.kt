package com.hardcode.rangebuddy.logic

import com.hardcode.rangebuddy.models.CurrentWeather
import com.hardcode.rangebuddy.models.DailyForecast
import com.hardcode.rangebuddy.models.OpenMeteoResponse
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.Locale
import java.util.concurrent.TimeUnit

interface OpenMeteoService {
    @GET("v1/forecast")
    suspend fun getForecast(
        @Query("latitude") lat: Double,
        @Query("longitude") lon: Double,
        @Query("current") current: String = "temperature_2m,relative_humidity_2m,pressure_msl,surface_pressure,wind_speed_10m,wind_direction_10m,weather_code",
        @Query("daily") daily: String = "weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset",
        @Query("wind_speed_unit") windSpeedUnit: String = "ms",
        @Query("timezone") timezone: String = "auto"
    ): OpenMeteoResponse
}

class OpenMeteoProvider : WeatherProvider {
    override val name: String = "Open-Meteo"

    private val json = Json { ignoreUnknownKeys = true }
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
    private val retrofit = Retrofit.Builder()
        .baseUrl("https://api.open-meteo.com/")
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    private val service = retrofit.create(OpenMeteoService::class.java)

    private fun mapWeatherCode(code: Int): String {
        return when (code) {
            0 -> "Clear sky"
            1 -> "Mainly clear"
            2 -> "Partly cloudy"
            3 -> "Overcast"
            45, 48 -> "Fog"
            51, 53, 55 -> "Drizzle"
            56, 57 -> "Freezing drizzle"
            61, 63, 65 -> "Rain"
            66, 67 -> "Freezing rain"
            71, 73, 75 -> "Snow fall"
            77 -> "Snow grains"
            80, 81, 82 -> "Rain showers"
            85, 86 -> "Snow showers"
            95 -> "Thunderstorm"
            96, 99 -> "Thunderstorm with hail"
            else -> "Unknown"
        }
    }

    override suspend fun fetchWeather(lat: Double, lon: Double): CurrentWeather? {
        return try {
            val response = service.getForecast(lat, lon)
            val current = response.current
            val daily = response.daily

            val count = minOf(
                daily.time.size,
                daily.weather_code.size,
                daily.temperature_2m_max.size,
                daily.temperature_2m_min.size,
                daily.sunrise.size,
                daily.sunset.size
            )

            val forecasts = (0 until count).map { i ->
                DailyForecast(
                    date = daily.time[i],
                    weatherType = mapWeatherCode(daily.weather_code[i]),
                    tempMax = daily.temperature_2m_max[i],
                    tempMin = daily.temperature_2m_min[i],
                    sunrise = daily.sunrise[i].substringAfter("T", daily.sunrise[i]),
                    sunset = daily.sunset[i].substringAfter("T", daily.sunset[i])
                )
            }

            // Use local surface (station) pressure for accurate ballistic air density
            val stationPressure = current.surface_pressure ?: current.pressure_msl

            CurrentWeather(
                temperature = current.temperature_2m,
                pressure = stationPressure,
                seaLevelPressure = current.pressure_msl,
                humidity = current.relative_humidity_2m,
                windSpeed = current.wind_speed_10m, // Requested directly in m/s
                windDirection = current.wind_direction_10m,
                weatherType = mapWeatherCode(current.weather_code),
                locationName = String.format(Locale.US, "GPS (%.4f, %.4f)", lat, lon),
                elevationMeters = response.elevation,
                sunrise = forecasts.firstOrNull()?.sunrise ?: "",
                sunset = forecasts.firstOrNull()?.sunset ?: "",
                tempMaxToday = forecasts.firstOrNull()?.tempMax ?: current.temperature_2m,
                tempMinToday = forecasts.firstOrNull()?.tempMin ?: current.temperature_2m,
                dailyForecasts = forecasts,
                providerName = name
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: retrofit2.HttpException) {
            if (e.code() == 429) {
                lastRateLimitedAtMs = System.currentTimeMillis()
                android.util.Log.w("OpenMeteoProvider", "Open-Meteo HTTP 429 rate-limited; cooling down for 5 min")
            } else {
                android.util.Log.e("OpenMeteoProvider", "HTTP ${e.code()} fetching weather: ${e.message}")
            }
            null
        } catch (e: Exception) {
            android.util.Log.e("OpenMeteoProvider", "Failed to fetch weather: ${e.message}", e)
            null
        }
    }

    fun isInRateLimitCooldown(nowMs: Long = System.currentTimeMillis()): Boolean {
        return lastRateLimitedAtMs > 0L && (nowMs - lastRateLimitedAtMs) < RATE_LIMIT_COOLDOWN_MS
    }

    companion object {
        private const val RATE_LIMIT_COOLDOWN_MS = 5 * 60 * 1000L
        @Volatile
        private var lastRateLimitedAtMs: Long = 0L
    }
}
