package com.hardcode.rangebuddy.logic

import com.hardcode.rangebuddy.models.CurrentWeather
import com.hardcode.rangebuddy.models.DailyForecast
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.pow

@Serializable
private data class MetNorwayResponse(
    val geometry: MetNorwayGeometry? = null,
    val properties: MetNorwayProperties
)

@Serializable
private data class MetNorwayGeometry(
    val coordinates: List<Double> = emptyList()
)

@Serializable
private data class MetNorwayProperties(
    val timeseries: List<MetNorwayTimeseries> = emptyList()
)

@Serializable
private data class MetNorwayTimeseries(
    val time: String,
    val data: MetNorwayData
)

@Serializable
private data class MetNorwayData(
    val instant: MetNorwayInstant,
    val next_1_hours: MetNorwayPeriod? = null,
    val next_6_hours: MetNorwayPeriod? = null
)

@Serializable
private data class MetNorwayInstant(
    val details: MetNorwayDetails
)

@Serializable
private data class MetNorwayDetails(
    val air_pressure_at_sea_level: Double? = null,
    val air_temperature: Double? = null,
    val relative_humidity: Double? = null,
    val wind_from_direction: Double? = null,
    val wind_speed: Double? = null
)

@Serializable
private data class MetNorwayPeriod(
    val summary: MetNorwaySummary? = null
)

@Serializable
private data class MetNorwaySummary(
    val symbol_code: String? = null
)

private interface MetNorwayService {
    @GET("weatherapi/locationforecast/2.0/compact")
    suspend fun getForecast(
        @Query("lat") lat: String,
        @Query("lon") lon: String,
        @Header("User-Agent") userAgent: String = "RangeBuddyAndroid/1.0 (https://github.com/hardcode/rangebuddy)"
    ): MetNorwayResponse
}

/**
 * Worldwide, no-API-key weather fallback provider backed by the Norwegian Meteorological Institute
 * (MET Norway Locationforecast 2.0). Automatically engages whenever Open-Meteo is rate-limited
 * (HTTP 429) or temporarily unreachable.
 */
class MetNorwayProvider : WeatherProvider {
    override val name: String = "MET Norway"

    private val json = Json { ignoreUnknownKeys = true }
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val retrofit = Retrofit.Builder()
        .baseUrl("https://api.met.no/")
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    private val service = retrofit.create(MetNorwayService::class.java)

    override suspend fun fetchWeather(lat: Double, lon: Double): CurrentWeather? {
        return try {
            // MET Norway recommends max 4 decimal places for cache friendliness
            val latStr = String.format(Locale.US, "%.4f", lat)
            val lonStr = String.format(Locale.US, "%.4f", lon)
            val response = service.getForecast(latStr, lonStr)
            val series = response.properties.timeseries
            val first = series.firstOrNull() ?: return null
            val details = first.data.instant.details

            val tempC = details.air_temperature ?: return null
            val seaLevelPressure = details.air_pressure_at_sea_level ?: 1013.25
            val humidity = details.relative_humidity ?: 50.0
            val windSpeedMs = details.wind_speed ?: 0.0
            val windDirDeg = details.wind_from_direction ?: 0.0
            val elevM = response.geometry?.coordinates?.getOrNull(2)

            // Derive local station pressure from sea-level pressure & elevation for ballistic air density
            val stationPressure = if (elevM != null) {
                seaLevelToStationPressureHpa(seaLevelPressure, elevM, tempC)
            } else {
                seaLevelPressure
            }

            val symbol = first.data.next_1_hours?.summary?.symbol_code
                ?: first.data.next_6_hours?.summary?.symbol_code
                ?: ""
            val weatherDesc = formatSymbolCode(symbol)

            // Aggregate up to 7 days of min/max temperatures from timeseries
            val dailyMap = LinkedHashMap<String, MutableList<MetNorwayTimeseries>>()
            for (entry in series) {
                val dateKey = entry.time.substringBefore("T")
                dailyMap.getOrPut(dateKey) { mutableListOf() }.add(entry)
            }
            val forecasts = dailyMap.entries.take(7).mapNotNull { (date, entries) ->
                val temps = entries.mapNotNull { it.data.instant.details.air_temperature }
                if (temps.isEmpty()) return@mapNotNull null
                val midSym = entries[entries.size / 2].data.next_6_hours?.summary?.symbol_code
                    ?: entries.first().data.next_1_hours?.summary?.symbol_code
                    ?: ""
                DailyForecast(
                    date = date,
                    weatherType = formatSymbolCode(midSym),
                    tempMax = temps.max(),
                    tempMin = temps.min(),
                    sunrise = "--",
                    sunset = "--"
                )
            }

            CurrentWeather(
                temperature = tempC,
                pressure = stationPressure,
                seaLevelPressure = seaLevelPressure,
                humidity = humidity,
                windSpeed = windSpeedMs,
                windDirection = windDirDeg,
                weatherType = weatherDesc,
                locationName = String.format(Locale.US, "GPS (%.4f, %.4f)", lat, lon),
                elevationMeters = elevM,
                sunrise = "--",
                sunset = "--",
                tempMaxToday = forecasts.firstOrNull()?.tempMax ?: tempC,
                tempMinToday = forecasts.firstOrNull()?.tempMin ?: tempC,
                dailyForecasts = forecasts,
                providerName = name
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("MetNorwayProvider", "Failed to fetch weather: ${e.message}", e)
            null
        }
    }

    companion object {
        fun seaLevelToStationPressureHpa(seaLevelHpa: Double, elevationMeters: Double, tempCelsius: Double): Double {
            val h = elevationMeters.coerceIn(-500.0, 9000.0)
            val denom = tempCelsius + 0.0065 * h + 273.15
            if (denom <= 100.0) return seaLevelHpa
            val factor = (1.0 - (0.0065 * h) / denom).coerceIn(0.1, 1.2)
            return seaLevelHpa * factor.pow(5.257)
        }

        private fun formatSymbolCode(code: String): String {
            val base = code.substringBefore("_")
            return when {
                base.contains("clearsky") -> "Clear sky"
                base.contains("fair") -> "Mostly clear"
                base.contains("partlycloudy") -> "Partly cloudy"
                base.contains("cloudy") -> "Overcast"
                base.contains("fog") -> "Fog"
                base.contains("thunder") -> "Thunderstorm"
                base.contains("heavyrain") -> "Heavy rain"
                base.contains("lightrain") -> "Light rain"
                base.contains("rain") -> "Rain"
                base.contains("snow") -> "Snow"
                base.contains("sleet") -> "Sleet"
                else -> "Current Conditions"
            }
        }
    }
}
