package com.hardcode.rangebuddy.logic

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.hardcode.rangebuddy.models.ElevationResponse
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.*

interface ElevationService {
    @GET("v1/elevation")
    suspend fun getElevation(
        @Query("latitude") latitudes: String,
        @Query("longitude") longitudes: String
    ): ElevationResponse
}

data class TileKey(val z: Int, val x: Int, val y: Int)

data class TileSampleCoord(
    val tile: TileKey,
    val pixelX: Double,
    val pixelY: Double
)

/**
 * High-resolution terrain elevation provider backed by AWS Mapzen Terrarium DEM PNG tiles
 * (free, CDN-hosted, no rate limits, ~15-30m resolution) with an in-memory LRU tile cache
 * and automatic Open-Meteo fallback for small queries.
 *
 * A single 256x256 zoom-12 DEM tile covers ~8-10 km, meaning an entire 1,700+ point dead-space
 * viewshed scan typically requires only 1-4 cached PNG downloads instead of 10+ rate-limited API calls.
 */
class ElevationProvider {
    private val json = Json { ignoreUnknownKeys = true }
    private val okHttpClient = sharedHttpClient
    private val retrofit = Retrofit.Builder()
        .baseUrl("https://api.open-meteo.com/")
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    private val openMeteoService = retrofit.create(ElevationService::class.java)

    /**
     * Fetches terrain elevation (meters ASL) for a list of (lat, lon) pairs.
     * Uses cached/fetched Terrarium DEM PNG tiles first (zero rate limits, instant repeat scans),
     * falling back to Open-Meteo only for small queries if tile downloads fail.
     */
    suspend fun fetchElevations(
        coords: List<Pair<Double, Double>>,
        onProgress: ((completedSteps: Int, totalSteps: Int) -> Unit)? = null
    ): List<Double>? = withContext(Dispatchers.IO) {
        if (coords.isEmpty()) return@withContext emptyList()

        // 1. Primary path: Terrarium DEM PNG tiles (fast, high-res, zero HTTP 429 rate limits)
        val terrariumResult = fetchFromTerrariumTiles(coords, onProgress)
        if (terrariumResult != null) {
            return@withContext terrariumResult
        }

        // 2. Fallback path: Open-Meteo v1/elevation (only for small batches to avoid 429 bursts)
        if (coords.size <= 100) {
            return@withContext fetchFromOpenMeteo(coords, onProgress)
        }

        null
    }

    suspend fun fetchElevation(lat: Double, lon: Double): Double? {
        return fetchElevations(listOf(lat to lon))?.firstOrNull()
    }

    private suspend fun fetchFromTerrariumTiles(
        coords: List<Pair<Double, Double>>,
        onProgress: ((completedSteps: Int, totalSteps: Int) -> Unit)?
    ): List<Double>? {
        val sampleCoords = coords.map { (lat, lon) -> latLonToTileCoord(lat, lon, TERRARIUM_ZOOM) }
        val uniqueTiles = sampleCoords.map { it.tile }.distinct()
        val totalTiles = uniqueTiles.size.coerceAtLeast(1)

        val loadedTiles = HashMap<TileKey, IntArray>(uniqueTiles.size)
        for ((idx, key) in uniqueTiles.withIndex()) {
            val cached = getCachedTile(key)
            val pixels = cached ?: downloadTerrariumTile(key)?.also { putCachedTile(key, it) }
            if (pixels == null) {
                return null
            }
            loadedTiles[key] = pixels
            onProgress?.invoke(idx + 1, totalTiles)
        }

        return sampleCoords.map { sample ->
            val pixels = loadedTiles[sample.tile] ?: return null
            sampleTileBilinear(pixels, TILE_SIZE, TILE_SIZE, sample.pixelX, sample.pixelY)
        }
    }

    private suspend fun downloadTerrariumTile(key: TileKey): IntArray? {
        val url = "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/${key.z}/${key.x}/${key.y}.png"
        var attempt = 0
        while (attempt < 3) {
            attempt++
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "RangeBuddyAndroid/1.0")
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        android.util.Log.w("ElevationProvider", "Terrarium tile ${key.z}/${key.x}/${key.y} HTTP ${response.code}")
                        if (attempt < 3) delay(250L * attempt)
                        return@use
                    }
                    val stream = response.body?.byteStream() ?: return@use
                    val opts = BitmapFactory.Options().apply {
                        inScaled = false
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val bitmap = BitmapFactory.decodeStream(stream, null, opts)
                    if (bitmap != null) {
                        try {
                            if (bitmap.width == TILE_SIZE && bitmap.height == TILE_SIZE) {
                                val pixels = IntArray(TILE_SIZE * TILE_SIZE)
                                bitmap.getPixels(pixels, 0, TILE_SIZE, 0, 0, TILE_SIZE, TILE_SIZE)
                                return pixels
                            }
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("ElevationProvider", "Terrarium tile ${key.z}/${key.x}/${key.y} attempt $attempt failed: ${e.message}")
                if (attempt < 3) delay(250L * attempt)
            }
        }
        return null
    }

