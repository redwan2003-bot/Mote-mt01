#include "input/touch_input.h"
#include "board_config.h"
#include <Arduino.h>

namespace lilbean {

static constexpr uint32_t DEBOUNCE_MS      = 25;
static constexpr uint32_t TAP_RESOLVE_MS   = 380;
static constexpr uint32_t OTA_CANCEL_MAX_MS = 550;

static bool s_raw_last = false;
static uint32_t s_raw_change_ms = 0;
static bool s_stable_pressed = false;
static bool s_prev_stable = false;

static uint32_t s_press_start_ms = 0;
static bool s_hold_handled = false;
static bool s_panic_handled = false;

static uint8_t s_tap_count = 0;
static uint32_t s_first_tap_ms = 0;
static uint32_t s_last_tap_ms = 0;

void touch_init() {
    pinMode(PIN_TOUCH, INPUT_PULLDOWN);
    touch_reset();
}

void touch_reset() {
    s_raw_last = (digitalRead(PIN_TOUCH) == HIGH);
    s_raw_change_ms = millis();
    s_stable_pressed = s_raw_last;
    s_prev_stable = s_raw_last;
    s_press_start_ms = s_raw_change_ms;
    s_hold_handled = s_raw_last; // ignore if already held when reset
    s_panic_handled = s_raw_last;
    s_tap_count = 0;
    s_first_tap_ms = 0;
    s_last_tap_ms = 0;
}

bool touch_is_pressed() {
    return s_stable_pressed;
}

TouchEvent touch_poll(uint32_t now_ms, bool modal_ota_confirm) {
    bool raw = (digitalRead(PIN_TOUCH) == HIGH);
    if (raw != s_raw_last) {
        s_raw_last = raw;
        s_raw_change_ms = now_ms;
    }
    if ((now_ms - s_raw_change_ms) >= DEBOUNCE_MS) {
        s_stable_pressed = s_raw_last;
    }

    TouchEvent evt = TOUCH_EVT_NONE;

    // Rising edge: touch pressed
    if (s_stable_pressed && !s_prev_stable) {
        s_press_start_ms = now_ms;
        s_hold_handled = false;
    }
    // Held state
    else if (s_stable_pressed && s_prev_stable) {
        uint32_t held = now_ms - s_press_start_ms;
        if (modal_ota_confirm) {
            if (!s_hold_handled && held >= TOUCH_OTA_CONFIRM_MS) {
                s_hold_handled = true;
                s_tap_count = 0;
                evt = TOUCH_EVT_OTA_CONFIRM;
            }
        } else {
            // 1. Double-Tap & Hold (Nightlight): if preceded by 1 tap, trigger at 800ms
            if (!s_hold_handled && s_tap_count == 1 && held >= TOUCH_LONG_MOOD_MS && (now_ms - s_first_tap_ms) <= TOUCH_QUAD_WINDOW_MS) {
                s_hold_handled = true;
                s_tap_count = 0;
                evt = TOUCH_EVT_DOUBLE_TAP_HOLD;
            }
            // 2. 3-Second Continuous Panic Squeeze (Personal Security SOS)
            else if (!s_panic_handled && held >= 3000) {
                s_panic_handled = true;
                s_hold_handled = true;
                s_tap_count = 0;
                evt = TOUCH_EVT_PANIC_HOLD;
            }
        }
    }
    // Falling edge: touch released
    else if (!s_stable_pressed && s_prev_stable) {
        uint32_t held = now_ms - s_press_start_ms;
        if (s_panic_handled) {
            s_panic_handled = false;
        } else if (s_hold_handled) {
            s_hold_handled = false;
        } else if (held >= TOUCH_LONG_MOOD_MS && held < 3000) {
            // Normal press & hold between 800ms and 3000ms: cycle everyday page on release
            s_tap_count = 0;
            evt = TOUCH_EVT_HOLD_MOOD;
        } else if (modal_ota_confirm) {
            if (held <= OTA_CANCEL_MAX_MS) {
                s_tap_count = 0;
                evt = TOUCH_EVT_OTA_CANCEL;
            }
        } else if (held < TOUCH_LONG_MOOD_MS) {
            if (s_tap_count == 0 || (now_ms - s_first_tap_ms) > TOUCH_QUAD_WINDOW_MS) {
                s_tap_count = 1;
                s_first_tap_ms = now_ms;
            } else {
                s_tap_count++;
            }
            s_last_tap_ms = now_ms;

            if (s_tap_count >= 4 && (now_ms - s_first_tap_ms) <= TOUCH_QUAD_WINDOW_MS) {
                s_tap_count = 0;
                evt = TOUCH_EVT_QUAD_TAP_REPAIR;
            }
        }
    }

    s_prev_stable = s_stable_pressed;

    if (evt != TOUCH_EVT_NONE) {
        return evt;
    }

    // Resolve pending 1x / 2x / 3x taps in normal mode
    if (!modal_ota_confirm && !s_stable_pressed && s_tap_count > 0) {
        uint32_t resolve_wait = (s_tap_count == 3) ? 430 : TAP_RESOLVE_MS;
        if ((now_ms - s_last_tap_ms) >= resolve_wait) {
            if (s_tap_count == 1) {
                evt = TOUCH_EVT_TAP;
            } else if (s_tap_count == 2) {
                evt = TOUCH_EVT_DOUBLE_TAP;
            } else if (s_tap_count == 3) {
                evt = TOUCH_EVT_TRIPLE_TAP;
            }
            s_tap_count = 0;
        }
    } else if (modal_ota_confirm) {
        s_tap_count = 0;
    }

    return evt;
}

} // namespace lilbean
