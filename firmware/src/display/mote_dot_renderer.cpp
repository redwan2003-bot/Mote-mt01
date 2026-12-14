#include "mote_dot_renderer.h"
#include "mote_sprites.h"
#include <pgmspace.h>

void mote_dot_render_strip(
    uint16_t* strip_buf,
    int strip_y,
    const uint8_t* bitmask,
    uint8_t pitch_px,
    uint8_t cols,
    uint8_t rows,
    bool from_progmem) {
  const uint8_t row_bytes = (cols + 7) >> 3;
  const int r = (pitch_px * 37) / 100; // ~74% fill radius
  const int r2 = r * r;

  for (int ly = 0; ly < MOTE_STRIP_H; ly++) {
    const int y = strip_y + ly;
    if (y >= MOTE_DISP_H) break;
    const int gy = y / pitch_px;
    const int cy = gy * pitch_px + (pitch_px >> 1);
    const int dy = y - cy;
    uint16_t* row_ptr = strip_buf + ly * MOTE_DISP_W;

    for (int x = 0; x < MOTE_DISP_W; x++) {
      const int gx = x / pitch_px;
      uint16_t px_color = MOTE_RGB565_OBSIDIAN;
      if (gx < cols && gy < rows) {
        const uint16_t byte_idx = static_cast<uint16_t>(gy) * row_bytes + (gx >> 3);
        const uint8_t b = from_progmem ? pgm_read_byte(bitmask + byte_idx) : bitmask[byte_idx];
        const bool lit = (b & (0x80 >> (gx & 7))) != 0;
        if (lit) {
          const int cx = gx * pitch_px + (pitch_px >> 1);
          const int dx = x - cx;
          if (dx * dx + dy * dy <= r2) {
            px_color = (x > 148 && y < 95) ? MOTE_RGB565_ORANGE : MOTE_RGB565_OAT;
          }
        }
      }
      row_ptr[x] = px_color;
    }
  }
}
