#pragma once
#include <stddef.h>
#include <stdint.h>

// ============================================================================
// Lil Bean v1 BLE GATT & Signed LBO1 OTA Protocol Specification (v1)
// Authoritative reference: docs/PROTOCOL_SPEC.md
// ============================================================================

namespace lilbean {

inline constexpr uint16_t PROTOCOL_VERSION = 1;

#ifndef LILBEAN_HW_ID
#define LILBEAN_HW_ID 0x4C42
#endif

#ifndef LILBEAN_HW_MODEL
#define LILBEAN_HW_MODEL "ESP32C3-SH1106"
#endif

#ifndef LILBEAN_FW_VERSION_CODE
#define LILBEAN_FW_VERSION_CODE 10000
#endif

#ifndef LILBEAN_FW_VERSION_STR
#define LILBEAN_FW_VERSION_STR "1.0.0"
#endif

inline constexpr uint16_t HW_ID_LILBEAN_V1 = LILBEAN_HW_ID;
inline constexpr uint32_t MAX_OTA_SLOT_BYTES = 0x1F0000; // 2,031,616 bytes
inline constexpr const char* DEFAULT_FINDER_PHONE = "01849630774";

// GATT Service & Characteristic UUIDs
inline constexpr const char* UUID_SERVICE      = "7a1b0001-4c69-6c42-6561-6e5f76310000";
inline constexpr const char* UUID_DEVICE_INFO  = "7a1b0002-4c69-6c42-6561-6e5f76310000";
inline constexpr const char* UUID_STATUS       = "7a1b0003-4c69-6c42-6561-6e5f76310000";
inline constexpr const char* UUID_OWNER_CTRL   = "7a1b0004-4c69-6c42-6561-6e5f76310000";
inline constexpr const char* UUID_OTA_CTRL     = "7a1b0005-4c69-6c42-6561-6e5f76310000";
inline constexpr const char* UUID_OTA_DATA     = "7a1b0006-4c69-6c42-6561-6e5f76310000";
inline constexpr const char* UUID_OTA_ACK      = "7a1b0007-4c69-6c42-6561-6e5f76310000";

// Device Info Flags (CHAR_DEVICE_INFO.flags)
inline constexpr uint8_t DEV_FLAG_OWNER_BONDED        = (1u << 0);
inline constexpr uint8_t DEV_FLAG_PAIRING_WINDOW_OPEN = (1u << 1);
inline constexpr uint8_t DEV_FLAG_BAT_DIV_POPULATED   = (1u << 2);
inline constexpr uint8_t DEV_FLAG_ROLLBACK_ENABLED    = (1u << 3);

// Battery States
enum BatteryState : uint8_t {
    BAT_STATE_UNKNOWN = 0,
    BAT_STATE_OK      = 1,
    BAT_STATE_LOW     = 2,
};

// Link Auth States
enum LinkAuthState : uint8_t {
    LINK_AUTH_UNAUTHENTICATED    = 0,
    LINK_AUTH_BONDED_OWNER_AUTH  = 1,
    LINK_AUTH_PAIRING_WINDOW     = 2,
};

// Device Modes (CHAR_STATUS.device_mode)
enum DeviceMode : uint8_t {
    MODE_ONBOARDING       = 0,
    MODE_NORMAL_PET       = 1,
    MODE_FINDER_LOST      = 2,
    MODE_LOW_BAT_ALERT    = 3,
    MODE_OTA_CONFIRM_WAIT = 4,
    MODE_OTA_RECEIVING    = 5,
    MODE_OTA_VERIFYING    = 6,
    MODE_OTA_REBOOTING    = 7,
};

// Legacy Mood IDs (0..8) kept for compatibility
enum MoodId : uint8_t {
    MOOD_NORMAL     = 0,
    MOOD_HAPPY      = 1,
    MOOD_SURPRISED  = 2,
    MOOD_SLEEPY     = 3,
    MOOD_ANGRY      = 4,
    MOOD_SAD        = 5,
    MOOD_EXCITED    = 6,
    MOOD_LOVE       = 7,
    MOOD_SUSPICIOUS = 8,
    MOOD_COUNT      = 9,
};

// Gotcha Expression Engine (20 1-bit Vector Silhouettes)
enum MochiExpression : uint8_t {
    EXPR_SLEEPY          = 0,  // Gentle downward sleepy slits
    EXPR_AWAKE           = 1,  // Classic glossy round cyber discs
    EXPR_BLINK           = 2,  // Sleek closed visor slits
    EXPR_HAPPY           = 3,  // Joyful chevrons (^ ^) + cheeks
    EXPR_WINK            = 4,  // Playful wink (O ^)
    EXPR_GOTCHA_ZERO     = 5,  // Iconic Gotcha '0 - 0' capsule slash visor (Default)
    EXPR_WINGED_MECHA    = 6,  // Swept-up feathered winged cyber eyes
    EXPR_STAR_EYES       = 7,  // 4-point cyber shuriken stars
    EXPR_SPARKLE_PUPIL   = 8,  // Round discs with 4-point star cutouts
    EXPR_HYPNOTIC_RINGS  = 9,  // 4-cluster concentric target/radar rings
    EXPR_BORED_LIDS      = 10, // Half-lidded unimpressed cup eyes
    EXPR_CYBER_SHADES    = 11, // Pixel rectangular cyber-glasses ([=] [=])
    EXPR_SMUG_SMIRK      = 12, // Asymmetric mischievous upturned smirk eyes
    EXPR_MECHA_TRIANGLES = 13, // Aggressive angular mecha visor wedges
    EXPR_CAPSULE_SLANT   = 14, // Diagonal slanted hollow capsules (\ /)
    EXPR_FLAME_CROWN     = 15, // Excited twin-horned flame crescents
    EXPR_CRYING_MELT     = 16, // Droopy melting arcs with animated pixel tears
    EXPR_SKEPTICAL_BROW  = 17, // Low-slung dot eyes under asymmetric brows
    EXPR_ROBO_SLITS      = 18, // Armored narrow visor boxes ([-] [-])
    EXPR_MINIMAL_DOTS    = 19, // Deadpan tiny pixel dots
    EXPR_COUNT           = 20,
};

// Real-Time Post-Processing Shaders + Auto-Eco (#4)
enum GotchaShaderMode : uint8_t {
    SHADER_NONE       = 0, // Crisp solid 1-bit OLED pixels
    SHADER_SCANLINE   = 1, // Horizontal CRT scanlines (clears every 3rd row)
    SHADER_DOT_MATRIX = 2, // 2x2 LED pixel-pitch dot matrix
    SHADER_AUTO_ECO   = 3, // Auto-Shader: Scanline active, Dot-Matrix <30% bat / sleep
    SHADER_MODE_COUNT = 4,
};

// Curated Personality Packs (#1)
enum GotchaPackId : uint8_t {
    PACK_ALL    = 0, // All 20 expressions
    PACK_POOKIE = 1, // Cute & affectionate
    PACK_CYBER  = 2, // Gotcha mecha & visor
    PACK_MEME   = 3, // Moody & meme
    PACK_COUNT  = 4,
};

// Combo Sequencer Slots (#3)
enum GotchaComboSlot : uint8_t {
    COMBO_SLOT_HEARTBEAT = 0,
    COMBO_SLOT_GREETING  = 1,
    COMBO_SLOT_COUNT     = 2,
};

inline constexpr uint8_t MOOD_FLAG_LIVE_ONLY   = (1u << 0);
inline constexpr uint8_t COMBO_FLAG_PREVIEW    = (1u << 0);
inline constexpr uint8_t COMBO_FLAG_SAVE_NVS   = (1u << 1);
inline constexpr uint8_t COMBO_SHADER_KEEP     = 0xFF;

// Universal 128x64 1-Bit Video Frame Flags (0x19)
inline constexpr uint8_t VIDEO_FLAG_RLE        = (1u << 0); // 1 = [count, byte] pairs, 0 = raw XBM bytes
inline constexpr uint8_t VIDEO_FLAG_COMMIT     = (1u << 1); // 1 = swap working buffer to OLED screen
inline constexpr uint8_t VIDEO_FLAG_CLEAR      = (1u << 2); // 1 = stop stream & return to built-in clip
inline constexpr uint8_t VIDEO_FLAG_NO_ACK     = (1u << 3); // 1 = skip GATT indicate ACK (fast WRITE_NR stream)

// CHAR_OWNER_CTRL opcodes & status codes
enum OwnerCtrlOpcode : uint8_t {
    OWNER_OP_HEARTBEAT_ACK      = 0x01,
    OWNER_OP_SET_MOOD           = 0x02,
    OWNER_OP_UNPAIR_OWNER       = 0x03,
    OWNER_OP_PING_FIND          = 0x05,
    OWNER_OP_SET_FINDER_PHONE   = 0x06,
    OWNER_OP_HEARTBEAT_SEND     = 0x07,
    OWNER_OP_HEARTBEAT_RETURN   = 0x08,
    OWNER_OP_SET_LOVE_NOTE      = 0x09,
    OWNER_OP_SET_DECISION_ITEMS = 0x0B,
    OWNER_OP_TRIGGER_NIGHTLIGHT = 0x0D,
    OWNER_OP_SET_FEATURE_FLAGS  = 0x0F,
    OWNER_OP_SET_SHADER         = 0x13,
    OWNER_OP_SET_PACK           = 0x14,
    OWNER_OP_SET_COMBO          = 0x15,
    OWNER_OP_SET_WIFI_CREDS     = 0x16,
    OWNER_OP_SET_SERVER_TARGET  = 0x17,
    OWNER_OP_SET_SERVER_MONITOR = 0x18,
    OWNER_OP_VIDEO_FRAME        = 0x19,
    OWNER_OP_EMERGENCY_SOS      = 0x1E,
};

enum OwnerCtrlStatus : uint8_t {
    OWNER_STATUS_OK       = 0,
    OWNER_STATUS_ERR_AUTH = 1,
    OWNER_STATUS_ERR_ARG  = 2,
};

// CHAR_OTA_CTRL opcodes
enum OtaCtrlOpcode : uint8_t {
    OTA_OP_BEGIN  = 0x10,
    OTA_OP_FINISH = 0x11,
    OTA_OP_ABORT  = 0x12,
};

// CHAR_OTA_ACK states
enum OtaState : uint8_t {
    OTA_STATE_IDLE                 = 0,
    OTA_STATE_AWAITING_TOUCH_CONFIRM = 1,
    OTA_STATE_RECEIVING            = 2,
    OTA_STATE_VERIFYING            = 3,
    OTA_STATE_REBOOTING            = 4,
    OTA_STATE_ERROR                = 5,
};

// CHAR_OTA_ACK error codes
enum OtaErrorCode : uint8_t {
    OTA_ERR_NONE              = 0,
    OTA_ERR_UNAUTHENTICATED   = 1,
    OTA_ERR_MTU_TOO_SMALL     = 2,
    OTA_ERR_HW_MISMATCH       = 3,
    OTA_ERR_VERSION_POLICY    = 4,
    OTA_ERR_IMAGE_SIZE        = 5,
    OTA_ERR_BATTERY_LOW       = 6,
    OTA_ERR_BATTERY_UNKNOWN   = 7,
    OTA_ERR_BAD_SIGNATURE     = 8,
    OTA_ERR_TOUCH_TIMEOUT     = 9,
    OTA_ERR_TOUCH_DENIED      = 10,
    OTA_ERR_SESSION_MISMATCH  = 11,
    OTA_ERR_OFFSET_MISMATCH   = 12,
    OTA_ERR_FLASH_WRITE       = 13,
    OTA_ERR_HASH_MISMATCH     = 14,
    OTA_ERR_OTA_ACTIVATE      = 15,
    OTA_ERR_BUSY              = 16,
};

// Wire Structs (Little-Endian, 1-byte packed)
#pragma pack(push, 1)

struct DeviceInfoPayload {
    uint16_t protocol_version;
    uint16_t hardware_id;
    uint32_t fw_version_code;
    char     fw_version_str[16];
    char     hw_model_str[16];
    uint32_t max_ota_slot_size;
    uint8_t  flags;
    uint8_t  reserved[3];
};

struct StatusPayload {
    uint8_t  protocol_version;
    uint8_t  battery_state;
    uint8_t  link_auth_state;
    uint8_t  device_mode;
    uint16_t battery_mv;
    uint8_t  active_ota_slot;
    uint8_t  pending_verify;
    uint32_t uptime_sec;
    uint8_t  owner_tag[8];
};

// Backward-compatible 22-byte status notification appending Gotcha telemetry
struct StatusPayloadV2 {
    StatusPayload base;
    uint8_t       active_expr;     // 0..19 (MochiExpression)
    uint8_t       pack_and_shader; // high nibble = pack_id (0..3), low nibble = shader_mode (0..3)
};

struct GotchaCombo {
    uint8_t step_count;      // 2..4 active steps
    uint8_t steps[4];        // Each 0..19 (MochiExpression)
    uint8_t step_dur_100ms;  // 3..15 (300ms - 1500ms per step)
    uint8_t shader_override; // 0..2 or COMBO_SHADER_KEEP (0xFF)
    uint8_t reserved;
};

struct OwnerHeartbeatCmd {
    uint8_t opcode;
    int64_t unix_epoch_sec;
    int16_t tz_offset_min;
};

struct OwnerSetMoodCmd {
    uint8_t opcode;
    uint8_t mood_id;
};

struct OwnerSetMoodExCmd {
    uint8_t opcode;  // 0x02
    uint8_t expr_id; // 0..19
    uint8_t flags;   // bit0 = live_only (skip NVS write while rotary scrubbing)
};

struct OwnerSetShaderCmd {
    uint8_t opcode;      // 0x13
    uint8_t shader_mode; // 0..3
    uint8_t flags;       // bit0 = live_only
};

struct OwnerSetPackCmd {
    uint8_t opcode;  // 0x14
    uint8_t pack_id; // 0..3
};

struct OwnerSetComboCmd {
    uint8_t opcode;          // 0x15
    uint8_t slot;            // 0 = Heartbeat, 1 = Greeting/Pet
    uint8_t step_count;      // 2..4
    uint8_t steps[4];        // 0..19 each
    uint8_t step_dur_100ms;  // 3..15
    uint8_t shader_override; // 0..2 or 0xFF
    uint8_t flags;           // bit0 = preview_now, bit1 = save_nvs
};

struct OwnerSetWifiCredsCmd {
    uint8_t opcode;      // 0x16
    char    ssid[32];    // null-terminated UTF-8
    char    pass[32];    // null-terminated UTF-8
};

struct OwnerSetServerTargetCmd {
    uint8_t  opcode;     // 0x17
    uint8_t  slot;       // 0..3
    uint16_t port;       // default 9876
    char     host[48];   // IP or hostname (or URL for website check if port == 0)
    char     token[32];  // optional AGENT_TOKEN
};

struct OwnerSetServerMonitorCmd {
    uint8_t opcode;      // 0x18
    uint8_t enable;      // 1 = switch to PAGE_SERVER & poll, 0 = stop Wi-Fi
};

struct OwnerSetFinderPhoneCmd {
    uint8_t opcode;
    char    phone[20];
};

struct OwnerCtrlAck {
    uint8_t opcode;
    uint8_t status;
};

struct OwnerSendHeartbeatCmd {
    uint8_t opcode;
};

struct OwnerSetLoveNoteCmd {
    uint8_t opcode;
    uint8_t note_idx;
    char    note_text[48];
};

struct OwnerSetDecisionCmd {
    uint8_t opcode;
    uint8_t choice_count;
    char    choices[8][16];
};

inline constexpr uint16_t FEAT_FLAG_HEARTBEAT_SYNC   = (1u << 0);
inline constexpr uint16_t FEAT_FLAG_TAMAGOTCHI_CARE  = (1u << 1);
inline constexpr uint16_t FEAT_FLAG_MIC_BLOW_PET     = (1u << 2);
inline constexpr uint16_t FEAT_FLAG_LOVE_NOTES       = (1u << 3);
inline constexpr uint16_t FEAT_FLAG_DECISION_MAKER   = (1u << 4);
inline constexpr uint16_t FEAT_FLAG_NIGHTLIGHT       = (1u << 5);
inline constexpr uint16_t FEAT_FLAG_AMBIENT_SLEEP    = (1u << 6);
inline constexpr uint16_t FEAT_FLAG_EMERGENCY_SOS    = (1u << 7);
inline constexpr uint16_t FEAT_FLAGS_ALL_ENABLED     = 0x00FF;

struct OwnerNightlightCmd {
    uint8_t opcode;
    uint8_t enable;
};

struct OwnerSetFeatureFlagsCmd {
    uint8_t  opcode; // 0x0F
    uint16_t flags;
};

struct OwnerEmergencySosPayload {
    uint8_t  opcode;       // 0x1E
    uint8_t  trigger_type; // 1 = Acoustic scream/voice, 2 = Silent touch squeeze
    uint16_t battery_mv;
    uint32_t seq_num;
};

struct OtaBeginCmd {
    uint8_t  opcode;
    uint32_t session_id;
    uint16_t hardware_id;
    uint32_t target_fw_version_code;
    uint32_t image_size;
    uint8_t  image_sha256[32];
    uint8_t  ecdsa_sig_r_s[64];
};

struct OtaFinishCmd {
    uint8_t  opcode;
    uint32_t session_id;
    uint32_t final_size;
};

struct OtaAbortCmd {
    uint8_t  opcode;
    uint32_t session_id;
};

struct OtaDataHeader {
    uint32_t session_id;
    uint32_t offset;
};

struct OtaAckPayload {
    uint8_t  ota_state;
    uint8_t  error_code;
    uint32_t session_id;
    uint32_t next_accepted_offset;
    uint16_t max_chunk_payload;
};

struct LboCanonicalRecord {
    uint8_t  magic[4]; // "LBO1"
    uint16_t hardware_id;
    uint32_t fw_version_code;
    uint32_t image_size;
    uint8_t  image_sha256[32];
};

#pragma pack(pop)

static_assert(sizeof(DeviceInfoPayload) == 48, "CHAR_DEVICE_INFO must be 48 bytes");
static_assert(sizeof(StatusPayload) == 20, "CHAR_STATUS base must be 20 bytes");
static_assert(sizeof(StatusPayloadV2) == 22, "CHAR_STATUS v2 must be 22 bytes");
static_assert(sizeof(GotchaCombo) == 8, "GotchaCombo must be 8 bytes");
static_assert(sizeof(OwnerHeartbeatCmd) == 11, "HEARTBEAT_ACK must be 11 bytes");
static_assert(sizeof(OwnerSetMoodCmd) == 2, "SET_MOOD must be 2 bytes");
static_assert(sizeof(OwnerSetMoodExCmd) == 3, "SET_MOOD_EX must be 3 bytes");
static_assert(sizeof(OwnerSetShaderCmd) == 3, "SET_SHADER must be 3 bytes");
static_assert(sizeof(OwnerSetPackCmd) == 2, "SET_PACK must be 2 bytes");
static_assert(sizeof(OwnerSetComboCmd) == 10, "SET_COMBO must be 10 bytes");
static_assert(sizeof(OwnerSetWifiCredsCmd) == 65, "SET_WIFI_CREDS must be 65 bytes");
static_assert(sizeof(OwnerSetServerTargetCmd) == 84, "SET_SERVER_TARGET must be 84 bytes");
static_assert(sizeof(OwnerSetServerMonitorCmd) == 2, "SET_SERVER_MONITOR must be 2 bytes");
static_assert(sizeof(OwnerSetFinderPhoneCmd) == 21, "SET_FINDER_PHONE must be 21 bytes");
static_assert(sizeof(OwnerCtrlAck) == 2, "OWNER_CTRL indicate must be 2 bytes");
static_assert(sizeof(OwnerSendHeartbeatCmd) == 1, "SEND_HEARTBEAT must be 1 byte");
static_assert(sizeof(OwnerSetLoveNoteCmd) == 50, "SET_LOVE_NOTE must be 50 bytes");
static_assert(sizeof(OwnerSetDecisionCmd) == 130, "SET_DECISION must be 130 bytes");
static_assert(sizeof(OwnerNightlightCmd) == 2, "NIGHTLIGHT must be 2 bytes");
static_assert(sizeof(OtaBeginCmd) == 111, "OTA_BEGIN must be 111 bytes");
static_assert(sizeof(OtaFinishCmd) == 9, "OTA_FINISH must be 9 bytes");
static_assert(sizeof(OtaAbortCmd) == 5, "OTA_ABORT must be 5 bytes");
static_assert(sizeof(OtaDataHeader) == 8, "OTA_DATA header must be 8 bytes");
static_assert(sizeof(OtaAckPayload) == 12, "CHAR_OTA_ACK must be 12 bytes");
static_assert(sizeof(LboCanonicalRecord) == 46, "LBO1 canonical record must be 46 bytes");

inline constexpr uint16_t OTA_MIN_ATT_MTU = 128;
inline constexpr uint16_t OTA_DATA_MAX_LEN = 504;
inline constexpr uint16_t OTA_DATA_MAX_PAYLOAD = 496; // 504 - 8

} // namespace lilbean
