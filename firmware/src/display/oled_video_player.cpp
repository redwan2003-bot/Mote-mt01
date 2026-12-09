#include "display/oled_video_player.h"
#include "display/love_me_not_anim.h"
#include "protocol.h"
#include <Arduino.h>
#include <string.h>

namespace lilbean {

static constexpr size_t FRAME_BYTES = 1024; // 128 * 64 / 8

static uint8_t  s_work_buf[FRAME_BYTES]    = {0};
static uint8_t  s_display_buf[FRAME_BYTES] = {0};
static bool     s_has_stream_frame         = false;
static uint32_t s_last_frame_ms            = 0;

void oled_video_init() {
    memset(s_work_buf, 0, sizeof(s_work_buf));
    memset(s_display_buf, 0, sizeof(s_display_buf));
    s_has_stream_frame = false;
    s_last_frame_ms = 0;
}

bool oled_video_push_chunk(uint8_t flags, uint16_t dst_offset, const uint8_t* payload, size_t len) {
    if ((flags & VIDEO_FLAG_CLEAR) != 0) {
        oled_video_clear_stream();
        return true;
    }
    if (dst_offset >= FRAME_BYTES) {
        return false;
    }
    if (dst_offset == 0) {
        memset(s_work_buf, 0, sizeof(s_work_buf));
    }

    if (payload && len > 0) {
        if ((flags & VIDEO_FLAG_RLE) != 0) {
            size_t out_idx = dst_offset;
            for (size_t i = 0; i + 1 < len && out_idx < FRAME_BYTES; i += 2) {
                uint8_t cnt = payload[i];
                uint8_t val = payload[i + 1];
                for (uint8_t c = 0; c < cnt && out_idx < FRAME_BYTES; ++c) {
                    s_work_buf[out_idx++] = val;
                }
            }
        } else {
            size_t copy_len = len;
            if (dst_offset + copy_len > FRAME_BYTES) {
                copy_len = FRAME_BYTES - dst_offset;
            }
            memcpy(s_work_buf + dst_offset, payload, copy_len);
        }
    }

    if ((flags & VIDEO_FLAG_COMMIT) != 0) {
        memcpy(s_display_buf, s_work_buf, FRAME_BYTES);
        s_has_stream_frame = true;
        s_last_frame_ms = millis();
    }
    return true;
}

void oled_video_clear_stream() {
    s_has_stream_frame = false;
}

bool oled_video_is_streaming(uint32_t now_ms) {
    return s_has_stream_frame && (now_ms - s_last_frame_ms < 8000);
}

void oled_video_render(U8G2& u8g2, uint32_t now_ms) {
    if (oled_video_is_streaming(now_ms)) {
        u8g2.setDrawColor(1);
        u8g2.drawXBM(0, 0, 128, 64, s_display_buf);
    } else {
        s_has_stream_frame = false;
        love_anim_render(u8g2, now_ms);
    }
}

} // namespace lilbean
