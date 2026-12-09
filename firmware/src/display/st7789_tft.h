#pragma once
#include <stdbool.h>
#include <stdint.h>

namespace lilbean {

// Initialize 1.69" ST7789V 240x280 IPS SPI TFT (Landscape 280x240) + GPIO1 PWM Backlight
bool st7789_tft_init(bool high_brightness);

// Set PWM backlight duty (0..255); 0 completely turns off IPS backlight in sleep
void st7789_tft_set_backlight(uint8_t duty);

// Composite a 128x64 U8g2 tile-ordered 1-bit framebuffer onto the 280x240 RGB565 IPS screen:
//  - Crisp 2x phosphor-styled viewport (256x128 centered at x=12, y=56)
//  - Top Tactile DeerFlow HUD bar (Tatai badge, Battery %, BLE status)
//  - Bottom status bar (Active mode / Page title)
//  - Full-screen pure white 280x240 torch when nightlight_torch == true
void st7789_tft_present_u8g2_frame(
    const uint8_t* u8g2_tile_buf,
    uint16_t fg_rgb565,
    uint16_t bg_rgb565,
    uint16_t accent_rgb565,
    const char* top_left_hud,
    const char* top_right_hud,
    const char* bottom_hud,
    bool nightlight_torch
);

} // namespace lilbean
