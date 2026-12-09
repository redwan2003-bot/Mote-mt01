package com.lilbean.keychain.core.protocol

import com.lilbean.keychain.core.model.BatteryState
import com.lilbean.keychain.core.model.BeanMood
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
import com.lilbean.keychain.core.model.OwnerCtrlResponse
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Byte-for-byte codec matching docs/PROTOCOL_SPEC.md (all multi-byte integers are Little-Endian).
 */
object ProtocolCodec {

    fun decodeDeviceInfo(bytes: ByteArray): DeviceInfo {
        require(bytes.size >= ProtocolConstants.DEVICE_INFO_SIZE) {
            "CHAR_DEVICE_INFO expected ${ProtocolConstants.DEVICE_INFO_SIZE} bytes, got ${bytes.size}"
        }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val protocolVersion = buf.getShort(0).toInt() and 0xFFFF
        val hardwareId = buf.getShort(2).toInt() and 0xFFFF
        val fwVersionCode = buf.getInt(4).toLong() and 0xFFFFFFFFL
        val fwVersionStr = decodeNullPaddedUtf8(bytes, 8, 16)
        val hwModelStr = decodeNullPaddedUtf8(bytes, 24, 16)
        val maxOtaSlotSize = buf.getInt(40).toLong() and 0xFFFFFFFFL
        val flags = bytes[44].toInt() and 0xFF
        return DeviceInfo(
            protocolVersion = protocolVersion,
            hardwareId = hardwareId,
            fwVersionCode = fwVersionCode,
            fwVersionStr = fwVersionStr,
            hwModelStr = hwModelStr,
            maxOtaSlotSize = maxOtaSlotSize,
            flags = flags,
        )
    }

    fun encodeDeviceInfo(info: DeviceInfo): ByteArray {
        val out = ByteArray(ProtocolConstants.DEVICE_INFO_SIZE)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(0, info.protocolVersion.toShort())
        buf.putShort(2, info.hardwareId.toShort())
        buf.putInt(4, info.fwVersionCode.toInt())
        encodeNullPaddedUtf8(info.fwVersionStr, out, 8, 16)
        encodeNullPaddedUtf8(info.hwModelStr, out, 24, 16)
        buf.putInt(40, info.maxOtaSlotSize.toInt())
        out[44] = info.flags.toByte()
        return out
    }

    fun decodeStatus(bytes: ByteArray): DeviceStatus {
        require(bytes.size >= ProtocolConstants.STATUS_SIZE) {
            "CHAR_STATUS expected ${ProtocolConstants.STATUS_SIZE} bytes, got ${bytes.size}"
        }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val hasGotchaV2 = bytes.size >= ProtocolConstants.STATUS_V2_SIZE
        val exprId = if (hasGotchaV2) (bytes[20].toInt() and 0xFF) else GotchaExpression.GOTCHA_ZERO.id
        val packAndShader = if (hasGotchaV2) (bytes[21].toInt() and 0xFF) else 0
        val packId = if (hasGotchaV2) ((packAndShader ushr 4) and 0x0F) else GotchaPack.ALL.id
        val shaderMode = if (hasGotchaV2) (packAndShader and 0x0F) else GotchaShader.NONE.code

        return DeviceStatus(
            protocolVersion = bytes[0].toInt() and 0xFF,
            batteryState = BatteryState.fromCode(bytes[1].toInt() and 0xFF),
            linkAuthState = LinkAuthState.fromCode(bytes[2].toInt() and 0xFF),
            deviceMode = DeviceMode.fromCode(bytes[3].toInt() and 0xFF),
            batteryMv = buf.getShort(4).toInt() and 0xFFFF,
            activeOtaSlot = bytes[6].toInt() and 0xFF,
            pendingVerify = (bytes[7].toInt() and 0xFF) != 0,
            uptimeSec = buf.getInt(8).toLong() and 0xFFFFFFFFL,
            ownerTag = bytes.copyOfRange(12, 20),
            activeExprId = exprId,
            activeShaderMode = shaderMode,
            activePackId = packId,
        )
    }

