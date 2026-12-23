package com.hardcode.rangebuddy.logic

import com.hardcode.rangebuddy.models.DragModel
import kotlin.math.*

data class BallisticInput(
    val distanceYards: Double,
    val muzzleVelocityFps: Double,
    val ballisticCoefficient: Double,
    val dragModel: DragModel = DragModel.G1,
    val bulletWeightGrains: Double = 175.0,
    val bulletDiameterInches: Double = 0.308,
    val bulletLengthInches: Double = 1.24,
    val zeroRangeYards: Double = 100.0,
    val sightHeightInches: Double = 2.0,
    val windSpeedMph: Double = 0.0,
    val relativeWindAngleDeg: Double = 90.0, // Meteorological angle wind blows FROM relative to shooter (0=headwind, 90=from right/3 o'clock, 180=tailwind, 270=from left/9 o'clock)
    val inclinationDeg: Double = 0.0,        // + uphill, - downhill
    val temperatureCelsius: Double = 15.0,
    val stationPressureHpa: Double = 1013.25,
    val humidityPercent: Double = 50.0,
    val twistRateInches: Double = 10.0,      // 0.0 disables spin drift
    val isRightHandTwist: Boolean = true,
    val latitudeDeg: Double? = null,         // Optional for Coriolis
    val azimuthDeg: Double = 0.0             // True North azimuth for Eotvos/Coriolis
)

data class BallisticResult(
    /** Vertical drop relative to LOS in inches (positive = bullet hits below LOS, negative = hits above LOS). */
    val dropInches: Double,
    /** Horizontal bullet drift in inches (positive = drifted RIGHT, negative = drifted LEFT). */
    val impactWindageInches: Double,
    /** Elevation turret/hold adjustment in MOA (positive = dial UP, negative = dial DOWN). */
    val totalMOA: Double,
    /** Windage turret/hold adjustment in MOA (positive = dial RIGHT, negative = dial LEFT). */
    val windageMOA: Double,
    /** Elevation turret/hold adjustment in MRAD (positive = dial UP, negative = dial DOWN). */
    val totalMil: Double,
    /** Windage turret/hold adjustment in MRAD (positive = dial RIGHT, negative = dial LEFT). */
    val windageMil: Double,
    /** Reticle horizontal offset in MOA (positive = right of center, negative = left of center). Matches bullet impact & holdover point. */
    val reticleImpactXMOA: Double,
    /** Reticle vertical offset in MOA (positive = below center, negative = above center). Matches bullet impact & holdover point. */
    val reticleImpactYMOA: Double,
    val timeOfFlightSeconds: Double,
    val remainingVelocityFps: Double,
    val remainingEnergyFtLbs: Double,
    val machNumber: Double,
    val densityAltitudeFeet: Double,
    val spinDriftInches: Double,
    val coriolisHorizontalInches: Double,
    val coriolisVerticalInches: Double,
    val gyroscopicStability: Double
) {
    /** Backward-compatible magnitude/signed windage hold in inches (positive = hold RIGHT). */
    val windageInches: Double get() = -impactWindageInches
}

/**
 * 3-DOF Point-Mass Ballistic Solver using RK4 numerical integration against standard ICAO G1 and G7
 * drag curves, moist-air density & speed of sound, zero-range launch angle solver, target inclination,
 * 3D wind vector (crosswind + headwind/tailwind), Miller/Litz spin drift, and Coriolis/Eotvos corrections.
 */
object BallisticsEngine {
    private const val G_FT_S2 = 32.174049
    private const val STD_AIR_DENSITY_KG_M3 = 1.2250
    // Exact imperial ballistic drag factor: (rho0_lb_ft3 * pi) / (8 * 144) = (0.076474 * pi) / 1152
    private const val DRAG_FACTOR = 0.0002085505
    private const val EARTH_OMEGA_RAD_S = 7.2921159e-5
    // Exact 1 MOA at 100 yards = 100 * 36 * tan(1/60 deg) = 1.04719755 inches
    private const val INCHES_PER_MOA_AT_100YD = 1.04719755

