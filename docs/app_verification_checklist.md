# App Verification Checklist — 2026-11-28

Status key: **PASS** = completed automated check or confirmed source path; **FAIL** = attempted check failed; **UNVERIFIED** = needs a real device, Mac, or missing dependency. A source review cannot establish physical behavior.

## Android app

| Item from original checklist | Status | Evidence and action |
|---|---|---|
| Home: nightlight toggle | PASS (source); UNVERIFIED (device) | Requires connection and feature flag; local switch resets after 22 seconds. Physical OLED behavior needs paired keychain. |
| Home: Love Notes button and sheet | PASS (source); UNVERIFIED (device) | All 20 slots are selectable; save requires a connection, enabled flag, nonempty text, and a 47-byte UTF-8 limit. |
| Home: Decision Maker configuration | PASS (source); UNVERIFIED (device) | Save requires 2–8 nonempty choices of at most 15 UTF-8 bytes each and a connection. Draft choices are labelled as drafts. |
| Home: Heartbeat button | PASS (source); UNVERIFIED (device) | Disabled when offline or feature disabled. Notification return awaits device check. |
| Home: pause alerts controls | PASS (source); UNVERIFIED (notification) | 30 minutes, 2 hours, indefinite, and resume call monitor state; pausing clears an existing notification. |
| Settings: feature switches | PASS (source); UNVERIFIED (device) | Saved in Android preferences and resent on authenticated reconnect. Firmware now writes feature flags to NVS; new firmware must be built and flashed. |
| Settings: Emergency Finder contact | PASS (source); UNVERIFIED (device) | Validates 19-character phone field; Save requires connection; only persists after BLE acknowledgement. |
| Settings: permission request | PASS (source); UNVERIFIED (device) | Requests Bluetooth/notifications and, when SOS is enabled, SMS, phone, and optional location permissions. Android prompts need manual testing. |
| Buttons respect connection | PASS (source); UNVERIFIED (UI) | BLE actions require a connection. Local pause/settings navigation can work offline. Physical interaction still untested. |
| `testDebugUnitTest` / `testReleaseUnitTest` | PASS | 22 tests each, zero failures; includes fixed-size multibyte packet cases. |
| `assembleDebug` | PASS | Debug APK assembled after changes. Prior release APK in `dist` has **not** been regenerated. |
| `lintDebug` | PASS | Final lint task completed successfully (warnings remain). |
| `connectedAndroidTest` | FAIL / UNVERIFIED | Attempt could not resolve `android-test-plugin-host-additional-test-output:31.2.2` offline. `adb devices -l` found no attached device. No UI instrumentation tests exist under `src/androidTest`. |
| Manual paired-device smoke test | UNVERIFIED | No Android phone or paired Lil Bean attached. |

## iOS app

| Item from original checklist | Status | Evidence and action |
|---|---|---|
| Home: nightlight switch | PASS (source); UNVERIFIED (device) | Disabled without owner authentication or when feature disabled; local state expires after 22 seconds. |
| Home: Love Notes sheet | PASS (source); UNVERIFIED (device) | Save requires authentication, enabled flag, nonempty text, and <=47 UTF-8 bytes. |
| Home: Decision Maker sheet | PASS (source); UNVERIFIED (device) | Save requires authentication and 2–8 valid <=15-byte choices. |
| Home: Heartbeat button | PASS (source); UNVERIFIED (device) | Requires authentication and enabled feature flag. |
| Home: snooze button | PASS (source); UNVERIFIED (notification) | Local 1-hour, 4-hour, and 16-hour snooze options; timer checks alert state after expiration. |
| Settings: switches and contact | PASS (source); UNVERIFIED (device) | Toggles use AppStorage and send flags over BLE. Finder contact persists after device ACK. Permission prompt for notifications occurs at manager initialization; iOS settings handling still needs phone inspection. |
| Actions disabled without authenticated Bluetooth | PASS (source); UNVERIFIED (UI) | Mood picker and remote commands require authenticated owner; local snooze can work offline. |
| `xcodebuild test` / XCTest | FAIL / UNVERIFIED | `xcodebuild` is unavailable on this Windows host; project has only an app target and no XCTest target. |
| Manual paired-device smoke test | UNVERIFIED | No iPhone or keychain attached. |

## Common

| Item | Status | Evidence and action |
|---|---|---|
| Feature toggle persistence | PASS (source); UNVERIFIED (hardware) | Android preferences, iOS UserDefaults, and new firmware NVS save/load code. Existing factory/OTA binaries do not contain new code. |
| Emergency light via nightlight | UNVERIFIED | Command path and timeout present; requires firmware build, flash, and physical OLED inspection. |
| No crashes or UI glitches | UNVERIFIED | Unit tests/build cannot replace manual UI runs. Hard-coded affection percentages were removed from both apps. |
| Firmware build | FAIL / UNVERIFIED | PlatformIO cannot acquire `E:\pio\platforms.lock` in this restricted workspace; firmware change is source-only. |
| Host geometry and battery checks | PASS | Protocol sizes, display geometry, and battery lookup calculations passed. |
| Touch hardware check | UNVERIFIED | Serial test could not open COM5; no keychain attached. |

### Code fixes applied

- Corrected iOS device-info offsets, auth/battery codes, and fixed-size UTF-8 packet encoding.
- Serialized Android BLE owner commands and added acknowledgement handling for iOS commands.
- Fixed Android compilation imports, manifest lint requirement, emergency contact field, reconnection flag sync, and SOS permission request path.
- Removed unauthenticated BLE advertisement as an SOS trigger, and avoided reporting unconfirmed command delivery as success.
- Enabled Android 20-slot notes and all nine moods; validated decision inputs and fixed misleading affection and draft values.
- Persisted firmware feature flags in NVS and loaded them on boot.
- Added back navigation guard during OTA and cancellation handling; physical OTA behavior needs a paired device.

### Required device checks

1. Attach an Android phone and Lil Bean; run `connectedAndroidTest` with test dependencies available, then exercise every Home and Settings control and verify OLED behavior, notifications, reconnect, and reboot persistence.
2. On a Mac with Xcode, add an XCTest target, run `xcodebuild test`, and repeat the iOS paired-device controls and background separation checks.
3. Build and flash the updated firmware before testing NVS persistence. The distributed APK and firmware artifacts are older builds.

The user-supplied checklist lives under `C:\Users\Redwan Ahmmed\.gemini\antigravity\brain\...`, outside this workspace's writable roots. This project copy records the results without overwriting that protected original.
