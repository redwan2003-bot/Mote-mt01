#include "hil_sim.h"
#include <Arduino.h>
#include <ArduinoJson.h>

static char s_rx_buf[256];
static size_t s_rx_len = 0;
static uint32_t s_last_telem_ms = 0;

void hil_sim_init() {
  s_rx_len = 0;
  s_last_telem_ms = 0;
}

void hil_sim_emit_haptic(uint16_t ms) {
  Serial.printf("{\"type\":\"haptic\",\"ms\":%u}\n", ms);
}

void hil_sim_emit_audio(const char* event_name, uint16_t hz, uint16_t ms) {
  Serial.printf("{\"type\":\"audio\",\"event\":\"%s\",\"hz\":%u,\"ms\":%u}\n",
                event_name ? event_name : "chirp", hz, ms);
}

void hil_sim_emit_frame(uint8_t mood_id, uint8_t pitch, uint8_t cols, uint8_t rows, const uint8_t* bitmask, uint16_t len) {
  // Stream compact hex/mood state so WebSerial renders the exact firmware output
  Serial.printf("{\"type\":\"frame\",\"mood\":%u,\"pitch\":%u,\"cols\":%u,\"rows\":%u,\"bytes\":%u}\n",
                mood_id, pitch, cols, rows, len);
}

static void handle_rx_line(const char* line, MoteRitualState* st, uint32_t now_ms) {
  JsonDocument doc;
  if (deserializeJson(doc, line) != DeserializationError::Ok) return;
  const char* cmd = doc["cmd"] | "";
  if (strcmp(cmd, "ritual") == 0) {
    uint8_t trig = doc["trigger"] | 0;
    mote_rituals_trigger(st, static_cast<MoteRitualTrigger>(trig), now_ms);
    hil_sim_emit_haptic(trig == RITUAL_SERVER_ALERT ? 60 : 25);
    hil_sim_emit_audio("chirp", trig == RITUAL_SERVER_ALERT ? 440 : 880, 50);
    Serial.printf("{\"type\":\"mood\",\"mood\":%u}\n", st->current_mood);
  } else if (strcmp(cmd, "ping") == 0) {
    Serial.println("{\"type\":\"pong\",\"device\":\"MOTE-MT01-ESP32S3\"}");
  }
}

void hil_sim_poll(MoteRitualState* st, uint32_t now_ms) {
  while (Serial.available() > 0) {
    char c = static_cast<char>(Serial.read());
    if (c == '\n' || c == '\r') {
      if (s_rx_len > 0) {
        s_rx_buf[s_rx_len] = '\0';
        handle_rx_line(s_rx_buf, st, now_ms);
        s_rx_len = 0;
      }
    } else if (s_rx_len + 1 < sizeof(s_rx_buf)) {
      s_rx_buf[s_rx_len++] = c;
    }
  }

  if (now_ms - s_last_telem_ms >= 2000u) {
    s_last_telem_ms = now_ms;
    Serial.printf("{\"type\":\"telemetry\",\"mood\":%u,\"heap\":%u,\"uptime_ms\":%lu}\n",
                  st ? st->current_mood : 0,
                  ESP.getFreeHeap(),
                  static_cast<unsigned long>(now_ms));
  }
}
