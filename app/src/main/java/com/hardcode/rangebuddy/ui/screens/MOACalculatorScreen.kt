package com.hardcode.rangebuddy.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PinDrop
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hardcode.rangebuddy.logic.*
import com.hardcode.rangebuddy.models.DataRepository
import com.hardcode.rangebuddy.ui.components.MetricTile
import com.hardcode.rangebuddy.ui.components.NoviceTipBox
import com.hardcode.rangebuddy.ui.components.RangeSectionCard
import com.hardcode.rangebuddy.ui.components.ReticleView
import com.hardcode.rangebuddy.ui.components.StatusPill
import com.hardcode.rangebuddy.viewmodels.LoadoutViewModel
import com.hardcode.rangebuddy.viewmodels.SettingsViewModel
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@SuppressLint("ClickableViewAccessibility")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MOACalculatorScreen(
    onBack: () -> Unit,
    onEditSetup: () -> Unit,
    settingsViewModel: SettingsViewModel,
    loadoutViewModel: LoadoutViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    val windSpeedUnit by settingsViewModel.windSpeedUnit.collectAsState()
    val tempUnit by settingsViewModel.temperatureUnit.collectAsState()
    val bulletDropUnit by settingsViewModel.bulletDropUnit.collectAsState()
    val guidedMode by settingsViewModel.guidedMode.collectAsState()

    // Predetermined Setup Loadout (Platform, Caliber, Ammo, Optic, Zero, Sight Height, Saved Trajectory)
    val activeLoadout by loadoutViewModel.activeLoadout.collectAsState()
    val selectedPlatform = remember(activeLoadout.platformName) { DataRepository.findPlatform(activeLoadout.platformName) }
    val selectedAmmo = remember(activeLoadout.caliber, activeLoadout.ammoName) {
        DataRepository.findAmmo(activeLoadout.caliber, activeLoadout.ammoName)
    }
    val selectedOptic = remember(activeLoadout.opticName) { DataRepository.findOptic(activeLoadout.opticName) }
    val zeroRangeMeters = activeLoadout.zeroRangeMeters
    val sightHeightInches = remember(activeLoadout.sightHeightMm) { UnitConverter.mmToInches(activeLoadout.sightHeightMm) }

    // Initialize osmdroid synchronously BEFORE any MapView is constructed so User-Agent & tile cache are valid
    remember(context) {
        Configuration.getInstance().load(context, context.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
        Configuration.getInstance().userAgentValue = context.packageName
        true
    }

    // Managers & Providers
    val weatherManager = remember { WeatherManager.getInstance() }
    val currentWeather by weatherManager.currentWeather.collectAsState()
    val isWeatherLoading by weatherManager.isLoading.collectAsState()
    val weatherError by weatherManager.errorMessage.collectAsState()

    val locationManager = remember { LocationManager.getInstance(context) }
    val locationFix by locationManager.locationFix.collectAsState()
    val userLocation = remember(locationFix) { locationFix.toGeoPoint() }

    val phoneSensorManager = remember { PhoneSensorManager.getInstance(context) }
    val sensorReadings by phoneSensorManager.readings.collectAsState()

    val elevationProvider = remember { ElevationProvider() }
    val deadSpaceManager = remember { DeadSpaceManager.getInstance() }
    val deadSpaceOverlay by deadSpaceManager.deadSpaceOverlay.collectAsState()

    // Canonical Ballistic Sliders (Distances strictly in METERS)
    val maxRangeMeters = selectedAmmo.maxRangeMeters.coerceAtLeast(300).toFloat()
    var distanceMeters by remember(selectedAmmo.name) {
        mutableFloatStateOf(300f.coerceAtMost(maxRangeMeters))
    }

    var elevationMeters by remember { mutableFloatStateOf(0f) }
    var temperatureCelsius by remember { mutableFloatStateOf(15f) }
    var stationPressureHpa by remember { mutableFloatStateOf(1013.25f) }
    var humidityPercent by remember { mutableFloatStateOf(50f) }
    var windSpeedMps by remember { mutableFloatStateOf(0f) }
    var windDirectionDeg by remember { mutableFloatStateOf(90f) }
    var userHeadingDeg by remember { mutableFloatStateOf(0f) }
    var inclinationDeg by remember { mutableFloatStateOf(0f) }

    // Auto-Sync Flags (ON by default so all sliders auto-adjust from weather & sensors)
    var autoSyncWeather by remember { mutableStateOf(true) }
    var autoSyncElevation by remember { mutableStateOf(true) }
    var isLiveHeading by remember { mutableStateOf(sensorReadings.hasCompass) }
    var isLiveIncline by remember { mutableStateOf(false) }
    var useBarometer by remember { mutableStateOf(sensorReadings.hasBarometer) }
    var useCoriolis by remember { mutableStateOf(true) }
    var showSavedTrajectory by remember { mutableStateOf(false) }
    var expandEnvironmentSliders by remember { mutableStateOf(true) }

    // Map & Terrain Target Ping State (Tap-to-Ping ON by default)
    var isMapLocked by remember { mutableStateOf(false) }
    var isMeasureMode by remember { mutableStateOf(true) }
    var isDeadSpaceEnabled by remember { mutableStateOf(false) }
    var targetLocation by remember { mutableStateOf<GeoPoint?>(null) }
    var targetHorizMeters by remember { mutableStateOf<Double?>(null) }
    var targetSlantMeters by remember { mutableStateOf<Double?>(null) }
    var targetAzimuthTrueDeg by remember { mutableStateOf<Double?>(null) }
    var shooterTerrainElevMeters by remember { mutableStateOf<Double?>(null) }
    var targetTerrainElevMeters by remember { mutableStateOf<Double?>(null) }
    var targetDeltaElevMeters by remember { mutableStateOf<Double?>(null) }
    var isFetchingTerrain by remember { mutableStateOf(false) }
    var currentTileSource by remember { mutableStateOf(TileSourceFactory.MAPNIK) }
    var mapCenterRequestCount by remember { mutableIntStateOf(0) }

    // Permissions
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            hasLocationPermission = true
        }
    }

    LaunchedEffect(Unit) {
        if (!hasLocationPermission) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    // Lifecycle-scoped Location & Phone Sensors
    DisposableEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            locationManager.startTracking()
        }
        onDispose {
            if (hasLocationPermission) {
                locationManager.stopTracking()
            }
        }
    }

    DisposableEffect(Unit) {
        phoneSensorManager.startListening()
        onDispose {
            phoneSensorManager.stopListening()
        }
    }

    // Fetch weather on launch and re-fetch only across ~1 km grid cells (prevents GPS jitter spam)
    LaunchedEffect(Unit) {
        if (currentWeather == null) {
            weatherManager.fetchWeather(userLocation.latitude, userLocation.longitude, force = false)
        }
    }

    val latGridKey = (locationFix.latitude * 100.0).roundToInt()
    val lonGridKey = (locationFix.longitude * 100.0).roundToInt()
    LaunchedEffect(locationFix.hasRealFix, latGridKey, lonGridKey) {
        if (locationFix.hasRealFix) {
            phoneSensorManager.updateLocationForDeclination(
                locationFix.latitude,
                locationFix.longitude,
                locationFix.altitudeMeters
            )
            weatherManager.fetchWeather(locationFix.latitude, locationFix.longitude, force = false)

            // Proactively estimate shooter's ground elevation via Terrarium DEM for accurate slope/incline
            val demShooterElev = elevationProvider.fetchElevation(locationFix.latitude, locationFix.longitude)
            if (demShooterElev != null) {
                shooterTerrainElevMeters = demShooterElev
                if (autoSyncElevation) {
                    elevationMeters = demShooterElev.toFloat().coerceIn(-100f, 4500f)
                }
            }
        }
    }

    // Auto-sync Shooter Elevation from Terrarium DEM, GPS altitude, or weather terrain elevation
    LaunchedEffect(
        autoSyncElevation,
        shooterTerrainElevMeters,
        locationFix.hasAltitude,
        locationFix.altitudeMeters,
        currentWeather?.elevationMeters
    ) {
        if (!autoSyncElevation) return@LaunchedEffect
        val syncedElev = when {
            shooterTerrainElevMeters != null -> shooterTerrainElevMeters
            locationFix.hasRealFix && locationFix.hasAltitude -> locationFix.altitudeMeters
            currentWeather?.elevationMeters != null -> currentWeather!!.elevationMeters
            else -> null
        }
        if (syncedElev != null) {
            elevationMeters = syncedElev.toFloat().coerceIn(-100f, 4500f)
            if (!useBarometer && currentWeather == null) {
                stationPressureHpa = UnitConverter.standardPressureHpaAtElevationMeters(syncedElev).toFloat()
            }
        }
    }

    // Auto-sync Compass Heading
    LaunchedEffect(isLiveHeading, sensorReadings.trueHeadingDegrees) {
        if (isLiveHeading && sensorReadings.hasCompass) {
            userHeadingDeg = sensorReadings.trueHeadingDegrees
        }
    }

    // Auto-sync Inclinometer Slope
    LaunchedEffect(isLiveIncline, sensorReadings.inclinationDegrees) {
        if (isLiveIncline && sensorReadings.hasCompass) {
            inclinationDeg = sensorReadings.inclinationDegrees.coerceIn(-60f, 60f)
        }
    }

    // Auto-sync Hardware Barometer & Ambient Temp/Humidity sensors when present
    LaunchedEffect(useBarometer, sensorReadings.barometricPressureHpa) {
        val baro = sensorReadings.barometricPressureHpa
        if (useBarometer && baro != null) {
            stationPressureHpa = baro.coerceIn(600f, 1100f)
        }
    }

    LaunchedEffect(autoSyncWeather, sensorReadings.ambientTempCelsius, sensorReadings.relativeHumidityPercent) {
        if (!autoSyncWeather) return@LaunchedEffect
        sensorReadings.ambientTempCelsius?.let { temperatureCelsius = it.coerceIn(-30f, 55f) }
        sensorReadings.relativeHumidityPercent?.let { humidityPercent = it.coerceIn(0f, 100f) }
    }

    // Auto-sync Temperature, Station Pressure, Humidity, Wind Speed & Direction from Weather
    LaunchedEffect(autoSyncWeather, currentWeather) {
        if (!autoSyncWeather) return@LaunchedEffect
        currentWeather?.let { weather ->
            if (sensorReadings.ambientTempCelsius == null) {
                temperatureCelsius = weather.temperature.toFloat().coerceIn(-30f, 55f)
            }
            if (!useBarometer || sensorReadings.barometricPressureHpa == null) {
                stationPressureHpa = weather.pressure.toFloat().coerceIn(600f, 1100f)
            }
            if (sensorReadings.relativeHumidityPercent == null) {
                humidityPercent = weather.humidity.toFloat().coerceIn(0f, 100f)
            }
            windSpeedMps = weather.windSpeed.toFloat().coerceIn(0f, 25f)
            windDirectionDeg = weather.windDirection.toFloat()
        }
    }

    // Map Target Ping: estimate shooter elevation + pinged target elevation, compute ΔElev, slope, slant range & azimuth
    LaunchedEffect(targetLocation) {
        val target = targetLocation
        if (target == null) {
            targetHorizMeters = null
            targetSlantMeters = null
            targetAzimuthTrueDeg = null
            targetTerrainElevMeters = null
            targetDeltaElevMeters = null
            return@LaunchedEffect
        }
        val horizMeters = userLocation.distanceToAsDouble(target)
        val bearing = UnitConverter.calculateBearingDegrees(
            userLocation.latitude, userLocation.longitude,
            target.latitude, target.longitude
        )
        targetHorizMeters = horizMeters
        targetSlantMeters = horizMeters
        targetAzimuthTrueDeg = bearing
        isLiveHeading = false
        userHeadingDeg = bearing.toFloat()
        distanceMeters = horizMeters.toFloat().coerceIn(0f, maxRangeMeters)

        isFetchingTerrain = true
        val elevations = elevationProvider.fetchElevations(
            listOf(
                userLocation.latitude to userLocation.longitude,
                target.latitude to target.longitude
            )
        )
        isFetchingTerrain = false

        if (elevations != null && elevations.size == 2) {
            val shooterElev = elevations[0]
            val targetElev = elevations[1]
            val deltaElev = targetElev - shooterElev
            shooterTerrainElevMeters = shooterElev
            targetTerrainElevMeters = targetElev
            targetDeltaElevMeters = deltaElev
            if (autoSyncElevation) {
                elevationMeters = shooterElev.toFloat().coerceIn(-100f, 4500f)
            }
            val slopeDeg = UnitConverter.calculateInclinationDegrees(horizMeters, deltaElev)
            val slantMeters = UnitConverter.calculateSlantDistanceMeters(horizMeters, deltaElev)
            targetSlantMeters = slantMeters
            isLiveIncline = false
            inclinationDeg = slopeDeg.toFloat().coerceIn(-60f, 60f)
            distanceMeters = slantMeters.toFloat().coerceIn(0f, maxRangeMeters)
        } else {
            targetTerrainElevMeters = null
            targetDeltaElevMeters = null
        }
    }

    val effectiveMvFps = remember(selectedAmmo, selectedPlatform) {
        DataRepository.effectiveMuzzleVelocityFps(selectedAmmo, selectedPlatform)
    }
    val effectiveMvMs = remember(effectiveMvFps) { UnitConverter.fpsToMetersPerSecond(effectiveMvFps) }

    // 3-DOF G1/G7 Ballistic Solver
    val ballisticResult = remember(
        selectedAmmo, selectedPlatform, effectiveMvFps, distanceMeters, zeroRangeMeters,
        sightHeightInches, windSpeedMps, windDirectionDeg, userHeadingDeg, inclinationDeg,
        temperatureCelsius, stationPressureHpa, humidityPercent, useCoriolis, locationFix
    ) {
        val windSpeedMph = UnitConverter.metersPerSecondToMph(windSpeedMps.toDouble())
        val relativeWindAngle = UnitConverter.normalizeAngle(windDirectionDeg.toDouble() - userHeadingDeg.toDouble())

        BallisticsEngine.calculate(
            BallisticInput(
                distanceYards = UnitConverter.metersToYards(distanceMeters.toDouble()),
                muzzleVelocityFps = effectiveMvFps,
                ballisticCoefficient = selectedAmmo.ballisticCoefficient,
                dragModel = selectedAmmo.dragModel,
                bulletWeightGrains = selectedAmmo.weightGrains,
                bulletDiameterInches = selectedAmmo.diameterInches,
                bulletLengthInches = selectedAmmo.lengthInches,
                zeroRangeYards = UnitConverter.metersToYards(zeroRangeMeters),
                sightHeightInches = sightHeightInches,
                windSpeedMph = windSpeedMph,
                relativeWindAngleDeg = relativeWindAngle,
                inclinationDeg = inclinationDeg.toDouble(),
                temperatureCelsius = temperatureCelsius.toDouble(),
                stationPressureHpa = stationPressureHpa.toDouble(),
                humidityPercent = humidityPercent.toDouble(),
                twistRateInches = selectedPlatform.twistRateInches,
                isRightHandTwist = selectedPlatform.isRightHandTwist,
                latitudeDeg = if (useCoriolis && locationFix.hasRealFix) locationFix.latitude else null,
                azimuthDeg = userHeadingDeg.toDouble()
            )
        )
    }

    val displayTemp = if (tempUnit == "F") UnitConverter.celsiusToFahrenheit(temperatureCelsius.toDouble()) else temperatureCelsius.toDouble()
    val displayWindSpeed = when (windSpeedUnit) {
        "m/s" -> windSpeedMps.toDouble()
        "KPH" -> UnitConverter.metersPerSecondToKph(windSpeedMps.toDouble())
        "Knots" -> UnitConverter.metersPerSecondToKnots(windSpeedMps.toDouble())
        else -> UnitConverter.metersPerSecondToMph(windSpeedMps.toDouble())
    }
    val maxWindDisplay = when (windSpeedUnit) {
        "m/s" -> 25f
        "KPH" -> 90f
        "Knots" -> 50f
        else -> 55f
    }

    val elevAngular = if (selectedOptic.isMil) ballisticResult.totalMil else ballisticResult.totalMOA
    val windAngular = if (selectedOptic.isMil) ballisticResult.windageMil else ballisticResult.windageMOA
    val angUnit = if (selectedOptic.isMil) "MIL" else "MOA"
    val elevDir = if (elevAngular >= 0.0) "UP" else "DN"
    val windDir = if (windAngular >= 0.0) "R" else "L"
    val elevClicks = (abs(elevAngular) / selectedOptic.adjustmentValue).roundToInt()
    val windClicks = (abs(windAngular) / selectedOptic.adjustmentValue).roundToInt()

    val isCm = bulletDropUnit.equals("cm", ignoreCase = true)
    val dropLinear = if (isCm) UnitConverter.inchesToCm(ballisticResult.dropInches) else ballisticResult.dropInches
    val driftLinear = if (isCm) UnitConverter.inchesToCm(ballisticResult.impactWindageInches) else ballisticResult.impactWindageInches
    val linearUnit = if (isCm) "cm" else "in"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        Text(
                            "Ballistics HUD",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${activeLoadout.profileName} • ${zeroRangeMeters.toInt()}m Zero",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            scope.launch { scrollState.animateScrollTo(scrollState.maxValue) }
                        }
                    ) {
                        Icon(
                            Icons.Default.PinDrop,
                            contentDescription = "Jump to Target Ping Map",
                            tint = if (targetLocation != null) MaterialTheme.colorScheme.primary else LocalContentColor.current
                        )
                    }
                    IconButton(onClick = { showSavedTrajectory = !showSavedTrajectory }) {
                        Icon(
                            Icons.Default.TableChart,
                            contentDescription = "Saved Trajectory Table",
                            tint = if (showSavedTrajectory) MaterialTheme.colorScheme.primary else LocalContentColor.current
                        )
                    }
                    IconButton(onClick = { settingsViewModel.updateGuidedMode(!guidedMode) }) {
                        Icon(
                            imageVector = if (guidedMode) Icons.Default.School else Icons.Default.Speed,
                            contentDescription = if (guidedMode) "Guided Mode On" else "Pro HUD Mode",
                            tint = if (guidedMode) MaterialTheme.colorScheme.secondary else LocalContentColor.current
                        )
                    }
                    IconButton(onClick = onEditSetup) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Weapon Setup")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState, enabled = !isMapLocked)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // --- Compact Active Rifle Bar (Tap to Switch/Edit) ---
            Surface(
                onClick = onEditSetup,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${selectedPlatform.name} • ${activeLoadout.caliber}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${selectedAmmo.name} (${effectiveMvMs.roundToInt()} m/s, ${selectedAmmo.dragModel} ${selectedAmmo.ballisticCoefficient}) • ${selectedOptic.name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "EDIT",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // --- Optional Collapsible Saved Trajectory / DOPE Table ---
            AnimatedVisibility(visible = showSavedTrajectory && activeLoadout.trajectoryTable.isNotEmpty()) {
                RangeSectionCard(
                    title = "Saved DOPE Table (Meters)",
                    subtitle = "Std ICAO • 5 m/s Full Crosswind",
                    icon = Icons.Default.TableChart,
                    iconTint = MaterialTheme.colorScheme.secondary,
                    trailing = { StatusPill(angUnit, MaterialTheme.colorScheme.secondary) }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(vertical = 4.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                            CalcTableCell("RANGE", Modifier.weight(1.1f), bold = true)
                            CalcTableCell("DROP", Modifier.weight(1.1f), bold = true)
                            CalcTableCell(angUnit, Modifier.weight(1.0f), bold = true)
                            CalcTableCell("WIND", Modifier.weight(0.95f), bold = true)
                            CalcTableCell("VEL", Modifier.weight(1.15f), bold = true)
                            CalcTableCell("TOF", Modifier.weight(0.9f), bold = true)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        activeLoadout.trajectoryTable.forEachIndexed { idx, pt ->
                            val eHold = if (selectedOptic.isMil) pt.dropMil else pt.dropMOA
                            val wHold = if (selectedOptic.isMil) pt.windMil5Ms else pt.windMOA5Ms
                            val rowBg = if (idx % 2 == 1) MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.surfaceContainerLow
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(rowBg)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                CalcTableCell("${pt.rangeMeters}m", Modifier.weight(1.1f), bold = true)
                                CalcTableCell("${String.format(Locale.US, "%.0f", pt.dropCm)}cm", Modifier.weight(1.1f))
                                CalcTableCell(
                                    String.format(Locale.US, "%+.1f", eHold),
                                    Modifier.weight(1.0f),
                                    bold = true,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                CalcTableCell(String.format(Locale.US, "%.1f", abs(wHold)), Modifier.weight(0.95f))
                                CalcTableCell("${pt.velocityMs.roundToInt()}m/s", Modifier.weight(1.15f))
                                CalcTableCell(String.format(Locale.US, "%.2fs", pt.timeOfFlightSec), Modifier.weight(0.9f))
                            }
                        }
                    }
                }
            }

            // --- HERO FIRING SOLUTION HUD CARD ---
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                tonalElevation = 3.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Precision accent bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.secondary
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "FIRING SOLUTION • ${distanceMeters.roundToInt()} m",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            )
                            StatusPill(
                                text = if (targetLocation != null) "PING LOCKED" else "LIVE HUD",
                                color = if (targetLocation != null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Turret Dials Stack
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TurretDialBox(
                                    label = "ELEVATION",
                                    direction = elevDir,
                                    value = String.format(Locale.US, "%.2f", abs(elevAngular)),
                                    unit = angUnit,
                                    clicksText = "$elevClicks clicks (${selectedOptic.adjustmentValue} $angUnit)",
                                    accent = MaterialTheme.colorScheme.primary
                                )
                                TurretDialBox(
                                    label = "WINDAGE",
                                    direction = windDir,
                                    value = String.format(Locale.US, "%.2f", abs(windAngular)),
                                    unit = angUnit,
                                    clicksText = "$windClicks clicks (${selectedOptic.adjustmentValue} $angUnit)",
                                    accent = MaterialTheme.colorScheme.secondary
                                )
                            }

                            // Coated-Glass Scope Reticle
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                ReticleView(
                                    impactYMOA = ballisticResult.reticleImpactYMOA,
                                    impactXMOA = ballisticResult.reticleImpactXMOA,
                                    reticleType = selectedOptic.reticleType,
                                    modifier = Modifier.size(148.dp)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = selectedOptic.reticleType,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Plain-English Novice Action Callout (Guided Mode)
                        if (guidedMode) {
                            val elevWord = if (elevDir == "UP") "UP" else "DOWN"
                            val windWord = if (windDir == "R") "RIGHT" else "LEFT"
                            NoviceTipBox(
                                text = "Dial your top turret $elevWord $elevClicks clicks and side turret $windWord $windClicks clicks — or aim using the red X on the reticle."
                            )
                        }

                        // Linear & Dual-Unit Reference Line
                        Text(
                            text = "Drop ${String.format(Locale.US, "%.1f", dropLinear)} $linearUnit • Drift ${String.format(Locale.US, "%+.1f", driftLinear)} $linearUnit   |   MOA ${String.format(Locale.US, "%+.2f", ballisticResult.totalMOA)} / ${String.format(Locale.US, "%+.2f", ballisticResult.windageMOA)} • MIL ${String.format(Locale.US, "%+.2f", ballisticResult.totalMil)} / ${String.format(Locale.US, "%+.2f", ballisticResult.windageMil)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // 5-Tile Telemetry Strip
                        val remVelMs = UnitConverter.fpsToMetersPerSecond(ballisticResult.remainingVelocityFps)
                        val daMeters = UnitConverter.feetToMeters(ballisticResult.densityAltitudeFeet)
                        val energyJ = UnitConverter.ftLbsToJoules(ballisticResult.remainingEnergyFtLbs)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MetricTile("TOF", String.format(Locale.US, "%.2fs", ballisticResult.timeOfFlightSeconds), modifier = Modifier.weight(1f))
                            MetricTile("VEL", "${remVelMs.roundToInt()}", subtitle = "m/s", modifier = Modifier.weight(1f))
                            MetricTile("MACH", String.format(Locale.US, "%.2f", ballisticResult.machNumber), modifier = Modifier.weight(0.95f))
                            MetricTile("ENERGY", "${energyJ.roundToInt()}", subtitle = "J", modifier = Modifier.weight(1.05f))
                            MetricTile("DA", "${daMeters.roundToInt()}", subtitle = "m", modifier = Modifier.weight(0.95f))
                        }

                        val spinCm = UnitConverter.inchesToCm(ballisticResult.spinDriftInches)
                        val corCm = UnitConverter.inchesToCm(ballisticResult.coriolisHorizontalInches)
                        Text(
                            text = "Spin Drift: ${String.format(Locale.US, "%+.1f", spinCm)} cm (Sg ${String.format(Locale.US, "%.2f", ballisticResult.gyroscopicStability)}) • Coriolis: ${String.format(Locale.US, "%+.1f", corCm)} cm",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // --- CARD 1: TARGET RANGE (METERS) ---
            RangeSectionCard(
                title = "Target Range",
                subtitle = if (targetLocation != null && targetAzimuthTrueDeg != null) {
                    val az = targetAzimuthTrueDeg!!
                    "Locked to map ping @ ${az.roundToInt()}° ${UnitConverter.getCardinalDirection(az)} (True)"
                } else {
                    "Set distance in meters or ping your target on the map"
                },
                icon = Icons.Default.GpsFixed,
                iconTint = MaterialTheme.colorScheme.primary,
                trailing = {
                    FilledTonalButton(
                        onClick = {
                            scope.launch { scrollState.animateScrollTo(scrollState.maxValue) }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.PinDrop, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (targetLocation != null) "Target Map" else "Ping Map",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedIconButton(
                        onClick = { distanceMeters = (distanceMeters - 25f).coerceIn(0f, maxRangeMeters) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "-25m", modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = "${distanceMeters.roundToInt()} m",
                        style = MaterialTheme.typography.headlineMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedIconButton(
                        onClick = { distanceMeters = (distanceMeters + 25f).coerceIn(0f, maxRangeMeters) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "+25m", modifier = Modifier.size(18.dp))
                    }
                }
                Slider(
                    value = distanceMeters.coerceIn(0f, maxRangeMeters),
                    onValueChange = { distanceMeters = it },
                    valueRange = 0f..maxRangeMeters
                )
            }

            // --- CARD 2: SLOPE, INCLINE & TERRAIN ELEVATION DIFFERENCE ---
            val estimatedShooterElev = shooterTerrainElevMeters
                ?: if (locationFix.hasRealFix && locationFix.hasAltitude) locationFix.altitudeMeters
                else elevationMeters.toDouble()
            val shooterElevSource = when {
                shooterTerrainElevMeters != null -> "DEM"
                locationFix.hasRealFix && locationFix.hasAltitude -> "GPS"
                else -> "EST"
            }
            val slopeLabel = when {
                inclinationDeg > 0.5f -> "+${String.format(Locale.US, "%.1f", inclinationDeg)}° Uphill"
                inclinationDeg < -0.5f -> "${String.format(Locale.US, "%.1f", inclinationDeg)}° Downhill"
                else -> "0.0° Level"
            }
            val hasCantWarning = abs(sensorReadings.cantDegrees) > 2.5f && (isLiveHeading || isLiveIncline)

            RangeSectionCard(
                title = "Slope & Terrain Elevation",
                subtitle = "Estimates shooter & pinged target elevation, then calculates ΔElev & incline",
                icon = Icons.Default.Terrain,
                iconTint = MaterialTheme.colorScheme.tertiary,
                trailing = {
                    if (sensorReadings.hasCompass) {
                        FilterChip(
                            selected = isLiveIncline,
                            onClick = { isLiveIncline = !isLiveIncline },
                            label = { Text(if (isLiveIncline) "Live Pitch" else "Pitch Sensor", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                },
                guidedTip = "Shooting steep uphill or downhill reduces gravity's effect on drop (cosine rule). Ping a target on the map to auto-estimate both elevations and calculate the exact angle.",
                showGuidedTip = guidedMode
            ) {
                // Explicit 3-Tile Elevation Breakdown: Shooter -> Target -> Difference (ΔElev)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricTile(
                        label = "Shooter Elev",
                        value = "${estimatedShooterElev.roundToInt()} m",
                        subtitle = shooterElevSource,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Target Elev",
                        value = when {
                            isFetchingTerrain -> "..."
                            targetTerrainElevMeters != null -> "${targetTerrainElevMeters!!.roundToInt()} m"
                            else -> "--"
                        },
                        subtitle = if (targetTerrainElevMeters != null) "PING DEM" else "Ping map",
                        valueColor = if (targetTerrainElevMeters != null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "ΔElev Diff",
                        value = when {
                            isFetchingTerrain -> "..."
                            targetDeltaElevMeters != null -> String.format(Locale.US, "%+.1f m", targetDeltaElevMeters!!)
                            else -> "--"
                        },
                        subtitle = slopeLabel.substringAfter(" "),
                        valueColor = when {
                            targetDeltaElevMeters == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            targetDeltaElevMeters!! > 0.5 -> MaterialTheme.colorScheme.primary
                            targetDeltaElevMeters!! < -0.5 -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.tertiary
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Incline Angle: $slopeLabel",
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    if (hasCantWarning) {
                        StatusPill(
                            text = "CANT ${String.format(Locale.US, "%+.1f°", sensorReadings.cantDegrees)}",
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (targetDeltaElevMeters != null && targetHorizMeters != null) {
                        val computedSlope = UnitConverter.calculateInclinationDegrees(targetHorizMeters!!, targetDeltaElevMeters!!)
                        if (abs(inclinationDeg - computedSlope) > 0.4) {
                            TextButton(
                                onClick = {
                                    isLiveIncline = false
                                    inclinationDeg = computedSlope.toFloat().coerceIn(-60f, 60f)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("Reset to Ping", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                Slider(
                    value = inclinationDeg,
                    onValueChange = {
                        inclinationDeg = it
                        isLiveIncline = false
                    },
                    valueRange = -60f..60f
                )
            }

            // --- CARD 3: ENVIRONMENT, WIND & SENSORS (AUTO-SYNCED) ---
            val allAutoActive = autoSyncWeather && autoSyncElevation &&
                (!sensorReadings.hasBarometer || useBarometer) &&
                (!sensorReadings.hasCompass || isLiveHeading)
            val envSubtitle = when {
                isWeatherLoading -> "Updating live weather..."
                weatherError != null -> weatherError!!
                currentWeather != null -> "${currentWeather!!.weatherType} • ${currentWeather!!.providerName}"
                else -> "Waiting for weather sync..."
            }
            val relAngle = UnitConverter.normalizeAngle(windDirectionDeg.toDouble() - userHeadingDeg.toDouble())

            RangeSectionCard(
                title = "Atmospherics & Wind",
                subtitle = envSubtitle,
                icon = Icons.Default.Air,
                iconTint = MaterialTheme.colorScheme.secondary,
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(
                            text = if (allAutoActive) "AUTO" else "MANUAL",
                            color = if (allAutoActive) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                        )
                        IconButton(
                            onClick = { expandEnvironmentSliders = !expandEnvironmentSliders },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = if (expandEnvironmentSliders) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = "Toggle Sliders"
                            )
                        }
                    }
                },
                guidedTip = "All sliders auto-adjust from live weather, phone barometer, and compass. Drag any slider to simulate custom range conditions, or tap Auto Sync to restore live data.",
                showGuidedTip = guidedMode
            ) {
                // Live 4-tile summary strip (always visible even when collapsed!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MetricTile(
                        label = "Heading",
                        value = "${userHeadingDeg.roundToInt()}°",
                        subtitle = UnitConverter.getCardinalDirection(userHeadingDeg.toDouble()),
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Wind",
                        value = String.format(Locale.US, "%.1f", displayWindSpeed),
                        subtitle = "$windSpeedUnit ${UnitConverter.getCardinalDirection(windDirectionDeg.toDouble())}",
                        valueColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Temp / RH",
                        value = "${displayTemp.roundToInt()}°$tempUnit",
                        subtitle = "${humidityPercent.roundToInt()}% RH",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Pressure",
                        value = "${stationPressureHpa.roundToInt()}",
                        subtitle = if (useBarometer && sensorReadings.barometricPressureHpa != null) "hPa BARO" else "hPa",
                        modifier = Modifier.weight(1f)
                    )
                }

                // Sensor & Sync Quick Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = {
                            autoSyncWeather = true
                            autoSyncElevation = true
                            if (sensorReadings.hasBarometer) useBarometer = true
                            if (sensorReadings.hasCompass) isLiveHeading = true
                            scope.launch {
                                weatherManager.fetchWeather(userLocation.latitude, userLocation.longitude, force = true)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Auto Sync", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    if (sensorReadings.hasCompass) {
                        FilterChip(
                            selected = isLiveHeading,
                            onClick = { isLiveHeading = !isLiveHeading },
                            label = { Text("Compass", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = { Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        )
                    }
                    if (sensorReadings.hasBarometer) {
                        FilterChip(
                            selected = useBarometer,
                            onClick = { useBarometer = !useBarometer },
                            label = { Text("Baro", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = { Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        )
                    }
                }

                AnimatedVisibility(visible = expandEnvironmentSliders) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Heading Slider
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = "Azimuth / Heading: ${userHeadingDeg.roundToInt()}° ${UnitConverter.getCardinalDirection(userHeadingDeg.toDouble())} (T)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Dec ${String.format(Locale.US, "%+.1f°", sensorReadings.magneticDeclinationDegrees)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Slider(
                            value = userHeadingDeg,
                            onValueChange = {
                                userHeadingDeg = it
                                isLiveHeading = false
                            },
                            valueRange = 0f..360f
                        )

                        // Wind Speed & Direction Sliders
                        Text(
                            text = "Wind: ${String.format(Locale.US, "%.1f", displayWindSpeed)} $windSpeedUnit from ${windDirectionDeg.roundToInt()}° (${describeRelativeWind(relAngle)})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Speed ($windSpeedUnit)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Slider(
                                    value = displayWindSpeed.toFloat().coerceIn(0f, maxWindDisplay),
                                    onValueChange = { v ->
                                        autoSyncWeather = false
                                        windSpeedMps = when (windSpeedUnit) {
                                            "m/s" -> v
                                            "KPH" -> UnitConverter.kphToMetersPerSecond(v.toDouble()).toFloat()
                                            "Knots" -> UnitConverter.knotsToMetersPerSecond(v.toDouble()).toFloat()
                                            else -> UnitConverter.mphToMetersPerSecond(v.toDouble()).toFloat()
                                        }
                                    },
                                    valueRange = 0f..maxWindDisplay
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("From (${windDirectionDeg.roundToInt()}°T)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Slider(
                                    value = windDirectionDeg,
                                    onValueChange = {
                                        autoSyncWeather = false
                                        windDirectionDeg = it
                                    },
                                    valueRange = 0f..360f
                                )
                            }
                        }

                        // Shooter Elevation Slider
                        Text(
                            text = "Shooter Elevation: ${elevationMeters.roundToInt()} m${if (autoSyncElevation) " (Auto)" else ""}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Slider(
                            value = elevationMeters,
                            onValueChange = { newElev ->
                                autoSyncElevation = false
                                elevationMeters = newElev
                                if (!useBarometer) {
                                    autoSyncWeather = false
                                    stationPressureHpa = UnitConverter.standardPressureHpaAtElevationMeters(newElev.toDouble()).toFloat()
                                }
                            },
                            valueRange = -100f..4500f
                        )

                        // Temp & Station Pressure Sliders
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Temp: ${displayTemp.roundToInt()}°$tempUnit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Slider(
                                    value = displayTemp.toFloat().coerceIn(if (tempUnit == "F") -20f else -30f, if (tempUnit == "F") 130f else 55f),
                                    onValueChange = { v ->
                                        autoSyncWeather = false
                                        temperatureCelsius = if (tempUnit == "F") {
                                            UnitConverter.fahrenheitToCelsius(v.toDouble()).toFloat()
                                        } else {
                                            v
                                        }
                                    },
                                    valueRange = if (tempUnit == "F") -20f..130f else -30f..55f
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Pressure: ${stationPressureHpa.roundToInt()} hPa", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Slider(
                                    value = stationPressureHpa,
                                    onValueChange = {
                                        stationPressureHpa = it
                                        useBarometer = false
                                        autoSyncWeather = false
                                    },
                                    valueRange = 600f..1100f
                                )
                            }
                        }

                        // Humidity & Coriolis
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Humidity: ${humidityPercent.roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Coriolis Effect", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.width(6.dp))
                                Switch(checked = useCoriolis, onCheckedChange = { useCoriolis = it })
                            }
                        }
                        Slider(
                            value = humidityPercent,
                            onValueChange = {
                                autoSyncWeather = false
                                humidityPercent = it
                            },
                            valueRange = 0f..100f
                        )
                    }
                }
            }

            // --- CARD 4: TARGET PING & AZIMUTH MAP (BOTTOM) ---
            RangeSectionCard(
                title = "Target Ping & Azimuth Map",
                subtitle = if (isMeasureMode) "Tap or long-press anywhere to ping target" else "Long-press anywhere to ping target",
                icon = Icons.Default.PinDrop,
                iconTint = MaterialTheme.colorScheme.primary,
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        var layersExpanded by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { layersExpanded = true }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Layers, contentDescription = "Map Layers", modifier = Modifier.size(20.dp))
                            }
                            DropdownMenu(
                                expanded = layersExpanded,
                                onDismissRequest = { layersExpanded = false }
                            ) {
                                val sources = listOf(
                                    "Standard" to TileSourceFactory.MAPNIK,
                                    "Topo" to TileSourceFactory.OpenTopo,
                                    "USGS Topo" to TileSourceFactory.USGS_TOPO,
                                    "USGS Sat" to TileSourceFactory.USGS_SAT
                                )
                                sources.forEach { (name, source) ->
                                    DropdownMenuItem(
                                        text = { Text(name) },
                                        onClick = {
                                            currentTileSource = source
                                            layersExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { mapCenterRequestCount++ }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.MyLocation, contentDescription = "Center on Me", modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { isDeadSpaceEnabled = !isDeadSpaceEnabled }, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = Icons.Default.VisibilityOff,
                                contentDescription = "Toggle Dead Space",
                                tint = if (isDeadSpaceEnabled) MaterialTheme.colorScheme.error else LocalContentColor.current,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                },
                guidedTip = "Tap your target on the map to drop a red ping. RangeBuddy draws the azimuth line, measures slant distance (m), fetches both elevations, and updates your firing solution automatically.",
                showGuidedTip = guidedMode && targetLocation == null
            ) {
                // Target Ping Telemetry Panel (Location, Distance, Elevation, ΔElev, Azimuth)
                if (targetLocation != null) {
                    val target = targetLocation!!
                    val azTrue = targetAzimuthTrueDeg ?: UnitConverter.calculateBearingDegrees(
                        userLocation.latitude, userLocation.longitude,
                        target.latitude, target.longitude
                    )
                    val azMag = UnitConverter.normalizeAngle(azTrue - sensorReadings.magneticDeclinationDegrees.toDouble())
                    val cardinal = UnitConverter.getCardinalDirection(azTrue)
                    val slantM = (targetSlantMeters ?: targetHorizMeters ?: distanceMeters.toDouble()).roundToInt()
                    val horizM = (targetHorizMeters ?: distanceMeters.toDouble()).roundToInt()

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill("TARGET PING LOCKED", MaterialTheme.colorScheme.tertiary)
                                TextButton(
                                    onClick = {
                                        targetLocation = null
                                        if (sensorReadings.hasCompass) isLiveHeading = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Clear Ping", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MetricTile(
                                    label = "Distance",
                                    value = "$slantM m",
                                    subtitle = "Horiz $horizM m",
                                    valueColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1.05f)
                                )
                                MetricTile(
                                    label = "Azimuth (T)",
                                    value = "${azTrue.roundToInt()}° $cardinal",
                                    subtitle = "Mag ${azMag.roundToInt()}°",
                                    valueColor = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1.1f)
                                )
                                MetricTile(
                                    label = "Slope",
                                    value = String.format(Locale.US, "%+.1f°", inclinationDeg),
                                    subtitle = targetDeltaElevMeters?.let { String.format(Locale.US, "Δ%+.1fm", it) } ?: "--",
                                    modifier = Modifier.weight(0.95f)
                                )
                            }

                            val elevText = when {
                                isFetchingTerrain -> "Estimating shooter & target elevation from DEM..."
                                shooterTerrainElevMeters != null && targetTerrainElevMeters != null && targetDeltaElevMeters != null -> {
                                    "Elevation: You ${shooterTerrainElevMeters!!.roundToInt()} m → Target ${targetTerrainElevMeters!!.roundToInt()} m (Δ${String.format(Locale.US, "%+.1f", targetDeltaElevMeters!!)} m)"
                                }
                                else -> "Horiz Distance: $horizM m (terrain elevation unavailable)"
                            }
                            Text(
                                text = elevText,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "MGRS ${UnitConverter.latLonToMgrs(target.latitude, target.longitude)} • ${String.format(Locale.US, "%.5f, %.5f", target.latitude, target.longitude)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }

                // Map Controls Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Lock Scroll", style = MaterialTheme.typography.labelMedium)
                        Spacer(modifier = Modifier.width(6.dp))
                        Switch(checked = isMapLocked, onCheckedChange = { isMapLocked = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Tap to Ping", style = MaterialTheme.typography.labelMedium)
                        Spacer(modifier = Modifier.width(6.dp))
                        Switch(checked = isMeasureMode, onCheckedChange = { isMeasureMode = it })
                    }
                }

                // Embedded Interactive MapView
                var hasAutoCentered by remember { mutableStateOf(false) }
                var lastHandledCenterRequest by remember { mutableIntStateOf(0) }
                val currentMeasureMode by rememberUpdatedState(isMeasureMode)

                Surface(
                    modifier = Modifier
                        .height(360.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                    ) {
                        val lifecycleOwner = LocalLifecycleOwner.current
                        val mapView = remember {
                            MapView(context).apply {
                                setTileSource(TileSourceFactory.MAPNIK)
                                setMultiTouchControls(true)
                                isTilesScaledToDpi = true
                                clipToOutline = true
                                setOnTouchListener { v, _ ->
                                    v.parent.requestDisallowInterceptTouchEvent(true)
                                    false
                                }
                                controller.setZoom(16.0)
                                controller.setCenter(userLocation)
                                onResume()
                            }
                        }

                        val userMarker = remember(mapView) {
                            Marker(mapView).apply {
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                title = "Shooter Position"
                            }
                        }
                        val targetMarker = remember(mapView) {
                            Marker(mapView).apply {
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                title = "Target Ping"
                                icon = ContextCompat.getDrawable(context, org.osmdroid.library.R.drawable.marker_default_focused_base)
                            }
                        }
                        val rangeLine = remember {
                            Polyline().apply {
                                outlinePaint.color = android.graphics.Color.RED
                                outlinePaint.strokeWidth = 6f
                            }
                        }
                        val headingRayLine = remember {
                            Polyline().apply {
                                outlinePaint.color = android.graphics.Color.argb(180, 56, 189, 248)
                                outlinePaint.strokeWidth = 4.5f
                            }
                        }
                        val tapOverlay = remember {
                            MapEventsOverlay(object : MapEventsReceiver {
                                override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                                    if (currentMeasureMode) {
                                        targetLocation = p
                                        return true
                                    }
                                    return false
                                }

                                override fun longPressHelper(p: GeoPoint): Boolean {
                                    targetLocation = p
                                    return true
                                }
                            })
                        }

                        DisposableEffect(lifecycleOwner) {
                            val observer = LifecycleEventObserver { _, event ->
                                when (event) {
                                    Lifecycle.Event.ON_RESUME -> mapView.onResume()
                                    Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                                    Lifecycle.Event.ON_DESTROY -> mapView.onDetach()
                                    else -> {}
                                }
                            }
                            lifecycleOwner.lifecycle.addObserver(observer)
                            onDispose {
                                lifecycleOwner.lifecycle.removeObserver(observer)
                                mapView.onDetach()
                            }
                        }

                        AndroidView(
                            factory = { mapView },
                            modifier = Modifier.fillMaxSize(),
                            update = { view ->
                                if (view.tileProvider.tileSource != currentTileSource) {
                                    view.setTileSource(currentTileSource)
                                }

                                if (mapCenterRequestCount != lastHandledCenterRequest) {
                                    lastHandledCenterRequest = mapCenterRequestCount
                                    view.controller.animateTo(userLocation)
                                }

                                if (!hasAutoCentered && locationFix.hasRealFix) {
                                    view.controller.setCenter(userLocation)
                                    hasAutoCentered = true
                                }

                                userMarker.position = userLocation
                                userMarker.snippet = "Elev: ${elevationMeters.roundToInt()} m"

                                val desiredOverlays = buildList {
                                    add(tapOverlay)
                                    if (isDeadSpaceEnabled && deadSpaceOverlay != null) {
                                        add(deadSpaceOverlay!!)
                                    }

                                    val target = targetLocation
                                    if (target != null) {
                                        val az = targetAzimuthTrueDeg ?: userHeadingDeg.toDouble()
                                        val elevPart = targetDeltaElevMeters?.let {
                                            " • Δ${String.format(Locale.US, "%+.0f", it)}m"
                                        } ?: ""
                                        targetMarker.position = target
                                        targetMarker.title = "Target: ${distanceMeters.roundToInt()} m"
                                        targetMarker.snippet = "Az ${az.roundToInt()}° ${UnitConverter.getCardinalDirection(az)}$elevPart"
                                        rangeLine.setPoints(listOf(userLocation, target))
                                        add(rangeLine)
                                        add(userMarker)
                                        add(targetMarker)
                                    } else {
                                        val rayEnd = DeadSpaceCalculator.destinationPoint(
                                            userLocation.latitude,
                                            userLocation.longitude,
                                            500.0,
                                            userHeadingDeg.toDouble()
                                        )
                                        headingRayLine.setPoints(
                                            listOf(userLocation, GeoPoint(rayEnd.first, rayEnd.second))
                                        )
                                        add(headingRayLine)
                                        add(userMarker)
                                    }
                                }

                                if (view.overlays != desiredOverlays) {
                                    view.overlays.clear()
                                    view.overlays.addAll(desiredOverlays)
                                }
                                view.invalidate()
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun TurretDialBox(
    label: String,
    direction: String,
    value: String,
    unit: String,
    clicksText: String,
    accent: Color
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                letterSpacing = 0.8.sp,
                fontSize = 10.sp
            )
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "$direction $value",
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    color = accent
                )
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent.copy(alpha = 0.85f),
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
            Text(
                text = clicksText,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CalcTableCell(
    text: String,
    modifier: Modifier,
    bold: Boolean = false,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        fontFamily = FontFamily.Monospace,
        color = color
    )
}

private fun describeRelativeWind(relAngleDeg: Double): String {
    val a = UnitConverter.normalizeAngle(relAngleDeg)
    return when {
        a < 22.5 || a >= 337.5 -> "Headwind"
        a < 67.5 -> "Half-value Right"
        a < 112.5 -> "Full crosswind Right (3 o'clock)"
        a < 157.5 -> "Quartering Tailwind Right"
        a < 202.5 -> "Tailwind"
        a < 247.5 -> "Quartering Tailwind Left"
        a < 292.5 -> "Full crosswind Left (9 o'clock)"
        else -> "Half-value Left"
    }
}
