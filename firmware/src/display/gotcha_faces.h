#pragma once
#include <stdint.h>
#include <U8g2lib.h>
#include "protocol.h"

namespace lilbean {

// Renders any of the 20 Gotcha 1-bit vector expressions with organic breathing,
// natural blinking (4200ms period / 150ms blink), and MPU6050 / idle gaze offsets.
void gotcha_render_expression(U8G2& u8g2,
                              MochiExpression expr,
                              uint32_t now_ms,
                              int8_t gaze_x,
                              int8_t gaze_y,
                              bool allow_auto_blink);

// Post-processing 1-bit shader pass (NONE, SCANLINE, DOT_MATRIX).
// Call right before u8g2.sendBuffer() on the Face page.
void gotcha_apply_shader(U8G2& u8g2, GotchaShaderMode effective_mode, uint8_t start_y = 0);

const char* gotcha_expr_short_name(uint8_t expr_id);

} // namespace lilbean