    // Standard G1 (Ingalls/Krupp) Mach vs Cd table
    private val G1_MACH = doubleArrayOf(
        0.00, 0.05, 0.10, 0.15, 0.20, 0.25, 0.30, 0.35, 0.40, 0.45,
        0.50, 0.55, 0.60, 0.65, 0.70, 0.725, 0.75, 0.775, 0.80, 0.825,
        0.85, 0.875, 0.90, 0.925, 0.95, 0.975, 1.00, 1.025, 1.05, 1.075,
        1.10, 1.125, 1.15, 1.20, 1.25, 1.30, 1.35, 1.40, 1.45, 1.50,
        1.55, 1.60, 1.65, 1.70, 1.75, 1.80, 1.85, 1.90, 1.95, 2.00,
        2.05, 2.10, 2.15, 2.20, 2.25, 2.30, 2.35, 2.40, 2.45, 2.50,
        2.60, 2.70, 2.80, 2.90, 3.00, 3.10, 3.20, 3.30, 3.40, 3.50,
        3.60, 3.70, 3.80, 3.90, 4.00, 4.20, 4.40, 4.60, 4.80, 5.00
    )
    private val G1_CD = doubleArrayOf(
        0.2629, 0.2558, 0.2487, 0.2413, 0.2344, 0.2278, 0.2214, 0.2155, 0.2104, 0.2061,
        0.2032, 0.2020, 0.2034, 0.2165, 0.2230, 0.2313, 0.2417, 0.2546, 0.2706, 0.2901,
        0.3136, 0.3415, 0.3734, 0.4084, 0.4448, 0.4805, 0.5136, 0.5427, 0.5677, 0.5883,
        0.6053, 0.6191, 0.6393, 0.6518, 0.6589, 0.6621, 0.6625, 0.6607, 0.6573, 0.6528,
        0.6474, 0.6413, 0.6347, 0.6280, 0.6210, 0.6141, 0.6072, 0.6003, 0.5934, 0.5867,
        0.5804, 0.5743, 0.5685, 0.5630, 0.5577, 0.5527, 0.5481, 0.5438, 0.5397, 0.5359,
        0.5292, 0.5236, 0.5191, 0.5155, 0.5127, 0.5106, 0.5091, 0.5082, 0.5076, 0.5073,
        0.5072, 0.5073, 0.5075, 0.5078, 0.5082, 0.5090, 0.5098, 0.5106, 0.5113, 0.5120
    )

    // Standard G7 (Boat-tail Spitzer) Mach vs Cd table
    private val G7_MACH = doubleArrayOf(
        0.00, 0.05, 0.10, 0.15, 0.20, 0.25, 0.30, 0.35, 0.40, 0.45,
        0.50, 0.55, 0.60, 0.65, 0.70, 0.725, 0.75, 0.775, 0.80, 0.825,
        0.85, 0.875, 0.90, 0.925, 0.95, 0.975, 1.00, 1.025, 1.05, 1.075,
        1.10, 1.125, 1.15, 1.20, 1.25, 1.30, 1.35, 1.40, 1.45, 1.50,
        1.55, 1.60, 1.65, 1.70, 1.75, 1.80, 1.85, 1.90, 1.95, 2.00,
        2.05, 2.10, 2.15, 2.20, 2.25, 2.30, 2.35, 2.40, 2.45, 2.50,
        2.60, 2.70, 2.80, 2.90, 3.00, 3.10, 3.20, 3.30, 3.40, 3.50,
        3.60, 3.70, 3.80, 3.90, 4.00, 4.20, 4.40, 4.60, 4.80, 5.00
    )
    private val G7_CD = doubleArrayOf(
        0.1198, 0.1197, 0.1196, 0.1194, 0.1193, 0.1194, 0.1194, 0.1194, 0.1193, 0.1193,
        0.1194, 0.1193, 0.1194, 0.1197, 0.1202, 0.1207, 0.1215, 0.1226, 0.1242, 0.1266,
        0.1306, 0.1368, 0.1464, 0.1660, 0.2054, 0.2993, 0.3803, 0.4015, 0.4043, 0.4034,
        0.4014, 0.3987, 0.3955, 0.3884, 0.3810, 0.3732, 0.3657, 0.3580, 0.3506, 0.3434,
        0.3364, 0.3296, 0.3230, 0.3166, 0.3105, 0.3046, 0.2989, 0.2935, 0.2882, 0.2832,
        0.2784, 0.2738, 0.2694, 0.2652, 0.2612, 0.2574, 0.2537, 0.2503, 0.2469, 0.2438,
        0.2378, 0.2323, 0.2272, 0.2225, 0.2181, 0.2140, 0.2102, 0.2066, 0.2032, 0.2000,
        0.1970, 0.1942, 0.1915, 0.1890, 0.1866, 0.1822, 0.1782, 0.1746, 0.1712, 0.1681
    )

