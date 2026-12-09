package com.lilbean.keychain.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothLeDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.ParcelUuid
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.lilbean.keychain.core.clock.Clock
import com.lilbean.keychain.core.clock.SystemClockSource
import com.lilbean.keychain.core.model.BatteryState
import com.lilbean.keychain.core.model.BeanMood
import com.lilbean.keychain.core.model.ConnectionState
import com.lilbean.keychain.core.model.DeviceInfo
import com.lilbean.keychain.core.model.DeviceStatus
import com.lilbean.keychain.core.model.GotchaComboConfig
import com.lilbean.keychain.core.model.GotchaExpression
import com.lilbean.keychain.core.model.GotchaPack
import com.lilbean.keychain.core.model.GotchaShader
import com.lilbean.keychain.core.model.LinkAuthState
import com.lilbean.keychain.core.model.PersistedAppState
import com.lilbean.keychain.core.monitor.MonitorAction
import com.lilbean.keychain.core.monitor.SeparationMonitor
import com.lilbean.keychain.core.ota.LboBundleParser
import com.lilbean.keychain.core.ota.LboParseResult
import com.lilbean.keychain.core.ota.OtaPreflight
import com.lilbean.keychain.core.ota.OtaPreflightReport
import com.lilbean.keychain.core.ota.ParsedLboBundle
import com.lilbean.keychain.core.protocol.ProtocolConstants
import com.lilbean.keychain.core.storage.AppStateStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.TimeZone
import java.util.concurrent.Executor

data class ScannedBeanDevice(
    val address: String,
    val name: String,
    val rssi: Int,
)

data class PermissionStatus(
    val bluetoothSupported: Boolean,
    val bluetoothEnabled: Boolean,
    val scanGranted: Boolean,
    val connectGranted: Boolean,
    val notificationsGranted: Boolean,
    val notificationsAppEnabled: Boolean,
    val alertsChannelEnabled: Boolean,
    val systemAnimatorScaleZero: Boolean,
)

data class AppUiState(
    val persisted: PersistedAppState = PersistedAppState(),
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val deviceInfo: DeviceInfo? = null,
    val deviceStatus: DeviceStatus? = null,
    val negotiatedMtu: Int = 23,
    val permissions: PermissionStatus = PermissionStatus(
        bluetoothSupported = true,
        bluetoothEnabled = true,
        scanGranted = false,
        connectGranted = false,
        notificationsGranted = false,
        notificationsAppEnabled = true,
        alertsChannelEnabled = true,
        systemAnimatorScaleZero = false,
    ),
    val scannedDevices: List<ScannedBeanDevice> = emptyList(),
    val isScanning: Boolean = false,
    val pairingInProgress: Boolean = false,
    val pairingStatusMessage: String? = null,
    val pairingErrorMessage: String? = null,
    val selectedBundle: ParsedLboBundle? = null,
    val bundleFileName: String? = null,
    val bundleError: String? = null,
    val preflightReport: OtaPreflightReport? = null,
    val otaProgress: OtaProgress = OtaProgress(),
    val actionBannerMessage: String? = null,
    val isSimulatedDebug: Boolean = false,
) {
    val reducedMotionEnabled: Boolean
        get() = permissions.systemAnimatorScaleZero || persisted.reducedMotionOverride

    val effectiveBatteryState: BatteryState
        get() = if (connectionState == ConnectionState.CONNECTED && deviceStatus != null) {
            deviceStatus.batteryState
        } else {
            persisted.lastKnownBatteryState
        }

    val effectiveBatteryMv: Int
        get() = if (connectionState == ConnectionState.CONNECTED && deviceStatus != null) {
            deviceStatus.batteryMv
        } else {
            persisted.lastKnownBatteryMv
        }

    val effectiveBatteryPercentage: Int
        get() = if (connectionState == ConnectionState.CONNECTED && deviceStatus != null) {
            deviceStatus.batteryPercentage
        } else {
            persisted.lastKnownBatteryPercentage
        }

    val batteryIsCached: Boolean
        get() = connectionState != ConnectionState.CONNECTED

    val effectiveFwVersionStr: String?
        get() = deviceInfo?.fwVersionStr ?: persisted.lastKnownFwVersionStr

    val effectiveGotchaExpression: GotchaExpression
        get() = if (connectionState == ConnectionState.CONNECTED && deviceStatus != null) {
            deviceStatus.activeGotchaExpression
        } else {
            GotchaExpression.fromId(persisted.gotchaExprId)
        }

    val effectiveGotchaShader: GotchaShader
        get() = if (connectionState == ConnectionState.CONNECTED && deviceStatus != null) {
            deviceStatus.activeGotchaShader
        } else {
            GotchaShader.fromCode(persisted.gotchaShaderCode)
        }

    val effectiveGotchaPack: GotchaPack
        get() = if (connectionState == ConnectionState.CONNECTED && deviceStatus != null) {
            deviceStatus.activeGotchaPack
        } else {
            GotchaPack.fromId(persisted.gotchaPackId)
        }
}

