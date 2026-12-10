#pragma once
#include <stdbool.h>
#include <stdint.h>
#include "protocol.h"

namespace lilbean {

enum EverydayPage : uint8_t {
    PAGE_FACE     = 0,
    PAGE_NOTE     = 1,
    PAGE_DECISION = 2,
    PAGE_CLOCK    = 3,
    PAGE_STATUS   = 4,
    PAGE_SERVER   = 5,
    PAGE_LOVE_ANIM = 6,
    PAGE_COUNT    = 7,
};

struct UiRenderState {
    DeviceMode    device_mode;
    EverydayPage  page;
    uint8_t       mood;
    BatteryState  battery_state;
    uint16_t      battery_mv;
    bool          owner_bonded;
    bool          owner_connected;
    bool          owner_authenticated;
    bool          pairing_window_open;
    uint32_t      pairing_remaining_ms;
    bool          passkey_active;
    uint32_t      passkey;
    bool          pair_success_active;
    bool          ping_active;
    bool          heartbeat_active;
    bool          heartbeat_return_active;
    bool          nightlight_active;
    uint8_t       nightlight_seconds_left;
    uint8_t       affection_level;
    bool          is_neglected;
    bool          is_pet_reacting;
    uint8_t       note_idx;
    uint8_t       note_total;
    const char*   current_note;
    uint8_t       decision_count;
    const char*   current_decision;
    bool          decision_spinning;
    bool          clock_synced;
    int64_t       epoch_sec;
    int16_t       tz_offset_min;
    uint32_t      uptime_sec;
    uint8_t       active_ota_slot;
    const char*   ble_name;
    const char*   finder_phone;
    uint32_t      ota_target_version;
    uint32_t      ota_confirm_remaining_ms;
    uint32_t      ota_rx_bytes;
    uint32_t      ota_total_bytes;
    uint8_t       ota_error_code;
    bool          ota_error_banner_active;
    bool          is_ambient_sleep;
    bool          sos_active;
    uint8_t       sos_trigger_type;
    uint8_t       effective_shader;
    int8_t        gaze_x;
    int8_t        gaze_y;
    bool          combo_playing;
    uint8_t       server_subpage; // 0=Overview, 1=Graph, 2=GPU/Docker, 3=Web
    uint16_t      mic_rms;        // Real-time INMP441 RMS for voice-reactive bounce
};

bool display_init(bool high_brightness);
void display_set_brightness(bool high_brightness);
bool display_is_i2c_ok();

// Cold boot reveal frame renderer: progress_ms from 0..2600ms
void display_render_boot_frame(uint32_t elapsed_ms);

// Main UI renderer (called at ~30fps or on modal updates)
void display_render(uint32_t now_ms, const UiRenderState& state);

// Helper to compute Finder line width via U8g2 (for runtime sanity checks)
uint16_t display_measure_finder_line2_width(const char* text);

} // namespace lilbean