    fun encodeStatus(status: DeviceStatus): ByteArray {
        require(status.ownerTag.size == 8) { "ownerTag must be exactly 8 bytes" }
        val out = ByteArray(ProtocolConstants.STATUS_SIZE)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        out[0] = status.protocolVersion.toByte()
        out[1] = status.batteryState.code.toByte()
        out[2] = status.linkAuthState.code.toByte()
        out[3] = status.deviceMode.code.toByte()
        buf.putShort(4, status.batteryMv.toShort())
        out[6] = status.activeOtaSlot.toByte()
        out[7] = if (status.pendingVerify) 1 else 0
        buf.putInt(8, status.uptimeSec.toInt())
        System.arraycopy(status.ownerTag, 0, out, 12, 8)
        return out
    }

    fun encodeHeartbeatAck(unixEpochSec: Long, tzOffsetMin: Int): ByteArray {
        val out = ByteArray(11)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        out[0] = ProtocolConstants.OWNER_OP_HEARTBEAT_ACK.toByte()
        buf.putLong(1, unixEpochSec)
        buf.putShort(9, tzOffsetMin.toShort())
        return out
    }

    fun encodeSetMood(mood: BeanMood): ByteArray = byteArrayOf(
        ProtocolConstants.OWNER_OP_SET_MOOD.toByte(),
        mood.id.toByte(),
    )

    fun encodeSetGotchaExpression(expr: GotchaExpression, liveOnly: Boolean = false): ByteArray =
        if (liveOnly) {
            byteArrayOf(
                ProtocolConstants.OWNER_OP_SET_MOOD.toByte(),
                (expr.id and 0xFF).toByte(),
                ProtocolConstants.MOOD_FLAG_LIVE_ONLY.toByte(),
            )
        } else {
            byteArrayOf(
                ProtocolConstants.OWNER_OP_SET_MOOD.toByte(),
                (expr.id and 0xFF).toByte(),
            )
        }

    fun encodeSetShader(shader: GotchaShader, liveOnly: Boolean = false): ByteArray = byteArrayOf(
        ProtocolConstants.OWNER_OP_SET_SHADER.toByte(),
        (shader.code and 0xFF).toByte(),
        if (liveOnly) ProtocolConstants.MOOD_FLAG_LIVE_ONLY.toByte() else 0.toByte(),
    )

    fun encodeSetPack(pack: GotchaPack): ByteArray = byteArrayOf(
        ProtocolConstants.OWNER_OP_SET_PACK.toByte(),
        (pack.id and 0xFF).toByte(),
    )

    fun encodeSetCombo(
        combo: GotchaComboConfig,
        previewNow: Boolean,
        saveToNvs: Boolean,
    ): ByteArray {
        val out = ByteArray(ProtocolConstants.OWNER_SET_COMBO_SIZE)
        out[0] = ProtocolConstants.OWNER_OP_SET_COMBO.toByte()
        out[1] = (combo.slot.coerceIn(0, 1) and 0xFF).toByte()
        val steps = combo.steps.take(4)
        val stepCount = steps.size.coerceIn(2, 4)
        out[2] = stepCount.toByte()
        for (i in 0 until 4) {
            val expr = steps.getOrElse(i) { steps.lastOrNull() ?: GotchaExpression.HAPPY }
            out[3 + i] = (expr.id and 0xFF).toByte()
        }
        out[7] = combo.stepDuration100ms.coerceIn(3, 15).toByte()
        out[8] = (combo.shaderOverride and 0xFF).toByte()
        var flags = 0
        if (previewNow) flags = flags or ProtocolConstants.COMBO_FLAG_PREVIEW
        if (saveToNvs) flags = flags or ProtocolConstants.COMBO_FLAG_SAVE_NVS
        out[9] = flags.toByte()
        return out
    }

    fun encodeSetWifiCreds(ssid: String, pass: String): ByteArray {
        val out = ByteArray(ProtocolConstants.OWNER_SET_WIFI_CREDS_SIZE)
        out[0] = ProtocolConstants.OWNER_OP_SET_WIFI_CREDS.toByte()
        val sBytes = utf8Prefix(ssid, 31)
        val pBytes = utf8Prefix(pass, 31)
        System.arraycopy(sBytes, 0, out, 1, sBytes.size)
        System.arraycopy(pBytes, 0, out, 33, pBytes.size)
        return out
    }

