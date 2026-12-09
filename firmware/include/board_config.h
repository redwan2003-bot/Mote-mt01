#pragma once
#include <stdint.h>

// ============================================================================
// Lil Bean v1 Hardware Pinout & Battery Policy (ESP32-C3 SuperMini)
// ============================================================================

#ifndef PIN_OLED_SDA
#define PIN_OLED_SDA 8
#endif

#ifndef PIN_OLED_SCL
#define PIN_OLED_SCL 9
#endif

#ifndef OLED_I2C_ADDR
#define OLED_I2C_ADDR 0x3C
#endif

#ifndef PIN_TOUCH
#define PIN_TOUCH 10
#endif

// 10mm Coin Vibration Motor via S8050 NPN + 1k base resistor + 1N4148 flyback diode
#ifndef PIN_HAPTIC_MOTOR
#define PIN_HAPTIC_MOTOR 5
#endif

// Configurable ADC1 battery sense pin (ESP32-C3 GPIO0 = ADC1_CH0)
#ifndef PIN_BAT_ADC
#define PIN_BAT_ADC 0
#endif

// INMP441 I2S Digital Microphone Pinout (Configured per user specification)
#ifndef PIN_I2S_SCK
#define PIN_I2S_SCK 2
#endif

#ifndef PIN_I2S_WS
#define PIN_I2S_WS 3
#endif

#ifndef PIN_I2S_SD
#define PIN_I2S_SD 4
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

// Battery thresholds in millivolts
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
