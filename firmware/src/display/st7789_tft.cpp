#include "display/st7789_tft.h"
#include "board_config.h"
#include <Arduino.h>
#include <SPI.h>
#include <string.h>

namespace lilbean {

// ST7789V Command Opcodes
static constexpr uint8_t ST7789_SWRESET = 0x01;
static constexpr uint8_t ST7789_SLPOUT  = 0x11;
static constexpr uint8_t ST7789_NORON   = 0x13;
static constexpr uint8_t ST7789_INVON   = 0x21;
static constexpr uint8_t ST7789_DISPON  = 0x29;
static constexpr uint8_t ST7789_CASET   = 0x2A;
static constexpr uint8_t ST7789_RASET   = 0x2B;
static constexpr uint8_t ST7789_RAMWR   = 0x2C;
static constexpr uint8_t ST7789_MADCTL  = 0x36;
static constexpr uint8_t ST7789_COLMOD  = 0x3A;

// Landscape 280x240: MV=1 | MX=1 (0x60) -> X spans 280 (GRAM offset +20), Y spans 240 (offset 0)
static constexpr uint8_t MADCTL_LANDSCAPE_280X240 = 0x60;
static constexpr uint32_t TFT_SPI_HZ = 40000000; // 40 MHz hardware FSPI on ESP32-C3

static SPIClass s_spi(FSPI);
static bool s_tft_inited = false;

// Compact 5x7 ASCII bitmap font (ASCII 32..95 uppercase/digits/symbols) for crisp HUD chrome
static const uint8_t FONT5X7[64][5] PROGMEM = {
    {0x00,0x00,0x00,0x00,0x00}, // ' '
    {0x00,0x00,0x5F,0x00,0x00}, // '!'
    {0x00,0x07,0x00,0x07,0x00}, // '"'
    {0x14,0x7F,0x14,0x7F,0x14}, // '#'
    {0x24,0x2A,0x7F,0x2A,0x12}, // '$'
    {0x23,0x13,0x08,0x64,0x62}, // '%'
    {0x36,0x49,0x55,0x22,0x50}, // '&'
    {0x00,0x05,0x03,0x00,0x00}, // '''
    {0x00,0x1C,0x22,0x41,0x00}, // '('
    {0x00,0x41,0x22,0x1C,0x00}, // ')'
    {0x14,0x08,0x3E,0x08,0x14}, // '*'
    {0x08,0x08,0x3E,0x08,0x08}, // '+'
    {0x00,0x50,0x30,0x00,0x00}, // ','
    {0x08,0x08,0x08,0x08,0x08}, // '-'
    {0x00,0x60,0x60,0x00,0x00}, // '.'
    {0x20,0x10,0x08,0x04,0x02}, // '/'
    {0x3E,0x51,0x49,0x45,0x3E}, // '0'
    {0x00,0x42,0x7F,0x40,0x00}, // '1'
    {0x42,0x61,0x51,0x49,0x46}, // '2'
    {0x21,0x41,0x45,0x4B,0x31}, // '3'
    {0x18,0x14,0x12,0x7F,0x10}, // '4'
    {0x27,0x45,0x45,0x45,0x39}, // '5'
    {0x3C,0x4A,0x49,0x49,0x30}, // '6'
    {0x01,0x71,0x09,0x05,0x03}, // '7'
    {0x36,0x49,0x49,0x49,0x36}, // '8'
    {0x06,0x49,0x49,0x29,0x1E}, // '9'
    {0x00,0x36,0x36,0x00,0x00}, // ':'
    {0x00,0x56,0x36,0x00,0x00}, // ';'
    {0x08,0x14,0x22,0x41,0x00}, // '<'
    {0x14,0x14,0x14,0x14,0x14}, // '='
    {0x00,0x41,0x22,0x14,0x08}, // '>'
    {0x02,0x01,0x51,0x09,0x06}, // '?'
    {0x32,0x49,0x79,0x41,0x3E}, // '@'
    {0x7E,0x11,0x11,0x11,0x7E}, // 'A'
    {0x7F,0x49,0x49,0x49,0x36}, // 'B'
    {0x3E,0x41,0x41,0x41,0x22}, // 'C'
    {0x7F,0x41,0x41,0x22,0x1C}, // 'D'
    {0x7F,0x49,0x49,0x49,0x41}, // 'E'
    {0x7F,0x09,0x09,0x09,0x01}, // 'F'
    {0x3E,0x41,0x49,0x49,0x7A}, // 'G'
    {0x7F,0x08,0x08,0x08,0x7F}, // 'H'
    {0x00,0x41,0x7F,0x41,0x00}, // 'I'
    {0x20,0x40,0x41,0x3F,0x01}, // 'J'
    {0x7F,0x08,0x14,0x22,0x41}, // 'K'
    {0x7F,0x40,0x40,0x40,0x40}, // 'L'
    {0x7F,0x02,0x0C,0x02,0x7F}, // 'M'
    {0x7F,0x04,0x08,0x10,0x7F}, // 'N'
    {0x3E,0x41,0x41,0x41,0x3E}, // 'O'
    {0x7F,0x09,0x09,0x09,0x06}, // 'P'
    {0x3E,0x41,0x51,0x21,0x5E}, // 'Q'
    {0x7F,0x09,0x19,0x29,0x46}, // 'R'
    {0x46,0x49,0x49,0x49,0x31}, // 'S'
    {0x01,0x01,0x7F,0x01,0x01}, // 'T'
    {0x3F,0x40,0x40,0x40,0x3F}, // 'U'
    {0x1F,0x20,0x40,0x20,0x1F}, // 'V'
    {0x3F,0x40,0x38,0x40,0x3F}, // 'W'
    {0x63,0x14,0x08,0x14,0x63}, // 'X'
    {0x07,0x08,0x70,0x08,0x07}, // 'Y'
    {0x61,0x51,0x49,0x45,0x43}, // 'Z'
    {0x00,0x7F,0x41,0x41,0x00}, // '['
    {0x02,0x04,0x08,0x10,0x20}, // '\'
    {0x00,0x41,0x41,0x7F,0x00}, // ']'
    {0x04,0x02,0x01,0x02,0x04}, // '^'
    {0x40,0x40,0x40,0x40,0x40}, // '_'
};

static inline uint16_t bswap16(uint16_t c) {
    return static_cast<uint16_t>((c >> 8) | (c << 8));
}

static inline void tft_cs_low() {
    if (PIN_TFT_CS >= 0) digitalWrite(PIN_TFT_CS, LOW);
}

static inline void tft_cs_high() {
    if (PIN_TFT_CS >= 0) digitalWrite(PIN_TFT_CS, HIGH);
}

static void tft_write_cmd(uint8_t cmd) {
    digitalWrite(PIN_TFT_DC, LOW);
    s_spi.transfer(cmd);
    digitalWrite(PIN_TFT_DC, HIGH);
}

static void tft_write_data8(uint8_t d) {
    digitalWrite(PIN_TFT_DC, HIGH);
    s_spi.transfer(d);
}

static void tft_set_window(uint16_t x0, uint16_t y0, uint16_t x1, uint16_t y1) {
    uint16_t gx0 = x0 + TFT_GRAM_Y_OFFSET;
    uint16_t gx1 = x1 + TFT_GRAM_Y_OFFSET;
    uint16_t gy0 = y0;
    uint16_t gy1 = y1;

    tft_write_cmd(ST7789_CASET);
    uint8_t caset[4] = {
        static_cast<uint8_t>(gx0 >> 8), static_cast<uint8_t>(gx0 & 0xFF),
        static_cast<uint8_t>(gx1 >> 8), static_cast<uint8_t>(gx1 & 0xFF)
    };
    s_spi.writeBytes(caset, 4);

    tft_write_cmd(ST7789_RASET);
    uint8_t raset[4] = {
        static_cast<uint8_t>(gy0 >> 8), static_cast<uint8_t>(gy0 & 0xFF),
        static_cast<uint8_t>(gy1 >> 8), static_cast<uint8_t>(gy1 & 0xFF)
    };
    s_spi.writeBytes(raset, 4);

    tft_write_cmd(ST7789_RAMWR);
}

bool st7789_tft_init(bool high_brightness) {
    pinMode(PIN_TFT_DC, OUTPUT);
    digitalWrite(PIN_TFT_DC, HIGH);
    if (PIN_TFT_CS >= 0) {
        pinMode(PIN_TFT_CS, OUTPUT);
        digitalWrite(PIN_TFT_CS, HIGH);
    }
    if (PIN_TFT_RST >= 0) {
        pinMode(PIN_TFT_RST, OUTPUT);
        digitalWrite(PIN_TFT_RST, LOW);
        delay(20);
        digitalWrite(PIN_TFT_RST, HIGH);
        delay(120);
    }

    // Backlight PWM on GPIO1 (5 kHz, 8-bit) - start off during GRAM clear to prevent boot flash
    pinMode(PIN_TFT_BLK, OUTPUT);
    digitalWrite(PIN_TFT_BLK, LOW);
    ledcAttach(PIN_TFT_BLK, 5000, 8);
    ledcWrite(PIN_TFT_BLK, 0);

    // Initialize ESP32-C3 hardware FSPI on SCLK=GPIO6, MISO=-1, MOSI=GPIO7, SS=-1
    s_spi.begin(PIN_TFT_SCLK, -1, PIN_TFT_MOSI, -1);

    s_spi.beginTransaction(SPISettings(TFT_SPI_HZ, MSBFIRST, SPI_MODE3));
    tft_cs_low();

    tft_write_cmd(ST7789_SWRESET);
    tft_cs_high();
    s_spi.endTransaction();
    delay(130);

    s_spi.beginTransaction(SPISettings(TFT_SPI_HZ, MSBFIRST, SPI_MODE3));
    tft_cs_low();

    tft_write_cmd(ST7789_SLPOUT);
    delay(120);

    tft_write_cmd(ST7789_COLMOD);
    tft_write_data8(0x55); // 16-bit RGB565

    tft_write_cmd(ST7789_MADCTL);
    tft_write_data8(MADCTL_LANDSCAPE_280X240);

    // IPS ST7789V panels require display inversion ON for accurate RGB black/white
    tft_write_cmd(ST7789_INVON);
    tft_write_cmd(ST7789_NORON);
    delay(10);
    tft_write_cmd(ST7789_DISPON);
    delay(20);

    tft_cs_high();
    s_spi.endTransaction();

    s_tft_inited = true;
    st7789_tft_set_backlight(high_brightness ? 245 : 95);
    log_i("[TFT] 1.69\" ST7789V 280x240 IPS SPI TFT initialized (SCLK=%d, MOSI=%d, DC=%d, BLK=%d)",
          PIN_TFT_SCLK, PIN_TFT_MOSI, PIN_TFT_DC, PIN_TFT_BLK);
    return true;
}

void st7789_tft_set_backlight(uint8_t duty) {
    if (!s_tft_inited) return;
    ledcWrite(PIN_TFT_BLK, duty);
}

// Draw uppercase/ASCII text directly into an 8-row RGB565 band buffer (big-endian swapped)
static void band_draw_text(
    uint16_t* band,
    int band_y0,
    int band_h,
    int x,
    int y,
    const char* str,
    uint16_t color_swapped
) {
    if (!str) return;
    for (int ci = 0; str[ci] != '\0'; ++ci) {
        char c = str[ci];
        if (c >= 'a' && c <= 'z') c = static_cast<char>(c - 32);
        if (c < 32 || c > 95) c = ' ';
        const uint8_t* glyph = FONT5X7[c - 32];
        int gx = x + ci * 6;
        if (gx + 5 >= TFT_LAND_W) break;
        for (int col = 0; col < 5; ++col) {
            uint8_t bits = pgm_read_byte(&glyph[col]);
            for (int row = 0; row < 7; ++row) {
                if (bits & (1 << row)) {
                    int py = y + row;
                    if (py >= band_y0 && py < band_y0 + band_h && gx + col >= 0) {
                        band[(py - band_y0) * TFT_LAND_W + (gx + col)] = color_swapped;
                    }
                }
            }
        }
    }
}

// Sample 1-bit pixel (x: 0..127, y: 0..63) from U8g2 vertical-tile framebuffer
static inline bool sample_u8g2_pixel(const uint8_t* buf, int x, int y) {
    return (buf[(y >> 3) * 128 + x] & (1 << (y & 7))) != 0;
}

// 8-scanline DMA-friendly band buffer (280 * 8 * 2 = 4,480 bytes static RAM)
static uint16_t s_band_buf[TFT_LAND_W * 8];

void st7789_tft_present_u8g2_frame(
    const uint8_t* u8g2_tile_buf,
    uint16_t fg_rgb565,
    uint16_t bg_rgb565,
    uint16_t accent_rgb565,
    const char* top_left_hud,
    const char* top_right_hud,
    const char* bottom_hud,
    bool nightlight_torch
) {
    if (!s_tft_inited || !u8g2_tile_buf) return;

    const uint16_t c_white   = bswap16(0xFFFF);
    const uint16_t c_chassis = bswap16(0x18C3); // Warm Espresso #1A1716 bezel
    const uint16_t c_bezel   = bswap16(0x3186); // Subtle inner frame border
    const uint16_t c_fg      = bswap16(fg_rgb565);
    const uint16_t c_bg      = bswap16(bg_rgb565);
    const uint16_t c_grid    = bswap16(0x1082); // Recessed dot-matrix off pixel
    const uint16_t c_accent  = bswap16(accent_rgb565);
    const uint16_t c_muted   = bswap16(0xAD55);

    // Viewport geometry: 128x64 scaled 2x -> 256x128 centered at x=[12..267], y=[54..181]
    static constexpr int VP_X0 = 12;
    static constexpr int VP_Y0 = 54;
    static constexpr int VP_W  = 256;
    static constexpr int VP_H  = 128;

    int right_hud_x = TFT_LAND_W - 16;
    if (top_right_hud) {
        right_hud_x = TFT_LAND_W - 14 - static_cast<int>(strlen(top_right_hud)) * 6;
        if (right_hud_x < 140) right_hud_x = 140;
    }
    int bot_hud_x = 16;
    if (bottom_hud) {
        int bw = static_cast<int>(strlen(bottom_hud)) * 6;
        bot_hud_x = (TFT_LAND_W - bw) / 2;
        if (bot_hud_x < 12) bot_hud_x = 12;
    }

    s_spi.beginTransaction(SPISettings(TFT_SPI_HZ, MSBFIRST, SPI_MODE3));
    tft_cs_low();
    tft_set_window(0, 0, TFT_LAND_W - 1, TFT_LAND_H - 1);

    for (int by = 0; by < TFT_LAND_H; by += 8) {
        if (nightlight_torch) {
            for (size_t i = 0; i < TFT_LAND_W * 8; ++i) s_band_buf[i] = c_white;
        } else {
            for (int r = 0; r < 8; ++r) {
                int y = by + r;
                uint16_t* row = &s_band_buf[r * TFT_LAND_W];

                // Fill base espresso background
                for (int x = 0; x < TFT_LAND_W; ++x) {
                    row[x] = c_chassis;
                }

                // Knurled accent divider lines above & below recessed viewport
                if (y == 36 || y == 202) {
                    for (int x = 12; x < TFT_LAND_W - 12; ++x) {
                        row[x] = ((x & 2) == 0) ? c_bezel : c_chassis;
                    }
                }

                // Recessed viewport bezel frame (x=10..269, y=52..183)
                if ((y == VP_Y0 - 2 || y == VP_Y0 + VP_H + 1) && true) {
                    for (int x = VP_X0 - 2; x <= VP_X0 + VP_W + 1; ++x) row[x] = c_bezel;
                } else if (y >= VP_Y0 - 1 && y <= VP_Y0 + VP_H) {
                    row[VP_X0 - 2] = c_bezel;
                    row[VP_X0 - 1] = c_bg;
                    row[VP_X0 + VP_W] = c_bg;
                    row[VP_X0 + VP_W + 1] = c_bezel;
                }

                // Inside 256x128 2x pixel-art viewport
                if (y >= VP_Y0 && y < VP_Y0 + VP_H) {
                    int oy = (y - VP_Y0) >> 1;
                    bool sub_y_gap = false; // Crisp solid 2x2 pixels
                    for (int ox = 0; ox < 128; ++ox) {
                        bool on = sample_u8g2_pixel(u8g2_tile_buf, ox, oy);
                        uint16_t px_col = on ? c_fg : (((ox & 1) == 0 && ((y - VP_Y0) & 1) == 0 && !sub_y_gap) ? c_grid : c_bg);
                        int tx = VP_X0 + (ox << 1);
                        row[tx]     = px_col;
                        row[tx + 1] = px_col;
                    }
                }
            }

            // Overlay top & bottom Tactile DeerFlow HUD strings
            if (by <= 26 && by + 8 >= 18) {
                // Coral LED indicator dot at (16, 20)
                for (int dy = -2; dy <= 2; ++dy) {
                    int py = 21 + dy;
                    if (py >= by && py < by + 8) {
                        for (int dx = -2; dx <= 2; ++dx) {
                            s_band_buf[(py - by) * TFT_LAND_W + (16 + dx)] = c_accent;
                        }
                    }
                }
                band_draw_text(s_band_buf, by, 8, 24, 18, top_left_hud, c_white);
                band_draw_text(s_band_buf, by, 8, right_hud_x, 18, top_right_hud, c_muted);
            }
            if (by <= 222 && by + 8 >= 212) {
                band_draw_text(s_band_buf, by, 8, bot_hud_x, 214, bottom_hud, c_accent);
            }
        }

        s_spi.writeBytes(reinterpret_cast<const uint8_t*>(s_band_buf), sizeof(s_band_buf));
    }

    tft_cs_high();
    s_spi.endTransaction();
}

} // namespace lilbean
