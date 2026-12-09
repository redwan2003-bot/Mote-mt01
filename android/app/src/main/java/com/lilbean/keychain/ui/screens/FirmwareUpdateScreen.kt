package com.lilbean.keychain.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lilbean.keychain.ble.AppUiState
import com.lilbean.keychain.ble.OtaPhase
import com.lilbean.keychain.core.protocol.ProtocolConstants
import com.lilbean.keychain.ui.components.LilBeanCard
import com.lilbean.keychain.ui.components.LilBeanPrimaryButton
import com.lilbean.keychain.ui.components.LilBeanSecondaryButton
import com.lilbean.keychain.ui.components.StatusPill
import com.lilbean.keychain.ui.theme.LilBeanColors

@Composable
fun FirmwareUpdateScreen(
    uiState: AppUiState,
    onBack: () -> Unit,
    onPickLboFile: (uri: android.net.Uri, displayName: String?) -> Unit,
    onStartUpdate: () -> Unit,
    onCancelUpdate: () -> Unit,
    onRetryFromZero: () -> Unit,
) {
    val context = LocalContext.current
    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            var name: String? = null
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = cursor.getString(idx)
                }
            }
            onPickLboFile(uri, name)
        }
    }

    val otaBusy = uiState.otaProgress.phase in setOf(
        OtaPhase.AWAITING_TOUCH_CONFIRM,
        OtaPhase.TRANSFERRING,
        OtaPhase.VERIFYING,
        OtaPhase.REBOOTING,
        OtaPhase.RECONNECTING,
    )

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
            Text(text = "Firmware Update", style = MaterialTheme.typography.headlineMedium)
            LilBeanSecondaryButton(
                text = "Back",
                enabled = !otaBusy,
                onClick = onBack,
            )
        }

        LilBeanCard {
            Text(text = "Device & Compatibility", style = MaterialTheme.typography.titleMedium)
            val installedVer = uiState.effectiveFwVersionStr ?: "Unknown"
            val installedCode = uiState.deviceInfo?.fwVersionCode ?: uiState.persisted.lastKnownFwVersionCode
            Text(
                text = "Installed version: $installedVer" + (installedCode?.let { " (code $it)" } ?: ""),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = "Compatible hardware: 0x${ProtocolConstants.HARDWARE_ID.toString(16).uppercase()} (${ProtocolConstants.HW_MODEL_EXPECTED})",
                style = MaterialTheme.typography.bodyMedium,
                color = LilBeanColors.Cocoa,
            )
            val bundle = uiState.selectedBundle
            Text(
                text = if (bundle != null) {
                    "Target version: ${bundle.metadata.version.ifBlank { bundle.fwVersionCode.toString() }} (code ${bundle.fwVersionCode})"
                } else {
                    "Target version: No .lbo file selected"
                },
                style = MaterialTheme.typography.bodyLarge,
            )
        }

        LilBeanCard {
            Text(text = "Signed Local Bundle (.lbo)", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Select an offline ECDSA P-256 signed .lbo bundle from phone storage. No online account or feed is used.",
                style = MaterialTheme.typography.bodyMedium,
            )
            LilBeanPrimaryButton(
                text = if (uiState.bundleFileName != null) "Choose Different .lbo File" else "Choose .lbo File",
                enabled = !otaBusy,
                onClick = { pickerLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.fillMaxWidth(),
            )
            uiState.bundleFileName?.let { fileName ->
                Text(text = "Selected file: $fileName", style = MaterialTheme.typography.bodyMedium, color = LilBeanColors.Cocoa)
            }
            uiState.bundleError?.let { err ->
                Text(text = "Bundle error: $err", style = MaterialTheme.typography.bodyMedium, color = LilBeanColors.Cocoa, fontWeight = FontWeight.Bold)
            }
        }

        val bundle = uiState.selectedBundle
        if (bundle != null) {
            LilBeanCard {
                Text(text = "Release Notes", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = bundle.metadata.releaseNotes.ifBlank { "No release notes provided." },
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (bundle.metadata.builtAt.isNotBlank()) {
                    Text(text = "Built: ${bundle.metadata.builtAt}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        val report = uiState.preflightReport
        if (report != null) {
            LilBeanCard(
                containerColor = if (report.allPassed) LilBeanColors.SageSoft else LilBeanColors.PeachSoft,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = "Preflight Checks", style = MaterialTheme.typography.titleMedium)
                    StatusPill(
                        label = if (report.allPassed) "Ready" else "Blocked",
                        backgroundColor = if (report.allPassed) LilBeanColors.Sage else LilBeanColors.Peach,
                    )
                }
                report.checks.forEach { check ->
                    val prefix = if (check.passed) "PASS" else "BLOCKER"
                    Text(
                        text = "[$prefix] ${check.label}: ${check.detail}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LilBeanColors.Cocoa,
                        fontWeight = if (check.passed) FontWeight.Normal else FontWeight.Bold,
                    )
                }
            }
        }

        // Active OTA Progress / Result Card
        val prog = uiState.otaProgress
        if (prog.phase != OtaPhase.IDLE) {
            LilBeanCard(
                containerColor = when (prog.phase) {
                    OtaPhase.CONFIRMED -> LilBeanColors.SageSoft
                    OtaPhase.FAILED -> LilBeanColors.PeachSoft
                    else -> LilBeanColors.CreamCard
                },
            ) {
                Text(
                    text = when (prog.phase) {
                        OtaPhase.PREFLIGHT -> "Checking preflight..."
                        OtaPhase.AWAITING_TOUCH_CONFIRM -> "Confirm on Lil Bean"
                        OtaPhase.TRANSFERRING -> "Transferring Firmware"
                        OtaPhase.VERIFYING -> "Verifying on Device"
                        OtaPhase.REBOOTING -> "Rebooting Lil Bean"
                        OtaPhase.RECONNECTING -> "Reconnecting to Confirm"
                        OtaPhase.CONFIRMED -> "Update Confirmed"
                        OtaPhase.FAILED -> "Update Failed"
                        OtaPhase.IDLE -> ""
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(text = prog.detail, style = MaterialTheme.typography.bodyLarge)
                if (prog.totalBytes > 0L && prog.phase in setOf(OtaPhase.TRANSFERRING, OtaPhase.VERIFYING, OtaPhase.REBOOTING, OtaPhase.RECONNECTING)) {
                    val fraction = (prog.bytesAcknowledged.toFloat() / prog.totalBytes.toFloat()).coerceIn(0f, 1f)
                    val pct = (fraction * 100f).toInt()
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth(),
                        color = LilBeanColors.Cocoa,
                        trackColor = LilBeanColors.SageSoft,
                    )
                    Text(
                        text = "${prog.bytesAcknowledged} / ${prog.totalBytes} bytes acknowledged ($pct%)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LilBeanColors.Cocoa,
                    )
                }
                if (prog.phase == OtaPhase.CONFIRMED && prog.confirmedVersion != null) {
                    Text(
                        text = "Confirmed running firmware ${prog.confirmedVersion} via live CHAR_DEVICE_INFO read.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LilBeanColors.Cocoa,
                    )
                }
                if (prog.phase == OtaPhase.FAILED) {
                    LilBeanPrimaryButton(
                        text = "Retry from zero",
                        containerColor = LilBeanColors.Peach,
                        onClick = onRetryFromZero,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (otaBusy) {
            if (uiState.otaProgress.phase in setOf(OtaPhase.AWAITING_TOUCH_CONFIRM, OtaPhase.TRANSFERRING)) {
                LilBeanSecondaryButton(
                    text = "Cancel Update",
                    onClick = onCancelUpdate,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else if (uiState.otaProgress.phase != OtaPhase.FAILED) {
            LilBeanPrimaryButton(
                text = "Update",
                enabled = report?.allPassed == true,
                onClick = onStartUpdate,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
