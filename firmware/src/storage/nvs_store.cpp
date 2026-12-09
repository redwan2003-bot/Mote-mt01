#include "storage/nvs_store.h"
#include <Preferences.h>
#include <string.h>

namespace lilbean {

static constexpr const char* NVS_NS = "lilbean";

static Preferences s_prefs;
static OwnerBinding s_owner{};
static LilBeanSettings s_settings{};
static bool s_initialized = false;

// RAM Cache for high-performance 30+ FPS UI rendering without NVS flash churn
static uint8_t s_cached_note_cnt = 0;
static char    s_cached_notes[20][48] = {0};
static uint8_t s_cached_dec_cnt = 5;
static char    s_cached_choices[8][16] = {
    "Pizza", "Coffee", "Boba", "Cuddles", "Movie Night", "", "", ""
};
static uint8_t  s_cached_affection = 85;
static uint32_t s_cached_last_petted_sec = 0;
static uint16_t s_cached_feature_flags = FEAT_FLAGS_ALL_ENABLED;
static GotchaCombo s_cached_combos[COMBO_SLOT_COUNT] = {
    // Slot 0: Heartbeat Combo (WINK -> STAR_EYES -> FLAME_CROWN -> HAPPY @ 600ms)
    {4, {EXPR_WINK, EXPR_STAR_EYES, EXPR_FLAME_CROWN, EXPR_HAPPY}, 6, COMBO_SHADER_KEEP, 0},
    // Slot 1: Greeting / Pet Combo (AWAKE -> SPARKLE_PUPIL -> HAPPY @ 500ms)
    {3, {EXPR_AWAKE, EXPR_SPARKLE_PUPIL, EXPR_HAPPY, EXPR_HAPPY}, 5, COMBO_SHADER_KEEP, 0}
};

static void sanitize_combo(GotchaCombo* c) {
    if (!c) return;
    if (c->step_count < 2) c->step_count = 2;
    if (c->step_count > 4) c->step_count = 4;
    for (int i = 0; i < 4; ++i) {
        if (c->steps[i] >= EXPR_COUNT) {
            c->steps[i] = EXPR_HAPPY;
        }
    }
    if (c->step_dur_100ms < 3) c->step_dur_100ms = 3;
    if (c->step_dur_100ms > 15) c->step_dur_100ms = 15;
    if (c->shader_override != COMBO_SHADER_KEEP && c->shader_override > SHADER_DOT_MATRIX) {
        c->shader_override = COMBO_SHADER_KEEP;
    }
    c->reserved = 0;
}

bool nvs_store_init() {
    if (!s_prefs.begin(NVS_NS, false)) {
        return false;
    }

    s_owner.bonded = s_prefs.getBool("bonded", false);
    s_owner.addr_type = s_prefs.getUChar("addr_type", 0);
    size_t addr_len = s_prefs.getBytes("addr_val", s_owner.addr_val, 6);
    size_t tag_len = s_prefs.getBytes("owner_tag", s_owner.owner_tag, 8);
    if (!s_owner.bonded || addr_len != 6 || tag_len != 8) {
        s_owner.bonded = false;
        memset(s_owner.addr_val, 0, sizeof(s_owner.addr_val));
        memset(s_owner.owner_tag, 0, sizeof(s_owner.owner_tag));
    }

    s_settings.high_brightness = s_prefs.getBool("hi_brt", true);
    s_settings.mood = s_prefs.getUChar("mood", EXPR_GOTCHA_ZERO);
    if (s_settings.mood >= EXPR_COUNT) {
        s_settings.mood = EXPR_GOTCHA_ZERO;
    }
    s_settings.shader_mode = s_prefs.getUChar("shader", SHADER_NONE);
    if (s_settings.shader_mode >= SHADER_MODE_COUNT) {
        s_settings.shader_mode = SHADER_NONE;
    }
    s_settings.pack_id = s_prefs.getUChar("pack_id", PACK_ALL);
    if (s_settings.pack_id >= PACK_COUNT) {
        s_settings.pack_id = PACK_ALL;
    }

    GotchaCombo tmp_combo{};
    if (s_prefs.getBytes("combo_hb", &tmp_combo, sizeof(GotchaCombo)) == sizeof(GotchaCombo)) {
        sanitize_combo(&tmp_combo);
        s_cached_combos[COMBO_SLOT_HEARTBEAT] = tmp_combo;
    }
    if (s_prefs.getBytes("combo_pet", &tmp_combo, sizeof(GotchaCombo)) == sizeof(GotchaCombo)) {
        sanitize_combo(&tmp_combo);
        s_cached_combos[COMBO_SLOT_GREETING] = tmp_combo;
    }

    String phone = s_prefs.getString("finder_ph", DEFAULT_FINDER_PHONE);
    if (phone.length() == 0 || phone.length() >= sizeof(s_settings.finder_phone)) {
        phone = DEFAULT_FINDER_PHONE;
    }
    memset(s_settings.finder_phone, 0, sizeof(s_settings.finder_phone));
    strncpy(s_settings.finder_phone, phone.c_str(), sizeof(s_settings.finder_phone) - 1);

    // Load love notes into RAM cache
    s_cached_note_cnt = s_prefs.getUChar("note_cnt", 0);
    if (s_cached_note_cnt > 20) s_cached_note_cnt = 20;
    for (uint8_t i = 0; i < s_cached_note_cnt; i++) {
        char key[16];
        snprintf(key, sizeof(key), "note_%u", i);
        String s = s_prefs.getString(key, "");
        strncpy(s_cached_notes[i], s.c_str(), sizeof(s_cached_notes[i]) - 1);
        s_cached_notes[i][sizeof(s_cached_notes[i]) - 1] = '\0';
    }
    if (s_cached_note_cnt < 3) {
        strncpy(s_cached_notes[0], "You're my favorite human in the universe! <3", sizeof(s_cached_notes[0]) - 1);
        strncpy(s_cached_notes[1], "Don't forget to drink water today, gorgeous!", sizeof(s_cached_notes[1]) - 1);
        strncpy(s_cached_notes[2], "Pookie loves you endlessly, Tatai! (*^o^*)", sizeof(s_cached_notes[2]) - 1);
        s_cached_note_cnt = 3;
        s_prefs.putUChar("note_cnt", 3);
        s_prefs.putString("note_0", s_cached_notes[0]);
        s_prefs.putString("note_1", s_cached_notes[1]);
        s_prefs.putString("note_2", s_cached_notes[2]);
    }

    // Load decision choices into RAM cache
    uint8_t dec_cnt = s_prefs.getUChar("dec_cnt", 0);
    if (dec_cnt >= 2 && dec_cnt <= 8) {
        s_cached_dec_cnt = dec_cnt;
        for (uint8_t i = 0; i < s_cached_dec_cnt; i++) {
            char key[16];
            snprintf(key, sizeof(key), "dec_%u", i);
            String s = s_prefs.getString(key, "");
            if (s.length() > 0) {
                strncpy(s_cached_choices[i], s.c_str(), sizeof(s_cached_choices[i]) - 1);
                s_cached_choices[i][sizeof(s_cached_choices[i]) - 1] = '\0';
            }
        }
    } else {
        s_cached_dec_cnt = 5;
    }

    s_cached_affection = s_prefs.getUChar("pet_aff", 85);
    s_cached_feature_flags = s_prefs.getUShort("feat_flags", FEAT_FLAGS_ALL_ENABLED);
    s_cached_last_petted_sec = s_prefs.getUInt("pet_sec", 0);

    s_prefs.end();
    s_initialized = true;
    return true;
}

bool nvs_store_self_test() {
    if (!s_initialized) {
        return false;
    }
    if (!s_prefs.begin(NVS_NS, false)) {
        return false;
    }
    uint32_t marker = 0x4C424F4B; // "LBOK"
    size_t written = s_prefs.putUInt("selftest", marker);
    uint32_t readback = s_prefs.getUInt("selftest", 0);
    s_prefs.end();
    return (written == 4 && readback == marker);
}

const OwnerBinding& nvs_get_owner() {
    return s_owner;
}

uint16_t nvs_get_feature_flags() {
    return s_cached_feature_flags;
}

void nvs_save_feature_flags(uint16_t flags) {
    s_cached_feature_flags = flags;
    if (s_prefs.begin(NVS_NS, false)) {
        s_prefs.putUShort("feat_flags", flags);
        s_prefs.end();
    }
}

bool nvs_set_owner(uint8_t addr_type, const uint8_t addr_val[6], const uint8_t owner_tag[8]) {
    if (!s_prefs.begin(NVS_NS, false)) {
        return false;
    }
    s_prefs.putBool("bonded", true);
    s_prefs.putUChar("addr_type", addr_type);
    s_prefs.putBytes("addr_val", addr_val, 6);
    s_prefs.putBytes("owner_tag", owner_tag, 8);
    s_prefs.end();

    s_owner.bonded = true;
    s_owner.addr_type = addr_type;
    memcpy(s_owner.addr_val, addr_val, 6);
    memcpy(s_owner.owner_tag, owner_tag, 8);
    return true;
}

bool nvs_clear_owner() {
    if (!s_prefs.begin(NVS_NS, false)) {
        return false;
    }
    s_prefs.putBool("bonded", false);
    s_prefs.remove("addr_type");
    s_prefs.remove("addr_val");
    s_prefs.remove("owner_tag");
    s_prefs.end();

    s_owner.bonded = false;
    s_owner.addr_type = 0;
    memset(s_owner.addr_val, 0, sizeof(s_owner.addr_val));
    memset(s_owner.owner_tag, 0, sizeof(s_owner.owner_tag));
    return true;
}

const LilBeanSettings& nvs_get_settings() {
    return s_settings;
}

void nvs_save_brightness(bool high_brightness) {
    s_settings.high_brightness = high_brightness;
    if (s_prefs.begin(NVS_NS, false)) {
        s_prefs.putBool("hi_brt", high_brightness);
        s_prefs.end();
    }
}

void nvs_save_mood(uint8_t mood) {
    if (mood >= EXPR_COUNT) {
        mood = EXPR_GOTCHA_ZERO;
    }
    s_settings.mood = mood;
    if (s_prefs.begin(NVS_NS, false)) {
        s_prefs.putUChar("mood", mood);
        s_prefs.end();
    }
}

void nvs_save_shader_mode(uint8_t shader_mode) {
    if (shader_mode >= SHADER_MODE_COUNT) {
        shader_mode = SHADER_NONE;
    }
    s_settings.shader_mode = shader_mode;
    if (s_prefs.begin(NVS_NS, false)) {
        s_prefs.putUChar("shader", shader_mode);
        s_prefs.end();
    }
}

void nvs_save_pack_id(uint8_t pack_id) {
    if (pack_id >= PACK_COUNT) {
        pack_id = PACK_ALL;
    }
    s_settings.pack_id = pack_id;
    if (s_prefs.begin(NVS_NS, false)) {
        s_prefs.putUChar("pack_id", pack_id);
        s_prefs.end();
    }
}

const GotchaCombo& nvs_get_combo(uint8_t slot) {
    if (slot >= COMBO_SLOT_COUNT) {
        slot = COMBO_SLOT_HEARTBEAT;
    }
    return s_cached_combos[slot];
}

bool nvs_save_combo(uint8_t slot, const GotchaCombo& combo) {
    if (slot >= COMBO_SLOT_COUNT) {
        return false;
    }
    GotchaCombo clean = combo;
    sanitize_combo(&clean);
    s_cached_combos[slot] = clean;

    const char* key = (slot == COMBO_SLOT_HEARTBEAT) ? "combo_hb" : "combo_pet";
    if (s_prefs.begin(NVS_NS, false)) {
        s_prefs.putBytes(key, &clean, sizeof(GotchaCombo));
        s_prefs.end();
    }
    return true;
}

void nvs_save_finder_phone(const char* phone) {
    if (!phone) {
        return;
    }
    memset(s_settings.finder_phone, 0, sizeof(s_settings.finder_phone));
    strncpy(s_settings.finder_phone, phone, sizeof(s_settings.finder_phone) - 1);
    if (s_prefs.begin(NVS_NS, false)) {
        s_prefs.putString("finder_ph", s_settings.finder_phone);
        s_prefs.end();
    }
}

uint8_t nvs_get_love_note_count() {
    return (s_cached_note_cnt > 20) ? 20 : s_cached_note_cnt;
}

bool nvs_get_love_note(uint8_t idx, char* out_buf, size_t maxlen) {
    if (!out_buf || maxlen == 0 || idx >= s_cached_note_cnt) return false;
    strncpy(out_buf, s_cached_notes[idx], maxlen - 1);
    out_buf[maxlen - 1] = '\0';
    return true;
}

bool nvs_save_love_note(uint8_t idx, const char* text) {
    if (!text || idx >= 20) return false;
    strncpy(s_cached_notes[idx], text, sizeof(s_cached_notes[idx]) - 1);
    s_cached_notes[idx][sizeof(s_cached_notes[idx]) - 1] = '\0';
    if (idx >= s_cached_note_cnt) {
        s_cached_note_cnt = idx + 1;
    }

    char key[16];
    snprintf(key, sizeof(key), "note_%u", idx);
    if (s_prefs.begin(NVS_NS, false)) {
        s_prefs.putString(key, s_cached_notes[idx]);
        s_prefs.putUChar("note_cnt", s_cached_note_cnt);
        s_prefs.end();
    }
    return true;
}

uint8_t nvs_get_decision_choice_count() {
    return s_cached_dec_cnt;
}

bool nvs_get_decision_choice(uint8_t idx, char* out_buf, size_t maxlen) {
    if (!out_buf || maxlen == 0 || idx >= s_cached_dec_cnt) return false;
    strncpy(out_buf, s_cached_choices[idx], maxlen - 1);
    out_buf[maxlen - 1] = '\0';
    return true;
}

bool nvs_save_decision_choices(uint8_t count, const char choices[8][16]) {
    if (count < 2) count = 2;
    if (count > 8) count = 8;
    s_cached_dec_cnt = count;
    for (uint8_t i = 0; i < count; i++) {
        strncpy(s_cached_choices[i], choices[i], sizeof(s_cached_choices[i]) - 1);
        s_cached_choices[i][sizeof(s_cached_choices[i]) - 1] = '\0';
    }

    if (s_prefs.begin(NVS_NS, false)) {
        s_prefs.putUChar("dec_cnt", count);
        for (uint8_t i = 0; i < count; i++) {
            char key[16];
            snprintf(key, sizeof(key), "dec_%u", i);
            s_prefs.putString(key, s_cached_choices[i]);
        }
        s_prefs.end();
    }
    return true;
}

uint8_t nvs_get_affection() {
    return s_cached_affection;
}

void nvs_save_affection(uint8_t val) {
    s_cached_affection = val;
    if (s_prefs.begin(NVS_NS, false)) {
        s_prefs.putUChar("pet_aff", val);
        s_prefs.end();
    }
}

uint32_t nvs_get_last_petted_sec() {
    return s_cached_last_petted_sec;
}

void nvs_save_last_petted_sec(uint32_t sec) {
    s_cached_last_petted_sec = sec;
    if (s_prefs.begin(NVS_NS, false)) {
        s_prefs.putUInt("pet_sec", sec);
        s_prefs.end();
    }
}

} // namespace lilbean