    fun calculateDensityAltitudeFeet(
        temperatureCelsius: Double,
        stationPressureHpa: Double,
        humidityPercent: Double
    ): Double = computeAtmosphere(temperatureCelsius, stationPressureHpa, humidityPercent).densityAltitudeFeet

    private data class Atmosphere(
        val densityRatio: Double,
        val speedOfSoundFps: Double,
        val densityAltitudeFeet: Double
    )

    private fun computeAtmosphere(
        temperatureCelsius: Double,
        stationPressureHpa: Double,
        humidityPercent: Double
    ): Atmosphere {
        val tempC = temperatureCelsius.coerceIn(-60.0, 65.0)
        val pressureHpa = stationPressureHpa.coerceIn(300.0, 1150.0)
        val rh = humidityPercent.coerceIn(0.0, 100.0)
        val tKelvin = tempC + 273.15

        // Saturation vapor pressure (Tetens formula, hPa)
        val esHpa = 6.1078 * exp((17.27 * tempC) / (tempC + 237.3))
        val vaporPressureHpa = ((rh / 100.0) * esHpa).coerceAtMost(pressureHpa * 0.5)
        val dryPressureHpa = pressureHpa - vaporPressureHpa

        // Humid air density (kg/m^3)
        val rd = 287.058
        val rv = 461.495
        val rho = (dryPressureHpa * 100.0) / (rd * tKelvin) + (vaporPressureHpa * 100.0) / (rv * tKelvin)
        val densityRatio = rho / STD_AIR_DENSITY_KG_M3

        // Speed of sound in humid air (m/s -> ft/s)
        val speedOfSoundMs = 331.3 * sqrt(tKelvin / 273.15) * (1.0 + 0.0016 * (vaporPressureHpa / pressureHpa))
        val speedOfSoundFps = speedOfSoundMs * UnitConverter.METERS_TO_FEET

        // Density altitude (ft)
        val densityAltitudeFeet = 145442.16 * (1.0 - densityRatio.pow(0.234969))

        return Atmosphere(
            densityRatio = densityRatio,
            speedOfSoundFps = speedOfSoundFps,
            densityAltitudeFeet = densityAltitudeFeet
        )
    }

    private fun lookupCd(mach: Double, dragModel: DragModel): Double {
        val machTable = if (dragModel == DragModel.G7) G7_MACH else G1_MACH
        val cdTable = if (dragModel == DragModel.G7) G7_CD else G1_CD
        if (mach <= machTable.first()) return cdTable.first()
        if (mach >= machTable.last()) return cdTable.last()

        var low = 0
        var high = machTable.size - 1
        while (high - low > 1) {
            val mid = (low + high) ushr 1
            if (machTable[mid] <= mach) low = mid else high = mid
        }
        val m0 = machTable[low]
        val m1 = machTable[high]
        val frac = (mach - m0) / (m1 - m0)
        return cdTable[low] + frac * (cdTable[high] - cdTable[low])
    }

    private data class SimState(
        val x: Double,
        val y: Double,
        val z: Double,
        val vx: Double,
        val vy: Double,
        val vz: Double,
        val t: Double
    )

