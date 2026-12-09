package com.lilbean.keychain.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lilbean.keychain.ble.AppUiState
import com.lilbean.keychain.ui.components.LilBeanCard
import com.lilbean.keychain.ui.components.LilBeanPrimaryButton
import com.lilbean.keychain.ui.components.LilBeanSecondaryButton
import com.lilbean.keychain.ui.components.openAppSettings
import com.lilbean.keychain.ui.components.openNotificationSettings
import com.lilbean.keychain.ui.theme.LilBeanColors

@Composable
fun DeviceSettingsScreen(
    uiState: AppUiState,
    onBack: () -> Unit,
    onOpenFirmwareUpdate: () -> Unit,
    onTestAlert: () -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit,
    onForgetDevice: () -> Unit,
    onRequestPermissions: () -> Unit,
    onSaveFinderPhone: (String) -> Unit = {},
    onToggleFeature: (String, Boolean) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    var showForgetDialog by remember { mutableStateOf(false) }

    if (showForgetDialog) {
        AlertDialog(
            onDismissRequest = { showForgetDialog = false },
            containerColor = LilBeanColors.CreamCard,
            titleContentColor = LilBeanColors.Cocoa,
            textContentColor = LilBeanColors.Cocoa,
            title = { Text("Forget Lil Bean?") },
            text = {
                Text(
                    "This clears the saved Lil Bean pairing from this phone and, if currently connected, asks Lil Bean to clear its bonded owner slot.",
                )
            },
            confirmButton = {
                LilBeanPrimaryButton(
                    text = "Forget device",
                    containerColor = LilBeanColors.Peach,
                    onClick = {
                        showForgetDialog = false
                        onForgetDevice()
                    },
                )
            },
            dismissButton = {
                LilBeanSecondaryButton(
                    text = "Cancel",
                    onClick = { showForgetDialog = false },
                )
            },
        )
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
            Text(text = "Device Settings", style = MaterialTheme.typography.headlineMedium)
            LilBeanSecondaryButton(text = "Back", onClick = onBack)
        }

        LilBeanCard {
            Text(text = "Paired Keychain", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Name: ${uiState.persisted.pairedDeviceName ?: "None"}",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = "Address: ${uiState.persisted.pairedDeviceAddress ?: "Not paired"}",
                style = MaterialTheme.typography.bodyMedium,
            )
            val fwDisplay = uiState.effectiveFwVersionStr?.let { ver ->
                val code = uiState.deviceInfo?.fwVersionCode ?: uiState.persisted.lastKnownFwVersionCode
                if (code != null) "$ver (code $code)" else ver
            } ?: "Unknown (connect to read)"
            Text(
                text = "Installed firmware: $fwDisplay",
                style = MaterialTheme.typography.bodyLarge,
            )
            LilBeanPrimaryButton(
                text = "Firmware update",
                onClick = onOpenFirmwareUpdate,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        LilBeanCard {
            Text(text = "Emergency Finder Contact", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "When your phone is disconnected for >20 seconds, Lil Bean displays this number on its OLED screen so whoever finds your keys can call you.",
                style = MaterialTheme.typography.bodyMedium,
                color = LilBeanColors.Cocoa,
            )
            var phoneInput by remember(uiState.persisted.customFinderPhone) {
                mutableStateOf(uiState.persisted.customFinderPhone)
            }
            androidx.compose.material3.OutlinedTextField(
                value = phoneInput,
                onValueChange = { if (it.length <= 19) phoneInput = it },
                label = { Text("Finder Phone Number") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LilBeanColors.Cocoa,
                    unfocusedBorderColor = LilBeanColors.Cocoa.copy(alpha = 0.4f),
                    focusedLabelColor = LilBeanColors.Cocoa,
                    cursorColor = LilBeanColors.Cocoa,
                ),
            )
            LilBeanPrimaryButton(
                text = "Sync Phone Number to Keychain",
                enabled = phoneInput.isNotBlank() && uiState.connectionState == com.lilbean.keychain.core.model.ConnectionState.CONNECTED,
                onClick = { onSaveFinderPhone(phoneInput) },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        LilBeanCard {
            Text(text = "Alerts & Android 13 Diagnostics", style = MaterialTheme.typography.titleMedium)
            val p = uiState.permissions
            Text(
                text = "• Bluetooth: ${if (p.bluetoothEnabled) "On" else "Off"}\n" +
                    "• BLUETOOTH_SCAN: ${if (p.scanGranted) "Granted" else "Denied"}\n" +
                    "• BLUETOOTH_CONNECT: ${if (p.connectGranted) "Granted" else "Denied"}\n" +
                    "• POST_NOTIFICATIONS: ${if (p.notificationsGranted) "Granted" else "Denied"}\n" +
                    "• App notifications: ${if (p.notificationsAppEnabled) "Enabled" else "Blocked"}\n" +
                    "• Separation alerts channel: ${if (p.alertsChannelEnabled) "Enabled" else "Disabled"}",
                style = MaterialTheme.typography.bodyMedium,
                color = LilBeanColors.Cocoa,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LilBeanPrimaryButton(
                    text = "Test alert",
                    onClick = onTestAlert,
                    modifier = Modifier.weight(1f),
                )
                LilBeanSecondaryButton(
                    text = "Channel Settings",
                    onClick = { openNotificationSettings(context) },
                    modifier = Modifier.weight(1f),
                )
            }
            if (!p.scanGranted || !p.connectGranted || !p.notificationsGranted) {
                LilBeanSecondaryButton(
                    text = "Request Missing Permissions",
                    onClick = onRequestPermissions,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LilBeanSecondaryButton(
                    text = "Open App Settings",
                    onClick = { openAppSettings(context) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        LilBeanCard {
            Text(text = "Interactive Features (Enable / Disable)", style = MaterialTheme.typography.titleMedium)
            if (uiState.persisted.featureToggles.emergencySos) {
                Text("SOS needs SMS and Phone permissions to send messages and place calls. Location is optional for a map link. Check these permissions in Android App Settings.")
                LilBeanSecondaryButton(
                    text = "Request SOS Permissions",
                    onClick = onRequestPermissions,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                text = "Control which smart interactive features, gesture shortcuts, and safety monitors are active on your keychain and phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = LilBeanColors.Cocoa,
            )
            val toggles = uiState.persisted.featureToggles
            val featureList = listOf(
                Triple("emergencySos", "🚨 Personal Security SOS", "Acoustic scream detection & 3s stealth squeeze auto-dispatches Bangla SMS with GPS & calls.") to toggles.emergencySos,
                Triple("heartbeatSync", "💖 Couple Heartbeat Sync", "Heartbeat explosions & return notifications when Tatai double-taps the keychain.") to toggles.heartbeatSync,
                Triple("tamagotchiCare", "🐾 Tamagotchi Pet Care", "Affection tracking, tap petting reactions, and sleepy Zzz mood when untouched.") to toggles.tamagotchiCare,
                Triple("micBlowPet", "🌬️ Mic Blow-to-Pet", "Gently blowing on the INMP441 digital microphone triggers happy petting affection.") to toggles.micBlowPet,
                Triple("loveNotes", "💌 Digital Fortune Cookie", "Personalized love notes stored in keychain memory, cycled on the Notes page.") to toggles.loveNotes,
                Triple("decisionMaker", "🎲 Date Night Decision Maker", "OLED mini spinner game to randomly pick date night foods, drinks, or activities.") to toggles.decisionMaker,
                Triple("nightlight", "🔦 Keychain Nightlight Mode", "Double-tap-and-hold inverts OLED to 100% white flashlight at max contrast for 22s.") to toggles.nightlight,
                Triple("ambientSleep", "💤 Ambient Sleep Mode", "Dimmable 0.5 FPS low-power sleeping face with animated Zzz bubbles after 45s.") to toggles.ambientSleep,
                Triple("separationAlert", "🔔 20s Separation Alarm", "Phone sounds high-priority alarm if keychain is disconnected for over 20 seconds.") to toggles.separationAlert,
            )

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                featureList.forEach { (meta, isEnabled) ->
                    val (key, title, desc) = meta
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(text = title, style = MaterialTheme.typography.titleSmall, color = LilBeanColors.Cocoa)
                            Text(text = desc, style = MaterialTheme.typography.bodySmall, color = LilBeanColors.Cocoa.copy(alpha = 0.8f))
                        }
                        Switch(
                            checked = isEnabled,
                            onCheckedChange = { onToggleFeature(key, it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = LilBeanColors.Cocoa,
                                checkedTrackColor = LilBeanColors.Sage,
                            ),
                        )
                    }
                }
            }
        }

        LilBeanCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(text = "Reduced motion", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (uiState.permissions.systemAnimatorScaleZero) {
                            "System animator duration scale is 0 (active)."
                        } else {
                            "Show static bean portrait and skip launch motion."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Switch(
                    checked = uiState.reducedMotionEnabled,
                    onCheckedChange = onToggleReducedMotion,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = LilBeanColors.Cocoa,
                        checkedTrackColor = LilBeanColors.Sage,
                    ),
                )
            }
        }

        LilBeanPrimaryButton(
            text = "Forget device",
            containerColor = LilBeanColors.Peach,
            enabled = uiState.persisted.isPaired,
            onClick = { showForgetDialog = true },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
