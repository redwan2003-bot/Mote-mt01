package com.lilbean.keychain.core.model

enum class ConnectionState {
    DISCONNECTED,
    RECONNECTING,
    CONNECTED,
}

enum class BatteryState(val code: Int, val label: String) {
    UNKNOWN(0, "Unknown"),
    OK(1, "OK"),
    LOW(2, "Low");

    companion object {
        fun fromCode(code: Int): BatteryState = entries.firstOrNull { it.code == code } ?: UNKNOWN
    }
}

enum class LinkAuthState(val code: Int, val label: String) {
    UNAUTHENTICATED(0, "Unauthenticated"),
    BONDED_OWNER_AUTH(1, "Authenticated Owner"),
    PAIRING_WINDOW_OPEN(2, "Pairing Window Open");

    companion object {
        fun fromCode(code: Int): LinkAuthState = entries.firstOrNull { it.code == code } ?: UNAUTHENTICATED
    }
}

enum class DeviceMode(val code: Int, val label: String) {
    ONBOARDING(0, "Onboarding"),
    NORMAL_PET(1, "Normal Pet"),
    FINDER_LOST(2, "Finder Lost"),
    LOW_BAT_ALERT(3, "Low Battery Alert"),
    OTA_CONFIRM_WAIT(4, "Awaiting Touch Confirm"),
    OTA_RECEIVING(5, "Receiving Firmware"),
    OTA_VERIFYING(6, "Verifying Firmware"),
    OTA_REBOOTING(7, "Rebooting");

    companion object {
        fun fromCode(code: Int): DeviceMode = entries.firstOrNull { it.code == code } ?: ONBOARDING
    }
}

enum class OtaState(val code: Int, val label: String) {
    IDLE(0, "Idle"),
    AWAITING_TOUCH_CONFIRM(1, "Awaiting Touch Confirm"),
    RECEIVING(2, "Receiving"),
    VERIFYING(3, "Verifying"),
    REBOOTING(4, "Rebooting"),
    ERROR(5, "Error");

    companion object {
        fun fromCode(code: Int): OtaState = entries.firstOrNull { it.code == code } ?: ERROR
    }
}

enum class OtaErrorCode(val code: Int, val message: String) {
    OK(0, "OK"),
    ERR_UNAUTHENTICATED(1, "Phone is not authenticated as the bonded owner"),
    ERR_MTU_TOO_SMALL(2, "BLE MTU is below 128 bytes"),
    ERR_HW_MISMATCH(3, "Hardware ID does not match Lil Bean (0x4C42)"),
    ERR_VERSION_POLICY(4, "Target version must be newer than installed firmware"),
    ERR_IMAGE_SIZE(5, "Firmware image size exceeds device OTA partition"),
    ERR_BATTERY_LOW(6, "Lil Bean battery is too low for firmware update (< 3700 mV)"),
    ERR_BATTERY_UNKNOWN(7, "Lil Bean battery state is unknown; cannot safely flash"),
    ERR_BAD_SIGNATURE(8, "ECDSA P-256 signature verification failed"),
    ERR_TOUCH_TIMEOUT(9, "Touch confirmation timed out on Lil Bean (45s)"),
    ERR_TOUCH_DENIED(10, "Update confirmation was cancelled on Lil Bean"),
    ERR_SESSION_MISMATCH(11, "OTA session ID mismatch"),
    ERR_OFFSET_MISMATCH(12, "OTA chunk offset mismatch"),
    ERR_FLASH_WRITE(13, "Flash write error on Lil Bean"),
    ERR_HASH_MISMATCH(14, "Post-write SHA-256 verification failed on Lil Bean"),
    ERR_OTA_ACTIVATE(15, "Failed to activate new OTA boot partition"),
    ERR_BUSY(16, "Lil Bean is already in an OTA session");

    companion object {
        fun fromCode(code: Int): OtaErrorCode = entries.firstOrNull { it.code == code } ?: ERR_FLASH_WRITE
    }
}

enum class BeanMood(val id: Int, val label: String) {
    NORMAL(0, "Normal"),
    HAPPY(1, "Happy"),
    SURPRISED(2, "Surprised"),
    SLEEPY(3, "Sleepy"),
    ANGRY(4, "Angry"),
    SAD(5, "Sad"),
    EXCITED(6, "Excited"),
    LOVE(7, "Love"),
    SUSPICIOUS(8, "Suspicious");

