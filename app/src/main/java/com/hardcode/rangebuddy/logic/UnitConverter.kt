package com.hardcode.rangebuddy.logic

import mil.nga.mgrs.MGRS
import mil.nga.mgrs.grid.GridType
import kotlin.math.*

object UnitConverter {
    const val METERS_TO_YARDS = 1.0936133
    const val YARDS_TO_METERS = 0.9144
    const val INCHES_TO_CM = 2.54
    const val METERS_TO_FEET = 3.2808399
    const val KM_TO_MILES = 0.62137119
    const val MOA_PER_MIL = 3.4377468 // Exact: 10800 / (1000 * pi) = 3.43775

    fun celsiusToFahrenheit(c: Double): Double = (c * 9.0 / 5.0) + 32.0
    fun fahrenheitToCelsius(f: Double): Double = (f - 32.0) * 5.0 / 9.0

    fun metersPerSecondToMph(mps: Double): Double = mps * 2.2369363
    fun mphToMetersPerSecond(mph: Double): Double = mph / 2.2369363
    fun metersPerSecondToKph(mps: Double): Double = mps * 3.6
    fun kphToMetersPerSecond(kph: Double): Double = kph / 3.6
    fun metersPerSecondToKnots(mps: Double): Double = mps * 1.9438445
    fun knotsToMetersPerSecond(knots: Double): Double = knots / 1.9438445

    fun metersToYards(meters: Double): Double = meters * METERS_TO_YARDS
    fun yardsToMeters(yards: Double): Double = yards * YARDS_TO_METERS
    fun inchesToCm(inches: Double): Double = inches * INCHES_TO_CM
    fun inchesToMm(inches: Double): Double = inches * 25.4
    fun mmToInches(mm: Double): Double = mm / 25.4
    fun metersToFeet(meters: Double): Double = meters * METERS_TO_FEET
    fun feetToMeters(feet: Double): Double = feet / METERS_TO_FEET
    fun fpsToMetersPerSecond(fps: Double): Double = fps * 0.3048
    fun ftLbsToJoules(ftLbs: Double): Double = ftLbs * 1.3558179
    fun kmToMiles(km: Double): Double = km * KM_TO_MILES

    /**
     * Standard ICAO barometric station pressure (hPa) estimated from elevation above sea level (meters).
     */
    fun standardPressureHpaAtElevationMeters(elevationMeters: Double): Double {
        val h = elevationMeters.coerceIn(-500.0, 10000.0)
        return 1013.25 * (1.0 - 2.25577e-5 * h).pow(5.25588)
    }

    fun formatTemperature(tempCelsius: Double, unit: String): String {
        return if (unit == "F") {
            "${celsiusToFahrenheit(tempCelsius).roundToInt()}°F"
        } else {
            "${tempCelsius.roundToInt()}°C"
        }
    }

    fun getCardinalDirection(degrees: Double): String {
        val directions = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val index = (((degrees % 360 + 360) % 360 + 22.5) / 45).toInt() % 8
        return directions[index]
    }

    fun normalizeAngle(degrees: Double): Double {
        return (degrees % 360.0 + 360.0) % 360.0
    }

    /**
     * Initial forward azimuth (True North bearing in degrees [0, 360)) from point 1 to point 2.
     */
    fun calculateBearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lon2 - lon1)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        return normalizeAngle(Math.toDegrees(atan2(y, x)))
    }

    /**
     * Computes look-angle inclination in degrees (+ uphill, - downhill) given horizontal distance
     * and elevation difference (targetElevation - shooterElevation), both in meters.
     */
    fun calculateInclinationDegrees(horizontalDistanceMeters: Double, deltaElevationMeters: Double): Double {
        if (horizontalDistanceMeters <= 0.1) return 0.0
        return Math.toDegrees(atan2(deltaElevationMeters, horizontalDistanceMeters))
    }

    /**
     * Computes slant distance in meters from horizontal distance and elevation difference.
     */
    fun calculateSlantDistanceMeters(horizontalDistanceMeters: Double, deltaElevationMeters: Double): Double {
        return hypot(horizontalDistanceMeters, deltaElevationMeters)
    }

    fun latLonToMgrs(lat: Double, lon: Double): String {
        return try {
            // mil.nga.mgrs.MGRS.from takes (longitude, latitude)
            val mgrs = MGRS.from(lon, lat)
            mgrs.coordinate(GridType.TEN_METER) // 10-meter precision (8-digit grid)
        } catch (e: Exception) {
            "Invalid"
        }
    }

    fun mgrsToLatLon(mgrsStr: String): Pair<Double, Double>? {
        return try {
            val cleaned = mgrsStr.trim().replace(" ", "")
            if (cleaned.isEmpty()) return null
            val mgrs = MGRS.parse(cleaned)
            val point = mgrs.toPoint()
            Pair(point.latitude, point.longitude)
        } catch (e: Exception) {
            null
        }
    }
}
