package com.hardcode.rangebuddy.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hardcode.rangebuddy.logic.*
import com.hardcode.rangebuddy.models.ElevationPoint
import com.hardcode.rangebuddy.models.VisibilityState
import com.hardcode.rangebuddy.ui.components.SegmentedOptionRow
import com.hardcode.rangebuddy.ui.components.StatusPill
import kotlinx.coroutines.launch
import org.osmdroid.bonuspack.routing.Road
import org.osmdroid.bonuspack.routing.RoadManager
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.FolderOverlay
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GPSScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Initialize osmdroid synchronously before any MapView is created so tile User-Agent is always valid
    remember(context) {
        Configuration.getInstance().load(context, context.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
        Configuration.getInstance().userAgentValue = context.packageName
        true
    }

    // Map & Navigation State (All distances in METERS)
    var destination by remember { mutableStateOf<GeoPoint?>(null) }
    var routingMode by remember { mutableStateOf("Driving") }
    var isHikingEnabled by remember { mutableStateOf(false) }
    var isDeadSpaceEnabled by remember { mutableStateOf(false) }
    var showDeadSpaceConfig by remember { mutableStateOf(false) }
    var scanRadiusMeters by remember { mutableDoubleStateOf(1000.0) }
    var shooterHeightMeters by remember { mutableDoubleStateOf(DeadSpaceCalculator.DEFAULT_SHOOTER_HEIGHT_M) }
    var scanProgressText by remember { mutableStateOf<String?>(null) }

    var currentRouteOverlay by remember { mutableStateOf<Polyline?>(null) }
    var currentRouteDistanceMeters by remember { mutableStateOf<Int?>(null) }
    var destDeltaElevMeters by remember { mutableStateOf<Double?>(null) }
    var destSlopeDeg by remember { mutableStateOf<Double?>(null) }

    val deadSpaceManager = remember { DeadSpaceManager.getInstance() }
    val deadSpaceOverlay by deadSpaceManager.deadSpaceOverlay.collectAsState()

    var isRouting by remember { mutableStateOf(false) }
    var isScanning by remember { mutableStateOf(false) }

    var gridSearchText by remember { mutableStateOf("") }
    var gridMarker by remember { mutableStateOf<GeoPoint?>(null) }
    var showGridSearch by remember { mutableStateOf(false) }
    var mapAnimateTrigger by remember { mutableStateOf<GeoPoint?>(null) }
    var centerRequestCount by remember { mutableIntStateOf(0) }

    val locationManager = remember { LocationManager.getInstance(context) }
    val locationFix by locationManager.locationFix.collectAsState()
    val userLocation = remember(locationFix) { locationFix.toGeoPoint() }
    val routingManager = remember { RoutingManager(context) }
    val elevationProvider = remember { ElevationProvider() }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        hasLocationPermission = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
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

    // Estimate shooter -> pinned destination elevation difference & slope via Terrarium DEM
    LaunchedEffect(destination) {
        val dest = destination
        if (dest == null) {
            destDeltaElevMeters = null
            destSlopeDeg = null
            return@LaunchedEffect
        }
        val elevs = elevationProvider.fetchElevations(
            listOf(userLocation.latitude to userLocation.longitude, dest.latitude to dest.longitude)
        )
        if (elevs != null && elevs.size == 2) {
            val delta = elevs[1] - elevs[0]
            val horiz = userLocation.distanceToAsDouble(dest)
            destDeltaElevMeters = delta
            destSlopeDeg = UnitConverter.calculateInclinationDegrees(horiz, delta)
        } else {
            destDeltaElevMeters = null
            destSlopeDeg = null
        }
    }

    fun runDeadSpaceScan(origin: GeoPoint) {
        if (isScanning) return
        scope.launch {
            isScanning = true
            isDeadSpaceEnabled = true
            scanProgressText = "Sampling terrain..."

            val numRays = 72 // Every 5 degrees for high-resolution continuous terrain viewshed
            val pointsPerRay = 24
            val ringDistances = DeadSpaceCalculator.buildRingDistancesMeters(scanRadiusMeters, pointsPerRay)
            val sweepCoords = DeadSpaceCalculator.getSweepPoints(origin, ringDistances, numRays)

            val allCoords = ArrayList<Pair<Double, Double>>(sweepCoords.size + 1)
            allCoords.add(origin.latitude to origin.longitude)
            allCoords.addAll(sweepCoords)

            val elevations = elevationProvider.fetchElevations(allCoords) { done, total ->
                scanProgressText = "Loading DEM tile $done/$total..."
            }

            if (elevations != null && elevations.size == allCoords.size) {
                val shooterPoint = ElevationPoint(origin.latitude, origin.longitude, elevations[0])
                val folder = FolderOverlay()
                val stepAngle = 360.0 / numRays
                val halfStep = stepAngle / 2.0

                // Build filled contiguous sector polygons (merging radial runs of identical visibility state)
                for (i in 0 until numRays) {
                    val bearing = i * stepAngle
                    val bStart = bearing - halfStep
                    val bEnd = bearing + halfStep

                    val rayPoints = ArrayList<ElevationPoint>(pointsPerRay)
                    for (j in 0 until pointsPerRay) {
                        val idx = 1 + i * pointsPerRay + j
                        val coord = sweepCoords[idx - 1]
                        rayPoints.add(ElevationPoint(coord.first, coord.second, elevations[idx]))
                    }

                    val cellResults = DeadSpaceCalculator.analyzeRay(
                        shooterPos = shooterPoint,
                        rayPoints = rayPoints,
                        shooterHeightMeters = shooterHeightMeters,
                        targetHeightMeters = DeadSpaceCalculator.DEFAULT_TARGET_HEIGHT_M
                    )

                    var j = 0
                    while (j < pointsPerRay) {
                        val state = cellResults[j].state
                        if (state == VisibilityState.VISIBLE) {
                            j++
                            continue
                        }
                        val runStart = j
                        while (j + 1 < pointsPerRay && cellResults[j + 1].state == state) {
                            j++
                        }
                        val runEnd = j

                        val innerR = if (runStart == 0) 10.0 else (ringDistances[runStart - 1] + ringDistances[runStart]) / 2.0
                        val outerR = if (runEnd == pointsPerRay - 1) scanRadiusMeters else (ringDistances[runEnd] + ringDistances[runEnd + 1]) / 2.0

                        val sector = Polygon().apply {
                            points = DeadSpaceCalculator.buildSectorPolygonPoints(origin, innerR, outerR, bStart, bEnd)
                            fillPaint.color = when (state) {
                                VisibilityState.DEAD_SPACE -> Color.argb(125, 220, 20, 20)       // Red = full dead space
                                VisibilityState.PARTIAL_DEFILADE -> Color.argb(95, 245, 166, 35) // Amber = partial cover (<1.7m)
                                VisibilityState.VISIBLE -> Color.TRANSPARENT
                            }
                            outlinePaint.color = Color.TRANSPARENT
                            outlinePaint.strokeWidth = 0f
                        }
                        folder.add(sector)
                        j++
                    }
                }

                // Draw crisp outer boundary ring at scanRadiusMeters
                val boundary = Polyline().apply {
                    setPoints(DeadSpaceCalculator.buildCirclePoints(origin, scanRadiusMeters))
                    outlinePaint.color = Color.argb(180, 30, 136, 229)
                    outlinePaint.strokeWidth = 3f
                }
                folder.add(boundary)

                deadSpaceManager.updateOverlay(folder)
                snackbarHostState.showSnackbar("Dead space scan complete (${scanRadiusMeters.toInt()} m radius)")
            } else {
                snackbarHostState.showSnackbar("Terrain elevation fetch failed — check network connection")
            }

            scanProgressText = null
            isScanning = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        Text("Tactical GPS & Dead Space", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Long-press map to pin target • DEM viewshed",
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
                    IconButton(onClick = { isHikingEnabled = !isHikingEnabled }) {
                        Icon(
                            imageVector = if (isHikingEnabled) Icons.Default.Terrain else Icons.Default.Map,
                            contentDescription = "Toggle Hiking Trails",
                            tint = if (isHikingEnabled) MaterialTheme.colorScheme.primary else LocalContentColor.current
                        )
                    }
                    IconButton(onClick = { isDeadSpaceEnabled = !isDeadSpaceEnabled }) {
                        Icon(
                            imageVector = Icons.Default.VisibilityOff,
                            contentDescription = "Toggle Dead Space",
                            tint = if (isDeadSpaceEnabled) MaterialTheme.colorScheme.error else LocalContentColor.current
                        )
                    }
                    IconButton(onClick = { showGridSearch = !showGridSearch }) {
                        Icon(Icons.Default.Search, "Search MGRS Grid")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            val lifecycleOwner = LocalLifecycleOwner.current
            val mapView = remember {
                MapView(context).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    isTilesScaledToDpi = true
                    controller.setZoom(15.0)
                    controller.setCenter(userLocation)
                    onResume()
                }
            }

            val hikingOverlay = remember {
                val provider = MapTileProviderBasic(context)
                provider.tileSource = XYTileSource(
                    "WaymarkedTrailsHiking",
                    0, 18, 256, ".png",
                    arrayOf("https://tile.waymarkedtrails.org/hiking/")
                )
                TilesOverlay(provider, context).apply {
                    loadingBackgroundColor = Color.TRANSPARENT
                }
            }

            val userMarker = remember(mapView) {
                Marker(mapView).apply {
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    title = "My Position"
                }
            }

            val destMarker = remember(mapView) {
                Marker(mapView).apply {
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    title = "Target / Destination"
                    icon = ContextCompat.getDrawable(context, org.osmdroid.library.R.drawable.marker_default_focused_base)
                }
            }

            val gridPinMarker = remember(mapView) {
                Marker(mapView).apply {
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    icon = ContextCompat.getDrawable(context, org.osmdroid.library.R.drawable.marker_default_focused_base)
                }
            }

            val mapEventsOverlay = remember {
                MapEventsOverlay(object : MapEventsReceiver {
                    override fun singleTapConfirmedHelper(p: GeoPoint): Boolean = false
                    override fun longPressHelper(p: GeoPoint): Boolean {
                        destination = p
                        currentRouteOverlay = null
                        currentRouteDistanceMeters = null
                        return true
                    }
                })
            }

            var hasAutoCentered by remember { mutableStateOf(false) }
            var lastHandledCenterRequest by remember { mutableIntStateOf(0) }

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
                    if (!hasAutoCentered && locationFix.hasRealFix) {
                        view.controller.setCenter(userLocation)
                        hasAutoCentered = true
                    }

                    if (centerRequestCount != lastHandledCenterRequest) {
                        lastHandledCenterRequest = centerRequestCount
                        view.controller.animateTo(userLocation)
                    }

                    mapAnimateTrigger?.let { target ->
                        view.controller.animateTo(target)
                        mapAnimateTrigger = null
                    }

                    userMarker.position = userLocation
                    val desiredOverlays = buildList {
                        add(mapEventsOverlay)
                        if (isHikingEnabled) add(hikingOverlay)
                        if (isDeadSpaceEnabled && deadSpaceOverlay != null) add(deadSpaceOverlay!!)
                        currentRouteOverlay?.let { add(it) }
                        add(userMarker)
                        destination?.let { dest ->
                            destMarker.position = dest
                            add(destMarker)
                        }
                        gridMarker?.let { gm ->
                            gridPinMarker.position = gm
                            gridPinMarker.title = "Grid: $gridSearchText"
                            add(gridPinMarker)
                        }
                    }

                    if (view.overlays != desiredOverlays) {
                        view.overlays.clear()
                        view.overlays.addAll(desiredOverlays)
                    }
                    view.invalidate()
                }
            )

            // Top HUD Card (MGRS, Elevation in Meters, Target Range, Azimuth & ΔElev)
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(14.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "MGRS ${UnitConverter.latLonToMgrs(userLocation.latitude, userLocation.longitude)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        val altText = when {
                            locationFix.hasAltitude -> "Elev ${locationFix.altitudeMeters.roundToInt()} m • ±${locationFix.accuracyMeters.roundToInt()} m GPS"
                            locationFix.hasRealFix -> "GPS Lock • ±${locationFix.accuracyMeters.roundToInt()} m"
                            else -> "Acquiring GPS... (Long-press map for target)"
                        }
                        Text(
                            text = altText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        destination?.let { dest ->
                            val distMeters = userLocation.distanceToAsDouble(dest).roundToInt()
                            val bearing = UnitConverter.calculateBearingDegrees(
                                userLocation.latitude, userLocation.longitude,
                                dest.latitude, dest.longitude
                            )
                            val deltaPart = if (destDeltaElevMeters != null && destSlopeDeg != null) {
                                " • Δ${String.format(Locale.US, "%+.1f", destDeltaElevMeters!!)}m (${String.format(Locale.US, "%+.1f°", destSlopeDeg!!)})"
                            } else ""
                            Text(
                                text = "Pin: $distMeters m @ ${bearing.roundToInt()}° ${UnitConverter.getCardinalDirection(bearing)}$deltaPart",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        scanProgressText?.let { progress ->
                            StatusPill(text = progress.uppercase(), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                // Dead Space Legend when active
                if (isDeadSpaceEnabled && deadSpaceOverlay != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LegendDot(androidx.compose.ui.graphics.Color(0xCCDC1414), "Dead Space")
                            LegendDot(androidx.compose.ui.graphics.Color(0xBBF5A623), "Partial (<1.7m)")
                        }
                    }
                }

                if (showGridSearch) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = gridSearchText,
                                onValueChange = { gridSearchText = it.uppercase() },
                                placeholder = { Text("MGRS Grid (e.g. 4QFJ00001234)") },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                trailingIcon = {
                                    IconButton(onClick = {
                                        val point = UnitConverter.mgrsToLatLon(gridSearchText)
                                        if (point != null) {
                                            val gp = GeoPoint(point.first, point.second)
                                            gridMarker = gp
                                            mapAnimateTrigger = gp
                                            showGridSearch = false
                                        } else {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Invalid MGRS grid coordinate")
                                            }
                                        }
                                    }) {
                                        Icon(Icons.Default.Check, "Go")
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Dead Space Scan Configuration Panel (Bottom Start)
            if (showDeadSpaceConfig) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(14.dp)
                        .width(260.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Dead Space Scan", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            StatusPill("DEM 72-RAY", MaterialTheme.colorScheme.error)
                        }
                        Text("Radius (meters)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SegmentedOptionRow(
                            options = listOf(500.0 to "500m", 1000.0 to "1000m", 2000.0 to "2000m"),
                            selected = scanRadiusMeters,
                            onSelected = { scanRadiusMeters = it }
                        )
                        Text("Shooter Eye Height", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SegmentedOptionRow(
                            options = listOf(0.5 to "Prone 0.5m", 1.7 to "Stand 1.7m"),
                            selected = if (shooterHeightMeters < 1.0) 0.5 else 1.7,
                            onSelected = { shooterHeightMeters = it }
                        )
                        Button(
                            onClick = {
                                showDeadSpaceConfig = false
                                runDeadSpaceScan(userLocation)
                            },
                            enabled = !isScanning,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Scan From My Pos", fontWeight = FontWeight.Bold)
                        }
                        if (destination != null) {
                            OutlinedButton(
                                onClick = {
                                    showDeadSpaceConfig = false
                                    runDeadSpaceScan(destination!!)
                                },
                                enabled = !isScanning,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Scan From Pin")
                            }
                        }
                    }
                }
            }

            // Bottom Right Action Controls
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.End
            ) {
                FloatingActionButton(
                    onClick = { centerRequestCount++ },
                    modifier = Modifier.size(56.dp),
                    shape = CircleShape
                ) {
                    Icon(Icons.Default.MyLocation, "Center")
                }

                FloatingActionButton(
                    onClick = { showDeadSpaceConfig = !showDeadSpaceConfig },
                    modifier = Modifier.size(56.dp),
                    shape = CircleShape,
                    containerColor = if (isScanning) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.errorContainer
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    } else {
                        Icon(Icons.Default.Radar, "Dead Space Scan Options")
                    }
                }

                // Routing Card when a destination is long-pressed (Distances strictly in meters)
                if (destination != null) {
                    Card(
                        modifier = Modifier.width(210.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                IconButton(onClick = { routingMode = "Driving" }) {
                                    Icon(
                                        Icons.Default.DirectionsCar,
                                        "Drive",
                                        tint = if (routingMode == "Driving") MaterialTheme.colorScheme.primary else LocalContentColor.current
                                    )
                                }
                                IconButton(onClick = { routingMode = "Walking" }) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.DirectionsWalk,
                                        "Walk",
                                        tint = if (routingMode == "Walking") MaterialTheme.colorScheme.primary else LocalContentColor.current
                                    )
                                }
                            }
                            currentRouteDistanceMeters?.let { meters ->
                                Text(
                                    text = "Route: $meters m",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        isRouting = true
                                        val waypoints = arrayListOf(userLocation, destination!!)
                                        val road = routingManager.getRoute(waypoints, routingMode)
                                        if (road != null && road.mStatus == Road.STATUS_OK) {
                                            currentRouteOverlay = RoadManager.buildRoadOverlay(road)
                                            currentRouteDistanceMeters = (road.mLength * 1000.0).roundToInt()
                                        } else {
                                            snackbarHostState.showSnackbar("Unable to calculate route")
                                        }
                                        isRouting = false
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isRouting
                            ) {
                                if (isRouting) CircularProgressIndicator(modifier = Modifier.size(20.dp))
                                else Text("Route ($routingMode)")
                            }
                            TextButton(
                                onClick = {
                                    destination = null
                                    currentRouteOverlay = null
                                    currentRouteDistanceMeters = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Clear")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape)
        )
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}
