# Lil Bean v1 — Security, Recovery & Android Behavior Reference

## 1. Cryptographic & Ownership Boundaries

1. **OTA Signing Key Separation:**
   - The ECDSA P-256 (`prime256v1` / `secp256r1`) private signing key NEVER ships inside the firmware binary, Android APK, or source repository.
   - Only the public key is compiled into:
     - `firmware/include/ota_public_key.h` (used by `mbedtls` on ESP32-C3)
     - `OtaPublicKey` in the Android companion app (used for local preflight verification before BLE transfer)
   - For test releases (`v1.0.0` → `v1.0.1`), a separate disposable test keypair is used via `tools/ota_bundle/sign_lbo.py`. Production builds must inject a separate hardware-protected/HSM production public key and keep the production private key offline.

2. **BLE Single-Owner Bonding & Anti-Hijack Protection:**
   - Lil Bean enforces `BLE_HS_IO_DISPLAY_ONLY` with MITM + Secure Connections + Bonding (`max_bonds = 1` owner identity persisted in NVS).
   - A nearby scanner or second phone cannot:
     - Clear `FINDER_LOST` mode (requires encrypted + MITM-authenticated link matching stored bonded owner identity + `CHAR_OWNER_CTRL` `HEARTBEAT_ACK`).
     - Write `CHAR_OWNER_CTRL`, `CHAR_OTA_CTRL`, or `CHAR_OTA_DATA` (`WRITE_ENC | WRITE_AUTHEN` + explicit owner identity check).
     - Hijack pairing silently outside the physically authorized pairing window (`4 rapid taps` within `1.8 s`, or `2.5 s` touch hold at cold boot, or first-time unpaired boot).

3. **OTA Atomicity & Rollback Recovery:**
   - Firmware updates write ONLY to the inactive OTA partition (`ota_0` or `ota_1`), leaving the active partition intact until the entire image is read back from flash, hashed (SHA-256), verified against the ECDSA P-256 signature, and validated by `esp_ota_end()`.
   - Bootloader is built with `CONFIG_BOOTLOADER_APP_ROLLBACK_ENABLE=y` and `CONFIG_BOOTLOADER_WDT_ENABLE=y` (`9000 ms`).
   - On first boot of a newly flashed slot (`ESP_OTA_IMG_PENDING_VERIFY`), firmware initializes hardware (NVS, SH1106 OLED I²C probe, NimBLE) and runs `ota_run_boot_self_check(nvs_ok, oled_ok, ble_ok)` immediately in `setup()` before entering normal operation, calling `esp_ota_mark_app_valid_cancel_rollback()` locally without requiring the owner's phone to be present.
   - If the new app crashes, hangs, or fails hardware init before confirmation, the bootloader automatically rolls back to the previous working OTA slot on the next reset.

4. **Unrecoverable Failure Limits (Post-Assembly Sealed Case):**
   - Because the customer cannot connect a USB-C programming cable after enclosure assembly, the following hardware/low-level failures cannot be recovered over BLE OTA and require opening the case to re-flash via USB-C Serial/JTAG (`esptool`):
     - Corruption of the ROM/2nd-stage **bootloader** (`0x0000`), **partition table** (`0x8000`), or **`otadata`** (`0xE000`) sectors.
     - Both `ota_0` and `ota_1` simultaneously erased or corrupted.
     - Physical LiPo depletion below regulator dropout (`< ~3.0–3.3 V`), open battery switch, or damaged flash/MCU hardware.
     - Attempting BLE OTA on an unpopulated/stock DeskBuddy board that lacks the factory 2-slot OTA bootloader & partition table.

---

## 2. Android 13 (Samsung One UI) Background & Permission Limitations

1. **Runtime Permissions (Android 13 / API 33):**
   - `BLUETOOTH_SCAN` (with `usesPermissionFlags="neverForLocation"` — no `ACCESS_FINE_LOCATION` prompt needed on Android 12/13+).
   - `BLUETOOTH_CONNECT` (required for GATT connection, bonding, and `BluetoothManager.getConnectedDevices`).
   - `POST_NOTIFICATIONS` (required on Android 13 to display separation alerts and foreground BLE service notification).
   - If any permission is denied, the UI displays an inline explanation directly next to the affected feature (`Pair Lil Bean`, `Pause alerts`, `Test alert`, `Monitor link`) with a shortcut to request or open App Settings.
2. **Paired List vs. Active Link:**
   - `BluetoothAdapter.getBondedDevices()` only proves a stored bond key, NOT an active radio link. Home status (`Connected` / `Reconnecting` / `Disconnected`) is driven strictly by live `BluetoothGattCallback` connection state + authenticated `CHAR_STATUS` read/notifications.
3. **Android Force-Stop & OS Background Limits:**
   - **User Force-Stop:** On Android 13 (and Samsung One UI), if the user explicitly Force-Stops the app in System Settings, Android stops the `ForegroundService` (`connectedDevice`), cancels alarms/receivers, and does NOT wake the app for `CompanionDeviceManager` presence or BLE events until the user manually relaunches the app.
   - **Samsung Adaptive Battery / Sleeping Apps:** One UI may throttle background processes if battery optimization is restricted; `CompanionDeviceManager` association (`REQUEST_OBSERVE_DEVICE_PRESENCE` where supported) + a visible `connectedDevice` foreground service mitigates normal Doze, and the UI surfaces a diagnostic warning if notification/Bluetooth permissions or background service state are degraded.
   - **Process Recreation:** Persisted state (`pairedDeviceAddress`, `pairedDeviceName`, `lastKnownFwVersion`, `lastKnownBatteryState`, `lastConnectedEpochMs`, `pauseUntilEpochMs`, `outageAlertIssued`, `expectedOtaRebootUntilMs`) is stored in SharedPreferences/DataStore so OS process kill & restart reconstructs UI and alert state accurately without inventing a live connection.
