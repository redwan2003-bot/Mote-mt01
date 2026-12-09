#include "display/gotcha_faces.h"
#include <math.h>

namespace lilbean {

static constexpr float TWO_PI_F = 6.2831853f;

static void draw_thick_line(U8G2& u8g2, int16_t x0, int16_t y0, int16_t x1, int16_t y1, int16_t thickness) {
    int16_t half = thickness / 2;
    for (int16_t d = -half; d <= half; ++d) {
        u8g2.drawLine(x0 + d, y0, x1 + d, y1);
        u8g2.drawLine(x0, y0 + d, x1, y1 + d);
    }
}

static void draw_star_4pt(U8G2& u8g2, int16_t cx, int16_t cy, int16_t rx, int16_t ry, int16_t waist) {
    u8g2.drawTriangle(cx, cy - ry, cx - waist, cy, cx + waist, cy);
    u8g2.drawTriangle(cx, cy + ry, cx - waist, cy, cx + waist, cy);
    u8g2.drawTriangle(cx - rx, cy, cx, cy - waist, cx, cy + waist);
    u8g2.drawTriangle(cx + rx, cy, cx, cy - waist, cx, cy + waist);
}

void gotcha_render_expression(U8G2& u8g2,
                              MochiExpression expr,
                              uint32_t now_ms,
                              int8_t gaze_x,
                              int8_t gaze_y,
                              bool allow_auto_blink) {
    // Natural blink every 4200ms for 150ms (skipped during HYPNOTIC_RINGS and BLINK/SLEEPY)
    MochiExpression render_expr = expr;
    if (allow_auto_blink &&
        expr != EXPR_HYPNOTIC_RINGS &&
        expr != EXPR_BLINK &&
        expr != EXPR_SLEEPY &&
        ((now_ms % 4200u) >= 4050u)) {
        render_expr = EXPR_BLINK;
    }

    // Organic breathing float: sin((millis() % 2800) * 2pi / 2800) * 1.5 px
    float phase = static_cast<float>(now_ms % 2800u) * (TWO_PI_F / 2800.0f);
    int16_t y_offset = static_cast<int16_t>(roundf(sinf(phase) * 1.5f));

    int16_t lx = 36 + gaze_x;
    int16_t rx = 92 + gaze_x;
    int16_t cy = 34 + y_offset + gaze_y;

    u8g2.setDrawColor(1);

    switch (render_expr) {
        case EXPR_SLEEPY: { // 0: Gentle downward sleepy slits + 8x2 mouth box
            u8g2.drawFilledEllipse(lx, cy + 2, 13, 7, U8G2_DRAW_ALL);
            u8g2.drawFilledEllipse(rx, cy + 2, 13, 7, U8G2_DRAW_ALL);
            u8g2.setDrawColor(0);
            u8g2.drawFilledEllipse(lx, cy - 1, 14, 7, U8G2_DRAW_ALL);
            u8g2.drawFilledEllipse(rx, cy - 1, 14, 7, U8G2_DRAW_ALL);
            u8g2.setDrawColor(1);
            u8g2.drawBox(60, cy + 15, 8, 2);
            break;
        }

        case EXPR_AWAKE: { // 1: Classic glossy round cyber discs minus catchlights + blush
            u8g2.drawDisc(lx + 2, cy, 14);
            u8g2.drawDisc(rx - 2, cy, 14);
            u8g2.setDrawColor(0);
            u8g2.drawDisc(lx - 2, cy - 4, 4);
            u8g2.drawDisc(lx + 6, cy + 4, 2);
            u8g2.drawDisc(rx - 6, cy - 4, 4);
            u8g2.drawDisc(rx + 2, cy + 4, 2);
            u8g2.setDrawColor(1);
            u8g2.drawBox(lx - 18, cy + 13, 7, 2);
            u8g2.drawBox(rx + 11, cy + 13, 7, 2);
            break;
        }

        case EXPR_BLINK: { // 2: Sleek closed visor slits
            u8g2.drawRBox(lx - 15, cy - 2, 30, 5, 2);
            u8g2.drawRBox(rx - 15, cy - 2, 30, 5, 2);
            break;
        }

        case EXPR_HAPPY: { // 3: Joyful chevrons (^ ^) + cheeks
            draw_thick_line(u8g2, lx - 13, cy + 5, lx, cy - 8, 4);
            draw_thick_line(u8g2, lx, cy - 8, lx + 13, cy + 5, 4);
            draw_thick_line(u8g2, rx - 13, cy + 5, rx, cy - 8, 4);
            draw_thick_line(u8g2, rx, cy - 8, rx + 13, cy + 5, 4);
            u8g2.drawRBox(lx - 19, cy + 11, 8, 3, 1);
            u8g2.drawRBox(rx + 11, cy + 11, 8, 3, 1);
            break;
        }

        case EXPR_WINK: { // 4: Playful wink (O ^)
            u8g2.drawDisc(lx + 2, cy, 14);
            u8g2.setDrawColor(0);
            u8g2.drawDisc(lx - 3, cy - 4, 4);
            u8g2.drawDisc(lx + 5, cy + 4, 2);
            u8g2.setDrawColor(1);
            draw_thick_line(u8g2, rx - 13, cy + 4, rx, cy - 7, 4);
            draw_thick_line(u8g2, rx, cy - 7, rx + 13, cy + 4, 4);
            u8g2.drawBox(60, cy + 14, 8, 2);
            break;
        }

        case EXPR_GOTCHA_ZERO: { // 5: Iconic Gotcha '0 - 0' capsule slash visor (Default)
            u8g2.drawRBox(lx - 12, cy - 16, 24, 32, 9);
            u8g2.drawRBox(rx - 12, cy - 16, 24, 32, 9);
            u8g2.drawRBox(58, cy - 2, 12, 4, 1); // Center '-' bridge
            u8g2.setDrawColor(0);
            u8g2.drawRBox(lx - 5, cy - 9, 10, 18, 4);
            u8g2.drawRBox(rx - 5, cy - 9, 10, 18, 4);
            // Iconic diagonal cyber slash across capsule
            draw_thick_line(u8g2, lx - 10, cy + 8, lx + 10, cy - 8, 2);
            draw_thick_line(u8g2, rx - 10, cy + 8, rx + 10, cy - 8, 2);
            u8g2.setDrawColor(1);
            break;
        }

        case EXPR_WINGED_MECHA: { // 6: Swept-up feathered winged cyber eyes
            u8g2.drawRBox(lx - 13, cy - 9, 26, 18, 6);
            u8g2.drawRBox(rx - 13, cy - 9, 26, 18, 6);
            // Outer swept-up mecha wing tips
            u8g2.drawTriangle(lx - 13, cy - 2, lx - 23, cy - 15, lx - 4, cy - 9);
            u8g2.drawTriangle(rx + 13, cy - 2, rx + 23, cy - 15, rx + 4, cy - 9);
            u8g2.setDrawColor(0);
            draw_thick_line(u8g2, lx - 8, cy + 2, lx + 7, cy - 3, 2);
            draw_thick_line(u8g2, rx - 7, cy - 3, rx + 8, cy + 2, 2);
            u8g2.setDrawColor(1);
            break;
        }

        case EXPR_STAR_EYES: { // 7: 4-point cyber shuriken stars
            int16_t pulse = static_cast<int16_t>((now_ms / 180u) % 2u) * 2;
            draw_star_4pt(u8g2, lx, cy, 16 + pulse, 16 + pulse, 5);
            draw_star_4pt(u8g2, rx, cy, 16 + pulse, 16 + pulse, 5);
            u8g2.setDrawColor(0);
            u8g2.drawDisc(lx, cy, 2);
            u8g2.drawDisc(rx, cy, 2);
            u8g2.setDrawColor(1);
            break;
        }

        case EXPR_SPARKLE_PUPIL: { // 8: Round discs with 4-point star cutouts
            u8g2.drawDisc(lx + 1, cy, 15);
            u8g2.drawDisc(rx - 1, cy, 15);
            u8g2.setDrawColor(0);
            draw_star_4pt(u8g2, lx + 1, cy, 10, 10, 3);
            draw_star_4pt(u8g2, rx - 1, cy, 10, 10, 3);
            u8g2.setDrawColor(1);
            u8g2.drawDisc(lx - 9, cy - 9, 2);
            u8g2.drawDisc(rx + 9, cy - 9, 2);
            break;
        }

        case EXPR_HYPNOTIC_RINGS: { // 9: Concentric target/radar rings
            int16_t phase_r = static_cast<int16_t>((now_ms / 110u) % 4u);
            for (int16_t r = 16; r >= 4; r -= 4) {
                u8g2.drawCircle(lx, cy, r);
                u8g2.drawCircle(rx, cy, r);
            }
            u8g2.drawDisc(lx, cy, (phase_r % 2 == 0) ? 2 : 1);
            u8g2.drawDisc(rx, cy, (phase_r % 2 == 0) ? 1 : 2);
            break;
        }

        case EXPR_BORED_LIDS: { // 10: Half-lidded unimpressed cup eyes
            u8g2.drawDisc(lx, cy, 14);
            u8g2.drawDisc(rx, cy, 14);
            u8g2.setDrawColor(0);
            u8g2.drawBox(lx - 16, cy - 16, 32, 15);
            u8g2.drawBox(rx - 16, cy - 16, 32, 15);
            u8g2.drawDisc(lx, cy + 3, 4);
            u8g2.drawDisc(rx, cy + 3, 4);
            u8g2.setDrawColor(1);
            u8g2.drawHLine(lx - 15, cy - 1, 30);
            u8g2.drawHLine(rx - 15, cy - 1, 30);
            u8g2.drawHLine(58, cy + 16, 12);
            break;
        }

        case EXPR_CYBER_SHADES: { // 11: Pixel rectangular cyber-glasses ([=] [=])
            u8g2.drawRBox(lx - 20, cy - 11, 36, 20, 3);
            u8g2.drawRBox(rx - 16, cy - 11, 36, 20, 3);
            u8g2.drawBox(lx + 16, cy - 8, rx - lx - 32, 5); // Bridge
            u8g2.setDrawColor(0);
            draw_thick_line(u8g2, lx - 14, cy + 4, lx - 2, cy - 7, 2);
            draw_thick_line(u8g2, lx - 6, cy + 5, lx + 4, cy - 5, 1);
            draw_thick_line(u8g2, rx - 10, cy + 4, rx + 2, cy - 7, 2);
            draw_thick_line(u8g2, rx - 2, cy + 5, rx + 8, cy - 5, 1);
            u8g2.setDrawColor(1);
            break;
        }

        case EXPR_SMUG_SMIRK: { // 12: Asymmetric mischievous upturned smirk eyes
            u8g2.drawRBox(lx - 14, cy - 6, 28, 13, 4);
            u8g2.drawRBox(rx - 14, cy - 10, 28, 17, 5);
            u8g2.setDrawColor(0);
            u8g2.drawBox(lx - 15, cy - 9, 30, 6);
            u8g2.drawTriangle(rx - 15, cy - 11, rx + 15, cy - 11, rx - 15, cy - 2);
            u8g2.drawDisc(lx + 3, cy + 1, 3);
            u8g2.drawDisc(rx + 3, cy, 3);
            u8g2.setDrawColor(1);
            // Mischievous smirk mouth
            draw_thick_line(u8g2, 57, cy + 15, 67, cy + 14, 2);
            draw_thick_line(u8g2, 67, cy + 14, 72, cy + 10, 2);
            break;
        }

        case EXPR_MECHA_TRIANGLES: { // 13: Aggressive angular mecha visor wedges
            u8g2.drawTriangle(lx - 18, cy - 10, lx + 15, cy + 2, lx - 10, cy + 11);
            u8g2.drawTriangle(rx + 18, cy - 10, rx - 15, cy + 2, rx + 10, cy + 11);
            u8g2.setDrawColor(0);
            u8g2.drawDisc(lx - 3, cy + 2, 3);
            u8g2.drawDisc(rx + 3, cy + 2, 3);
            u8g2.setDrawColor(1);
            break;
        }

        case EXPR_CAPSULE_SLANT: { // 14: Diagonal slanted hollow capsules (\ /)
            draw_thick_line(u8g2, lx - 13, cy - 9, lx + 11, cy + 7, 9);
            draw_thick_line(u8g2, rx + 13, cy - 9, rx - 11, cy + 7, 9);
            u8g2.setDrawColor(0);
            draw_thick_line(u8g2, lx - 9, cy - 6, lx + 7, cy + 4, 3);
            draw_thick_line(u8g2, rx + 9, cy - 6, rx - 7, cy + 4, 3);
            u8g2.setDrawColor(1);
            break;
        }

        case EXPR_FLAME_CROWN: { // 15: Excited twin-horned flame crescents
            int16_t flicker = static_cast<int16_t>((now_ms / 120u) % 3u);
            u8g2.drawDisc(lx, cy + 2, 13);
            u8g2.drawDisc(rx, cy + 2, 13);
            // Twin flame horns above eyes
            u8g2.drawTriangle(lx - 10, cy - 6, lx - 4, cy - 19 - flicker, lx + 3, cy - 8);
            u8g2.drawTriangle(lx, cy - 7, lx + 7, cy - 16 + flicker, lx + 12, cy - 5);
            u8g2.drawTriangle(rx - 12, cy - 5, rx - 7, cy - 16 + flicker, rx, cy - 7);
            u8g2.drawTriangle(rx - 3, cy - 8, rx + 4, cy - 19 - flicker, rx + 10, cy - 6);
            u8g2.setDrawColor(0);
            u8g2.drawDisc(lx, cy + 8, 9);
            u8g2.drawDisc(rx, cy + 8, 9);
            u8g2.setDrawColor(1);
            break;
        }

        case EXPR_CRYING_MELT: { // 16: Droopy melting arcs with animated pixel tears
            u8g2.drawFilledEllipse(lx, cy - 1, 14, 9, U8G2_DRAW_ALL);
            u8g2.drawFilledEllipse(rx, cy - 1, 14, 9, U8G2_DRAW_ALL);
            u8g2.setDrawColor(0);
            u8g2.drawFilledEllipse(lx, cy + 5, 13, 8, U8G2_DRAW_ALL);
            u8g2.drawFilledEllipse(rx, cy + 5, 13, 8, U8G2_DRAW_ALL);
            u8g2.setDrawColor(1);
            int16_t tear_drop = static_cast<int16_t>((now_ms / 95u) % 14u);
            u8g2.drawRBox(lx - 10, cy + 4 + tear_drop, 4, 7, 1);
            u8g2.drawRBox(rx + 6, cy + 4 + ((tear_drop + 7) % 14), 4, 7, 1);
            // Wobbly sad mouth
            u8g2.drawCircle(64, cy + 19, 5, U8G2_DRAW_UPPER_LEFT | U8G2_DRAW_UPPER_RIGHT);
            break;
        }

        case EXPR_SKEPTICAL_BROW: { // 17: Low-slung dot eyes under asymmetric brows
            // Left flat low brow, right arched raised brow
            u8g2.drawRBox(lx - 14, cy - 8, 28, 4, 1);
            draw_thick_line(u8g2, rx - 13, cy - 10, rx, cy - 16, 3);
            draw_thick_line(u8g2, rx, cy - 16, rx + 13, cy - 9, 3);
            u8g2.drawDisc(lx, cy + 4, 6);
            u8g2.drawDisc(rx, cy + 2, 8);
            u8g2.setDrawColor(0);
            u8g2.drawDisc(rx - 2, cy, 2);
            u8g2.setDrawColor(1);
            u8g2.drawHLine(59, cy + 16, 10);
            break;
        }

        case EXPR_ROBO_SLITS: { // 18: Armored narrow visor boxes ([-] [-])
            u8g2.drawRBox(lx - 16, cy - 8, 32, 16, 3);
            u8g2.drawRBox(rx - 16, cy - 8, 32, 16, 3);
            u8g2.setDrawColor(0);
            u8g2.drawBox(lx - 11, cy - 2, 22, 4);
            u8g2.drawBox(rx - 11, cy - 2, 22, 4);
            u8g2.setDrawColor(1);
            u8g2.drawBox(lx - 3 + (gaze_x / 2), cy - 2, 6, 4);
            u8g2.drawBox(rx - 3 + (gaze_x / 2), cy - 2, 6, 4);
            break;
        }

        case EXPR_MINIMAL_DOTS: // 19: Deadpan tiny pixel dots
        default: {
            u8g2.drawRBox(lx - 4, cy - 5, 8, 10, 3);
            u8g2.drawRBox(rx - 4, cy - 5, 8, 10, 3);
            u8g2.drawHLine(60, cy + 13, 8);
            break;
        }
    }
}

void gotcha_apply_shader(U8G2& u8g2, GotchaShaderMode effective_mode, uint8_t start_y) {
    if (effective_mode == SHADER_NONE) {
        return;
    }
    u8g2.setDrawColor(0);
    if (effective_mode == SHADER_SCANLINE) {
        for (int16_t y = static_cast<int16_t>(start_y) + 2; y < 64; y += 3) {
            u8g2.drawHLine(0, y, 128);
        }
    } else if (effective_mode == SHADER_DOT_MATRIX) {
        for (int16_t y = static_cast<int16_t>(start_y) + 2; y < 64; y += 3) {
            u8g2.drawHLine(0, y, 128);
        }
        for (int16_t x = 2; x < 128; x += 3) {
            u8g2.drawVLine(x, start_y, 64 - start_y);
        }
    }
    u8g2.setDrawColor(1);
}

const char* gotcha_expr_short_name(uint8_t expr_id) {
    static const char* const NAMES[EXPR_COUNT] = {
        "SLEEPY", "AWAKE", "BLINK", "HAPPY", "WINK",
        "GOTCHA", "MECHA", "STAR", "SPARKLE", "HYPNO",
        "BORED", "SHADES", "SMIRK", "WEDGE", "SLANT",
        "FLAME", "MELT", "BROW", "SLITS", "DOTS"
    };
    return (expr_id < EXPR_COUNT) ? NAMES[expr_id] : "GOTCHA";
}

} // namespace lilbean
