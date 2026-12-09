#pragma once
#include <stdbool.h>
#include <stdint.h>

namespace lilbean {

bool mic_init();
void mic_poll(uint32_t now_ms);

bool mic_is_ready();
uint32_t mic_get_last_rms();
uint32_t mic_get_last_peak();

// Returns true if audio RMS exceeds ambient threshold (speaking / loud noise)
bool mic_consume_sound_detected();

// Returns true if sustained low-frequency turbulence is detected (blowing on mic)
bool mic_consume_blow_detected();

// Returns true if high-amplitude scream or urgent double-shout distress is detected
bool mic_consume_distress_detected();

} // namespace lilbean
