package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.OmniSaveViewModel
import com.example.ui.PinboardScreen
import com.example.ui.components.SettingsScreen
import com.example.ui.theme.OmniSaveTheme

private const val ROUTE_PINBOARD = "pinboard"
private const val ROUTE_SETTINGS = "settings"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: OmniSaveViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val navController = rememberNavController()

            OmniSaveTheme(preferences = state.preferences) {
                NavHost(
                    navController = navController,
                    startDestination = ROUTE_PINBOARD
                ) {
                    composable(ROUTE_PINBOARD) {
                        PinboardScreen(
                            state = state,
                            viewModel = viewModel,
                            onOpenSettings = { navController.navigate(ROUTE_SETTINGS) }
                        )
                    }
                    composable(ROUTE_SETTINGS) {
                        SettingsScreen(
                            preferences = state.preferences,
                            entryCount = state.entries.size,
                            folderCount = state.folders.size,
                            isExportingZip = state.isExportingZip,
                            statusMessage = state.statusMessage,
                            onClearStatusMessage = { viewModel.clearStatusMessage() },
                            onBack = { navController.popBackStack() },
                            onSelectThemeMode = { viewModel.setThemeMode(it) },
                            onSelectAccentPalette = { viewModel.setAccentPalette(it) },
                            onSetPureBlackOled = { viewModel.setPureBlackOled(it) },
                            onSetPreferNativeApps = { viewModel.setPreferNativeApps(it) },
                            onImportWallpaper = { viewModel.importWallpaper(it) },
                            onClearWallpaper = { viewModel.clearWallpaper() },
                            onSetAutoOcr = { viewModel.setAutoOcrEnabled(it) },
                            onSetAutoCategorize = { viewModel.setAutoCategorizeEnabled(it) },
                            onExportZipToUri = { viewModel.exportBackupZip(it) }
                        )
                    }
                }
            }
        }
    }
}