    private fun simulateToDistance(
        targetDistanceFeet: Double,
        muzzleVelocityFps: Double,
        launchAngleRad: Double,
        sightHeightFeet: Double,
        bc: Double,
        dragModel: DragModel,
        atmosphere: Atmosphere,
        windX: Double,
        windZ: Double,
        inclinationRad: Double
    ): SimState {
        var x = 0.0
        var y = -sightHeightFeet
        var z = 0.0
        var vx = muzzleVelocityFps * cos(launchAngleRad)
        var vy = muzzleVelocityFps * sin(launchAngleRad)
        var vz = 0.0
        var t = 0.0

        val gx = -G_FT_S2 * sin(inclinationRad)
        val gy = -G_FT_S2 * cos(inclinationRad)
        val kOverBc = DRAG_FACTOR * atmosphere.densityRatio / bc.coerceAtLeast(0.05)
        val invSound = 1.0 / atmosphere.speedOfSoundFps

        val dtBase = 0.002 // 2ms RK4 step (~5 ft at 2500 fps) -> very fast & sub-0.01 MOA accuracy
        val maxTime = 12.0

        fun accel(cvx: Double, cvy: Double, cvz: Double): Triple<Double, Double, Double> {
            val rvx = cvx - windX
            val rvy = cvy
            val rvz = cvz - windZ
            val vRel = sqrt(rvx * rvx + rvy * rvy + rvz * rvz)
            val mach = vRel * invSound
            val cd = lookupCd(mach, dragModel)
            val dragFactor = kOverBc * cd * vRel
            return Triple(
                -dragFactor * rvx + gx,
                -dragFactor * rvy + gy,
                -dragFactor * rvz
            )
        }

        while (x < targetDistanceFeet && t < maxTime && vx > 50.0) {
            val prevX = x
            val prevY = y
            val prevZ = z
            val prevVx = vx
            val prevVy = vy
            val prevVz = vz
            val prevT = t

            val dt = dtBase
            val (ax1, ay1, az1) = accel(vx, vy, vz)

            val vx2 = vx + 0.5 * dt * ax1
            val vy2 = vy + 0.5 * dt * ay1
            val vz2 = vz + 0.5 * dt * az1
            val (ax2, ay2, az2) = accel(vx2, vy2, vz2)

            val vx3 = vx + 0.5 * dt * ax2
            val vy3 = vy + 0.5 * dt * ay2
            val vz3 = vz + 0.5 * dt * az2
            val (ax3, ay3, az3) = accel(vx3, vy3, vz3)

            val vx4 = vx + dt * ax3
            val vy4 = vy + dt * ay3
            val vz4 = vz + dt * az3
            val (ax4, ay4, az4) = accel(vx4, vy4, vz4)

            x += (dt / 6.0) * (vx + 2.0 * vx2 + 2.0 * vx3 + vx4)
            y += (dt / 6.0) * (vy + 2.0 * vy2 + 2.0 * vy3 + vy4)
            z += (dt / 6.0) * (vz + 2.0 * vz2 + 2.0 * vz3 + vz4)
            vx += (dt / 6.0) * (ax1 + 2.0 * ax2 + 2.0 * ax3 + ax4)
            vy += (dt / 6.0) * (ay1 + 2.0 * ay2 + 2.0 * ay3 + ay4)
            vz += (dt / 6.0) * (az1 + 2.0 * az2 + 2.0 * az3 + az4)
            t += dt

            if (x >= targetDistanceFeet && x > prevX) {
                val frac = (targetDistanceFeet - prevX) / (x - prevX)
                return SimState(
                    x = targetDistanceFeet,
                    y = prevY + frac * (y - prevY),
                    z = prevZ + frac * (z - prevZ),
                    vx = prevVx + frac * (vx - prevVx),
                    vy = prevVy + frac * (vy - prevVy),
                    vz = prevVz + frac * (vz - prevVz),
                    t = prevT + frac * (t - prevT)
                )
            }
        }

        return SimState(x, y, z, vx, vy, vz, t)
    }

    /**
     * Solves for the bore launch elevation angle (radians) that puts the bullet at y = 0
     * at the specified zero range on level ground with zero wind.
     */
    private fun solveZeroAngleRad(
        zeroRangeFeet: Double,
        muzzleVelocityFps: Double,
        sightHeightFeet: Double,
        bc: Double,
        dragModel: DragModel,
        atmosphere: Atmosphere
    ): Double {
        if (zeroRangeFeet <= 1.0) return 0.0

        var angle = atan2(sightHeightFeet, zeroRangeFeet) + 0.0005
        repeat(6) {
            val state = simulateToDistance(
                targetDistanceFeet = zeroRangeFeet,
                muzzleVelocityFps = muzzleVelocityFps,
                launchAngleRad = angle,
                sightHeightFeet = sightHeightFeet,
                bc = bc,
                dragModel = dragModel,
                atmosphere = atmosphere,
                windX = 0.0,
                windZ = 0.0,
                inclinationRad = 0.0
            )
            if (abs(state.y) < 1e-5) return angle
            // First-order correction: dy/d(angle) ~= zeroRangeFeet
            angle -= state.y / zeroRangeFeet
        }
        return angle
    }

