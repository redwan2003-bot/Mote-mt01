package com.lilbean.keychain.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.lilbean.keychain.core.model.BeanMood
import com.lilbean.keychain.core.model.ConnectionState
import com.lilbean.keychain.core.model.DeviceInfo
import com.lilbean.keychain.core.model.DeviceStatus
import com.lilbean.keychain.core.model.GotchaComboConfig
import com.lilbean.keychain.core.model.GotchaExpression
import com.lilbean.keychain.core.model.GotchaPack
import com.lilbean.keychain.core.model.GotchaShader
import com.lilbean.keychain.core.model.LinkAuthState
import com.lilbean.keychain.core.model.OtaAck
import com.lilbean.keychain.core.model.OtaErrorCode
import com.lilbean.keychain.core.model.OtaState
import com.lilbean.keychain.core.model.OwnerCtrlResponse
import com.lilbean.keychain.core.ota.ParsedLboBundle
import com.lilbean.keychain.core.protocol.ProtocolCodec
import com.lilbean.keychain.core.protocol.ProtocolConstants
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.security.SecureRandom
import java.util.UUID

/**
 * Real Android BLE GATT transport for Lil Bean v1 (Android 8.0-14, optimized for Android 13 Samsung One UI).
 * ConnectionState is driven strictly by live BluetoothGattCallback state + CHAR_STATUS authentication.
 */
