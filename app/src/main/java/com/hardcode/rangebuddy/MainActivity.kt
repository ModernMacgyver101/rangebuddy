package com.hardcode.rangebuddy

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.hardcode.rangebuddy.logic.LoadoutManager
import com.hardcode.rangebuddy.logic.SettingsManager
import com.hardcode.rangebuddy.ui.screens.GPSScreen
import com.hardcode.rangebuddy.ui.screens.MOACalculatorScreen
import com.hardcode.rangebuddy.ui.screens.MainScreen
import com.hardcode.rangebuddy.ui.screens.SettingsScreen
import com.hardcode.rangebuddy.ui.screens.WeaponSetupScreen
import com.hardcode.rangebuddy.ui.screens.WeatherScreen
import com.hardcode.rangebuddy.ui.theme.RangebuddyTheme
import com.hardcode.rangebuddy.viewmodels.LoadoutViewModel
import com.hardcode.rangebuddy.viewmodels.SettingsViewModel
import com.hardcode.rangebuddy.viewmodels.ViewModelFactory

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RangebuddyTheme {
                val settingsManager = remember { SettingsManager.getInstance(applicationContext) }
                val loadoutManager = remember { LoadoutManager.getInstance(applicationContext) }
                val factory = remember { ViewModelFactory(settingsManager, loadoutManager) }

                val settingsViewModel: SettingsViewModel = viewModel(factory = factory)
                val loadoutViewModel: LoadoutViewModel = viewModel(factory = factory)

                val navController = rememberNavController()
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = Screen.Main
                    ) {
                        composable<Screen.Main> {
                            MainScreen(
                                loadoutViewModel = loadoutViewModel,
                                settingsViewModel = settingsViewModel,
                                onNavigateToWeaponSetup = {
                                    navController.navigate(Screen.WeaponSetup)
                                },
                                onNavigateToMOACalculator = {
                                    navController.navigate(Screen.MOACalculator)
                                },
                                onNavigateToGPS = {
                                    navController.navigate(Screen.GPS)
                                },
                                onNavigateToWeather = {
                                    navController.navigate(Screen.Weather)
                                },
                                onNavigateToSettings = {
                                    navController.navigate(Screen.Settings)
                                }
                            )
                        }
                        composable<Screen.WeaponSetup> {
                            WeaponSetupScreen(
                                onBack = {
                                    navController.popBackStack()
                                },
                                onContinueToCalculator = {
                                    navController.navigate(Screen.MOACalculator) {
                                        popUpTo(Screen.WeaponSetup) { inclusive = true }
                                    }
                                },
                                loadoutViewModel = loadoutViewModel,
                                settingsViewModel = settingsViewModel
                            )
                        }
                        composable<Screen.MOACalculator> {
                            MOACalculatorScreen(
                                onBack = {
                                    navController.popBackStack()
                                },
                                onEditSetup = {
                                    navController.navigate(Screen.WeaponSetup)
                                },
                                settingsViewModel = settingsViewModel,
                                loadoutViewModel = loadoutViewModel
                            )
                        }
                        composable<Screen.GPS> {
                            GPSScreen(
                                onBack = {
                                    navController.popBackStack()
                                }
                            )
                        }
                        composable<Screen.Weather> {
                            WeatherScreen(
                                onBack = {
                                    navController.popBackStack()
                                },
                                settingsViewModel = settingsViewModel
                            )
                        }
                        composable<Screen.Settings> {
                            SettingsScreen(
                                onBack = {
                                    navController.popBackStack()
                                },
                                viewModel = settingsViewModel
                            )
                        }
                    }
                }
            }
        }
    }
}
