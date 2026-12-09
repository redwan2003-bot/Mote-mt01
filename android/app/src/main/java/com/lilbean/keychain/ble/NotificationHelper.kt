package com.lilbean.keychain.ble

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lilbean.keychain.MainActivity
import com.lilbean.keychain.R

data class NotificationDiagnostics(
    val postNotificationsGranted: Boolean,
    val appNotificationsEnabled: Boolean,
    val alertsChannelEnabled: Boolean,
    val monitoringChannelEnabled: Boolean,
) {
    val allHealthy: Boolean
        get() = postNotificationsGranted && appNotificationsEnabled && alertsChannelEnabled && monitoringChannelEnabled
}

object NotificationHelper {
    const val CHANNEL_MONITORING = "lilbean_monitoring"
    const val CHANNEL_ALERTS = "lilbean_alerts"

    const val NOTIF_ID_FOREGROUND = 1001
    const val NOTIF_ID_SEPARATION = 2001
    const val NOTIF_ID_TEST_ALERT = 2002
    const val NOTIF_ID_HEARTBEAT = 2003
    const val NOTIF_ID_EMERGENCY_SOS = 9999

    const val ACTION_SEND_HEARTBEAT = "com.lilbean.keychain.ACTION_SEND_HEARTBEAT"
    const val ACTION_PET_POOKIE = "com.lilbean.keychain.ACTION_PET_POOKIE"
    const val ACTION_PING_BEAN = "com.lilbean.keychain.ACTION_PING_BEAN"

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val monitoring = NotificationChannel(
            CHANNEL_MONITORING,
            context.getString(R.string.notif_channel_monitoring),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notif_channel_monitoring_desc)
            setShowBadge(false)
        }
        val alerts = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.notif_channel_alerts),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notif_channel_alerts_desc)
            enableVibration(true)
        }
        nm.createNotificationChannel(monitoring)
        nm.createNotificationChannel(alerts)
    }

    fun getDiagnostics(context: Context): NotificationDiagnostics {
        ensureChannels(context)
        val postGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val nm = context.getSystemService(NotificationManager::class.java)
        val appEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        val alertsEnabled = nm?.getNotificationChannel(CHANNEL_ALERTS)?.importance != NotificationManager.IMPORTANCE_NONE
        val monEnabled = nm?.getNotificationChannel(CHANNEL_MONITORING)?.importance != NotificationManager.IMPORTANCE_NONE
        return NotificationDiagnostics(
            postNotificationsGranted = postGranted,
            appNotificationsEnabled = appEnabled,
            alertsChannelEnabled = alertsEnabled,
            monitoringChannelEnabled = monEnabled,
        )
    }

    private fun homePendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun buildMonitoringNotification(context: Context, statusText: String): Notification {
        ensureChannels(context)

        val heartbeatIntent = Intent(context, LilBeanForegroundService::class.java).apply {
            action = ACTION_SEND_HEARTBEAT
        }
        val heartbeatPending = PendingIntent.getService(
            context,
            101,
            heartbeatIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val petIntent = Intent(context, LilBeanForegroundService::class.java).apply {
            action = ACTION_PET_POOKIE
        }
        val petPending = PendingIntent.getService(
            context,
            102,
            petIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(context, CHANNEL_MONITORING)
            .setSmallIcon(R.drawable.ic_notification_bean)
            .setContentTitle("Lil Bean")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(homePendingIntent(context, 10))
            .addAction(R.drawable.ic_notification_bean, "💖 Heartbeat", heartbeatPending)
            .addAction(R.drawable.ic_notification_bean, "🐾 Pet", petPending)
            .build()
    }

    fun showSeparationAlert(context: Context, deviceName: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannels(context)
        val notif = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_bean)
            .setContentTitle("Lil Bean disconnected")
            .setContentText("$deviceName has been out of range for 20 seconds.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(homePendingIntent(context, 20))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_SEPARATION, notif)
        } catch (_: SecurityException) {
        }
    }

    fun clearSeparationAlert(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIF_ID_SEPARATION)
    }

    fun showTestAlert(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        ensureChannels(context)
        val notif = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_bean)
            .setContentTitle("Lil Bean test alert")
            .setContentText("Separation alerts are working on this phone.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(homePendingIntent(context, 30))
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_TEST_ALERT, notif)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showHeartbeatReturnAlert(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannels(context)
        val notif = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_bean)
            .setContentTitle("Heartbeat Touch-Back 💕")
            .setContentText("Tatai sent you a heartbeat back! 💕")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(homePendingIntent(context, 40))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_HEARTBEAT, notif)
        } catch (_: SecurityException) {
        }
    }

    fun showEmergencySosAlert(context: Context, triggerType: Int, phone: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannels(context)
        val triggerName = if (triggerType == 1) "Voice Distress ('Help / বাঁচাও')" else "Silent Stealth Squeeze"
        val notif = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_bean)
            .setContentTitle("🚨 Emergency SOS triggered")
            .setContentText("Triggered via $triggerName. Check SMS and call delivery to $phone.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(false)
            .setOngoing(true)
            .setContentIntent(homePendingIntent(context, 99))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_EMERGENCY_SOS, notif)
        } catch (_: SecurityException) {
        }
    }
}
