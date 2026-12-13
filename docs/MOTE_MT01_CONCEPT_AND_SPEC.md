# MOTE (`MT-01`) — Complete Product Concept & Master Specification

**Project:** MOTE (`MT-01`) Pocket AI Companion  
**Owner:** Redwan Ahmmed  
**Repositories:** `redwan2003-bot/Lil_Bean` (ESP32-S3 Firmware) · `lil-bean-pwa` (Companion Web App)  
**Hardware Revision:** v5 (OpenSCAD + Trimesh Verified: 3 Watertight Bodies, 0 STL Mesh Interference Hits)  
**Date:** December 2026  

---

## 1. Product Vision & Form Factor
MOTE (`MT-01`) is a palm-sized, tactile ESP32-S3 pocket AI companion inspired by the smooth pebble silhouette of the Meta Muse Charm—engineered specifically for **Bambu Lab A1** FDM manufacturing without screws or custom injection-molded glass.

Instead of fragile edge-to-edge curved glass, MOTE uses the **Option B Wide-Bezel Matte-Black Architecture**:
- A flat, face-down printed **Matte-Black (`#0B0B0D`)** front bezel frames a crisp, recessed `1.69"` ST7789V2 IPS display (`240 × 280 px`, `28.0 × 32.65 mm` active window, `R4.5 mm` corners, `0.5 mm` protective 45° chamfer).
- A **1.4 mm exposed Signal-Orange (`#FF5A1F`) perimeter accent seam** wraps the forward split plane (`Z = 3.5–4.9 mm`).
- A **Frosted Smoked-Graphite (`#2B2D30`) translucent PETG rear unibody cup** reveals subtle internal silhouettes while housing the radial 45° fingerprint sensor, upper-rear concave capacitive **Spark Dish**, debossed `MOTE` wordmark, lower-rear pill micro-perforation speaker grille, micro-fluted lower grip ribs, bottom USB-C port, and recessed lower-right lanyard anchor.

---

## 2. Core Feature Set (Firmware + PWA + Telemetry)

| Pillar | Hardware Input/Output | Experience |
| :--- | :--- | :--- |
| **Live I²S Voice AI** | `INMP441` MEMS mic + `MAX98357A` amp + `24×15 mm` oval speaker | Push/touch-to-talk conversational AI assistant with expressive animated eyes/particle vortex on the 1.69" IPS display. |
| **Modes & Haptic Moods** | `1.69"` IPS LCD + `10 mm` coin vibration motor | Distinct animated states (Idle, Listening, Thinking, Happy, Alert, Focus) paired with crisp tactile haptic pulses. |
| **IMU Shake & Gestures** | `MPU6050` 6-axis IMU | Shake-to-wake, tilt reactions, flip-to-mute/sleep, and playful kinetic animations. |
| **Deep Focus & Spark Dish** | Upper-rear concave `TTP223` Spark Dish (`Ø19.0 mm`, `1.8 mm` dip) | Natural index-finger rest on the back dome to trigger Pomodoro/Deep Focus timers, pause audio, or wake voice without touching the screen. |
| **45° Biometric Unlock** | Upper-right radial `HLK-ZW111` capacitive fingerprint sensor | Ergonomic corner tap to unlock private modes, quick actions, or secure commands. |
| **Wi-Fi / PWA Synced Reminders** | `ESP32-S3` Wi-Fi + `lil-bean-pwa` | Real-time reminder push, schedule alerts, and device configuration from phone or desktop browser. |
| **PC Companion Monitor** | `ESP32-S3` Wi-Fi LAN telemetry | Live desktop stats on MOTE's screen: CPU/GPU load, temperatures, RAM usage, and active status. |
| **Server Health Checker** | `ESP32-S3` HTTP/ping poller | Live uptime badges, response latency, and instant haptic/visual alerts when monitored servers or services go down. |
| **Unified LAN Telemetry** | Combined PC + Server mode | Cycles or splits live PC telemetry and server health status on one compact desk companion view. |

---

## 3. Brand Identity & Visual System
- **Style References:** `@mote_hardware` (industrial product) & `@mote_packaging` (retail unboxing)
- **Emblem:** Modular concentric particle-vortex made of uniform dots and rounded capsules, accented by one **Signal Orange (`#FF5A1F`)** particle at the 45° upper-right corner (mirroring the physical fingerprint sensor).
- **Wordmark:** Solid rounded-capsule `MOTE` with a split-arc `O` and Signal-Orange core.
- **Palette:**
  - `#FF5A1F` — Signal Orange (accent seam, switch cap, CTA, active telemetry)
  - `#0B0B0D` — Obsidian Black (front bezel, internal chassis, dark UI)
  - `#2B2D30` — Smoked Graphite (translucent rear dome, dark cards)
  - `#F4EFE6` — Warm Oat (packaging lid, light editorial surfaces)
  - `#DCDAD5` — Studio Warm Gray (secondary studio background)
- **Typography:** `Space Grotesk` (Bold 700 headings/display) + `Space Mono` (Regular 400 telemetry/specs).

---

