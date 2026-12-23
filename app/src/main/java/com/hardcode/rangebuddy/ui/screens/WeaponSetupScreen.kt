package com.hardcode.rangebuddy.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hardcode.rangebuddy.logic.BallisticsEngine
import com.hardcode.rangebuddy.logic.UnitConverter
import com.hardcode.rangebuddy.models.DataRepository
import com.hardcode.rangebuddy.models.TrajectoryPoint
import com.hardcode.rangebuddy.ui.components.DropdownSelector
import com.hardcode.rangebuddy.ui.components.MetricTile
import com.hardcode.rangebuddy.ui.components.RangeSectionCard
import com.hardcode.rangebuddy.ui.components.StatusPill
import com.hardcode.rangebuddy.ui.components.StepBadge
import com.hardcode.rangebuddy.viewmodels.LoadoutViewModel
import com.hardcode.rangebuddy.viewmodels.SettingsViewModel
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeaponSetupScreen(
    onBack: () -> Unit,
    onContinueToCalculator: () -> Unit,
    loadoutViewModel: LoadoutViewModel,
    settingsViewModel: SettingsViewModel
) {
    val activeLoadout by loadoutViewModel.activeLoadout.collectAsState()
    val savedProfiles by loadoutViewModel.savedProfiles.collectAsState()
    val guidedMode by settingsViewModel.guidedMode.collectAsState()

    var selectedCategory by remember { mutableStateOf("All") }
    var showAllCalibers by remember { mutableStateOf(false) }

    var selectedPlatform by remember(activeLoadout.id, activeLoadout.platformName) {
        mutableStateOf(DataRepository.findPlatform(activeLoadout.platformName))
    }
    var selectedCaliber by remember(activeLoadout.id, activeLoadout.caliber) {
        mutableStateOf(activeLoadout.caliber)
    }
    var selectedAmmo by remember(activeLoadout.id, activeLoadout.ammoName) {
        mutableStateOf(DataRepository.findAmmo(activeLoadout.caliber, activeLoadout.ammoName))
    }
    var selectedOptic by remember(activeLoadout.id, activeLoadout.opticName) {
        mutableStateOf(DataRepository.findOptic(activeLoadout.opticName))
    }
    var zeroRangeMeters by remember(activeLoadout.id, activeLoadout.zeroRangeMeters) {
        mutableFloatStateOf(activeLoadout.zeroRangeMeters.toFloat())
    }
    var sightHeightMm by remember(activeLoadout.id, activeLoadout.sightHeightMm) {
        mutableFloatStateOf(activeLoadout.sightHeightMm.toFloat())
    }
    var profileName by remember(activeLoadout.id, activeLoadout.profileName) {
        mutableStateOf(activeLoadout.profileName)
    }
    var editingProfileId by remember(activeLoadout.id) {
        mutableStateOf<String?>(if (activeLoadout.id == "default") null else activeLoadout.id)
    }

    val filteredPlatforms = remember(selectedCategory) {
        if (selectedCategory == "All") DataRepository.platforms
        else DataRepository.platforms.filter { it.category == selectedCategory }
    }

    val availableCalibers = remember(selectedPlatform, showAllCalibers) {
        if (showAllCalibers || selectedPlatform.compatibleCalibers.isEmpty()) {
            DataRepository.ammunitionMap.keys.toList()
        } else {
            selectedPlatform.compatibleCalibers.filter { DataRepository.ammunitionMap.containsKey(it) }
                .ifEmpty { DataRepository.ammunitionMap.keys.toList() }
        }
    }

    val availableAmmo = remember(selectedCaliber) {
        DataRepository.ammunitionMap[selectedCaliber] ?: DataRepository.ammunitionMap.values.first()
    }

    val effectiveMvFps = remember(selectedAmmo, selectedPlatform) {
        DataRepository.effectiveMuzzleVelocityFps(selectedAmmo, selectedPlatform)
    }
    val effectiveMvMs = remember(effectiveMvFps) {
        UnitConverter.fpsToMetersPerSecond(effectiveMvFps)
    }

    val previewTrajectory: List<TrajectoryPoint> = remember(
        selectedPlatform, selectedAmmo, zeroRangeMeters, sightHeightMm
    ) {
        BallisticsEngine.generateTrajectoryTable(
            platform = selectedPlatform,
            ammo = selectedAmmo,
            zeroRangeMeters = zeroRangeMeters.toDouble(),
            sightHeightMm = sightHeightMm.toDouble()
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }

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
                        Text("Weapon & Optic Setup", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Build your rifle profile & saved DOPE card",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // --- Saved Profiles Carousel ---
            if (savedProfiles.isNotEmpty()) {
                RangeSectionCard(
                    title = "Saved Rifle Profiles",
                    subtitle = "Tap a saved loadout to switch immediately",
                    icon = Icons.Default.Bookmark,
                    iconTint = MaterialTheme.colorScheme.tertiary
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        savedProfiles.forEach { profile ->
                            val isActive = profile.id == activeLoadout.id
                            Surface(
                                onClick = { loadoutViewModel.selectProfile(profile) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    width = if (isActive) 1.5.dp else 1.dp,
                                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (isActive) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = profile.profileName,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${profile.caliber.substringBefore(" ")} • ${profile.zeroRangeMeters.toInt()}m zero",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { loadoutViewModel.deleteProfile(profile.id) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Delete profile",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // --- Step 01: Weapon Platform ---
            RangeSectionCard(
                title = "Weapon Platform",
                subtitle = "Barrel length & twist rate adjust velocity and spin drift",
                icon = Icons.Default.Build,
                trailing = { StepBadge("01") },
                guidedTip = "Barrel length directly affects bullet speed. Choosing your exact rifle adjusts muzzle velocity and rifling twist automatically.",
                showGuidedTip = guidedMode
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (listOf("All") + DataRepository.platformCategories).forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                DropdownSelector(
                    label = "Select Platform",
                    options = filteredPlatforms.map { it.name },
                    selectedOption = selectedPlatform.name,
                    onOptionSelected = { name ->
                        val platform = DataRepository.findPlatform(name)
                        selectedPlatform = platform
                        sightHeightMm = UnitConverter.inchesToMm(platform.defaultSightHeightInches).toFloat()
                        zeroRangeMeters = platform.defaultZeroMeters.toFloat()
                        if (platform.compatibleCalibers.isNotEmpty() && selectedCaliber !in platform.compatibleCalibers) {
                            val nextCal = platform.compatibleCalibers.first()
                            if (DataRepository.ammunitionMap.containsKey(nextCal)) {
                                selectedCaliber = nextCal
                                selectedAmmo = DataRepository.ammunitionMap[nextCal]!!.first()
                            }
                        }
                        profileName = "${platform.name.substringBefore(" (")} • ${selectedAmmo.name.substringBefore(" ")}"
                    }
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        label = "Barrel",
                        value = "${selectedPlatform.barrelLengthInches}\"",
                        subtitle = "${(selectedPlatform.barrelLengthInches * 25.4).roundToInt()} mm",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Twist",
                        value = selectedPlatform.twistRate,
                        subtitle = if (selectedPlatform.isRightHandTwist) "Right-Hand" else "Left-Hand",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Class",
                        value = selectedPlatform.category.substringBefore(" /"),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // --- Step 02 & 03: Caliber & Ammunition ---
            RangeSectionCard(
                title = "Caliber & Ammunition",
                subtitle = "Ballistic coefficient & velocity model for your load",
                icon = Icons.Default.GpsFixed,
                iconTint = MaterialTheme.colorScheme.secondary,
                trailing = { StepBadge("02") },
                guidedTip = "Higher Ballistic Coefficient (BC) bullets resist air drag and wind better at long range. G7 is tuned for boat-tail match bullets.",
                showGuidedTip = guidedMode
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showAllCalibers) "Showing all calibers" else "Compatible calibers for platform",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilterChip(
                        selected = showAllCalibers,
                        onClick = { showAllCalibers = !showAllCalibers },
                        label = { Text("Show All", style = MaterialTheme.typography.labelSmall) }
                    )
                }

                DropdownSelector(
                    label = "Caliber",
                    options = availableCalibers,
                    selectedOption = selectedCaliber,
                    onOptionSelected = { cal ->
                        selectedCaliber = cal
                        selectedAmmo = DataRepository.ammunitionMap[cal]!!.first()
                        profileName = "${selectedPlatform.name.substringBefore(" (")} • ${selectedAmmo.name.substringBefore(" ")}"
                    }
                )

                DropdownSelector(
                    label = "Bullet / Load Type",
                    options = availableAmmo.map { it.name },
                    selectedOption = selectedAmmo.name,
                    onOptionSelected = { name ->
                        selectedAmmo = availableAmmo.first { it.name == name }
                        profileName = "${selectedPlatform.name.substringBefore(" (")} • ${selectedAmmo.name.substringBefore(" ")}"
                    }
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        label = "Weight",
                        value = "${selectedAmmo.weightGrains.toInt()} gr",
                        modifier = Modifier.weight(0.9f)
                    )
                    MetricTile(
                        label = "Muzzle Vel",
                        value = "${effectiveMvMs.roundToInt()} m/s",
                        subtitle = "${effectiveMvFps.roundToInt()} fps",
                        valueColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1.2f)
                    )
                    MetricTile(
                        label = "${selectedAmmo.dragModel} BC",
                        value = String.format(Locale.US, "%.3f", selectedAmmo.ballisticCoefficient),
                        modifier = Modifier.weight(1.0f)
                    )
                    MetricTile(
                        label = "Max DOPE",
                        value = "${selectedAmmo.maxRangeMeters}m",
                        modifier = Modifier.weight(0.9f)
                    )
                }

                if (selectedAmmo.notes.isNotBlank()) {
                    Text(
                        text = selectedAmmo.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // --- Step 03: Optic / Scope ---
            RangeSectionCard(
                title = "Optic / Scope",
                subtitle = "Sets reticle visualization and turret click increments",
                icon = Icons.Default.CenterFocusStrong,
                iconTint = MaterialTheme.colorScheme.primary,
                trailing = { StepBadge("03") },
                guidedTip = "Choose whether your scope adjusts in MOA (typical hunting/AR optics) or MIL/MRAD (tactical/precision scopes). Click counts will match your turrets.",
                showGuidedTip = guidedMode
            ) {
                DropdownSelector(
                    label = "Optic Model",
                    options = DataRepository.optics.map { it.name },
                    selectedOption = selectedOptic.name,
                    onOptionSelected = { name ->
                        selectedOptic = DataRepository.findOptic(name)
                    }
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        label = "Reticle",
                        value = selectedOptic.reticleType,
                        modifier = Modifier.weight(1.2f)
                    )
                    MetricTile(
                        label = "Click Value",
                        value = "${selectedOptic.adjustmentValue} ${if (selectedOptic.isMil) "MIL" else "MOA"}",
                        valueColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1.2f)
                    )
                }
            }

            // --- Step 04: Zeroing & Profile Name ---
            RangeSectionCard(
                title = "Zero Range & Sight Height",
                subtitle = "Distance where point-of-aim equals point-of-impact",
                icon = Icons.Default.Tune,
                iconTint = MaterialTheme.colorScheme.tertiary,
                trailing = { StepBadge("04") },
                guidedTip = "100 m is the gold standard for scoped rifles. Sight Height is the distance from the center of your barrel to the center of your scope (~66 mm on an AR-15/M4, ~45 mm on bolt rifles).",
                showGuidedTip = guidedMode
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(25f, 50f, 100f, 200f, 300f).forEach { z ->
                        FilterChip(
                            selected = abs(zeroRangeMeters - z) < 1f,
                            onClick = { zeroRangeMeters = z },
                            label = {
                                Text(
                                    "${z.toInt()} m",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Sight Height Over Bore", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${sightHeightMm.roundToInt()} mm (${String.format(Locale.US, "%.2f", UnitConverter.mmToInches(sightHeightMm.toDouble()))}\")",
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = sightHeightMm,
                    onValueChange = { sightHeightMm = it },
                    valueRange = 20f..100f
                )

                OutlinedTextField(
                    value = profileName,
                    onValueChange = { profileName = it },
                    label = { Text("Profile Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // --- Save Actions ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        loadoutViewModel.saveAndActivate(
                            profileName = profileName,
                            platformName = selectedPlatform.name,
                            caliber = selectedCaliber,
                            ammoName = selectedAmmo.name,
                            opticName = selectedOptic.name,
                            zeroRangeMeters = zeroRangeMeters.toDouble(),
                            sightHeightMm = sightHeightMm.toDouble(),
                            existingId = editingProfileId,
                            onSaved = onContinueToCalculator
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier.weight(1.4f)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save & Open Calculator", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        loadoutViewModel.saveAndActivate(
                            profileName = profileName,
                            platformName = selectedPlatform.name,
                            caliber = selectedCaliber,
                            ammoName = selectedAmmo.name,
                            opticName = selectedOptic.name,
                            zeroRangeMeters = zeroRangeMeters.toDouble(),
                            sightHeightMm = sightHeightMm.toDouble(),
                            existingId = null
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 14.dp)
                ) {
                    Text("Save New", fontWeight = FontWeight.SemiBold)
                }
            }

            // --- Saved Trajectory / DOPE Card (Meters) ---
            val angUnit = if (selectedOptic.isMil) "MIL" else "MOA"
            RangeSectionCard(
                title = "Saved DOPE Trajectory Table",
                subtitle = "Standard ICAO • 5 m/s Full Crosswind • Meters",
                icon = Icons.Default.TableChart,
                iconTint = MaterialTheme.colorScheme.secondary,
                trailing = { StatusPill(angUnit, MaterialTheme.colorScheme.secondary) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        DopeHeaderCell("Range", Modifier.weight(1.1f))
                        DopeHeaderCell("Drop", Modifier.weight(1.1f))
                        DopeHeaderCell(angUnit, Modifier.weight(1.0f))
                        DopeHeaderCell("Wind", Modifier.weight(0.95f))
                        DopeHeaderCell("Vel", Modifier.weight(1.15f))
                        DopeHeaderCell("TOF", Modifier.weight(0.9f))
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    previewTrajectory.forEachIndexed { idx, pt ->
                        val elevHold = if (selectedOptic.isMil) pt.dropMil else pt.dropMOA
                        val windHold = if (selectedOptic.isMil) pt.windMil5Ms else pt.windMOA5Ms
                        val rowBg = if (idx % 2 == 1) MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surfaceContainerLow
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(rowBg)
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            DopeValueCell("${pt.rangeMeters}m", Modifier.weight(1.1f), bold = true)
                            DopeValueCell("${String.format(Locale.US, "%.0f", pt.dropCm)}cm", Modifier.weight(1.1f))
                            DopeValueCell(
                                String.format(Locale.US, "%+.1f", elevHold),
                                Modifier.weight(1.0f),
                                bold = true,
                                highlight = true
                            )
                            DopeValueCell(String.format(Locale.US, "%.1f", abs(windHold)), Modifier.weight(0.95f))
                            DopeValueCell("${pt.velocityMs.roundToInt()}m/s", Modifier.weight(1.15f))
                            DopeValueCell(String.format(Locale.US, "%.2fs", pt.timeOfFlightSec), Modifier.weight(0.9f))
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DopeHeaderCell(text: String, modifier: Modifier) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun DopeValueCell(
    text: String,
    modifier: Modifier,
    bold: Boolean = false,
    highlight: Boolean = false
) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        fontFamily = FontFamily.Monospace,
        color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    )
}
