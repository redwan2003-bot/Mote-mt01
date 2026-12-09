#include "input/haptic_motor.h"
#include "board_config.h"
#include <Arduino.h>

namespace lilbean {

struct HapticStep {
    uint16_t dur_ms;
    uint8_t  duty; // 0..255
};

static const HapticStep PAT_TAP[]       = { {28, 220}, {0, 0} };
static const HapticStep PAT_HEARTBEAT[] = { {65, 235}, {75, 0}, {95, 255}, {0, 0} };
static const HapticStep PAT_COMBO[]     = { {40, 190}, {45, 0}, {40, 210}, {45, 0}, {55, 240}, {0, 0} };
static const HapticStep PAT_ALERT[]     = { {180, 255}, {90, 0}, {180, 255}, {0, 0} };

static const HapticStep* s_active_pat = nullptr;
static uint8_t           s_step_idx   = 0;
static uint32_t          s_step_end   = 0;

void haptic_init() {
    pinMode(PIN_HAPTIC_MOTOR, OUTPUT);
    digitalWrite(PIN_HAPTIC_MOTOR, LOW);
    ledcAttach(PIN_HAPTIC_MOTOR, 1000, 8);
    ledcWrite(PIN_HAPTIC_MOTOR, 0);
}

void haptic_trigger(HapticPattern pattern) {
    switch (pattern) {
        case HAPTIC_HEARTBEAT: s_active_pat = PAT_HEARTBEAT; break;
        case HAPTIC_COMBO:     s_active_pat = PAT_COMBO;     break;
        case HAPTIC_ALERT:     s_active_pat = PAT_ALERT;     break;
        case HAPTIC_TAP:
        default:               s_active_pat = PAT_TAP;       break;
    }
    s_step_idx = 0;
    s_step_end = millis() + s_active_pat[0].dur_ms;
    ledcWrite(PIN_HAPTIC_MOTOR, s_active_pat[0].duty);
}

void haptic_poll(uint32_t now_ms) {
    if (!s_active_pat) return;
    if (static_cast<int32_t>(now_ms - s_step_end) < 0) return;

    s_step_idx++;
    if (s_active_pat[s_step_idx].dur_ms == 0) {
        s_active_pat = nullptr;
        ledcWrite(PIN_HAPTIC_MOTOR, 0);
        return;
    }
    s_step_end = now_ms + s_active_pat[s_step_idx].dur_ms;
    ledcWrite(PIN_HAPTIC_MOTOR, s_active_pat[s_step_idx].duty);
}

} // namespace lilbean
