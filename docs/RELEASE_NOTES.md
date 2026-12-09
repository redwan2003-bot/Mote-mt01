# Lil Bean Release Notes

## Version Index
- [v1.0.1 (Firmware Signed OTA Bundle)](#lil-bean-firmware-v101)
- [v1.0.0 (Firmware Factory Release)](#lil-bean-firmware-v100)
- [v1.0.0 (Android Companion App)](#lil-bean-android-companion-app-v100)

---

## Lil Bean Firmware v1.0.1

- **Release Date:** 2026-11-27
- **Version Code:** `10001`
- **Hardware Target:** ESP32-C3 SuperMini (Hardware ID `0x4C42` / `'LB'`)
- **Package Format:** Signed Lil Bean OTA Bundle (`LBO1`)
- **File:** [`dist/ota/lilbean_v1.0.1_signed.lbo`](../dist/ota/lilbean_v1.0.1_signed.lbo)
- **Size:** `736,466` bytes
- **SHA-256:** `01bea41d9b33d3503f041900b01747cfa2db08be652e28e29a7516a8ef4833e9`

### Changes & Highlights
- Incremented firmware version code to `10001` (`1.0.1`) to validate the live OTA version bump policy (`target_version > running_version`).
- **Option A (Zero-App Native iOS Bluetooth Pairing):** Added `NimBLEDevice::startSecurity()` in `onConnect` to automatically trigger iOS's native *"Bluetooth Pairing Request"* modal when connected via iPhone Settings without requiring any companion app.
- **Option B (Standalone Triple-Tap Emergency Backup):** Rapid triple-tapping the capacitive touch sensor toggles the emergency Lost screen on/off anytime. If separation is active, triple-tap snoozes auto-separation for 5 minutes.
- **Interleaved Apple iBeacon Proximity:** Alternates connectable GATT advertisements with Apple iBeacon payloads (`0x4C00`, `0x02, 0x15`) every 1,500 ms for sub-meter distance ranging and iOS kernel wake-up.
- Delivered as an ECDSA P-256 + SHA-256 signed `LBO1` bundle compatible with the Android app's built-in file picker.
- Exercises the complete dual-partition OTA flow:
  1. Header and manifest inspection by Android preflight (`hw_id == 0x4C42`, `image_size <= 1,966,080`).
  2. Owner-authenticated `OTA_CMD_BEGIN` write.
  3. Physical touch confirmation on TTP223 pad (>= 1.5 s).
  4. 256-byte ACK-paced BLE streaming to the inactive partition (`ota_1`).
  5. Full on-device post-stream SHA-256 hash recalculation and ECDSA signature verification.
  6. Switch active boot partition to `ota_1` and reboot.
  7. Automatic bootloader rollback cancellation upon passing self-check in `setup()`.

### How to Upgrade
1. In the Android app, ensure your Lil Bean is connected and reports Battery status **OK**.
2. Open **Device Settings** -> tap **Firmware Update**.
3. Tap **Select Release File** and pick `lilbean_v1.0.1_signed.lbo`.
4. Review the target version (`1.0.1`) and preflight pass status.
5. Tap **Update Lil Bean**.
6. When the OLED screen displays `UPDATE FW? TOUCH TO CONFIRM`, hold the touch pad for 1.5 seconds.
7. Wait for the transfer to complete (~90–120 seconds over BLE).
8. The device will reboot, verify itself, and reconnect to the companion app.

---

## Lil Bean Firmware v1.0.0

- **Release Date:** 2026-11-27
- **Version Code:** `10000`
- **Hardware Target:** ESP32-C3 SuperMini (4 MB Flash, DIO mode @ 80 MHz)
- **Standard Factory Image:** [`dist/factory/lilbean_v1.0.0_factory.bin`](../dist/factory/lilbean_v1.0.0_factory.bin) (`801,600` bytes, SHA-256: `03f431321a5a58bf944066f4288373b9a3a7e7e072bc523fa6576df5aae589e8`)
- **No-Divider Factory Image:** [`dist/factory/lilbean_v1.0.0_nodivider_factory.bin`](../dist/factory/lilbean_v1.0.0_nodivider_factory.bin) (`792,032` bytes, SHA-256: `0944bea689ec4f90e9e932b757d351fbbf757b349ed99888d77a8c6ef36b7111`)
- **Application Binary:** [`dist/ota/lilbean_v1.0.0_app.bin`](../dist/ota/lilbean_v1.0.0_app.bin) (`736,064` bytes, SHA-256: `acd845d6ee357811f2442e1e557b527a5d8edf1195113aec5c49bbaed61d3e8b`)

### Features
- **Cold Boot Splashing:** Instant letter-by-letter rendering of "Pretty girl" with animated "Sumu" beneath. Total animation time 2.6 seconds. No Wi-Fi or internet connection needed.
- **Offline Expression Engine:** 9 interactive facial expressions cycled via momentary touch on GPIO7 (Normal, Happy, Surprised, Sleepy, Angry, Sad, Excited, Love, Suspicious). Includes rich animated micro-expressions: playful single-eye winks, drifting heart badges and floating particles in `MOOD_LOVE`, diagonal drifting "z Z Z" bubbles in `MOOD_SLEEPY`, and pulsing cheek blush discs in `MOOD_HAPPY`.
- **Separation & Finder Display:**
  - 20-second link-loss grace period for temporary drops.
  - 30-second cold boot grace period for bonded devices.
  - Centered 3-line Finder display with dynamic font fallback (`u8g2_font_7x13B_tf` if width > 124 px) guaranteeing zero clipping on international phone numbers.
  - Custom emergency finder contact phone number synchronized over BLE and persisted in NVS (`"finder_ph"`).
- **Single-Owner BLE Security:**
  - Proprietary 128-bit GATT service (`7a1b0001-...`) with encrypted characteristics (`WRITE_ENC | WRITE_AUTHEN`).
  - Physical pairing mode entered only via 5-second long press on the touch pad.
  - Strict bond rejection: secondary scanners and unauthorized phones are rejected.
- **Battery Monitoring & Calibration:**
  - Attenuated ADC1_CH0 (`GPIO0`) sampling with curve-fitting calibration.
  - Low battery alert at `<= 3650 mV` with hysteresis re-arm at `>= 3700 mV`.
  - Explicit `UNKNOWN` state support when divider is absent, safely gating OTA.
- **Dual-Slot OTA Architecture:**
  - 4 MB partition table with two 1.875 MB application slots (`ota_0`, `ota_1`), NVS (`0x9000`), otadata (`0xE000`), and coredump (`0x3F0000`).
  - Bootloader rollback enabled (`CONFIG_BOOTLOADER_APP_ROLLBACK_ENABLE=1`).
- **Apple iBeacon Interleaved Proximity:**
  - Alternates connectable GATT advertisements with Apple iBeacon payloads (`0x4C00`, `0x02, 0x15`).
  - Enables iOS kernel-level background wake-up and sub-meter distance ranging in the companion app.

---

## Lil Bean Native iOS Companion App v1.0.0

- **Release Date:** 2026-11-27
- **Target OS:** iOS 16.0–18.0, optimized for iPhone (SwiftUI + CoreBluetooth + CoreLocation)
- **Bundle Identifier:** `com.lilbean.keychain`
- **Features:**
  - Native SwiftUI design system following the warm pastel brand palette (`#FFF7ED`, `#38271F`, `#BCD6B0`, `#F6B397`, `#F8B4B4`).
  - CoreBluetooth background state restoration (`CBCentralManagerOptionRestoreStateKey`).
  - Real-time CoreLocation Apple iBeacon proximity radar with sub-meter distance estimation.
  - Emergency Finder contact phone synchronization over BLE directly into keychain NVS.
  - 9-expression mood switcher with haptic feedback.
  - iOS Home Screen & Lock Screen widgets (WidgetKit).
  - Automated cloud CI via GitHub Actions (`.github/workflows/ios_build.yml`) to produce `LilBean.ipa` without needing a Mac.

---

## Lil Bean Android Companion App v1.0.0

- **Release Date:** 2026-11-25
- **Version Code:** `1` (`versionName = "1.0.0"`)
- **Target OS:** Android 8.0–14 (API 26–34), optimized for Android 13 Samsung One UI
- **Package Name:** `com.lilbean.keychain`
- **Release APK:** [`dist/android/LilBean-v1.0.0-test-release.apk`](../dist/android/LilBean-v1.0.0-test-release.apk)
- **Size:** `1,401,906` bytes
- **SHA-256:** `dd2da004773b3479a42472006cfb95d7741a70b8725d11a419349f260736401e`
- **Signing Scheme:** APK Signature Scheme v2 + v3 (`apksigner verified`)
- **Signer DN:** `CN=Lil Bean Test, OU=Engineering, O=Lil Bean, L=Dhaka, ST=Dhaka, C=BD`

### Features
- **Design System:** Jetpack Compose Material 3 implementation following the warm pastel brand palette:
  - Cream Background (`#FFF7ED`)
  - Deep Cocoa Text (`#38271F`)
  - Soft Sage Primary (`#BCD6B0`)
  - Warm Peach Accent (`#F6B397`)
  - Accessible contrast ratios, >= 48 dp touch targets, and full reduced-motion support.
- **Foreground BLE Service:** Reliable background BLE connectivity with sticky foreground service (`FOREGROUND_SERVICE_CONNECTED_DEVICE`).
- **Privacy First:** Uses `BLUETOOTH_SCAN` with `neverForLocation` flag; no GPS or location permissions required.
- **Separation Monitoring:** 20-second reconnection window before firing a notification on the dedicated `lilbean_alerts` notification channel. Automatically clears notification when reconnected.
- **Alert Pausing:** Configurable temporary pause for separation alerts (1h, 4h, until tomorrow, or manual).
- **Custom Finder Contact Sync:** Material 3 card in Device Settings allowing owners to update and synchronize their emergency phone contact to the physical keychain over BLE with one tap.
- **Android 13 Home Screen App Widget:** Material 3 widget (`#FFF7ED`, `#38271F`, `#BCD6B0`, `#F6B397`) displaying live keychain link state, battery status/voltage, and one-tap app opening.
- **Offline OTA Client:**
  - Built-in `.lbo` file parser with local ECDSA P-256 signature verification.
  - Preflight validation engine checking version policy, hardware compatibility, and battery safety.
  - ACK-paced BLE streaming engine with transfer progress and status display.
