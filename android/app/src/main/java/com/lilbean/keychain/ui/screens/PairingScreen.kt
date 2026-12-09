package com.lilbean.keychain.ui.screens

import android.app.Activity
import android.content.IntentSender
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lilbean.keychain.ble.AppUiState
import com.lilbean.keychain.ble.ScannedBeanDevice
import com.lilbean.keychain.ui.DebugDeveloperCard
import com.lilbean.keychain.ui.components.LilBeanCard
import com.lilbean.keychain.ui.components.LilBeanPrimaryButton
import com.lilbean.keychain.ui.components.LilBeanSecondaryButton
import com.lilbean.keychain.ui.components.PermissionIssueBanner
import com.lilbean.keychain.ui.components.openAppSettings
import com.lilbean.keychain.ui.components.openBluetoothSettings
import com.lilbean.keychain.ui.theme.LilBeanColors

@Composable
fun PairingScreen(
    uiState: AppUiState,
    onBack: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onStartCompanionPair: (onIntentSender: (IntentSender) -> Unit, onError: (String) -> Unit) -> Unit,
    onSelectDevice: (ScannedBeanDevice) -> Unit,
    onRequestPermissions: () -> Unit,
    onEnableSimulatedDebug: () -> Unit,
) {
    val context = LocalContext.current
    var companionError by remember { mutableStateOf<String?>(null) }

    val cdmLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && android.os.Build.VERSION.SDK_INT < 33) {
            @Suppress("DEPRECATION")
            val device = result.data?.getParcelableExtra<android.bluetooth.le.ScanResult>(android.companion.CompanionDeviceManager.EXTRA_DEVICE)?.device
            if (device != null) {
                onSelectDevice(ScannedBeanDevice(device.address, "Lil Bean", 0))
            } else {
                companionError = "No device returned. Use BLE Scan to select Lil Bean."
            }
        } else if (result.resultCode != Activity.RESULT_OK) {
            companionError = "Companion device selection was cancelled."
        }
    }

    DisposableEffect(Unit) {
        onDispose { onStopScan() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "Pair Lil Bean", style = MaterialTheme.typography.headlineMedium)
            LilBeanSecondaryButton(text = "Back", onClick = onBack)
        }

        PermissionIssueBanner(
            permissions = uiState.permissions,
            onRequestPermissions = onRequestPermissions,
            onOpenBluetoothSettings = { openBluetoothSettings(context) },
            onOpenAppSettings = { openAppSettings(context) },
        )

        LilBeanCard(containerColor = LilBeanColors.SageSoft) {
            Text(text = "Physical Pairing Instructions", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "1. Do 4 rapid taps on Lil Bean (within 1.8 seconds), or hold touch for 2.5 seconds during cold boot.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = "2. Lil Bean opens a 60-second pairing window and displays a 6-digit passkey on its OLED screen.",
                style = MaterialTheme.typography.bodyMedium,
                color = LilBeanColors.Cocoa,
            )
            Text(
                text = "3. Confirm the matching 6-digit passkey on your phone when prompted.",
                style = MaterialTheme.typography.bodyMedium,
                color = LilBeanColors.Cocoa,
            )
        }

        val canBlePair = uiState.permissions.bluetoothEnabled &&
            uiState.permissions.scanGranted &&
            uiState.permissions.connectGranted &&
            !uiState.pairingInProgress

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LilBeanPrimaryButton(
                text = "Companion Pair",
                enabled = canBlePair,
                onClick = {
                    companionError = null
                    onStartCompanionPair(
                        { sender -> cdmLauncher.launch(IntentSenderRequest.Builder(sender).build()) },
                        { err -> companionError = err },
                    )
                },
                modifier = Modifier.weight(1f),
            )
            LilBeanSecondaryButton(
                text = if (uiState.isScanning) "Stop Scan" else "BLE Scan",
                enabled = canBlePair || uiState.isScanning,
                onClick = { if (uiState.isScanning) onStopScan() else onStartScan() },
                modifier = Modifier.weight(1f),
            )
        }

        if (uiState.pairingInProgress) {
            LilBeanCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(color = LilBeanColors.Cocoa)
                    Text(
                        text = uiState.pairingStatusMessage ?: "Bonding and verifying owner identity...",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }

        val errMsg = companionError ?: uiState.pairingErrorMessage
        if (!errMsg.isNullOrBlank()) {
            LilBeanCard(containerColor = LilBeanColors.PeachSoft) {
                Text(text = "Pairing note", style = MaterialTheme.typography.titleMedium)
                Text(text = errMsg, style = MaterialTheme.typography.bodyMedium, color = LilBeanColors.Cocoa)
            }
        }

        if (uiState.isScanning || uiState.scannedDevices.isNotEmpty()) {
            LilBeanCard {
                Text(
                    text = if (uiState.isScanning) {
                        "Scanning for Lil Bean (Service 7a1b0001-...)"
                    } else {
                        "Found Lil Bean devices"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                if (uiState.scannedDevices.isEmpty()) {
                    Text(
                        text = "Waiting for advertisement from Lil Bean...",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    uiState.scannedDevices.forEach { dev ->
                        LilBeanPrimaryButton(
                            text = "${dev.name} (${dev.address}) • ${dev.rssi} dBm",
                            enabled = !uiState.pairingInProgress,
                            onClick = { onSelectDevice(dev) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // Empty in release builds; debug-only developer simulator entry point
        DebugDeveloperCard(onEnableSimulated = onEnableSimulatedDebug)
    }
}