    /**
     * Miller gyroscopic stability factor (Sg) adjusted for velocity and atmospheric density.
     */
    fun calculateGyroscopicStability(
        weightGrains: Double,
        diameterInches: Double,
        lengthInches: Double,
        twistRateInches: Double,
        muzzleVelocityFps: Double,
        temperatureCelsius: Double,
        stationPressureHpa: Double
    ): Double {
        if (twistRateInches <= 0.0 || diameterInches <= 0.0 || lengthInches <= 0.0 || weightGrains <= 0.0) {
            return 1.5
        }
        val t = twistRateInches / diameterInches
        val l = lengthInches / diameterInches
        val sgBase = (30.0 * weightGrains) / (t * t * diameterInches.pow(3) * l * (1.0 + l * l))
        val fv = (muzzleVelocityFps / 2800.0).pow(1.0 / 3.0)
        val tempF = UnitConverter.celsiusToFahrenheit(temperatureCelsius)
        val pressureInHg = stationPressureHpa * 0.029529983
        val ftp = ((tempF + 460.0) / 519.0) * (29.92 / pressureInHg.coerceAtLeast(15.0))
        return (sgBase * fv * ftp).coerceIn(0.5, 10.0)
    }

    /**
     * Full ballistic calculation returning elevation/windage holds, reticle coordinates, and telemetry.
     */
    fun calculate(input: BallisticInput): BallisticResult {
        val atmosphere = computeAtmosphere(
            temperatureCelsius = input.temperatureCelsius,
            stationPressureHpa = input.stationPressureHpa,
            humidityPercent = input.humidityPercent
        )

        val sg = calculateGyroscopicStability(
            weightGrains = input.bulletWeightGrains,
            diameterInches = input.bulletDiameterInches,
            lengthInches = input.bulletLengthInches,
            twistRateInches = input.twistRateInches,
            muzzleVelocityFps = input.muzzleVelocityFps,
            temperatureCelsius = input.temperatureCelsius,
            stationPressureHpa = input.stationPressureHpa
        )

        if (input.distanceYards <= 0.1) {
            val energy = (input.bulletWeightGrains * input.muzzleVelocityFps.pow(2)) / 450436.68
            return BallisticResult(
                dropInches = input.sightHeightInches,
                impactWindageInches = 0.0,
                totalMOA = 0.0,
                windageMOA = 0.0,
                totalMil = 0.0,
                windageMil = 0.0,
                reticleImpactXMOA = 0.0,
                reticleImpactYMOA = 0.0,
                timeOfFlightSeconds = 0.0,
                remainingVelocityFps = input.muzzleVelocityFps,
                remainingEnergyFtLbs = energy,
                machNumber = input.muzzleVelocityFps / atmosphere.speedOfSoundFps,
                densityAltitudeFeet = atmosphere.densityAltitudeFeet,
                spinDriftInches = 0.0,
                coriolisHorizontalInches = 0.0,
                coriolisVerticalInches = 0.0,
                gyroscopicStability = sg
            )
        }

        val targetFeet = input.distanceYards * 3.0
        val zeroFeet = input.zeroRangeYards * 3.0
        val sightHeightFeet = input.sightHeightInches / 12.0
        val inclinationRad = Math.toRadians(input.inclinationDeg.coerceIn(-89.0, 89.0))

        // 1. Solve zero angle on level ground (zeroed under current atmosphere or standard atmosphere)
        val zeroAngleRad = solveZeroAngleRad(
            zeroRangeFeet = zeroFeet,
            muzzleVelocityFps = input.muzzleVelocityFps,
            sightHeightFeet = sightHeightFeet,
            bc = input.ballisticCoefficient,
            dragModel = input.dragModel,
            atmosphere = atmosphere
        )

        // 2. Decompose wind vector relative to shooter's line of sight
        // relativeWindAngleDeg = direction wind is blowing FROM (0=headwind, 90=from right/3 o'clock, 270=from left/9 o'clock)
        val windFps = input.windSpeedMph * 1.4666667
        val windAngleRad = Math.toRadians(input.relativeWindAngleDeg)
        val windX = -windFps * cos(windAngleRad) // Headwind (0 deg) => negative X air velocity
        val windZ = -windFps * sin(windAngleRad) // Wind from right (90 deg) => blows left (-Z)

        // 3. Integrate 3-DOF trajectory to target slant distance
        val state = simulateToDistance(
            targetDistanceFeet = targetFeet,
            muzzleVelocityFps = input.muzzleVelocityFps,
            launchAngleRad = zeroAngleRad,
            sightHeightFeet = sightHeightFeet,
            bc = input.ballisticCoefficient,
            dragModel = input.dragModel,
            atmosphere = atmosphere,
            windX = windX,
            windZ = windZ,
            inclinationRad = inclinationRad
        )

        val tof = state.t

        // 4. Spin Drift (Litz empirical formula, inches; + = right, - = left)
        val spinDriftInches = if (input.twistRateInches > 0.0) {
            val mag = 1.25 * (sg + 1.2) * tof.pow(1.83)
            if (input.isRightHandTwist) mag else -mag
        } else {
            0.0
        }

        // 5. Coriolis & Eotvos corrections (when latitude is provided)
        val (coriolisHorizInches, coriolisVertInches) = if (input.latitudeDeg != null) {
            val latRad = Math.toRadians(input.latitudeDeg)
            val azRad = Math.toRadians(input.azimuthDeg)
            // Horizontal deflection: + right in Northern Hemisphere
            val horiz = EARTH_OMEGA_RAD_S * sin(latRad) * targetFeet * tof * 12.0
            // Vertical Eotvos deflection: + high when shooting East, - low when shooting West
            val vert = EARTH_OMEGA_RAD_S * cos(latRad) * sin(azRad) * targetFeet * tof * 12.0
            horiz to vert
        } else {
            0.0 to 0.0
        }

        // Total bullet impact position relative to LOS (inches)
        val impactYInches = state.y * 12.0 + coriolisVertInches // + above LOS, - below LOS
        val impactZInches = state.z * 12.0 + spinDriftInches + coriolisHorizInches // + right of LOS, - left of LOS

        // Drop (positive = bullet fell below LOS)
        val dropInches = -impactYInches

        // Convert linear offsets to angular MOA & MRAD
        val inchesPerMOA = (input.distanceYards / 100.0) * INCHES_PER_MOA_AT_100YD
        val elevationHoldMOA = dropInches / inchesPerMOA // + = dial UP
        // If bullet hits LEFT (impactZInches < 0), shooter must dial/hold RIGHT (windageHoldMOA > 0)
        val windageHoldMOA = -impactZInches / inchesPerMOA

        val elevationHoldMil = elevationHoldMOA / UnitConverter.MOA_PER_MIL
        val windageHoldMil = windageHoldMOA / UnitConverter.MOA_PER_MIL

        // Reticle impact / holdover coordinates:
        // Y positive = below center (drop), X positive = right of center (bullet drifted right)
        val reticleImpactYMOA = elevationHoldMOA
        val reticleImpactXMOA = impactZInches / inchesPerMOA

        val remainingVelocity = sqrt(state.vx * state.vx + state.vy * state.vy + state.vz * state.vz)
        val remainingEnergy = (input.bulletWeightGrains * remainingVelocity * remainingVelocity) / 450436.68
        val mach = remainingVelocity / atmosphere.speedOfSoundFps

        return BallisticResult(
            dropInches = dropInches,
            impactWindageInches = impactZInches,
            totalMOA = elevationHoldMOA,
            windageMOA = windageHoldMOA,
            totalMil = elevationHoldMil,
            windageMil = windageHoldMil,
            reticleImpactXMOA = reticleImpactXMOA,
            reticleImpactYMOA = reticleImpactYMOA,
            timeOfFlightSeconds = tof,
            remainingVelocityFps = remainingVelocity,
            remainingEnergyFtLbs = remainingEnergy,
            machNumber = mach,
            densityAltitudeFeet = atmosphere.densityAltitudeFeet,
            spinDriftInches = spinDriftInches,
            coriolisHorizontalInches = coriolisHorizInches,
            coriolisVerticalInches = coriolisVertInches,
            gyroscopicStability = sg
        )
    }

