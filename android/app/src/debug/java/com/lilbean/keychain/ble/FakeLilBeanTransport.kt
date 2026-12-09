package com.lilbean.keychain.ble

import com.lilbean.keychain.core.model.BatteryState
import com.lilbean.keychain.core.model.BeanMood
import com.lilbean.keychain.core.model.ConnectionState
import com.lilbean.keychain.core.model.DeviceInfo
import com.lilbean.keychain.core.model.DeviceMode
import com.lilbean.keychain.core.model.DeviceStatus
import com.lilbean.keychain.core.model.GotchaComboConfig
import com.lilbean.keychain.core.model.GotchaExpression
import com.lilbean.keychain.core.model.GotchaPack
import com.lilbean.keychain.core.model.GotchaShader
import com.lilbean.keychain.core.model.LinkAuthState
import com.lilbean.keychain.core.model.OtaAck
import com.lilbean.keychain.core.model.OtaErrorCode
import com.lilbean.keychain.core.model.OtaState
import com.lilbean.keychain.core.ota.ParsedLboBundle
import com.lilbean.keychain.core.protocol.ProtocolCodec
import com.lilbean.keychain.core.protocol.ProtocolConstants
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom

/**
 * Debug-only protocol simulator. Never compiled into release APKs.
 */
class FakeLilBeanTransport : LilBeanTransport {
    private val random = SecureRandom()

    private var currentInfo = DeviceInfo(
        protocolVersion = ProtocolConstants.PROTOCOL_VERSION,
        hardwareId = ProtocolConstants.HARDWARE_ID,
        fwVersionCode = 10000L,
        fwVersionStr = "1.0.0",
        hwModelStr = ProtocolConstants.HW_MODEL_EXPECTED,
        maxOtaSlotSize = 0x1F0000L,
        flags = ProtocolConstants.FLAG_OWNER_BONDED or
            ProtocolConstants.FLAG_BAT_DIVIDER_POPULATED or
            ProtocolConstants.FLAG_ROLLBACK_ENABLED,
    )

    private var currentStatus = DeviceStatus(
        protocolVersion = ProtocolConstants.PROTOCOL_VERSION,
        batteryState = BatteryState.OK,
        linkAuthState = LinkAuthState.BONDED_OWNER_AUTH,
        deviceMode = DeviceMode.NORMAL_PET,
        batteryMv = 4080,
        activeOtaSlot = 0,
        pendingVerify = false,
        uptimeSec = 420L,
        ownerTag = byteArrayOf(0x4C, 0x42, 0x01, 0x02, 0x03, 0x04, 0x05, 0x06),
    )

    private val _snapshot = MutableStateFlow(
        TransportSnapshot(
            connectionState = ConnectionState.DISCONNECTED,
            isSimulated = true,
        ),
    )
    override val snapshot: StateFlow<TransportSnapshot> = _snapshot.asStateFlow()
    private val _heartbeatReturnEvents = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val heartbeatReturnEvents: kotlinx.coroutines.flow.SharedFlow<Unit> = _heartbeatReturnEvents.asSharedFlow()
    private val _emergencySosEvents = kotlinx.coroutines.flow.MutableSharedFlow<Int>(extraBufferCapacity = 1)
    override val emergencySosEvents: kotlinx.coroutines.flow.SharedFlow<Int> = _emergencySosEvents.asSharedFlow()

    @Volatile
    private var abortRequested = false

    override suspend fun connect(address: String, waitForBond: Boolean): Result<Unit> {
        _snapshot.value = _snapshot.value.copy(
            connectionState = ConnectionState.RECONNECTING,
            isSimulated = true,
            lastError = null,
        )
        delay(350)
        _snapshot.value = TransportSnapshot(
            connectionState = ConnectionState.CONNECTED,
            deviceInfo = currentInfo,
            deviceStatus = currentStatus,
            negotiatedMtu = 247,
            otaAck = null,
            lastError = null,
            isSimulated = true,
        )
        return Result.success(Unit)
    }

    override suspend fun disconnect() {
        _snapshot.value = _snapshot.value.copy(
            connectionState = ConnectionState.DISCONNECTED,
            isSimulated = true,
        )
    }

    override suspend fun refreshInfoAndStatus(): Result<Pair<DeviceInfo, DeviceStatus>> {
        _snapshot.value = _snapshot.value.copy(
            deviceInfo = currentInfo,
            deviceStatus = currentStatus,
            isSimulated = true,
        )
        return Result.success(currentInfo to currentStatus)
    }

