#include "mote_rituals.h"
#include <LittleFS.h>

static uint32_t mote_crc32(const uint8_t* data, size_t len) {
  uint32_t crc = 0xFFFFFFFFu;
  for (size_t i = 0; i < len; i++) {
    crc ^= data[i];
    for (int k = 0; k < 8; k++) {
      crc = (crc >> 1) ^ ((crc & 1u) ? 0xEDB88320u : 0u);
    }
  }
  return crc ^ 0xFFFFFFFFu;
}

void mote_rituals_init(MoteRitualState* st) {
  st->current_mood = 0;
  st->last_trigger_ms = 0;
  st->haptic_until_ms = 0;
}

void mote_rituals_trigger(MoteRitualState* st, MoteRitualTrigger trig, uint32_t now_ms) {
  st->last_trigger_ms = now_ms;
  st->current_mood = static_cast<uint8_t>(trig);
  st->haptic_until_ms = now_ms + (trig == RITUAL_SERVER_ALERT ? 60u : 25u);
}

void mote_rituals_poll(MoteRitualState* st, uint32_t now_ms) {
  // Autonomous idle -> bored/sleepy progression without any delay()
  if (st->current_mood != 0 && (now_ms - st->last_trigger_ms) > 45000u) {
    st->current_mood = 0;
  }
}

bool mote_pack_save_atomic(const uint8_t* data, size_t len, uint32_t expected_crc32) {
  if (!data || len == 0 || len > 65536u) return false;
  if (mote_crc32(data, len) != expected_crc32) return false;
  File f = LittleFS.open("/mote_pack.tmp", "w");
  if (!f) return false;
  size_t written = f.write(data, len);
  f.close();
  if (written != len) {
    LittleFS.remove("/mote_pack.tmp");
    return false;
  }
  LittleFS.remove("/mote_pack.json");
  return LittleFS.rename("/mote_pack.tmp", "/mote_pack.json");
}
