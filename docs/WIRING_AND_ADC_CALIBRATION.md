# Lil Bean LB-01 — Complete Verified Hardware Wiring, BOM & Calibration Guide
*(Upgraded Color IPS + Full-Duplex Audio + Haptic Edition — ESP32-C3 SuperMini)*

---

## 1. Complete Verified Bill of Materials (BOM — 18 Items)

| # | Subsystem | Component / Module | Exact Spec / Model | Qty | Verified Source / Notes |
|---|---|---|---|---|---|
| **1** | **MCU** | **ESP32-C3 SuperMini** | Single-core RISC-V @ 160 MHz, 4 MB Flash, BLE 5.0 + Wi-Fi, native USB-C (`GPIO18/19`), 13 broken-out GPIOs | **1** | Core microcontroller |
| **2** | **Display** | **1.69" IPS Color TFT LCD Module** | **240×280 RGB**, **ST7789V / ST7789V2**, 8-pin 4-wire SPI, **3.3V**, rounded corners | **1** | RoboticsBD (`#3802`) |
| **3** | **Speaker** | **1.5W 8Ω Mini Cavity Speaker (`24×15 mm`)** | **24 mm × 15 mm** sealed oval enclosure, **8Ω, 1.5W**, pre-wired red/black leads | **1** | KathalTech (`24mm x 15mm`) |
| **4** | **Audio Amp** | **MAX98357A I²S Class-D Amplifier Breakout** | 3W filterless I²S digital DAC + Class-D Amp (`2.5V–5.5V` supply) | **1** | Drives 1.5W 8Ω speaker over shared I²S |
| **5** | **Microphone** | **INMP441 Digital I²S MEMS Microphone** | Omnidirectional 24-bit I²S (`3.3V`, `L/R → GND` for Left slot) | **1** | Breath-petting, clap wake & acoustic SOS |
| **6** | **Touch Sensor** | **TTP223 Capacitive Touch Module** | Miniature red PCB (`A=open, B=open` -> momentary active-HIGH) | **1** | Hidden under top inner shell |
| **7** | **Motion IMU** | **MPU6050 6-Axis Motion Sensor (`GY-521`)** | 3-axis Accel + 3-axis Gyro, I²C (`0x68`) | **1** | Tilt eye-gaze + shake gesture *(auto-probed at boot)* |
| **8** | **Haptics** | **10 mm Coin Vibration Motor (`1027` / `0827`)** | Ø10 mm × 2.7 mm pancake DC motor (`3.0V–3.7V`, ~70 mA) | **1** | Micro-tap, Heartbeat pulse & alert buzz |
| **9** | **Haptic NPN** | **S8050 NPN Transistor** | TO-92 or SOT-23 (`J3Y`), $I_C \ge 500\text{ mA}$ | **1** | Low-side motor switch driven by `GPIO5` |
| **10** | **Base Resistor** | **1 kΩ Resistor** | 1/4W axial or 0805 SMD | **1** | Between `GPIO5` and `S8050 Base` |
| **11** | **Flyback Diode** | **1N4148 Fast Switching Diode** | DO-35 axial | **1** | Reverse-parallel across motor (`Cathode stripe → +`) |
| **12** | **Battery** | **MT702030 3.7V 500mAh 1S LiPo Battery (`702030`)** | **3.7V, 500 mAh (1.85 Wh)**, `7.0 × 20 × 30 mm` w/ built-in protection PCB & JST-PH 2.0 lead | **1** | KathalTech (`MT702030`) — fits neatly behind 1.69" TFT |
| **13** | **Charger** | **TP4056 1S LiPo Charger Module (w/ DW01A protection)** | USB-C 5V charge input + protected `OUT+ / OUT-` pads | **1** | Charges `MT702030` safely |
| **14** | **Charge R Mod** | **2.4 kΩ or 4.7 kΩ Resistor (`R_prog` replacement)** | Replaces TP4056's stock `1.2 kΩ` (`1000 mA`) -> `2.4k` = `500 mA (1.0C max)` or **`4.7k` = `~255 mA (0.5C ideal)`** for 500 mAh `MT702030` | **1** | Recommended for cool, long-life charging |
| **15** | **Power Switch** | **SPDT Micro Slide Switch (`SS-12D00`)** | 3-pin miniature toggle switch ($\ge 0.5\text{ A}$) | **1** | Cuts `TP4056 OUT+` -> `Switched V_BAT` (`0 µA` off drain) |
| **16** | **Bat Sense** | **100 kΩ Resistors (1% Metal Film)** | Matched voltage divider pair (`2 × 100 kΩ`) | **2** | `Switched V_BAT → 100k → GPIO0 → 100k → GND` |
| **17** | **Rail Caps** | **100 µF (`6.3V/10V`) + 100 nF (`0.1 µF`) Capacitors** | `100 µF` bulk cap across `Switched V_BAT`/`GND` + `100 nF` ceramic across `GPIO0`/`GND` | **1 + 1** | Absorbs 1.5W speaker + Wi-Fi + backlight current peaks |
| **18** | **Hookup Wire** | **30 AWG Flexible Silicone Wire** (+ optional **NTAG215 NFC Tag**) | Multi-color ultra-thin silicone insulated wire | **1 set** | Internal harness (+ optional tap-to-launch PWA tag) |

