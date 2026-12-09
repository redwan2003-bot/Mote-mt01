package com.lilbean.keychain.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lilbean.keychain.ui.components.LilBeanCard
import com.lilbean.keychain.ui.components.LilBeanSecondaryButton
import com.lilbean.keychain.ui.theme.LilBeanColors

@Composable
fun SimulatedDebugBanner(visible: Boolean) {
    if (!visible) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(LilBeanColors.Peach)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "SIMULATED (DEBUG) — Hardware is not connected",
            style = MaterialTheme.typography.labelLarge,
            color = LilBeanColors.Cocoa,
        )
    }
}

/**
 * Debug-only developer simulator entry point, completely absent from release builds.
 */
@Composable
fun DebugDeveloperCard(onEnableSimulated: () -> Unit) {
    Spacer(modifier = Modifier.height(8.dp))
    LilBeanCard(containerColor = LilBeanColors.PeachSoft) {
        Text(
            text = "Developer Simulator — SIMULATED (DEBUG)",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = "Debug builds only: test UI and OTA state machine without physical ESP32-C3 hardware. Never present in release APKs.",
            style = MaterialTheme.typography.bodyMedium,
        )
        LilBeanSecondaryButton(
            text = "Use SIMULATED (DEBUG) Device",
            onClick = onEnableSimulated,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
