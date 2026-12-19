#pragma once
#include <stdint.h>
#include "input/mote_rituals.h"

// Hardware-in-the-Loop (HIL) USB-Serial Simulator Bridge (115200 baud)
// Streams live ESP32-S3 display/haptic/audio/telemetry state to laptop
// and injects virtual sensor events (TTP223, HLK-ZW111, MPU6050, INMP441, TP4056).

void hil_sim_init();
void hil_sim_poll(MoteRitualState* st, uint32_t now_ms);
void hil_sim_emit_haptic(uint16_t ms);
void hil_sim_emit_audio(const char* event_name, uint16_t hz, uint16_t ms);
void hil_sim_emit_frame(uint8_t mood_id, uint8_t pitch, uint8_t cols, uint8_t rows, const uint8_t* bitmask, uint16_t len);