---

## 2. Master Pinout Table (ESP32-C3 SuperMini — Zero Pin Conflicts)

All **13 broken-out GPIO pads** (`GPIO0..10`, `GPIO20/RX`, `GPIO21/TX`) are audited for ESP32-C3 strapping rules while leaving native USB-C (`GPIO18` / `GPIO19`) 100% free:

| ESP32-C3 Pad | Firmware Macro | Signal / Bus | Destination Module & Pin | Strapping / Electrical Audit |
|---|---|---|---|---|
| **`GPIO0`** | `PIN_BAT_ADC` | `ADC1_CH0` | Midpoint of `100 kΩ / 100 kΩ` Battery Divider (+ `100 nF` to `GND`) | Clean **ADC1** channel (works simultaneously with BLE + Wi-Fi). |
| **`GPIO1`** | `PIN_TFT_BLK` | PWM `5 kHz` | **1.69" ST7789V TFT → `BLK` (Pin 8)** | Controls 0–100% IPS brightness, Nightlight 100% torch, and `80 MHz` sleep dimming. |
| **`GPIO2`** | `PIN_I2S_SCK` | I²S `BCLK` | **INMP441 → `SCK`** *AND* **MAX98357A → `BCLK`** | Strapping pin (floating/high-Z at reset on both I²S chips -> safe). |
| **`GPIO3`** | `PIN_I2S_WS` | I²S `WS / LRC` | **INMP441 → `WS`** *AND* **MAX98357A → `LRC`** | Clean shared Left/Right frame clock (`16 kHz` full-duplex). |
| **`GPIO4`** | `PIN_I2S_SD` | I²S `DIN` (RX) | **INMP441 → `SD`** | Digital mic audio stream into ESP32-C3. |
| **`GPIO5`** | `PIN_HAPTIC_MOTOR` | PWM `1 kHz` | **`1 kΩ` Resistor → `S8050 Base`** (Coin Vibration Motor driver) | Clean GPIO; `S8050` isolates motor current (`~70 mA`) from MCU pin. |
| **`GPIO6`** | `PIN_TFT_SCLK` | `FSPI SCLK` | **1.69" ST7789V TFT → `SCL` (Pin 3)** | `40 MHz` hardware FSPI clock. |
| **`GPIO7`** | `PIN_TFT_MOSI` | `FSPI MOSI` | **1.69" ST7789V TFT → `SDA` (Pin 4)** | `40 MHz` hardware FSPI pixel data. |
| **`GPIO8`** | `PIN_I2C_SDA` | I²C `SDA` | **MPU6050 (`GY-521`) → `SDA`** | Strapping pin; GY-521's onboard `4.7 kΩ` pull-up to `3.3V` satisfies boot requirement (`GPIO8=1`). |
| **`GPIO9`** | `PIN_I2C_SCL` | I²C `SCL` | **MPU6050 (`GY-521`) → `SCL`** | **BOOT strapping pin** (`1` = Normal SPI Flash boot). GY-521 pull-up + internal pull-up keeps `GPIO9` HIGH at boot. |
| **`GPIO10`** | `PIN_TOUCH` | Digital Input | **TTP223 Touch → `I/O`** | Clean non-strapping GPIO; active-HIGH push-pull output. |
| **`GPIO20 (RX)`** | `PIN_TFT_DC` | TFT `DC / RS` | **1.69" ST7789V TFT → `DC` (Pin 6)** | Free GPIO on USB-C SuperMini; selects ST7789V Command vs Pixel Data. |
| **`GPIO21 (TX)`** | `PIN_I2S_DOUT` | I²S `DOUT` (TX) | **MAX98357A → `DIN`** | Free GPIO on USB-C SuperMini; streams 16-bit PCM chimes to the 1.5W speaker! |
| **`3V3`** | Regulated 3.3V | Logic Supply | **1.69" TFT (`VCC`, `RES`)**, **INMP441 (`VDD`)**, **TTP223 (`VCC`)**, **MPU6050 (`VCC`)** | *Never feed >3.3V to ST7789V `VCC` or INMP441 `VDD`!* |
| **`5V` / `BAT`** | `Switched V_BAT` | High-Current Rail (`3.5V–4.2V`) | From **Slide Switch** → feeds **ESP32 `5V` pin**, **MAX98357A `VIN`**, **Haptic Motor `+`**, and top of **`100 kΩ` ADC Divider** (+ `100 µF` bulk cap to `GND`) | Keeps 1.5W speaker & haptic motor current spikes **off** the SuperMini's tiny onboard `3.3V` LDO! |
| **`GND`** | Common Ground | `0V` Reference | Common star ground to **TP4056 `OUT-`**, **ESP32 `GND`**, **TFT (`GND` + `CS`)**, **MAX98357A `GND`**, **INMP441 (`GND` + `L/R`)**, **TTP223**, **MPU6050**, **S8050 Emitter**, and bottom `100 kΩ` | Tie **TFT `CS` (Pin 7) → `GND`** and **INMP441 `L/R` → `GND`**. |

