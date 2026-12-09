#include "audio/mic_inmp441.h"
#include "board_config.h"
#include <Arduino.h>
#include <math.h>
#include "driver/i2s_std.h"

namespace lilbean {

static i2s_chan_handle_t s_rx_handle = nullptr;
static bool s_mic_ready = false;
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

static constexpr size_t SAMPLE_COUNT = 128;
static int32_t s_raw_samples[SAMPLE_COUNT];

bool mic_init() {
    i2s_chan_config_t chan_cfg = I2S_CHANNEL_DEFAULT_CONFIG(I2S_NUM_AUTO, I2S_ROLE_MASTER);
    chan_cfg.dma_desc_num = 4;
    chan_cfg.dma_frame_num = SAMPLE_COUNT;

    esp_err_t err = i2s_new_channel(&chan_cfg, nullptr, &s_rx_handle);
    if (err != ESP_OK) {
        log_e("[MIC] Failed to allocate I2S channel: %d", err);
        s_mic_ready = false;
        return false;
    }

    i2s_std_config_t std_cfg = {
        .clk_cfg = I2S_STD_CLK_DEFAULT_CONFIG(16000),
        .slot_cfg = I2S_STD_PHILIP_SLOT_DEFAULT_CONFIG(I2S_DATA_BIT_WIDTH_32BIT, I2S_SLOT_MODE_MONO),
        .gpio_cfg = {
            .mclk = I2S_GPIO_UNUSED,
            .bclk = static_cast<gpio_num_t>(PIN_I2S_SCK),
            .ws   = static_cast<gpio_num_t>(PIN_I2S_WS),
            .dout = I2S_GPIO_UNUSED,
            .din  = static_cast<gpio_num_t>(PIN_I2S_SD),
            .invert_flags = {
                .mclk_inv = false,
                .bclk_inv = false,
                .ws_inv   = false,
            },
        },
    };
    std_cfg.slot_cfg.slot_mask = I2S_STD_SLOT_LEFT;

    err = i2s_channel_init_std_mode(s_rx_handle, &std_cfg);
    if (err != ESP_OK) {
        log_e("[MIC] Failed to init I2S std mode: %d", err);
        i2s_del_channel(s_rx_handle);
        s_rx_handle = nullptr;
        s_mic_ready = false;
        return false;
    }

    err = i2s_channel_enable(s_rx_handle);
    if (err != ESP_OK) {
        log_e("[MIC] Failed to enable I2S channel: %d", err);
        i2s_del_channel(s_rx_handle);
        s_rx_handle = nullptr;
        s_mic_ready = false;
        return false;
    }

    s_mic_ready = true;
    log_i("[MIC] INMP441 I2S Mic initialized on SCK=%d, WS=%d, SD=%d @ 16kHz OK",
          PIN_I2S_SCK, PIN_I2S_WS, PIN_I2S_SD);
    return true;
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

    size_t samples_read = bytes_read / sizeof(int32_t);
    int64_t sum_sq = 0;
    int32_t peak = 0;

    for (size_t i = 0; i < samples_read; i++) {
        // INMP441 is 24-bit aligned in upper bits of 32-bit slot
        int32_t s = s_raw_samples[i] >> 14; // scale to ~16-bit range
        int32_t abs_s = (s < 0) ? -s : s;
        if (abs_s > peak) {
            peak = abs_s;
        }
        sum_sq += static_cast<int64_t>(s) * s;
    }

    uint32_t rms = static_cast<uint32_t>(sqrt(static_cast<double>(sum_sq) / samples_read));
    s_last_rms = rms;
    s_last_peak = peak;

    // Thresholds:
    // Normal ambient room noise: ~50 - 300
    // Voice / Speaking near mic: ~600 - 2500
    // Blowing directly on mic / Loud noise: ~3500+
    if (rms > 600) {
        s_sound_detected = true;
    }
    if (rms > 3500 && peak > 12000) {
        s_blow_detected = true;
    }

    // Acoustic Distress Detection:
    // 1. Continuous scream (> 1.0 second with RMS > 2800)
    // 2. Urgent double shout ("Help! Help!" / "বাঁচাও! বাঁচাও!"): two spikes within 1.8s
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
                log_w("[MIC] Urgent double-shout distress detected ('Help / বাঁচাও')!");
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
