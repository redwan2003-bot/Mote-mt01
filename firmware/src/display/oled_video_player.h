#pragma once
#include <stddef.h>
#include <stdint.h>
#include <U8g2lib.h>

namespace lilbean {

// Double-buffered Universal 128x64 1-Bit Video Player (1024 bytes/frame XBM LSB-first):
// - Accepts chunked or single-packet RLE or Raw XBM payloads over BLE (0x19)
// - Tear-free swap on VIDEO_FLAG_COMMIT
// - Falls back to built-in demo animation when idle or cleared
void oled_video_init();
bool oled_video_push_chunk(uint8_t flags, uint16_t dst_offset, const uint8_t* payload, size_t len);
void oled_video_clear_stream();
bool oled_video_is_streaming(uint32_t now_ms);
void oled_video_render(U8G2& u8g2, uint32_t now_ms);

} // namespace lilbean