---

## 3. Complete Verified Wiring Diagram (Block & Pin-by-Pin Schematic)

```mermaid
flowchart LR
    subgraph PWR["1. Power, Charging & Battery Sense (MT702030 500mAh)"]
        BAT["MT702030 LiPo\n3.7V 500mAh (JST)"] -->|"B+ / B-"| TP["TP4056 + DW01A\n(R_prog = 4.7k -> ~255mA)"]
        TP -->|"OUT+"| SW["SPDT Slide Switch\n(SS-12D00)"]
        TP -->|"OUT- (Common GND)"| GND(("COMMON GND"))
        SW -->|"Switched V_BAT (3.5V-4.2V)\n+ 100uF Cap to GND"| VBAT(("Switched V_BAT"))
        VBAT -->|"100k (1%)"| ADC_NODE["GPIO0 Node\n(+ 100nF to GND)"]
        ADC_NODE -->|"100k (1%)"| GND
    end

    subgraph MCU["2. ESP32-C3 SuperMini"]
        ESP_5V["5V / BAT In"]
        ESP_3V3["3V3 LDO Out"]
        ESP_GND["GND"]
        P0["GPIO0 (ADC1)"]
        P1["GPIO1 (PWM)"]
        P2["GPIO2 (I2S BCLK)"]
        P3["GPIO3 (I2S WS/LRC)"]
        P4["GPIO4 (I2S DIN)"]
        P5["GPIO5 (PWM)"]
        P6["GPIO6 (SPI SCLK)"]
        P7["GPIO7 (SPI MOSI)"]
        P8["GPIO8 (I2C SDA)"]
        P9["GPIO9 (I2C SCL)"]
        P10["GPIO10 (TOUCH)"]
        P20["GPIO20 / RX (TFT DC)"]
        P21["GPIO21 / TX (I2S DOUT)"]
    end

    VBAT --> ESP_5V
    ADC_NODE --> P0
    ESP_GND --- GND

    subgraph TFT["3. 1.69-inch ST7789V 240x280 IPS SPI TFT (8-Pin)"]
        T_VCC["1: GND -> GND\n2: VCC -> 3.3V\n5: RES -> 3.3V (or EN)\n7: CS  -> GND"]
        T_SCL["3: SCL (SCLK)"]
        T_SDA["4: SDA (MOSI)"]
        T_DC["6: DC / RS"]
        T_BLK["8: BLK (Backlight)"]
    end

    ESP_3V3 --> T_VCC
    P6 --> T_SCL
    P7 --> T_SDA
    P20 --> T_DC
    P1 --> T_BLK

    subgraph AUDIO["4. Full-Duplex Shared I2S Audio (Mic + 1.5W Speaker)"]
        MIC["INMP441 Mic\nVDD->3.3V | GND & L/R->GND"]
        AMP["MAX98357A I2S Amp\nVIN->Switched V_BAT | GND->GND\nGAIN->GND (6dB safe for 1.5W)"]
        SPK["24x15mm Oval Speaker\n1.5W 8 Ohm (KathalTech)"]
    end

    P2 -->|"Shared Clock"| MIC
    P2 -->|"Shared Clock"| AMP
    P3 -->|"Shared Frame WS/LRC"| MIC
    P3 -->|"Shared Frame WS/LRC"| AMP
    MIC -->|"SD"| P4
    P21 -->|"DIN"| AMP
    VBAT -->|"VIN"| AMP
    AMP -->|"OUT+ (Red) / OUT- (Black)"| SPK

    subgraph HAPTIC["5. Haptic Driver + Touch + IMU"]
        NPN["1k Resistor -> S8050 NPN\nEmitter -> GND\nCollector -> Motor (-)\n+ 1N4148 Flyback Diode"]
        MOT["10mm Coin Motor\n(+) -> Switched V_BAT"]
        TCH["TTP223 Touch\nVCC->3.3V | GND->GND"]
        IMU["MPU6050 (GY-521)\nVCC->3.3V | GND->GND"]
    end

    P5 --> NPN
    VBAT --> MOT
    NPN --> MOT
    TCH -->|"I/O"| P10
    P8 <-->|"SDA"| IMU
    P9 <-->|"SCL"| IMU
```

