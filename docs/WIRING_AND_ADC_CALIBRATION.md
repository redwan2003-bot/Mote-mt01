# Lil Bean v1 — Hardware Wiring, Board Variant & ADC Calibration Notes

## 1. Planned Hardware & Pin Mapping

- **MCU Board:** ESP32-C3 SuperMini (`nologo_esp32c3_super_mini`, single-core RISC-V @ 160 MHz, 4 MB QIO/DIO SPI Flash, native USB Serial/JTAG on GPIO18/19).
- **Display:** 1.3" 128×64 monochrome OLED, **SH1106** controller, I²C address `0x3C` (with 2-column horizontal RAM offset handled by `U8G2_SH1106_128X64_NONAME_F_HW_I2C`).
- **Touch Sensor:** TTP223 capacitive touch module (momentary active-HIGH configuration: `A=open`, `B=open`).
- **Battery & Power:** Single 1S 3.7V LiPo cell (110 mAh nominal in reference enclosure), TP4056 LiPo charger module (blue LED = full charge; omit CHRG/STDBY MCU wiring), physical SPST/SPDT slide switch cutting battery rail before regulation, 3.3V LDO/buck regulator.
- **Battery Voltage Sensing:** `100 kΩ / 100 kΩ` resistor divider from the **protected switched battery rail (pre-regulator)** to **GPIO0 (`ADC1_CH0`)** and `GND` (optional `100 nF` ceramic bypass cap from GPIO0 to GND to suppress RF/ADC switching spikes).

| Function | ESP32-C3 Pin | Notes & Strapping Audit |
|---|---|---|
| OLED SDA | `GPIO8` | Strapping pin + often shares onboard blue LED on SuperMini clones. I²C pull-up (4.7 kΩ–10 kΩ to 3.3V) keeps GPIO8 HIGH at boot, which is required for UART/USB download mode (`GPIO9=0, GPIO8=1`). |
| OLED SCL | `GPIO9` | **BOOT strapping pin** (`1` = SPI Boot, `0` = Download Boot). External OLED I²C pull-up keeps GPIO9 HIGH for normal SPI flash boot. Never hold BOOT button or short SCL to GND during power-on. |
| TTP223 OUT | `GPIO7` | Clean non-strapping GPIO; configured `INPUT` (TTP223 is push-pull active-HIGH). |
| Battery ADC | `GPIO0` (`ADC1_CH0`) | Clean **ADC1** channel (never use ADC2 on ESP32-C3 when BLE/Wi-Fi is active; GPIO2 is a strapping pin so avoid it). |
| USB D- / D+ | `GPIO18` / `GPIO19` | Reserved for native USB Serial/JTAG programming & factory flash. Inaccessible after enclosure assembly. |

---

## 2. Pre-Assembly Hardware & Power Verification Checklist (Required Before Factory Flash)

1. **Flash Capacity & Mode Check:** Run `esptool.exe --port COMx flash_id` on the actual SuperMini batch to confirm 4 MB (32 Mbit) SPI flash. Build uses `dio` flash mode (`board_build.flash_mode = dio`) for universal compatibility across generic SuperMini flash chips (some clones fail to boot in `qio`).
2. **Display Controller Check:** Confirm the 1.3" OLED module uses **SH1106** (`0x3C`) rather than SSD1306 (SH1106 has a 132×64 internal RAM and requires +2 column offset; SSD1306 modules show a 2px garbage strip or shifted output if misidentified).
3. **Physical Power Switch Behavior:** Confirm the slide switch completely isolates the battery rail (`B+` / protected `OUT+`) before the 3.3V regulator and ADC divider so `OFF` produces zero quiescent drain (0 µA) and cuts power cleanly. Because the switch cuts MCU power, phone-side link loss detection is the only signal available when switched off.
4. **TP4056 Charge Current Modification (CRITICAL for 110 mAh Cell):**
   - Standard TP4056 breakout boards ship with `R_prog = 1.2 kΩ`, setting charge current to **1000 mA (~9C on a 110 mAh cell — unsafe!)**.
   - Per the TP4056 datasheet ($I_{\text{BAT}} = 1200 / R_{\text{PROG}}$):
     - Replace `R_prog` with **`20 kΩ`** (~60 mA, ~0.55C — recommended safe rate for 110 mAh) or **`11 kΩ`** (~109 mA, ~1.0C max if rated by cell datasheet).
   - Verify the cell includes a protection circuit (DW01A + dual MOSFET or TP4056 with integrated `OUT+/OUT-` protection) and check the 3.3V regulator dropout and transient capability for ESP32-C3 BLE TX peaks (~300–350 mA).
5. **Full Charge Indication:** Read solely from the TP4056 module's blue LED. No `STDBY` or `CHRG` GPIO is wired, no charging animations are rendered, and firmware never infers charging state from ADC voltage.

---

## 3. ADC1 Voltage Divider & Calibration Procedure

- **Divider Topology:** Switched protected `V_BAT` → `100 kΩ (1%)` → `GPIO0 (ADC1_CH0)` → `100 kΩ (1%)` → `GND` (+ optional `100 nF` cap across bottom `100 kΩ`).
- **Divider Ratio & Attenuation:** Ideal ratio `2.0` (`BAT_DIVIDER_NUM = 2`, `BAT_DIVIDER_DEN = 1`; `4.20 V` → `2.10 V` at ADC pin). Firmware configures ESP-IDF `adc_oneshot` (`ADC_ATTEN_DB_12`) with `adc_cali_create_scheme_curve_fitting` on `ADC_UNIT_1` (`GPIO0` = `ADC_CHANNEL_0`).
- **Sampling & Filtering:** Samples every `1000 ms` into an 8-sample moving-average ring buffer.
- **Unpopulated Divider Handling:** Set `-DBAT_DIVIDER_POPULATED=0` in `firmware/platformio.ini` (as in `[env:nodivider]`) when building for boards without the resistor divider. Firmware unconditionally reports `BAT_STATE_UNKNOWN` and blocks BLE OTA preflight rather than reading a floating pin.
- **Bench Calibration Against Multimeter:**
  1. Connect a calibrated bench power supply or LiPo + DMM across the switched `V_BAT` rail and `GND` under normal active OLED + BLE idle load (~30–45 mA).
  2. Record DMM `V_meter_mV` and firmware serial log `mv` at `3.50 V`, `3.70 V`, and `4.10 V`.
  3. Update `BAT_CAL_OFFSET_MV` (and `BAT_DIVIDER_NUM / BAT_DIVIDER_DEN` if compensating resistor ratio tolerance) in `firmware/include/board_config.h` and re-flash before final enclosure sealing.
- **Thresholds & Hysteresis (Configurable in `board_config.h`):**
  - `BAT_LOW_ENTER_MV = 3500` mV (~10% resting/loaded 1S LiPo under ~35 mA load; sustained `BAT_LOW_SUSTAIN_MS = 5000` ms required to enter `LOW` and trigger `"Bean Needs Juice"` once).
  - `BAT_LOW_EXIT_MV = 3650` mV (+150 mV hysteresis; sustained `BAT_RECOVERY_SUSTAIN_MS = 10000` ms required to return to `OK` and re-arm the low-battery alert).
  - `BAT_OTA_MIN_MV = 3700` mV (OTA preflight requires `BAT_STATE_OK` AND `battery_mv >= 3700 mV` for flash-write & reboot margin).
