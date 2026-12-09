package com.lilbean.keychain.core.storage

import android.content.Context
import android.content.SharedPreferences
import com.lilbean.keychain.core.model.BatteryState
import com.lilbean.keychain.core.model.PersistedAppState
import com.lilbean.keychain.core.monitor.SeparationMonitorState

/**
 * Synchronous-safe SharedPreferences persistence so OS process recreation
 * immediately reconstructs paired device metadata, cached battery/FW info,
 * pause state, outage alert flag, and OTA reboot suppression window.
 */
class AppStateStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("lilbean_state_v1", Context.MODE_PRIVATE)

    fun load(): PersistedAppState {
        val address = prefs.getString(KEY_PAIRED_ADDRESS, null)
        val name = prefs.getString(KEY_PAIRED_NAME, null)
        val fwStr = prefs.getString(KEY_FW_STR, null)
        val fwCode = if (prefs.contains(KEY_FW_CODE)) prefs.getLong(KEY_FW_CODE, 0L) else null
        val batState = BatteryState.fromCode(prefs.getInt(KEY_BAT_STATE, BatteryState.UNKNOWN.code))
        val batMv = prefs.getInt(KEY_BAT_MV, 0)
        val lastConn = if (prefs.contains(KEY_LAST_CONNECTED)) prefs.getLong(KEY_LAST_CONNECTED, 0L) else null
        val pauseUntil = if (prefs.contains(KEY_PAUSE_UNTIL)) prefs.getLong(KEY_PAUSE_UNTIL, 0L) else null
        val disconnectedSince = if (prefs.contains(KEY_DISCONNECTED_SINCE)) {
            prefs.getLong(KEY_DISCONNECTED_SINCE, 0L)
        } else {
            null
        }
        val outageIssued = prefs.getBoolean(KEY_OUTAGE_ISSUED, false)
        val otaRebootUntil = if (prefs.contains(KEY_OTA_REBOOT_UNTIL)) {
            prefs.getLong(KEY_OTA_REBOOT_UNTIL, 0L)
        } else {
            null
        }
        val reducedMotion = prefs.getBoolean(KEY_REDUCED_MOTION, false)
        val isSim = prefs.getBoolean(KEY_IS_SIMULATED, false)
        val finderPhone = prefs.getString(KEY_FINDER_PHONE, "01849630774") ?: "01849630774"
        val obsidianSkin = prefs.getBoolean(KEY_OBSIDIAN_SKIN, false)
        val loveNotePreview = prefs.getString(KEY_LOVE_NOTE_PREVIEW, "FAVORITE HUMAN <3") ?: "FAVORITE HUMAN <3"
        val loveNoteSlot = prefs.getInt(KEY_LOVE_NOTE_SLOT, 0)
        val gotchaExprId = prefs.getInt(KEY_GOTCHA_EXPR_ID, com.lilbean.keychain.core.model.GotchaExpression.GOTCHA_ZERO.id)
        val gotchaShaderCode = prefs.getInt(KEY_GOTCHA_SHADER, com.lilbean.keychain.core.model.GotchaShader.NONE.code)
        val gotchaPackId = prefs.getInt(KEY_GOTCHA_PACK, com.lilbean.keychain.core.model.GotchaPack.ALL.id)
        val hbCombo = prefs.getString(
            KEY_COMBO_HEARTBEAT,
            com.lilbean.keychain.core.model.GotchaComboConfig.DEFAULT_HEARTBEAT.serialize(),
        ) ?: com.lilbean.keychain.core.model.GotchaComboConfig.DEFAULT_HEARTBEAT.serialize()
        val grCombo = prefs.getString(
            KEY_COMBO_GREETING,
            com.lilbean.keychain.core.model.GotchaComboConfig.DEFAULT_GREETING.serialize(),
        ) ?: com.lilbean.keychain.core.model.GotchaComboConfig.DEFAULT_GREETING.serialize()

        val toggles = com.lilbean.keychain.core.model.FeatureToggles(
            heartbeatSync = prefs.getBoolean(KEY_FEAT_HEARTBEAT, true),
            tamagotchiCare = prefs.getBoolean(KEY_FEAT_TAMAGOTCHI, true),
            micBlowPet = prefs.getBoolean(KEY_FEAT_MIC_BLOW, true),
            loveNotes = prefs.getBoolean(KEY_FEAT_LOVE_NOTES, true),
            decisionMaker = prefs.getBoolean(KEY_FEAT_DECISION, true),
            nightlight = prefs.getBoolean(KEY_FEAT_NIGHTLIGHT, true),
            ambientSleep = prefs.getBoolean(KEY_FEAT_AMBIENT_SLEEP, true),
            emergencySos = prefs.getBoolean(KEY_FEAT_EMERGENCY_SOS, true),
            separationAlert = prefs.getBoolean(KEY_FEAT_SEPARATION_ALERT, true),
        )

        return PersistedAppState(
            pairedDeviceAddress = address,
            pairedDeviceName = name,
            lastKnownFwVersionStr = fwStr,
            lastKnownFwVersionCode = fwCode,
            lastKnownBatteryState = batState,
            lastKnownBatteryMv = batMv,
            lastConnectedEpochMs = lastConn,
            pauseUntilEpochMs = pauseUntil,
            disconnectedSinceElapsedMs = disconnectedSince,
            outageAlertIssued = outageIssued,
            expectedOtaRebootUntilElapsedMs = otaRebootUntil,
            reducedMotionOverride = reducedMotion,
            isSimulatedDebug = isSim,
            customFinderPhone = finderPhone,
            obsidianNightSkin = obsidianSkin,
            lastLoveNotePreview = loveNotePreview,
            lastLoveNoteSlot = loveNoteSlot,
            gotchaExprId = gotchaExprId,
            gotchaShaderCode = gotchaShaderCode,
            gotchaPackId = gotchaPackId,
            heartbeatComboSerialized = hbCombo,
            greetingComboSerialized = grCombo,
            featureToggles = toggles,
        )
    }

    fun save(state: PersistedAppState) {
        prefs.edit().apply {
            putNullableString(KEY_PAIRED_ADDRESS, state.pairedDeviceAddress)
            putNullableString(KEY_PAIRED_NAME, state.pairedDeviceName)
            putNullableString(KEY_FW_STR, state.lastKnownFwVersionStr)
            putNullableLong(KEY_FW_CODE, state.lastKnownFwVersionCode)
            putInt(KEY_BAT_STATE, state.lastKnownBatteryState.code)
            putInt(KEY_BAT_MV, state.lastKnownBatteryMv)
            putNullableLong(KEY_LAST_CONNECTED, state.lastConnectedEpochMs)
            putNullableLong(KEY_PAUSE_UNTIL, state.pauseUntilEpochMs)
            putNullableLong(KEY_DISCONNECTED_SINCE, state.disconnectedSinceElapsedMs)
            putBoolean(KEY_OUTAGE_ISSUED, state.outageAlertIssued)
            putNullableLong(KEY_OTA_REBOOT_UNTIL, state.expectedOtaRebootUntilElapsedMs)
            putBoolean(KEY_REDUCED_MOTION, state.reducedMotionOverride)
            putBoolean(KEY_IS_SIMULATED, state.isSimulatedDebug)
            putString(KEY_FINDER_PHONE, state.customFinderPhone)
            putBoolean(KEY_OBSIDIAN_SKIN, state.obsidianNightSkin)
            putString(KEY_LOVE_NOTE_PREVIEW, state.lastLoveNotePreview)
            putInt(KEY_LOVE_NOTE_SLOT, state.lastLoveNoteSlot)
            putInt(KEY_GOTCHA_EXPR_ID, state.gotchaExprId)
            putInt(KEY_GOTCHA_SHADER, state.gotchaShaderCode)
            putInt(KEY_GOTCHA_PACK, state.gotchaPackId)
            putString(KEY_COMBO_HEARTBEAT, state.heartbeatComboSerialized)
            putString(KEY_COMBO_GREETING, state.greetingComboSerialized)
            putBoolean(KEY_FEAT_HEARTBEAT, state.featureToggles.heartbeatSync)
            putBoolean(KEY_FEAT_TAMAGOTCHI, state.featureToggles.tamagotchiCare)
            putBoolean(KEY_FEAT_MIC_BLOW, state.featureToggles.micBlowPet)
            putBoolean(KEY_FEAT_LOVE_NOTES, state.featureToggles.loveNotes)
            putBoolean(KEY_FEAT_DECISION, state.featureToggles.decisionMaker)
            putBoolean(KEY_FEAT_NIGHTLIGHT, state.featureToggles.nightlight)
            putBoolean(KEY_FEAT_AMBIENT_SLEEP, state.featureToggles.ambientSleep)
            putBoolean(KEY_FEAT_EMERGENCY_SOS, state.featureToggles.emergencySos)
            putBoolean(KEY_FEAT_SEPARATION_ALERT, state.featureToggles.separationAlert)
            apply()
        }
    }

    fun toMonitorState(persisted: PersistedAppState): SeparationMonitorState {
        return SeparationMonitorState(
            paired = persisted.isPaired,
            isAuthenticatedConnected = false, // Never assume live BLE link on process creation
            disconnectedSinceElapsedMs = persisted.disconnectedSinceElapsedMs,
            outageAlertIssued = persisted.outageAlertIssued,
            pauseUntilEpochMs = persisted.pauseUntilEpochMs,
            expectedOtaRebootUntilElapsedMs = persisted.expectedOtaRebootUntilElapsedMs,
        )
    }

    private fun SharedPreferences.Editor.putNullableString(key: String, value: String?) {
        if (value == null) remove(key) else putString(key, value)
    }

    private fun SharedPreferences.Editor.putNullableLong(key: String, value: Long?) {
        if (value == null) remove(key) else putLong(key, value)
    }

    companion object {
        private const val KEY_PAIRED_ADDRESS = "paired_address"
        private const val KEY_PAIRED_NAME = "paired_name"
        private const val KEY_FW_STR = "fw_str"
        private const val KEY_FW_CODE = "fw_code"
        private const val KEY_BAT_STATE = "bat_state"
        private const val KEY_BAT_MV = "bat_mv"
        private const val KEY_LAST_CONNECTED = "last_connected"
        private const val KEY_PAUSE_UNTIL = "pause_until"
        private const val KEY_DISCONNECTED_SINCE = "disconnected_since_elapsed"
        private const val KEY_OUTAGE_ISSUED = "outage_issued"
        private const val KEY_OTA_REBOOT_UNTIL = "ota_reboot_until_elapsed"
        private const val KEY_REDUCED_MOTION = "reduced_motion"
        private const val KEY_IS_SIMULATED = "is_simulated_debug"
        private const val KEY_FINDER_PHONE = "finder_phone"
        private const val KEY_OBSIDIAN_SKIN = "obsidian_night_skin"
        private const val KEY_LOVE_NOTE_PREVIEW = "love_note_preview"
        private const val KEY_LOVE_NOTE_SLOT = "love_note_slot"
        private const val KEY_GOTCHA_EXPR_ID = "gotcha_expr_id"
        private const val KEY_GOTCHA_SHADER = "gotcha_shader_code"
        private const val KEY_GOTCHA_PACK = "gotcha_pack_id"
        private const val KEY_COMBO_HEARTBEAT = "gotcha_combo_hb"
        private const val KEY_COMBO_GREETING = "gotcha_combo_gr"
        private const val KEY_FEAT_HEARTBEAT = "feat_heartbeat"
        private const val KEY_FEAT_TAMAGOTCHI = "feat_tamagotchi"
        private const val KEY_FEAT_MIC_BLOW = "feat_mic_blow"
        private const val KEY_FEAT_LOVE_NOTES = "feat_love_notes"
        private const val KEY_FEAT_DECISION = "feat_decision"
        private const val KEY_FEAT_NIGHTLIGHT = "feat_nightlight"
        private const val KEY_FEAT_AMBIENT_SLEEP = "feat_ambient_sleep"
        private const val KEY_FEAT_EMERGENCY_SOS = "feat_emergency_sos"
        private const val KEY_FEAT_SEPARATION_ALERT = "feat_separation_alert"
    }
}
