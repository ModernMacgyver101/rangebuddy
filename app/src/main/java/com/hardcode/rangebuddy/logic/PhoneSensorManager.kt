package com.hardcode.rangebuddy.logic

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.*

data class SensorReadings(
    val trueHeadingDegrees: Float = 0f,
    val magneticHeadingDegrees: Float = 0f,
    val magneticDeclinationDegrees: Float = 0f,
    val inclinationDegrees: Float = 0f, // Positive = uphill, Negative = downhill
    val cantDegrees: Float = 0f,        // Positive = canted right, Negative = canted left
    val barometricPressureHpa: Float? = null,
    val ambientTempCelsius: Float? = null,
    val relativeHumidityPercent: Float? = null,
    val hasCompass: Boolean = false,
    val hasBarometer: Boolean = false,
    val compassAccuracy: Int = SensorManager.SENSOR_STATUS_UNRELIABLE
)

/**
 * Manages phone hardware sensors relevant to ballistics:
 * - Fused orientation (Rotation Vector with Accel+Mag fallback) for True North compass,
 *   target inclination (pitch/cosine angle), and rifle/device cant (roll).
 * - Hardware Barometer (TYPE_PRESSURE) for true local station pressure.
 * - Optional ambient temperature & humidity sensors when present on rugged devices.
 */