class AndroidBleTransport(
    private val context: Context,
) : LilBeanTransport {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gattMutex = Mutex()
    private val random = SecureRandom()

    private val _snapshot = MutableStateFlow(
        TransportSnapshot(
            connectionState = ConnectionState.DISCONNECTED,
            isSimulated = false,
        ),
    )
    override val snapshot: StateFlow<TransportSnapshot> = _snapshot.asStateFlow()

    private val bluetoothAdapter: BluetoothAdapter?
        get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    @Volatile
    private var activeGatt: BluetoothGatt? = null

    @Volatile
    private var targetAddress: String? = null

    @Volatile
    private var shouldMaintainConnection: Boolean = false

    @Volatile
    private var waitForBondOnConnect: Boolean = false

    @Volatile
    private var otaInProgress: Boolean = false

    @Volatile
    private var abortOtaFlag: Boolean = false
    private var activeOtaSessionId: Long? = null

    private var reconnectJob: Job? = null
    private var connectAttemptCounter = 0

    // Serialized single-operation completions
    private var pendingRead: Pair<UUID, CompletableDeferred<Result<ByteArray>>>? = null
    private var pendingWrite: Pair<UUID, CompletableDeferred<Result<Unit>>>? = null
    private var pendingDescriptorWrite: CompletableDeferred<Result<Unit>>? = null
    private var pendingMtu: CompletableDeferred<Int>? = null
    private var pendingServices: CompletableDeferred<Int>? = null
    private var pendingBond: CompletableDeferred<Boolean>? = null
    private var pendingConnectReady: CompletableDeferred<Result<Unit>>? = null

    private val ownerCtrlIndications = Channel<OwnerCtrlResponse>(Channel.BUFFERED)
    private val otaAckChannel = Channel<OtaAck>(Channel.BUFFERED)
    private val _heartbeatReturnEvents = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val heartbeatReturnEvents: kotlinx.coroutines.flow.SharedFlow<Unit> = _heartbeatReturnEvents.asSharedFlow()
    private val _emergencySosEvents = kotlinx.coroutines.flow.MutableSharedFlow<Int>(extraBufferCapacity = 1)
    override val emergencySosEvents: kotlinx.coroutines.flow.SharedFlow<Int> = _emergencySosEvents.asSharedFlow()

    private val bondReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
            val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
            val addr = targetAddress
            if (device == null || addr == null || !device.address.equals(addr, ignoreCase = true)) return
            val bondState = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
            if (bondState == BluetoothDevice.BOND_BONDED) {
                pendingBond?.complete(true)
            } else if (bondState == BluetoothDevice.BOND_NONE) {
                pendingBond?.complete(false)
            }
        }
    }

    init {
        val filter = IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(bondReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(bondReceiver, filter)
        }
    }

    private fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun connect(address: String, waitForBond: Boolean): Result<Unit> {
        if (!hasConnectPermission()) {
            val msg = "BLUETOOTH_CONNECT permission is required"
            _snapshot.value = _snapshot.value.copy(
                connectionState = ConnectionState.DISCONNECTED,
                lastError = msg,
            )
            return Result.failure(SecurityException(msg))
        }
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            val msg = "Bluetooth is turned off"
            _snapshot.value = _snapshot.value.copy(
                connectionState = ConnectionState.DISCONNECTED,
                lastError = msg,
            )
            return Result.failure(IllegalStateException(msg))
        }

        reconnectJob?.cancel()
        targetAddress = address
        shouldMaintainConnection = true
        waitForBondOnConnect = waitForBond
        connectAttemptCounter = 0

        return performConnectOnce(address, waitForBond)
    }

    @SuppressLint("MissingPermission")
    private suspend fun performConnectOnce(address: String, waitForBond: Boolean): Result<Unit> {
        if (!hasConnectPermission()) {
            return Result.failure(SecurityException("BLUETOOTH_CONNECT permission missing"))
        }
        val adapter = bluetoothAdapter ?: return Result.failure(IllegalStateException("No Bluetooth adapter"))
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("Bluetooth is turned off"))
        }

        closeCurrentGatt()
        _snapshot.value = _snapshot.value.copy(
            connectionState = ConnectionState.RECONNECTING,
            lastError = null,
        )

        val readyDeferred = CompletableDeferred<Result<Unit>>()
        pendingConnectReady = readyDeferred

        val device = try {
            adapter.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            pendingConnectReady = null
            _snapshot.value = _snapshot.value.copy(
                connectionState = ConnectionState.DISCONNECTED,
                lastError = "Invalid Bluetooth address",
            )
            return Result.failure(e)
        }

        val gatt = try {
            device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (se: SecurityException) {
            pendingConnectReady = null
            _snapshot.value = _snapshot.value.copy(
                connectionState = ConnectionState.DISCONNECTED,
                lastError = "Bluetooth permission denied",
            )
            return Result.failure(se)
        }

        if (gatt == null) {
            pendingConnectReady = null
            _snapshot.value = _snapshot.value.copy(
                connectionState = ConnectionState.DISCONNECTED,
                lastError = "Failed to open GATT connection",
            )
            return Result.failure(IllegalStateException("connectGatt returned null"))
        }
        activeGatt = gatt

        val result = withTimeoutOrNull(35_000L) { readyDeferred.await() }
        if (result == null) {
            pendingConnectReady = null
            if (!waitForBond) {
                scheduleReconnectIfNeeded()
            }
            return Result.failure(IllegalStateException("Timed out connecting to Lil Bean"))
        }
        return result
    }

    @SuppressLint("MissingPermission")
    override suspend fun disconnect() {
        shouldMaintainConnection = false
        reconnectJob?.cancel()
        targetAddress = null
        closeCurrentGatt()
        _snapshot.value = _snapshot.value.copy(
            connectionState = ConnectionState.DISCONNECTED,
        )
    }

    @SuppressLint("MissingPermission")
    private fun closeCurrentGatt() {
        val gatt = activeGatt
        activeGatt = null
        if (gatt != null && hasConnectPermission()) {
            try {
                gatt.disconnect()
                gatt.close()
            } catch (_: Exception) {
            }
        }
        failPendingGattOps("GATT closed")
    }

    private fun failPendingGattOps(reason: String) {
        val err = Result.failure<ByteArray>(IllegalStateException(reason))
        pendingRead?.second?.complete(err)
        pendingRead = null
        pendingWrite?.second?.complete(Result.failure(IllegalStateException(reason)))
        pendingWrite = null
        pendingDescriptorWrite?.complete(Result.failure(IllegalStateException(reason)))
        pendingDescriptorWrite = null
        pendingMtu?.complete(23)
        pendingMtu = null
        pendingServices?.complete(BluetoothGatt.GATT_FAILURE)
        pendingServices = null
    }

    private fun scheduleReconnectIfNeeded() {
        val addr = targetAddress ?: return
        if (!shouldMaintainConnection || otaInProgress) return
        if (reconnectJob?.isActive == true) return
        reconnectJob = scope.launch {
            while (shouldMaintainConnection && !otaInProgress) {
                val delayMs = when (connectAttemptCounter) {
                    0 -> 2_000L
                    1 -> 4_000L
                    2 -> 8_000L
                    else -> 15_000L
                }
                connectAttemptCounter++
                _snapshot.value = _snapshot.value.copy(connectionState = ConnectionState.RECONNECTING)
                delay(delayMs)
                if (!shouldMaintainConnection || otaInProgress) break
                val res = performConnectOnce(addr, waitForBond = false)
                if (res.isSuccess) {
                    connectAttemptCounter = 0
                    break
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun onGattConnectedSetup(gatt: BluetoothGatt, device: BluetoothDevice) {
        scope.launch {
            try {
                val mtuDeferred = CompletableDeferred<Int>()
                pendingMtu = mtuDeferred
                val mtuRequested = if (hasConnectPermission()) gatt.requestMtu(ProtocolConstants.REQUESTED_ATT_MTU) else false
                val mtu = if (mtuRequested) {
                    withTimeoutOrNull(4_000L) { mtuDeferred.await() } ?: 23
                } else {
                    23
                }
                pendingMtu = null
                _snapshot.value = _snapshot.value.copy(negotiatedMtu = mtu)

                val svcDeferred = CompletableDeferred<Int>()
                pendingServices = svcDeferred
                if (!hasConnectPermission() || !gatt.discoverServices()) {
                    pendingServices = null
                    completeConnectFailure("Failed to start GATT service discovery")
                    return@launch
                }
                val svcStatus = withTimeoutOrNull(8_000L) { svcDeferred.await() } ?: BluetoothGatt.GATT_FAILURE
                pendingServices = null
                if (svcStatus != BluetoothGatt.GATT_SUCCESS) {
                    completeConnectFailure("GATT service discovery failed ($svcStatus)")
                    return@launch
                }

                val service = gatt.getService(ProtocolConstants.SERVICE_UUID)
                if (service == null) {
                    completeConnectFailure("Lil Bean service UUID not found on device")
                    return@launch
                }

                // Bond if needed during pairing, or verify existing bond + encrypted/authenticated status
                if (device.bondState != BluetoothDevice.BOND_BONDED) {
                    if (waitForBondOnConnect) {
                        val bondDeferred = CompletableDeferred<Boolean>()
                        pendingBond = bondDeferred
                        val started = device.createBond()
                        if (!started) {
                            pendingBond = null
                            completeConnectFailure("Could not initiate Bluetooth bonding")
                            return@launch
                        }
                        val bonded = withTimeoutOrNull(30_000L) { bondDeferred.await() } ?: false
                        pendingBond = null
                        if (!bonded) {
                            completeConnectFailure("Bluetooth pairing/passkey was cancelled or timed out")
                            return@launch
                        }
                    } else {
                        completeConnectFailure("Device bond was removed; re-pair Lil Bean")
                        return@launch
                    }
                }

                // Enable notifications/indications on CHAR_STATUS, CHAR_OWNER_CTRL, CHAR_OTA_ACK
                enableNotifications(gatt, ProtocolConstants.CHAR_STATUS_UUID, indicate = false)
                enableNotifications(gatt, ProtocolConstants.CHAR_OWNER_CTRL_UUID, indicate = true)
                enableNotifications(gatt, ProtocolConstants.CHAR_OTA_ACK_UUID, indicate = false)

                val infoAndStatus = refreshInfoAndStatusInternal(gatt)
                if (infoAndStatus.isFailure) {
                    completeConnectFailure(infoAndStatus.exceptionOrNull()?.message ?: "Failed reading device info")
                    return@launch
                }

                val (info, status) = infoAndStatus.getOrThrow()
                if (status.linkAuthState != LinkAuthState.BONDED_OWNER_AUTH) {
                    completeConnectFailure(
                        "Device did not authenticate bonded owner (state=${status.linkAuthState.label})",
                    )
                    return@launch
                }

                _snapshot.value = _snapshot.value.copy(
                    connectionState = ConnectionState.CONNECTED,
                    deviceInfo = info,
                    deviceStatus = status,
                    lastError = null,
                )
                pendingConnectReady?.complete(Result.success(Unit))
                pendingConnectReady = null
            } catch (e: Exception) {
                completeConnectFailure(e.message ?: "BLE connection setup failed")
            }
        }
    }

    private fun completeConnectFailure(message: String) {
        _snapshot.value = _snapshot.value.copy(
            connectionState = if (shouldMaintainConnection && !waitForBondOnConnect) {
                ConnectionState.RECONNECTING
            } else {
                ConnectionState.DISCONNECTED
            },
            lastError = message,
        )
        pendingConnectReady?.complete(Result.failure(IllegalStateException(message)))
        pendingConnectReady = null
    }

    override suspend fun refreshInfoAndStatus(): Result<Pair<DeviceInfo, DeviceStatus>> {
        val gatt = activeGatt ?: return Result.failure(IllegalStateException("Not connected"))
        return refreshInfoAndStatusInternal(gatt)
    }

    private suspend fun refreshInfoAndStatusInternal(gatt: BluetoothGatt): Result<Pair<DeviceInfo, DeviceStatus>> {
        val infoBytes = readChar(gatt, ProtocolConstants.CHAR_DEVICE_INFO_UUID)
            .getOrElse { return Result.failure(it) }
        val statusBytes = readChar(gatt, ProtocolConstants.CHAR_STATUS_UUID)
            .getOrElse { return Result.failure(it) }
        val info = ProtocolCodec.decodeDeviceInfo(infoBytes)
        val status = ProtocolCodec.decodeStatus(statusBytes)
        _snapshot.value = _snapshot.value.copy(deviceInfo = info, deviceStatus = status)
        return Result.success(info to status)
    }

    override suspend fun sendHeartbeatAck(unixEpochSec: Long, tzOffsetMin: Int): Result<Unit> {
        val payload = ProtocolCodec.encodeHeartbeatAck(unixEpochSec, tzOffsetMin)
        return writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_HEARTBEAT_ACK, payload)
    }

    override suspend fun sendSetMood(mood: BeanMood): Result<Unit> {
        val payload = ProtocolCodec.encodeSetMood(mood)
        return writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_SET_MOOD, payload)
    }

    override suspend fun sendSetFinderPhone(phone: String): Result<Unit> {
        val payload = ProtocolCodec.encodeSetFinderPhone(phone)
        return writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_SET_FINDER_PHONE, payload)
    }

    override suspend fun sendPingFind(): Result<Unit> {
        val payload = ProtocolCodec.encodePingFind()
        return writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_PING_FIND, payload)
    }

    override suspend fun sendUnpairOwner(): Result<Unit> {
        val payload = ProtocolCodec.encodeUnpairOwner()
        val res = writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_UNPAIR_OWNER, payload)
        disconnect()
        return res
    }

    override suspend fun sendHeartbeat(): Result<Unit> {
        val payload = ProtocolCodec.encodeHeartbeatSend()
        return writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_HEARTBEAT_SEND, payload)
    }

    override suspend fun sendSetLoveNote(noteIdx: Int, text: String): Result<Unit> {
        val payload = ProtocolCodec.encodeSetLoveNote(noteIdx, text)
        return writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_SET_LOVE_NOTE, payload)
    }

    override suspend fun sendSetDecision(choices: List<String>): Result<Unit> {
        val payload = ProtocolCodec.encodeSetDecision(choices)
        return writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_SET_DECISION_ITEMS, payload)
    }

    override suspend fun sendNightlight(enabled: Boolean): Result<Unit> {
        val payload = ProtocolCodec.encodeNightlight(enabled)
        return writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_TRIGGER_NIGHTLIGHT, payload)
    }

    override suspend fun sendFeatureFlags(flags: Int): Result<Unit> {
        val payload = ProtocolCodec.encodeFeatureFlags(flags)
        return writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_SET_FEATURE_FLAGS, payload)
    }

    override suspend fun sendSetGotchaExpression(expr: GotchaExpression, liveOnly: Boolean): Result<Unit> {
        val payload = ProtocolCodec.encodeSetGotchaExpression(expr, liveOnly)
        return writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_SET_MOOD, payload)
    }

    override suspend fun sendSetShader(shader: GotchaShader, liveOnly: Boolean): Result<Unit> {
        val payload = ProtocolCodec.encodeSetShader(shader, liveOnly)
        return writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_SET_SHADER, payload)
    }

    override suspend fun sendSetPack(pack: GotchaPack): Result<Unit> {
        val payload = ProtocolCodec.encodeSetPack(pack)
        return writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_SET_PACK, payload)
    }

    override suspend fun sendSetCombo(
        combo: GotchaComboConfig,
        previewNow: Boolean,
        saveToNvs: Boolean,
    ): Result<Unit> {
        val payload = ProtocolCodec.encodeSetCombo(combo, previewNow = previewNow, saveToNvs = saveToNvs)
        return writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_SET_COMBO, payload)
    }

    override suspend fun sendSetWifiCreds(ssid: String, pass: String): Result<Unit> {
        val payload = ProtocolCodec.encodeSetWifiCreds(ssid, pass)
        return writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_SET_WIFI_CREDS, payload)
    }

    override suspend fun sendSetServerTarget(slot: Int, host: String, port: Int, token: String): Result<Unit> {
        val payload = ProtocolCodec.encodeSetServerTarget(slot, host, port, token)
        return writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_SET_SERVER_TARGET, payload)
    }

    override suspend fun sendSetServerMonitor(enable: Boolean): Result<Unit> {
        val payload = ProtocolCodec.encodeSetServerMonitor(enable)
        return writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_SET_SERVER_MONITOR, payload)
    }

    override suspend fun sendVideoFrame(xbm1024: ByteArray): Result<Unit> = ownerCommandMutex.withLock {
        val gatt = activeGatt ?: return@withLock Result.failure(IllegalStateException("Not connected"))
        val mtu = _snapshot.value.negotiatedMtu
        val maxPayload = (mtu - 12).coerceIn(64, 480)
        val chunks = ProtocolCodec.encodeVideoFrameChunks(xbm1024, maxPayloadBytes = maxPayload, noAck = true)
        for (pkt in chunks) {
            val res = writeChar(
                gatt = gatt,
                charUuid = ProtocolConstants.CHAR_OWNER_CTRL_UUID,
                payload = pkt,
                writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE,
            )
            if (res.isFailure) return@withLock res
        }
        Result.success(Unit)
    }

    override suspend fun sendClearVideoStream(): Result<Unit> {
        val payload = ProtocolCodec.encodeVideoClearStream(noAck = false)
        return writeOwnerCtrlAndAwaitAck(ProtocolConstants.OWNER_OP_VIDEO_FRAME, payload)
    }

    private val ownerCommandMutex = Mutex()

    private suspend fun writeOwnerCtrlAndAwaitAck(opcode: Int, payload: ByteArray): Result<Unit> = ownerCommandMutex.withLock {
        val gatt = activeGatt ?: return@withLock Result.failure(IllegalStateException("Not connected"))
        while (ownerCtrlIndications.tryReceive().isSuccess) {
            // Drain stale indications
        }
        val writeRes = writeChar(
            gatt = gatt,
            charUuid = ProtocolConstants.CHAR_OWNER_CTRL_UUID,
            payload = payload,
            writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
        )
        if (writeRes.isFailure) return@withLock writeRes

        val ind = withTimeoutOrNull(4_000L) { ownerCtrlIndications.receive() }
            ?: return@withLock Result.failure(IllegalStateException("Timed out waiting for CHAR_OWNER_CTRL indication"))
        return@withLock if (ind.opcode == opcode && ind.isOk) {
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("CHAR_OWNER_CTRL error status=${ind.status} for opcode=$opcode"))
        }
    }

    override suspend fun runOtaUpdate(
        bundle: ParsedLboBundle,
        onRebootStarted: () -> Unit,
        onProgress: (OtaProgress) -> Unit,
    ): OtaSessionResult {
        val gatt = activeGatt ?: return OtaSessionResult.Failed("Lil Bean is not connected")
        val addr = targetAddress ?: return OtaSessionResult.Failed("No paired device address")
        val mtu = _snapshot.value.negotiatedMtu
        if (mtu < ProtocolConstants.MIN_ATT_MTU) {
            return OtaSessionResult.Failed(
                "BLE MTU ($mtu) is below ${ProtocolConstants.MIN_ATT_MTU} bytes",
                OtaErrorCode.ERR_MTU_TOO_SMALL,
            )
        }

        otaInProgress = true
        abortOtaFlag = false
        val sessionId = (random.nextInt() and 0x7FFFFFFF).toLong().coerceAtLeast(1L)

        activeOtaSessionId = sessionId
        try {
            while (otaAckChannel.tryReceive().isSuccess) {
                // Drain old ACKs
            }

            val beginBytes = ProtocolCodec.encodeOtaBegin(
                sessionId = sessionId,
                hardwareId = bundle.hardwareId,
                targetFwVersionCode = bundle.fwVersionCode,
                imageSize = bundle.imageSize,
                imageSha256 = bundle.imageSha256,
                ecdsaSigRS = bundle.ecdsaSigRS,
            )
            writeChar(gatt, ProtocolConstants.CHAR_OTA_CTRL_UUID, beginBytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
                .getOrElse {
                    return OtaSessionResult.Failed(it.message ?: "Failed writing OTA_BEGIN")
                }

            onProgress(
                OtaProgress(
                    phase = OtaPhase.AWAITING_TOUCH_CONFIRM,
                    bytesAcknowledged = 0L,
                    totalBytes = bundle.imageSize,
                    detail = "Hold touch on Lil Bean for 1.5s to confirm update",
                ),
            )

            // Wait for AWAITING_TOUCH_CONFIRM -> RECEIVING (45s touch confirmation window)
            var currentAck = waitForOtaAck(sessionId, ProtocolConstants.OTA_TOUCH_CONFIRM_TIMEOUT_MS + 5_000L)
                ?: return OtaSessionResult.Failed(
                    "Timed out waiting for Lil Bean touch confirmation",
                    OtaErrorCode.ERR_TOUCH_TIMEOUT,
                )

            if (currentAck.otaState == OtaState.AWAITING_TOUCH_CONFIRM) {
                currentAck = waitForOtaAck(sessionId, ProtocolConstants.OTA_TOUCH_CONFIRM_TIMEOUT_MS + 5_000L)
                    ?: return OtaSessionResult.Failed(
                        "Touch confirmation timed out on Lil Bean",
                        OtaErrorCode.ERR_TOUCH_TIMEOUT,
                    )
            }

            if (currentAck.otaState == OtaState.ERROR || currentAck.errorCode != OtaErrorCode.OK) {
                return OtaSessionResult.Failed(currentAck.errorCode.message, currentAck.errorCode)
            }
            if (currentAck.otaState != OtaState.RECEIVING) {
                return OtaSessionResult.Failed("Unexpected OTA state ${currentAck.otaState}")
            }

            // Stream firmware chunks strictly paced by CHAR_OTA_ACK nextAcceptedOffset
            var offset = currentAck.nextAcceptedOffset
            while (offset < bundle.imageSize) {
                if (abortOtaFlag) {
                    writeChar(
                        gatt,
                        ProtocolConstants.CHAR_OTA_CTRL_UUID,
                        ProtocolCodec.encodeOtaAbort(sessionId),
                        BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
                    )
                    return OtaSessionResult.Failed("Update cancelled", OtaErrorCode.ERR_TOUCH_DENIED)
                }

                val maxChunk = ProtocolCodec.computeNegotiatedMaxChunkPayload(mtu, currentAck.maxChunkPayload)
                if (maxChunk <= 0) {
                    return OtaSessionResult.Failed("Negotiated MTU too small", OtaErrorCode.ERR_MTU_TOO_SMALL)
                }
                val chunkLen = minOf(maxChunk.toLong(), bundle.imageSize - offset).toInt()
                val packet = ProtocolCodec.encodeOtaDataPacket(
                    sessionId = sessionId,
                    offset = offset,
                    payload = bundle.firmwareBytes,
                    payloadOffset = offset.toInt(),
                    payloadLength = chunkLen,
                )

                writeChar(
                    gatt = gatt,
                    charUuid = ProtocolConstants.CHAR_OTA_DATA_UUID,
                    payload = packet,
                    writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
                ).getOrElse {
                    return OtaSessionResult.Failed("BLE write failed at offset $offset: ${it.message}")
                }

                val expectedNext = offset + chunkLen
                var ack = waitForOtaAck(sessionId, ProtocolConstants.OTA_RECEIVING_INACTIVITY_TIMEOUT_MS)
                    ?: return OtaSessionResult.Failed("Timed out waiting for chunk ACK at $offset")
                while (ack.otaState == OtaState.RECEIVING &&
                    ack.errorCode == OtaErrorCode.OK &&
                    ack.nextAcceptedOffset < expectedNext
                ) {
                    ack = waitForOtaAck(sessionId, ProtocolConstants.OTA_RECEIVING_INACTIVITY_TIMEOUT_MS)
                        ?: return OtaSessionResult.Failed("Timed out waiting for chunk ACK at $offset")
                }

                if (ack.otaState == OtaState.ERROR || ack.errorCode != OtaErrorCode.OK) {
                    return OtaSessionResult.Failed(ack.errorCode.message, ack.errorCode)
                }

                currentAck = ack
                offset = ack.nextAcceptedOffset
                onProgress(
                    OtaProgress(
                        phase = OtaPhase.TRANSFERRING,
                        bytesAcknowledged = offset.coerceAtMost(bundle.imageSize),
                        totalBytes = bundle.imageSize,
                        detail = "Transferring firmware",
                    ),
                )
            }

            // Send OTA_FINISH
            writeChar(
                gatt = gatt,
                charUuid = ProtocolConstants.CHAR_OTA_CTRL_UUID,
                payload = ProtocolCodec.encodeOtaFinish(sessionId, bundle.imageSize),
                writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
            ).getOrElse {
                return OtaSessionResult.Failed("Failed sending OTA_FINISH: ${it.message}")
            }

            onProgress(
                OtaProgress(
                    phase = OtaPhase.VERIFYING,
                    bytesAcknowledged = bundle.imageSize,
                    totalBytes = bundle.imageSize,
                    detail = "Lil Bean is verifying flash SHA-256 and signature...",
                ),
            )

            var rebootNotified = false
            while (!rebootNotified) {
                val ack = waitForOtaAck(sessionId, 25_000L) ?: break
                if (ack.otaState == OtaState.ERROR || ack.errorCode != OtaErrorCode.OK) {
                    return OtaSessionResult.Failed(ack.errorCode.message, ack.errorCode)
                }
                if (ack.otaState == OtaState.REBOOTING) {
                    rebootNotified = true
                }
            }

            onRebootStarted()
            onProgress(
                OtaProgress(
                    phase = OtaPhase.REBOOTING,
                    bytesAcknowledged = bundle.imageSize,
                    totalBytes = bundle.imageSize,
                    detail = "Lil Bean is rebooting into new firmware...",
                ),
            )

            // Wait briefly for rebooting link drop, then reconnect and verify actual CHAR_DEVICE_INFO
            delay(2_500L)
            onProgress(
                OtaProgress(
                    phase = OtaPhase.RECONNECTING,
                    bytesAcknowledged = bundle.imageSize,
                    totalBytes = bundle.imageSize,
                    detail = "Reconnecting to verify updated version...",
                ),
            )

            val deadlineMs = System.currentTimeMillis() + ProtocolConstants.OTA_REBOOT_SUPPRESSION_WINDOW_MS
            var confirmedInfo: DeviceInfo? = null
            while (System.currentTimeMillis() < deadlineMs) {
                val res = performConnectOnce(addr, waitForBond = false)
                if (res.isSuccess) {
                    val refreshed = refreshInfoAndStatus()
                    if (refreshed.isSuccess) {
                        val (info, _) = refreshed.getOrThrow()
                        if (info.fwVersionCode == bundle.fwVersionCode) {
                            confirmedInfo = info
                            break
                        } else {
                            return OtaSessionResult.Failed(
                                "Device booted version ${info.fwVersionStr} (${info.fwVersionCode}) instead of ${bundle.metadata.version} (${bundle.fwVersionCode}); rollback may have occurred",
                            )
                        }
                    }
                }
                delay(2_500L)
            }

            return if (confirmedInfo != null) {
                onProgress(
                    OtaProgress(
                        phase = OtaPhase.CONFIRMED,
                        bytesAcknowledged = bundle.imageSize,
                        totalBytes = bundle.imageSize,
                        detail = "Confirmed running ${confirmedInfo.fwVersionStr}",
                        confirmedVersion = confirmedInfo.fwVersionStr,
                    ),
                )
                OtaSessionResult.Confirmed(confirmedInfo)
            } else {
                OtaSessionResult.Failed("Did not reconnect within 60s to confirm firmware version")
            }
        } finally {
            otaInProgress = false
            activeOtaSessionId = null
        }
    }

    private suspend fun waitForOtaAck(sessionId: Long, timeoutMs: Long): OtaAck? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0L) return null
            val ack = withTimeoutOrNull(remaining) { otaAckChannel.receive() } ?: return null
            if (ack.sessionId == sessionId || ack.sessionId == 0L) {
                return ack
            }
        }
    }

    override suspend fun abortOta() {
        abortOtaFlag = true
        val sessionId = activeOtaSessionId ?: return
        val gatt = activeGatt ?: return
        writeChar(gatt, ProtocolConstants.CHAR_OTA_CTRL_UUID,
            ProtocolCodec.encodeOtaAbort(sessionId), BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
        otaAckChannel.trySend(OtaAck(OtaState.ERROR, OtaErrorCode.ERR_TOUCH_DENIED, sessionId, 0L, 0))
    }

    @SuppressLint("MissingPermission")
    private suspend fun enableNotifications(
        gatt: BluetoothGatt,
        charUuid: UUID,
        indicate: Boolean,
    ): Result<Unit> = gattMutex.withLock {
        if (!hasConnectPermission()) return Result.failure(SecurityException("BLUETOOTH_CONNECT missing"))
        val service = gatt.getService(ProtocolConstants.SERVICE_UUID)
            ?: return Result.failure(IllegalStateException("Service missing"))
        val char = service.getCharacteristic(charUuid)
            ?: return Result.failure(IllegalStateException("Characteristic $charUuid missing"))
        gatt.setCharacteristicNotification(char, true)
        val cccd = char.getDescriptor(ProtocolConstants.CCCD_UUID) ?: return Result.success(Unit)
        val value = if (indicate) {
            BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
        } else {
            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        }
        val deferred = CompletableDeferred<Result<Unit>>()
        pendingDescriptorWrite = deferred
        val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(cccd, value) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            run {
                cccd.value = value
                gatt.writeDescriptor(cccd)
            }
        }
        if (!ok) {
            pendingDescriptorWrite = null
            return Result.failure(IllegalStateException("writeDescriptor failed for $charUuid"))
        }
        return withTimeoutOrNull(5_000L) { deferred.await() }
            ?: Result.failure(IllegalStateException("Descriptor write timeout for $charUuid"))
    }

    @SuppressLint("MissingPermission")
    private suspend fun readChar(gatt: BluetoothGatt, charUuid: UUID): Result<ByteArray> = gattMutex.withLock {
        if (!hasConnectPermission()) return Result.failure(SecurityException("BLUETOOTH_CONNECT missing"))
        val service = gatt.getService(ProtocolConstants.SERVICE_UUID)
            ?: return Result.failure(IllegalStateException("Service missing"))
        val char = service.getCharacteristic(charUuid)
            ?: return Result.failure(IllegalStateException("Characteristic $charUuid missing"))
        val deferred = CompletableDeferred<Result<ByteArray>>()
        pendingRead = charUuid to deferred
        if (!gatt.readCharacteristic(char)) {
            pendingRead = null
            return Result.failure(IllegalStateException("readCharacteristic returned false for $charUuid"))
        }
        return withTimeoutOrNull(6_000L) { deferred.await() }
            ?: Result.failure(IllegalStateException("Read timeout for $charUuid"))
    }

    @SuppressLint("MissingPermission")
    private suspend fun writeChar(
        gatt: BluetoothGatt,
        charUuid: UUID,
        payload: ByteArray,
        writeType: Int,
    ): Result<Unit> = gattMutex.withLock {
        if (!hasConnectPermission()) return Result.failure(SecurityException("BLUETOOTH_CONNECT missing"))
        val service = gatt.getService(ProtocolConstants.SERVICE_UUID)
            ?: return Result.failure(IllegalStateException("Service missing"))
        val char = service.getCharacteristic(charUuid)
            ?: return Result.failure(IllegalStateException("Characteristic $charUuid missing"))
        val deferred = CompletableDeferred<Result<Unit>>()
        pendingWrite = charUuid to deferred
        val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(char, payload, writeType) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            run {
                char.value = payload
                char.writeType = writeType
                gatt.writeCharacteristic(char)
            }
        }
        if (!started) {
            pendingWrite = null
            return Result.failure(IllegalStateException("writeCharacteristic returned false for $charUuid"))
        }
        return withTimeoutOrNull(8_000L) { deferred.await() }
            ?: Result.failure(IllegalStateException("Write timeout for $charUuid"))
    }

    private fun handleCharacteristicRead(uuid: UUID, value: ByteArray, status: Int) {
        val pending = pendingRead
        if (pending != null && pending.first == uuid) {
            pendingRead = null
            if (status == BluetoothGatt.GATT_SUCCESS) {
                pending.second.complete(Result.success(value))
            } else {
                pending.second.complete(Result.failure(IllegalStateException("GATT read failed ($status) for $uuid")))
            }
        }
    }

    private fun handleCharacteristicChanged(uuid: UUID, value: ByteArray) {
        try {
            when (uuid) {
                ProtocolConstants.CHAR_STATUS_UUID -> {
                    val decoded = ProtocolCodec.decodeStatus(value)
                    _snapshot.value = _snapshot.value.copy(deviceStatus = decoded)
                }
                ProtocolConstants.CHAR_OWNER_CTRL_UUID -> {
                    val resp = ProtocolCodec.decodeOwnerCtrlResponse(value)
                    if (resp.opcode == ProtocolConstants.OWNER_OP_HEARTBEAT_RETURN) {
                        _heartbeatReturnEvents.tryEmit(Unit)
                    } else if (resp.opcode == ProtocolConstants.OWNER_OP_EMERGENCY_SOS) {
                        val triggerType = if (value.size >= 2) value[1].toInt() and 0xFF else 1
                        _emergencySosEvents.tryEmit(triggerType)
                    } else {
                        ownerCtrlIndications.trySend(resp)
                    }
                }
                ProtocolConstants.CHAR_OTA_ACK_UUID -> {
                    val ack = ProtocolCodec.decodeOtaAck(value)
                    _snapshot.value = _snapshot.value.copy(otaAck = ack)
                    otaAckChannel.trySend(ack)
                }
            }
        } catch (_: Exception) {
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (gatt != activeGatt) return
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                onGattConnectedSetup(gatt, gatt.device)
            } else {
                failPendingGattOps("Disconnected (status=$status, state=$newState)")
                if (pendingConnectReady != null && !waitForBondOnConnect) {
                    completeConnectFailure("Disconnected during setup (status=$status)")
                } else {
                    _snapshot.value = _snapshot.value.copy(
                        connectionState = if (shouldMaintainConnection) ConnectionState.RECONNECTING else ConnectionState.DISCONNECTED,
                    )
                    if (!otaInProgress) {
                        scheduleReconnectIfNeeded()
                    }
                }
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            pendingMtu?.complete(if (status == BluetoothGatt.GATT_SUCCESS) mtu else 23)
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            pendingServices?.complete(status)
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            val d = pendingDescriptorWrite
            pendingDescriptorWrite = null
            if (status == BluetoothGatt.GATT_SUCCESS) {
                d?.complete(Result.success(Unit))
            } else {
                d?.complete(Result.failure(IllegalStateException("CCCD write failed ($status)")))
            }
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            val pending = pendingWrite
            if (pending != null && pending.first == characteristic.uuid) {
                pendingWrite = null
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    pending.second.complete(Result.success(Unit))
                } else {
                    pending.second.complete(Result.failure(IllegalStateException("GATT write failed ($status)")))
                }
            }
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int,
        ) {
            handleCharacteristicRead(characteristic.uuid, value, status)
        }

        @Deprecated("Deprecated in API 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                handleCharacteristicRead(characteristic.uuid, characteristic.value ?: ByteArray(0), status)
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            handleCharacteristicChanged(characteristic.uuid, value)
        }

        @Deprecated("Deprecated in API 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                handleCharacteristicChanged(characteristic.uuid, characteristic.value ?: ByteArray(0))
            }
        }
    }

    override fun close() {
        shouldMaintainConnection = false
        reconnectJob?.cancel()
        closeCurrentGatt()
        try {
            context.unregisterReceiver(bondReceiver)
        } catch (_: Exception) {
        }
        scope.cancel()
    }
}
