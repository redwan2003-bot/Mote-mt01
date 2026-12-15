# MOTE (MT-01) — Pocket AI Companion & MOTE LABS

[![Firmware: ESP32-S3](https://img.shields.io/badge/Firmware-ESP32--S3%20SuperMini-FF5A1F.svg)](#firmware-architecture)
[![Display: 1.69" ST7789V2](https://img.shields.io/badge/Display-240x280%20IPS-0B0B0D.svg)](#hardware-specifications--pinout)
[![Android: 13+](https://img.shields.io/badge/Android-13%20(API%2033%2F34)-blue.svg)](#android-companion-app)
[![iOS: SwiftUI](https://img.shields.io/badge/iOS-SwiftUI%2016%2B-black.svg)](#ios-companion-app)
[![Status: Verified](https://img.shields.io/badge/Verification-Passed-success.svg)](docs/VERIFICATION_REPORT.md)

<p align="center">
  <img src="web/assets/mote_hero.jpg" alt="MOTE MT-01 Tabletop Studio Hero" width="680"/>
</p>

**MOTE (`MT-01`)** is a palm-sized, tactile ESP32-S3 pocket AI companion inspired by the smooth pebble silhouette of the Meta Muse Charm—engineered for Bambu Lab A1 FDM manufacturing (`55.0 × 63.0 × 25.0 mm`, Option B matte-black front bezel, `1.4 mm` Signal-Orange `#FF5A1F` perimeter seam, and frosted smoked-graphite translucent rear unibody).

<p align="center">
  <img src="web/assets/mote_dual.jpg" alt="MOTE MT-01 Dual Devices" width="335"/>
  <img src="web/assets/mote_knit_vortex.jpg" alt="MOTE MT-01 Particle Vortex" width="335"/>
</p>

<p align="center">
  <img src="web/assets/mote_carry_tote.jpg" alt="MOTE MT-01 Tote Carry" width="335"/>
  <img src="web/assets/mote_carry_belt.jpg" alt="MOTE MT-01 Belt Carry" width="335"/>
</p>

### MOTE LABS + Companion Ecosystem
- **Desktop Browser Studio ([`web/studio.html`](web/studio.html)):** 21 moods, PNG/SVG-to-dot importer, direct dot-grid editor with `Mirror X` + 50-step Undo/Redo, Dope Sheet timeline, Onion Skinning, Hardware Rituals Simulator (`What it means` log), and `/api/pack` LAN sync.
- **Android & iOS Companion Apps:** Native Jetpack Compose + SwiftUI MOTE LABS studios sharing the canonical [`mote_expression_pack.v1.json`](brand/mote_expression_pack.v1.json) MSB-first bitmask schema with chunked BLE + LAN sync.
- **ESP32-S3 Firmware (`firmware/`):** Low-RAM `< 40 KB` double-buffered DMA strip renderer (`240×280`, `Y_OFFSET = 20`, `invertDisplay(true)`), `INMP441` + `MAX98357A` shared I²S audio, `HLK-ZW111` 45° fingerprint unlock, `TTP223` rear Spark Dish, `MPU6050` IMU, and `10 mm` coin vibro haptics.

---

## Table of Contents
1. [System Architecture](#system-architecture)
2. [Hardware Specifications & Pinout](#hardware-specifications--pinout)
3. [Release Deliverables & Checksums](#release-deliverables--checksums)
4. [Factory Flashing Guide](#factory-flashing-guide)
5. [Android Companion App Setup](#android-companion-app-setup)
6. [Building from Source](#building-from-source)
7. [Cryptographic Security & OTA Protocol](#cryptographic-security--ota-protocol)
8. [Documentation Index](#documentation-index)

---

## System Architecture

```mermaid
graph LR
    subgraph "Lil Bean Keychain (ESP32-C3)"
        MCU["ESP32-C3 RISC-V 160MHz<br>4MB Flash"]
        OLED["1.3'' SH1106 OLED<br>(128x64 I2C)"]
        TOUCH["TTP223 Touch Pad<br>(GPIO7 Active-High)"]
        ADC["LiPo Battery ADC<br>(100k/100k Divider GPIO0)"]
        BLE_PERIPH["Custom GATT Peripheral<br>(Encrypted / Authenticated)"]
        
        MCU --> OLED
        TOUCH --> MCU
        ADC --> MCU
        MCU <--> BLE_PERIPH
    end

    subgraph "Android 13 Companion App"
        APP_UI["Jetpack Compose UI<br>(Material 3, Warm Pastel)"]
        BLE_CENTRAL["Android BLE Central<br>(Foreground Service)"]
        OTA_ENGINE["ACK-Paced OTA Engine<br>(ECDSA P-256 Parser)"]
        SEP_MON["Separation Monitor<br>(20s Grace Period)"]
        
        APP_UI <--> BLE_CENTRAL
        BLE_CENTRAL <--> OTA_ENGINE
        BLE_CENTRAL <--> SEP_MON
    end

    BLE_PERIPH <== "BLE Secure Connections (GATT)" ==> BLE_CENTRAL
```

### Key Capabilities
- **Cold Boot Animation:** Instant OLED boot rendering ("Pretty girl" letter-by-letter with animated "Sumu") within 2.6 seconds. No blocking Wi-Fi or network timeouts.
- **Interactive Moods:** Single-tap the capacitive touch sensor to cycle through 9 expressive bean portraits: *Normal, Happy, Surprised, Sleepy, Angry, Sad, Excited, Love, Suspicious*.
- **Separation & Finder Mode (Option A - Zero-App iOS / Android Pairing):** When paired directly via iOS Settings -> Bluetooth or the Android app, Bluetooth link loss (> 20s) automatically triggers `MODE_FINDER_LOST` on the physical keychain screen:
  ```text
       Lost Lil Bean
        01849630774
        Call me ASAP
  ```
  *(Text and numbers are horizontally centered and dynamically scaled with font fallback to guarantee zero horizontal clipping on any international phone number).*
- **Manual Emergency Backup (Option B - Triple-Tap Gesture):** Triple-tapping the touch sensor instantly toggles the emergency Lost screen on/off anytime (100% standalone hardware fallback, requiring zero phone, Bluetooth, or app setup). If already lost due to distance separation, a triple-tap snoozes separation alerts for 5 minutes.
- **Interleaved Apple iBeacon:** Simultaneously broadcasts connectable GATT advertisements and standard Apple iBeacon proximity packets (`0x4C00`, `0x02, 0x15`), unlocking iOS background wake-up and sub-meter distance radar ranging.
- **Battery Monitoring:** Safe 100 kΩ / 100 kΩ divider sampling with ADC curve-fitting calibration. Warns once on low battery (`<= 3650 mV`) and suppresses alerts until sustained recovery (`>= 3700 mV`). Boards without a divider safely report `UNKNOWN` and block OTA.
- **Zero Enclosure Cables:** Once assembled into the keychain case, all future upgrades happen wirelessly over BLE via signed `.lbo` bundles with physical touch confirmation.

---

## Hardware Specifications & Pinout

| Peripheral | Board Pin / GPIO | Connection / Specification |
|---|---|---|
| **MCU Board** | ESP32-C3 SuperMini | 4 MB Quad-SPI Flash (`DIO` mode @ 80 MHz), 160 MHz RISC-V |
| **OLED SDA** | `GPIO8` | I²C Data (to SH1106 `0x3C`) |
| **OLED SCL** | `GPIO9` | I²C Clock (shared with ESP32-C3 BOOT strapping pin; pull-up required) |
| **Touch Pad** | `GPIO7` | TTP223 Capacitive Touch output (Active-HIGH, momentary) |
| **Battery ADC** | `GPIO0` (`ADC1_CH0`) | 100 kΩ / 100 kΩ divider from switched VBAT rail to GND |
| **Power Supply** | `3V3` / `GND` | Single-cell LiPo (nominally 110–400 mAh), charged via TP4056 |

> [!NOTE]
> For complete schematic details, ADC calibration curve math, and divider configuration, see [docs/WIRING_AND_ADC_CALIBRATION.md](docs/WIRING_AND_ADC_CALIBRATION.md).

---

## Release Deliverables & Checksums

All production and verification artifacts are located under [`dist/`](dist/). Integrity hashes can be verified against [`dist/SHA256SUMS.txt`](dist/SHA256SUMS.txt).

| Artifact Path | Size (Bytes) | SHA-256 Digest | Description |
|---|---:|---|---|
| [`dist/factory/lilbean_v1.0.0_factory.bin`](dist/factory/lilbean_v1.0.0_factory.bin) | 801,600 | `03f431321a5a58bf944066f4288373b9a3a7e7e072bc523fa6576df5aae589e8` | Merged factory 4MB image for initial board flash (`v1.0.0`, battery divider enabled). |
| [`dist/factory/lilbean_v1.0.0_nodivider_factory.bin`](dist/factory/lilbean_v1.0.0_nodivider_factory.bin) | 792,032 | `0944bea689ec4f90e9e932b757d351fbbf757b349ed99888d77a8c6ef36b7111` | Merged factory image for boards without battery divider (`BAT_DIVIDER_POPULATED=0`). |
| [`dist/ota/lilbean_v1.0.0_app.bin`](dist/ota/lilbean_v1.0.0_app.bin) | 736,064 | `acd845d6ee357811f2442e1e557b527a5d8edf1195113aec5c49bbaed61d3e8b` | Raw application partition binary for firmware version `1.0.0` (`versionCode 10000`). |
| [`dist/ota/lilbean_v1.0.1_app.bin`](dist/ota/lilbean_v1.0.1_app.bin) | 735,936 | `f12028dbaac59240b5879bb8c4e329dfa8655a31c3fc014030fd0a972a524695` | Raw application partition binary for firmware version `1.0.1` (`versionCode 10001`). |
| [`dist/ota/lilbean_v1.0.1_signed.lbo`](dist/ota/lilbean_v1.0.1_signed.lbo) | 736,338 | `cdcb97e29d23f9c4fe81e6e75dce76b86d0b130ccfb43a9c3d8d368b55b9e6c2` | **Production OTA bundle**: ECDSA P-256 + SHA-256 signed `LBO1` package for wireless update. |
| [`dist/android/LilBean-v1.0.0-test-release.apk`](dist/android/LilBean-v1.0.0-test-release.apk) | 1,401,906 | `dd2da004773b3479a42472006cfb95d7741a70b8725d11a419349f260736401e` | Release APK: R8-minified, v2+v3 signed companion app for Android 8.0–14 (API 26–34) with Home Screen Widget. |
| [`dist/LilBean_v1.0.0_Release_Package.zip`](dist/LilBean_v1.0.0_Release_Package.zip) | ~3.8 MB | *(Release Bundle)* | Complete offline distribution archive containing all binaries, `.lbo` update, APK, and documentation. |

---

## Factory Flashing Guide

Initial programming requires flashing the merged factory image over USB-C before final enclosure assembly.

### 1. Flash Standard Factory Image (with Battery Divider)
```powershell
python -m esptool --chip esp32c3 --port COMx --baud 460800 `
  write-flash --flash-mode dio --flash-freq 80m --flash-size 4MB `
  0x0 dist/factory/lilbean_v1.0.0_factory.bin
```

### 2. Flash No-Divider Variant
```powershell
python -m esptool --chip esp32c3 --port COMx --baud 460800 `
  write-flash --flash-mode dio --flash-freq 80m --flash-size 4MB `
  0x0 dist/factory/lilbean_v1.0.0_nodivider_factory.bin
```

*(Replace `COMx` with your actual serial port name, e.g., `COM3` on Windows or `/dev/ttyACM0` on Linux).*

> [!TIP]
> If the ESP32-C3 does not enter download mode automatically, hold down the `BOOT` button (GPIO9), tap the `RESET` button, and then release `BOOT`.

---

## Android Companion App Setup

The Lil Bean companion app is built for Android 8.0 through Android 14 (`minSdk = 26`, `targetSdk = 34`), optimized for Android 13 Samsung One UI.

### Installation
Install the signed APK directly using `adb`:
```powershell
adb install -r dist/android/LilBean-v1.0.0-test-release.apk
```
Or transfer `LilBean-v1.0.0-test-release.apk` to the phone and install via Android's package installer.

### Permissions & Pairing
1. **Launch App:** The app opens with a smooth "Lil Bean" reveal.
2. **Grant Permissions:** Grant `Nearby Devices` (`BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`) and `Notifications` (`POST_NOTIFICATIONS`). The app uses `neverForLocation` so GPS/location is never requested or tracked.
3. **Physical Pairing Window:** Hold the touch pad on the Lil Bean for >= 5 seconds until the OLED displays `"PAIRING MODE"`.
4. **Pair:** In the app, tap **"Pair Lil Bean"**, select your device, and confirm the 6-digit passkey.
5. **Secure Bond:** Once bonded, the device will strictly reject any connection from secondary or unauthorized devices.

---

## Building from Source

### Firmware (PlatformIO)
Prerequisites: PlatformIO Core (`pio`) installed.

```bash
cd firmware

# Build v1.0.0 standard firmware
pio run -e v1_0_0

# Build v1.0.1 upgrade firmware
pio run -e v1_0_1

# Build no-divider variant
pio run -e nodivider
```

### Android App (Gradle)
Prerequisites: JDK 17 (Temurin recommended) and Android SDK Build-Tools 34.0.0.

```powershell
cd android

# Run unit tests (19/19 passing)
./gradlew testReleaseUnitTest

# Run lint checks
./gradlew lintRelease

# Assemble release APK
./gradlew assembleRelease
```

---

## Cryptographic Security & OTA Protocol

Lil Bean uses hardware-backed cryptographic checks across all operations:

1. **BLE Encryption & Authentication:**
   - Characteristic writes require `WRITE_ENC | WRITE_AUTHEN`.
   - Single-owner bonding: Only one phone may be bonded. Additional pairing requests outside the physical pairing window are automatically rejected and discarded.
2. **ECDSA P-256 + SHA-256 Signed OTA Bundles (`.lbo`):**
   - OTA bundles are packaged using `tools/ota_bundle/sign_lbo.py`.
   - The device checks signature validity using an embedded public key (`ota_public_key.h`).
   - The app verifies signatures client-side before upload (`LboBundleParser.kt`).
   - The firmware writes strictly to the inactive OTA partition (`ota_0` or `ota_1`), recalculates SHA-256 over flash, and re-verifies the ECDSA signature before changing the boot partition.
3. **Bootloader Anti-Rollback:**
   - ESP-IDF bootloader rollback (`CONFIG_BOOTLOADER_APP_ROLLBACK_ENABLE=1`) protects against bad updates. If new firmware fails to initialize or crash-loops, the bootloader automatically reverts to the working slot.

For comprehensive details on protocol framing, UUIDs, opcodes, and recovery modes:
- [docs/PROTOCOL_SPEC.md](docs/PROTOCOL_SPEC.md) — Full GATT service, characteristics, and packet schemas.
- [docs/RECOVERY_AND_SECURITY.md](docs/RECOVERY_AND_SECURITY.md) — Security model, anti-hijacking, and recovery procedures.

---

## Documentation Index

- [docs/VERIFICATION_REPORT.md](docs/VERIFICATION_REPORT.md) — Comprehensive QA, static analysis, unit test results, and physical bench test field guide.
- [docs/PROTOCOL_SPEC.md](docs/PROTOCOL_SPEC.md) — Complete BLE GATT specification, UUIDs, structs, and error codes.
- [docs/RECOVERY_AND_SECURITY.md](docs/RECOVERY_AND_SECURITY.md) — Threat model, security boundaries, rollback, and unbrick procedures.
- [docs/WIRING_AND_ADC_CALIBRATION.md](docs/WIRING_AND_ADC_CALIBRATION.md) — Hardware schematics, ADC voltage divider calculations, and battery thresholds.
- [docs/RELEASE_NOTES.md](docs/RELEASE_NOTES.md) — Detailed version changelog, release notes, and upgrade instructions.

---
*Lil Bean v1 — Engineering Deliverable — 2026-11-25*
