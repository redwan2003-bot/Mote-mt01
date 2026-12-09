#pragma once
#include <stdint.h>

namespace lilbean {

enum HapticPattern : uint8_t {
    HAPTIC_TAP       = 0, // Crisp 25ms micro-tap
    HAPTIC_HEARTBEAT = 1, // Lub-dub double pulse
    HAPTIC_COMBO     = 2, // Playful triple purr
    HAPTIC_ALERT     = 3, // Strong double buzz (Server down / SOS)
};

void haptic_init();
void haptic_poll(uint32_t now_ms);
void haptic_trigger(HapticPattern pattern);

} // namespace lilbean
