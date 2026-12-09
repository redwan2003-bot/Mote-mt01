package com.lilbean.keychain.core.ota

import com.lilbean.keychain.core.crypto.EcdsaVerifier
import com.lilbean.keychain.core.crypto.OtaPublicKey
import com.lilbean.keychain.core.protocol.ProtocolConstants
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.PublicKey

data class LboMetadata(
    val version: String,
    val hwModel: String,
    val releaseNotes: String,
    val builtAt: String,
)

data class ParsedLboBundle(
    val headerVersion: Int,
    val hardwareId: Int,
    val fwVersionCode: Long,
    val imageSize: Long,
    val imageSha256: ByteArray,
    val ecdsaSigRS: ByteArray,
    val metadata: LboMetadata,
    val firmwareBytes: ByteArray,
    val signatureValid: Boolean,
    val canonicalRecord: ByteArray,
)

sealed class LboParseResult {
    data class Success(val bundle: ParsedLboBundle) : LboParseResult()
    data class Invalid(val reason: String) : LboParseResult()
}

object LboBundleParser {

    fun buildCanonicalRecord(
        hardwareId: Int,
        fwVersionCode: Long,
        imageSize: Long,
        imageSha256: ByteArray,
    ): ByteArray {
        require(imageSha256.size == 32) { "imageSha256 must be 32 bytes" }
        val out = ByteArray(ProtocolConstants.LBO_CANONICAL_SIZE)
        System.arraycopy(ProtocolConstants.LBO_MAGIC, 0, out, 0, 4)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(4, hardwareId.toShort())
        buf.putInt(6, fwVersionCode.toInt())
        buf.putInt(10, imageSize.toInt())
        System.arraycopy(imageSha256, 0, out, 14, 32)
        return out
    }

    fun parseAndVerify(
        bytes: ByteArray,
        publicKey: PublicKey = OtaPublicKey.publicKey,
    ): LboParseResult {
        if (bytes.size < ProtocolConstants.LBO_HEADER_SIZE) {
            return LboParseResult.Invalid("File is shorter than 116-byte LBO1 header (${bytes.size} bytes)")
        }

        for (i in 0 until 4) {
            if (bytes[i] != ProtocolConstants.LBO_MAGIC[i]) {
                return LboParseResult.Invalid("Invalid LBO magic header (expected LBO1)")
            }
        }

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val headerVersion = buf.getShort(4).toInt() and 0xFFFF
        if (headerVersion != ProtocolConstants.LBO_HEADER_VERSION) {
            return LboParseResult.Invalid("Unsupported LBO header version: $headerVersion")
        }

        val hardwareId = buf.getShort(6).toInt() and 0xFFFF
        val fwVersionCode = buf.getInt(8).toLong() and 0xFFFFFFFFL
        val imageSize = buf.getInt(12).toLong() and 0xFFFFFFFFL
        if (imageSize <= 0L) {
            return LboParseResult.Invalid("Firmware image size must be > 0")
        }

        val expectedSha256 = bytes.copyOfRange(16, 48)
        val ecdsaSigRS = bytes.copyOfRange(48, 112)
        val metaLen = buf.getInt(112).toLong() and 0xFFFFFFFFL

        val expectedTotalSize = ProtocolConstants.LBO_HEADER_SIZE.toLong() + metaLen + imageSize
        if (expectedTotalSize != bytes.size.toLong()) {
            return LboParseResult.Invalid(
                "Bundle truncated or size mismatch: file=${bytes.size} bytes, expected=$expectedTotalSize bytes",
            )
        }

        val metaStart = ProtocolConstants.LBO_HEADER_SIZE
        val metaEnd = (metaStart + metaLen).toInt()
        val metadata = try {
            val jsonText = String(bytes, metaStart, metaEnd - metaStart, Charsets.UTF_8)
            val obj = JSONObject(jsonText)
            LboMetadata(
                version = obj.optString("version", ""),
                hwModel = obj.optString("hwModel", ""),
                releaseNotes = obj.optString("releaseNotes", ""),
                builtAt = obj.optString("builtAt", ""),
            )
        } catch (e: Exception) {
            return LboParseResult.Invalid("Invalid metadata JSON: ${e.message}")
        }

        val firmwareBytes = bytes.copyOfRange(metaEnd, bytes.size)
        val actualSha256 = MessageDigest.getInstance("SHA-256").digest(firmwareBytes)
        if (!actualSha256.contentEquals(expectedSha256)) {
            return LboParseResult.Invalid("Firmware payload SHA-256 mismatch (bundle corrupted)")
        }

        val canonicalRecord = buildCanonicalRecord(
            hardwareId = hardwareId,
            fwVersionCode = fwVersionCode,
            imageSize = imageSize,
            imageSha256 = expectedSha256,
        )
        val signatureValid = EcdsaVerifier.verifyRawRsSignature(
            message = canonicalRecord,
            rawRs = ecdsaSigRS,
            publicKey = publicKey,
        )

        return LboParseResult.Success(
            ParsedLboBundle(
                headerVersion = headerVersion,
                hardwareId = hardwareId,
                fwVersionCode = fwVersionCode,
                imageSize = imageSize,
                imageSha256 = expectedSha256,
                ecdsaSigRS = ecdsaSigRS,
                metadata = metadata,
                firmwareBytes = firmwareBytes,
                signatureValid = signatureValid,
                canonicalRecord = canonicalRecord,
            ),
        )
    }
}