    fun encodeSetServerTarget(slot: Int, host: String, port: Int, token: String): ByteArray {
        val out = ByteArray(ProtocolConstants.OWNER_SET_SERVER_TARGET_SIZE)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        out[0] = ProtocolConstants.OWNER_OP_SET_SERVER_TARGET.toByte()
        out[1] = (slot.coerceIn(0, 3) and 0xFF).toByte()
        buf.putShort(2, port.toShort())
        val hBytes = utf8Prefix(host, 47)
        val tBytes = utf8Prefix(token, 31)
        System.arraycopy(hBytes, 0, out, 4, hBytes.size)
        System.arraycopy(tBytes, 0, out, 52, tBytes.size)
        return out
    }

    fun encodeSetServerMonitor(enable: Boolean): ByteArray = byteArrayOf(
        ProtocolConstants.OWNER_OP_SET_SERVER_MONITOR.toByte(),
        if (enable) 1.toByte() else 0.toByte(),
    )

    fun encodeVideoClearStream(noAck: Boolean = false): ByteArray {
        var flags = ProtocolConstants.VIDEO_FLAG_CLEAR
        if (noAck) flags = flags or ProtocolConstants.VIDEO_FLAG_NO_ACK
        return byteArrayOf(
            ProtocolConstants.OWNER_OP_VIDEO_FRAME.toByte(),
            flags.toByte(),
            0,
            0,
        )
    }

    /**
     * Encodes a 1024-byte 128x64 LSB-first XBM frame into optimal RLE or Raw BLE packets
     * matching firmware `oled_video_push_chunk` ([0x19, flags, offset_lo, offset_hi, ...payload]).
     */
    fun encodeVideoFrameChunks(
        xbm1024: ByteArray,
        maxPayloadBytes: Int = 220,
        noAck: Boolean = true,
    ): List<ByteArray> {
        require(xbm1024.size == ProtocolConstants.VIDEO_FRAME_BYTES) {
            "XBM frame must be ${ProtocolConstants.VIDEO_FRAME_BYTES} bytes, got ${xbm1024.size}"
        }
        val safeMax = (maxPayloadBytes.coerceIn(32, 480) / 2) * 2
        val rlePairs = ArrayList<Pair<Int, Byte>>(256)
        var idx = 0
        while (idx < xbm1024.size) {
            val b = xbm1024[idx]
            var run = 1
            while (idx + run < xbm1024.size && xbm1024[idx + run] == b && run < 255) {
                run++
            }
            rlePairs.add(run to b)
            idx += run
        }

        val rleByteLen = rlePairs.size * 2
        val chunks = ArrayList<ByteArray>()
        if (rleByteLen < 960) {
            val maxPairsPerChunk = safeMax / 2
            var pairIdx = 0
            var dstOffset = 0
            while (pairIdx < rlePairs.size) {
                val endPair = minOf(rlePairs.size, pairIdx + maxPairsPerChunk)
                val isLast = endPair == rlePairs.size
                val payloadLen = (endPair - pairIdx) * 2
                val pkt = ByteArray(4 + payloadLen)
                var flags = ProtocolConstants.VIDEO_FLAG_RLE
                if (isLast) flags = flags or ProtocolConstants.VIDEO_FLAG_COMMIT
                if (noAck) flags = flags or ProtocolConstants.VIDEO_FLAG_NO_ACK
                pkt[0] = ProtocolConstants.OWNER_OP_VIDEO_FRAME.toByte()
                pkt[1] = flags.toByte()
                pkt[2] = (dstOffset and 0xFF).toByte()
                pkt[3] = ((dstOffset ushr 8) and 0xFF).toByte()
                var outPos = 4
                var covered = 0
                for (p in pairIdx until endPair) {
                    val (cnt, value) = rlePairs[p]
                    pkt[outPos++] = cnt.toByte()
                    pkt[outPos++] = value
                    covered += cnt
                }
                chunks.add(pkt)
                dstOffset += covered
                pairIdx = endPair
            }
        } else {
            var offset = 0
            while (offset < xbm1024.size) {
                val len = minOf(safeMax, xbm1024.size - offset)
                val isLast = (offset + len) == xbm1024.size
                val pkt = ByteArray(4 + len)
                var flags = 0
                if (isLast) flags = flags or ProtocolConstants.VIDEO_FLAG_COMMIT
                if (noAck) flags = flags or ProtocolConstants.VIDEO_FLAG_NO_ACK
                pkt[0] = ProtocolConstants.OWNER_OP_VIDEO_FRAME.toByte()
                pkt[1] = flags.toByte()
                pkt[2] = (offset and 0xFF).toByte()
                pkt[3] = ((offset ushr 8) and 0xFF).toByte()
                System.arraycopy(xbm1024, offset, pkt, 4, len)
                chunks.add(pkt)
                offset += len
            }
        }
        return chunks
    }

