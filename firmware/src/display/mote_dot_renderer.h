#pragma once
#include <stdint.h>

// Double-buffered DMA strip renderer: 240 x 40 x 2B = 19.2 KB per strip (< 40 KB total)
static constexpr int MOTE_DISP_W = 240;
static constexpr int MOTE_DISP_H = 280;
static constexpr int MOTE_STRIP_H = 40;

void mote_dot_render_strip(
    uint16_t* strip_buf,
    int strip_y,
    const uint8_t* bitmask,
    uint8_t pitch_px,
    uint8_t cols,
    uint8_t rows,
    bool from_progmem = true);