    override suspend fun sendHeartbeatAck(unixEpochSec: Long, tzOffsetMin: Int): Result<Unit> {
        ProtocolCodec.encodeHeartbeatAck(unixEpochSec, tzOffsetMin)
        return Result.success(Unit)
    }

    override suspend fun sendSetMood(mood: BeanMood): Result<Unit> {
        ProtocolCodec.encodeSetMood(mood)
        return Result.success(Unit)
    }

    override suspend fun sendSetFinderPhone(phone: String): Result<Unit> {
        ProtocolCodec.encodeSetFinderPhone(phone)
        return Result.success(Unit)
    }

    override suspend fun sendPingFind(): Result<Unit> {
        ProtocolCodec.encodePingFind()
        return Result.success(Unit)
    }

    override suspend fun sendUnpairOwner(): Result<Unit> {
        ProtocolCodec.encodeUnpairOwner()
        disconnect()
        return Result.success(Unit)
    }

    override suspend fun sendHeartbeat(): Result<Unit> {
        ProtocolCodec.encodeHeartbeatSend()
        return Result.success(Unit)
    }

    override suspend fun sendSetLoveNote(noteIdx: Int, text: String): Result<Unit> {
        ProtocolCodec.encodeSetLoveNote(noteIdx, text)
        return Result.success(Unit)
    }

    override suspend fun sendSetDecision(choices: List<String>): Result<Unit> {
        ProtocolCodec.encodeSetDecision(choices)
        return Result.success(Unit)
    }

    override suspend fun sendNightlight(enabled: Boolean): Result<Unit> {
        ProtocolCodec.encodeNightlight(enabled)
        return Result.success(Unit)
    }

    override suspend fun sendFeatureFlags(flags: Int): Result<Unit> {
        ProtocolCodec.encodeFeatureFlags(flags)
        return Result.success(Unit)
    }

    override suspend fun sendSetGotchaExpression(expr: GotchaExpression, liveOnly: Boolean): Result<Unit> {
        ProtocolCodec.encodeSetGotchaExpression(expr, liveOnly)
        currentStatus = currentStatus.copy(activeExprId = expr.id)
        _snapshot.value = _snapshot.value.copy(deviceStatus = currentStatus)
        return Result.success(Unit)
    }

    override suspend fun sendSetShader(shader: GotchaShader, liveOnly: Boolean): Result<Unit> {
        ProtocolCodec.encodeSetShader(shader, liveOnly)
        currentStatus = currentStatus.copy(activeShaderMode = shader.code)
        _snapshot.value = _snapshot.value.copy(deviceStatus = currentStatus)
        return Result.success(Unit)
    }

    override suspend fun sendSetPack(pack: GotchaPack): Result<Unit> {
        ProtocolCodec.encodeSetPack(pack)
        currentStatus = currentStatus.copy(activePackId = pack.id)
        _snapshot.value = _snapshot.value.copy(deviceStatus = currentStatus)
        return Result.success(Unit)
    }

    override suspend fun sendSetCombo(
        combo: GotchaComboConfig,
        previewNow: Boolean,
        saveToNvs: Boolean,
    ): Result<Unit> {
        ProtocolCodec.encodeSetCombo(combo, previewNow = previewNow, saveToNvs = saveToNvs)
        return Result.success(Unit)
    }

    override suspend fun sendSetWifiCreds(ssid: String, pass: String): Result<Unit> {
        ProtocolCodec.encodeSetWifiCreds(ssid, pass)
        return Result.success(Unit)
    }

    override suspend fun sendSetServerTarget(slot: Int, host: String, port: Int, token: String): Result<Unit> {
        ProtocolCodec.encodeSetServerTarget(slot, host, port, token)
        return Result.success(Unit)
    }

    override suspend fun sendSetServerMonitor(enable: Boolean): Result<Unit> {
        ProtocolCodec.encodeSetServerMonitor(enable)
        return Result.success(Unit)
    }

    override suspend fun sendVideoFrame(xbm1024: ByteArray): Result<Unit> {
        ProtocolCodec.encodeVideoFrameChunks(xbm1024)
        return Result.success(Unit)
    }

    override suspend fun sendClearVideoStream(): Result<Unit> {
        ProtocolCodec.encodeVideoClearStream()
        return Result.success(Unit)
    }

