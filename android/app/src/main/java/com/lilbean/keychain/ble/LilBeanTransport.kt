package com.lilbean.keychain.ble

import com.lilbean.keychain.core.model.BeanMood
import com.lilbean.keychain.core.model.ConnectionState
import com.lilbean.keychain.core.model.DeviceInfo
import com.lilbean.keychain.core.model.DeviceStatus
import com.lilbean.keychain.core.model.GotchaComboConfig
import com.lilbean.keychain.core.model.GotchaExpression
import com.lilbean.keychain.core.model.GotchaPack
import com.lilbean.keychain.core.model.GotchaShader
import com.lilbean.keychain.core.model.OtaAck
import com.lilbean.keychain.core.model.OtaErrorCode
import com.lilbean.keychain.core.ota.ParsedLboBundle
import kotlinx.coroutines.flow.StateFlow

data class TransportSnapshot(
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val deviceInfo: DeviceInfo? = null,
    val deviceStatus: DeviceStatus? = null,
    val negotiatedMtu: Int = 23,
    val otaAck: OtaAck? = null,
    val lastError: String? = null,
    val isSimulated: Boolean = false,
)

enum class OtaPhase {
    IDLE,
    PREFLIGHT,
    AWAITING_TOUCH_CONFIRM,
    TRANSFERRING,
    VERIFYING,
    REBOOTING,
    RECONNECTING,
    CONFIRMED,
    FAILED,
}

data class OtaProgress(
    val phase: OtaPhase = OtaPhase.IDLE,
    val bytesAcknowledged: Long = 0L,
    val totalBytes: Long = 0L,
    val detail: String = "",
    val errorCode: OtaErrorCode? = null,
    val confirmedVersion: String? = null,
)

sealed class OtaSessionResult {
    data class Confirmed(val deviceInfo: DeviceInfo) : OtaSessionResult()
    data class Failed(val message: String, val errorCode: OtaErrorCode? = null) : OtaSessionResult()
}

interface LilBeanTransport {
    val snapshot: StateFlow<TransportSnapshot>
    val heartbeatReturnEvents: kotlinx.coroutines.flow.SharedFlow<Unit>
    val emergencySosEvents: kotlinx.coroutines.flow.SharedFlow<Int>

    suspend fun connect(address: String, waitForBond: Boolean = false): Result<Unit>
    suspend fun disconnect()
    suspend fun refreshInfoAndStatus(): Result<Pair<DeviceInfo, DeviceStatus>>
    suspend fun sendHeartbeatAck(unixEpochSec: Long, tzOffsetMin: Int): Result<Unit>
    suspend fun sendSetMood(mood: BeanMood): Result<Unit>
    suspend fun sendSetFinderPhone(phone: String): Result<Unit>
    suspend fun sendPingFind(): Result<Unit>
    suspend fun sendUnpairOwner(): Result<Unit>
    suspend fun sendHeartbeat(): Result<Unit>
    suspend fun sendSetLoveNote(noteIdx: Int, text: String): Result<Unit>
    suspend fun sendSetDecision(choices: List<String>): Result<Unit>
    suspend fun sendNightlight(enabled: Boolean): Result<Unit>
    suspend fun sendFeatureFlags(flags: Int): Result<Unit>
    suspend fun sendSetGotchaExpression(expr: GotchaExpression, liveOnly: Boolean = false): Result<Unit>
    suspend fun sendSetShader(shader: GotchaShader, liveOnly: Boolean = false): Result<Unit>
    suspend fun sendSetPack(pack: GotchaPack): Result<Unit>
    suspend fun sendSetCombo(combo: GotchaComboConfig, previewNow: Boolean, saveToNvs: Boolean): Result<Unit>
    suspend fun sendSetWifiCreds(ssid: String, pass: String): Result<Unit>
    suspend fun sendSetServerTarget(slot: Int, host: String, port: Int, token: String): Result<Unit>
    suspend fun sendSetServerMonitor(enable: Boolean): Result<Unit>
    suspend fun sendVideoFrame(xbm1024: ByteArray): Result<Unit>
    suspend fun sendClearVideoStream(): Result<Unit>

    suspend fun runOtaUpdate(
        bundle: ParsedLboBundle,
        onRebootStarted: () -> Unit,
        onProgress: (OtaProgress) -> Unit,
    ): OtaSessionResult

    suspend fun abortOta()
    fun close()
}
