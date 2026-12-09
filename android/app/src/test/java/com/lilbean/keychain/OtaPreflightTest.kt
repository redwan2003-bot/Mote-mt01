package com.lilbean.keychain

import com.lilbean.keychain.core.model.BatteryState
import com.lilbean.keychain.core.model.ConnectionState
import com.lilbean.keychain.core.model.DeviceInfo
import com.lilbean.keychain.core.model.DeviceMode
import com.lilbean.keychain.core.model.DeviceStatus
import com.lilbean.keychain.core.model.LinkAuthState
import com.lilbean.keychain.core.ota.LboMetadata
import com.lilbean.keychain.core.ota.OtaPreflight
import com.lilbean.keychain.core.ota.ParsedLboBundle
import com.lilbean.keychain.core.protocol.ProtocolConstants
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OtaPreflightTest {

    private fun sampleBundle(
        hardwareId: Int = ProtocolConstants.HARDWARE_ID,
        fwVersionCode: Long = 10002L,
        imageSize: Long = 100_000L,
        hwModel: String = ProtocolConstants.HW_MODEL_EXPECTED,
        signatureValid: Boolean = true,
    ) = ParsedLboBundle(
        headerVersion = 1,
        hardwareId = hardwareId,
        fwVersionCode = fwVersionCode,
        imageSize = imageSize,
        imageSha256 = ByteArray(32),
        ecdsaSigRS = ByteArray(64),
        metadata = LboMetadata(
            version = "1.0.2",
            hwModel = hwModel,
            releaseNotes = "Fix BLE timing",
            builtAt = "2026-11-25T00:00:00Z",
        ),
        firmwareBytes = ByteArray(16),
        signatureValid = signatureValid,
        canonicalRecord = ByteArray(46),
    )

    private fun sampleInfo(
        hardwareId: Int = ProtocolConstants.HARDWARE_ID,
        fwVersionCode: Long = 10000L,
        maxOtaSlotSize: Long = 0x1F0000L,
    ) = DeviceInfo(
        protocolVersion = 1,
        hardwareId = hardwareId,
        fwVersionCode = fwVersionCode,
        fwVersionStr = "1.0.0",
        hwModelStr = ProtocolConstants.HW_MODEL_EXPECTED,
        maxOtaSlotSize = maxOtaSlotSize,
        flags = ProtocolConstants.FLAG_OWNER_BONDED,
    )

    private fun sampleStatus(
        batteryState: BatteryState = BatteryState.OK,
        batteryMv: Int = 3950,
        linkAuthState: LinkAuthState = LinkAuthState.BONDED_OWNER_AUTH,
    ) = DeviceStatus(
        protocolVersion = 1,
        batteryState = batteryState,
        linkAuthState = linkAuthState,
        deviceMode = DeviceMode.NORMAL_PET,
        batteryMv = batteryMv,
        activeOtaSlot = 0,
        pendingVerify = false,
        uptimeSec = 100L,
        ownerTag = ByteArray(8),
    )

    @Test
    fun allChecksPass_whenAuthenticatedHwMatchVersionNewerSigValidBatteryOk() {
        val report = OtaPreflight.evaluate(
            bundle = sampleBundle(),
            connectionState = ConnectionState.CONNECTED,
            deviceInfo = sampleInfo(),
            deviceStatus = sampleStatus(),
            negotiatedMtu = 247,
        )
        assertTrue(report.allPassed)
        assertTrue(report.blockers.isEmpty())
    }

    @Test
    fun hardwareMismatch_blocksOta() {
        val report = OtaPreflight.evaluate(
            bundle = sampleBundle(hardwareId = 0x9999),
            connectionState = ConnectionState.CONNECTED,
            deviceInfo = sampleInfo(),
            deviceStatus = sampleStatus(),
            negotiatedMtu = 247,
        )
        assertFalse(report.allPassed)
        assertTrue(report.blockers.any { it.id == "hardware_match" })
    }

    @Test
    fun versionPolicy_sameOrOlderVersionBlocksOta() {
        val equalReport = OtaPreflight.evaluate(
            bundle = sampleBundle(fwVersionCode = 10000L),
            connectionState = ConnectionState.CONNECTED,
            deviceInfo = sampleInfo(fwVersionCode = 10000L),
            deviceStatus = sampleStatus(),
            negotiatedMtu = 247,
        )
        assertFalse(equalReport.allPassed)
        assertTrue(equalReport.blockers.any { it.id == "version_policy" })

        val olderReport = OtaPreflight.evaluate(
            bundle = sampleBundle(fwVersionCode = 9999L),
            connectionState = ConnectionState.CONNECTED,
            deviceInfo = sampleInfo(fwVersionCode = 10000L),
            deviceStatus = sampleStatus(),
            negotiatedMtu = 247,
        )
        assertFalse(olderReport.allPassed)
        assertTrue(olderReport.blockers.any { it.id == "version_policy" })
    }

    @Test
    fun batteryUnknownOrLow_areExplicitPreflightBlockers() {
        val unknownReport = OtaPreflight.evaluate(
            bundle = sampleBundle(),
            connectionState = ConnectionState.CONNECTED,
            deviceInfo = sampleInfo(),
            deviceStatus = sampleStatus(batteryState = BatteryState.UNKNOWN, batteryMv = 0),
            negotiatedMtu = 247,
        )
        assertFalse(unknownReport.allPassed)
        val unknownBlocker = unknownReport.blockers.first { it.id == "battery_ok" }
        assertTrue(unknownBlocker.detail.contains("Unknown", ignoreCase = true))

        val lowStateReport = OtaPreflight.evaluate(
            bundle = sampleBundle(),
            connectionState = ConnectionState.CONNECTED,
            deviceInfo = sampleInfo(),
            deviceStatus = sampleStatus(batteryState = BatteryState.LOW, batteryMv = 3550),
            negotiatedMtu = 247,
        )
        assertFalse(lowStateReport.allPassed)
        assertTrue(lowStateReport.blockers.any { it.id == "battery_ok" })

        val lowMvEvenIfOkFlagReport = OtaPreflight.evaluate(
            bundle = sampleBundle(),
            connectionState = ConnectionState.CONNECTED,
            deviceInfo = sampleInfo(),
            deviceStatus = sampleStatus(batteryState = BatteryState.OK, batteryMv = 3699),
            negotiatedMtu = 247,
        )
        assertFalse(lowMvEvenIfOkFlagReport.allPassed)
        assertTrue(lowMvEvenIfOkFlagReport.blockers.any { it.id == "battery_ok" })
    }

    @Test
    fun badSignatureSmallMtuOrUnauthenticated_blockOta() {
        val report = OtaPreflight.evaluate(
            bundle = sampleBundle(signatureValid = false, imageSize = 0x300000L),
            connectionState = ConnectionState.CONNECTED,
            deviceInfo = sampleInfo(),
            deviceStatus = sampleStatus(linkAuthState = LinkAuthState.UNAUTHENTICATED),
            negotiatedMtu = 64,
        )
        assertFalse(report.allPassed)
        val ids = report.blockers.map { it.id }.toSet()
        assertTrue("auth_owner" in ids)
        assertTrue("att_mtu" in ids)
        assertTrue("image_size" in ids)
        assertTrue("ecdsa_signature" in ids)
    }
}