    /**
     * Convenience overload preserving simple parameter calling style.
     */
    fun calculate(
        distance: Double,
        velocity: Double,
        bc: Double,
        windSpeed: Double,
        windAngle: Double,
        temperature: Double = 15.0,
        pressure: Double = 1013.25,
        humidity: Double = 50.0,
        zeroRangeYards: Double = 100.0,
        sightHeightInches: Double = 2.0,
        inclinationDeg: Double = 0.0,
        dragModel: DragModel = DragModel.G1
    ): BallisticResult {
        return calculate(
            BallisticInput(
                distanceYards = distance,
                muzzleVelocityFps = velocity,
                ballisticCoefficient = bc,
                dragModel = dragModel,
                zeroRangeYards = zeroRangeYards,
                sightHeightInches = sightHeightInches,
                windSpeedMph = windSpeed,
                relativeWindAngleDeg = windAngle,
                inclinationDeg = inclinationDeg,
                temperatureCelsius = temperature,
                stationPressureHpa = pressure,
                humidityPercent = humidity
            )
        )
    }

    /**
     * Generates a complete meter-based trajectory / DOPE table for saving with a weapon loadout.
     * Computes every 50m up to 300m and every 100m beyond 300m up to [ammo.maxRangeMeters],
     * using standard ICAO conditions and a 5 m/s (~11.2 mph) full-value crosswind reference.
     */
    fun generateTrajectoryTable(
        platform: com.hardcode.rangebuddy.models.Platform,
        ammo: com.hardcode.rangebuddy.models.Ammunition,
        zeroRangeMeters: Double,
        sightHeightMm: Double,
        temperatureCelsius: Double = 15.0,
        stationPressureHpa: Double = 1013.25,
        humidityPercent: Double = 50.0
    ): List<com.hardcode.rangebuddy.models.TrajectoryPoint> {
        val mvFps = com.hardcode.rangebuddy.models.DataRepository.effectiveMuzzleVelocityFps(ammo, platform)
        val zeroYards = UnitConverter.metersToYards(zeroRangeMeters)
        val sightHeightIn = UnitConverter.mmToInches(sightHeightMm)
        val refWindMph = UnitConverter.metersPerSecondToMph(5.0) // 5 m/s reference full crosswind

        val ranges = buildList {
            var r = 50
            while (r <= ammo.maxRangeMeters) {
                add(r)
                r += if (r < 300) 50 else 100
            }
            if (lastOrNull() != ammo.maxRangeMeters) add(ammo.maxRangeMeters)
        }

        return ranges.map { rangeM ->
            val res = calculate(
                BallisticInput(
                    distanceYards = UnitConverter.metersToYards(rangeM.toDouble()),
                    muzzleVelocityFps = mvFps,
                    ballisticCoefficient = ammo.ballisticCoefficient,
                    dragModel = ammo.dragModel,
                    bulletWeightGrains = ammo.weightGrains,
                    bulletDiameterInches = ammo.diameterInches,
                    bulletLengthInches = ammo.lengthInches,
                    zeroRangeYards = zeroYards,
                    sightHeightInches = sightHeightIn,
                    windSpeedMph = refWindMph,
                    relativeWindAngleDeg = 90.0,
                    inclinationDeg = 0.0,
                    temperatureCelsius = temperatureCelsius,
                    stationPressureHpa = stationPressureHpa,
                    humidityPercent = humidityPercent,
                    twistRateInches = platform.twistRateInches,
                    isRightHandTwist = platform.isRightHandTwist
                )
            )
            com.hardcode.rangebuddy.models.TrajectoryPoint(
                rangeMeters = rangeM,
                dropCm = UnitConverter.inchesToCm(res.dropInches),
                dropMOA = res.totalMOA,
                dropMil = res.totalMil,
                windDriftCm5Ms = UnitConverter.inchesToCm(res.impactWindageInches),
                windMOA5Ms = res.windageMOA,
                windMil5Ms = res.windageMil,
                velocityMs = UnitConverter.fpsToMetersPerSecond(res.remainingVelocityFps),
                velocityFps = res.remainingVelocityFps,
                energyJoules = UnitConverter.ftLbsToJoules(res.remainingEnergyFtLbs),
                timeOfFlightSec = res.timeOfFlightSeconds,
                mach = res.machNumber
            )
        }
    }
}
