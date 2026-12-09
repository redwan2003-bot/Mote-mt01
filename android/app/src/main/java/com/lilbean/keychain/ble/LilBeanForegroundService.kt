package com.lilbean.keychain.ble

import android.Manifest
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.lilbean.keychain.LilBeanApp
import com.lilbean.keychain.core.model.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service (connectedDevice) maintaining the live BLE link,
 * heartbeat sync, and 20s separation alert monitor.
 */
class LilBeanForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorLoopJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as LilBeanApp
        val coordinator = app.coordinator
        val persisted = coordinator.persistedSnapshot()

        if (!persisted.isPaired) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent?.action != null) {
            when (intent.action) {
                NotificationHelper.ACTION_SEND_HEARTBEAT -> coordinator.sendHeartbeat()
                NotificationHelper.ACTION_PET_POOKIE -> coordinator.sendSetMood(com.lilbean.keychain.core.model.BeanMood.HAPPY)
                NotificationHelper.ACTION_PING_BEAN -> coordinator.sendPingFind()
            }
        }

        val initialText = when (coordinator.uiState.value.connectionState) {
            ConnectionState.CONNECTED -> "Connected to ${persisted.pairedDeviceName ?: "Lil Bean"}"
            ConnectionState.RECONNECTING -> "Reconnecting to ${persisted.pairedDeviceName ?: "Lil Bean"}..."
            ConnectionState.DISCONNECTED -> "Monitoring ${persisted.pairedDeviceName ?: "Lil Bean"}"
        }
        val notification = NotificationHelper.buildMonitoringNotification(this, initialText)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.NOTIF_ID_FOREGROUND,
                notification,
                serviceType,
            )
        } catch (_: SecurityException) {
            // Missing BLUETOOTH_CONNECT on Android 14+ when launched from background
            stopSelf()
            return START_NOT_STICKY
        }

        coordinator.ensureSessionActiveIfPaired()
        startMonitorLoop(coordinator)
        return START_STICKY
    }

    private fun startMonitorLoop(coordinator: LilBeanCoordinator) {
        if (monitorLoopJob?.isActive == true) return
        monitorLoopJob = scope.launch {
            var lastStatusText = ""
            while (isActive) {
                coordinator.tickMonitor()
                val ui = coordinator.uiState.value
                if (!ui.persisted.isPaired) {
                    stopSelf()
                    break
                }
                val text = when {
                    ui.isSimulatedDebug -> (DebugTransportProvider.simulatedForegroundLabel() ?: "")
                        .ifBlank { "Monitoring ${ui.persisted.pairedDeviceName ?: "Lil Bean"}" }
                    ui.connectionState == ConnectionState.CONNECTED ->
                        "Connected to ${ui.persisted.pairedDeviceName ?: "Lil Bean"}"
                    ui.connectionState == ConnectionState.RECONNECTING ->
                        "Reconnecting to ${ui.persisted.pairedDeviceName ?: "Lil Bean"}..."
                    else -> "Disconnected from ${ui.persisted.pairedDeviceName ?: "Lil Bean"}"
                }
                if (text != lastStatusText) {
                    lastStatusText = text
                    val nm = getSystemService(android.app.NotificationManager::class.java)
                    nm?.notify(
                        NotificationHelper.NOTIF_ID_FOREGROUND,
                        NotificationHelper.buildMonitoringNotification(this@LilBeanForegroundService, text),
                    )
                }
                delay(1_000L)
            }
        }
    }

    override fun onDestroy() {
        monitorLoopJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun startIfPaired(context: Context, isPaired: Boolean) {
            if (!isPaired) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val hasConnect = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.BLUETOOTH_CONNECT,
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasConnect) return
            }
            val intent = Intent(context, LilBeanForegroundService::class.java)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LilBeanForegroundService::class.java))
        }
    }
}
