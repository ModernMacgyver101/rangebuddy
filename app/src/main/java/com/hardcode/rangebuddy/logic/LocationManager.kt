package com.hardcode.rangebuddy.logic

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.os.Bundle
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.osmdroid.util.GeoPoint

data class LocationFix(
    val latitude: Double = 38.8977,
    val longitude: Double = -77.0365,
    val altitudeMeters: Double = 0.0,
    val hasAltitude: Boolean = false,
    val accuracyMeters: Float = 0f,
    val hasRealFix: Boolean = false,
    val timestamp: Long = 0L
) {
    fun toGeoPoint(): GeoPoint = GeoPoint(latitude, longitude, altitudeMeters)
}

class LocationManager private constructor(context: Context) {
    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
    private val androidLocationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager

    private val _locationFix = MutableStateFlow(LocationFix())
    val locationFix: StateFlow<LocationFix> = _locationFix.asStateFlow()

    private val _currentLocation = MutableStateFlow(GeoPoint(38.8977, -77.0365))
    val currentLocation: StateFlow<GeoPoint> = _currentLocation.asStateFlow()

    private var activeSubscribers = 0

    private val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000L)
        .setMinUpdateIntervalMillis(2000L)
        .setMinUpdateDistanceMeters(1f)
        .build()

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(locationResult: LocationResult) {
            locationResult.lastLocation?.let { location ->
                updateLocation(location)
            }
        }
    }

    private val androidLocationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            updateLocation(location)
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    private fun updateLocation(location: Location) {
        val fix = LocationFix(
            latitude = location.latitude,
            longitude = location.longitude,
            altitudeMeters = if (location.hasAltitude()) location.altitude else _locationFix.value.altitudeMeters,
            hasAltitude = location.hasAltitude(),
            accuracyMeters = location.accuracy,
            hasRealFix = true,
            timestamp = location.time
        )
        _locationFix.value = fix
        _currentLocation.value = fix.toGeoPoint()
    }

    @Synchronized
    @SuppressLint("MissingPermission")
    fun startTracking() {
        activeSubscribers++
        if (activeSubscribers > 1) return

        try {
            // Grab last known location immediately for fast UI response
            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                if (location != null && !_locationFix.value.hasRealFix) {
                    updateLocation(location)
                }
            }
            // Request live high-accuracy updates
            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                locationCallback,
                Looper.getMainLooper()
            ).addOnFailureListener {
                startAndroidLocationUpdates()
            }
        } catch (e: SecurityException) {
            activeSubscribers = (activeSubscribers - 1).coerceAtLeast(0)
        } catch (e: Exception) {
            startAndroidLocationUpdates()
        }
    }

    @SuppressLint("MissingPermission")
    private fun startAndroidLocationUpdates() {
        try {
            val gpsEnabled = androidLocationManager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)
            val netEnabled = androidLocationManager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)

            if (!_locationFix.value.hasRealFix) {
                val lastKnown = (if (gpsEnabled) androidLocationManager.getLastKnownLocation(android.location.LocationManager.GPS_PROVIDER) else null)
                    ?: (if (netEnabled) androidLocationManager.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER) else null)
                lastKnown?.let { updateLocation(it) }
            }

            if (gpsEnabled) {
                androidLocationManager.requestLocationUpdates(
                    android.location.LocationManager.GPS_PROVIDER,
                    2000L,
                    1f,
                    androidLocationListener,
                    Looper.getMainLooper()
                )
            }
            if (netEnabled) {
                androidLocationManager.requestLocationUpdates(
                    android.location.LocationManager.NETWORK_PROVIDER,
                    5000L,
                    5f,
                    androidLocationListener,
                    Looper.getMainLooper()
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @Synchronized
    fun stopTracking() {
        activeSubscribers = (activeSubscribers - 1).coerceAtLeast(0)
        if (activeSubscribers == 0) {
            try {
                fusedLocationClient.removeLocationUpdates(locationCallback)
            } catch (_: Exception) {}
            try {
                androidLocationManager.removeUpdates(androidLocationListener)
            } catch (_: Exception) {}
        }
    }

    companion object {
        @Volatile
        private var instance: LocationManager? = null

        fun getInstance(context: Context): LocationManager {
            return instance ?: synchronized(this) {
                instance ?: LocationManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
