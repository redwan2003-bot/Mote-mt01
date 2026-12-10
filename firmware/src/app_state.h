#pragma once
#include <stdbool.h>
#include <stdint.h>
#include "protocol.h"
#include "input/touch_input.h"
#include "display/display_ui.h"

namespace lilbean {

void app_state_init(bool boot_repair_requested);
void app_state_poll(uint32_t now_ms);
void app_state_handle_touch(TouchEvent evt, uint32_t now_ms);

// BLE -> app_state callbacks (thread-safe)
void app_state_open_pairing_window(uint32_t duration_ms);
bool app_state_is_pairing_window_open();
void app_state_on_passkey_display(uint32_t passkey);
void app_state_on_owner_authenticated(bool is_new_bond);
void app_state_on_owner_disconnected();
void app_state_on_auth_failed();

void app_state_on_heartbeat_ack(int64_t epoch_sec, int16_t tz_offset_min);
bool app_state_on_set_mood(uint8_t expr_id, bool live_only = false);
bool app_state_on_set_shader(uint8_t shader_mode, bool live_only = false);
bool app_state_on_set_pack(uint8_t pack_id);
bool app_state_on_set_combo(uint8_t slot, const GotchaCombo& combo, uint8_t flags);
bool app_state_on_set_finder_phone(const char* phone);
void app_state_on_ping_find();
void app_state_on_unpair_owner();

// Hardware event-driven Gotcha reactions (#2)
void app_state_on_mic_clap(uint32_t now_ms);
void app_state_on_motion_shake(uint32_t now_ms);
void app_state_on_motion_nudge(uint32_t now_ms);
void app_state_on_motion_upside_down(uint32_t now_ms);

// Gotcha telemetry getters for CHAR_STATUS v2
uint8_t app_state_get_active_expression();
uint8_t app_state_get_shader_mode();
uint8_t app_state_get_pack_id();

// On-Demand Server Tracker Mode
void app_state_on_set_server_monitor(bool enable);

// New interactive features (Options 1, 5, 6, 7)
void app_state_on_incoming_heartbeat();
void app_state_on_toggle_nightlight(bool enable);
bool app_state_on_set_love_note(uint8_t note_idx, const char* note_text);
bool app_state_on_set_decision_choices(uint8_t count, const char choices[8][16]);

// Status & UI snapshot
DeviceMode    app_state_get_device_mode();
LinkAuthState app_state_get_link_auth_state();
void          app_state_fill_ui_state(uint32_t now_ms, UiRenderState* out);

// Ambient Sleep & Wake Engine
bool          app_state_is_ambient_sleep();
void          app_state_wake_up(uint32_t now_ms);
void          app_state_set_ambient_sleep(bool sleep);
void          app_state_set_page(EverydayPage page);

// Personal Security SOS Mode
void          app_state_trigger_sos(uint8_t trigger_type);
bool          app_state_is_sos_active();
uint8_t       app_state_get_sos_trigger_type();
void          app_state_cancel_sos();

// Feature Toggles (Enable / Disable)
void          app_state_set_feature_flags(uint16_t flags);
bool          app_state_is_feature_enabled(uint16_t flag);

} // namespace lilbean
