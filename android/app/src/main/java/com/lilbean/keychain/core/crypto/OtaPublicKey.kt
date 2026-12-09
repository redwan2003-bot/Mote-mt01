package com.lilbean.keychain.core.crypto

import java.security.KeyFactory
import java.security.PublicKey
import java.security.interfaces.ECPublicKey
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Factory-provisioned ECDSA P-256 (prime256v1 / secp256r1) PUBLIC KEY ONLY.
 * Exact copy of firmware/include/ota_public_key.h.
 * NEVER embed any private signing key in this repository or APK.
 */
object OtaPublicKey {
    const val OTA_SIGNING_PUBKEY_PEM: String =
        "-----BEGIN PUBLIC KEY-----\n" +
            "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEaT+5Fz/o7WeHhIWsmOURGbjJiAPG\n" +
            "nMMb8TKPhZtQfhtjeFV4jbLEtv2movn00ScRMO7EfvNAZW57cAGkNs2AaA==\n" +
            "-----END PUBLIC KEY-----\n"

    private const val SPKI_BASE64: String =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEaT+5Fz/o7WeHhIWsmOURGbjJiAPG" +
            "nMMb8TKPhZtQfhtjeFV4jbLEtv2movn00ScRMO7EfvNAZW57cAGkNs2AaA=="

    // Uncompressed SEC1 point (0x04 || X(32B) || Y(32B))
    val OTA_SIGNING_PUBKEY_RAW65: ByteArray = byteArrayOf(
        0x04.toByte(),
        0x69.toByte(), 0x3f.toByte(), 0xb9.toByte(), 0x17.toByte(), 0x3f.toByte(), 0xe8.toByte(), 0xed.toByte(), 0x67.toByte(),
        0x87.toByte(), 0x84.toByte(), 0x85.toByte(), 0xac.toByte(), 0x98.toByte(), 0xe5.toByte(), 0x11.toByte(), 0x19.toByte(),
        0xb8.toByte(), 0xc9.toByte(), 0x88.toByte(), 0x03.toByte(), 0xc6.toByte(), 0x9c.toByte(), 0xc3.toByte(), 0x1b.toByte(),
        0xf1.toByte(), 0x32.toByte(), 0x8f.toByte(), 0x85.toByte(), 0x9b.toByte(), 0x50.toByte(), 0x7e.toByte(), 0x1b.toByte(),
        0x63.toByte(), 0x78.toByte(), 0x55.toByte(), 0x78.toByte(), 0x8d.toByte(), 0xb2.toByte(), 0xc4.toByte(), 0xb6.toByte(),
        0xfd.toByte(), 0xa6.toByte(), 0xa2.toByte(), 0xf9.toByte(), 0xf4.toByte(), 0xd1.toByte(), 0x27.toByte(), 0x11.toByte(),
        0x30.toByte(), 0xee.toByte(), 0xc4.toByte(), 0x7e.toByte(), 0xf3.toByte(), 0x40.toByte(), 0x65.toByte(), 0x6e.toByte(),
        0x7b.toByte(), 0x70.toByte(), 0x01.toByte(), 0xa4.toByte(), 0x36.toByte(), 0xcd.toByte(), 0x80.toByte(), 0x68.toByte(),
    )

    val publicKey: ECPublicKey by lazy {
        val spkiBytes = Base64.getDecoder().decode(SPKI_BASE64)
        val key: PublicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(spkiBytes))
        key as ECPublicKey
    }
}
