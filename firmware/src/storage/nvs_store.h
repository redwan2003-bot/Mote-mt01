#pragma once
#include <stdbool.h>
#include <stdint.h>
#include "protocol.h"

namespace lilbean {

struct OwnerBinding {
    bool    bonded;
    uint8_t addr_type;
    uint8_t addr_val[6];
    uint8_t owner_tag[8];
};

struct LilBeanSettings {
    bool    high_brightness;
    uint8_t mood;        // 0..19 (MochiExpression)
    uint8_t shader_mode; // 0..3 (GotchaShaderMode)
    uint8_t pack_id;     // 0..3 (GotchaPackId)
    char    finder_phone[20];
};

bool nvs_store_init();
bool nvs_store_self_test();

const OwnerBinding& nvs_get_owner();
bool nvs_set_owner(uint8_t addr_type, const uint8_t addr_val[6], const uint8_t owner_tag[8]);
bool nvs_clear_owner();

const LilBeanSettings& nvs_get_settings();
void nvs_save_brightness(bool high_brightness);
void nvs_save_mood(uint8_t mood);
void nvs_save_shader_mode(uint8_t shader_mode);
void nvs_save_pack_id(uint8_t pack_id);
void nvs_save_finder_phone(const char* phone);
uint16_t nvs_get_feature_flags();
void nvs_save_feature_flags(uint16_t flags);

// Gotcha Combo Sequencer Slots (0 = Heartbeat, 1 = Greeting/Pet)
const GotchaCombo& nvs_get_combo(uint8_t slot);
bool               nvs_save_combo(uint8_t slot, const GotchaCombo& combo);

// Custom Love Notes (Option 5)
uint8_t nvs_get_love_note_count();
bool    nvs_get_love_note(uint8_t idx, char* out_buf, size_t maxlen);
bool    nvs_save_love_note(uint8_t idx, const char* text);

// Decision Maker Choices (Option 6)
uint8_t nvs_get_decision_choice_count();
bool    nvs_get_decision_choice(uint8_t idx, char* out_buf, size_t maxlen);
bool    nvs_save_decision_choices(uint8_t count, const char choices[8][16]);

// Tamagotchi Pookie Affection (Option 2)
uint8_t  nvs_get_affection();
void     nvs_save_affection(uint8_t val);
uint32_t nvs_get_last_petted_sec();
void     nvs_save_last_petted_sec(uint32_t sec);

} // namespace lilbean