    companion object {
        fun fromId(id: Int): BeanMood = entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

enum class GotchaExpression(val id: Int, val shortLabel: String, val fullName: String) {
    SLEEPY(0, "SLEEPY", "Sleepy Slits"),
    AWAKE(1, "AWAKE", "Cyber Discs"),
    BLINK(2, "BLINK", "Visor Blink"),
    HAPPY(3, "HAPPY", "Happy Chevrons"),
    WINK(4, "WINK", "Playful Wink"),
    GOTCHA_ZERO(5, "GOTCHA", "Gotcha 0-0"),
    WINGED_MECHA(6, "MECHA", "Winged Mecha"),
    STAR_EYES(7, "STAR", "Shuriken Stars"),
    SPARKLE_PUPIL(8, "SPARKLE", "Sparkle Discs"),
    HYPNOTIC_RINGS(9, "HYPNO", "Hypnotic Rings"),
    BORED_LIDS(10, "BORED", "Bored Lids"),
    CYBER_SHADES(11, "SHADES", "Cyber Shades"),
    SMUG_SMIRK(12, "SMIRK", "Smug Smirk"),
    MECHA_TRIANGLES(13, "WEDGE", "Mecha Wedges"),
    CAPSULE_SLANT(14, "SLANT", "Slant Capsules"),
    FLAME_CROWN(15, "FLAME", "Flame Crown"),
    CRYING_MELT(16, "MELT", "Crying Melt"),
    SKEPTICAL_BROW(17, "BROW", "Skeptical Brow"),
    ROBO_SLITS(18, "SLITS", "Robo Slits"),
    MINIMAL_DOTS(19, "DOTS", "Minimal Dots");

    companion object {
        fun fromId(id: Int): GotchaExpression = entries.firstOrNull { it.id == id } ?: GOTCHA_ZERO
    }
}

enum class GotchaShader(val code: Int, val label: String) {
    NONE(0, "SOLID"),
    SCANLINE(1, "SCANLINE"),
    DOT_MATRIX(2, "DOT-MATRIX"),
    AUTO_ECO(3, "AUTO-ECO");

    companion object {
        fun fromCode(code: Int): GotchaShader = entries.firstOrNull { it.code == code } ?: NONE
    }
}

enum class GotchaPack(val id: Int, val label: String, val expressions: List<GotchaExpression>) {
    ALL(0, "ALL (20)", GotchaExpression.entries),
    POOKIE(
        1,
        "POOKIE",
        listOf(
            GotchaExpression.AWAKE,
            GotchaExpression.HAPPY,
            GotchaExpression.WINK,
            GotchaExpression.STAR_EYES,
            GotchaExpression.SPARKLE_PUPIL,
            GotchaExpression.SLEEPY,
        ),
    ),
    CYBER(
        2,
        "CYBER",
        listOf(
            GotchaExpression.GOTCHA_ZERO,
            GotchaExpression.WINGED_MECHA,
            GotchaExpression.CYBER_SHADES,
            GotchaExpression.MECHA_TRIANGLES,
            GotchaExpression.ROBO_SLITS,
            GotchaExpression.HYPNOTIC_RINGS,
        ),
    ),
    MEME(
        3,
        "MEME",
        listOf(
            GotchaExpression.SMUG_SMIRK,
            GotchaExpression.BORED_LIDS,
            GotchaExpression.SKEPTICAL_BROW,
            GotchaExpression.CRYING_MELT,
            GotchaExpression.FLAME_CROWN,
            GotchaExpression.MINIMAL_DOTS,
        ),
    );

    companion object {
        fun fromId(id: Int): GotchaPack = entries.firstOrNull { it.id == id } ?: ALL
    }
}

data class GotchaComboConfig(
    val slot: Int, // 0 = Heartbeat Combo, 1 = Greeting/Pet Combo
    val steps: List<GotchaExpression>,
    val stepDuration100ms: Int = 6,
    val shaderOverride: Int = 0xFF, // 0..2 or 0xFF = keep active shader
) {
    fun serialize(): String = buildString {
        append(steps.take(4).joinToString(",") { it.id.toString() })
        append("|")
        append(stepDuration100ms.coerceIn(3, 15))
        append("|")
        append(shaderOverride and 0xFF)
    }

    companion object {
        val DEFAULT_HEARTBEAT = GotchaComboConfig(
            slot = 0,
            steps = listOf(
                GotchaExpression.WINK,
                GotchaExpression.STAR_EYES,
                GotchaExpression.FLAME_CROWN,
                GotchaExpression.HAPPY,
            ),
            stepDuration100ms = 6,
            shaderOverride = 0xFF,
        )

        val DEFAULT_GREETING = GotchaComboConfig(
            slot = 1,
            steps = listOf(
                GotchaExpression.AWAKE,
                GotchaExpression.SPARKLE_PUPIL,
                GotchaExpression.HAPPY,
            ),
            stepDuration100ms = 5,
            shaderOverride = 0xFF,
        )

        fun deserialize(slot: Int, raw: String?): GotchaComboConfig {
            val fallback = if (slot == 0) DEFAULT_HEARTBEAT else DEFAULT_GREETING
            if (raw.isNullOrBlank()) return fallback
            val parts = raw.split("|")
            val parsedSteps = parts.getOrNull(0)
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull()?.let(GotchaExpression::fromId) }
                ?.take(4)
                .orEmpty()
            if (parsedSteps.size < 2) return fallback
            val dur = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(3, 15) ?: fallback.stepDuration100ms
            val sh = parts.getOrNull(2)?.toIntOrNull()?.and(0xFF) ?: 0xFF
            return GotchaComboConfig(slot = slot, steps = parsedSteps, stepDuration100ms = dur, shaderOverride = sh)
        }
    }
}

data class DeviceInfo(
    val protocolVersion: Int,
    val hardwareId: Int,
    val fwVersionCode: Long,
    val fwVersionStr: String,
    val hwModelStr: String,
    val maxOtaSlotSize: Long,
    val flags: Int,
) {
    val ownerBonded: Boolean get() = (flags and 0x01) != 0
    val pairingWindowOpen: Boolean get() = (flags and 0x02) != 0
    val batDividerPopulated: Boolean get() = (flags and 0x04) != 0
    val rollbackEnabled: Boolean get() = (flags and 0x08) != 0
}

object BatteryLevelHelper {
    private val LIPO_1S_LUT = arrayOf(
        4200 to 100,
        4150 to 95,
        4100 to 90,
        4030 to 80,
        3950 to 70,
        3880 to 60,
        3830 to 50,
        3780 to 40,
        3740 to 30,
        3700 to 20,
        3650 to 12,
        3550 to 5,
        3500 to 1,
        3400 to 0
    )

