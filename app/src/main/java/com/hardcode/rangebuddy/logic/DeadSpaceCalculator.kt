package com.hardcode.rangebuddy.logic

import com.hardcode.rangebuddy.models.DeadSpaceCellResult
import com.hardcode.rangebuddy.models.ElevationPoint
import com.hardcode.rangebuddy.models.VisibilityState
import org.osmdroid.util.GeoPoint
import kotlin.math.*

/**
 * Accurate radial Line-of-Sight (LOS) / Dead Space (Viewshed) engine.
 *
 * Accounts for:
 * - Shooter eye height above local ground (e.g. 0.5m prone, 1.7m standing)
 * - Target height above remote ground (default 1.7m standing human) to distinguish
 *   true dead space (full defilade) from shallow partial cover
 * - Earth curvature AND standard optical atmospheric refraction (k = 0.13)
 * - Strictly monotonic terrain-surface horizon tracking along each ray
 * - Non-linear near-field ring distances so nearby ridges/berms are never skipped
 */
object DeadSpaceCalculator {
    private const val EARTH_RADIUS_M = 6_371_000.0
    private const val EARTH_RADIUS_KM = 6_371.0
    // Effective curvature+refraction drop coefficient: (1 - k) / (2 * R_earth), k = 0.13
    private const val CURVATURE_REFRACTION_FACTOR = 0.87 / (2.0 * EARTH_RADIUS_M)

    const val DEFAULT_SHOOTER_HEIGHT_M = 1.7
    const val DEFAULT_TARGET_HEIGHT_M = 1.7

    /**
     * Generates radial sampling distances (meters) with tighter spacing in the near field
     * so close ridges/berms that cast huge shadows are accurately captured.
     */
    fun buildRingDistancesMeters(radiusMeters: Double, pointsPerRay: Int = 20): List<Double> {
        if (pointsPerRay <= 1) return listOf(radiusMeters)
        // Mildly quadratic distribution: dense near shooter, smooth to outer radius
        return (1..pointsPerRay).map { j ->
            val u = j.toDouble() / pointsPerRay.toDouble()
            // Blend 65% linear + 35% quadratic so near-field step is ~35-50% smaller
            val frac = 0.65 * u + 0.35 * u * u
            (radiusMeters * frac).coerceAtLeast(15.0)
        }
    }

    /**
     * Evaluates visibility along a single ray from [shooterPos] through ordered [rayPoints].
     */
    fun analyzeRay(
        shooterPos: ElevationPoint,
        rayPoints: List<ElevationPoint>,
        shooterHeightMeters: Double = DEFAULT_SHOOTER_HEIGHT_M,
        targetHeightMeters: Double = DEFAULT_TARGET_HEIGHT_M
    ): List<DeadSpaceCellResult> {
        val results = ArrayList<DeadSpaceCellResult>(rayPoints.size)
        val shooterEyeElevation = shooterPos.elevation + shooterHeightMeters
        var maxTerrainSlope = Double.NEGATIVE_INFINITY

        for (point in rayPoints) {
            val distM = calculateDistanceKm(
                shooterPos.latitude, shooterPos.longitude,
                point.latitude, point.longitude
            ) * 1000.0

            if (distM < 1.0) {
                results.add(DeadSpaceCellResult(point, distM, VisibilityState.VISIBLE, 0.0))
                continue
            }

            // Earth curvature minus standard atmospheric refraction (meters)
            val curveDropM = CURVATURE_REFRACTION_FACTOR * distM * distM
            val effectiveGroundElev = point.elevation - curveDropM

            val groundSlope = (effectiveGroundElev - shooterEyeElevation) / distM
            val targetTopSlope = (effectiveGroundElev + targetHeightMeters - shooterEyeElevation) / distM

            val state: VisibilityState
            val hiddenDepthM: Double

            if (maxTerrainSlope == Double.NEGATIVE_INFINITY || groundSlope >= maxTerrainSlope) {
                state = VisibilityState.VISIBLE
                hiddenDepthM = 0.0
            } else {
                // Elevation of the grazing line of sight at this distance
                val losHeightAtDist = shooterEyeElevation + maxTerrainSlope * distM
                hiddenDepthM = (losHeightAtDist - effectiveGroundElev).coerceAtLeast(0.0)
                state = if (targetTopSlope >= maxTerrainSlope) {
                    VisibilityState.PARTIAL_DEFILADE
                } else {
                    VisibilityState.DEAD_SPACE
                }
            }

            // Horizon occlusion is updated strictly by terrain surface elevation
            if (groundSlope > maxTerrainSlope) {
                maxTerrainSlope = groundSlope
            }

            results.add(DeadSpaceCellResult(point, distM, state, hiddenDepthM))
        }

        return results
    }