    fun encodeSetFinderPhone(phone: String): ByteArray {
        val out = ByteArray(ProtocolConstants.OWNER_SET_FINDER_PHONE_SIZE)
        out[0] = ProtocolConstants.OWNER_OP_SET_FINDER_PHONE.toByte()
        val phoneBytes = utf8Prefix(phone, 19)
        System.arraycopy(phoneBytes, 0, out, 1, phoneBytes.size)
        // null-terminated remainder is already 0
        return out
    }

    fun encodeUnpairOwner(): ByteArray = byteArrayOf(ProtocolConstants.OWNER_OP_UNPAIR_OWNER.toByte())

    fun encodePingFind(): ByteArray = byteArrayOf(ProtocolConstants.OWNER_OP_PING_FIND.toByte())

    fun encodeHeartbeatSend(): ByteArray = byteArrayOf(ProtocolConstants.OWNER_OP_HEARTBEAT_SEND.toByte())

    fun encodeSetLoveNote(noteIdx: Int, text: String): ByteArray {
        val out = ByteArray(ProtocolConstants.OWNER_SET_LOVE_NOTE_SIZE)
        out[0] = ProtocolConstants.OWNER_OP_SET_LOVE_NOTE.toByte()
        out[1] = (noteIdx and 0xFF).toByte()
        val textBytes = utf8Prefix(text, 47)
        System.arraycopy(textBytes, 0, out, 2, textBytes.size)
        return out
    }

    fun encodeSetDecision(choices: List<String>): ByteArray {
        val out = ByteArray(ProtocolConstants.OWNER_SET_DECISION_SIZE)
        out[0] = ProtocolConstants.OWNER_OP_SET_DECISION_ITEMS.toByte()
        val count = minOf(8, choices.size)
        out[1] = count.toByte()
        for (i in 0 until count) {
            val choiceBytes = utf8Prefix(choices[i], 15)
            System.arraycopy(choiceBytes, 0, out, 2 + i * 16, choiceBytes.size)
        }
        return out
    }

    fun encodeNightlight(enabled: Boolean): ByteArray = byteArrayOf(
        ProtocolConstants.OWNER_OP_TRIGGER_NIGHTLIGHT.toByte(),
        if (enabled) 1.toByte() else 0.toByte(),
    )

    fun encodeFeatureFlags(flags: Int): ByteArray = byteArrayOf(
        ProtocolConstants.OWNER_OP_SET_FEATURE_FLAGS.toByte(),
        (flags and 0xFF).toByte(),
        ((flags shr 8) and 0xFF).toByte(),
    )

    fun decodeOwnerCtrlResponse(bytes: ByteArray): OwnerCtrlResponse {
        require(bytes.size >= ProtocolConstants.OWNER_CTRL_INDICATE_SIZE) {
            "CHAR_OWNER_CTRL response expected 2 bytes, got ${bytes.size}"
        }
        return OwnerCtrlResponse(
            opcode = bytes[0].toInt() and 0xFF,
            status = bytes[1].toInt() and 0xFF,
        )
    }

    fun encodeOtaBegin(
        sessionId: Long,
        hardwareId: Int,
        targetFwVersionCode: Long,
        imageSize: Long,
        imageSha256: ByteArray,
        ecdsaSigRS: ByteArray,
    ): ByteArray {
        require(sessionId != 0L) { "session_id must be non-zero" }
        require(imageSha256.size == 32) { "imageSha256 must be 32 bytes" }
        require(ecdsaSigRS.size == 64) { "ecdsaSigRS must be 64 bytes" }
        val out = ByteArray(ProtocolConstants.OTA_BEGIN_SIZE)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        out[0] = ProtocolConstants.OTA_OP_BEGIN.toByte()
        buf.putInt(1, sessionId.toInt())
        buf.putShort(5, hardwareId.toShort())
        buf.putInt(7, targetFwVersionCode.toInt())
        buf.putInt(11, imageSize.toInt())
        System.arraycopy(imageSha256, 0, out, 15, 32)
        System.arraycopy(ecdsaSigRS, 0, out, 47, 64)
        return out
    }