## 4. Verified Hardware v5 Architecture & 12-Module BOM

**Outer Envelope:** `55.0 (W) × 63.0 (H) × 25.0 (D) mm` · Superellipse `n = 3.0` · `2.0 mm` nominal wall · `2.0 mm` front bevel · `5.0 mm` rear dome fillet · `0.20 mm` Bambu Lab A1 clearance.  
**Verification Status:** OpenSCAD + `trimesh` verified — **3 watertight solid bodies** (`18,340` faces), **0 pairwise collisions** (tightest gap `+0.80 mm` LiPo-to-IMU), **0 STL mesh interference hits** across all modules, all 3 parts seated flush at `Z = 0.000 mm` on a `179.0 × 63.0 × 21.5 mm` single build plate.

| # | Module | Verified Size (mm) | Center `(X, Y, Z)` mm | Z-Span (mm) | Hosted In |
| :-: | :--- | :--- | :--- | :--- | :--- |
| 1 | `1.69"` ST7789V2 IPS LCD (`RBD-3802`) | `31.0 × 48.0 × 2.76` (Active `28.0 × 32.65`, `R4.5`) | `(0.0, -1.0, 2.98)` | `1.60–4.36` | Part 1: Front Plate |
| 2 | `MT702030` 3.7V 500 mAh LiPo (w/ swell) | `33.0 × 19.0 × 8.50` | `(-5.5, +10.8, 9.85)` | `5.60–14.10` | Part 2: Mid-Frame |
| 3 | `ESP32-S3 SuperMini` (`RBD-3828`) | `18.0 × 22.52 × 4.50` | `(-10.0, -11.5, 7.85)` | `5.60–10.10` | Part 2: Mid-Frame |
| 4 | `MAX98357A` I²S Amp (`RBD-2919`) | `17.8 × 19.4 × 3.00` | `(+10.0, -10.5, 7.10)` | `5.60–8.60` | Part 2: Mid-Frame |
| 5 | `TP4056` Type-C Charger (`4.7 kΩ` `R_prog` mod) | `17.3 × 28.0 × 4.90` | `(0.0, -15.0, 13.50)` | `11.05–15.95` | Part 3: Rear Cup (USB-C) |
| 6 | `MPU6050` GY-521 IMU | `21.0 × 16.0 × 3.40` | `(-5.5, +10.5, 16.60)` | `14.90–18.30` | Above LiPo (`+0.80 mm` gap) |
| 7 | `10 mm` Coin Vibro (`1027`) + `S8050/1kΩ/1N4148` | `Ø10.0 × 2.70` | `(+15.0, -12.5, 13.50)` | `12.15–14.85` | Part 3: Rear Cup |
| 8 | `24 × 15 mm` Mini Oval Cavity Speaker (`1.5W 8Ω`) | `24.0 × 15.0 × 5.50` | `(0.0, -11.5, 20.20)` | `17.45–22.95` | Part 3: Rear Cup |
| 9 | `TTP223` Capacitive Touch | `15.0 × 11.0 × 2.50` | `(0.0, +13.0, 20.65)` | `19.40–21.90` | Part 3: Rear Cup (Spark Dish) |
| 10 | `INMP441` I²S MEMS Mic (`RBD-1753`) | `Ø14.2 × 2.50` (+`1.0 mm` EVA gasket) | `(-5.5, +26.8, 13.50)` | `6.40–20.60` | Part 3: Rear Cup (Top) |
| 11 | `SS-12D00` Slide Switch | `4.3 × 8.6 × 3.80` | `(+24.8, -1.0, 12.50)` | `10.60–14.40` | Part 3: Rear Cup (Right Flank) |
| 12 | `HLK-ZW111` Fingerprint (`RBD-4554`, bare PCB) | `Ø17.5 × 5.20` (caliper-confirmed) | `(+19.7, +23.7, 14.30)` @ `45°` | `5.35–23.25` | Part 3: Rear Cup (45° Corner) |

---

## 5. Key v5 Engineering Fixes Over Earlier Drafts
1. **TP4056 moved to Rear Cup:** Eliminates the Mid-Frame collision with `ESP32-S3` and `MAX98357A`, anchors directly behind the bottom USB-C port (`10.8 × 5.2 mm` braided-shroud chamfer), and leaves `+0.95 mm` clearance to the ESP32-S3.
2. **All Rear Cup internal cradles preserved:** Inner cavity is hollowed *before* adding internal pockets so `TTP223`, `24×15 mm` oval speaker, `TP4056`, `10 mm` vibro, `INMP441`, and `HLK-ZW111` all have solid, printable retaining walls.
3. **Unbroken mating rim at `Z = 4.9 mm`:** Raising `HLK-ZW111` to `Z = 14.3 mm` keeps the `Ø17.9 mm` bore at `Z ≥ 5.35 mm` (`+0.45 mm` solid rim margin above the Signal-Orange seam).
4. **Square LCD pocket corners (`R0.3 mm`):** Allows the rectangular `31 × 48 mm` ST7789V2 PCB to drop in cleanly with zero corner filing.
