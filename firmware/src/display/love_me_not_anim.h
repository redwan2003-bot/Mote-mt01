#pragma once
#include <stdint.h>
#include <U8g2lib.h>

namespace lilbean {

// Compact RLE-compressed 1-bit sprite + timed frame-sequence player
// for the "Love Me Not" petal-plucking OLED animation.
void love_anim_restart(uint32_t now_ms);
void love_anim_render(U8G2& u8g2, uint32_t now_ms);
bool love_anim_consume_finale_haptic();

} // namespace lilbean