    /**
     * Simple boolean ray visibility helper (true = visible or partial, false = full dead space).
     */
    fun calculateRayVisibility(
        shooterPos: ElevationPoint,
        rayPoints: List<ElevationPoint>,
        shooterHeightMeters: Double = DEFAULT_SHOOTER_HEIGHT_M,
        targetHeightMeters: Double = DEFAULT_TARGET_HEIGHT_M
    ): List<Boolean> {
        return analyzeRay(shooterPos, rayPoints, shooterHeightMeters, targetHeightMeters)
            .map { it.state != VisibilityState.DEAD_SPACE }
    }

    fun calculateDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_KM * c
    }

    /**
     * Returns ordered radial sweep sample points (numRays * ringDistances.size).
     */
    fun getSweepPoints(
        center: GeoPoint,
        ringDistancesMeters: List<Double>,
        numRays: Int = 48
    ): List<Pair<Double, Double>> {
        val coords = ArrayList<Pair<Double, Double>>(numRays * ringDistancesMeters.size)
        val stepAngle = 360.0 / numRays

        for (i in 0 until numRays) {
            val bearing = i * stepAngle
            for (dist in ringDistancesMeters) {
                coords.add(destinationPoint(center.latitude, center.longitude, dist, bearing))
            }
        }
        return coords
    }

    /**
     * Builds the 4 corner GeoPoints of a radial annular wedge from [innerRadiusM] to [outerRadiusM]
     * spanning [bearingStartDeg] to [bearingEndDeg].
     */
    fun buildSectorPolygonPoints(
        center: GeoPoint,
        innerRadiusM: Double,
        outerRadiusM: Double,
        bearingStartDeg: Double,
        bearingEndDeg: Double
    ): List<GeoPoint> {
        val p1 = destinationPoint(center.latitude, center.longitude, innerRadiusM, bearingStartDeg)
        val p2 = destinationPoint(center.latitude, center.longitude, outerRadiusM, bearingStartDeg)
        val p3 = destinationPoint(center.latitude, center.longitude, outerRadiusM, bearingEndDeg)
        val p4 = destinationPoint(center.latitude, center.longitude, innerRadiusM, bearingEndDeg)
        return listOf(
            GeoPoint(p1.first, p1.second),
            GeoPoint(p2.first, p2.second),
            GeoPoint(p3.first, p3.second),
            GeoPoint(p4.first, p4.second)
        )
    }

    /**
     * Builds a circle outline of GeoPoints around [center] at [radiusMeters].
     */
    fun buildCirclePoints(center: GeoPoint, radiusMeters: Double, segments: Int = 72): List<GeoPoint> {
        return (0..segments).map { i ->
            val b = i * (360.0 / segments)
            val pt = destinationPoint(center.latitude, center.longitude, radiusMeters, b)
            GeoPoint(pt.first, pt.second)
        }
    }

    fun destinationPoint(lat: Double, lon: Double, distMeters: Double, bearingDegrees: Double): Pair<Double, Double> {
        if (distMeters <= 0.0) return lat to lon
        val distRatio = distMeters / EARTH_RADIUS_M
        val bearingRad = Math.toRadians(bearingDegrees)
        val latRad = Math.toRadians(lat)
        val lonRad = Math.toRadians(lon)

        val destLatRad = asin(
            (sin(latRad) * cos(distRatio) +
                cos(latRad) * sin(distRatio) * cos(bearingRad)).coerceIn(-1.0, 1.0)
        )
        val destLonRad = lonRad + atan2(
            sin(bearingRad) * sin(distRatio) * cos(latRad),
            cos(distRatio) - sin(latRad) * sin(destLatRad)
        )

        return Pair(Math.toDegrees(destLatRad), Math.toDegrees(destLonRad))
    }
}
