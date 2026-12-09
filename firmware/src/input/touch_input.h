#pragma once
#include <stdbool.h>
#include <stdint.h>

namespace lilbean {

enum TouchEvent : uint8_t {
    TOUCH_EVT_NONE = 0,
    TOUCH_EVT_TAP,
    TOUCH_EVT_DOUBLE_TAP,
    TOUCH_EVT_DOUBLE_TAP_HOLD,
    TOUCH_EVT_TRIPLE_TAP,
    TOUCH_EVT_HOLD_MOOD,
    TOUCH_EVT_QUAD_TAP_REPAIR,
    TOUCH_EVT_OTA_CONFIRM,
    TOUCH_EVT_OTA_CANCEL,
    TOUCH_EVT_PANIC_HOLD,
};

void touch_init();
void touch_reset();
TouchEvent touch_poll(uint32_t now_ms, bool modal_ota_confirm);
bool touch_is_pressed();

} // namespace lilbean