    private suspend fun fetchFromOpenMeteo(
        coords: List<Pair<Double, Double>>,
        onProgress: ((completedSteps: Int, totalSteps: Int) -> Unit)?
    ): List<Double>? {
        val lats = coords.joinToString(",") { String.format(Locale.US, "%.6f", it.first) }
        val lons = coords.joinToString(",") { String.format(Locale.US, "%.6f", it.second) }

        var attempt = 0
        while (attempt < 2) {
            attempt++
            try {
                val response = openMeteoService.getElevation(lats, lons)
                if (response.elevation.size == coords.size && response.elevation.none { it.isNaN() }) {
                    onProgress?.invoke(1, 1)
                    return response.elevation
                }
            } catch (e: Exception) {
                android.util.Log.w("ElevationProvider", "Open-Meteo fallback attempt $attempt failed: ${e.message}")
                if (attempt < 2) delay(400L)
            }
        }
        return null
    }

    companion object {
        const val TERRARIUM_ZOOM = 12
        const val TILE_SIZE = 256
        private const val MAX_CACHED_TILES = 32

        private val sharedHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
        }

        private val tileCacheLock = Any()
        private val tileCache = object : LinkedHashMap<TileKey, IntArray>(MAX_CACHED_TILES + 1, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<TileKey, IntArray>?): Boolean {
                return size > MAX_CACHED_TILES
            }
        }

        private fun getCachedTile(key: TileKey): IntArray? = synchronized(tileCacheLock) {
            tileCache[key]
        }

        private fun putCachedTile(key: TileKey, pixels: IntArray) = synchronized(tileCacheLock) {
            tileCache[key] = pixels
        }

        /**
         * Decodes a Mapzen Terrarium ARGB pixel to terrain elevation in meters ASL:
         * elevation = (R * 256 + G + B / 256) - 32768
         */
        fun decodeTerrariumRgb(argb: Int): Double {
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            return (r * 256.0 + g + b / 256.0) - 32768.0
        }

        /**
         * Converts WGS84 (lat, lon) into Web Mercator tile indices and sub-pixel coordinates [0, 256).
         */
        fun latLonToTileCoord(lat: Double, lon: Double, zoom: Int = TERRARIUM_ZOOM): TileSampleCoord {
            val n = (1 shl zoom).toDouble()
            val clampedLat = lat.coerceIn(-85.05112878, 85.05112878)
            val normLon = ((lon + 180.0) % 360.0 + 360.0) % 360.0

            val xFloat = (normLon / 360.0) * n
            val latRad = Math.toRadians(clampedLat)
            val yFloat = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n

            val maxTile = (1 shl zoom) - 1
            val tileX = floor(xFloat).toInt().coerceIn(0, maxTile)
            val tileY = floor(yFloat).toInt().coerceIn(0, maxTile)

            val pixelX = ((xFloat - tileX) * TILE_SIZE).coerceIn(0.0, (TILE_SIZE - 1).toDouble())
            val pixelY = ((yFloat - tileY) * TILE_SIZE).coerceIn(0.0, (TILE_SIZE - 1).toDouble())

            return TileSampleCoord(TileKey(zoom, tileX, tileY), pixelX, pixelY)
        }

        /**
         * Bilinearly interpolates Terrarium elevation from a decoded ARGB pixel grid.
         */
        fun sampleTileBilinear(
            pixels: IntArray,
            width: Int,
            height: Int,
            pixelX: Double,
            pixelY: Double
        ): Double {
            val x0 = floor(pixelX).toInt().coerceIn(0, width - 1)
            val y0 = floor(pixelY).toInt().coerceIn(0, height - 1)
            val x1 = (x0 + 1).coerceAtMost(width - 1)
            val y1 = (y0 + 1).coerceAtMost(height - 1)

            val fx = (pixelX - x0).coerceIn(0.0, 1.0)
            val fy = (pixelY - y0).coerceIn(0.0, 1.0)

            val e00 = decodeTerrariumRgb(pixels[y0 * width + x0])
            val e10 = decodeTerrariumRgb(pixels[y0 * width + x1])
            val e01 = decodeTerrariumRgb(pixels[y1 * width + x0])
            val e11 = decodeTerrariumRgb(pixels[y1 * width + x1])

            val top = e00 + (e10 - e00) * fx
            val bottom = e01 + (e11 - e01) * fx
            return top + (bottom - top) * fy
        }
    }
}