    fun mvToPercentage(batteryMv: Int, batteryState: BatteryState): Int {
        if (batteryState == BatteryState.UNKNOWN || batteryMv <= 0) return -1
        if (batteryMv >= LIPO_1S_LUT.first().first) return 100
        if (batteryMv <= LIPO_1S_LUT.last().first) return 0
        for (i in 0 until LIPO_1S_LUT.size - 1) {
            val high = LIPO_1S_LUT[i]
            val low = LIPO_1S_LUT[i + 1]
            if (batteryMv >= low.first) {
                val vHigh = high.first
                val vLow = low.first
                val pHigh = high.second
                val pLow = low.second
                val pct = pLow + ((batteryMv - vLow) * (pHigh - pLow)) / (vHigh - vLow)
                return pct.coerceIn(0, 100)
            }
        }
        return 0
    }
}

data class DeviceStatus(
    val protocolVersion: Int,
    val batteryState: BatteryState,
    val linkAuthState: LinkAuthState,
    val deviceMode: DeviceMode,
    val batteryMv: Int,
    val activeOtaSlot: Int,
    val pendingVerify: Boolean,
    val uptimeSec: Long,
    val ownerTag: ByteArray,
    val activeExprId: Int = GotchaExpression.GOTCHA_ZERO.id,
    val activeShaderMode: Int = GotchaShader.NONE.code,
    val activePackId: Int = GotchaPack.ALL.id,
) {
    val batteryPercentage: Int get() = BatteryLevelHelper.mvToPercentage(batteryMv, batteryState)
    val activeGotchaExpression: GotchaExpression get() = GotchaExpression.fromId(activeExprId)
    val activeGotchaShader: GotchaShader get() = GotchaShader.fromCode(activeShaderMode)
    val activeGotchaPack: GotchaPack get() = GotchaPack.fromId(activePackId)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DeviceStatus) return false
        return protocolVersion == other.protocolVersion &&
            batteryState == other.batteryState &&
            linkAuthState == other.linkAuthState &&
            deviceMode == other.deviceMode &&
            batteryMv == other.batteryMv &&
            activeOtaSlot == other.activeOtaSlot &&
            pendingVerify == other.pendingVerify &&
            uptimeSec == other.uptimeSec &&
            ownerTag.contentEquals(other.ownerTag) &&
            activeExprId == other.activeExprId &&
            activeShaderMode == other.activeShaderMode &&
            activePackId == other.activePackId
    }

    override fun hashCode(): Int {
        var result = protocolVersion
        result = 31 * result + batteryState.hashCode()
        result = 31 * result + linkAuthState.hashCode()
        result = 31 * result + deviceMode.hashCode()
        result = 31 * result + batteryMv
        result = 31 * result + activeOtaSlot
        result = 31 * result + pendingVerify.hashCode()
        result = 31 * result + uptimeSec.hashCode()
        result = 31 * result + ownerTag.contentHashCode()
        result = 31 * result + activeExprId
        result = 31 * result + activeShaderMode
        result = 31 * result + activePackId
        return result
    }
}

