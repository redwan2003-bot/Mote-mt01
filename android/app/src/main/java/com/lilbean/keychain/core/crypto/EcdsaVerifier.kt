package com.lilbean.keychain.core.crypto

import java.io.ByteArrayOutputStream
import java.security.PublicKey
import java.security.Signature

object EcdsaVerifier {

    /**
     * Converts raw 64-byte (r || s) big-endian unsigned scalars into ASN.1 DER
     * SEQUENCE { INTEGER r, INTEGER s } expected by JCA SHA256withECDSA.
     */
    fun rawRsToDer(rawRs: ByteArray): ByteArray {
        require(rawRs.size == 64) { "Expected 64-byte raw (r||s), got ${rawRs.size}" }
        val rEncoded = encodeAsn1UnsignedInt(rawRs.copyOfRange(0, 32))
        val sEncoded = encodeAsn1UnsignedInt(rawRs.copyOfRange(32, 64))
        val seqLen = rEncoded.size + sEncoded.size
        val out = ByteArrayOutputStream(seqLen + 3)
        out.write(0x30)
        if (seqLen < 128) {
            out.write(seqLen)
        } else {
            out.write(0x81)
            out.write(seqLen)
        }
        out.write(rEncoded)
        out.write(sEncoded)
        return out.toByteArray()
    }

    fun verifyRawRsSignature(
        message: ByteArray,
        rawRs: ByteArray,
        publicKey: PublicKey = OtaPublicKey.publicKey,
    ): Boolean {
        if (rawRs.size != 64) return false
        return try {
            val derSig = rawRsToDer(rawRs)
            val sig = Signature.getInstance("SHA256withECDSA")
            sig.initVerify(publicKey)
            sig.update(message)
            sig.verify(derSig)
        } catch (_: Exception) {
            false
        }
    }

    private fun encodeAsn1UnsignedInt(scalar: ByteArray): ByteArray {
        var start = 0
        while (start < scalar.size - 1 && scalar[start] == 0.toByte()) {
            start++
        }
        val trimmed = scalar.copyOfRange(start, scalar.size)
        val needsLeadingZero = (trimmed[0].toInt() and 0x80) != 0
        val len = trimmed.size + if (needsLeadingZero) 1 else 0
        val out = ByteArray(2 + len)
        out[0] = 0x02
        out[1] = len.toByte()
        if (needsLeadingZero) {
            out[2] = 0x00
            System.arraycopy(trimmed, 0, out, 3, trimmed.size)
        } else {
            System.arraycopy(trimmed, 0, out, 2, trimmed.size)
        }
        return out
    }
}