    fun encodeOtaFinish(sessionId: Long, finalSize: Long): ByteArray {
        val out = ByteArray(ProtocolConstants.OTA_FINISH_SIZE)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        out[0] = ProtocolConstants.OTA_OP_FINISH.toByte()
        buf.putInt(1, sessionId.toInt())
        buf.putInt(5, finalSize.toInt())
        return out
    }

    fun encodeOtaAbort(sessionId: Long): ByteArray {
        val out = ByteArray(ProtocolConstants.OTA_ABORT_SIZE)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        out[0] = ProtocolConstants.OTA_OP_ABORT.toByte()
        buf.putInt(1, sessionId.toInt())
        return out
    }

    fun encodeOtaDataPacket(
        sessionId: Long,
        offset: Long,
        payload: ByteArray,
        payloadOffset: Int = 0,
        payloadLength: Int = payload.size - payloadOffset,
    ): ByteArray {
        require(payloadLength in 1..ProtocolConstants.OTA_DATA_MAX_PAYLOAD) {
            "OTA data payload length must be 1..${ProtocolConstants.OTA_DATA_MAX_PAYLOAD}, got $payloadLength"
        }
        val out = ByteArray(ProtocolConstants.OTA_DATA_HEADER_SIZE + payloadLength)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(0, sessionId.toInt())
        buf.putInt(4, offset.toInt())
        System.arraycopy(payload, payloadOffset, out, ProtocolConstants.OTA_DATA_HEADER_SIZE, payloadLength)
        return out
    }

    fun decodeOtaAck(bytes: ByteArray): OtaAck {
        require(bytes.size >= ProtocolConstants.OTA_ACK_SIZE) {
            "CHAR_OTA_ACK expected ${ProtocolConstants.OTA_ACK_SIZE} bytes, got ${bytes.size}"
        }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return OtaAck(
            otaState = OtaState.fromCode(bytes[0].toInt() and 0xFF),
            errorCode = OtaErrorCode.fromCode(bytes[1].toInt() and 0xFF),
            sessionId = buf.getInt(2).toLong() and 0xFFFFFFFFL,
            nextAcceptedOffset = buf.getInt(6).toLong() and 0xFFFFFFFFL,
            maxChunkPayload = buf.getShort(10).toInt() and 0xFFFF,
        )
    }

    fun encodeOtaAck(ack: OtaAck): ByteArray {
        val out = ByteArray(ProtocolConstants.OTA_ACK_SIZE)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        out[0] = ack.otaState.code.toByte()
        out[1] = ack.errorCode.code.toByte()
        buf.putInt(2, ack.sessionId.toInt())
        buf.putInt(6, ack.nextAcceptedOffset.toInt())
        buf.putShort(10, ack.maxChunkPayload.toShort())
        return out
    }

    fun computeNegotiatedMaxChunkPayload(attMtu: Int, deviceReportedMax: Int = ProtocolConstants.OTA_DATA_MAX_PAYLOAD): Int {
        val mtuBound = (attMtu - 11).coerceAtLeast(0)
        val bounded = minOf(ProtocolConstants.OTA_DATA_MAX_PAYLOAD, mtuBound)
        return if (deviceReportedMax in 1..bounded) deviceReportedMax else bounded
    }

    // Bound bytes, not UTF-16 characters, and never split a UTF-8 code point.
    private fun utf8Prefix(value: String, limit: Int): ByteArray {
        val bytes = value.toByteArray(Charsets.UTF_8)
        var end = minOf(bytes.size, limit)
        if (end < bytes.size) {
            while (end > 0 && (bytes[end].toInt() and 0xC0) == 0x80) end--
        }
        return bytes.copyOf(end)
    }

    private fun decodeNullPaddedUtf8(bytes: ByteArray, offset: Int, maxLen: Int): String {
        var end = offset
        val limit = minOf(bytes.size, offset + maxLen)
        while (end < limit && bytes[end] != 0.toByte()) {
            end++
        }
        return String(bytes, offset, end - offset, Charsets.UTF_8)
    }

    private fun encodeNullPaddedUtf8(value: String, dest: ByteArray, offset: Int, maxLen: Int) {
        val utf8 = value.toByteArray(Charsets.UTF_8)
        val count = minOf(utf8.size, maxLen)
        System.arraycopy(utf8, 0, dest, offset, count)
    }
}