/**
 * Central coordinator bridging persisted state, real (or debug-only simulated) BLE transport,
 * SeparationMonitor, Pairing, and OTA flows.
 */
class LilBeanCoordinator(
    private val context: Context,
    private val clock: Clock = SystemClockSource,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store = AppStateStore(context)

    private var transport: LilBeanTransport = TransportFactory.createRealTransport(context)
    private var transportCollectJob: Job? = null
    private var heartbeatCollectJob: Job? = null
    private var emergencyCollectJob: Job? = null
    private var activeScanCallback: ScanCallback? = null
    private var otaJob: Job? = null

    private val monitor: SeparationMonitor
    private var lastHeartbeatSentAtMs: Long = 0L

    private val _uiState: MutableStateFlow<AppUiState>

    init {
        val initialPersisted = store.load()
        monitor = SeparationMonitor(clock, store.toMonitorState(initialPersisted))
        // If previous debug session existed in debug build, keep clean real transport on cold start unless user picks debug
        val cleanPersisted = if (initialPersisted.isSimulatedDebug) {
            initialPersisted.copy(
                pairedDeviceAddress = null,
                pairedDeviceName = null,
                isSimulatedDebug = false,
            ).also { store.save(it) }
        } else {
            initialPersisted
        }
        _uiState = MutableStateFlow(
            AppUiState(
                persisted = cleanPersisted,
                permissions = computePermissionStatus(),
            ),
        )
        attachTransportCollector(transport)
        refreshPreflight()
    }

    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    fun persistedSnapshot(): PersistedAppState = _uiState.value.persisted

    fun refreshDiagnostics() {
        _uiState.value = _uiState.value.copy(permissions = computePermissionStatus())
        refreshPreflight()
    }

    private fun computePermissionStatus(): PermissionStatus {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        val scanGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
        val connectGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val notifDiag = NotificationHelper.getDiagnostics(context)
        val animatorScale = try {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f)
        } catch (_: Exception) {
            1.0f
        }
        return PermissionStatus(
            bluetoothSupported = adapter != null,
            bluetoothEnabled = try { adapter?.isEnabled == true } catch (_: SecurityException) { false },
            scanGranted = scanGranted,
            connectGranted = connectGranted,
            notificationsGranted = notifDiag.postNotificationsGranted,
            notificationsAppEnabled = notifDiag.appNotificationsEnabled,
            alertsChannelEnabled = notifDiag.alertsChannelEnabled,
            systemAnimatorScaleZero = animatorScale == 0f,
        )
    }

    private fun attachTransportCollector(activeTransport: LilBeanTransport) {
        transportCollectJob?.cancel()
        heartbeatCollectJob?.cancel()
        emergencyCollectJob?.cancel()
        heartbeatCollectJob = scope.launch {
            activeTransport.heartbeatReturnEvents.collect {
                if (_uiState.value.persisted.featureToggles.heartbeatSync) {
                    NotificationHelper.showHeartbeatReturnAlert(context)
                    _uiState.value = _uiState.value.copy(
                        actionBannerMessage = "Tatai sent you a heartbeat back! 💕",
                    )
                }
            }
        }
        emergencyCollectJob = scope.launch {
            activeTransport.emergencySosEvents.collect { triggerType ->
                if (!_uiState.value.persisted.featureToggles.emergencySos || _uiState.value.isSimulatedDebug) return@collect
                EmergencySosManager.dispatchEmergency(context, triggerType)
                _uiState.value = _uiState.value.copy(
                    actionBannerMessage = "🚨 EMERGENCY SOS DISPATCHED TO CONTACT!",
                )
            }
        }
        transportCollectJob = scope.launch {
            var wasAuthenticated = false
            activeTransport.snapshot.collect { snap ->
                val cur = _uiState.value
                var persisted = cur.persisted

                val isAuthConnected = snap.connectionState == ConnectionState.CONNECTED &&
                    snap.deviceStatus?.linkAuthState == LinkAuthState.BONDED_OWNER_AUTH

                if (isAuthConnected && !wasAuthenticated) {
                    scope.launch {
                        activeTransport.sendFeatureFlags(_uiState.value.persisted.featureToggles.toBitmask())
                    }
                }
                wasAuthenticated = isAuthConnected
                if (isAuthConnected) {
                    val info = snap.deviceInfo
                    val status = snap.deviceStatus
                    persisted = persisted.copy(
                        lastKnownFwVersionStr = info?.fwVersionStr ?: persisted.lastKnownFwVersionStr,
                        lastKnownFwVersionCode = info?.fwVersionCode ?: persisted.lastKnownFwVersionCode,
                        lastKnownBatteryState = status?.batteryState ?: persisted.lastKnownBatteryState,
                        lastKnownBatteryMv = status?.batteryMv ?: persisted.lastKnownBatteryMv,
                        lastConnectedEpochMs = clock.currentTimeMillis(),
                        gotchaExprId = status?.activeExprId ?: persisted.gotchaExprId,
                        gotchaShaderCode = status?.activeShaderMode ?: persisted.gotchaShaderCode,
                        gotchaPackId = status?.activePackId ?: persisted.gotchaPackId,
                    )
                    // Send heartbeat ack periodically (at least every 20s when authenticated)
                    val now = clock.elapsedRealtimeMillis()
                    if (now - lastHeartbeatSentAtMs >= 20_000L) {
                        lastHeartbeatSentAtMs = now
                        scope.launch {
                            val tzMin = TimeZone.getDefault().getOffset(clock.currentTimeMillis()) / 60_000
                            activeTransport.sendHeartbeatAck(clock.currentTimeMillis() / 1000L, tzMin)
                        }
                    }
                }

                val action = monitor.onLinkStateChanged(
                    connectionState = snap.connectionState,
                    linkAuthState = snap.deviceStatus?.linkAuthState ?: LinkAuthState.UNAUTHENTICATED,
                )
                handleMonitorAction(action, persisted)

                _uiState.value = _uiState.value.copy(
                    connectionState = snap.connectionState,
                    deviceInfo = snap.deviceInfo,
                    deviceStatus = snap.deviceStatus,
                    negotiatedMtu = snap.negotiatedMtu,
                    isSimulatedDebug = snap.isSimulated,
                )
                refreshPreflight()
            }
        }
    }

    private fun handleMonitorAction(action: MonitorAction, basePersisted: PersistedAppState) {
        val mState = monitor.state
        val updatedPersisted = basePersisted.copy(
            pauseUntilEpochMs = mState.pauseUntilEpochMs,
            disconnectedSinceElapsedMs = mState.disconnectedSinceElapsedMs,
            outageAlertIssued = mState.outageAlertIssued,
            expectedOtaRebootUntilElapsedMs = mState.expectedOtaRebootUntilElapsedMs,
        )
        store.save(updatedPersisted)
        _uiState.value = _uiState.value.copy(persisted = updatedPersisted)
        com.lilbean.keychain.ui.widget.LilBeanAppWidgetProvider.updateAllWidgets(context)

        when (action) {
            MonitorAction.SHOW_SEPARATION_ALERT -> {
                if (updatedPersisted.featureToggles.separationAlert) {
                    NotificationHelper.showSeparationAlert(
                        context = context,
                        deviceName = updatedPersisted.pairedDeviceName ?: "Lil Bean",
                    )
                }
            }
            MonitorAction.CLEAR_SEPARATION_ALERT -> {
                NotificationHelper.clearSeparationAlert(context)
            }
            MonitorAction.NONE -> Unit
        }
    }

    fun tickMonitor() {
        val action = monitor.evaluateTick()
        handleMonitorAction(action, _uiState.value.persisted)
    }

    /**
     * Reopening the app calls this; it NEVER restarts an active BLE session unnecessarily.
     */
    fun ensureSessionActiveIfPaired() {
        refreshDiagnostics()
        val persisted = _uiState.value.persisted
        if (!persisted.isPaired) return
        if (!persisted.isSimulatedDebug && (!_uiState.value.permissions.connectGranted || !_uiState.value.permissions.bluetoothEnabled)) return
        val addr = persisted.pairedDeviceAddress ?: return

        if (!persisted.isSimulatedDebug) {
            LilBeanForegroundService.startIfPaired(context, isPaired = true)
        }

        val currentConn = _uiState.value.connectionState
        if (currentConn == ConnectionState.CONNECTED || currentConn == ConnectionState.RECONNECTING) {
            return
        }
        scope.launch {
            transport.connect(addr, waitForBond = false)
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        refreshDiagnostics()
        val perms = _uiState.value.permissions
        if (!perms.bluetoothEnabled) {
            _uiState.value = _uiState.value.copy(
                pairingErrorMessage = "Bluetooth is off. Turn on Bluetooth to scan for Lil Bean.",
            )
            return
        }
        if (!perms.scanGranted || !perms.connectGranted) {
            _uiState.value = _uiState.value.copy(
                pairingErrorMessage = "Bluetooth Scan and Connect permissions are required.",
            )
            return
        }
        val scanner = context.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner
        if (scanner == null) {
            _uiState.value = _uiState.value.copy(pairingErrorMessage = "BLE scanner unavailable on this phone.")
            return
        }

        stopScan()
        _uiState.value = _uiState.value.copy(
            isScanning = true,
            scannedDevices = emptyList(),
            pairingErrorMessage = null,
            pairingStatusMessage = "Tap Lil Bean 4 times rapidly (within 1.8s) to open its pairing window.",
        )

        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(ProtocolConstants.SERVICE_UUID))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val addr = result.device?.address ?: return
                val name = try {
                    result.device.name ?: result.scanRecord?.deviceName ?: "Lil Bean"
                } catch (_: SecurityException) {
                    "Lil Bean"
                }
                val currentList = _uiState.value.scannedDevices.toMutableList()
                val idx = currentList.indexOfFirst { it.address.equals(addr, ignoreCase = true) }
                val item = ScannedBeanDevice(address = addr, name = name, rssi = result.rssi)
                if (idx >= 0) currentList[idx] = item else currentList.add(item)
                _uiState.value = _uiState.value.copy(scannedDevices = currentList.sortedByDescending { it.rssi })

                // Discovery advertisements are unauthenticated; never dispatch SOS from them.

            }

            override fun onScanFailed(errorCode: Int) {
                _uiState.value = _uiState.value.copy(
                    isScanning = false,
                    pairingErrorMessage = "BLE scan failed (code $errorCode).",
                )
            }
        }
        activeScanCallback = callback
        try {
            scanner.startScan(listOf(filter), settings, callback)
        } catch (se: SecurityException) {
            _uiState.value = _uiState.value.copy(
                isScanning = false,
                pairingErrorMessage = "Bluetooth Scan permission denied.",
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        val cb = activeScanCallback ?: return
        activeScanCallback = null
        val scanner = context.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner
        try {
            scanner?.stopScan(cb)
        } catch (_: Exception) {
        }
        _uiState.value = _uiState.value.copy(isScanning = false)
    }

    fun requestCompanionAssociation(
        onIntentSender: (IntentSender) -> Unit,
        onError: (String) -> Unit,
    ) {
        val cdm = context.getSystemService(CompanionDeviceManager::class.java)
        if (cdm == null) {
            onError("CompanionDeviceManager is not available on this device.")
            return
        }
        val leFilter = BluetoothLeDeviceFilter.Builder()
            .setScanFilter(
                ScanFilter.Builder()
                    .setServiceUuid(ParcelUuid(ProtocolConstants.SERVICE_UUID))
                    .build(),
            )
            .build()
        val request = AssociationRequest.Builder()
            .addDeviceFilter(leFilter)
            .setSingleDevice(false)
            .build()

        val callback = object : CompanionDeviceManager.Callback() {
            override fun onAssociationPending(intentSender: IntentSender) {
                onIntentSender(intentSender)
            }

            @Deprecated("Deprecated in API 33")
            override fun onDeviceFound(chooserLauncher: IntentSender) {
                onIntentSender(chooserLauncher)
            }

            override fun onAssociationCreated(associationInfo: AssociationInfo) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val mac = associationInfo.deviceMacAddress?.toString()
                    val label = associationInfo.displayName?.toString() ?: "Lil Bean"
                    if (!mac.isNullOrBlank()) {
                        pairDevice(mac, label)
                    }
                }
            }

            override fun onFailure(error: CharSequence?) {
                onError(error?.toString() ?: "Companion pairing cancelled.")
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val executor: Executor = ContextCompat.getMainExecutor(context)
                cdm.associate(request, executor, callback)
            } else {
                @Suppress("DEPRECATION")
                cdm.associate(request, callback, null)
            }
        } catch (e: Exception) {
            onError(e.message ?: "Could not launch CompanionDeviceManager")
        }
    }

    fun pairDevice(address: String, displayName: String) {
        stopScan()
        if (_uiState.value.pairingInProgress) return
        scope.launch {
            // Switch back to real BLE transport for normal pairing flow
            if (_uiState.value.isSimulatedDebug) {
                transport.close()
                transport = TransportFactory.createRealTransport(context)
                attachTransportCollector(transport)
            }

            _uiState.value = _uiState.value.copy(
                pairingInProgress = true,
                pairingErrorMessage = null,
                pairingStatusMessage = "Connecting & verifying 6-digit passkey bond with $displayName...",
            )

            val res = transport.connect(address, waitForBond = true)
            if (res.isFailure) {
                _uiState.value = _uiState.value.copy(
                    pairingInProgress = false,
                    pairingStatusMessage = null,
                    pairingErrorMessage = res.exceptionOrNull()?.message
                        ?: "Pairing failed. Make sure Lil Bean is in its 60s pairing window (4 rapid taps).",
                )
                return@launch
            }

            val snap = transport.snapshot.value
            val info = snap.deviceInfo
            val status = snap.deviceStatus
            if (info == null || status == null || status.linkAuthState != LinkAuthState.BONDED_OWNER_AUTH) {
                transport.disconnect()
                _uiState.value = _uiState.value.copy(
                    pairingInProgress = false,
                    pairingStatusMessage = null,
                    pairingErrorMessage = "Identity & owner authentication failed after bonding.",
                )
                return@launch
            }

            // Send initial authenticated heartbeat and sync feature flags
            val tzMin = TimeZone.getDefault().getOffset(clock.currentTimeMillis()) / 60_000
            transport.sendHeartbeatAck(clock.currentTimeMillis() / 1000L, tzMin)
            transport.sendFeatureFlags(_uiState.value.persisted.featureToggles.toBitmask())

            monitor.setPaired(true)
            val persisted = _uiState.value.persisted.copy(
                pairedDeviceAddress = address,
                pairedDeviceName = displayName,
                lastKnownFwVersionStr = info.fwVersionStr,
                lastKnownFwVersionCode = info.fwVersionCode,
                lastKnownBatteryState = status.batteryState,
                lastKnownBatteryMv = status.batteryMv,
                lastConnectedEpochMs = clock.currentTimeMillis(),
                outageAlertIssued = false,
                disconnectedSinceElapsedMs = null,
                isSimulatedDebug = false,
            )
            store.save(persisted)
            _uiState.value = _uiState.value.copy(
                persisted = persisted,
                pairingInProgress = false,
                pairingStatusMessage = null,
                pairingErrorMessage = null,
                actionBannerMessage = "Paired and verified $displayName!",
            )
            LilBeanForegroundService.startIfPaired(context, isPaired = true)
        }
    }

    /**
     * Debug-only entry point: attaches FakeLilBeanTransport ONLY when debug build supplies it.
     * Unreachable from normal pairing flow and always visibly badged in debug builds.
     */
    fun enableSimulatedDebugTransport() {
        val sim = TransportFactory.createDebugSimulatedTransportOrNull(context) ?: return
        scope.launch {
            transport.close()
            transport = sim
            attachTransportCollector(sim)
            sim.connect("DE:BU:G0:00:00:01", waitForBond = false)
            monitor.setPaired(true)
            val snap = sim.snapshot.value
            val persisted = _uiState.value.persisted.copy(
                pairedDeviceAddress = "DE:BU:G0:00:00:01",
                pairedDeviceName = "Lil Bean",
                lastKnownFwVersionStr = snap.deviceInfo?.fwVersionStr ?: "1.0.0",
                lastKnownFwVersionCode = snap.deviceInfo?.fwVersionCode ?: 10000L,
                lastKnownBatteryState = snap.deviceStatus?.batteryState ?: BatteryState.OK,
                lastKnownBatteryMv = snap.deviceStatus?.batteryMv ?: 4080,
                lastConnectedEpochMs = clock.currentTimeMillis(),
                isSimulatedDebug = true,
            )
            store.save(persisted)
            _uiState.value = _uiState.value.copy(
                persisted = persisted,
                isSimulatedDebug = true,
                actionBannerMessage = DebugTransportProvider.simulatedBannerMessage(),
            )
        }
    }

    fun sendPingFind() {
        scope.launch {
            val res = transport.sendPingFind()
            _uiState.value = _uiState.value.copy(
                actionBannerMessage = if (res.isSuccess) {
                    "Sent Ping! Lil Bean is pulsing \"Here! <3\""
                } else {
                    "Ping failed: ${res.exceptionOrNull()?.message}"
                },
            )
        }
    }

    fun sendHeartbeat() {
        scope.launch {
            val res = transport.sendHeartbeat()
            _uiState.value = _uiState.value.copy(
                actionBannerMessage = if (res.isSuccess) {
                    "Heartbeat sent! Lil Bean is blushing with floating hearts 💕"
                } else {
                    "Heartbeat failed: ${res.exceptionOrNull()?.message}"
                },
            )
        }
    }

    fun sendSetLoveNote(noteIdx: Int, text: String) {
        scope.launch {
            val res = transport.sendSetLoveNote(noteIdx, text)
            if (res.isSuccess) {
                val updated = _uiState.value.persisted.copy(
                    lastLoveNotePreview = text.trim(),
                    lastLoveNoteSlot = noteIdx,
                )
                store.save(updated)
                _uiState.value = _uiState.value.copy(persisted = updated)
                com.lilbean.keychain.ui.widget.LilBeanAppWidgetProvider.updateAllWidgets(context)
            }
            _uiState.value = _uiState.value.copy(
                actionBannerMessage = if (res.isSuccess) {
                    "Love Note #${noteIdx + 1} synced to Lil Bean ✨"
                } else {
                    "Failed to save Love Note: ${res.exceptionOrNull()?.message}"
                },
            )
        }
    }

    fun sendSetDecision(choices: List<String>) {
        scope.launch {
            val res = transport.sendSetDecision(choices)
            _uiState.value = _uiState.value.copy(
                actionBannerMessage = if (res.isSuccess) {
                    "Decision Maker choices updated (${choices.size} options) 🎲"
                } else {
                    "Failed to update choices: ${res.exceptionOrNull()?.message}"
                },
            )
        }
    }

    fun sendNightlight(enabled: Boolean) {
        scope.launch {
            val res = transport.sendNightlight(enabled)
            _uiState.value = _uiState.value.copy(
                actionBannerMessage = if (res.isSuccess) {
                    if (enabled) "Nightlight ON! 100% white OLED floodlight (22s auto-off) 🔦" else "Nightlight turned OFF"
                } else {
                    "Nightlight command failed: ${res.exceptionOrNull()?.message}"
                },
            )
        }
    }

    fun sendSetMood(mood: BeanMood) {
        scope.launch {
            val res = transport.sendSetMood(mood)
            _uiState.value = _uiState.value.copy(
                actionBannerMessage = if (res.isSuccess) {
                    "Lil Bean mood set to ${mood.label}"
                } else {
                    "Mood update failed: ${res.exceptionOrNull()?.message}"
                },
            )
        }
    }

    fun sendSetGotchaExpression(expr: GotchaExpression, liveOnly: Boolean = false) {
        if (!liveOnly) {
            val updated = _uiState.value.persisted.copy(gotchaExprId = expr.id)
            store.save(updated)
            _uiState.value = _uiState.value.copy(persisted = updated)
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        scope.launch {
            val res = transport.sendSetGotchaExpression(expr, liveOnly = liveOnly)
            if (!liveOnly) {
                _uiState.value = _uiState.value.copy(
                    actionBannerMessage = if (res.isSuccess) {
                        "Gotcha face synced: ${expr.fullName}"
                    } else {
                        "Expression sync failed: ${res.exceptionOrNull()?.message}"
                    },
                )
            }
        }
    }

    fun sendSetGotchaShader(shader: GotchaShader) {
        val updated = _uiState.value.persisted.copy(gotchaShaderCode = shader.code)
        store.save(updated)
        _uiState.value = _uiState.value.copy(persisted = updated)
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        scope.launch {
            val res = transport.sendSetShader(shader, liveOnly = false)
            _uiState.value = _uiState.value.copy(
                actionBannerMessage = if (res.isSuccess) {
                    "OLED shader set to ${shader.label}"
                } else {
                    "Shader update failed: ${res.exceptionOrNull()?.message}"
                },
            )
        }
    }

    fun sendSetGotchaPack(pack: GotchaPack) {
        val nextExpr = if (pack == GotchaPack.ALL) {
            GotchaExpression.fromId(_uiState.value.persisted.gotchaExprId)
        } else {
            pack.expressions.first()
        }
        val updated = _uiState.value.persisted.copy(
            gotchaPackId = pack.id,
            gotchaExprId = nextExpr.id,
        )
        store.save(updated)
        _uiState.value = _uiState.value.copy(persisted = updated)
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        scope.launch {
            val res = transport.sendSetPack(pack)
            _uiState.value = _uiState.value.copy(
                actionBannerMessage = if (res.isSuccess) {
                    "Personality Pack active: ${pack.label}"
                } else {
                    "Pack sync failed: ${res.exceptionOrNull()?.message}"
                },
            )
        }
    }

    fun sendSetGotchaCombo(combo: GotchaComboConfig, previewNow: Boolean, saveToNvs: Boolean) {
        if (saveToNvs) {
            val cur = _uiState.value.persisted
            val updated = if (combo.slot == 0) {
                cur.copy(heartbeatComboSerialized = combo.serialize())
            } else {
                cur.copy(greetingComboSerialized = combo.serialize())
            }
            store.save(updated)
            _uiState.value = _uiState.value.copy(persisted = updated)
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) {
            if (saveToNvs) {
                _uiState.value = _uiState.value.copy(
                    actionBannerMessage = "Combo saved locally — will sync to Lil Bean when connected.",
                )
            }
            return
        }
        scope.launch {
            val res = transport.sendSetCombo(combo, previewNow = previewNow, saveToNvs = saveToNvs)
            if (saveToNvs || !res.isSuccess) {
                val slotName = if (combo.slot == 0) "Heartbeat Combo" else "Greeting Combo"
                _uiState.value = _uiState.value.copy(
                    actionBannerMessage = if (res.isSuccess) {
                        "$slotName saved to ESP32 NVS (${combo.steps.size} steps) ✦"
                    } else {
                        "$slotName sync failed: ${res.exceptionOrNull()?.message}"
                    },
                )
            }
        }
    }

    fun syncServerTrackerConfig(ssid: String, pass: String, host: String, port: Int, token: String) {
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) {
            _uiState.value = _uiState.value.copy(actionBannerMessage = "Connect to Lil Bean to sync Server Tracker.")
            return
        }
        scope.launch {
            val r1 = if (ssid.isNotBlank()) transport.sendSetWifiCreds(ssid.trim(), pass) else Result.success(Unit)
            val r2 = if (host.isNotBlank()) transport.sendSetServerTarget(0, host.trim(), port, token.trim()) else Result.success(Unit)
            _uiState.value = _uiState.value.copy(
                actionBannerMessage = if (r1.isSuccess && r2.isSuccess) {
                    "Server Tracker Wi-Fi & host synced to ESP32 NVS!"
                } else {
                    "Server Tracker sync failed."
                },
            )
        }
    }

    fun setServerMonitorEnabled(enable: Boolean) {
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        scope.launch {
            val res = transport.sendSetServerMonitor(enable)
            _uiState.value = _uiState.value.copy(
                actionBannerMessage = if (res.isSuccess) {
                    if (enable) "Server Tracker ON (On-Demand Wi-Fi)" else "Server Tracker OFF (Wi-Fi Sleep)"
                } else {
                    "Server Monitor toggle failed."
                },
            )
        }
    }

    fun streamVideoFrame(xbm1024: ByteArray) {
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        scope.launch {
            transport.sendVideoFrame(xbm1024)
        }
    }

    fun stopVideoStream() {
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        scope.launch {
            transport.sendClearVideoStream()
        }
    }

    fun setCustomFinderPhone(phone: String) {
        val cleanPhone = phone.trim()
        if (!cleanPhone.matches(Regex("[+]?[0-9][0-9 ()-]{2,17}"))) {
            _uiState.value = _uiState.value.copy(actionBannerMessage = "Enter a valid phone number (max 19 characters).")
            return
        }
        scope.launch {
            val res = transport.sendSetFinderPhone(cleanPhone)
            if (res.isSuccess) {
                val updated = _uiState.value.persisted.copy(customFinderPhone = cleanPhone)
                store.save(updated)
                _uiState.value = _uiState.value.copy(persisted = updated)
            }
            _uiState.value = _uiState.value.copy(actionBannerMessage = if (res.isSuccess) {
                "Emergency contact synced to Lil Bean ($cleanPhone)"
            } else {
                "Contact was not saved. Connect to Lil Bean and retry."
            })
        }
    }

    fun pauseAlertsForMinutes(minutes: Long) {
        val until = clock.currentTimeMillis() + minutes * 60_000L
        monitor.pauseAlertsUntil(until)
        NotificationHelper.clearSeparationAlert(context)
        handleMonitorAction(MonitorAction.NONE, _uiState.value.persisted)
    }

    fun pauseAlertsUntilResumed() {
        monitor.pauseAlertsIndefinitely()
        NotificationHelper.clearSeparationAlert(context)
        handleMonitorAction(MonitorAction.NONE, _uiState.value.persisted)
    }

    fun resumeAlerts() {
        val action = monitor.resumeAlerts()
        handleMonitorAction(action, _uiState.value.persisted)
    }

    fun triggerTestAlert() {
        val ok = NotificationHelper.showTestAlert(context)
        _uiState.value = _uiState.value.copy(
            actionBannerMessage = if (ok) {
                "Test separation alert notification sent."
            } else {
                "Cannot post test alert: Notification permission is denied."
            },
        )
    }

    fun setReducedMotionOverride(enabled: Boolean) {
        val updated = _uiState.value.persisted.copy(reducedMotionOverride = enabled)
        store.save(updated)
        _uiState.value = _uiState.value.copy(persisted = updated)
    }

    fun setObsidianSkin(enabled: Boolean) {
        val updated = _uiState.value.persisted.copy(obsidianNightSkin = enabled)
        store.save(updated)
        _uiState.value = _uiState.value.copy(persisted = updated)
        com.lilbean.keychain.ui.widget.LilBeanAppWidgetProvider.updateAllWidgets(context)
    }

    fun setFeatureEnabled(featureKey: String, enabled: Boolean) {
        val current = _uiState.value.persisted
        val curToggles = current.featureToggles
        val newToggles = when (featureKey) {
            "heartbeatSync" -> curToggles.copy(heartbeatSync = enabled)
            "tamagotchiCare" -> curToggles.copy(tamagotchiCare = enabled)
            "micBlowPet" -> curToggles.copy(micBlowPet = enabled)
            "loveNotes" -> curToggles.copy(loveNotes = enabled)
            "decisionMaker" -> curToggles.copy(decisionMaker = enabled)
            "nightlight" -> curToggles.copy(nightlight = enabled)
            "ambientSleep" -> curToggles.copy(ambientSleep = enabled)
            "emergencySos" -> curToggles.copy(emergencySos = enabled)
            "separationAlert" -> curToggles.copy(separationAlert = enabled)
            else -> curToggles
        }
        val updated = current.copy(featureToggles = newToggles)
        store.save(updated)
        _uiState.value = _uiState.value.copy(persisted = updated)

        val bitmask = newToggles.toBitmask()
        scope.launch {
            if (_uiState.value.connectionState == ConnectionState.CONNECTED) {
                transport.sendFeatureFlags(bitmask)
            }
        }

        if (featureKey == "separationAlert" && !enabled) {
            NotificationHelper.clearSeparationAlert(context)
        }
    }

    fun forgetDevice() {
        scope.launch {
            if (_uiState.value.connectionState == ConnectionState.CONNECTED) {
                transport.sendUnpairOwner()
            } else {
                transport.disconnect()
            }
            if (_uiState.value.isSimulatedDebug) {
                transport.close()
                transport = TransportFactory.createRealTransport(context)
                attachTransportCollector(transport)
            }
            val action = monitor.setPaired(false)
            handleMonitorAction(action, _uiState.value.persisted)
            NotificationHelper.clearSeparationAlert(context)
            LilBeanForegroundService.stop(context)

            val cleared = PersistedAppState(
                reducedMotionOverride = _uiState.value.persisted.reducedMotionOverride,
                obsidianNightSkin = _uiState.value.persisted.obsidianNightSkin,
            )
            store.save(cleared)
            _uiState.value = _uiState.value.copy(
                persisted = cleared,
                connectionState = ConnectionState.DISCONNECTED,
                deviceInfo = null,
                deviceStatus = null,
                selectedBundle = null,
                bundleFileName = null,
                bundleError = null,
                preflightReport = null,
                otaProgress = OtaProgress(),
                isSimulatedDebug = false,
                actionBannerMessage = "Lil Bean forgotten from this phone.",
            )
        }
    }

    fun loadLboBundle(uri: Uri, displayName: String?) {
        scope.launch(Dispatchers.IO) {
            val bytes = try {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    selectedBundle = null,
                    bundleFileName = displayName,
                    bundleError = "Could not read selected file: ${e.message}",
                    preflightReport = null,
                )
                return@launch
            }
            if (bytes == null) {
                _uiState.value = _uiState.value.copy(
                    selectedBundle = null,
                    bundleFileName = displayName,
                    bundleError = "Selected file is empty or unreadable.",
                    preflightReport = null,
                )
                return@launch
            }
            when (val parsed = LboBundleParser.parseAndVerify(bytes)) {
                is LboParseResult.Invalid -> {
                    _uiState.value = _uiState.value.copy(
                        selectedBundle = null,
                        bundleFileName = displayName,
                        bundleError = parsed.reason,
                        preflightReport = null,
                    )
                }
                is LboParseResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        selectedBundle = parsed.bundle,
                        bundleFileName = displayName ?: "firmware.lbo",
                        bundleError = null,
                        otaProgress = OtaProgress(),
                    )
                    refreshPreflight()
                }
            }
        }
    }

    fun refreshPreflight() {
        val cur = _uiState.value
        val bundle = cur.selectedBundle
        val report = if (bundle != null) {
            OtaPreflight.evaluate(
                bundle = bundle,
                connectionState = cur.connectionState,
                deviceInfo = cur.deviceInfo,
                deviceStatus = cur.deviceStatus,
                negotiatedMtu = cur.negotiatedMtu,
            )
        } else {
            null
        }
        _uiState.value = cur.copy(preflightReport = report)
    }

    fun startFirmwareUpdate() {
        val cur = _uiState.value
        val bundle = cur.selectedBundle ?: return
        val preflight = OtaPreflight.evaluate(
            bundle = bundle,
            connectionState = cur.connectionState,
            deviceInfo = cur.deviceInfo,
            deviceStatus = cur.deviceStatus,
            negotiatedMtu = cur.negotiatedMtu,
        )
        if (!preflight.allPassed) {
            _uiState.value = cur.copy(
                preflightReport = preflight,
                otaProgress = OtaProgress(
                    phase = OtaPhase.FAILED,
                    detail = preflight.blockers.firstOrNull()?.detail ?: "Preflight checks failed",
                ),
            )
            return
        }
        if (otaJob?.isActive == true) return

        otaJob = scope.launch {
            val result = transport.runOtaUpdate(
                bundle = bundle,
                onRebootStarted = {
                    monitor.beginOtaRebootSuppression()
                    handleMonitorAction(MonitorAction.NONE, _uiState.value.persisted)
                },
                onProgress = { progress ->
                    _uiState.value = _uiState.value.copy(otaProgress = progress)
                },
            )
            when (result) {
                is OtaSessionResult.Confirmed -> {
                    val updated = _uiState.value.persisted.copy(
                        lastKnownFwVersionStr = result.deviceInfo.fwVersionStr,
                        lastKnownFwVersionCode = result.deviceInfo.fwVersionCode,
                    )
                    store.save(updated)
                    _uiState.value = _uiState.value.copy(
                        persisted = updated,
                        deviceInfo = result.deviceInfo,
                    )
                    refreshPreflight()
                }
                is OtaSessionResult.Failed -> {
                    _uiState.value = _uiState.value.copy(
                        otaProgress = OtaProgress(
                            phase = OtaPhase.FAILED,
                            detail = result.message,
                            errorCode = result.errorCode,
                        ),
                    )
                }
            }
        }
    }

    fun cancelFirmwareUpdate() {
        scope.launch {
            transport.abortOta()
        }
    }

    fun resetFirmwareUpdateError() {
        _uiState.value = _uiState.value.copy(otaProgress = OtaProgress())
        refreshPreflight()
    }

    fun clearBanner() {
        _uiState.value = _uiState.value.copy(actionBannerMessage = null)
    }
}
