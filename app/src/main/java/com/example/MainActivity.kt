package com.example

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.OmniSaveViewModel
import com.example.ui.PinboardScreen
import com.example.ui.components.LocalPickerLockSuppressor
import com.example.ui.components.OmniSaveLogoMark
import com.example.ui.components.SettingsScreen
import com.example.ui.components.VaultLockScreen
import com.example.ui.theme.OmniSaveTheme

private const val ROUTE_PINBOARD = "pinboard"
private const val ROUTE_SETTINGS = "settings"

class MainActivity : ComponentActivity() {

    private val incomingIntentState = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            incomingIntentState.value = intent
        }

        setContent {
            val viewModel: OmniSaveViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val navController = rememberNavController()
            val lifecycleOwner = LocalLifecycleOwner.current
            val pendingIntent by incomingIntentState

            val enforceSecureScreen = state.preferences.appLockEnabled &&
                state.preferences.appLockScreenCaptureBlocked

            LaunchedEffect(enforceSecureScreen) {
                if (enforceSecureScreen) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            LaunchedEffect(pendingIntent) {
                val targetIntent = pendingIntent ?: return@LaunchedEffect
                viewModel.handleIncomingIntent(targetIntent)
                incomingIntentState.value = null
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> {
                            if (!isChangingConfigurations) {
                                viewModel.onAppBackgrounded()
                            }
                        }
                        Lifecycle.Event.ON_START -> viewModel.onAppResumed()
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            CompositionLocalProvider(
                LocalPickerLockSuppressor provides { viewModel.suppressNextBackgroundLock() }
            ) {
                OmniSaveTheme(preferences = state.preferences) {
                    if (!state.preferencesLoaded) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                OmniSaveLogoMark(size = 68.dp)
                            }
                        }
                    } else if (state.isVaultLocked) {
                        VaultLockScreen(
                            authType = state.preferences.appLockAuthType,
                            pinLength = state.preferences.appLockPinLength,
                            lockoutRemainingSeconds = state.lockoutRemainingSeconds,
                            cooldownEnabled = state.preferences.appLockCooldownEnabled,
                            onUnlockAttempt = { pin, onResult ->
                                viewModel.unlockVault(pin, onResult)
                            }
                        )
                    } else {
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
                                    entryCount = state.entries.count { !it.isTrashed },
                                    folderCount = state.folders.size,
                                    lockoutRemainingSeconds = state.lockoutRemainingSeconds,
                                    isExportingZip = state.isExportingZip,
                                    isImportingNotes = state.isImportingNotes,
                                    cloudAuthUser = state.cloudAuthUser,
                                    statusMessage = state.statusMessage,
                                    onClearStatusMessage = { viewModel.clearStatusMessage() },
                                    onPostStatusMessage = { viewModel.postStatusMessage(it) },
                                    onBack = { navController.popBackStack() },
                                    onSelectThemeMode = { viewModel.setThemeMode(it) },
                                    onToggleDarkMode = { viewModel.setDarkMode(it) },
                                    onSelectAccentPalette = { viewModel.setAccentPalette(it) },
                                    onSetPureBlackOled = { viewModel.setPureBlackOled(it) },
                                    onSetPreferNativeApps = { viewModel.setPreferNativeApps(it) },
                                    onImportWallpaper = { viewModel.importWallpaper(it) },
                                    onClearWallpaper = { viewModel.clearWallpaper() },
                                    onSetAutoOcr = { viewModel.setAutoOcrEnabled(it) },
                                    onSaveAppLockCredential = { secret, authType ->
                                        viewModel.setAppLockCredential(secret, authType)
                                    },
                                    onSetAppLockOnLaunch = { viewModel.setAppLockOnLaunch(it) },
                                    onSetAppLockImmediate = { viewModel.setAppLockImmediate(it) },
                                    onSetAppLockScreenCaptureBlocked = { viewModel.setAppLockScreenCaptureBlocked(it) },
                                    onSetAppLockCooldownEnabled = { viewModel.setAppLockCooldownEnabled(it) },
                                    onRemoveAppLock = { pin, onResult -> viewModel.removeAppLock(pin, onResult) },
                                    onLockVaultNow = {
                                        viewModel.lockVaultNow()
                                        navController.popBackStack(ROUTE_PINBOARD, inclusive = false)
                                    },
                                    onImportNotesUris = { uris -> viewModel.importNotesFromUris(uris) },
                                    onExportZipToUri = { viewModel.exportBackupZip(it) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingIntentState.value = intent
    }
}
