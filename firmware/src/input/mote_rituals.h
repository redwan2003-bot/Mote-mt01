#pragma once
#include <stdint.h>
#include <stddef.h>

enum MoteRitualTrigger : uint8_t {
  RITUAL_IDLE = 0,
  RITUAL_TAP_SCREEN,
  RITUAL_TAP_RHYTHM,
  RITUAL_FP_45DEG,
  RITUAL_SPARK_DISH_HOLD,
  RITUAL_IMU_SHAKE,
  RITUAL_PICK_UP,
  RITUAL_PET,
  RITUAL_IMU_TILT,
  RITUAL_SLIDE_SWITCH,
  RITUAL_VOICE_PTT,
  RITUAL_SERVER_ALERT,
  RITUAL_PC_TELEMETRY
};

struct MoteRitualState {
  uint8_t current_mood;
  uint32_t last_trigger_ms;
  uint32_t haptic_until_ms;
};

void mote_rituals_init(MoteRitualState* st);
void mote_rituals_trigger(MoteRitualState* st, MoteRitualTrigger trig, uint32_t now_ms);
void mote_rituals_poll(MoteRitualState* st, uint32_t now_ms);
bool mote_pack_save_atomic(const uint8_t* data, size_t len, uint32_t expected_crc32);
