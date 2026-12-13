package com.lilbean.keychain.core.protocol

import java.util.UUID

object ProtocolConstants {
    val SERVICE_UUID: UUID = UUID.fromString("7a1b0001-4c69-6c42-6561-6e5f76310000")
    val CHAR_DEVICE_INFO_UUID: UUID = UUID.fromString("7a1b0002-4c69-6c42-6561-6e5f76310000")
    val CHAR_STATUS_UUID: UUID = UUID.fromString("7a1b0003-4c69-6c42-6561-6e5f76310000")
    val CHAR_OWNER_CTRL_UUID: UUID = UUID.fromString("7a1b0004-4c69-6c42-6561-6e5f76310000")
    val CHAR_OTA_CTRL_UUID: UUID = UUID.fromString("7a1b0005-4c69-6c42-6561-6e5f76310000")
    val CHAR_OTA_DATA_UUID: UUID = UUID.fromString("7a1b0006-4c69-6c42-6561-6e5f76310000")
    val CHAR_OTA_ACK_UUID: UUID = UUID.fromString("7a1b0007-4c69-6c42-6561-6e5f76310000")
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    const val PROTOCOL_VERSION: Int = 1
    const val HARDWARE_ID: Int = 0x4C42
    const val HW_MODEL_EXPECTED: String = "ESP32S3-MOTE"
    val HW_MODELS_COMPATIBLE: Set<String> = setOf("ESP32S3-MOTE", "ESP32C3-ST7789", "ESP32C3-SH1106")

    const val DEVICE_INFO_SIZE: Int = 48
    const val STATUS_SIZE: Int = 20
    const val STATUS_V2_SIZE: Int = 22
    const val OWNER_CTRL_INDICATE_SIZE: Int = 2
    const val OTA_ACK_SIZE: Int = 12

    const val OWNER_OP_HEARTBEAT_ACK: Int = 0x01
    const val OWNER_OP_SET_MOOD: Int = 0x02
    const val OWNER_OP_UNPAIR_OWNER: Int = 0x03
    const val OWNER_OP_PING_FIND: Int = 0x05
    const val OWNER_OP_SET_FINDER_PHONE: Int = 0x06
    const val OWNER_OP_HEARTBEAT_SEND: Int = 0x07
    const val OWNER_OP_HEARTBEAT_RETURN: Int = 0x08
    const val OWNER_OP_SET_LOVE_NOTE: Int = 0x09
    const val OWNER_OP_SET_DECISION_ITEMS: Int = 0x0B
    const val OWNER_OP_TRIGGER_NIGHTLIGHT: Int = 0x0D
    const val OWNER_OP_SET_FEATURE_FLAGS: Int = 0x0F
    const val OWNER_OP_SET_SHADER: Int = 0x13
    const val OWNER_OP_SET_PACK: Int = 0x14
    const val OWNER_OP_SET_COMBO: Int = 0x15
    const val OWNER_OP_SET_WIFI_CREDS: Int = 0x16
    const val OWNER_OP_SET_SERVER_TARGET: Int = 0x17
    const val OWNER_OP_SET_SERVER_MONITOR: Int = 0x18
    const val OWNER_OP_VIDEO_FRAME: Int = 0x19
    const val OWNER_OP_EMERGENCY_SOS: Int = 0x1E

    const val OWNER_SET_FINDER_PHONE_SIZE: Int = 21
    const val OWNER_SET_LOVE_NOTE_SIZE: Int = 50
    const val OWNER_SET_DECISION_SIZE: Int = 130
    const val OWNER_NIGHTLIGHT_SIZE: Int = 2
    const val OWNER_SET_SHADER_SIZE: Int = 3
    const val OWNER_SET_PACK_SIZE: Int = 2
    const val OWNER_SET_COMBO_SIZE: Int = 10
    const val OWNER_SET_WIFI_CREDS_SIZE: Int = 65
    const val OWNER_SET_SERVER_TARGET_SIZE: Int = 84
    const val OWNER_SET_SERVER_MONITOR_SIZE: Int = 2

    const val MOOD_FLAG_LIVE_ONLY: Int = 0x01
    const val COMBO_FLAG_PREVIEW: Int = 0x01
    const val COMBO_FLAG_SAVE_NVS: Int = 0x02
    const val COMBO_SHADER_KEEP: Int = 0xFF

    const val VIDEO_FRAME_BYTES: Int = 1024
    const val VIDEO_FLAG_RLE: Int = 0x01
    const val VIDEO_FLAG_COMMIT: Int = 0x02
    const val VIDEO_FLAG_CLEAR: Int = 0x04
    const val VIDEO_FLAG_NO_ACK: Int = 0x08

    const val OWNER_STATUS_OK: Int = 0
    const val OWNER_STATUS_ERR_AUTH: Int = 1
    const val OWNER_STATUS_ERR_ARG: Int = 2

    const val OTA_OP_BEGIN: Int = 0x10
    const val OTA_OP_FINISH: Int = 0x11
    const val OTA_OP_ABORT: Int = 0x12

    const val OTA_BEGIN_SIZE: Int = 111
    const val OTA_FINISH_SIZE: Int = 9
    const val OTA_ABORT_SIZE: Int = 5
    const val OTA_DATA_HEADER_SIZE: Int = 8
    const val OTA_DATA_MAX_PAYLOAD: Int = 496

    const val MIN_ATT_MTU: Int = 128
    const val REQUESTED_ATT_MTU: Int = 517
    const val OTA_MIN_MV: Int = 3700

    const val FLAG_OWNER_BONDED: Int = 0x01
    const val FLAG_PAIRING_WINDOW_OPEN: Int = 0x02
    const val FLAG_BAT_DIVIDER_POPULATED: Int = 0x04
    const val FLAG_ROLLBACK_ENABLED: Int = 0x08

    const val SEPARATION_GRACE_PERIOD_MS: Long = 20_000L
    const val OTA_REBOOT_SUPPRESSION_WINDOW_MS: Long = 60_000L
    const val OTA_TOUCH_CONFIRM_TIMEOUT_MS: Long = 45_000L
    const val OTA_RECEIVING_INACTIVITY_TIMEOUT_MS: Long = 30_000L

    val LBO_MAGIC: ByteArray = byteArrayOf('L'.code.toByte(), 'B'.code.toByte(), 'O'.code.toByte(), '1'.code.toByte())
    const val LBO_HEADER_VERSION: Int = 1
    const val LBO_HEADER_SIZE: Int = 116
    const val LBO_CANONICAL_SIZE: Int = 46
}
