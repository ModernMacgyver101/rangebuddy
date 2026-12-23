package com.hardcode.rangebuddy.logic

import com.hardcode.rangebuddy.models.CurrentWeather
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit

class WeatherManager(
    private val providers: List<WeatherProvider> = listOf(
        OpenMeteoProvider(),
        MetNorwayProvider(),
        OpenWeatherMapProvider()
    )
) {
    private var activeProviderIndex = 0
    private val fetchMutex = Mutex()
    private val networkScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _currentWeather = MutableStateFlow<CurrentWeather?>(null)
    val currentWeather: StateFlow<CurrentWeather?> = _currentWeather.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var lastFetchLat: Double? = null
    private var lastFetchLon: Double? = null
    private var lastFetchTimeMs: Long = 0L
    private var lastAttemptTimeMs: Long = 0L
    private var consecutiveFailures: Int = 0

    /**
     * Fetches weather safely without spamming APIs on GPS jitter or cancelling mid-request
     * when navigating between Compose screens.
     *
     * - Skips automatic refreshes if moved < 1 km and < 10 min since last success.
     * - Enforces an exponential backoff cooldown (30s -> 60s -> 120s) after failed auto-attempts.
     * - Automatically skips Open-Meteo while in 429 cooldown and falls back to MET Norway.
     */
    suspend fun fetchWeather(lat: Double, lon: Double, force: Boolean = false) {
        // Launch on application-scoped networkScope so leaving a screen never aborts an active fetch
        val job = networkScope.launch {
            fetchMutex.withLock {
                val now = System.currentTimeMillis()
                val prevLat = lastFetchLat
                val prevLon = lastFetchLon

                if (!force) {
                    // 1. Skip if we already have fresh weather near this location
                    if (prevLat != null && prevLon != null && _currentWeather.value != null) {
                        val movedKm = DeadSpaceCalculator.calculateDistanceKm(prevLat, prevLon, lat, lon)
                        val elapsedMs = now - lastFetchTimeMs
                        if (movedKm < 1.0 && elapsedMs < CACHE_TTL_MS) {
                            return@withLock
                        }
                    }

                    // 2. Prevent retry storms on GPS ticks when offline or rate-limited
                    if (consecutiveFailures > 0) {
                        val backoffMs = (BASE_FAILURE_COOLDOWN_MS * (1L shl (consecutiveFailures - 1).coerceAtMost(2)))
                            .coerceAtMost(MAX_FAILURE_COOLDOWN_MS)
                        if (now - lastAttemptTimeMs < backoffMs) {
                            return@withLock
                        }
                    }
                }

                lastAttemptTimeMs = now
                _isLoading.value = true
                _errorMessage.value = null

                val orderedProviders = buildProviderOrder(now)
                for (provider in orderedProviders) {
                    if (provider is OpenWeatherMapProvider && !provider.isConfigured()) continue
                    android.util.Log.d("WeatherManager", "Fetching weather for $lat, $lon using ${provider.name}")
                    val result = provider.fetchWeather(lat, lon)
                    if (result != null) {
                        _currentWeather.value = result
                        lastFetchLat = lat
                        lastFetchLon = lon
                        lastFetchTimeMs = System.currentTimeMillis()
                        consecutiveFailures = 0
                        _errorMessage.value = null
                        _isLoading.value = false
                        return@withLock
                    }
                }

                consecutiveFailures++
                _errorMessage.value = if (_currentWeather.value != null) {
                    "Using cached weather (network unavailable)."
                } else {
                    "Unable to fetch weather. Check internet connection or enter conditions manually."
                }
                _isLoading.value = false
            }
        }
        job.join()
    }

    private fun buildProviderOrder(nowMs: Long): List<WeatherProvider> {
        if (providers.isEmpty()) return emptyList()
        val ordered = mutableListOf<WeatherProvider>()
        val deferred = mutableListOf<WeatherProvider>()

        // Start from activeProviderIndex and wrap around
        for (offset in providers.indices) {
            val provider = providers[(activeProviderIndex + offset) % providers.size]
            if (provider is OpenMeteoProvider && provider.isInRateLimitCooldown(nowMs)) {
                deferred.add(provider)
            } else {
                ordered.add(provider)
            }
        }
        // Only try rate-limited Open-Meteo last if all other providers failed
        ordered.addAll(deferred)
        return ordered
    }

    fun setActiveProvider(name: String) {
        val index = providers.indexOfFirst { it.name == name }
        if (index != -1) {
            activeProviderIndex = index
        }
    }

    companion object {
        private const val CACHE_TTL_MS = 10 * 60 * 1000L
        private const val BASE_FAILURE_COOLDOWN_MS = 30_000L
        private const val MAX_FAILURE_COOLDOWN_MS = 120_000L

        @Volatile
        private var instance: WeatherManager? = null
        fun getInstance(): WeatherManager {
            return instance ?: synchronized(this) {
                instance ?: WeatherManager().also { instance = it }
            }
        }
    }
}

class OpenWeatherMapProvider(
    private val apiKey: String = ""
) : WeatherProvider {
    override val name: String = "OpenWeatherMap"
    private val baseUrl = "https://api.openweathermap.org/data/2.5/"
    private val json = Json { ignoreUnknownKeys = true }

    fun isConfigured(): Boolean = apiKey.isNotBlank() && apiKey != "YOUR_API_KEY_HERE"

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        })
        .build()

    private val retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    private val service = retrofit.create(WeatherService::class.java)

    override suspend fun fetchWeather(lat: Double, lon: Double): CurrentWeather? {
        if (!isConfigured()) return null
        return try {
            val response = service.getCurrentWeather(lat, lon, apiKey)
            CurrentWeather(
                temperature = response.main.temp,
                pressure = response.main.pressure,
                seaLevelPressure = response.main.pressure,
                humidity = response.main.humidity,
                windSpeed = response.wind.speed,
                windDirection = response.wind.deg,
                weatherType = "Current Conditions",
                locationName = response.name,
                providerName = name
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("OpenWeatherMapProvider", "Failed to fetch weather: ${e.message}", e)
            null
        }
    }
}
