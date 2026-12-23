package com.hardcode.rangebuddy.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hardcode.rangebuddy.logic.UnitConverter
import com.hardcode.rangebuddy.models.DataRepository
import com.hardcode.rangebuddy.ui.components.MetricTile
import com.hardcode.rangebuddy.ui.components.RangeSectionCard
import com.hardcode.rangebuddy.ui.components.StatusPill
import com.hardcode.rangebuddy.ui.components.StepBadge
import com.hardcode.rangebuddy.viewmodels.LoadoutViewModel
import com.hardcode.rangebuddy.viewmodels.SettingsViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    loadoutViewModel: LoadoutViewModel,
    settingsViewModel: SettingsViewModel,
    onNavigateToWeaponSetup: () -> Unit,
    onNavigateToMOACalculator: () -> Unit,
    onNavigateToGPS: () -> Unit,
    onNavigateToWeather: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val isSetupCompleted by loadoutViewModel.isSetupCompleted.collectAsState()
    val activeLoadout by loadoutViewModel.activeLoadout.collectAsState()
    val guidedMode by settingsViewModel.guidedMode.collectAsState()

    val selectedPlatform = remember(activeLoadout.platformName) { DataRepository.findPlatform(activeLoadout.platformName) }
    val selectedAmmo = remember(activeLoadout.caliber, activeLoadout.ammoName) {
        DataRepository.findAmmo(activeLoadout.caliber, activeLoadout.ammoName)
    }
    val selectedOptic = remember(activeLoadout.opticName) { DataRepository.findOptic(activeLoadout.opticName) }
    val mvMs = remember(selectedAmmo, selectedPlatform) {
        UnitConverter.fpsToMetersPerSecond(DataRepository.effectiveMuzzleVelocityFps(selectedAmmo, selectedPlatform)).roundToInt()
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
                        Text(
                            text = "RANGE BUDDY",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.4.sp
                        )
                        Text(
                            text = "BALLISTIC & TERRAIN INSTRUMENT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 1.0.sp,
                            fontSize = 10.sp
                        )
                    }
                },
                actions = {
                    FilterChip(
                        selected = guidedMode,
                        onClick = { settingsViewModel.updateGuidedMode(!guidedMode) },
                        label = {
                            Text(
                                text = if (guidedMode) "Guided" else "Pro HUD",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (guidedMode) Icons.Default.School else Icons.Default.Speed,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings"
                        )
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
            // --- Hero Active Rifle / Setup Card ---
            val needsSetup = isSetupCompleted == false
            Surface(
                onClick = onNavigateToWeaponSetup,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (needsSetup) 1.5.dp else 1.dp,
                    color = if (needsSetup) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                tonalElevation = 2.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Subtle precision top accent strip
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                text = if (needsSetup) "SETUP REQUIRED" else "ACTIVE LOADOUT",
                                color = if (needsSetup) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Build,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (needsSetup) "Start Setup" else "Switch / Edit",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (needsSetup) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Configure Your Rifle & Optic",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Pick your weapon platform (M4, AR-15, AK-47, M7, bolt-action & more), caliber, bullet load, and scope to save your trajectory table.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = activeLoadout.profileName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${selectedPlatform.name} • ${selectedOptic.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MetricTile(
                                    label = "Caliber",
                                    value = activeLoadout.caliber.substringBefore(" "),
                                    modifier = Modifier.weight(1.2f)
                                )
                                MetricTile(
                                    label = "Zero",
                                    value = "${activeLoadout.zeroRangeMeters.toInt()} m",
                                    valueColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(0.9f)
                                )
                                MetricTile(
                                    label = "Velocity",
                                    value = "$mvMs m/s",
                                    modifier = Modifier.weight(1.1f)
                                )
                                MetricTile(
                                    label = "Turret",
                                    value = if (selectedOptic.isMil) "MIL" else "MOA",
                                    valueColor = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(0.8f)
                                )
                            }
                        }
                    }
                }
            }

            // --- Primary Hero Launch Card: Ballistic Calculator ---
            Surface(
                onClick = {
                    if (needsSetup) onNavigateToWeaponSetup() else onNavigateToMOACalculator()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Ballistic Calculator",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = if (needsSetup) {
                                "Complete quick rifle setup first to unlock live holds"
                            } else {
                                "Live holds, auto weather & sensors, target ping & azimuth map"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            // --- Two-Column Field Instruments Row ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FieldModuleCard(
                    title = "Tactical GPS",
                    subtitle = "MGRS grid, DEM viewshed & dead space",
                    badge = "TERRAIN",
                    icon = Icons.Default.MyLocation,
                    accent = MaterialTheme.colorScheme.tertiary,
                    onClick = onNavigateToGPS,
                    modifier = Modifier.weight(1f)
                )
                FieldModuleCard(
                    title = "Atmospherics",
                    subtitle = "Station pressure, barometer & wind",
                    badge = "WEATHER",
                    icon = Icons.Default.Cloud,
                    accent = MaterialTheme.colorScheme.secondary,
                    onClick = onNavigateToWeather,
                    modifier = Modifier.weight(1f)
                )
            }

            // --- Novice Quick-Start Workflow (Shown in Guided Mode, hidden in Pro HUD) ---
            if (guidedMode) {
                RangeSectionCard(
                    title = "Quick Range Workflow",
                    subtitle = "New to long-range shooting? Follow 3 simple steps",
                    icon = Icons.Default.Explore,
                    iconTint = MaterialTheme.colorScheme.secondary
                ) {
                    WorkflowStepRow("01", "Select Rifle & Optic", "Tap Active Loadout above to pick your platform, bullet, and scope.")
                    WorkflowStepRow("02", "Ping Target on Map", "Open Calculator → tap the map to range your target, ΔElev, and azimuth.")
                    WorkflowStepRow("03", "Dial or Hold Reticle", "Turn your scope turrets by the shown clicks or hold the red X on your reticle.")
                }
            }
        }
    }
}

@Composable
private fun FieldModuleCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(156.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    fontSize = 10.sp
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun WorkflowStepRow(number: String, title: String, detail: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        StepBadge(stepNumber = number)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
