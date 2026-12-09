package com.lilbean.keychain.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lilbean.keychain.ble.PermissionStatus
import com.lilbean.keychain.ui.theme.LilBeanColors

@Composable
fun LilBeanCard(
    modifier: Modifier = Modifier,
    containerColor: Color = LilBeanColors.CreamCard,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = LilBeanColors.Cocoa,
        ),
        border = BorderStroke(1.dp, LilBeanColors.OutlineSoft),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
fun LilBeanPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = LilBeanColors.Sage,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = Color.White,
            disabledContainerColor = LilBeanColors.OutlineSoft.copy(alpha = 0.5f),
            disabledContentColor = LilBeanColors.CocoaMuted,
        ),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun LilBeanSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.5.dp, LilBeanColors.Cocoa),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = LilBeanColors.Cocoa,
        ),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun StatusPill(
    label: String,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        color = backgroundColor,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, LilBeanColors.Cocoa.copy(alpha = 0.25f)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = LilBeanColors.Cocoa,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun PermissionIssueBanner(
    permissions: PermissionStatus,
    onRequestPermissions: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val issues = buildList {
        if (!permissions.bluetoothEnabled) {
            add("Bluetooth is turned off. Turn on Bluetooth so your phone can reach Lil Bean.")
        }
        if (!permissions.scanGranted || !permissions.connectGranted) {
            add("Nearby Bluetooth Scan/Connect permissions are required for pairing and live link monitoring.")
        }
        if (!permissions.notificationsGranted || !permissions.notificationsAppEnabled || !permissions.alertsChannelEnabled) {
            add("Notifications or the Separation Alerts channel are disabled; separation alerts will not appear.")
        }
    }
    if (issues.isEmpty()) return

    LilBeanCard(containerColor = LilBeanColors.PeachSoft) {
        Text(
            text = "Action needed for reliable monitoring",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        issues.forEach { msg ->
            Text(text = "• $msg", style = MaterialTheme.typography.bodyMedium, color = LilBeanColors.Cocoa)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!permissions.scanGranted || !permissions.connectGranted || !permissions.notificationsGranted) {
                LilBeanPrimaryButton(
                    text = "Grant Permissions",
                    onClick = onRequestPermissions,
                    containerColor = LilBeanColors.Peach,
                    modifier = Modifier.weight(1f),
                )
            }
            if (!permissions.bluetoothEnabled) {
                LilBeanSecondaryButton(
                    text = "Bluetooth Settings",
                    onClick = onOpenBluetoothSettings,
                    modifier = Modifier.weight(1f),
                )
            } else if (!permissions.notificationsAppEnabled || !permissions.alertsChannelEnabled ||
                !permissions.scanGranted || !permissions.connectGranted || !permissions.notificationsGranted
            ) {
                LilBeanSecondaryButton(
                    text = "App Settings",
                    onClick = onOpenAppSettings,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

fun openBluetoothSettings(context: Context) {
    val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}
