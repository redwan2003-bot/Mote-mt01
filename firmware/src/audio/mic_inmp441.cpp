#include "audio/mic_inmp441.h"
#include "audio/speaker_max98357.h"
#include "board_config.h"
#include <Arduino.h>
#include <math.h>
#include <string.h>
#include "driver/i2s_std.h"

namespace lilbean {

static constexpr uint32_t AUDIO_SAMPLE_RATE = 16000;
static constexpr size_t   SAMPLE_COUNT      = 128;

static i2s_chan_handle_t s_tx_handle = nullptr;
static i2s_chan_handle_t s_rx_handle = nullptr;
static bool s_mic_ready = false;
static bool s_spk_ready = false;

static uint32_t s_last_rms = 0;
static uint32_t s_last_peak = 0;
static bool s_sound_detected = false;
static bool s_blow_detected = false;
static bool s_distress_detected = false;
static uint32_t s_high_rms_start_ms = 0;
static uint32_t s_last_shout_ms = 0;
static uint8_t  s_shout_count = 0;
static uint32_t s_last_poll_ms = 0;
static uint32_t s_last_log_ms = 0;

static int32_t s_raw_samples[SAMPLE_COUNT];

// ============================================================================
// Non-Blocking Polyphonic Chime Synthesizer (MAX98357A + 24x15mm 1.5W Speaker)
// ============================================================================
struct ToneNote {
    uint16_t freq_hz;  // 0 = rest/silence
    uint16_t dur_ms;
    uint16_t amp;      // 0..16000 peak amplitude (safe for 1.5W 8 Ohm cavity speaker)
};

static const ToneNote CUE_BOOT_NOTES[] = {
    {523, 75, 8500}, {659, 75, 9200}, {784, 85, 9800}, {1047, 150, 10500}, {0, 0, 0}
};
static const ToneNote CUE_TAP_NOTES[] = {
    {1175, 26, 7200}, {1568, 32, 7800}, {0, 0, 0}
};
static const ToneNote CUE_HEARTBEAT_NOTES[] = {
    {659, 70, 9500}, {880, 70, 10200}, {0, 45, 0}, {784, 70, 9800}, {1047, 130, 11000}, {0, 0, 0}
};
static const ToneNote CUE_SPARKLE_NOTES[] = {
    {988, 45, 8500}, {1319, 45, 9000}, {1568, 55, 9500}, {1976, 85, 9800}, {0, 0, 0}
};
static const ToneNote CUE_FIND_NOTES[] = {
    {1319, 110, 13500}, {1760, 110, 14000}, {0, 55, 0},
    {1319, 110, 13500}, {1760, 110, 14000}, {2093, 170, 14500}, {0, 0, 0}
};
static const ToneNote CUE_LOW_BAT_NOTES[] = {
    {784, 95, 8500}, {659, 95, 8000}, {523, 150, 7500}, {0, 0, 0}
};
static const ToneNote CUE_SOS_NOTES[] = {
    {1760, 140, 15000}, {1175, 140, 15000}, {1760, 140, 15000}, {1175, 160, 15000}, {0, 0, 0}
};

static const ToneNote* s_active_cue       = nullptr;
static uint8_t         s_note_idx         = 0;
static uint32_t        s_note_rem_samples = 0;
static uint32_t        s_note_tot_samples = 1;
static float           s_phase            = 0.0f;
static uint32_t        s_spk_mute_mic_until_ms = 0;
static int32_t         s_tx_buf[SAMPLE_COUNT];

bool mic_init() {
    i2s_chan_config_t chan_cfg = I2S_CHANNEL_DEFAULT_CONFIG(I2S_NUM_0, I2S_ROLE_MASTER);
    chan_cfg.dma_desc_num = 6;
    chan_cfg.dma_frame_num = SAMPLE_COUNT;
    chan_cfg.auto_clear = true; // Automatically output silence on TX DMA underrun!

    // Allocate full-duplex TX (MAX98357A speaker) + RX (INMP441 mic) on shared I2S0 clocks
    esp_err_t err = i2s_new_channel(&chan_cfg, &s_tx_handle, &s_rx_handle);
    if (err != ESP_OK) {
        log_e("[AUDIO] Full-duplex I2S alloc failed (%d), falling back to RX-only", err);
        s_tx_handle = nullptr;
        err = i2s_new_channel(&chan_cfg, nullptr, &s_rx_handle);
        if (err != ESP_OK) {
            s_mic_ready = false;
            s_spk_ready = false;
            return false;
        }
    }

    i2s_std_config_t std_cfg = {
        .clk_cfg = I2S_STD_CLK_DEFAULT_CONFIG(AUDIO_SAMPLE_RATE),
        .slot_cfg = I2S_STD_PHILIP_SLOT_DEFAULT_CONFIG(I2S_DATA_BIT_WIDTH_32BIT, I2S_SLOT_MODE_MONO),
        .gpio_cfg = {
            .mclk = I2S_GPIO_UNUSED,
            .bclk = static_cast<gpio_num_t>(PIN_I2S_SCK),
            .ws   = static_cast<gpio_num_t>(PIN_I2S_WS),
            .dout = (s_tx_handle != nullptr) ? static_cast<gpio_num_t>(PIN_I2S_DOUT) : I2S_GPIO_UNUSED,
            .din  = static_cast<gpio_num_t>(PIN_I2S_SD),
            .invert_flags = {
                .mclk_inv = false,
                .bclk_inv = false,
                .ws_inv   = false,
            },
        },
    };
    std_cfg.slot_cfg.slot_mask = I2S_STD_SLOT_LEFT;

    if (s_tx_handle != nullptr) {
        if (i2s_channel_init_std_mode(s_tx_handle, &std_cfg) == ESP_OK &&
            i2s_channel_enable(s_tx_handle) == ESP_OK) {
            s_spk_ready = true;
            log_i("[SPK] MAX98357A I2S Amp initialized on BCLK=%d, LRC=%d, DIN=%d @ 16kHz OK",
                  PIN_I2S_SCK, PIN_I2S_WS, PIN_I2S_DOUT);
        } else {
            log_w("[SPK] MAX98357A TX init failed; continuing without speaker");
            s_spk_ready = false;
        }
    }

    err = i2s_channel_init_std_mode(s_rx_handle, &std_cfg);
    if (err != ESP_OK || i2s_channel_enable(s_rx_handle) != ESP_OK) {
        log_e("[MIC] Failed to init/enable INMP441 RX channel: %d", err);
        s_mic_ready = false;
        return s_spk_ready;
    }

    s_mic_ready = true;
    log_i("[MIC] INMP441 I2S Mic initialized on SCK=%d, WS=%d, SD=%d @ 16kHz OK",
          PIN_I2S_SCK, PIN_I2S_WS, PIN_I2S_SD);
    return true;
}

bool speaker_is_ready() {
    return s_spk_ready;
}

void speaker_play(SpeakerCue cue) {
    if (!s_spk_ready || !s_tx_handle || cue == SPEAKER_CUE_NONE) {
        return;
    }
    const ToneNote* notes = nullptr;
    switch (cue) {
        case SPEAKER_CUE_BOOT:      notes = CUE_BOOT_NOTES;      break;
        case SPEAKER_CUE_TAP:       notes = CUE_TAP_NOTES;       break;
        case SPEAKER_CUE_HEARTBEAT: notes = CUE_HEARTBEAT_NOTES; break;
        case SPEAKER_CUE_SPARKLE:   notes = CUE_SPARKLE_NOTES;   break;
        case SPEAKER_CUE_FIND_PING: notes = CUE_FIND_NOTES;      break;
        case SPEAKER_CUE_LOW_BAT:   notes = CUE_LOW_BAT_NOTES;   break;
        case SPEAKER_CUE_SOS_SIREN: notes = CUE_SOS_NOTES;       break;
        default: return;
    }
    s_active_cue = notes;
    s_note_idx = 0;
    s_phase = 0.0f;
    s_note_tot_samples = (static_cast<uint32_t>(notes[0].dur_ms) * AUDIO_SAMPLE_RATE) / 1000;
    if (s_note_tot_samples == 0) s_note_tot_samples = 1;
    s_note_rem_samples = s_note_tot_samples;
    s_spk_mute_mic_until_ms = millis() + 250;
}

void speaker_poll(uint32_t now_ms) {
    if (!s_spk_ready || !s_tx_handle || !s_active_cue) {
        return;
    }

    // Push up to 3 chunks (24 ms of audio) per main loop iteration without blocking UI
    for (int chunk = 0; chunk < 3 && s_active_cue != nullptr; ++chunk) {
        for (size_t i = 0; i < SAMPLE_COUNT; ++i) {
            if (!s_active_cue) {
                s_tx_buf[i] = 0;
                continue;
            }
            const ToneNote& n = s_active_cue[s_note_idx];
            int32_t sample16 = 0;
            if (n.freq_hz > 0 && s_note_rem_samples > 0) {
                // Soft attack/decay envelope to avoid speaker clicks/pops
                float env = 1.0f;
                uint32_t elapsed = s_note_tot_samples - s_note_rem_samples;
                const uint32_t fade_len = 80; // 5 ms smooth ramp
                if (elapsed < fade_len) {
                    env = static_cast<float>(elapsed) / static_cast<float>(fade_len);
                } else if (s_note_rem_samples < fade_len) {
                    env = static_cast<float>(s_note_rem_samples) / static_cast<float>(fade_len);
                }
                // Warm fundamental + gentle 2nd harmonic chime timbre
                float w = sinf(s_phase) + 0.22f * sinf(s_phase * 2.0f);
                sample16 = static_cast<int32_t>(w * static_cast<float>(n.amp) * env);
                s_phase += (2.0f * 3.14159265f * static_cast<float>(n.freq_hz)) / static_cast<float>(AUDIO_SAMPLE_RATE);
                if (s_phase >= 6.2831853f) s_phase -= 6.2831853f;
            }
            // Align 16-bit PCM into upper bits of 32-bit Philips I2S slot for MAX98357A
            s_tx_buf[i] = (sample16 << 16);

            if (s_note_rem_samples > 0) {
                s_note_rem_samples--;
            }
            if (s_note_rem_samples == 0) {
                s_note_idx++;
                if (s_active_cue[s_note_idx].dur_ms == 0) {
                    s_active_cue = nullptr;
                } else {
                    s_note_tot_samples = (static_cast<uint32_t>(s_active_cue[s_note_idx].dur_ms) * AUDIO_SAMPLE_RATE) / 1000;
                    if (s_note_tot_samples == 0) s_note_tot_samples = 1;
                    s_note_rem_samples = s_note_tot_samples;
                }
            }
        }

        size_t written = 0;
        esp_err_t werr = i2s_channel_write(s_tx_handle, s_tx_buf, sizeof(s_tx_buf), &written, pdMS_TO_TICKS(2));
        s_spk_mute_mic_until_ms = now_ms + 120;
        if (werr != ESP_OK || written < sizeof(s_tx_buf)) {
            break; // DMA TX ring is topped up for now
        }
    }
}

void mic_poll(uint32_t now_ms) {
    if (!s_mic_ready || !s_rx_handle) {
        return;
    }
    if (now_ms - s_last_poll_ms < 50) {
        return;
    }
    s_last_poll_ms = now_ms;

    size_t bytes_read = 0;
    esp_err_t err = i2s_channel_read(s_rx_handle, s_raw_samples, sizeof(s_raw_samples), &bytes_read, pdMS_TO_TICKS(10));
    if (err != ESP_OK || bytes_read == 0) {
        return;
    }

    // Suppress self-triggering while speaker chime is actively ringing
    if (s_active_cue != nullptr || static_cast<int32_t>(s_spk_mute_mic_until_ms - now_ms) > 0) {
        return;
    }

    size_t samples_read = bytes_read / sizeof(int32_t);
    int64_t sum_sq = 0;
    int32_t peak = 0;

    for (size_t i = 0; i < samples_read; i++) {
        int32_t s = s_raw_samples[i] >> 14;
        int32_t abs_s = (s < 0) ? -s : s;
        if (abs_s > peak) {
            peak = abs_s;
        }
        sum_sq += static_cast<int64_t>(s) * s;
    }

    uint32_t rms = static_cast<uint32_t>(sqrt(static_cast<double>(sum_sq) / samples_read));
    s_last_rms = rms;
    s_last_peak = peak;

    if (rms > 600) {
        s_sound_detected = true;
    }
    if (rms > 3500 && peak > 12000) {
        s_blow_detected = true;
    }

    if (rms > 2800 && peak > 8000) {
        if (s_high_rms_start_ms == 0) {
            s_high_rms_start_ms = now_ms;
        } else if (now_ms - s_high_rms_start_ms >= 1000) {
            s_distress_detected = true;
            s_high_rms_start_ms = 0;
            log_w("[MIC] Sustained acoustic distress scream detected!");
        }

        if (now_ms - s_last_shout_ms >= 300 && now_ms - s_last_shout_ms <= 1800) {
            s_shout_count++;
            if (s_shout_count >= 2) {
                s_distress_detected = true;
                s_shout_count = 0;
                log_w("[MIC] Urgent double-shout distress detected!");
            }
            s_last_shout_ms = now_ms;
        } else if (now_ms - s_last_shout_ms > 1800) {
            s_shout_count = 1;
            s_last_shout_ms = now_ms;
        }
    } else if (rms < 2000) {
        s_high_rms_start_ms = 0;
    }

    if (now_ms - s_last_log_ms >= 2000) {
        s_last_log_ms = now_ms;
        const char* state = (rms > 3500) ? "BLOW/LOUD" : (rms > 600 ? "VOICE" : "QUIET");
        log_i("[MIC] RMS=%lu | Peak=%lu | %s", (unsigned long)rms, (unsigned long)peak, state);
    }
}

bool mic_is_ready() {
    return s_mic_ready;
}

uint32_t mic_get_last_rms() {
    return s_last_rms;
}

uint32_t mic_get_last_peak() {
    return s_last_peak;
}

bool mic_consume_sound_detected() {
    if (s_sound_detected) {
        s_sound_detected = false;
        return true;
    }
    return false;
}

bool mic_consume_blow_detected() {
    if (s_blow_detected) {
        s_blow_detected = false;
        return true;
    }
    return false;
}

bool mic_consume_distress_detected() {
    if (s_distress_detected) {
        s_distress_detected = false;
        return true;
    }
    return false;
}

} // namespace lilbean
