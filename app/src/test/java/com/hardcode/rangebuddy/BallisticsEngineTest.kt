package com.hardcode.rangebuddy

import com.hardcode.rangebuddy.logic.BallisticInput
import com.hardcode.rangebuddy.logic.BallisticsEngine
import com.hardcode.rangebuddy.logic.DeadSpaceCalculator
import com.hardcode.rangebuddy.logic.ElevationProvider
import com.hardcode.rangebuddy.logic.MetNorwayProvider
import com.hardcode.rangebuddy.logic.TileKey
import com.hardcode.rangebuddy.logic.UnitConverter
import com.hardcode.rangebuddy.models.DataRepository
import com.hardcode.rangebuddy.models.DragModel
import com.hardcode.rangebuddy.models.ElevationPoint
import com.hardcode.rangebuddy.models.VisibilityState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BallisticsEngineTest {

    @Test
    fun zeroRangeProducesZeroDrop() {
        val result = BallisticsEngine.calculate(
            BallisticInput(
                distanceYards = 100.0,
                muzzleVelocityFps = 2600.0,
                ballisticCoefficient = 0.243,
                dragModel = DragModel.G7,
                zeroRangeYards = 100.0,
                sightHeightInches = 2.0,
                windSpeedMph = 0.0,
                twistRateInches = 0.0
            )
        )
        assertEquals(0.0, result.totalMOA, 0.02)
        assertEquals(0.0, result.dropInches, 0.02)
    }

    @Test
    fun lowerAirDensityReducesDropAndWindDrift() {
        val seaLevelCold = BallisticsEngine.calculate(
            BallisticInput(
                distanceYards = 800.0,
                muzzleVelocityFps = 2600.0,
                ballisticCoefficient = 0.243,
                dragModel = DragModel.G7,
                windSpeedMph = 10.0,
                relativeWindAngleDeg = 90.0,
                temperatureCelsius = 5.0,
                stationPressureHpa = 1013.25,
                humidityPercent = 20.0,
                twistRateInches = 0.0
            )
        )
        val highAltitudeWarm = BallisticsEngine.calculate(
            BallisticInput(
                distanceYards = 800.0,
                muzzleVelocityFps = 2600.0,
                ballisticCoefficient = 0.243,
                dragModel = DragModel.G7,
                windSpeedMph = 10.0,
                relativeWindAngleDeg = 90.0,
                temperatureCelsius = 25.0,
                stationPressureHpa = 750.0,
                humidityPercent = 20.0,
                twistRateInches = 0.0
            )
        )

        assertTrue(highAltitudeWarm.totalMOA < seaLevelCold.totalMOA)
        assertTrue(highAltitudeWarm.windageMOA < seaLevelCold.windageMOA)
        assertTrue(highAltitudeWarm.remainingVelocityFps > seaLevelCold.remainingVelocityFps)
    }

    @Test
    fun m118lrMatchesPublishedTrajectoryTables() {
        val m118lr = DataRepository.ammunitionMap["7.62x51mm NATO"]!!.first { it.name.contains("M118LR") }
        val r500 = BallisticsEngine.calculate(
            BallisticInput(
                distanceYards = 500.0,
                muzzleVelocityFps = m118lr.muzzleVelocityFps,
                ballisticCoefficient = m118lr.ballisticCoefficient,
                dragModel = m118lr.dragModel,
                bulletWeightGrains = m118lr.weightGrains,
                bulletDiameterInches = m118lr.diameterInches,
                bulletLengthInches = m118lr.lengthInches,
                zeroRangeYards = 100.0,
                sightHeightInches = 2.0,
                windSpeedMph = 10.0,
                relativeWindAngleDeg = 90.0,
                temperatureCelsius = 15.0,
                stationPressureHpa = 1013.25,
                humidityPercent = 50.0,
                twistRateInches = 0.0
            )
        )
        val r1000 = BallisticsEngine.calculate(
            BallisticInput(
                distanceYards = 1000.0,
                muzzleVelocityFps = m118lr.muzzleVelocityFps,
                ballisticCoefficient = m118lr.ballisticCoefficient,
                dragModel = m118lr.dragModel,
                bulletWeightGrains = m118lr.weightGrains,
                bulletDiameterInches = m118lr.diameterInches,
                bulletLengthInches = m118lr.lengthInches,
                zeroRangeYards = 100.0,
                sightHeightInches = 2.0,
                windSpeedMph = 10.0,
                relativeWindAngleDeg = 90.0,
                temperatureCelsius = 15.0,
                stationPressureHpa = 1013.25,
                humidityPercent = 50.0,
                twistRateInches = 0.0
            )
        )

        assertTrue("500yd drop expected 10.5..13.0 MOA, was ${r500.totalMOA}", r500.totalMOA in 10.5..13.0)
        assertTrue("500yd wind expected 2.5..4.5 MOA, was ${r500.windageMOA}", r500.windageMOA in 2.5..4.5)
        assertTrue("1000yd drop expected 35.0..44.0 MOA, was ${r1000.totalMOA}", r1000.totalMOA in 35.0..44.0)
        assertTrue("1000yd velocity expected 1100..1350 fps, was ${r1000.remainingVelocityFps}", r1000.remainingVelocityFps in 1100.0..1350.0)
    }

    @Test
    fun windDirectionAndReticleSignsArePhysicallyConsistent() {
        val rightToLeft = BallisticsEngine.calculate(
            BallisticInput(
                distanceYards = 500.0,
                muzzleVelocityFps = 2600.0,
                ballisticCoefficient = 0.243,
                dragModel = DragModel.G7,
                windSpeedMph = 10.0,
                relativeWindAngleDeg = 90.0,
                twistRateInches = 0.0
            )
        )
        assertTrue(rightToLeft.impactWindageInches < 0.0)
        assertTrue(rightToLeft.windageMOA > 0.0)
        assertTrue(rightToLeft.reticleImpactXMOA < 0.0)

        val leftToRight = BallisticsEngine.calculate(
            BallisticInput(
                distanceYards = 500.0,
                muzzleVelocityFps = 2600.0,
                ballisticCoefficient = 0.243,
                dragModel = DragModel.G7,
                windSpeedMph = 10.0,
                relativeWindAngleDeg = 270.0,
                twistRateInches = 0.0
            )
        )
        assertTrue(leftToRight.impactWindageInches > 0.0)
        assertTrue(leftToRight.windageMOA < 0.0)
        assertTrue(leftToRight.reticleImpactXMOA > 0.0)
    }

    @Test
    fun inclineReducesRequiredElevationHold() {
        val flat = BallisticsEngine.calculate(
            BallisticInput(distanceYards = 600.0, muzzleVelocityFps = 2600.0, ballisticCoefficient = 0.243, dragModel = DragModel.G7, inclinationDeg = 0.0, twistRateInches = 0.0)
        )
        val uphill30 = BallisticsEngine.calculate(
            BallisticInput(distanceYards = 600.0, muzzleVelocityFps = 2600.0, ballisticCoefficient = 0.243, dragModel = DragModel.G7, inclinationDeg = 30.0, twistRateInches = 0.0)
        )
        val downhill30 = BallisticsEngine.calculate(
            BallisticInput(distanceYards = 600.0, muzzleVelocityFps = 2600.0, ballisticCoefficient = 0.243, dragModel = DragModel.G7, inclinationDeg = -30.0, twistRateInches = 0.0)
        )
        assertTrue(uphill30.totalMOA < flat.totalMOA)
        assertTrue(downhill30.totalMOA < flat.totalMOA)
    }

    @Test
    fun weaponDatabaseAndMeterTrajectoryTableWorkAcrossPlatforms() {
        // Verify requested standard platforms exist and generate valid meter DOPE tables
        val ak47 = DataRepository.platforms.first { it.name.contains("AK-47") }
        val ar15 = DataRepository.platforms.first { it.name.contains("AR-15") }
        val m4 = DataRepository.platforms.first { it.name.contains("M4") }
        val m7 = DataRepository.platforms.first { it.name.contains("M7") }

        listOf(ak47, ar15, m4, m7).forEach { platform ->
            val caliber = platform.compatibleCalibers.first()
            val ammo = DataRepository.ammunitionMap[caliber]!!.first()
            val table = BallisticsEngine.generateTrajectoryTable(
                platform = platform,
                ammo = ammo,
                zeroRangeMeters = 100.0,
                sightHeightMm = UnitConverter.inchesToMm(platform.defaultSightHeightInches)
            )
            assertTrue("Table must be populated for ${platform.name}", table.size >= 5)
            val atZero = table.first { it.rangeMeters == 100 }
            assertEquals("100m zero must have ~0 MOA hold for ${platform.name}", 0.0, atZero.dropMOA, 0.05)
        }
    }

    @Test
    fun deadSpaceCalculatorSeparatesVisiblePartialAndDeadSpaceAccurately() {
        // Shooter at origin (0, 0) at 100m elevation, eye height 1.7m (eye = 101.7m)
        val shooter = ElevationPoint(0.0, 0.0, 100.0)

        // Points due North along a ray:
        // 1) 100m: Ridge at 110m -> VISIBLE (sets horizon slope = (110 - 101.7)/100 = +0.083)
        // 2) 200m: Deep valley at 100m -> LOS is at 101.7 + 0.083*200 = 118.3m -> ground & 1.7m target both buried -> DEAD_SPACE
        // 3) 300m: Slope at 125.5m -> LOS is at 101.7 + 0.083*300 = 126.6m -> ground hidden by 1.1m, but 1.7m target clears LOS -> PARTIAL_DEFILADE
        // 4) 400m: High mountain at 160m -> well above LOS (134.9m) -> VISIBLE
        val p1 = DeadSpaceCalculator.destinationPoint(0.0, 0.0, 100.0, 0.0)
        val p2 = DeadSpaceCalculator.destinationPoint(0.0, 0.0, 200.0, 0.0)
        val p3 = DeadSpaceCalculator.destinationPoint(0.0, 0.0, 300.0, 0.0)
        val p4 = DeadSpaceCalculator.destinationPoint(0.0, 0.0, 400.0, 0.0)

        val ray = listOf(
            ElevationPoint(p1.first, p1.second, 110.0),
            ElevationPoint(p2.first, p2.second, 100.0),
            ElevationPoint(p3.first, p3.second, 125.5),
            ElevationPoint(p4.first, p4.second, 160.0)
        )

        val results = DeadSpaceCalculator.analyzeRay(
            shooterPos = shooter,
            rayPoints = ray,
            shooterHeightMeters = 1.7,
            targetHeightMeters = 1.7
        )

        assertEquals(VisibilityState.VISIBLE, results[0].state)
        assertEquals(VisibilityState.DEAD_SPACE, results[1].state)
        assertTrue(results[1].hiddenDepthMeters > 15.0)
        assertEquals(VisibilityState.PARTIAL_DEFILADE, results[2].state)
        assertEquals(VisibilityState.VISIBLE, results[3].state)
    }

    @Test
    fun unitConverterMetricAndBarometricConversionsAreAccurate() {
        assertEquals(1013.25, UnitConverter.standardPressureHpaAtElevationMeters(0.0), 0.1)
        assertTrue(UnitConverter.standardPressureHpaAtElevationMeters(2000.0) in 790.0..800.0)
        assertEquals(0.0, UnitConverter.calculateBearingDegrees(38.0, -77.0, 39.0, -77.0), 0.5)
        assertEquals(45.0, UnitConverter.calculateInclinationDegrees(100.0, 100.0), 0.01)
    }

    @Test
    fun terrariumDemDecodingAndTileProjectionAreAccurate() {
        // Sea level (0m) in Terrarium encoding: 32768 = 128 * 256 + 0 + 0/256 -> RGB(128, 0, 0)
        val seaLevelArgb = (0xFF shl 24) or (128 shl 16) or (0 shl 8) or 0
        assertEquals(0.0, ElevationProvider.decodeTerrariumRgb(seaLevelArgb), 0.001)

        // 279.5m ASL -> 32768 + 279.5 = 33047.5 -> R=129 (33024), G=23, B=128 (0.5)
        val hillArgb = (0xFF shl 24) or (129 shl 16) or (23 shl 8) or 128
        assertEquals(279.5, ElevationProvider.decodeTerrariumRgb(hillArgb), 0.01)

        // Bilinear interpolation across a 2x2 grid: 0m on left, 100m on right -> midpoint = 50m
        val elev100Argb = (0xFF shl 24) or (128 shl 16) or (100 shl 8) or 0
        val grid = intArrayOf(seaLevelArgb, elev100Argb, seaLevelArgb, elev100Argb)
        assertEquals(50.0, ElevationProvider.sampleTileBilinear(grid, 2, 2, 0.5, 0.5), 0.01)

        // Web Mercator zoom-12 tile for Oahu, Hawaii (21.4952, -158.0681) -> z=12, x=249, y=1797
        val sample = ElevationProvider.latLonToTileCoord(21.4952, -158.0681, 12)
        assertEquals(TileKey(12, 249, 1797), sample.tile)
        assertTrue(sample.pixelX in 0.0..255.0 && sample.pixelY in 0.0..255.0)
    }

    @Test
    fun metNorwaySeaLevelToStationPressureConversionIsAccurate() {
        assertEquals(1013.25, MetNorwayProvider.seaLevelToStationPressureHpa(1013.25, 0.0, 15.0), 0.1)
        val at279m = MetNorwayProvider.seaLevelToStationPressureHpa(1020.0, 279.0, 22.0)
        assertTrue("Expected ~987 hPa at 279m, got $at279m", at279m in 982.0..992.0)
    }

    @Test
    fun mgrsConversionUsesCorrectLonLatOrderAndRoundTrips() {
        val lat = 21.4952
        val lon = -158.0681
        val mgrs = UnitConverter.latLonToMgrs(lat, lon)
        assertTrue("Oahu must be in MGRS zone 4Q, got $mgrs", mgrs.startsWith("4Q"))
        val roundTrip = UnitConverter.mgrsToLatLon(mgrs)
        assertTrue("Round-trip MGRS parse failed for $mgrs", roundTrip != null)
        assertEquals(lat, roundTrip!!.first, 0.001)
        assertEquals(lon, roundTrip.second, 0.001)
    }
}
