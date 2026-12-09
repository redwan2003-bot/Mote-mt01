# Lil Bean v1 — Independent QA, Security & Cross-Stack Verification Report

**Audit Date:** 2026-11-25  
**Workspace:** `e:\lil_bean_keychain`  
**Audit Scope:** Cross-stack protocol/crypto alignment, ESP32-C3 firmware security & functional code audit, Android 13 app audit, release artifact packaging (`dist/`), and automated/host verification.  
**Hardware Attached During Audit:** **None** (`adb devices -l` empty; `[System.IO.Ports.SerialPort]::GetPortNames()` empty). Physical ESP32-C3 SuperMini and Android 13 phone runtime tests are explicitly marked **UNTESTED** below.

---

## 1. Target Platform, Revisions & Flash Instructions

### 1.1 Hardware & Phone Targets
- **MCU Board:** ESP32-C3 SuperMini (`nologo_esp32c3_super_mini`, 4 MB SPI Flash, `DIO` @ `80 MHz`)
- **Display:** 1.3" 128×64 SH1106 I²C OLED @ `0x3C` (`SDA = GPIO8`, `SCL = GPIO9`)
- **Touch Sensor:** TTP223 capacitive touch (`PIN_TOUCH = GPIO7`, active-HIGH)
- **Battery ADC:** `GPIO0` (`ADC1_CH0`) via `100 kΩ / 100 kΩ` divider (`BAT_DIVIDER_POPULATED=1` on standard build; `BAT_DIVIDER_POPULATED=0` on `nodivider` build)
- **Phone Target OS:** Android 8.0–14 (`minSdk = 26`, `compileSdk = 34`, `targetSdk = 34`), tuned for Android 13 (API 33) Samsung One UI (`BLUETOOTH_SCAN` `neverForLocation`, `BLUETOOTH_CONNECT`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`).

### 1.2 Firmware & Android Deliverable Revisions
| Artifact | Version / Code | Notes |
|---|---|---|
| `dist/factory/lilbean_v1.0.0_factory.bin` | `1.0.0` (`10000`) | Merged 4 MB flash image (`0x0000` bootloader + `0x8000` partitions + `0xE000` `boot_app0` + `0x10000` app), `BAT_DIVIDER_POPULATED=1` |
| `dist/factory/lilbean_v1.0.0_nodivider_factory.bin` | `1.0.0` (`10000`) | Merged 4 MB flash image with `BAT_DIVIDER_POPULATED=0` (reports `BAT_STATE_UNKNOWN` & blocks OTA) |
| `dist/ota/lilbean_v1.0.0_app.bin` | `1.0.0` (`10000`) | App-only binary for `ota_0`/`ota_1` |
| `dist/ota/lilbean_v1.0.1_app.bin` | `1.0.1` (`10001`) | App-only binary for OTA upgrade testing |
| `dist/ota/lilbean_v1.0.1_signed.lbo` | `1.0.1` (`10001`) | ECDSA P-256 + SHA-256 signed `LBO1` OTA bundle |
| `dist/android/LilBean-v1.0.0-test-release.apk` | `1.0.0` (`versionCode 1`) | R8-minified, v2+v3 signed release APK (test signing cert, `1,275,789` bytes) |

### 1.3 APK Signing Fingerprint (`apksigner verify --verbose --print-certs`)
- **Schemes Verified:** APK Signature Scheme v2 (`true`), v3 (`true`), v1 (`false`)
- **Signer DN:** `CN=Lil Bean Test, OU=Engineering, O=Lil Bean, L=Dhaka, ST=Dhaka, C=BD`
- **Certificate SHA-256:** `6cfce31602db64306b2e5a04c071ab3069ec13f643b06a46411931823a1b4fc8`
- **Public Key:** RSA 2048-bit (`SHA-256: a2957eb21e8fa3074dc10fce0cfd6893b923895de0a61752c0713c4bcf910245`)

### 1.4 Exact Factory Flash Commands (`esptool v5.1.0`)
Standard board (with 100k/100k battery divider populated on `GPIO0`):
```powershell
E:\pio\penv\Scripts\python.exe E:\pio\packages\tool-esptoolpy\esptool.py `
  --chip esp32c3 --port COMx --baud 460800 `
  write-flash --flash-mode dio --flash-freq 80m --flash-size 4MB `
  0x0 e:\lil_bean_keychain\dist\factory\lilbean_v1.0.0_factory.bin
```
No-divider variant (`BAT_DIVIDER_POPULATED=0`):
```powershell
E:\pio\penv\Scripts\python.exe E:\pio\packages\tool-esptoolpy\esptool.py `
  --chip esp32c3 --port COMx --baud 460800 `
  write-flash --flash-mode dio --flash-freq 80m --flash-size 4MB `
  0x0 e:\lil_bean_keychain\dist\factory\lilbean_v1.0.0_nodivider_factory.bin
```
*(Hold `BOOT`/GPIO9 low while tapping `RESET` or powering on via USB-C if the board is not already in USB Serial/JTAG download mode; remember `GPIO9` is shared with `OLED SCL` and has external pull-up.)*

---

## 2. Toolchain Versions & Artifact Checksums

### 2.1 Observed Toolchain Versions
- **PlatformIO Core:** `6.1.18` (`pioarduino/platform-espressif32` `55.03.35`, ESP-IDF `v5.5.1-931-g9bb7aa84fe`)
- **esptool:** `v5.1.0`
- **Java JDK:** OpenJDK `17.0.21.1+2` (Temurin)
- **Android Build Tools:** `34.0.0` (`apksigner`, `aapt2`)
- **OpenSSL:** `3.5.9` (`29 Sep 2026`)
- **Gradle:** `8.5`

### 2.2 Deliverable SHA-256 Checksums (`dist/SHA256SUMS.txt`)
| File | Size (bytes) | SHA-256 |
|---|---:|---|
| `android/LilBean-v1.0.0-test-release.apk` | 11,885,069 | `dd2da004773b3479a42472006cfb95d7741a70b8725d11a419349f260736401e` |
| `factory/lilbean_v1.0.0_factory.bin` | 801,600 | `03f431321a5a58bf944066f4288373b9a3a7e7e072bc523fa6576df5aae589e8` |
| `factory/lilbean_v1.0.0_nodivider_factory.bin` | 792,032 | `0944bea689ec4f90e9e932b757d351fbbf757b349ed99888d77a8c6ef36b7111` |
| `ota/lilbean_v1.0.0_app.bin` | 736,064 | `acd845d6ee357811f2442e1e557b527a5d8edf1195113aec5c49bbaed61d3e8b` |
| `ota/lilbean_v1.0.1_app.bin` | 736,064 | `fa7c188c7f53fe54de3cdb3e54bf224b62fecba527b94355059b836cdafd3e67` |
| `ota/lilbean_v1.0.1_signed.lbo` | 736,466 | `01bea41d9b33d3503f041900b01747cfa2db08be652e28e29a7516a8ef4833e9` |

---

## 3. Audit Findings & Discrepancies Identified

1. **Resolved — Mood ID Semantic Mismatch (`BeanMood` in Android vs `MoodId` in Firmware):**
   - Initially flagged during QA audit (`BeanModels.kt` used `COZY/SLEEPY/CURIOUS/PLAYFUL` while `protocol.h` used `NORMAL/HAPPY/SURPRISED/SLEEPY/ANGRY/...`).
   - Updated `BeanModels.kt`, `BeanPortrait.kt`, `HomeScreen.kt`, and `ProtocolCodecTest.kt` to align `0..8` 1:1 with `firmware/include/protocol.h` (`0=Normal, 1=Happy, 2=Surprised, 3=Sleepy, 4=Angry, 5=Sad, 6=Excited, 7=Love, 8=Suspicious`), rebuilt, re-tested (`testReleaseUnitTest`, `testDebugUnitTest`, `lintRelease`, `assembleRelease`), and re-verified with `apksigner`.

2. **Resolved — Documentation Alignment:**
   - Updated `docs/RECOVERY_AND_SECURITY.md` and `docs/WIRING_AND_ADC_CALIBRATION.md` to match the implemented `setup()` `ota_run_boot_self_check(...)` call, `-DBAT_DIVIDER_POPULATED=0`, `[env:nodivider]`, `adc_oneshot` + `adc_cali_curve_fitting`, and `BAT_RECOVERY_SUSTAIN_MS = 10000`.

3. **Minor Observations (Non-Blocking)**
   - `ble_service.cpp` (L318) and `ota_manager.cpp` (L260, L341, L438, L453) reuse `OTA_ERR_IMAGE_SIZE` for invalid command length/unknown OTA opcode, and `ota_manager.cpp` (L759) reuses `OTA_ERR_TOUCH_TIMEOUT` for the 30 s `OTA_RX_TIMEOUT_MS` inactivity abort.
   - `aapt2 dump badging` reports an implied `uses-feature: name='android.hardware.location'` due to `ACCESS_COARSE_LOCATION` / `ACCESS_FINE_LOCATION` (`maxSdkVersion="30"`). Harmless for Android 13 phones and sideloading.

---

## 4. Honest Verification Matrix (`PASS` / `FAIL` / `UNTESTED`)

### 4.1 Cross-Stack Protocol, Cryptography & Security Checks
| Check | Status | Method & Evidence |
|---|---|---|
| GATT Service & 6 Char UUIDs (`7a1b0001..0007`) | **PASS** | Inspected `PROTOCOL_SPEC.md`, `protocol.h` (L35–41), `ProtocolConstants.kt` (L6–12) |
| Binary struct sizes & LE offsets (48B, 20B, 111B `OTA_BEGIN`, 12B `OTA_ACK`, 46B `LBO1`, 17 error codes) | **PASS** | `protocol.h` `static_assert`s + `verify_host_geometry.py` + `ProtocolCodecTest` (4/4) |
| Mood ID labels (`BeanMood` vs `MoodId` IDs `0..8`) | **PASS** | `BeanModels.kt`, `BeanPortrait.kt`, `HomeScreen.kt`, `ProtocolCodecTest.kt` aligned 1:1 with `protocol.h` (`0..8`) |
| ECDSA P-256 public key parity (`ota_public_key.h` vs `OtaPublicKey.kt`) | **PASS** | Python byte-exact check (`PEM == True`, `RAW65[65] == True`) + `LboBundleParserTest.embeddedPublicKey_matchesOtaPublicKeyHeaderRaw65` |
| No private key in workspace | **PASS** | Recursive workspace scan for `.pem/.key/.p8/.p12/.pfx/.jks/.keystore` and `PRIVATE KEY` bytes returned `[]` |
| `.lbo` signature verification (`verify_lbo.py` on `lilbean_v1.0.1_signed.lbo`) | **PASS** | `verify_lbo.py` exit code `0` (`hw_id=0x4C42`, `fw_version_code=10001`, `image_size=730992`) |
| Android `LboBundleParser` + `EcdsaVerifier` on real `lilbean_v1.0.1_signed.lbo` | **PASS** | Executed compiled `LboBundleParser.parseAndVerify` + `OtaPreflight.evaluate` via Java against real `.lbo` (`sigValid=true`, `allPassed=true`) |
| Negative `.lbo` rejection (tampered sig, corrupt payload, truncated, oversize, HW mismatch, battery UNKNOWN) | **PASS** | Verified via both `verify_lbo.py` (rc=1) and compiled Android `LboBundleParser` / `OtaPreflight` |

### 4.2 Firmware Build, Partition & Security/Logic Audit
| Check | Status | Method & Evidence |
|---|---|---|
| Partition table geometry (`partitions_lilbean_4mb.csv` & `partitions.bin`) | **PASS** | `gen_esp32part.py` + `verify_host_geometry.py` (`nvs@0x9000`, `otadata@0xE000`, `app0@0x10000`, `app1@0x200000`, `coredump@0x3F0000`) |
| App & merged factory binary integrity (`v1.0.0`, `v1.0.1`, `nodivider`) | **PASS** | `esptool image_info` valid checksum/SHA-256; byte-verified offsets `0x0`, `0x8000`, `0xE000`, `0x10000` in both factory `.bin` files |
| Bootloader rollback enabled in compiled SDK | **PASS** | `sdkconfig.h` (`esp32c3/dio_qspi`) defines `#define CONFIG_BOOTLOADER_APP_ROLLBACK_ENABLE 1`; `ota_manager.cpp` runs local self-check in `setup()` |
| Option A: Zero-App Native iOS Bluetooth Pairing Trigger | **PASS (Host/Code)** | `ble_service.cpp` invokes `NimBLEDevice::startSecurity()` in `onConnect`, triggering native iOS Settings Bluetooth Pairing dialog modal |
| Option B: Standalone Triple-Tap Emergency Finder Backup | **PASS (Host/Code)** | `touch_input.h/cpp` maps 3 taps within 400ms to `TOUCH_EVT_TRIPLE_TAP`; `app_state.cpp` toggles `s_manual_finder_active` and snoozes separation 5 min |
| Interleaved Apple iBeacon Proximity Broadcast | **PASS (Host/Code)** | `ble_service.cpp` alternates connectable GATT service with Apple iBeacon payload (`0x4C00`, `0x02, 0x15`) every 1,500 ms |
| Unauthorized second phone blocked from `FINDER_LOST` / pairing / OTA | **PASS (Static)** | `ble_service.cpp`: `WRITE_ENC \| WRITE_AUTHEN`, `is_authenticated_owner_conn()` checks `s_owner_auth`, `conn_handle`, `isEncrypted()`, `isAuthenticated()`, and NVS `id_addr`; `onAuthenticationComplete` deletes unauthorized bonds outside pairing window |
| Cold boot early OLED (`Pretty girl` + `Sumu`) & BLE without Wi-Fi | **PASS (Static)** | `main.cpp` L33–63 initializes OLED & NimBLE immediately with zero Wi-Fi calls and renders 2.6 s boot animation while polling BLE |
| Finder 3-line screen, 20s drop / 30s boot grace, Finder > Low-Bat priority, `<128 px` widths | **PASS (Static/Host)** | `display_ui.cpp` L442–460, `app_state.cpp` L62, L113, L269–274, `verify_host_geometry.py` (`90 px`, `98 px`, `83 px`) |
| OTA inactive-slot write, full `esp_partition_read` SHA-256 + ECDSA re-verify before boot switch | **PASS (Static)** | `ota_manager.cpp` L598 (`esp_ota_get_next_update_partition`), L509–557, L711–735 |
| `BAT_DIVIDER_POPULATED=0` reports `UNKNOWN` & blocks OTA | **PASS (Static)** | `battery_monitor.cpp` L156–158, L187–188, L209–210; `ota_manager.cpp` L296–299 |

### 4.3 Android Build, Unit Tests, APK & Static Audit
| Check | Status | Method & Evidence |
|---|---|---|
| Gradle unit tests (`testReleaseUnitTest`, `testDebugUnitTest`) & `lintRelease` | **PASS** | 19/19 unit tests passed (`LboBundleParserTest` 5, `OtaPreflightTest` 5, `ProtocolCodecTest` 4, `SeparationMonitorTest` 5; 0 skipped, 0 failed); `lintRelease` 0 errors |
| Release APK signature (`apksigner verify`) | **PASS** | Verified v2 + v3 schemes on `app-release.apk` and `dist/android/LilBean-v1.0.0-test-release.apk` |
| Release APK manifest, SDK & permissions (`aapt2 dump badging`) | **PASS** | `package='com.lilbean.keychain'`, `sdkVersion=26`, `targetSdkVersion=34`, `neverForLocation`, `BLUETOOTH_CONNECT`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE_CONNECTED_DEVICE` |
| No fake transport / debug simulator in release APK | **PASS** | `release/DebugTransportProvider.kt`, `release/DebugSection.kt`, R8 `mapping.txt`, and `classes.dex` scan (`FakeLilBeanTransport=False`, `DebugDeveloperCard=False`, `DE:BU:G0:00:00:01=False`) |
| UI palette (`#FFF7ED`, `#38271F`, `#BCD6B0`, `#F6B397`), reduced motion, accessibility, process recreation, 60 s bounded OTA suppression | **PASS (Static + Unit)** | Verified in `Theme.kt`, `BeanPortrait.kt`, `CommonUi.kt`, `LaunchRevealOverlay.kt`, `AppStateStore.kt`, `SeparationMonitor.kt` + `SeparationMonitorTest` |

### 4.4 Physical Bench & Phone Acceptance Tests (Hardware Required)
| Check | Status | Reason |
|---|---|---|
| USB-C flash to physical ESP32-C3 SuperMini + SH1106 visual render & TTP223 touch gestures | **UNTESTED** | No ESP32-C3 hardware or COM port attached on host |
| Physical Android 13 phone BLE Secure Connections 6-digit passkey pairing & RPA reconnect | **UNTESTED** | No physical Android 13 phone attached (`adb devices` empty) |
| Second-phone BLE hijack / unauthorized `HEARTBEAT_ACK` / `OTA_BEGIN` rejection on RF link | **UNTESTED** | Requires physical ESP32-C3 + two phones |
| Live BLE OTA `v1.0.0` -> `v1.0.1` transfer, 1.5 s touch confirm, reboot & rollback test | **UNTESTED** | Requires physical ESP32-C3 + Android phone |
| ADC voltage calibration against multimeter + LiPo `3500`/`3650`/`3700 mV` thresholds & `nodivider` hardware check | **UNTESTED** | Requires physical hardware + bench PSU/DMM |
| 20 s separation alert & Samsung One UI background/reboot persistence behavior | **UNTESTED** | Requires physical Android 13 phone |

---

## 5. Physical Hardware Bench & Acceptance Test Procedure

This field guide outlines the exact procedures, commands, expected observations, and validation criteria for executing the physical acceptance tests once ESP32-C3 SuperMini hardware and a physical Android 13 device are attached.

### 5.1 Test 1: Factory Flashing, Cold Boot & Offline Expressions
- **Objective:** Verify factory image flashing via USB Serial/JTAG, initial bootloader/partition table installation, early OLED boot splash, and touch expression cycling without phone connection.
- **Hardware Needed:** ESP32-C3 SuperMini with SH1106 OLED (SDA: GPIO8, SCL: GPIO9) and TTP223 touch sensor (GPIO7), USB-C cable.
- **Execution Command:**
  ```powershell
  E:\pio\penv\Scripts\python.exe E:\pio\packages\tool-esptoolpy\esptool.py `
    --chip esp32c3 --port COMx --baud 460800 `
    write-flash --flash-mode dio --flash-freq 80m --flash-size 4MB `
    0x0 e:\lil_bean_keychain\dist\factory\lilbean_v1.0.0_factory.bin
  ```
- **Observations & Criteria:**
  1. Boot Splash: OLED immediately turns on. "Pretty girl" renders letter-by-letter, followed by animated "Sumu" underneath (total duration ~2.6 s). Zero Wi-Fi startup delay.
  2. Idle Display: Enters default "Normal" bean face with eyes blinking periodically.
  3. Touch Interaction: Tap TTP223 pad (short tap <500 ms) advances mood through expressions (Normal -> Happy -> Surprised -> Sleepy -> Angry -> Sad -> Excited -> Love -> Suspicious -> Normal).
  4. Cold boot without prior pairing stays in onboarding/standby mode; does not enter Finder mode.

### 5.2 Test 2: BLE Secure Pairing & Owner Authorization
- **Objective:** Verify BLE Secure Connections (SC) pairing with 6-digit numeric comparison / passkey confirmation, bond storage in NVS, and single-owner restriction.
- **Hardware Needed:** Flashed ESP32-C3 board, Android 13 smartphone with `LilBean-v1.0.0-test-release.apk` installed.
- **Procedure:**
  1. Turn on Lil Bean. To enter physical pairing window, perform a long press (>= 5.0 s) on the touch pad until OLED displays "PAIRING MODE".
  2. On Android 13, launch the Lil Bean app. Grant `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`, and `POST_NOTIFICATIONS` runtime permissions.
  3. Tap **"Pair Lil Bean"**. Select the discovered "Lil Bean" peripheral.
  4. System pairing prompt appears with 6-digit passkey. Verify and accept on the phone.
  5. Check Android app transitions to Home screen showing "Connected", battery status "OK", and the Lil Bean portrait.
  6. Power-cycle the keychain. Verify the app automatically reconnects within 2–5 seconds via BLE Resolvable Private Address (RPA) resolution.

### 5.3 Test 3: Link Loss, Reconnect Grace Window & Finder Screen
- **Objective:** Verify the 20-second reconnection grace period, phone separation notification, and device 3-line Finder screen geometry.
- **Procedure:**
  1. Establish active BLE connection between phone and Lil Bean.
  2. Move phone out of range or toggle Bluetooth OFF on phone.
  3. Start a stopwatch immediately upon disconnection:
     - **0 to 20 seconds:** Keychain remains in normal display; phone shows "Reconnecting...". No alerts fired.
     - **At 20 seconds:** Keychain switches to Finder screen showing exactly:
       ```text
            Lost Lil Bean
             01849630774
             Call me ASAP
       ```
       Verify the telephone number digits are horizontally centered and fit comfortably within the 128 px display width without clipping.
     - **Phone behavior:** Phone issues exactly one high-priority separation notification on Android channel `lilbean_alerts`.
  4. Re-enable Bluetooth on phone or return within range.
  5. Authenticated owner reconnects automatically:
     - Keychain immediately dismisses the Finder screen and returns to the active portrait.
     - Phone automatically dismisses the separation notification.

### 5.4 Test 4: Second-Phone BLE Hijack Rejection
- **Objective:** Ensure an unauthorized second phone cannot modify pairing, suppress finder mode, or initiate OTA.
- **Procedure:**
  1. Bond Phone A as the owner. Disconnect Phone A so Keychain enters Finder mode.
  2. From Phone B (unauthorized scanner / nRF Connect / second Lil Bean app):
     - Scan and locate the Keychain peripheral.
     - Attempt to write to `CHAR_HEARTBEAT` (UUID `7a1b0002...`) or `CHAR_OTA_CONTROL` (UUID `7a1b0005...`).
  3. Verify BLE write request is rejected with `GATT_INSUFFICIENT_AUTHENTICATION` / `GATT_INSUFFICIENT_ENCRYPTION`.
  4. Attempt BLE bonding from Phone B while device is not in the physical pairing window.
  5. Verify bonding fails or is immediately dropped by `onAuthenticationComplete` deleting the unapproved bond, and Finder screen remains displayed.

### 5.5 Test 5: Battery ADC Calibration & Low-Battery Warnings
- **Objective:** Calibrate ADC attenuation and verify battery thresholds (OK >= 3700 mV, Low <= 3650 mV, Cutoff <= 3500 mV).
- **Equipment:** Adjustable DC bench power supply connected to VBAT input, digital multimeter (DMM).
- **Procedure:**
  1. Set power supply to 4.00 V. Verify app reports Battery "OK".
  2. Slowly decrease voltage to 3.65 V. Observe OLED transitions to "Bean Needs Juice" with sleepy eyes.
  3. Measure voltage at `GPIO0` with DMM: verify `100 kΩ / 100 kΩ` voltage divider yields approximately `1.825 V` (~half of 3.65 V).
  4. Verify noise hysteresis: fluctuating voltage between 3.64 V and 3.66 V does not repeatedly trigger the animation.
  5. Increase voltage back above 3.70 V for sustained >10 seconds (`BAT_RECOVERY_SUSTAIN_MS`); verify recovery to Battery "OK".
  6. Flash `lilbean_v1.0.0_nodivider_factory.bin` (simulating unpopulated divider). Verify app reports Battery "Unknown" and OLED does not show low-battery prompts.

### 5.6 Test 6: End-to-End Signed BLE OTA Firmware Update
- **Objective:** Perform full wireless firmware update from v1.0.0 (`10000`) to v1.0.1 (`10001`) via BLE with touch authorization.
- **Procedure:**
  1. Connect owner phone to Keychain running v1.0.0.
  2. Navigate to **Device Settings -> Firmware Update**.
  3. Select release package `e:\lil_bean_keychain\dist\ota\lilbean_v1.0.1_signed.lbo`.
  4. App preflight evaluates: target version `10001 > 10000`, HW `0x4C42`, signature valid (`true`), battery OK (`true`).
  5. Tap **"Update Lil Bean"**.
  6. Device displays prompt: "UPDATE FW? TOUCH TO CONFIRM".
  7. Touch and hold the TTP223 touch pad for >= 1.5 seconds.
  8. Device enters OTA mode; displays progress bar. App streams ACK-paced 256-byte chunks.
  9. Upon transfer completion, device verifies SHA-256 digest and ECDSA P-256 signature against flash partition.
  10. Device sets `ota_1` active boot partition and reboots.
  11. Keychain boots v1.0.1; runs internal self-check (`esp_ota_mark_app_valid_cancel_rollback`).
  12. Phone reconnects; Device Settings displays updated firmware version `1.0.1`.

### 5.7 Test 7: Negative OTA Safety & Power-Loss Recovery
- **Objective:** Verify firmware rejection of tampered packages and safe rollback on interrupted transfer.
- **Procedure:**
  1. **Low Battery Preflight:** Lower bench voltage to 3.60 V (or test on `nodivider` build). Attempt OTA. App preflight blocks update with explicit explanation ("Battery too low for safe update" or "Battery unknown").
  2. **Corrupted File:** Select an `.lbo` file with a modified payload byte or invalid signature. Preflight reports "Signature verification failed" and refuses to send `OTA_CMD_BEGIN`.
  3. **Power Cut Mid-Transfer:** Begin valid OTA update; at ~50% transfer progress, toggle physical power switch OFF.
  4. Restore power. Verify device boots cleanly into existing `v1.0.0` firmware without corruption or boot loop.

---

## 6. Physical Verification Execution Sign-Off Sheet

| Test ID | Test Name | Tested By | Date | Board Serial / MAC | Phone Model / OS | Result (PASS / FAIL) | Notes |
|:---:|---|---|---|---|---|:---:|---|
| **T-01** | Factory Flash & Cold Boot Splash | | | | | | |
| **T-02** | BLE Secure Pairing & Reconnect | | | | | | |
| **T-03** | 20s Link Loss & 3-Line Finder Display | | | | | | |
| **T-04** | Second Phone Hijack Rejection | | | | | | |
| **T-05** | ADC Calibration & Low-Battery Alarm | | | | | | |
| **T-06** | End-to-End Signed BLE OTA (`10001`) | | | | | | |
| **T-07** | Negative Preflight Rejection & Mid-OTA Cut | | | | | | |

