# Lil Bean v1 — BLE GATT & Signed OTA Protocol Specification (v1)

**Protocol Version:** `1`  
**Hardware ID (`HW_ID`):** `0x4C42` (`"LB"` — ESP32-C3 SuperMini + 128×64 SH1106 I²C OLED @ `0x3C`)  
**Endianness:** Little-Endian for all multi-byte integers unless noted otherwise.  
**Default Owner Finder Number:** `"01849630774"` (configurable via authenticated `OWNER_CTRL` if desired, default baked in firmware for factory safety).

---

## 1. BLE Advertising, Security & Single-Owner Bonding

1. **Device Name:** `Lil Bean` (or `Lil Bean-<4hex>` derived from eFuse MAC suffix).
2. **Primary Service UUID Advertised:** `7a1b0001-4c69-6c42-6561-6e5f76310000`
3. **Security / Pairing Model:**
   - BLE Secure Connections + MITM + Bonding (`IO_CAP = DISPLAY_ONLY`, 6-digit random passkey rendered on Lil Bean's OLED).
   - **Single-Owner Policy:** At most **1 bonded owner** is permitted.
   - **Physical Pairing Window (60 seconds):**
     - Automatically open for 120s on first-time unpaired cold boot (`ONBOARDING` mode).
     - Re-opened on-demand by **4 rapid taps within 1.8s** (or holding touch for **2.5s during cold boot**), avoiding collisions with single tap (page cycle), double tap (brightness toggle), and 800ms long press (mood cycle).
     - Any connection attempting to pair outside an active physical pairing window, or from a non-owner while an owner is already bonded, is rejected / denied access to authenticated characteristics.
   - **Address Rotation (RPA) Survival:** NimBLE persists the peer's **Identity Resolving Key (IRK)** and **Identity Address** in NVS (`ble_store_config`), plus Lil Bean stores the bonded owner's resolved `ble_addr_t` (`id_addr`) and 8-byte `owner_tag` in NVS namespace `lilbean`. On reconnect across Android RPA changes, NimBLE resolves the peer's identity address and verifies encryption + authentication before setting `owner_authenticated = true`.

### 1.3 Interleaved BLE Advertising (GATT + Apple iBeacon)
When disconnected, the firmware alternates advertising packets every 1,500 ms:
1. **Packet A (Connectable GATT):**
   - Flags: `0x06` (`BLE_HS_ADV_F_DISC_GEN | BLE_HS_ADV_F_BREDR_UNSUP`)
   - 128-bit Service UUID: `7a1b0001-c824-4f4e-b830-4e565961626f`
   - Scan Response: Complete Local Name `Lil Bean-XXXX`
   - Enables Android and iOS companion apps to scan, connect, bond, change moods, sync finder contact info, and stream OTA.
2. **Packet B (Apple iBeacon Proximity):**
   - Apple Manufacturer Specific Data (`0x004C`, SubType `0x02`, SubTypeLength `0x15` = 21 bytes)
   - Proximity UUID: `7a1b0001-c824-4f4e-b830-4e565961626f`
   - Major: `1`
   - Minor: `(MAC[4] << 8) | MAC[5]`
   - Calibrated Measured Power: `-59 dBm` (at 1 meter)
   - Enables Apple `CoreLocation` framework (`CLBeaconRegion`, `CLBeaconIdentityConstraint`) to monitor regions at the iOS kernel level, wake up the iOS app even when terminated, and provide sub-meter distance ranging.

---

## 2. GATT Service & Characteristics

**Primary Service:** `7a1b0001-4c69-6c42-6561-6e5f76310000`

| Characteristic | UUID | Properties | Auth Required | Max Len |
|---|---|---|---|---|
| `CHAR_DEVICE_INFO` | `7a1b0002-4c69-6c42-6561-6e5f76310000` | `READ` | Open (metadata only) | 48 bytes |
| `CHAR_STATUS` | `7a1b0003-4c69-6c42-6561-6e5f76310000` | `READ \| NOTIFY` | Open read (sensitive mV & owner_tag zeroed unless auth) | 20 bytes |
| `CHAR_OWNER_CTRL` | `7a1b0004-4c69-6c42-6561-6e5f76310000` | `WRITE \| INDICATE` | `WRITE_ENC \| WRITE_AUTHEN` + Bonded Owner | 32 bytes |
| `CHAR_OTA_CTRL` | `7a1b0005-4c69-6c42-6561-6e5f76310000` | `WRITE \| INDICATE` | `WRITE_ENC \| WRITE_AUTHEN` + Bonded Owner | 128 bytes |
| `CHAR_OTA_DATA` | `7a1b0006-4c69-6c42-6561-6e5f76310000` | `WRITE \| WRITE_NR` | `WRITE_ENC \| WRITE_AUTHEN` + Bonded Owner | 504 bytes |
| `CHAR_OTA_ACK` | `7a1b0007-4c69-6c42-6561-6e5f76310000` | `READ \| NOTIFY` | `READ_ENC \| READ_AUTHEN` + Bonded Owner | 12 bytes |

---

## 3. Characteristic Binary Layouts

### 3.1 `CHAR_DEVICE_INFO` (48 bytes)
| Offset | Size | Type | Field | Description |
|---|---|---|---|---|
| `0` | 2 | `uint16_t` | `protocol_version` | `1` |
| `2` | 2 | `uint16_t` | `hardware_id` | `0x4C42` |
| `4` | 4 | `uint32_t` | `fw_version_code` | Monotonic build version (e.g. `10000` = `1.0.0`) |
| `8` | 16 | `char[16]` | `fw_version_str` | UTF-8 null-padded (e.g. `"1.0.0"`) |
| `24` | 16 | `char[16]` | `hw_model_str` | UTF-8 null-padded (`"ESP32C3-SH1106"`) |
| `40` | 4 | `uint32_t` | `max_ota_slot_size` | Inactive OTA partition size in bytes (`0x1F0000` = 2,031,616) |
| `44` | 1 | `uint8_t` | `flags` | Bit0: `owner_bonded`, Bit1: `pairing_window_open`, Bit2: `bat_divider_populated`, Bit3: `rollback_enabled` |
| `45` | 3 | `uint8_t[3]` | `reserved` | Zero |

### 3.2 `CHAR_STATUS` (20 bytes)
| Offset | Size | Type | Field | Description |
|---|---|---|---|---|
| `0` | 1 | `uint8_t` | `protocol_version` | `1` |
| `1` | 1 | `uint8_t` | `battery_state` | `0=UNKNOWN`, `1=OK`, `2=LOW` |
| `2` | 1 | `uint8_t` | `link_auth_state` | `0=UNAUTHENTICATED`, `1=BONDED_OWNER_AUTH`, `2=PAIRING_WINDOW_OPEN` |
| `3` | 1 | `uint8_t` | `device_mode` | `0=ONBOARDING`, `1=NORMAL_PET`, `2=FINDER_LOST`, `3=LOW_BAT_ALERT`, `4=OTA_CONFIRM_WAIT`, `5=OTA_RECEIVING`, `6=OTA_VERIFYING`, `7=OTA_REBOOTING` |
| `4` | 2 | `uint16_t` | `battery_mv` | Calibrated mV when `battery_state != UNKNOWN` and authenticated; else `0` |
| `6` | 1 | `uint8_t` | `active_ota_slot` | `0=ota_0`, `1=ota_1`, `0xFF=unknown` |
| `7` | 1 | `uint8_t` | `pending_verify` | `0=confirmed`, `1=pending_verify` |
| `8` | 4 | `uint32_t` | `uptime_sec` | Seconds since boot |
| `12` | 8 | `uint8_t[8]` | `owner_tag` | 8-byte owner binding tag when authenticated; else zeros |

### 3.3 `CHAR_OWNER_CTRL` Commands (Write)
| Opcode | Name | Payload | Behavior |
|---|---|---|---|
| `0x01` | `HEARTBEAT_ACK` | `[1..8] int64_t unix_epoch_sec`, `[9..10] int16_t tz_offset_min` | Confirms authenticated owner presence, clears `FINDER_LOST` if active, updates RTC clock |
| `0x02` | `SET_MOOD` | `[1] uint8_t mood_id (0..8)` | Switches Lil Bean's current face mood |
| `0x03` | `UNPAIR_OWNER` | none (1 byte) | Clears owner bond in NVS, disconnects, re-enters `ONBOARDING` |
| `0x05` | `PING_FIND` | none (1 byte) | Shows `"Here! <3"` visual pulse on OLED for 4s |
| `0x06` | `SET_FINDER_PHONE` | `[1..20] char phone[20]` (null-terminated) | Sets custom emergency finder phone number in NVS (`finder_ph`) and updates live state |

Response on `CHAR_OWNER_CTRL` Indicate (2 bytes): `[0] opcode`, `[1] status (0=OK, 1=ERR_AUTH, 2=ERR_ARG)`.

### 3.4 `CHAR_OTA_CTRL` Commands (Write)
Negotiated ATT MTU MUST be **≥ 128** (`ERR_MTU_TOO_SMALL` otherwise).

- **`0x10` `OTA_BEGIN` (111 bytes):**
  - `[0]` `uint8_t opcode = 0x10`
  - `[1..4]` `uint32_t session_id` (non-zero random ID generated by Android)
  - `[5..6]` `uint16_t hardware_id` (must match `0x4C42`)
  - `[7..10]` `uint32_t target_fw_version_code` (must be `>= current_fw_version_code`, or strictly `> 0`; downgrade allowed only if policy flag disabled—default: requires `target_fw_version_code > current_fw_version_code` or equal for repair? Default policy: **must be `> current_fw_version_code`**)
  - `[11..14]` `uint32_t image_size` (`> 0` and `<= max_ota_slot_size`)
  - `[15..46]` `uint8_t image_sha256[32]`
  - `[47..110]` `uint8_t ecdsa_sig_r_s[64]` (raw `r || s`, big-endian 32-byte scalars)

  Device preflight checks on `OTA_BEGIN`:
  1. Authenticated bonded owner (`ERR_UNAUTHENTICATED`)
  2. Negotiated ATT MTU ≥ 128 (`ERR_MTU_TOO_SMALL`)
  3. Not already in an OTA session (`ERR_BUSY`)
  4. `hardware_id == 0x4C42` (`ERR_HW_MISMATCH`)
  5. `target_fw_version_code > current_fw_version_code` (`ERR_VERSION_POLICY`)
  6. `0 < image_size <= inactive_ota_partition_size` (`ERR_IMAGE_SIZE`)
  7. Battery readiness:
     - `battery_state == UNKNOWN` → `ERR_BATTERY_UNKNOWN` (explicit preflight blocker; no charger-status pin exists)
     - `battery_state == LOW` or `battery_mv < OTA_MIN_MV (3700 mV)` → `ERR_BATTERY_LOW`
  8. Verify ECDSA P-256 signature over `SHA256(canonical_46_bytes)` using factory-provisioned public key (`ERR_BAD_SIGNATURE`).
  9. Transition to `OTA_STATE_AWAITING_TOUCH_CONFIRM` (`45s` timeout): OLED prompts `"Update vX.Y.Z? Hold touch 1.5s"`.
     - If confirmed via physical touch hold: calls `esp_ota_begin()`, transitions to `OTA_STATE_RECEIVING`, notifies `CHAR_OTA_ACK` with `next_accepted_offset = 0`.
     - If 45s elapses without touch: transitions to `OTA_STATE_ERROR` with `ERR_TOUCH_TIMEOUT`.

- **`0x11` `OTA_FINISH` (9 bytes):**
  - `[0]` `0x11`
  - `[1..4]` `uint32_t session_id`
  - `[5..8]` `uint32_t final_size`
  - Device checks `bytes_received == expected_size == final_size`, transitions to `OTA_STATE_VERIFYING`, streams back the entire written inactive OTA partition via `esp_partition_read()` to compute SHA-256, compares against `image_sha256`, re-verifies ECDSA signature, calls `esp_ota_end()` and `esp_ota_set_boot_partition()`, sends `OTA_STATE_REBOOTING` ACK/indication, waits 450ms for BLE flush, calls `esp_restart()`.

- **`0x12` `OTA_ABORT` (5 bytes):**
  - `[0]` `0x12`
  - `[1..4]` `uint32_t session_id`
  - Calls `esp_ota_abort()`, resets OTA state to `IDLE`, prior slot remains active & bootable.

### 3.5 `CHAR_OTA_DATA` Packet Format (Write / Write No Response)
- `[0..3]` `uint32_t session_id`
- `[4..7]` `uint32_t offset`
- `[8..8+len-1]` firmware payload (`1 <= len <= min(496, att_mtu - 11)`)
- **Strict flow control:** Device only accepts `offset == next_accepted_offset`. Out-of-order, duplicate-ahead, or oversized chunks emit `CHAR_OTA_ACK` error (`ERR_OFFSET_MISMATCH` / `ERR_IMAGE_SIZE`) and abort/reject without advancing offset. Device sends a `CHAR_OTA_ACK` notification on every chunk (or every `ACK_WINDOW = 1` chunk / ≤256B chunks, with 4KB buffered flash flush via `esp_ota_write`). Using per-chunk or window-4 ACK with `WRITE` (With Response) or `WRITE_NR` + ACK ensures zero dropped packets on Android 13 Samsung BLE stack! Specifically, Android sends chunks of `min(max_chunk_payload, mtu - 11)` using `WRITE_TYPE_DEFAULT` (or `WRITE_TYPE_NO_RESPONSE` paced by `CHAR_OTA_ACK` `next_accepted_offset`), and waits for `next_accepted_offset` advance on every window!

### 3.6 `CHAR_OTA_ACK` Layout (12 bytes, Read / Notify)
| Offset | Size | Type | Field | Description |
|---|---|---|---|---|
| `0` | 1 | `uint8_t` | `ota_state` | `0=IDLE, 1=AWAITING_TOUCH_CONFIRM, 2=RECEIVING, 3=VERIFYING, 4=REBOOTING, 5=ERROR` |
| `1` | 1 | `uint8_t` | `error_code` | `0=OK`, `1..16` (see below) |
| `2` | 4 | `uint32_t` | `session_id` | Active or last session ID |
| `6` | 4 | `uint32_t` | `next_accepted_offset` | Next expected byte offset |
| `10` | 2 | `uint16_t` | `max_chunk_payload` | Negotiated max payload per `CHAR_OTA_DATA` packet |

**Error Codes:**
`0=OK`, `1=ERR_UNAUTHENTICATED`, `2=ERR_MTU_TOO_SMALL`, `3=ERR_HW_MISMATCH`, `4=ERR_VERSION_POLICY`, `5=ERR_IMAGE_SIZE`, `6=ERR_BATTERY_LOW`, `7=ERR_BATTERY_UNKNOWN`, `8=ERR_BAD_SIGNATURE`, `9=ERR_TOUCH_TIMEOUT`, `10=ERR_TOUCH_DENIED`, `11=ERR_SESSION_MISMATCH`, `12=ERR_OFFSET_MISMATCH`, `13=ERR_FLASH_WRITE`, `14=ERR_HASH_MISMATCH`, `15=ERR_OTA_ACTIVATE`, `16=ERR_BUSY`.

**Timeouts:**
- `AWAITING_TOUCH_CONFIRM` timeout: `45,000 ms`
- `RECEIVING` inactivity timeout: `30,000 ms` (calls `esp_ota_abort()`, returns to `IDLE` / prior slot untouched)
- Android expected-reboot monitoring suppression window: `60,000 ms` from `OTA_STATE_REBOOTING` (restores normal separation monitoring if reconnect fails within 60s).

---

## 4. Signed `.lbo` Release Bundle Format (`LBO1`)

**Canonical 46-byte Signed Record:**
```text
"LBO1" (4B) || uint16_le(hardware_id) || uint32_le(fw_version_code) || uint32_le(image_size) || image_sha256 (32B)
```
Signed with **ECDSA P-256 (`prime256v1`) + SHA-256**, stored as raw 64-byte `(r || s)` big-endian unsigned integers.

**`.lbo` File Binary Layout:**
| Offset | Size | Field |
|---|---|---|
| `0` | 4 | Magic `"LBO1"` |
| `4` | 2 | `uint16_le header_version = 1` |
| `6` | 2 | `uint16_le hardware_id` |
| `8` | 4 | `uint32_le fw_version_code` |
| `12` | 4 | `uint32_le image_size` |
| `16` | 32 | `uint8_t image_sha256[32]` |
| `48` | 64 | `uint8_t ecdsa_sig_r_s[64]` |
| `112` | 4 | `uint32_le metadata_json_len` |
| `116` | `M` | UTF-8 JSON metadata (`version`, `hwModel`, `releaseNotes`, `builtAt`) |
| `116+M` | `image_size` | Raw ESP32-C3 application binary (`firmware.bin`) |
