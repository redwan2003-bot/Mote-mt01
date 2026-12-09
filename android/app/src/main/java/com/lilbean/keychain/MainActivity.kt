package com.lilbean.keychain

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lilbean.keychain.ble.LilBeanCoordinator
import com.lilbean.keychain.ui.SimulatedDebugBanner
import com.lilbean.keychain.ui.screens.DeviceSettingsScreen
import com.lilbean.keychain.ui.screens.FirmwareUpdateScreen
import com.lilbean.keychain.ui.screens.HomeScreen
import com.lilbean.keychain.ui.screens.LaunchRevealOverlay
import com.lilbean.keychain.ui.screens.PairingScreen
import com.lilbean.keychain.ui.theme.LilBeanColors
import com.lilbean.keychain.ui.theme.LilBeanTheme

enum class AppScreen {
    HOME,
    PAIRING,
    SETTINGS,
    FIRMWARE_UPDATE,
}

class MainActivity : ComponentActivity() {

    private val coordinator: LilBeanCoordinator
        get() = (application as LilBeanApp).coordinator

    override fun onCreate(savedInstanceState: Bundle?) {
        try {
            installSplashScreen()
        } catch (_: Throwable) {
            setTheme(R.style.Theme_LilBean)
        }
        super.onCreate(savedInstanceState)
        try {
            coordinator.ensureSessionActiveIfPaired()
        } catch (_: Throwable) {
        }

        setContent {
            LilBeanTheme {
                val uiState by coordinator.uiState.collectAsStateWithLifecycle()
                var currentScreen by rememberSaveable { mutableStateOf(AppScreen.HOME) }
                var revealPending by rememberSaveable { mutableStateOf(true) }
                val snackbarHostState = remember { SnackbarHostState() }
                BackHandler(enabled = currentScreen != AppScreen.HOME) {
                    val busy = uiState.otaProgress.phase !in setOf(
                        com.lilbean.keychain.ble.OtaPhase.IDLE,
                        com.lilbean.keychain.ble.OtaPhase.CONFIRMED,
                        com.lilbean.keychain.ble.OtaPhase.FAILED,
                    )
                    if (!busy) currentScreen = AppScreen.HOME
                }


                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                ) {
                    coordinator.refreshDiagnostics()
                    coordinator.ensureSessionActiveIfPaired()
                }

                val requestNeededPermissions = {
                    val perms = buildList {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            add(Manifest.permission.BLUETOOTH_SCAN)
                            add(Manifest.permission.BLUETOOTH_CONNECT)
                        } else {
                            add(Manifest.permission.ACCESS_FINE_LOCATION)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        if (uiState.persisted.featureToggles.emergencySos) {
                            add(Manifest.permission.SEND_SMS)
                            add(Manifest.permission.CALL_PHONE)
                            add(Manifest.permission.ACCESS_FINE_LOCATION)
                        }
                    }.toTypedArray()
                    permissionLauncher.launch(perms)
                }

                LaunchedEffect(uiState.actionBannerMessage) {
                    val msg = uiState.actionBannerMessage
                    if (!msg.isNullOrBlank()) {
                        snackbarHostState.showSnackbar(msg)
                        coordinator.clearBanner()
                    }
                }

                // Navigate back to Home automatically when pairing completes
                LaunchedEffect(uiState.persisted.isPaired) {
                    if (uiState.persisted.isPaired && currentScreen == AppScreen.PAIRING) {
                        currentScreen = AppScreen.HOME
                    } else if (!uiState.persisted.isPaired && currentScreen == AppScreen.SETTINGS) {
                        currentScreen = AppScreen.HOME
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    Scaffold(
                        containerColor = LilBeanColors.OledEspresso,
                        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    ) { innerPadding ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                        ) {
                            SimulatedDebugBanner(visible = uiState.isSimulatedDebug)
                            when (currentScreen) {
                                AppScreen.HOME -> HomeScreen(
                                    uiState = uiState,
                                    onOpenPairing = { currentScreen = AppScreen.PAIRING },
                                    onOpenSettings = { currentScreen = AppScreen.SETTINGS },
                                    onOpenFirmwareUpdate = { currentScreen = AppScreen.FIRMWARE_UPDATE },
                                    onPingFind = { coordinator.sendPingFind() },
                                    onSelectMood = { mood -> coordinator.sendSetMood(mood) },
                                    onPauseMinutes = { mins -> coordinator.pauseAlertsForMinutes(mins) },
                                    onPauseUntilResumed = { coordinator.pauseAlertsUntilResumed() },
                                    onResumeAlerts = { coordinator.resumeAlerts() },
                                    onRequestPermissions = requestNeededPermissions,
                                    onSendHeartbeat = { coordinator.sendHeartbeat() },
                                    onSetNightlight = { on -> coordinator.sendNightlight(on) },
                                    onSetLoveNote = { idx, text -> coordinator.sendSetLoveNote(idx, text) },
                                    onSetDecisionChoices = { choices -> coordinator.sendSetDecision(choices) },
                                    onSaveFinderPhone = { phone -> coordinator.setCustomFinderPhone(phone) },
                                    onToggleFeature = { key, enabled -> coordinator.setFeatureEnabled(key, enabled) },
                                    onTestAlert = { coordinator.triggerTestAlert() },
                                    onToggleReducedMotion = { enabled -> coordinator.setReducedMotionOverride(enabled) },
                                    onForgetDevice = { coordinator.forgetDevice() },
                                    onToggleObsidianSkin = { enabled -> coordinator.setObsidianSkin(enabled) },
                                    onSelectGotchaExpression = { expr, liveOnly ->
                                        coordinator.sendSetGotchaExpression(expr, liveOnly = liveOnly)
                                    },
                                    onSelectGotchaShader = { shader -> coordinator.sendSetGotchaShader(shader) },
                                    onSelectGotchaPack = { pack -> coordinator.sendSetGotchaPack(pack) },
                                    onSyncGotchaCombo = { combo, previewNow, saveToNvs ->
                                        coordinator.sendSetGotchaCombo(combo, previewNow = previewNow, saveToNvs = saveToNvs)
                                    },
                                    onSyncServerTracker = { ssid, pass, host, port, token ->
                                        coordinator.syncServerTrackerConfig(ssid, pass, host, port, token)
                                    },
                                    onToggleServerMonitor = { enable ->
                                        coordinator.setServerMonitorEnabled(enable)
                                    },
                                    onStreamVideoFrame = { xbm1024 ->
                                        coordinator.streamVideoFrame(xbm1024)
                                    },
                                    onStopVideoStream = {
                                        coordinator.stopVideoStream()
                                    },
                                )
                                AppScreen.PAIRING -> PairingScreen(
                                    uiState = uiState,
                                    onBack = { currentScreen = AppScreen.HOME },
                                    onStartScan = { coordinator.startScan() },
                                    onStopScan = { coordinator.stopScan() },
                                    onStartCompanionPair = { onSender, onErr ->
                                        coordinator.requestCompanionAssociation(onSender, onErr)
                                    },
                                    onSelectDevice = { dev -> coordinator.pairDevice(dev.address, dev.name) },
                                    onRequestPermissions = requestNeededPermissions,
                                    onEnableSimulatedDebug = { coordinator.enableSimulatedDebugTransport() },
                                )
                                AppScreen.SETTINGS -> DeviceSettingsScreen(
                                    uiState = uiState,
                                    onBack = { currentScreen = AppScreen.HOME },
                                    onOpenFirmwareUpdate = { currentScreen = AppScreen.FIRMWARE_UPDATE },
                                    onTestAlert = { coordinator.triggerTestAlert() },
                                    onToggleReducedMotion = { enabled -> coordinator.setReducedMotionOverride(enabled) },
                                    onForgetDevice = {
                                        coordinator.forgetDevice()
                                        currentScreen = AppScreen.HOME
                                    },
                                    onRequestPermissions = requestNeededPermissions,
                                    onSaveFinderPhone = { phone -> coordinator.setCustomFinderPhone(phone) },
                                    onToggleFeature = { key, enabled -> coordinator.setFeatureEnabled(key, enabled) },
                                )
                                AppScreen.FIRMWARE_UPDATE -> FirmwareUpdateScreen(
                                    uiState = uiState,
                                    onBack = { currentScreen = AppScreen.HOME },
                                    onPickLboFile = { uri, name -> coordinator.loadLboBundle(uri, name) },
                                    onStartUpdate = { coordinator.startFirmwareUpdate() },
                                    onCancelUpdate = { coordinator.cancelFirmwareUpdate() },
                                    onRetryFromZero = {
                                        coordinator.resetFirmwareUpdateError()
                                        coordinator.startFirmwareUpdate()
                                    },
                                )
                            }
                        }
                    }

                    LaunchRevealOverlay(
                        visible = revealPending,
                        reducedMotion = uiState.reducedMotionEnabled,
                        onRevealFinished = { revealPending = false },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        coordinator.refreshDiagnostics()
        coordinator.ensureSessionActiveIfPaired()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Returning via notification tap never restarts an active BLE session unnecessarily.
        coordinator.ensureSessionActiveIfPaired()
    }
}
