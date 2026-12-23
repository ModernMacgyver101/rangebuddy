package com.hardcode.rangebuddy.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hardcode.rangebuddy.ui.components.RangeSectionCard
import com.hardcode.rangebuddy.ui.components.SegmentedOptionRow
import com.hardcode.rangebuddy.ui.components.StatusPill
import com.hardcode.rangebuddy.viewmodels.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel
) {
    val temperatureUnit by viewModel.temperatureUnit.collectAsState()
    val windSpeedUnit by viewModel.windSpeedUnit.collectAsState()
    val bulletDropUnit by viewModel.bulletDropUnit.collectAsState()
    val guidedMode by viewModel.guidedMode.collectAsState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        Text("Settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Shooter experience mode & ballistic units",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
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
            // --- Shooter Experience Mode ---
            RangeSectionCard(
                title = "Shooter Experience Mode",
                subtitle = "Tailors interface tips for beginners or compact speed for pros",
                icon = Icons.Default.School,
                iconTint = MaterialTheme.colorScheme.secondary,
                trailing = {
                    StatusPill(
                        text = if (guidedMode) "GUIDED" else "PRO HUD",
                        color = if (guidedMode) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    )
                }
            ) {
                SegmentedOptionRow(
                    options = listOf(
                        true to "Guided (Novice Tips)",
                        false to "Pro (Compact HUD)"
                    ),
                    selected = guidedMode,
                    onSelected = { viewModel.updateGuidedMode(it) }
                )
                Text(
                    text = if (guidedMode) {
                        "Shows plain-English turret dialing instructions, range workflow steps, and quick ballistic tips."
                    } else {
                        "Hides helper tips for a dense, high-speed professional ballistic instrument layout."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // --- Metric Distance Standard ---
            RangeSectionCard(
                title = "Distance & Elevation Standard",
                subtitle = "Unified metric precision across all tools",
                icon = Icons.Default.Straighten,
                iconTint = MaterialTheme.colorScheme.tertiary,
                trailing = { StatusPill("METERS (m)", MaterialTheme.colorScheme.tertiary) }
            ) {
                Text(
                    text = "Target range, DOPE tables, shooter/target elevation, ΔElev, GPS routing, and dead-space viewsheds are standardized to Meters (m).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // --- Atmospheric & Drop Units ---
            RangeSectionCard(
                title = "Atmospheric & Linear Units",
                subtitle = "Tap any unit to switch immediately",
                icon = Icons.Default.Tune,
                iconTint = MaterialTheme.colorScheme.primary
            ) {
                Text("Temperature", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                SegmentedOptionRow(
                    options = listOf("C" to "Celsius (°C)", "F" to "Fahrenheit (°F)"),
                    selected = temperatureUnit,
                    onSelected = { viewModel.updateTemperatureUnit(it) }
                )

                Spacer(Modifier.height(4.dp))
                Text("Wind Speed", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                SegmentedOptionRow(
                    options = listOf("m/s" to "m/s", "KPH" to "KPH", "MPH" to "MPH", "Knots" to "Knots"),
                    selected = windSpeedUnit,
                    onSelected = { viewModel.updateWindSpeedUnit(it) }
                )

                Spacer(Modifier.height(4.dp))
                Text("Linear Drop & Wind Drift", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                SegmentedOptionRow(
                    options = listOf("cm" to "Centimeters (cm)", "inches" to "Inches (in)"),
                    selected = bulletDropUnit,
                    onSelected = { viewModel.updateBulletDropUnit(it) }
                )
            }
        }
    }
}
