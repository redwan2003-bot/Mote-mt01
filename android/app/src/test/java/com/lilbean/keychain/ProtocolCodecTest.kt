package com.lilbean.keychain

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
import com.lilbean.keychain.core.protocol.ProtocolCodec
import com.lilbean.keychain.core.protocol.ProtocolConstants
import com.lilbean.keychain.core.video.OledVideoCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ProtocolCodecTest {

    @Test
    fun unicodeLoveNote_staysInsidePacketAndPreservesUtf8() {
        val packet = ProtocolCodec.encodeSetLoveNote(19, "💚".repeat(40))
        assertEquals(50, packet.size)
        assertEquals(19, packet[1].toInt())
        assertEquals("💚".repeat(11), packet.copyOfRange(2, 50).toString(Charsets.UTF_8).trimEnd('\u0000'))
    }

    @Test
    fun unicodeDecisionChoices_doNotOverwriteAdjacentSlots() {
        val packet = ProtocolCodec.encodeSetDecision(listOf("💚".repeat(10), "Coffee"))
        assertEquals(130, packet.size)
        assertEquals("💚".repeat(3), packet.copyOfRange(2, 18).toString(Charsets.UTF_8).trimEnd('\u0000'))
        assertEquals("Coffee", packet.copyOfRange(18, 34).toString(Charsets.UTF_8).trimEnd('\u0000'))
    }

    @Test
    fun unicodeFinderPhone_neverOverflowsFixedPacket() {
        val packet = ProtocolCodec.encodeSetFinderPhone("💚".repeat(20))
        assertEquals(21, packet.size)
        assertEquals(0, packet.last().toInt())
        assertFalse(packet.copyOfRange(1, 21).toString(Charsets.UTF_8).contains('\uFFFD'))
    }

    @Test
    fun deviceInfoEncodeDecode_matchesExactByteLayout() {
        val info = DeviceInfo(
            protocolVersion = 1,
            hardwareId = 0x4C42,
            fwVersionCode = 10002L,
            fwVersionStr = "1.0.2",
            hwModelStr = "ESP32C3-ST7789",
            maxOtaSlotSize = 0x1F0000L,
            flags = ProtocolConstants.FLAG_OWNER_BONDED or ProtocolConstants.FLAG_ROLLBACK_ENABLED,
        )
        val raw = ProtocolCodec.encodeDeviceInfo(info)
        assertEquals(48, raw.size)

        val buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1, buf.getShort(0).toInt() and 0xFFFF)
        assertEquals(0x4C42, buf.getShort(2).toInt() and 0xFFFF)
        assertEquals(10002, buf.getInt(4))
        assertEquals(0x1F0000, buf.getInt(40))
        assertEquals(0x09, raw[44].toInt() and 0xFF)

        val decoded = ProtocolCodec.decodeDeviceInfo(raw)
        assertEquals(info, decoded)
        assertTrue(decoded.ownerBonded)
        assertFalse(decoded.pairingWindowOpen)
        assertFalse(decoded.batDividerPopulated)
        assertTrue(decoded.rollbackEnabled)
    }

    @Test
    fun statusEncodeDecode_matchesExactByteLayout() {
        val tag = byteArrayOf(0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, 0x88.toByte())
        val status = DeviceStatus(
            protocolVersion = 1,
            batteryState = BatteryState.OK,
            linkAuthState = LinkAuthState.BONDED_OWNER_AUTH,
            deviceMode = DeviceMode.NORMAL_PET,
            batteryMv = 4125,
            activeOtaSlot = 1,
            pendingVerify = true,
            uptimeSec = 86400L,
            ownerTag = tag,
        )
        val raw = ProtocolCodec.encodeStatus(status)
        assertEquals(20, raw.size)
        assertEquals(1, raw[0].toInt() and 0xFF)
        assertEquals(1, raw[1].toInt() and 0xFF)
        assertEquals(1, raw[2].toInt() and 0xFF)
        assertEquals(1, raw[3].toInt() and 0xFF)
        val buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(4125, buf.getShort(4).toInt() and 0xFFFF)
        assertEquals(1, raw[6].toInt() and 0xFF)
        assertEquals(1, raw[7].toInt() and 0xFF)
        assertEquals(86400, buf.getInt(8))

        val decoded = ProtocolCodec.decodeStatus(raw)
        assertEquals(status, decoded)
        assertArrayEquals(tag, decoded.ownerTag)
    }

    @Test
    fun ownerCtrlCommandsAndIndicate_matchSpec() {
        val hb = ProtocolCodec.encodeHeartbeatAck(1_760_000_123L, 360)
        assertEquals(11, hb.size)
        assertEquals(0x01, hb[0].toInt() and 0xFF)
        val buf = ByteBuffer.wrap(hb).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1_760_000_123L, buf.getLong(1))
        assertEquals(360, buf.getShort(9).toInt())

        val mood = ProtocolCodec.encodeSetMood(BeanMood.SLEEPY)
        assertArrayEquals(byteArrayOf(0x02, 0x03), mood)
        assertArrayEquals(byteArrayOf(0x02, 0x07), ProtocolCodec.encodeSetMood(BeanMood.LOVE))
        assertArrayEquals(byteArrayOf(0x03), ProtocolCodec.encodeUnpairOwner())
        assertArrayEquals(byteArrayOf(0x05), ProtocolCodec.encodePingFind())

        val phoneCmd = ProtocolCodec.encodeSetFinderPhone("01849630774")
        assertEquals(ProtocolConstants.OWNER_SET_FINDER_PHONE_SIZE, phoneCmd.size)
        assertEquals(ProtocolConstants.OWNER_OP_SET_FINDER_PHONE.toByte(), phoneCmd[0])
        val phoneStr = String(phoneCmd, 1, "01849630774".length, Charsets.UTF_8)
        assertEquals("01849630774", phoneStr)
        assertEquals(0.toByte(), phoneCmd[1 + "01849630774".length])

        val ind = ProtocolCodec.decodeOwnerCtrlResponse(byteArrayOf(0x05, 0x00))
        assertEquals(0x05, ind.opcode)
        assertTrue(ind.isOk)
    }

    @Test
    fun otaCommandsAndAck_matchExactOffsets() {
        val sha = ByteArray(32) { (it + 1).toByte() }
        val sig = ByteArray(64) { (it + 10).toByte() }
        val begin = ProtocolCodec.encodeOtaBegin(
            sessionId = 0xAABBCCDDL,
            hardwareId = 0x4C42,
            targetFwVersionCode = 10005L,
            imageSize = 65536L,
            imageSha256 = sha,
            ecdsaSigRS = sig,
        )
        assertEquals(111, begin.size)
        assertEquals(0x10, begin[0].toInt() and 0xFF)
        val buf = ByteBuffer.wrap(begin).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0xAABBCCDDL, buf.getInt(1).toLong() and 0xFFFFFFFFL)
        assertEquals(0x4C42, buf.getShort(5).toInt() and 0xFFFF)
        assertEquals(10005L, buf.getInt(7).toLong() and 0xFFFFFFFFL)
        assertEquals(65536L, buf.getInt(11).toLong() and 0xFFFFFFFFL)
        assertArrayEquals(sha, begin.copyOfRange(15, 47))
        assertArrayEquals(sig, begin.copyOfRange(47, 111))

        val finish = ProtocolCodec.encodeOtaFinish(0x12345678L, 65536L)
        assertEquals(9, finish.size)
        assertEquals(0x11, finish[0].toInt() and 0xFF)

        val abort = ProtocolCodec.encodeOtaAbort(0x12345678L)
        assertEquals(5, abort.size)
        assertEquals(0x12, abort[0].toInt() and 0xFF)

        val payload = byteArrayOf(0xE9.toByte(), 0x01, 0x02, 0x03)
        val dataPkt = ProtocolCodec.encodeOtaDataPacket(0x11223344L, 512L, payload)
        assertEquals(12, dataPkt.size)
        val dBuf = ByteBuffer.wrap(dataPkt).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0x11223344L, dBuf.getInt(0).toLong() and 0xFFFFFFFFL)
        assertEquals(512L, dBuf.getInt(4).toLong() and 0xFFFFFFFFL)
        assertArrayEquals(payload, dataPkt.copyOfRange(8, 12))

        val ack = OtaAck(
            otaState = OtaState.RECEIVING,
            errorCode = OtaErrorCode.OK,
            sessionId = 0x11223344L,
            nextAcceptedOffset = 1024L,
            maxChunkPayload = 236,
        )
        val rawAck = ProtocolCodec.encodeOtaAck(ack)
        assertEquals(12, rawAck.size)
        assertEquals(ack, ProtocolCodec.decodeOtaAck(rawAck))
        assertEquals(236, ProtocolCodec.computeNegotiatedMaxChunkPayload(247, 496))
        assertEquals(496, ProtocolCodec.computeNegotiatedMaxChunkPayload(517, 496))
    }

    @Test
    fun gotchaEngineOpcodesAndStatusV2_matchFirmwareWireSpec() {
        // 1. All 20 Gotcha expressions (persistent 2-byte vs rotary liveOnly 3-byte)
        assertEquals(20, GotchaExpression.entries.size)
        assertArrayEquals(
            byteArrayOf(0x02, 0x05),
            ProtocolCodec.encodeSetGotchaExpression(GotchaExpression.GOTCHA_ZERO, liveOnly = false),
        )
        assertArrayEquals(
            byteArrayOf(0x02, 0x13, 0x01),
            ProtocolCodec.encodeSetGotchaExpression(GotchaExpression.MINIMAL_DOTS, liveOnly = true),
        )

        // 2. Shader (0x13) & Personality Pack (0x14)
        assertArrayEquals(
            byteArrayOf(0x13, 0x03, 0x00),
            ProtocolCodec.encodeSetShader(GotchaShader.AUTO_ECO, liveOnly = false),
        )
        assertArrayEquals(
            byteArrayOf(0x14, 0x02),
            ProtocolCodec.encodeSetPack(GotchaPack.CYBER),
        )

        // 3. #3 Combo Sequencer 10-byte wire packet (0x15)
        val combo = GotchaComboConfig(
            slot = 0,
            steps = listOf(GotchaExpression.WINK, GotchaExpression.STAR_EYES, GotchaExpression.HAPPY),
            stepDuration100ms = 6,
            shaderOverride = GotchaShader.DOT_MATRIX.code,
        )
        val comboPkt = ProtocolCodec.encodeSetCombo(combo, previewNow = true, saveToNvs = true)
        assertEquals(10, comboPkt.size)
        assertEquals(0x15, comboPkt[0].toInt() and 0xFF)
        assertEquals(0, comboPkt[1].toInt() and 0xFF) // slot 0 = Heartbeat
        assertEquals(3, comboPkt[2].toInt() and 0xFF) // stepCount = 3
        assertEquals(GotchaExpression.WINK.id, comboPkt[3].toInt() and 0xFF)
        assertEquals(GotchaExpression.STAR_EYES.id, comboPkt[4].toInt() and 0xFF)
        assertEquals(GotchaExpression.HAPPY.id, comboPkt[5].toInt() and 0xFF)
        assertEquals(GotchaExpression.HAPPY.id, comboPkt[6].toInt() and 0xFF) // padded 4th step
        assertEquals(6, comboPkt[7].toInt() and 0xFF) // 600ms
        assertEquals(2, comboPkt[8].toInt() and 0xFF) // DOT_MATRIX
        assertEquals(0x03, comboPkt[9].toInt() and 0xFF) // PREVIEW | SAVE_NVS

        // 4. Combo local persistence roundtrip
        val restored = GotchaComboConfig.deserialize(0, combo.serialize())
        assertEquals(combo, restored)

        // 5. 22-byte CHAR_STATUS v2 reverse sync decoding
        val base20 = ProtocolCodec.encodeStatus(
            DeviceStatus(
                protocolVersion = 1,
                batteryState = BatteryState.OK,
                linkAuthState = LinkAuthState.BONDED_OWNER_AUTH,
                deviceMode = DeviceMode.NORMAL_PET,
                batteryMv = 3980,
                activeOtaSlot = 0,
                pendingVerify = false,
                uptimeSec = 120L,
                ownerTag = ByteArray(8) { 0x42 },
            ),
        )
        val raw22 = base20 + byteArrayOf(
            GotchaExpression.HYPNOTIC_RINGS.id.toByte(),
            ((GotchaPack.CYBER.id shl 4) or GotchaShader.SCANLINE.code).toByte(),
        )
        val decoded22 = ProtocolCodec.decodeStatus(raw22)
        assertEquals(GotchaExpression.HYPNOTIC_RINGS, decoded22.activeGotchaExpression)
        assertEquals(GotchaPack.CYBER, decoded22.activeGotchaPack)
        assertEquals(GotchaShader.SCANLINE, decoded22.activeGotchaShader)
    }

    @Test
    fun serverTrackerOpcodes_matchFirmwareWireSpec() {
        val wifiPkt = ProtocolCodec.encodeSetWifiCreds("MyWiFi", "Secret123")
        assertEquals(65, wifiPkt.size)
        assertEquals(0x16, wifiPkt[0].toInt() and 0xFF)
        assertEquals("MyWiFi", wifiPkt.copyOfRange(1, 33).toString(Charsets.UTF_8).trimEnd('\u0000'))
        assertEquals("Secret123", wifiPkt.copyOfRange(33, 65).toString(Charsets.UTF_8).trimEnd('\u0000'))

        val srvPkt = ProtocolCodec.encodeSetServerTarget(0, "192.168.1.50", 9876, "tok_abc")
        assertEquals(84, srvPkt.size)
        assertEquals(0x17, srvPkt[0].toInt() and 0xFF)
        assertEquals(0, srvPkt[1].toInt() and 0xFF)
        val buf = ByteBuffer.wrap(srvPkt).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(9876, buf.getShort(2).toInt() and 0xFFFF)
        assertEquals("192.168.1.50", srvPkt.copyOfRange(4, 52).toString(Charsets.UTF_8).trimEnd('\u0000'))
        assertEquals("tok_abc", srvPkt.copyOfRange(52, 84).toString(Charsets.UTF_8).trimEnd('\u0000'))

        assertArrayEquals(byteArrayOf(0x18, 0x01), ProtocolCodec.encodeSetServerMonitor(true))
        assertArrayEquals(byteArrayOf(0x18, 0x00), ProtocolCodec.encodeSetServerMonitor(false))
    }

    @Test
    fun universalOledVideoPlayer_dithersAndChunksRleAndRawLosslessly() {
        // 1. Atkinson 1-bit ditherer & procedural Batman preset produce exact 1024-byte frames
        val batmanFrames = OledVideoCodec.generatePresetClip("BATMAN", frameCount = 6)
        assertEquals(6, batmanFrames.size)
        val frame0 = batmanFrames.first()
        assertEquals(1024, frame0.size)

        // Helper matching firmware `oled_video_push_chunk` byte-for-byte
        fun simulateFirmwareDecode(chunks: List<ByteArray>): ByteArray {
            val work = ByteArray(1024)
            var committed = ByteArray(1024)
            for (pkt in chunks) {
                assertEquals(0x19, pkt[0].toInt() and 0xFF)
                val flags = pkt[1].toInt() and 0xFF
                val dstOffset = (pkt[2].toInt() and 0xFF) or ((pkt[3].toInt() and 0xFF) shl 8)
                if (dstOffset == 0) work.fill(0)
                if ((flags and ProtocolConstants.VIDEO_FLAG_RLE) != 0) {
                    var outIdx = dstOffset
                    var i = 4
                    while (i + 1 < pkt.size && outIdx < 1024) {
                        val cnt = pkt[i].toInt() and 0xFF
                        val v = pkt[i + 1]
                        repeat(cnt) {
                            if (outIdx < 1024) work[outIdx++] = v
                        }
                        i += 2
                    }
                } else {
                    val len = minOf(pkt.size - 4, 1024 - dstOffset)
                    System.arraycopy(pkt, 4, work, dstOffset, len)
                }
                if ((flags and ProtocolConstants.VIDEO_FLAG_COMMIT) != 0) {
                    committed = work.copyOf()
                }
            }
            return committed
        }

        // 2. High-contrast Batman frame uses RLE compression and reconstructs 100% losslessly
        val rleChunks = ProtocolCodec.encodeVideoFrameChunks(frame0, maxPayloadBytes = 200, noAck = true)
        assertTrue(rleChunks.isNotEmpty())
        assertTrue((rleChunks.first()[1].toInt() and ProtocolConstants.VIDEO_FLAG_RLE) != 0)
        assertArrayEquals(frame0, simulateFirmwareDecode(rleChunks))

        // 3. Dense non-repeating noise frame automatically falls back to Raw XBM chunks & reconstructs 100% losslessly
        val denseFrame = ByteArray(1024) { idx -> ((idx * 73 + 19) and 0xFF).toByte() }
        val rawChunks = ProtocolCodec.encodeVideoFrameChunks(denseFrame, maxPayloadBytes = 220, noAck = true)
        assertEquals(5, rawChunks.size)
        assertEquals(0, rawChunks.first()[1].toInt() and ProtocolConstants.VIDEO_FLAG_RLE)
        assertArrayEquals(denseFrame, simulateFirmwareDecode(rawChunks))

        // 4. Gradient Atkinson dithering produces dark pixels on left, bright pixels on right
        val gradientLuma = IntArray(128 * 64) { i -> ((i % 128) * 255) / 127 }
        val dithered = OledVideoCodec.ditherLumaToXbm(gradientLuma)
        assertFalse(OledVideoCodec.getPixel(dithered, 0, 32))
        assertTrue(OledVideoCodec.getPixel(dithered, 127, 32))
    }
}
