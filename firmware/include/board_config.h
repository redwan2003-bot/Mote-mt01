#pragma once
#include <stdint.h>

// ============================================================================
// MOTE (MT-01) Hardware Pinout & Battery Policy (ESP32-S3 SuperMini)
// Hardware Revision: v5 (12-Module BOM, Native USB-C on GPIO19/GPIO20)
//  - Display:     1.69" ST7789V2 240x280 IPS Color SPI TFT (RBD-3802)
//  - Audio Out:   MAX98357A I2S Class-D Amp (RBD-2919) + 24x15mm 1.5W Speaker
//  - Audio In:    INMP441 I2S Digital MEMS Microphone (RBD-1753)
//  - Fingerprint: HLK-ZW111 Capacitive Fingerprint Sensor (RBD-4554)
//  - Motion:      MPU6050 6-Axis IMU (GY-521, I2C runtime auto-detect)
//  - Haptics:     10mm Coin Vibration Motor (1027) via S8050 NPN
//  - Touch:       TTP223 Capacitive Spark Dish (upper-rear Ø19mm dome)
//  - Battery:     MT702030 3.7V 500mAh 1S LiPo + TP4056 + 100k/100k ADC1
// ============================================================================

// --- 1.69" ST7789V2 240x280 IPS SPI TFT Pinout ---
#ifndef PIN_TFT_BLK
#define PIN_TFT_BLK 2
#endif

#ifndef PIN_TFT_SCLK
#define PIN_TFT_SCLK 12
#endif

#ifndef PIN_TFT_MOSI
#define PIN_TFT_MOSI 11
#endif

#ifndef PIN_TFT_DC
#define PIN_TFT_DC 10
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
inline constexpr uint16_t TFT_GRAM_Y_OFFSET = 20;

// --- Shared I2C Bus (MPU6050 IMU @ 0x68/0x69) ---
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

// --- TTP223 Capacitive Spark Dish Input ---
#ifndef PIN_TOUCH
#define PIN_TOUCH 13
#endif

// --- 10mm Coin Vibration Motor via S8050 NPN + 1k base resistor + 1N4148 ---
#ifndef PIN_HAPTIC_MOTOR
#define PIN_HAPTIC_MOTOR 3
#endif

// --- ADC1 Battery Voltage Divider (MT702030 3.7V 500mAh 1S LiPo) ---
// ESP32-S3 GPIO1 = ADC1_CH0
#ifndef PIN_BAT_ADC
#define PIN_BAT_ADC 1
#endif

// --- Full-Duplex Shared I2S Audio Bus (INMP441 Mic + MAX98357A Speaker Amp) ---
#ifndef PIN_I2S_SCK
#define PIN_I2S_SCK 4
#endif

#ifndef PIN_I2S_WS
#define PIN_I2S_WS 5
#endif

#ifndef PIN_I2S_SD
#define PIN_I2S_SD 6
#endif

#ifndef PIN_I2S_DOUT
#define PIN_I2S_DOUT 7
#endif

// --- HLK-ZW111 Capacitive Fingerprint Module (UART1 @ 57600 + TOUCH_OUT IRQ) ---
#ifndef PIN_FP_TOUCH
#define PIN_FP_TOUCH 14
#endif

#ifndef PIN_FP_TX
#define PIN_FP_TX 43
#endif

#ifndef PIN_FP_RX
#define PIN_FP_RX 44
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
inline constexpr uint32_t BOOT_REPAIR_HOLD_MS       = 2500;
inline constexpr uint32_t TOUCH_LONG_MOOD_MS        = 800;
inline constexpr uint32_t TOUCH_QUAD_WINDOW_MS      = 1800;
inline constexpr uint32_t TOUCH_OTA_CONFIRM_MS      = 1500;
inline constexpr uint32_t PAIRING_WINDOW_ONBOARD_MS = 120000;
inline constexpr uint32_t PAIRING_WINDOW_REPAIR_MS  = 60000;
inline constexpr uint32_t LINK_DROP_GRACE_MS        = 20000;
inline constexpr uint32_t BOOT_BONDED_GRACE_MS      = 30000;
inline constexpr uint32_t OTA_CONFIRM_TIMEOUT_MS    = 45000;
inline constexpr uint32_t OTA_RX_TIMEOUT_MS         = 30000;
inline constexpr uint32_t PING_FIND_DURATION_MS     = 4000;
inline constexpr uint32_t LOW_BAT_ALERT_DURATION_MS = 4500;
