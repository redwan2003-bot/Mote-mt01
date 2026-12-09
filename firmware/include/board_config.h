#pragma once
#include <stdint.h>

// ============================================================================
// Lil Bean v1 Hardware Pinout & Battery Policy (ESP32-C3 SuperMini)
// Upgraded Edition:
//  - Display: 1.69" ST7789V 240x280 IPS Color SPI TFT (RoboticsBD #3802)
//  - Audio Out: MAX98357A I2S Class-D Amp + 1.5W 8 Ohm 24x15mm Speaker
//  - Audio In:  INMP441 I2S Digital MEMS Microphone (shared BCLK/WS duplex)
//  - Motion:    MPU6050 6-Axis IMU (I2C GPIO8/GPIO9, runtime auto-detect)
//  - Haptics:   10mm Coin Vibration Motor via S8050 NPN (GPIO5)
//  - Touch:     TTP223 Capacitive Touch Sensor (GPIO10)
//  - Battery:   MT702030 3.7V 500mAh 1S LiPo + TP4056 + 100k/100k ADC1 (GPIO0)
// ============================================================================

// --- 1.69" ST7789V 240x280 IPS SPI TFT Pinout ---
// Note: TFT CS is tied permanently to GND (sole SPI slave); TFT RES is tied to
// 3.3V / ESP32 EN (module onboard RC reset).
#ifndef PIN_TFT_BLK
#define PIN_TFT_BLK 1
#endif

#ifndef PIN_TFT_SCLK
#define PIN_TFT_SCLK 6
#endif

#ifndef PIN_TFT_MOSI
#define PIN_TFT_MOSI 7
#endif

#ifndef PIN_TFT_DC
#define PIN_TFT_DC 20
#endif

#ifndef PIN_TFT_CS
#define PIN_TFT_CS -1
#endif

#ifndef PIN_TFT_RST
#define PIN_TFT_RST -1
#endif

inline constexpr uint16_t TFT_NATIVE_W  = 240;
inline constexpr uint16_t TFT_NATIVE_H  = 280;
inline constexpr uint16_t TFT_LAND_W    = 280;
inline constexpr uint16_t TFT_LAND_H    = 240;
// ST7789V 240x280 rounded IPS panel column/row offset inside 240x320 GRAM
inline constexpr uint16_t TFT_GRAM_Y_OFFSET = 20;

// --- Shared I2C Bus (MPU6050 IMU @ 0x68/0x69; legacy I2C aliases preserved) ---
#ifndef PIN_I2C_SDA
#define PIN_I2C_SDA 8
#endif

#ifndef PIN_I2C_SCL
#define PIN_I2C_SCL 9
#endif

#ifndef PIN_OLED_SDA
#define PIN_OLED_SDA PIN_I2C_SDA
#endif

#ifndef PIN_OLED_SCL
#define PIN_OLED_SCL PIN_I2C_SCL
#endif

#ifndef OLED_I2C_ADDR
#define OLED_I2C_ADDR 0x3C
#endif

// --- TTP223 Capacitive Touch Input ---
#ifndef PIN_TOUCH
#define PIN_TOUCH 10
#endif

// --- 10mm Coin Vibration Motor via S8050 NPN + 1k base resistor + 1N4148 ---
#ifndef PIN_HAPTIC_MOTOR
#define PIN_HAPTIC_MOTOR 5
#endif

// --- ADC1 Battery Voltage Divider (MT702030 3.7V 500mAh 1S LiPo) ---
#ifndef PIN_BAT_ADC
#define PIN_BAT_ADC 0
#endif

// --- Full-Duplex Shared I2S Audio Bus (INMP441 Mic + MAX98357A Speaker Amp) ---
#ifndef PIN_I2S_SCK
#define PIN_I2S_SCK 2
#endif

#ifndef PIN_I2S_WS
#define PIN_I2S_WS 3
#endif

#ifndef PIN_I2S_SD
#define PIN_I2S_SD 4
#endif

#ifndef PIN_I2S_DOUT
#define PIN_I2S_DOUT 21
#endif

// Inactivity timeout before entering ambient sleepy mode (45 seconds)
inline constexpr uint32_t AMBIENT_SLEEP_TIMEOUT_MS = 45000;

// 100k / 100k resistive divider => V_bat = V_adc * 2
#ifndef BAT_DIVIDER_NUM
#define BAT_DIVIDER_NUM 2
#endif

#ifndef BAT_DIVIDER_DEN
#define BAT_DIVIDER_DEN 1
#endif

// Build flag: 1 = divider populated on PCB, 0 = not populated (reports UNKNOWN)
#ifndef BAT_DIVIDER_POPULATED
#define BAT_DIVIDER_POPULATED 1
#endif

// Battery thresholds in millivolts (MT702030 3.7V 500mAh 1S LiPo)
inline constexpr uint16_t BAT_LOW_ENTER_MV = 3500;
inline constexpr uint16_t BAT_LOW_EXIT_MV  = 3650;
inline constexpr uint16_t BAT_OTA_MIN_MV   = 3700;
inline constexpr uint32_t BAT_RECOVERY_SUSTAIN_MS = 10000;

// Timing constants
inline constexpr uint32_t BOOT_REPAIR_HOLD_MS      = 2500;
inline constexpr uint32_t TOUCH_LONG_MOOD_MS       = 800;
inline constexpr uint32_t TOUCH_QUAD_WINDOW_MS     = 1800;
inline constexpr uint32_t TOUCH_OTA_CONFIRM_MS     = 1500;
inline constexpr uint32_t PAIRING_WINDOW_ONBOARD_MS = 120000;
inline constexpr uint32_t PAIRING_WINDOW_REPAIR_MS  = 60000;
inline constexpr uint32_t LINK_DROP_GRACE_MS       = 20000;
inline constexpr uint32_t BOOT_BONDED_GRACE_MS     = 30000;
inline constexpr uint32_t OTA_CONFIRM_TIMEOUT_MS   = 45000;
inline constexpr uint32_t OTA_RX_TIMEOUT_MS        = 30000;
inline constexpr uint32_t PING_FIND_DURATION_MS    = 4000;
inline constexpr uint32_t LOW_BAT_ALERT_DURATION_MS = 4500;