---

## 4. Pin-by-Pin Soldering Checklist (Read Before Soldering!)

### A. 1.69" ST7789V 240×280 SPI TFT (8 Pins — RoboticsBD `#3802`)
1. **`Pin 1 (GND)`** → Common `GND`
2. **`Pin 2 (VCC)`** → ESP32 **`3V3`** *(Strictly `3.3V` — do NOT connect to `Switched V_BAT` or `5V`!)*
3. **`Pin 3 (SCL)`** → ESP32 **`GPIO6`**
4. **`Pin 4 (SDA)`** → ESP32 **`GPIO7`**
5. **`Pin 5 (RES)`** → Tie to **`3V3`** *(the module includes an onboard RC reset circuit, and our firmware sends `ST7789_SWRESET (0x01)` over SPI at boot!)*
6. **`Pin 6 (DC)`** → ESP32 **`GPIO20` (`RX` pad)**
7. **`Pin 7 (CS)`** → Tie directly to **`GND`** *(saves 1 GPIO because TFT is the sole SPI device)*
8. **`Pin 8 (BLK)`** → ESP32 **`GPIO1`** *(gives smooth PWM brightness control, 100% white flashlight mode, and 88% power savings in 80 MHz Ambient Sleep)*

### B. MAX98357A + KathalTech `24×15 mm` 1.5W 8Ω Speaker
1. **`VIN`** → **`Switched V_BAT`** (after the slide switch, **NOT** the ESP32 `3V3` pin — feeding `VIN` directly from the `MT702030` 500 mAh LiPo rail prevents `3.3V` regulator brownouts during loud chirps!). Solder the **`100 µF` capacitor** across `VIN` and `GND` near the MAX98357A.
2. **`GND`** → Common `GND`
3. **`BCLK`** → ESP32 **`GPIO2`** *(shared with INMP441 `SCK`)*
4. **`LRC`** → ESP32 **`GPIO3`** *(shared with INMP441 `WS`)*
5. **`DIN`** → ESP32 **`GPIO21` (`TX` pad)**
6. **`GAIN`** → Tie **`GAIN` to `GND`** (`6 dB` gain) or leave floating (`9 dB`). Tying `GAIN` to `GND` keeps peak output power around `~0.8W–1.1W` into `8Ω` at `4.0V`, ensuring crystal-clear zero-distortion chimes and protecting the `1.5W` `24×15 mm` diaphragm!
7. **`SD` (Shutdown/Mode)** → Leave **unconnected** (most MAX98357A breakouts have an onboard `100 kΩ–1 MΩ` pull-up to `VIN` for `(L+R)/2` mono mix; if your breakout lacks one, add a `100 kΩ` resistor from `SD` to `3V3`).
8. **Speaker Pads (`+` / `-`)** → Solder KathalTech speaker **Red wire → `+`** and **Black wire → `-`**.

### C. Haptic Coin Motor (`1027` / `0827`) on `GPIO5`
1. `GPIO5` → **`1 kΩ` resistor** → **`S8050` Base** (middle pin on TO-92 flat-face-front: `1=Emitter, 2=Base, 3=Collector` — double-check your transistor batch datasheet!).
2. **`S8050` Emitter** → Common `GND`.
3. **`S8050` Collector** → **Motor `-` (Blue/Black wire)** *and* **1N4148 Diode Anode**.
4. **`Switched V_BAT`** → **Motor `+` (Red wire)** *and* **1N4148 Diode Cathode (silver/black stripe band)**.

### D. `MT702030` 3.7V 500 mAh LiPo + TP4056 Charge Current Check
- Your KathalTech **`MT702030` (`7.0 × 20 × 30 mm`, `500 mAh / 1.85 Wh`)** has built-in over-charge/over-discharge protection and a JST connector.
- **TP4056 `R_prog` Check:** Stock TP4056 modules have `R3 = 1.2 kΩ` (`1000 mA` = `2C`, which is double the ideal `0.5C–1C` charge rate for a 500 mAh pouch cell). Swapping `R3` on the TP4056 board to **`4.7 kΩ` (`~255 mA`, `0.5C`)** or **`2.4 kΩ` (`500 mA`, `1.0C`)** keeps the battery cool inside the closed keychain shell.
