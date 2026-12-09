package com.lilbean.keychain

import com.lilbean.keychain.core.crypto.OtaPublicKey
import com.lilbean.keychain.core.ota.LboBundleParser
import com.lilbean.keychain.core.ota.LboParseResult
import com.lilbean.keychain.core.protocol.ProtocolConstants
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.ECGenParameterSpec

class LboBundleParserTest {

    private fun generateP256KeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"))
        return kpg.generateKeyPair()
    }

    private fun derToRawRs(der: ByteArray): ByteArray {
        var idx = 2
        if ((der[1].toInt() and 0x80) != 0) {
            idx += (der[1].toInt() and 0x7F)
        }
        fun readInt(): ByteArray {
            assertEquals(0x02, der[idx].toInt())
            val len = der[idx + 1].toInt() and 0xFF
            val raw = der.copyOfRange(idx + 2, idx + 2 + len)
            idx += 2 + len
            val trimmed = raw.dropWhile { it == 0.toByte() }.toByteArray()
            val out = ByteArray(32)
            val copyLen = minOf(32, trimmed.size)
            System.arraycopy(trimmed, trimmed.size - copyLen, out, 32 - copyLen, copyLen)
            return out
        }
        val r = readInt()
        val s = readInt()
        return r + s
    }

    private fun buildSignedLbo(
        fwBytes: ByteArray,
        keyPair: KeyPair,
        hardwareId: Int = ProtocolConstants.HARDWARE_ID,
        versionCode: Long = 10001L,
        versionStr: String = "1.0.1",
        hwModel: String = ProtocolConstants.HW_MODEL_EXPECTED,
        notes: String = "Test OTA release",
    ): ByteArray {
        val sha256 = MessageDigest.getInstance("SHA-256").digest(fwBytes)
        val canonical = LboBundleParser.buildCanonicalRecord(
            hardwareId = hardwareId,
            fwVersionCode = versionCode,
            imageSize = fwBytes.size.toLong(),
            imageSha256 = sha256,
        )
        val sig = Signature.getInstance("SHA256withECDSA")
        sig.initSign(keyPair.private)
        sig.update(canonical)
        val rawRs = derToRawRs(sig.sign())

        val metaJson = """{"version":"$versionStr","hwModel":"$hwModel","releaseNotes":"$notes","builtAt":"2026-11-25T00:00:00Z"}"""
            .toByteArray(Charsets.UTF_8)

        val header = ByteArray(ProtocolConstants.LBO_HEADER_SIZE)
        System.arraycopy(ProtocolConstants.LBO_MAGIC, 0, header, 0, 4)
        val buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(4, 1.toShort())
        buf.putShort(6, hardwareId.toShort())
        buf.putInt(8, versionCode.toInt())
        buf.putInt(12, fwBytes.size)
        System.arraycopy(sha256, 0, header, 16, 32)
        System.arraycopy(rawRs, 0, header, 48, 64)
        buf.putInt(112, metaJson.size)

        return ByteArrayOutputStream().apply {
            write(header)
            write(metaJson)
            write(fwBytes)
        }.toByteArray()
    }

    @Test
    fun embeddedPublicKey_matchesOtaPublicKeyHeaderRaw65() {
        val ecPub = OtaPublicKey.publicKey
        fun toFixed32(bi: BigInteger): ByteArray {
            val raw = bi.toByteArray()
            val trimmed = raw.dropWhile { it == 0.toByte() }.toByteArray()
            val out = ByteArray(32)
            System.arraycopy(trimmed, 0, out, 32 - trimmed.size, trimmed.size)
            return out
        }
        val actualRaw65 = byteArrayOf(0x04) + toFixed32(ecPub.w.affineX) + toFixed32(ecPub.w.affineY)
        assertArrayEquals(OtaPublicKey.OTA_SIGNING_PUBKEY_RAW65, actualRaw65)
    }

    @Test
    fun validBundle_parsesAndVerifiesSignature() {
        val kp = generateP256KeyPair()
        val fw = byteArrayOf(0xE9.toByte(), 0x01, 0x02, 0x03, 0x04, 0x05)
        val lbo = buildSignedLbo(fw, kp)

        val res = LboBundleParser.parseAndVerify(lbo, kp.public)
        assertTrue(res is LboParseResult.Success)
        val bundle = (res as LboParseResult.Success).bundle
        assertTrue(bundle.signatureValid)
        assertEquals(0x4C42, bundle.hardwareId)
        assertEquals(10001L, bundle.fwVersionCode)
        assertEquals("1.0.1", bundle.metadata.version)
        assertEquals("ESP32C3-SH1106", bundle.metadata.hwModel)
        assertArrayEquals(fw, bundle.firmwareBytes)
    }

    @Test
    fun badSignature_returnsSuccessWithSignatureValidFalse() {
        val kp = generateP256KeyPair()
        val otherKp = generateP256KeyPair()
        val fw = byteArrayOf(0xE9.toByte(), 0x10, 0x20, 0x30)
        val lbo = buildSignedLbo(fw, kp)

        // Verify against wrong key
        val wrongKeyRes = LboBundleParser.parseAndVerify(lbo, otherKp.public)
        assertTrue(wrongKeyRes is LboParseResult.Success)
        assertFalse((wrongKeyRes as LboParseResult.Success).bundle.signatureValid)

        // Flip a signature bit at offset 50
        val tamperedSig = lbo.copyOf()
        tamperedSig[50] = (tamperedSig[50].toInt() xor 0xFF).toByte()
        val tamperedRes = LboBundleParser.parseAndVerify(tamperedSig, kp.public)
        assertTrue(tamperedRes is LboParseResult.Success)
        assertFalse((tamperedRes as LboParseResult.Success).bundle.signatureValid)
    }

    @Test
    fun corruptPayload_failsSha256Verification() {
        val kp = generateP256KeyPair()
        val fw = byteArrayOf(0xE9.toByte(), 0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte())
        val lbo = buildSignedLbo(fw, kp)
        lbo[lbo.size - 1] = (lbo[lbo.size - 1].toInt() xor 0x01).toByte()

        val res = LboBundleParser.parseAndVerify(lbo, kp.public)
        assertTrue(res is LboParseResult.Invalid)
    }

    @Test
    fun truncatedOrInvalidHeader_returnsInvalid() {
        val kp = generateP256KeyPair()
        val fw = byteArrayOf(0xE9.toByte(), 0x01, 0x02, 0x03)
        val lbo = buildSignedLbo(fw, kp)

        val truncated = lbo.copyOfRange(0, lbo.size - 2)
        assertTrue(LboBundleParser.parseAndVerify(truncated, kp.public) is LboParseResult.Invalid)

        val tooShort = ByteArray(40)
        assertTrue(LboBundleParser.parseAndVerify(tooShort, kp.public) is LboParseResult.Invalid)

        val badMagic = lbo.copyOf().apply { this[0] = 'X'.code.toByte() }
        assertTrue(LboBundleParser.parseAndVerify(badMagic, kp.public) is LboParseResult.Invalid)
    }
}