class PhoneSensorManager private constructor(context: Context) {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val rotationVectorSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelerometerSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magnetometerSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val pressureSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)
    private val ambientTempSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_AMBIENT_TEMPERATURE)
    private val humiditySensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_RELATIVE_HUMIDITY)

    private val hasCompassHardware = rotationVectorSensor != null || (accelerometerSensor != null && magnetometerSensor != null)
    private val hasBarometerHardware = pressureSensor != null

    private val _readings = MutableStateFlow(
        SensorReadings(
            hasCompass = hasCompassHardware,
            hasBarometer = hasBarometerHardware
        )
    )
    val readings: StateFlow<SensorReadings> = _readings.asStateFlow()

    @Volatile
    private var magneticDeclinationDeg: Float = 0f

    private val rotationMatrix = FloatArray(9)
    private val lastAccel = FloatArray(3)
    private val lastMag = FloatArray(3)
    private var hasAccel = false
    private var hasMag = false

    // Circular EMA filter state for smooth compass without 0/360 wrap glitches
    private var smoothedSinAz = 0.0
    private var smoothedCosAz = 1.0
    private var azimuthInitialized = false
    private var smoothedPitch = 0f
    private var smoothedCant = 0f
    private var smoothedPressure: Float? = null

    private var activeListeners = 0

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_ROTATION_VECTOR -> {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    processRotationMatrix(rotationMatrix)
                }
                Sensor.TYPE_ACCELEROMETER -> {
                    val alpha = 0.2f
                    if (!hasAccel) {
                        System.arraycopy(event.values, 0, lastAccel, 0, 3)
                        hasAccel = true
                    } else {
                        for (i in 0..2) lastAccel[i] += alpha * (event.values[i] - lastAccel[i])
                    }
                    if (hasMag && SensorManager.getRotationMatrix(rotationMatrix, null, lastAccel, lastMag)) {
                        processRotationMatrix(rotationMatrix)
                    }
                }
                Sensor.TYPE_MAGNETIC_FIELD -> {
                    val alpha = 0.2f
                    if (!hasMag) {
                        System.arraycopy(event.values, 0, lastMag, 0, 3)
                        hasMag = true
                    } else {
                        for (i in 0..2) lastMag[i] += alpha * (event.values[i] - lastMag[i])
                    }
                    if (hasAccel && SensorManager.getRotationMatrix(rotationMatrix, null, lastAccel, lastMag)) {
                        processRotationMatrix(rotationMatrix)
                    }
                }
                Sensor.TYPE_PRESSURE -> {
                    val rawHpa = event.values[0]
                    if (rawHpa in 300f..1150f) {
                        val current = smoothedPressure
                        val next = if (current == null) rawHpa else current + 0.15f * (rawHpa - current)
                        smoothedPressure = next
                        _readings.value = _readings.value.copy(
                            barometricPressureHpa = next,
                            hasBarometer = true
                        )
                    }
                }
                Sensor.TYPE_AMBIENT_TEMPERATURE -> {
                    val tempC = event.values[0]
                    if (tempC in -60f..85f) {
                        _readings.value = _readings.value.copy(ambientTempCelsius = tempC)
                    }
                }
                Sensor.TYPE_RELATIVE_HUMIDITY -> {
                    val rh = event.values[0].coerceIn(0f, 100f)
                    _readings.value = _readings.value.copy(relativeHumidityPercent = rh)
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
            if (sensor?.type == Sensor.TYPE_ROTATION_VECTOR || sensor?.type == Sensor.TYPE_MAGNETIC_FIELD) {
                _readings.value = _readings.value.copy(compassAccuracy = accuracy)
            }
        }
    }

    /**
     * Extracts heading, inclination, and cant directly from the 3x3 world-to-device rotation matrix
     * without gimbal lock when aiming the top edge or back camera downrange.
     *
     * Android's rotationMatrix R transforms device coordinates (X=right, Y=top, Z=out-of-screen)
     * to world ENU coordinates (X=East, Y=North, Z=Up):
     * - Top edge (+Y_dev) in world ENU is column 1: (R[1], R[4], R[7])
     * - Back camera (-Z_dev) in world ENU is -column 2: (-R[2], -R[5], -R[8])
     * - Right edge (+X_dev) world-Up component is R[6]
     */
    private fun processRotationMatrix(r: FloatArray) {
        val topUp = r[7].toDouble()
        val east: Double
        val north: Double
        val up: Double

        if (abs(topUp) > 0.92) {
            // Device is held nearly vertical (portrait sighting); use back-camera axis (-Z_dev)
            east = -r[2].toDouble()
            north = -r[5].toDouble()
            up = -r[8].toDouble()
        } else {
            // Normal flat or angled handheld orientation; use top edge (+Y_dev)
            east = r[1].toDouble()
            north = r[4].toDouble()
            up = topUp
        }

        val rawMagAzRad = atan2(east, north)
        val alpha = 0.18
        if (!azimuthInitialized) {
            smoothedSinAz = sin(rawMagAzRad)
            smoothedCosAz = cos(rawMagAzRad)
            azimuthInitialized = true
        } else {
            smoothedSinAz += alpha * (sin(rawMagAzRad) - smoothedSinAz)
            smoothedCosAz += alpha * (cos(rawMagAzRad) - smoothedCosAz)
        }

        val smoothMagDeg = ((Math.toDegrees(atan2(smoothedSinAz, smoothedCosAz)) + 360.0) % 360.0).toFloat()
        val trueDeg = ((smoothMagDeg + magneticDeclinationDeg + 360f) % 360f)

        val rawPitchDeg = Math.toDegrees(asin(up.coerceIn(-1.0, 1.0))).toFloat()
        val rawCantDeg = (-Math.toDegrees(asin(r[6].toDouble().coerceIn(-1.0, 1.0)))).toFloat()

        smoothedPitch += 0.2f * (rawPitchDeg - smoothedPitch)
        smoothedCant += 0.2f * (rawCantDeg - smoothedCant)

        _readings.value = _readings.value.copy(
            trueHeadingDegrees = trueDeg,
            magneticHeadingDegrees = smoothMagDeg,
            magneticDeclinationDegrees = magneticDeclinationDeg,
            inclinationDegrees = smoothedPitch.coerceIn(-89f, 89f),
            cantDegrees = smoothedCant.coerceIn(-90f, 90f),
            hasCompass = true
        )
    }

    /**
     * Updates magnetic declination using WMM via Android's GeomagneticField so compass
     * headings are accurately referenced to True North.
     */
    fun updateLocationForDeclination(latitude: Double, longitude: Double, altitudeMeters: Double) {
        val field = GeomagneticField(
            latitude.toFloat(),
            longitude.toFloat(),
            altitudeMeters.toFloat(),
            System.currentTimeMillis()
        )
        magneticDeclinationDeg = field.declination
        val current = _readings.value
        val updatedTrue = (current.magneticHeadingDegrees + magneticDeclinationDeg + 360f) % 360f
        _readings.value = current.copy(
            magneticDeclinationDegrees = magneticDeclinationDeg,
            trueHeadingDegrees = updatedTrue
        )
    }

    @Synchronized
    fun startListening() {
        activeListeners++
        if (activeListeners > 1) return

        if (rotationVectorSensor != null) {
            sensorManager.registerListener(sensorListener, rotationVectorSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            accelerometerSensor?.let {
                sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI)
            }
            magnetometerSensor?.let {
                sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI)
            }
        }
        pressureSensor?.let {
            sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        ambientTempSensor?.let {
            sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        humiditySensor?.let {
            sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    @Synchronized
    fun stopListening() {
        activeListeners = (activeListeners - 1).coerceAtLeast(0)
        if (activeListeners == 0) {
            sensorManager.unregisterListener(sensorListener)
        }
    }

    companion object {
        @Volatile
        private var instance: PhoneSensorManager? = null

        fun getInstance(context: Context): PhoneSensorManager {
            return instance ?: synchronized(this) {
                instance ?: PhoneSensorManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
