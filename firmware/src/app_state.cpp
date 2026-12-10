#include "app_state.h"
#include "board_config.h"
#include "storage/nvs_store.h"
#include "battery/battery_monitor.h"
#include "ota/ota_manager.h"
#include "ble/ble_service.h"
#include "input/mpu6050_motion.h"
#include "input/haptic_motor.h"
#include "audio/mic_inmp441.h"
#include "audio/speaker_max98357.h"
#include "net/server_monitor.h"
#include "display/love_me_not_anim.h"

#include <Arduino.h>
#include <freertos/FreeRTOS.h>
#include <freertos/semphr.h>
#include <string.h>

namespace lilbean {

static SemaphoreHandle_t s_state_mutex = nullptr;

static inline void lock_state() {
    if (!s_state_mutex) {
        s_state_mutex = xSemaphoreCreateMutex();
    }
    if (s_state_mutex) {
        xSemaphoreTake(s_state_mutex, portMAX_DELAY);
    }
}

static inline void unlock_state() {
    if (s_state_mutex) {
        xSemaphoreGive(s_state_mutex);
    }
}

static EverydayPage s_page = PAGE_FACE;
static uint8_t      s_server_subpage = 0;
static uint8_t      s_mood = EXPR_GOTCHA_ZERO;
static uint8_t      s_shader_mode = SHADER_NONE;
static uint8_t      s_pack_id = PACK_ALL;
static bool         s_high_brightness = true;
static uint16_t     s_feature_flags = FEAT_FLAGS_ALL_ENABLED;

// #1 Curated Personality Packs
static const uint8_t PACK_POOKIE_LIST[] = {
    EXPR_AWAKE, EXPR_HAPPY, EXPR_WINK, EXPR_STAR_EYES, EXPR_SPARKLE_PUPIL, EXPR_SLEEPY
};
static const uint8_t PACK_CYBER_LIST[] = {
    EXPR_GOTCHA_ZERO, EXPR_WINGED_MECHA, EXPR_CYBER_SHADES, EXPR_MECHA_TRIANGLES, EXPR_ROBO_SLITS, EXPR_HYPNOTIC_RINGS
};
static const uint8_t PACK_MEME_LIST[] = {
    EXPR_SMUG_SMIRK, EXPR_BORED_LIDS, EXPR_SKEPTICAL_BROW, EXPR_CRYING_MELT, EXPR_FLAME_CROWN, EXPR_MINIMAL_DOTS
};

static uint8_t next_expr_in_pack(uint8_t current_expr, uint8_t pack_id) {
    const uint8_t* list = nullptr;
    size_t len = 0;
    if (pack_id == PACK_POOKIE) {
        list = PACK_POOKIE_LIST;
        len = sizeof(PACK_POOKIE_LIST);
    } else if (pack_id == PACK_CYBER) {
        list = PACK_CYBER_LIST;
        len = sizeof(PACK_CYBER_LIST);
    } else if (pack_id == PACK_MEME) {
        list = PACK_MEME_LIST;
        len = sizeof(PACK_MEME_LIST);
    } else {
        return static_cast<uint8_t>((current_expr + 1) % EXPR_COUNT);
    }

    for (size_t i = 0; i < len; ++i) {
        if (list[i] == current_expr) {
            return list[(i + 1) % len];
        }
    }
    return list[0];
}

// #2 Event-Driven Auto-Expression Override (Shake / Nudge / Mic Clap)
static uint8_t      s_override_expr = EXPR_GOTCHA_ZERO;
static uint32_t     s_override_until_ms = 0;
static uint8_t      s_clap_cycle_idx = 0;

// #3 Non-Blocking Combo Sequencer State Machine
static bool         s_combo_active = false;
static GotchaCombo  s_active_combo{};
static uint8_t      s_combo_step_idx = 0;
static uint32_t     s_combo_step_start_ms = 0;
static bool         s_combo_queued_after_hb = false;

static void start_combo_locked(const GotchaCombo& combo, uint32_t now_ms) {
    s_active_combo = combo;
    if (s_active_combo.step_count < 2) s_active_combo.step_count = 2;
    if (s_active_combo.step_count > 4) s_active_combo.step_count = 4;
    if (s_active_combo.step_dur_100ms < 3) s_active_combo.step_dur_100ms = 3;
    s_combo_step_idx = 0;
    s_combo_step_start_ms = now_ms;
    s_combo_active = true;
}

static EverydayPage get_next_page(EverydayPage cur) {
    for (int i = 1; i <= PAGE_COUNT; i++) {
        EverydayPage candidate = static_cast<EverydayPage>((static_cast<uint8_t>(cur) + i) % PAGE_COUNT);
        if (candidate == PAGE_NOTE && !(s_feature_flags & FEAT_FLAG_LOVE_NOTES)) continue;
        if (candidate == PAGE_DECISION && !(s_feature_flags & FEAT_FLAG_DECISION_MAKER)) continue;
        return candidate;
    }
    return PAGE_FACE;
}

// Ambient Sleep & Wake Engine (Dual-Engine UX)
static bool         s_ambient_sleep = false;
static uint32_t     s_last_interaction_ms = 0;

// Nightlight / Bag Finder (Option 7)
static bool         s_nightlight_active = false;
static uint32_t     s_nightlight_start_ms = 0;
static uint32_t     s_nightlight_deadline_ms = 0;

// Heartbeat Couple Tap Sync (Option 1)
static uint32_t     s_heartbeat_until_ms = 0;
static uint32_t     s_heartbeat_return_until_ms = 0;

// Personal Security SOS Mode
static bool         s_sos_active = false;
static uint8_t      s_sos_trigger_type = 0;
static uint32_t     s_sos_deadline_ms = 0;

// Tamagotchi Pookie (Option 2)
static uint8_t      s_affection_level = 50;
static uint32_t     s_last_petted_sec = 0;
static uint32_t     s_pet_react_until_ms = 0;
static bool         s_is_neglected = false;

static uint8_t resolve_active_expr_locked(uint32_t now_ms) {
    if (s_combo_active && s_combo_step_idx < s_active_combo.step_count) {
        uint8_t e = s_active_combo.steps[s_combo_step_idx];
        return (e < EXPR_COUNT) ? e : EXPR_HAPPY;
    }
    if (s_override_until_ms != 0 && static_cast<int32_t>(s_override_until_ms - now_ms) > 0) {
        return s_override_expr;
    }
    if (battery_get_state() == BAT_STATE_LOW) {
        return EXPR_CRYING_MELT;
    }
    if (s_is_neglected) {
        return EXPR_SLEEPY;
    }
    return (s_mood < EXPR_COUNT) ? s_mood : EXPR_GOTCHA_ZERO;
}

static uint8_t resolve_effective_shader_locked() {
    if (s_nightlight_active) {
        return SHADER_NONE;
    }
    if (s_combo_active && s_active_combo.shader_override <= SHADER_DOT_MATRIX) {
        return s_active_combo.shader_override;
    }
    if (s_shader_mode == SHADER_AUTO_ECO) {
        uint8_t bat_pct = battery_get_percentage();
        if (s_ambient_sleep || battery_get_state() == BAT_STATE_LOW || bat_pct < 30) {
            return SHADER_DOT_MATRIX; // ~55% fewer lit OLED pixels
        }
        return SHADER_SCANLINE;
    }
    return (s_shader_mode <= SHADER_DOT_MATRIX) ? s_shader_mode : SHADER_NONE;
}

// Love Notes (Option 5)
static uint8_t      s_current_note_idx = 0;
static char         s_current_note_buf[64] = {0};

// Decision Maker (Option 6)
static uint8_t      s_decision_winner_idx = 0;
static bool         s_decision_spinning = false;
static uint32_t     s_decision_spin_start_ms = 0;
static char         s_decision_winner_buf[32] = {0};

static bool         s_pairing_window_open = false;
static uint32_t     s_pairing_deadline_ms = 0;

static bool         s_passkey_active = false;
static uint32_t     s_passkey_value = 0;
static uint32_t     s_pair_success_until_ms = 0;

static bool         s_owner_authenticated = false;
static bool         s_separation_armed = false;
static uint32_t     s_separation_deadline_ms = 0;
static bool         s_finder_active = false;
static bool         s_manual_finder_active = false;

static uint32_t     s_low_bat_alert_until_ms = 0;
static uint32_t     s_ping_until_ms = 0;

static bool         s_clock_synced = false;
static int64_t      s_base_epoch_sec = 0;
static uint32_t     s_base_epoch_ms = 0;
static int16_t      s_tz_offset_min = 0;

static bool         s_pending_unpair_work = false;

void app_state_init(bool boot_repair_requested) {
    if (!s_state_mutex) {
        s_state_mutex = xSemaphoreCreateMutex();
    }

    const LilBeanSettings& cfg = nvs_get_settings();
    s_high_brightness = cfg.high_brightness;
    s_mood = cfg.mood;
    s_shader_mode = cfg.shader_mode;
    s_pack_id = cfg.pack_id;
    s_feature_flags = nvs_get_feature_flags();
    s_affection_level = nvs_get_affection();
    s_last_petted_sec = nvs_get_last_petted_sec();

    uint32_t now = millis();
    s_last_interaction_ms = now;
    s_ambient_sleep = false;
    const OwnerBinding& owner = nvs_get_owner();
    if (!owner.bonded) {
        // First-time unpaired cold boot: open 120s onboarding pairing window
        s_pairing_window_open = true;
        s_pairing_deadline_ms = now + PAIRING_WINDOW_ONBOARD_MS;
        s_separation_armed = false;
        s_finder_active = false;
    } else {
        s_separation_armed = true;
        s_separation_deadline_ms = now + BOOT_BONDED_GRACE_MS;
        s_finder_active = false;
        if (boot_repair_requested) {
            s_pairing_window_open = true;
            s_pairing_deadline_ms = now + PAIRING_WINDOW_REPAIR_MS;
        }
    }
}

void app_state_open_pairing_window(uint32_t duration_ms) {
    lock_state();
    s_pairing_window_open = true;
    s_pairing_deadline_ms = millis() + duration_ms;
    unlock_state();

}

bool app_state_is_pairing_window_open() {
    lock_state();
    bool open = s_pairing_window_open;
    unlock_state();
    return open;
}

void app_state_on_passkey_display(uint32_t passkey) {
    lock_state();
    s_passkey_value = passkey;
    s_passkey_active = true;
    s_pair_success_until_ms = 0;
    unlock_state();

}

void app_state_on_owner_authenticated(bool is_new_bond) {
    lock_state();
    s_owner_authenticated = true;
    s_passkey_active = false;
    s_pairing_window_open = false;
    s_separation_armed = false;
    s_finder_active = false;
    s_manual_finder_active = false;
    if (is_new_bond) {
        s_pair_success_until_ms = millis() + 1800;
    }
    unlock_state();

}

void app_state_on_owner_disconnected() {
    lock_state();
    bool was_auth = s_owner_authenticated;
    s_owner_authenticated = false;
    s_passkey_active = false;
    if (was_auth && nvs_get_owner().bonded) {
        s_separation_armed = true;
        s_separation_deadline_ms = millis() + LINK_DROP_GRACE_MS;
    }
    unlock_state();

}

void app_state_on_auth_failed() {
    lock_state();
    s_passkey_active = false;
    unlock_state();

}

void app_state_on_heartbeat_ack(int64_t epoch_sec, int16_t tz_offset_min) {
    lock_state();
    s_finder_active = false;
    s_separation_armed = false;
    if (epoch_sec > 1000000000LL) {
        s_clock_synced = true;
        s_base_epoch_sec = epoch_sec;
        s_base_epoch_ms = millis();
        s_tz_offset_min = tz_offset_min;
    }
    unlock_state();

}

bool app_state_on_set_mood(uint8_t expr_id, bool live_only) {
    if (expr_id >= EXPR_COUNT) {
        return false;
    }
    uint32_t now = millis();
    lock_state();
    s_mood = expr_id;
    s_combo_active = false;
    s_override_until_ms = 0;
    s_page = PAGE_FACE;
    s_last_interaction_ms = now;
    if (s_ambient_sleep) {
        s_ambient_sleep = false;
        display_set_brightness(s_high_brightness);
    }
    unlock_state();
    if (!live_only) {
        nvs_save_mood(expr_id);
        ble_service_notify_status_now();
    }
    return true;
}

bool app_state_on_set_shader(uint8_t shader_mode, bool live_only) {
    if (shader_mode >= SHADER_MODE_COUNT) {
        return false;
    }
    lock_state();
    s_shader_mode = shader_mode;
    s_last_interaction_ms = millis();
    unlock_state();
    if (!live_only) {
        nvs_save_shader_mode(shader_mode);
    }
    ble_service_notify_status_now();
    return true;
}

bool app_state_on_set_pack(uint8_t pack_id) {
    if (pack_id >= PACK_COUNT) {
        return false;
    }
    lock_state();
    s_pack_id = pack_id;
    if (pack_id != PACK_ALL) {
        s_mood = next_expr_in_pack(EXPR_COUNT, pack_id);
    }
    s_page = PAGE_FACE;
    s_last_interaction_ms = millis();
    uint8_t new_mood = s_mood;
    unlock_state();
    nvs_save_pack_id(pack_id);
    nvs_save_mood(new_mood);
    ble_service_notify_status_now();
    return true;
}

bool app_state_on_set_combo(uint8_t slot, const GotchaCombo& combo, uint8_t flags) {
    if (slot >= COMBO_SLOT_COUNT || combo.step_count < 2 || combo.step_count > 4) {
        return false;
    }
    for (uint8_t i = 0; i < combo.step_count; ++i) {
        if (combo.steps[i] >= EXPR_COUNT) {
            return false;
        }
    }

    if ((flags & COMBO_FLAG_SAVE_NVS) != 0) {
        nvs_save_combo(slot, combo);
    }

    if ((flags & COMBO_FLAG_PREVIEW) != 0) {
        uint32_t now = millis();
        lock_state();
        s_page = PAGE_FACE;
        s_last_interaction_ms = now;
        if (s_ambient_sleep) {
            s_ambient_sleep = false;
            display_set_brightness(s_high_brightness);
        }
        start_combo_locked(combo, now);
        unlock_state();
        ble_service_notify_status_now();
    }
    return true;
}

void app_state_on_mic_clap(uint32_t now_ms) {
    static const uint8_t CLAP_EXPRS[3] = {EXPR_STAR_EYES, EXPR_SPARKLE_PUPIL, EXPR_HAPPY};
    lock_state();
    s_last_interaction_ms = now_ms;
    if (s_ambient_sleep) {
        s_ambient_sleep = false;
        display_set_brightness(s_high_brightness);
    }
    s_override_expr = CLAP_EXPRS[s_clap_cycle_idx % 3];
    s_clap_cycle_idx = static_cast<uint8_t>((s_clap_cycle_idx + 1) % 3);
    s_override_until_ms = now_ms + 2000;
    s_pet_react_until_ms = now_ms + 2000;
    unlock_state();
    speaker_play(SPEAKER_CUE_SPARKLE);
    ble_service_notify_status_now();
}

void app_state_on_motion_shake(uint32_t now_ms) {
    lock_state();
    s_last_interaction_ms = now_ms;
    if (s_ambient_sleep) {
        s_ambient_sleep = false;
        display_set_brightness(s_high_brightness);
    }
    s_combo_active = false;
    s_override_expr = EXPR_HYPNOTIC_RINGS;
    s_override_until_ms = now_ms + 2600;
    s_page = PAGE_FACE;
    unlock_state();
    ble_service_notify_status_now();
}

void app_state_on_motion_nudge(uint32_t now_ms) {
    lock_state();
    s_last_interaction_ms = now_ms;
    if (!s_combo_active && (s_override_until_ms == 0 || static_cast<int32_t>(now_ms - s_override_until_ms) >= 0)) {
        s_override_expr = EXPR_SMUG_SMIRK;
        s_override_until_ms = now_ms + 1200;
    }
    unlock_state();
    ble_service_notify_status_now();
}

void app_state_on_motion_upside_down(uint32_t now_ms) {
    lock_state();
    s_last_interaction_ms = now_ms;
    if (s_ambient_sleep) {
        s_ambient_sleep = false;
        display_set_brightness(s_high_brightness);
    }
    s_combo_active = false;
    s_override_expr = EXPR_MECHA_TRIANGLES; // Wide startled/scared reaction!
    s_override_until_ms = now_ms + 2200;
    s_page = PAGE_FACE;
    unlock_state();
    haptic_trigger(HAPTIC_TAP);
    speaker_play(SPEAKER_CUE_TAP);
    ble_service_notify_status_now();
}

bool app_state_on_set_finder_phone(const char* phone) {
    if (!phone || strlen(phone) == 0 || strlen(phone) >= 20) {
        return false;
    }
    lock_state();
    nvs_save_finder_phone(phone);
    unlock_state();
    return true;
}

void app_state_on_ping_find() {
    lock_state();
    s_ping_until_ms = millis() + PING_FIND_DURATION_MS;
    unlock_state();
    haptic_trigger(HAPTIC_ALERT);
    speaker_play(SPEAKER_CUE_FIND_PING);
}

void app_state_on_unpair_owner() {
    lock_state();
    s_pending_unpair_work = true;
    unlock_state();

}

void app_state_on_incoming_heartbeat() {
    uint32_t now = millis();
    lock_state();
    if (s_feature_flags & FEAT_FLAG_HEARTBEAT_SYNC) {
        s_last_interaction_ms = now;
        if (s_ambient_sleep) {
            s_ambient_sleep = false;
            display_set_brightness(s_high_brightness);
        }
        // Show "Heartbeat from Tatai" pulse card for 1.8s, then play Slot 0 Heartbeat Combo!
        s_heartbeat_until_ms = now + 1800;
        s_combo_queued_after_hb = true;
        s_page = PAGE_FACE;
    }
    unlock_state();
    haptic_trigger(HAPTIC_HEARTBEAT);
    speaker_play(SPEAKER_CUE_HEARTBEAT);
}

void app_state_on_toggle_nightlight(bool enable) {
    lock_state();
    if (enable && (s_feature_flags & FEAT_FLAG_NIGHTLIGHT)) {
        s_nightlight_active = true;
        s_nightlight_start_ms = millis();
        s_nightlight_deadline_ms = millis() + 22000;
        display_set_brightness(true);
    } else {
        s_nightlight_active = false;
        display_set_brightness(s_high_brightness);
    }
    unlock_state();

}

bool app_state_on_set_love_note(uint8_t note_idx, const char* note_text) {
    if (!note_text) return false;
    return nvs_save_love_note(note_idx, note_text);
}

bool app_state_on_set_decision_choices(uint8_t count, const char choices[8][16]) {
    if (count < 2 || count > 8 || !choices) return false;
    return nvs_save_decision_choices(count, choices);
}

void app_state_handle_touch(TouchEvent evt, uint32_t now_ms) {
    if (evt == TOUCH_EVT_NONE) {
        return;
    }

    if (evt == TOUCH_EVT_OTA_CONFIRM) {
        ota_on_touch_confirm();
        return;
    }
    if (evt == TOUCH_EVT_OTA_CANCEL) {
        ota_on_touch_cancel();
        return;
    }

    lock_state();
    s_last_interaction_ms = now_ms;
    bool was_asleep = s_ambient_sleep;
    if (s_ambient_sleep) {
        s_ambient_sleep = false;
        display_set_brightness(s_high_brightness);
        // Play Greeting Combo (#3 Slot 1) on wake-up!
        start_combo_locked(nvs_get_combo(COMBO_SLOT_GREETING), now_ms);
    }

    bool do_ble_sos = false;

    // If Nightlight is currently shining, dismiss on tap/hold ONLY if at least 1000ms has elapsed
    // since it turned on (so releasing finger from activating gesture doesn't instantly dismiss it!)
    if (s_nightlight_active && evt != TOUCH_EVT_DOUBLE_TAP_HOLD) {
        if (static_cast<int32_t>(now_ms - (s_nightlight_start_ms + 1000)) >= 0) {
            s_nightlight_active = false;
            display_set_brightness(s_high_brightness);
            unlock_state();
            return;
        }
    }

    switch (evt) {
        case TOUCH_EVT_TAP:
            // Dismiss transient low-battery/ping banners on tap
            if (static_cast<int32_t>(s_low_bat_alert_until_ms - now_ms) > 0) {
                s_low_bat_alert_until_ms = 0;
            } else if (static_cast<int32_t>(s_ping_until_ms - now_ms) > 0) {
                s_ping_until_ms = 0;
            } else if (s_page == PAGE_FACE) {
                haptic_trigger(HAPTIC_TAP);
                speaker_play(SPEAKER_CUE_TAP);
                // Cycle through active Personality Pack (#1) unless purely waking from sleep
                if (!was_asleep) {
                    s_mood = next_expr_in_pack(s_mood, s_pack_id);
                    nvs_save_mood(s_mood);
                    s_combo_active = false;
                }
                if (s_feature_flags & FEAT_FLAG_TAMAGOTCHI_CARE) {
                    // Petting Pookie (Option 2): affection up, happy floating heart, wake up from neglect
                    s_pet_react_until_ms = now_ms + 2500;
                    if (s_affection_level < 100) {
                        s_affection_level = (s_affection_level + 5 > 100) ? 100 : (s_affection_level + 5);
                        nvs_save_affection(s_affection_level);
                    }
                    uint32_t current_sec = (s_clock_synced)
                                               ? static_cast<uint32_t>(s_base_epoch_sec + (now_ms - s_base_epoch_ms) / 1000)
                                               : (now_ms / 1000);
                    s_last_petted_sec = current_sec;
                    nvs_save_last_petted_sec(current_sec);
                    s_is_neglected = false;
                }
            } else if (s_page == PAGE_NOTE) {
                // Single tap on Love Notes page advances to next note (Option 5)
                if (s_feature_flags & FEAT_FLAG_LOVE_NOTES) {
                    uint8_t total = nvs_get_love_note_count();
                    if (total > 0) {
                        s_current_note_idx = (s_current_note_idx + 1) % total;
                    }
                }
            } else if (s_page == PAGE_DECISION) {
                // Single tap on Decision Maker page rolls the spinner (Option 6)
                if (s_feature_flags & FEAT_FLAG_DECISION_MAKER) {
                    uint8_t count = nvs_get_decision_choice_count();
                    if (count > 0) {
                        s_decision_spinning = true;
                        s_decision_spin_start_ms = now_ms;
                        s_decision_winner_idx = esp_random() % count;
                    }
                }
            } else if (s_page == PAGE_SERVER) {
                s_server_subpage = static_cast<uint8_t>((s_server_subpage + 1) % 4);
                haptic_trigger(HAPTIC_TAP);
            } else if (s_page == PAGE_LOVE_ANIM) {
                love_anim_restart(now_ms);
                haptic_trigger(HAPTIC_HEARTBEAT);
            } else {
                s_page = get_next_page(s_page);
                server_monitor_set_active(s_page == PAGE_SERVER);
            }
            break;

        case TOUCH_EVT_DOUBLE_TAP:
            if (s_feature_flags & FEAT_FLAG_HEARTBEAT_SYNC) {
                // Heartbeat Touch-Back! (Option 1)
                haptic_trigger(HAPTIC_HEARTBEAT);
                speaker_play(SPEAKER_CUE_HEARTBEAT);
                s_heartbeat_return_until_ms = now_ms + 4000;
                ble_service_notify_heartbeat_return();
            }
            break;

        case TOUCH_EVT_PANIC_HOLD:
            if (s_feature_flags & FEAT_FLAG_EMERGENCY_SOS) {
                // Personal Security Silent Stealth SOS!
                log_w("[APP] 3-Second Stealth Panic Squeeze Detected! Triggering Personal Security SOS!");
                s_sos_active = true;
                s_sos_trigger_type = 2; // 2 = Silent touch squeeze
                s_sos_deadline_ms = now_ms + 45000;
                do_ble_sos = true;
            }
            break;

        case TOUCH_EVT_DOUBLE_TAP_HOLD:
            if (s_feature_flags & FEAT_FLAG_NIGHTLIGHT) {
                // Keychain Nightlight / Bag Finder Mode! (Option 7)
                s_nightlight_active = true;
                s_nightlight_start_ms = now_ms;
                s_nightlight_deadline_ms = now_ms + 22000; // Exactly 22 seconds auto-off
                display_set_brightness(true);
                log_i("[APP] Nightlight activated! (22s auto-off)");
            }
            break;

        case TOUCH_EVT_TRIPLE_TAP:
            // Toggle manual Emergency Finder screen as backup; if already lost, snoozes for 5m
            if (s_finder_active || s_manual_finder_active) {
                s_manual_finder_active = false;
                s_finder_active = false;
                if (nvs_get_owner().bonded && !s_owner_authenticated) {
                    s_separation_deadline_ms = now_ms + 300000; // 5 min snooze
                    s_separation_armed = true;
                }
            } else {
                s_manual_finder_active = true;
            }
            break;

        case TOUCH_EVT_HOLD_MOOD:
            // Long Press cycles everyday pages (Face -> Notes -> Decision -> Clock -> Status -> Server -> Love Anim)
            s_page = get_next_page(s_page);
            server_monitor_set_active(s_page == PAGE_SERVER);
            if (s_page == PAGE_LOVE_ANIM) {
                love_anim_restart(now_ms);
            }
            haptic_trigger(HAPTIC_TAP);
            break;

        case TOUCH_EVT_QUAD_TAP_REPAIR:
            s_pairing_window_open = true;
            s_pairing_deadline_ms = now_ms + PAIRING_WINDOW_REPAIR_MS;
            break;

        default:
            break;
    }
    unlock_state();

    if (do_ble_sos) {
        ble_service_trigger_emergency_sos(2);
    }
}

void app_state_poll(uint32_t now_ms) {
    bool do_unpair = false;

    lock_state();
    if (s_pending_unpair_work) {
        s_pending_unpair_work = false;
        do_unpair = true;
    }

    if (s_pairing_window_open && static_cast<int32_t>(now_ms - s_pairing_deadline_ms) >= 0) {
        s_pairing_window_open = false;
    }

    if (s_sos_active && static_cast<int32_t>(now_ms - s_sos_deadline_ms) >= 0) {
        app_state_cancel_sos();
    }

    if (s_pair_success_until_ms != 0 && static_cast<int32_t>(now_ms - s_pair_success_until_ms) >= 0) {
        s_pair_success_until_ms = 0;
    }

    if (s_ping_until_ms != 0 && static_cast<int32_t>(now_ms - s_ping_until_ms) >= 0) {
        s_ping_until_ms = 0;
    }

    if (s_low_bat_alert_until_ms != 0 && static_cast<int32_t>(now_ms - s_low_bat_alert_until_ms) >= 0) {
        s_low_bat_alert_until_ms = 0;
    }

    // 22-second Nightlight auto-off (Option 7)
    if (s_nightlight_active && static_cast<int32_t>(now_ms - s_nightlight_deadline_ms) >= 0) {
        s_nightlight_active = false;
        display_set_brightness(s_high_brightness);
    }

    // Inactivity timeout -> Ambient Sleepy Mode (0.5 FPS, low contrast, sleeping face)
    if ((s_feature_flags & FEAT_FLAG_AMBIENT_SLEEP) &&
        !s_ambient_sleep &&
        !s_nightlight_active &&
        !s_finder_active &&
        !s_manual_finder_active &&
        !s_pairing_window_open &&
        !s_passkey_active &&
        (now_ms - s_last_interaction_ms >= AMBIENT_SLEEP_TIMEOUT_MS)) {
        s_ambient_sleep = true;
        display_set_brightness(false); // set to low contrast (10%)
        log_i("[SLEEP] Inactivity reached 45s: entering ambient sleepy mode (0.5 FPS, low contrast)");
    }

    // Heartbeat animations (Option 1) -> transitions into Gotcha Heartbeat Combo (#3)
    if (s_heartbeat_until_ms != 0 && static_cast<int32_t>(now_ms - s_heartbeat_until_ms) >= 0) {
        s_heartbeat_until_ms = 0;
        if (s_combo_queued_after_hb) {
            s_combo_queued_after_hb = false;
            start_combo_locked(nvs_get_combo(COMBO_SLOT_HEARTBEAT), now_ms);
            s_pet_react_until_ms = now_ms + 2400;
        }
    }
    if (s_heartbeat_return_until_ms != 0 && static_cast<int32_t>(now_ms - s_heartbeat_return_until_ms) >= 0) {
        s_heartbeat_return_until_ms = 0;
    }

    // Advance Non-Blocking Combo Sequencer (#3)
    if (s_combo_active) {
        uint32_t step_ms = static_cast<uint32_t>(s_active_combo.step_dur_100ms) * 100u;
        if (now_ms - s_combo_step_start_ms >= step_ms) {
            s_combo_step_idx++;
            s_combo_step_start_ms = now_ms;
            if (s_combo_step_idx >= s_active_combo.step_count) {
                s_combo_active = false;
            }
        }
    }

    if (s_override_until_ms != 0 && static_cast<int32_t>(now_ms - s_override_until_ms) >= 0) {
        s_override_until_ms = 0;
    }

    // Pet reaction (Option 2)
    if (s_pet_react_until_ms != 0 && static_cast<int32_t>(now_ms - s_pet_react_until_ms) >= 0) {
        s_pet_react_until_ms = 0;
    }

    // Decision spinner finish (Option 6: 2.6s rolling spin)
    if (s_decision_spinning && static_cast<int32_t>(now_ms - (s_decision_spin_start_ms + 2600)) >= 0) {
        s_decision_spinning = false;
    }

    // 24-hour neglect check (Option 2: left untouched for 24 hours -> sleepy Zzz)
    if (s_feature_flags & FEAT_FLAG_TAMAGOTCHI_CARE) {
        uint32_t current_sec = (s_clock_synced)
                                   ? static_cast<uint32_t>(s_base_epoch_sec + (now_ms - s_base_epoch_ms) / 1000)
                                   : (now_ms / 1000);
        if (s_last_petted_sec > 0 && current_sec > s_last_petted_sec && (current_sec - s_last_petted_sec) > 86400) {
            s_is_neglected = true;
        } else {
            s_is_neglected = false;
        }
    } else {
        s_is_neglected = false;
    }

    if (battery_consume_low_entry_alert()) {
        s_low_bat_alert_until_ms = now_ms + LOW_BAT_ALERT_DURATION_MS;
    }

    if (nvs_get_owner().bonded && !s_owner_authenticated && s_separation_armed) {
        if (static_cast<int32_t>(now_ms - s_separation_deadline_ms) >= 0) {
            s_finder_active = true;
        }
    }
    unlock_state();

    if (do_unpair) {
        delay(80); // Allow indication to flush before terminating link
        ble_service_unpair_and_reset();
        lock_state();
        s_owner_authenticated = false;
        s_separation_armed = false;
        s_finder_active = false;
        s_passkey_active = false;
        s_pairing_window_open = true;
        s_pairing_deadline_ms = millis() + PAIRING_WINDOW_ONBOARD_MS;
        unlock_state();
    }
}

static DeviceMode compute_mode_locked(uint32_t now_ms) {
    switch (ota_get_state()) {
        case OTA_STATE_AWAITING_TOUCH_CONFIRM: return MODE_OTA_CONFIRM_WAIT;
        case OTA_STATE_RECEIVING:              return MODE_OTA_RECEIVING;
        case OTA_STATE_VERIFYING:              return MODE_OTA_VERIFYING;
        case OTA_STATE_REBOOTING:              return MODE_OTA_REBOOTING;
        default: break;
    }
    if (s_finder_active || s_manual_finder_active) {
        return MODE_FINDER_LOST;
    }
    if (s_low_bat_alert_until_ms != 0 && static_cast<int32_t>(s_low_bat_alert_until_ms - now_ms) > 0) {
        return MODE_LOW_BAT_ALERT;
    }
    if (!nvs_get_owner().bonded) {
        return MODE_NORMAL_PET;
    }
    return MODE_NORMAL_PET;
}

DeviceMode app_state_get_device_mode() {
    uint32_t now = millis();
    lock_state();
    DeviceMode m = compute_mode_locked(now);
    unlock_state();
    return m;
}

LinkAuthState app_state_get_link_auth_state() {
    lock_state();
    LinkAuthState st = LINK_AUTH_UNAUTHENTICATED;
    if (s_owner_authenticated) {
        st = LINK_AUTH_BONDED_OWNER_AUTH;
    } else if (s_pairing_window_open) {
        st = LINK_AUTH_PAIRING_WINDOW;
    }
    unlock_state();
    return st;
}

void app_state_fill_ui_state(uint32_t now_ms, UiRenderState* out) {
    lock_state();
    memset(out, 0, sizeof(*out));
    out->device_mode = compute_mode_locked(now_ms);
    out->page = s_page;
    out->mood = resolve_active_expr_locked(now_ms);
    out->effective_shader = resolve_effective_shader_locked();
    out->gaze_x = mpu6050_get_gaze_x();
    out->gaze_y = mpu6050_get_gaze_y();
    out->combo_playing = s_combo_active;
    out->server_subpage = s_server_subpage;
    uint32_t rms32 = mic_get_last_rms();
    out->mic_rms = (rms32 > 65535u) ? 65535u : static_cast<uint16_t>(rms32);
    out->battery_state = battery_get_state();
    out->battery_mv = battery_get_mv();
    out->owner_bonded = nvs_get_owner().bonded;
    out->owner_connected = ble_service_is_connected();
    out->owner_authenticated = s_owner_authenticated;
    out->pairing_window_open = s_pairing_window_open;
    if (s_pairing_window_open) {
        int32_t rem = static_cast<int32_t>(s_pairing_deadline_ms - now_ms);
        out->pairing_remaining_ms = (rem > 0) ? static_cast<uint32_t>(rem) : 0;
    }
    out->passkey_active = s_passkey_active;
    out->passkey = s_passkey_value;
    out->pair_success_active = (s_pair_success_until_ms != 0 && static_cast<int32_t>(s_pair_success_until_ms - now_ms) > 0);
    out->ping_active = (s_ping_until_ms != 0 && static_cast<int32_t>(s_ping_until_ms - now_ms) > 0);
    out->heartbeat_active = (s_heartbeat_until_ms != 0 && static_cast<int32_t>(s_heartbeat_until_ms - now_ms) > 0);
    out->heartbeat_return_active = (s_heartbeat_return_until_ms != 0 && static_cast<int32_t>(s_heartbeat_return_until_ms - now_ms) > 0);
    out->nightlight_active = s_nightlight_active;
    if (s_nightlight_active) {
        int32_t rem = static_cast<int32_t>(s_nightlight_deadline_ms - now_ms);
        out->nightlight_seconds_left = (rem > 0) ? static_cast<uint8_t>((rem + 999) / 1000) : 0;
    }
    out->affection_level = s_affection_level;
    out->is_neglected = s_is_neglected;
    out->is_pet_reacting = (s_pet_react_until_ms != 0 && static_cast<int32_t>(s_pet_react_until_ms - now_ms) > 0);

    out->note_total = nvs_get_love_note_count();
    if (out->note_total > 0) {
        if (s_current_note_idx >= out->note_total) s_current_note_idx = 0;
        nvs_get_love_note(s_current_note_idx, s_current_note_buf, sizeof(s_current_note_buf));
        out->note_idx = s_current_note_idx;
        out->current_note = s_current_note_buf;
    } else {
        out->note_idx = 0;
        out->current_note = "";
    }

    out->decision_count = nvs_get_decision_choice_count();
    out->decision_spinning = s_decision_spinning;
    if (out->decision_count > 0) {
        if (s_decision_spinning) {
            uint8_t spin_idx = ((now_ms - s_decision_spin_start_ms) / 120) % out->decision_count;
            nvs_get_decision_choice(spin_idx, s_decision_winner_buf, sizeof(s_decision_winner_buf));
        } else {
            if (s_decision_winner_idx >= out->decision_count) s_decision_winner_idx = 0;
            nvs_get_decision_choice(s_decision_winner_idx, s_decision_winner_buf, sizeof(s_decision_winner_buf));
        }
        out->current_decision = s_decision_winner_buf;
    } else {
        out->current_decision = "No choices";
    }

    out->clock_synced = s_clock_synced;
    if (s_clock_synced) {
        out->epoch_sec = s_base_epoch_sec + static_cast<int64_t>((now_ms - s_base_epoch_ms) / 1000);
        out->tz_offset_min = s_tz_offset_min;
    }
    out->uptime_sec = now_ms / 1000;
    out->active_ota_slot = ota_get_active_slot();
    out->ble_name = ble_service_get_name();
    out->finder_phone = nvs_get_settings().finder_phone;
    out->ota_target_version = ota_get_target_version();
    out->ota_confirm_remaining_ms = ota_get_confirm_remaining_ms(now_ms);
    out->ota_rx_bytes = ota_get_rx_bytes();
    out->ota_total_bytes = ota_get_total_bytes();
    out->ota_error_code = ota_get_error_code();
    out->ota_error_banner_active = ota_is_error_banner_active(now_ms);
    out->is_ambient_sleep = s_ambient_sleep;
    out->sos_active = s_sos_active;
    out->sos_trigger_type = s_sos_trigger_type;
    unlock_state();

}

bool app_state_is_ambient_sleep() {
    return s_ambient_sleep;
}

void app_state_wake_up(uint32_t now_ms) {
    lock_state();
    s_last_interaction_ms = now_ms;
    if (s_ambient_sleep) {
        s_ambient_sleep = false;
        display_set_brightness(s_high_brightness);
        log_i("[SLEEP] Woke up from ambient sleep!");
    }
    unlock_state();

}

void app_state_set_ambient_sleep(bool sleep) {
    lock_state();
    s_ambient_sleep = sleep;
    if (sleep) {
        display_set_brightness(false);
    } else {
        display_set_brightness(s_high_brightness);
    }
    unlock_state();

}

void app_state_set_page(EverydayPage page) {
    if (page < PAGE_COUNT) {
        lock_state();
        s_page = page;
        unlock_state();
    }
}

void app_state_trigger_sos(uint8_t trigger_type) {
    lock_state();
    if (!(s_feature_flags & FEAT_FLAG_EMERGENCY_SOS)) {
        unlock_state();
        return;
    }
    s_sos_active = true;
    s_sos_trigger_type = trigger_type;
    s_sos_deadline_ms = millis() + 45000;
    unlock_state();

    // Only play loud siren on acoustic voice SOS (type 1); keep type 2 stealth squeeze 100% silent!
    if (trigger_type == 1) {
        haptic_trigger(HAPTIC_ALERT);
        speaker_play(SPEAKER_CUE_SOS_SIREN);
    }
    ble_service_trigger_emergency_sos(trigger_type);
}

bool app_state_is_sos_active() {
    return s_sos_active;
}

uint8_t app_state_get_sos_trigger_type() {
    return s_sos_trigger_type;
}

void app_state_cancel_sos() {
    lock_state();
    s_sos_active = false;
    s_sos_trigger_type = 0;
    s_sos_deadline_ms = 0;
    unlock_state();

    ble_service_cancel_emergency_sos();
}

void app_state_set_feature_flags(uint16_t flags) {
    lock_state();
    s_feature_flags = flags;
    nvs_save_feature_flags(flags);
    log_i("[FEAT] Feature flags updated: 0x%04X", flags);
    if (!(flags & FEAT_FLAG_AMBIENT_SLEEP) && s_ambient_sleep) {
        s_ambient_sleep = false;
        display_set_brightness(s_high_brightness);
    }
    if (!(flags & FEAT_FLAG_NIGHTLIGHT) && s_nightlight_active) {
        s_nightlight_active = false;
        display_set_brightness(s_high_brightness);
    }
    if (!(flags & FEAT_FLAG_EMERGENCY_SOS) && s_sos_active) {
        s_sos_active = false;
        ble_service_cancel_emergency_sos();
    }
    unlock_state();

}

bool app_state_is_feature_enabled(uint16_t flag) {
    lock_state();
    bool en = (s_feature_flags & flag) != 0;
    unlock_state();
    return en;
}

void app_state_on_set_server_monitor(bool enable) {
    lock_state();
    s_last_interaction_ms = millis();
    if (enable) {
        s_page = PAGE_SERVER;
        if (s_ambient_sleep) {
            s_ambient_sleep = false;
            display_set_brightness(s_high_brightness);
        }
    } else if (s_page == PAGE_SERVER) {
        s_page = PAGE_FACE;
    }
    unlock_state();
    server_monitor_set_active(enable);
    haptic_trigger(HAPTIC_TAP);
}

uint8_t app_state_get_active_expression() {
    uint32_t now = millis();
    lock_state();
    uint8_t expr = resolve_active_expr_locked(now);
    unlock_state();
    return expr;
}

uint8_t app_state_get_shader_mode() {
    lock_state();
    uint8_t sh = s_shader_mode;
    unlock_state();
    return sh;
}

uint8_t app_state_get_pack_id() {
    lock_state();
    uint8_t pk = s_pack_id;
    unlock_state();
    return pk;
}

} // namespace lilbean
