package com.hardcode.rangebuddy.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.hardcode.rangebuddy.logic.BallisticsEngine
import com.hardcode.rangebuddy.logic.LocationManager
import com.hardcode.rangebuddy.logic.PhoneSensorManager
import com.hardcode.rangebuddy.logic.UnitConverter
import com.hardcode.rangebuddy.logic.WeatherManager
import com.hardcode.rangebuddy.models.DailyForecast
import com.hardcode.rangebuddy.ui.components.MetricTile
import com.hardcode.rangebuddy.ui.components.RangeSectionCard
import com.hardcode.rangebuddy.ui.components.StatusPill
import com.hardcode.rangebuddy.viewmodels.SettingsViewModel
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(
    onBack: () -> Unit,
    settingsViewModel: SettingsViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val weatherManager = remember { WeatherManager.getInstance() }
    val currentWeather by weatherManager.currentWeather.collectAsState()
    val isLoading by weatherManager.isLoading.collectAsState()
    val errorMessage by weatherManager.errorMessage.collectAsState()

    val locationManager = remember { LocationManager.getInstance(context) }
    val locationFix by locationManager.locationFix.collectAsState()

    val phoneSensorManager = remember { PhoneSensorManager.getInstance(context) }
    val sensorReadings by phoneSensorManager.readings.collectAsState()

    val tempUnit by settingsViewModel.temperatureUnit.collectAsState()
    val windUnit by settingsViewModel.windSpeedUnit.collectAsState()
    val guidedMode by settingsViewModel.guidedMode.collectAsState()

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

    val latGridKey = (locationFix.latitude * 100.0).roundToInt()
    val lonGridKey = (locationFix.longitude * 100.0).roundToInt()
    LaunchedEffect(locationFix.hasRealFix, latGridKey, lonGridKey) {
        if (locationFix.hasRealFix) {
            weatherManager.fetchWeather(locationFix.latitude, locationFix.longitude, force = false)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        Text("Atmospherics & Weather", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Station pressure, barometer & density altitude",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            scope.launch {
                                weatherManager.fetchWeather(locationFix.latitude, locationFix.longitude, force = true)
                            }
                        },
                        enabled = !isLoading
                    ) {
                        Icon(Icons.Default.Refresh, "Refresh")
                    }
                }
            )
        }
    ) { innerPadding ->
        when {
            currentWeather == null && isLoading -> {
                Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator()
                        Text("Syncing atmospheric conditions...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            currentWeather == null && !hasLocationPermission -> {
                Box(Modifier.fillMaxSize().padding(innerPadding).padding(24.dp), contentAlignment = Alignment.Center) {
                    RangeSectionCard(
                        title = "Location Permission Needed",
                        subtitle = "Required to pull local weather and elevation for your firing position",
                        icon = Icons.Default.Cloud
                    ) {
                        Button(
                            onClick = {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Grant Location Permission")
                        }
                    }
                }
            }
            currentWeather == null -> {
                Box(Modifier.fillMaxSize().padding(innerPadding).padding(24.dp), contentAlignment = Alignment.Center) {
                    RangeSectionCard(
                        title = "Weather Sync",
                        subtitle = errorMessage ?: "Waiting for GPS lock...",
                        icon = Icons.Default.Cloud
                    ) {
                        Button(
                            onClick = {
                                scope.launch {
                                    weatherManager.fetchWeather(locationFix.latitude, locationFix.longitude, force = true)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Fetch Weather Now")
                        }
                    }
                }
            }
            else -> {
                val weather = currentWeather!!
                val activePressureHpa = sensorReadings.barometricPressureHpa?.toDouble() ?: weather.pressure
                val densityAltFeet = BallisticsEngine.calculateDensityAltitudeFeet(
                    temperatureCelsius = weather.temperature,
                    stationPressureHpa = activePressureHpa,
                    humidityPercent = weather.humidity
                )
                val densityAltMeters = UnitConverter.feetToMeters(densityAltFeet).roundToInt()

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (errorMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = errorMessage!!,
                                modifier = Modifier.padding(12.dp),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    // --- Hero Atmospheric Card ---
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        tonalElevation = 2.dp
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.secondary,
                                                MaterialTheme.colorScheme.primary
                                            )
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = weather.locationName,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    StatusPill(weather.providerName.uppercase(), MaterialTheme.colorScheme.secondary)
                                }

                                val dispTemp = if (tempUnit == "F") UnitConverter.celsiusToFahrenheit(weather.temperature) else weather.temperature
                                val dispMax = if (tempUnit == "F") UnitConverter.celsiusToFahrenheit(weather.tempMaxToday) else weather.tempMaxToday
                                val dispMin = if (tempUnit == "F") UnitConverter.celsiusToFahrenheit(weather.tempMinToday) else weather.tempMinToday

                                Text(
                                    text = "${dispTemp.roundToInt()}°$tempUnit",
                                    style = MaterialTheme.typography.displaySmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = weather.weatherType,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "H: ${dispMax.roundToInt()}°  •  L: ${dispMin.roundToInt()}°" +
                                        (weather.elevationMeters?.let { "  •  Elev: ${it.roundToInt()} m" } ?: ""),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // --- Ballistic Atmospherics Card ---
                    val dispWindSpeed = when (windUnit) {
                        "m/s" -> weather.windSpeed
                        "KPH" -> UnitConverter.metersPerSecondToKph(weather.windSpeed)
                        "Knots" -> UnitConverter.metersPerSecondToKnots(weather.windSpeed)
                        else -> UnitConverter.metersPerSecondToMph(weather.windSpeed)
                    }

                    RangeSectionCard(
                        title = "Ballistic Atmospherics",
                        subtitle = "Auto-fed into your Ballistic Calculator sliders",
                        icon = Icons.Default.Air,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        trailing = { StatusPill("DA $densityAltMeters m", MaterialTheme.colorScheme.primary) },
                        guidedTip = "Higher Density Altitude (hotter, higher elevation, lower pressure) means thinner air — bullets experience less drag and drop slightly less at long range.",
                        showGuidedTip = guidedMode
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricTile(
                                label = "Station Pres",
                                value = "${weather.pressure.roundToInt()} hPa",
                                valueColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "Sea-Level Pres",
                                value = "${weather.seaLevelPressure.roundToInt()} hPa",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricTile(
                                label = "Humidity",
                                value = "${weather.humidity.roundToInt()}%",
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "Wind Speed",
                                value = "${String.format(Locale.US, "%.1f", dispWindSpeed)} $windUnit",
                                valueColor = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricTile(
                                label = "Wind From",
                                value = "${weather.windDirection.roundToInt()}° ${UnitConverter.getCardinalDirection(weather.windDirection)}",
                                subtitle = "True North",
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "Sun",
                                value = "${weather.sunrise} / ${weather.sunset}",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // --- Live Phone Barometer Highlight ---
                    if (sensorReadings.hasBarometer && sensorReadings.barometricPressureHpa != null) {
                        RangeSectionCard(
                            title = "Hardware Barometer",
                            subtitle = "Live local station pressure from your device sensor",
                            icon = Icons.Default.Speed,
                            iconTint = MaterialTheme.colorScheme.tertiary,
                            trailing = { StatusPill("LIVE SENSOR", MaterialTheme.colorScheme.tertiary) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Measured Station Pressure", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${String.format(Locale.US, "%.1f", sensorReadings.barometricPressureHpa)} hPa",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                    }

                    // --- 7-Day Forecast ---
                    if (weather.dailyForecasts.isNotEmpty()) {
                        RangeSectionCard(
                            title = "7-Day Range Forecast",
                            subtitle = "Plan upcoming range days",
                            icon = Icons.Default.CalendarMonth,
                            iconTint = MaterialTheme.colorScheme.primary
                        ) {
                            weather.dailyForecasts.forEachIndexed { idx, day ->
                                ForecastRow(day, tempUnit)
                                if (idx < weather.dailyForecasts.lastIndex) {
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
fun ForecastRow(day: DailyForecast, tempUnit: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(day.date, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            Text(day.weatherType, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        val dispMax = if (tempUnit == "F") UnitConverter.celsiusToFahrenheit(day.tempMax) else day.tempMax
        val dispMin = if (tempUnit == "F") UnitConverter.celsiusToFahrenheit(day.tempMin) else day.tempMin

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "${dispMax.roundToInt()}° / ${dispMin.roundToInt()}°",
                style = MaterialTheme.typography.titleSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            if (day.sunrise != "--") {
                Text(
                    text = "☼ ${day.sunrise} • ☾ ${day.sunset}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