data class OwnerCtrlResponse(
    val opcode: Int,
    val status: Int,
) {
    val isOk: Boolean get() = status == 0
}

data class OtaAck(
    val otaState: OtaState,
    val errorCode: OtaErrorCode,
    val sessionId: Long,
    val nextAcceptedOffset: Long,
    val maxChunkPayload: Int,
)

data class FeatureToggles(
    val heartbeatSync: Boolean = true,
    val tamagotchiCare: Boolean = true,
    val micBlowPet: Boolean = true,
    val loveNotes: Boolean = true,
    val decisionMaker: Boolean = true,
    val nightlight: Boolean = true,
    val ambientSleep: Boolean = true,
    val emergencySos: Boolean = true,
    val separationAlert: Boolean = true,
) {
    fun toBitmask(): Int {
        var flags = 0
        if (heartbeatSync) flags = flags or (1 shl 0)
        if (tamagotchiCare) flags = flags or (1 shl 1)
        if (micBlowPet) flags = flags or (1 shl 2)
        if (loveNotes) flags = flags or (1 shl 3)
        if (decisionMaker) flags = flags or (1 shl 4)
        if (nightlight) flags = flags or (1 shl 5)
        if (ambientSleep) flags = flags or (1 shl 6)
        if (emergencySos) flags = flags or (1 shl 7)
        return flags
    }
}

data class PersistedAppState(
    val pairedDeviceAddress: String? = null,
    val pairedDeviceName: String? = null,
    val lastKnownFwVersionStr: String? = null,
    val lastKnownFwVersionCode: Long? = null,
    val lastKnownBatteryState: BatteryState = BatteryState.UNKNOWN,
    val lastKnownBatteryMv: Int = 0,
    val lastConnectedEpochMs: Long? = null,
    val pauseUntilEpochMs: Long? = null,
    val disconnectedSinceElapsedMs: Long? = null,
    val outageAlertIssued: Boolean = false,
    val expectedOtaRebootUntilElapsedMs: Long? = null,
    val reducedMotionOverride: Boolean = false,
    val isSimulatedDebug: Boolean = false,
    val customFinderPhone: String = "01849630774",
    val obsidianNightSkin: Boolean = false,
    val lastLoveNotePreview: String = "FAVORITE HUMAN <3",
    val lastLoveNoteSlot: Int = 0,
    val gotchaExprId: Int = GotchaExpression.GOTCHA_ZERO.id,
    val gotchaShaderCode: Int = GotchaShader.NONE.code,
    val gotchaPackId: Int = GotchaPack.ALL.id,
    val heartbeatComboSerialized: String = GotchaComboConfig.DEFAULT_HEARTBEAT.serialize(),
    val greetingComboSerialized: String = GotchaComboConfig.DEFAULT_GREETING.serialize(),
    val featureToggles: FeatureToggles = FeatureToggles(),
) {
    val lastKnownBatteryPercentage: Int get() = BatteryLevelHelper.mvToPercentage(lastKnownBatteryMv, lastKnownBatteryState)
    val isPaired: Boolean get() = !pairedDeviceAddress.isNullOrBlank()
}
