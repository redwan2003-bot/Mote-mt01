#include "display/love_me_not_anim.h"
#include <math.h>
#include <stdio.h>
#include <string.h>

namespace lilbean {

// RLE-compressed 16x16 daisy/heart badge (count, byte) pairs -> 18 bytes total
static const uint8_t RLE_HEART_16X16[] = {
    2, 0x00, 1, 0x38, 1, 0x1c, 1, 0x7c, 1, 0x3e, 2, 0xfe, 2, 0x7f,
    4, 0xff, 1, 0xfe, 1, 0x7f, 1, 0xfc, 1, 0x3f, 1, 0xf8, 1, 0x1f,
    1, 0xf0, 1, 0x0f, 1, 0xe0, 1, 0x07, 1, 0xc0, 1, 0x03, 1, 0x80, 1, 0x01,
    4, 0x00
};

static uint32_t s_anim_start_ms = 0;
static bool     s_finale_fired  = false;

static void draw_rle_xbm(U8G2& u8g2, int16_t x, int16_t y, int16_t w, int16_t h,
                         const uint8_t* rle, size_t rle_len) {
    uint8_t raw[32] = {0};
    size_t out_idx = 0;
    for (size_t i = 0; i + 1 < rle_len && out_idx < sizeof(raw); i += 2) {
        uint8_t cnt = rle[i];
        uint8_t val = rle[i + 1];
        for (uint8_t c = 0; c < cnt && out_idx < sizeof(raw); ++c) {
            raw[out_idx++] = val;
        }
    }
    u8g2.drawXBM(x, y, w, h, raw);
}

void love_anim_restart(uint32_t now_ms) {
    s_anim_start_ms = now_ms;
    s_finale_fired  = false;
}

bool love_anim_consume_finale_haptic() {
    bool v = s_finale_fired;
    s_finale_fired = false;
    return v;
}

void love_anim_render(U8G2& u8g2, uint32_t now_ms) {
    if (s_anim_start_ms == 0) {
        s_anim_start_ms = now_ms;
    }

    uint32_t elapsed = now_ms - s_anim_start_ms;
    // 6 stages x 1100ms = 6.6s loop (tap replays anytime)
    uint32_t stage = elapsed / 1100u;
    if (stage > 5) stage = 5;

    static bool s_was_finale = false;
    bool is_finale = (stage == 5);
    if (is_finale && !s_was_finale) {
        s_finale_fired = true;
    }
    s_was_finale = is_finale;

    u8g2.setDrawColor(1);

    // Top-left daisy flower with remaining petals (5 -> 0)
    int16_t fx = 28;
    int16_t fy = 30;
    uint8_t petals_left = static_cast<uint8_t>(5 - stage);
    for (uint8_t p = 0; p < petals_left; ++p) {
        float ang = static_cast<float>(p) * (6.283185f / 5.0f) - 1.5708f;
        int16_t px = fx + static_cast<int16_t>(cosf(ang) * 12.0f);
        int16_t py = fy + static_cast<int16_t>(sinf(ang) * 12.0f);
        u8g2.drawDisc(px, py, 5);
    }
    // Flower center
    u8g2.setDrawColor(0);
    u8g2.drawDisc(fx, fy, 6);
    u8g2.setDrawColor(1);
    u8g2.drawCircle(fx, fy, 5);
    u8g2.drawLine(fx, fy + 6, fx, 56); // Stem

    // Falling plucked petal animation during stages 0..4
    if (stage < 5) {
        uint32_t sub = elapsed % 1100u;
        int16_t fall_y = 24 + static_cast<int16_t>((sub * 30u) / 1100u);
        int16_t fall_x = 42 + static_cast<int16_t>(sinf(static_cast<float>(sub) * 0.012f) * 4.0f);
        u8g2.drawDisc(fall_x, fall_y, 3);
    } else {
        // Finale floating RLE heart
        int16_t hy = 10 + static_cast<int16_t>(sinf(static_cast<float>(now_ms) / 220.0f) * 2.0f);
        draw_rle_xbm(u8g2, 20, hy, 16, 16, RLE_HEART_16X16, sizeof(RLE_HEART_16X16));
    }

    // Right-side animated text card
    u8g2.setFont(u8g2_font_6x12_tf);
    if (stage < 5) {
        const char* line1 = (stage % 2 == 0) ? "Loves me..." : "Loves me";
        const char* line2 = (stage % 2 == 0) ? "  <3" : "  not...";
        u8g2.drawStr(58, 28, line1);
        u8g2.drawStr(58, 42, line2);
    } else {
        u8g2.setFont(u8g2_font_7x13B_tf);
        u8g2.drawStr(56, 28, "Loves me!");
        u8g2.setFont(u8g2_font_6x10_tf);
        u8g2.drawStr(56, 43, "Always, Tatai");
    }

    u8g2.setFont(u8g2_font_5x8_tf);
    u8g2.drawStr(56, 60, "1x Tap: Replay");
}

} // namespace lilbean