    override suspend fun runOtaUpdate(
        bundle: ParsedLboBundle,
        onRebootStarted: () -> Unit,
        onProgress: (OtaProgress) -> Unit,
    ): OtaSessionResult {
        abortRequested = false
        val sessionId = (random.nextInt() and 0x7FFFFFFF).toLong().coerceAtLeast(1L)
        ProtocolCodec.encodeOtaBegin(
            sessionId = sessionId,
            hardwareId = bundle.hardwareId,
            targetFwVersionCode = bundle.fwVersionCode,
            imageSize = bundle.imageSize,
            imageSha256 = bundle.imageSha256,
            ecdsaSigRS = bundle.ecdsaSigRS,
        )

        onProgress(
            OtaProgress(
                phase = OtaPhase.AWAITING_TOUCH_CONFIRM,
                bytesAcknowledged = 0L,
                totalBytes = bundle.imageSize,
                detail = "SIMULATED (DEBUG): Hold touch 1.5s on Lil Bean...",
            ),
        )
        delay(900)
        if (abortRequested) {
            return OtaSessionResult.Failed("OTA aborted", OtaErrorCode.ERR_TOUCH_DENIED)
        }

        val chunkPayload = ProtocolCodec.computeNegotiatedMaxChunkPayload(_snapshot.value.negotiatedMtu)
        var offset = 0L
        while (offset < bundle.imageSize) {
            if (abortRequested) {
                return OtaSessionResult.Failed("OTA aborted by user", OtaErrorCode.ERR_TOUCH_DENIED)
            }
            val len = minOf(chunkPayload.toLong(), bundle.imageSize - offset).toInt()
            ProtocolCodec.encodeOtaDataPacket(
                sessionId = sessionId,
                offset = offset,
                payload = bundle.firmwareBytes,
                payloadOffset = offset.toInt(),
                payloadLength = len,
            )
            offset += len
            _snapshot.value = _snapshot.value.copy(
                otaAck = OtaAck(OtaState.RECEIVING, OtaErrorCode.OK, sessionId, offset, chunkPayload),
            )
            onProgress(
                OtaProgress(
                    phase = OtaPhase.TRANSFERRING,
                    bytesAcknowledged = offset,
                    totalBytes = bundle.imageSize,
                    detail = "SIMULATED (DEBUG): Transferring firmware",
                ),
            )
            delay(20)
        }

        ProtocolCodec.encodeOtaFinish(sessionId, bundle.imageSize)
        onProgress(
            OtaProgress(
                phase = OtaPhase.VERIFYING,
                bytesAcknowledged = bundle.imageSize,
                totalBytes = bundle.imageSize,
                detail = "SIMULATED (DEBUG): Verifying flash SHA-256 & ECDSA...",
            ),
        )
        delay(500)

        onRebootStarted()
        onProgress(
            OtaProgress(
                phase = OtaPhase.REBOOTING,
                bytesAcknowledged = bundle.imageSize,
                totalBytes = bundle.imageSize,
                detail = "SIMULATED (DEBUG): Lil Bean rebooting...",
            ),
        )
        _snapshot.value = _snapshot.value.copy(connectionState = ConnectionState.RECONNECTING)
        delay(700)

        onProgress(
            OtaProgress(
                phase = OtaPhase.RECONNECTING,
                bytesAcknowledged = bundle.imageSize,
                totalBytes = bundle.imageSize,
                detail = "SIMULATED (DEBUG): Reconnecting to confirm version...",
            ),
        )
        currentInfo = currentInfo.copy(
            fwVersionCode = bundle.fwVersionCode,
            fwVersionStr = bundle.metadata.version.ifBlank { bundle.fwVersionCode.toString() },
        )
        currentStatus = currentStatus.copy(
            activeOtaSlot = if (currentStatus.activeOtaSlot == 0) 1 else 0,
            uptimeSec = 3L,
        )
        _snapshot.value = _snapshot.value.copy(
            connectionState = ConnectionState.CONNECTED,
            deviceInfo = currentInfo,
            deviceStatus = currentStatus,
        )
        onProgress(
            OtaProgress(
                phase = OtaPhase.CONFIRMED,
                bytesAcknowledged = bundle.imageSize,
                totalBytes = bundle.imageSize,
                detail = "SIMULATED (DEBUG): Confirmed ${currentInfo.fwVersionStr}",
                confirmedVersion = currentInfo.fwVersionStr,
            ),
        )
        return OtaSessionResult.Confirmed(currentInfo)
    }

    override suspend fun abortOta() {
        abortRequested = true
    }

    override fun close() {
        abortRequested = true
    }
}
