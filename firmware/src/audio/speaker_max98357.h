#pragma once
#include <stdbool.h>
#include <stdint.h>

namespace lilbean {

enum SpeakerCue : uint8_t {
    SPEAKER_CUE_NONE       = 0,
    SPEAKER_CUE_BOOT       = 1, // Warm ascending Tatai welcome chime
    SPEAKER_CUE_TAP        = 2, // Tactile Pookie micro-chirp
    SPEAKER_CUE_HEARTBEAT  = 3, // Dual warm love-note arpeggio
    SPEAKER_CUE_SPARKLE    = 4, // Breath-pet / clap happy trill
    SPEAKER_CUE_FIND_PING  = 5, // Loud audible Find-My-Bean beacon melody
    SPEAKER_CUE_LOW_BAT    = 6, // Soft descending battery reminder
    SPEAKER_CUE_SOS_SIREN  = 7, // Urgent acoustic SOS alert tone
};

// Trigger a non-blocking synthesized audio cue on the MAX98357A + 1.5W 8 Ohm speaker
void speaker_play(SpeakerCue cue);

// Service non-blocking DMA audio synthesis (called from main loop)
void speaker_poll(uint32_t now_ms);

bool speaker_is_ready();

} // namespace lilbean
