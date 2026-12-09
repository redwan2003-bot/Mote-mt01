package com.lilbean.keychain.core.ota

import com.lilbean.keychain.core.model.BatteryState
import com.lilbean.keychain.core.model.ConnectionState
import com.lilbean.keychain.core.model.DeviceInfo
import com.lilbean.keychain.core.model.DeviceStatus
import com.lilbean.keychain.core.model.LinkAuthState
import com.lilbean.keychain.core.protocol.ProtocolConstants

data class PreflightCheckItem(
    val id: String,
    val label: String,
    val passed: Boolean,
    val detail: String,
)

data class OtaPreflightReport(
    val checks: List<PreflightCheckItem>,
) {
    val allPassed: Boolean get() = checks.isNotEmpty() && checks.all { it.passed }
    val blockers: List<PreflightCheckItem> get() = checks.filter { !it.passed }
}

object OtaPreflight {

    fun evaluate(
        bundle: ParsedLboBundle,
        connectionState: ConnectionState,
        deviceInfo: DeviceInfo?,
        deviceStatus: DeviceStatus?,
        negotiatedMtu: Int,
    ): OtaPreflightReport {
        val checks = mutableListOf<PreflightCheckItem>()

        // 1. Authenticated bonded owner on live connection
        val authPassed = connectionState == ConnectionState.CONNECTED &&
            deviceStatus?.linkAuthState == LinkAuthState.BONDED_OWNER_AUTH
        checks += PreflightCheckItem(
            id = "auth_owner",
            label = "Authenticated owner link",
            passed = authPassed,
            detail = when {
                connectionState != ConnectionState.CONNECTED -> "Lil Bean must be connected"
                deviceStatus == null -> "Device status not yet received"
                deviceStatus.linkAuthState != LinkAuthState.BONDED_OWNER_AUTH ->
                    "Link is ${deviceStatus.linkAuthState.label}; bonded owner authentication required"
                else -> "Authenticated bonded owner"
            },
        )

        // 2. MTU >= 128
        val mtuPassed = negotiatedMtu >= ProtocolConstants.MIN_ATT_MTU
        checks += PreflightCheckItem(
            id = "att_mtu",
            label = "BLE MTU >= ${ProtocolConstants.MIN_ATT_MTU}",
            passed = mtuPassed,
            detail = if (mtuPassed) "Negotiated MTU $negotiatedMtu bytes" else "MTU $negotiatedMtu is below ${ProtocolConstants.MIN_ATT_MTU} bytes",
        )

        // 3. Hardware ID match (0x4C42 / ESP32C3-ST7789 & legacy SH1106)
        val expectedHwId = deviceInfo?.hardwareId ?: ProtocolConstants.HARDWARE_ID
        val hwIdMatch = bundle.hardwareId == ProtocolConstants.HARDWARE_ID && bundle.hardwareId == expectedHwId
        val devModel = deviceInfo?.hwModelStr ?: ProtocolConstants.HW_MODEL_EXPECTED
        val modelMatch = bundle.metadata.hwModel.isBlank() ||
            bundle.metadata.hwModel == devModel ||
            (bundle.metadata.hwModel in ProtocolConstants.HW_MODELS_COMPATIBLE && devModel in ProtocolConstants.HW_MODELS_COMPATIBLE)
        val hwPassed = hwIdMatch && modelMatch
        checks += PreflightCheckItem(
            id = "hardware_match",
            label = "Hardware compatibility (0x4C42)",
            passed = hwPassed,
            detail = if (hwPassed) {
                "Matches $devModel (0x4C42 • 1.69\" ST7789V IPS + MAX98357A)"
            } else {
                "Bundle hardware 0x${bundle.hardwareId.toString(16).uppercase()} (${bundle.metadata.hwModel}) does not match 0x4C42"
            },
        )

        // 4. Version policy: target > installed
        val installedCode = deviceInfo?.fwVersionCode
        val versionPassed = installedCode != null && bundle.fwVersionCode > installedCode
        checks += PreflightCheckItem(
            id = "version_policy",
            label = "Target version > installed",
            passed = versionPassed,
            detail = when {
                installedCode == null -> "Installed firmware version unknown"
                bundle.fwVersionCode > installedCode ->
                    "Upgrade ${deviceInfo.fwVersionStr} ($installedCode) -> ${bundle.metadata.version.ifBlank { bundle.fwVersionCode.toString() }} (${bundle.fwVersionCode})"
                else ->
                    "Target ${bundle.fwVersionCode} is not newer than installed $installedCode"
            },
        )

        // 5. Image size <= maxOtaSlotSize
        val maxSlot = deviceInfo?.maxOtaSlotSize ?: 0L
        val sizePassed = deviceInfo != null && bundle.imageSize in 1L..maxSlot
        checks += PreflightCheckItem(
            id = "image_size",
            label = "Firmware size within OTA slot",
            passed = sizePassed,
            detail = if (deviceInfo == null) {
                "Device partition size unknown"
            } else if (sizePassed) {
                "${bundle.imageSize} / $maxSlot bytes"
            } else {
                "Image ${bundle.imageSize} bytes exceeds device OTA slot ($maxSlot bytes)"
            },
        )

        // 6. Local ECDSA P-256 signature valid
        checks += PreflightCheckItem(
            id = "ecdsa_signature",
            label = "ECDSA P-256 signature valid",
            passed = bundle.signatureValid,
            detail = if (bundle.signatureValid) {
                "Verified against factory Lil Bean public key"
            } else {
                "Signature verification failed — untrusted or tampered .lbo bundle"
            },
        )

        // 7. Battery readiness: explicit preflight blocker if UNKNOWN or LOW (< 3700 mV)
        val batState = deviceStatus?.batteryState ?: BatteryState.UNKNOWN
        val batMv = deviceStatus?.batteryMv ?: 0
        val batteryPassed = batState == BatteryState.OK && batMv >= ProtocolConstants.OTA_MIN_MV
        val batteryDetail = when {
            deviceStatus == null -> "Blocker: Battery state unavailable"
            batState == BatteryState.UNKNOWN ->
                "Blocker: Battery state is Unknown (no charger pin exists; cannot verify safe power)"
            batState == BatteryState.LOW || batMv < ProtocolConstants.OTA_MIN_MV ->
                "Blocker: Battery is Low (${batMv} mV; minimum ${ProtocolConstants.OTA_MIN_MV} mV required)"
            else -> "Battery OK ($batMv mV >= ${ProtocolConstants.OTA_MIN_MV} mV)"
        }
        checks += PreflightCheckItem(
            id = "battery_ok",
            label = "Battery OK (>= ${ProtocolConstants.OTA_MIN_MV} mV)",
            passed = batteryPassed,
            detail = batteryDetail,
        )

        return OtaPreflightReport(checks = checks)
    }
}
