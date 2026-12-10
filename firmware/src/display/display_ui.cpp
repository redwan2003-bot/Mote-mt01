#include "display/display_ui.h"
#include "display/gotcha_faces.h"
#include "display/oled_video_player.h"
#include "display/st7789_tft.h"
#include "battery/battery_monitor.h"
#include "net/server_monitor.h"
#include "board_config.h"
#include <Arduino.h>
#include <Wire.h>
#include <U8g2lib.h>
#include <math.h>
#include <stdio.h>
#include <string.h>
#include <time.h>

namespace lilbean {

// Headless 128x64 U8g2 virtual full-frame canvas (composited 2x onto the 1.69" ST7789V 280x240 RGB565 IPS TFT!)
class VirtualU8g2Canvas128x64 : public U8G2 {
public:
    VirtualU8g2Canvas128x64() : U8G2() {
        u8g2_Setup_ssd1306_128x64_noname_f(&u8g2, U8G2_R0, u8x8_byte_empty, u8x8_dummy_cb);
    }
};

static VirtualU8g2Canvas128x64 s_u8g2;
static bool s_display_ready = false;
static bool s_high_bright_pref = true;

// RGB565 Palette Constants for Tactile x DeerFlow IPS Theme
static constexpr uint16_t RGB565_PHOSPHOR_CREAM = 0xF79E; // Warm Phosphor White #F6F1EC
static constexpr uint16_t RGB565_OLED_ESPRESSO  = 0x1082; // Deep Espresso Black #121010
static constexpr uint16_t RGB565_CORAL_ROSE     = 0xFAD0; // Warm Coral Rose #FF5A6E
static constexpr uint16_t RGB565_SOS_RED        = 0xF8A4; // Signal Emergency Red
static constexpr uint16_t RGB565_MINT_CYAN      = 0x67EC; // Server / Telemetry Mint
static constexpr uint16_t RGB565_AMBER_GOLD     = 0xFD64; // Low Battery / Spinner Amber

// ============================================================================
// Clean-room Original XBM Artwork (LSB-first per U8g2 drawXBMP specification)
// ============================================================================

// Original 16x16 floating heart icon
static const uint8_t XBM_HEART_16X16[] PROGMEM = {
    0x00, 0x00, 0x38, 0x1c, 0x7c, 0x3e, 0xfe, 0x7f,
    0xfe, 0x7f, 0xff, 0xff, 0xff, 0xff, 0xfe, 0x7f,
    0xfc, 0x3f, 0xf8, 0x1f, 0xf0, 0x0f, 0xe0, 0x07,
    0xc0, 0x03, 0x80, 0x01, 0x00, 0x00, 0x00, 0x00
};

// Original 16x16 Zzz sleepy glyph
static const uint8_t XBM_ZZZ_16X16[] PROGMEM = {
    0x00, 0x00, 0xf0, 0x3f, 0x80, 0x31, 0x00, 0x18,
    0x00, 0x0c, 0x00, 0x06, 0xf0, 0x3f, 0x00, 0x00,
    0x7e, 0x00, 0x30, 0x00, 0x18, 0x00, 0x0c, 0x00,
    0x06, 0x00, 0x7e, 0x00, 0x00, 0x00, 0x00, 0x00
};

// Original 12x7 corner low-battery icon
static const uint8_t XBM_BAT_LOW_12X7[] PROGMEM = {
    0xff, 0x03,
    0x01, 0x06,
    0x05, 0x0e,
    0x05, 0x0e,
    0x05, 0x0e,
    0x01, 0x06,
    0xff, 0x03
};

static void draw_centered_str(int y, const char* str) {
    int w = static_cast<int>(s_u8g2.getStrWidth(str));
    int x = (128 - w) / 2;
    if (x < 0) x = 0;
    s_u8g2.drawStr(x, y, str);
}

static void draw_corner_low_bat() {
    s_u8g2.setDrawColor(1);
    s_u8g2.drawXBMP(114, 1, 12, 7, XBM_BAT_LOW_12X7);
}

static void render_ambient_sleep_page(uint32_t now_ms, uint8_t effective_shader) {
    gotcha_render_expression(s_u8g2, EXPR_SLEEPY, now_ms, 0, 0, false);

    // Drifting animated "Zzz" sleep bubbles in upper right
    s_u8g2.setDrawColor(1);
    uint32_t step = (now_ms / 1000) % 3;
    s_u8g2.setFont(u8g2_font_5x8_tf);
    s_u8g2.drawStr(102, 20, "z");
    if (step >= 1) s_u8g2.drawStr(109, 13, "Z");
    if (step >= 2) s_u8g2.drawStr(116, 7, "z");

    gotcha_apply_shader(s_u8g2, static_cast<GotchaShaderMode>(effective_shader), 0);
}

static void render_face_page(uint32_t now_ms, const UiRenderState& st) {
    uint8_t expr_id = st.mood;
    if (expr_id >= EXPR_COUNT) {
        expr_id = EXPR_GOTCHA_ZERO;
    }

    // Smooth 110ms squish-blink transition when expression changes
    static uint8_t  s_prev_expr = EXPR_GOTCHA_ZERO;
    static uint32_t s_morph_until_ms = 0;
    if (expr_id != s_prev_expr) {
        s_prev_expr = expr_id;
        s_morph_until_ms = now_ms + 110;
    }
    if (static_cast<int32_t>(s_morph_until_ms - now_ms) > 0) {
        expr_id = EXPR_BLINK;
    }

    // Living Idle Behavior Tree: autonomous curious glance & double-blink every ~7.5s
    int8_t idle_gx = 0;
    int8_t idle_gy = 0;
    uint32_t idle_cycle = now_ms % 7500u;
    if (idle_cycle >= 3200u && idle_cycle < 4100u) {
        idle_gx = 2; // Curious glance right
    } else if (idle_cycle >= 4100u && idle_cycle < 4900u) {
        idle_gx = -2; // Curious glance left
    } else if ((idle_cycle >= 6800u && idle_cycle < 6920u) ||
               (idle_cycle >= 7050u && idle_cycle < 7170u)) {
        expr_id = EXPR_BLINK; // Natural double-blink
    }

    // Voice-reactive bounce from INMP441 mic_rms
    if (st.mic_rms > 650) {
        idle_gy = static_cast<int8_t>(((now_ms / 75u) & 1u) ? -2 : 1);
    }

    gotcha_render_expression(
        s_u8g2,
        static_cast<MochiExpression>(expr_id),
        now_ms,
        static_cast<int8_t>(st.gaze_x + idle_gx),
        static_cast<int8_t>(st.gaze_y + idle_gy),
        !st.combo_playing
    );

    // Floating affection badges & particles
    s_u8g2.setDrawColor(1);
    if (st.is_pet_reacting) {
        int heart_x = 56 + static_cast<int>(sinf(static_cast<float>(now_ms) / 320.0f) * 3.0f);
        int heart_y = 1 + static_cast<int>(cosf(static_cast<float>(now_ms) / 420.0f) * 2.0f);
        s_u8g2.drawXBMP(heart_x, heart_y, 16, 16, XBM_HEART_16X16);
    } else if (expr_id == EXPR_SLEEPY || st.is_neglected) {
        s_u8g2.drawXBMP(110, 1, 16, 16, XBM_ZZZ_16X16);
    }

    gotcha_apply_shader(s_u8g2, static_cast<GotchaShaderMode>(st.effective_shader), 0);
}

static void render_clock_page(const UiRenderState& st) {
    s_u8g2.setDrawColor(1);
    if (!st.clock_synced) {
        s_u8g2.setFont(u8g2_font_6x12_tf);
        draw_centered_str(15, "LIL BEAN CLOCK");
        s_u8g2.setFont(u8g2_font_logisoso18_tn);
        uint32_t up = st.uptime_sec;
        char buf[12];
        snprintf(buf, sizeof(buf), "%02lu:%02lu",
                 static_cast<unsigned long>((up / 60) % 100),
                 static_cast<unsigned long>(up % 60));
        draw_centered_str(44, buf);
        s_u8g2.setFont(u8g2_font_5x8_tf);
        draw_centered_str(59, "Waiting BLE Time Sync");
        return;
    }

    time_t local_sec = static_cast<time_t>(st.epoch_sec + (static_cast<int64_t>(st.tz_offset_min) * 60));
    struct tm t{};
    gmtime_r(&local_sec, &t);

    int h12 = t.tm_hour % 12;
    if (h12 == 0) h12 = 12;
    const char* ampm = (t.tm_hour >= 12) ? "PM" : "AM";

    char time_buf[8];
    snprintf(time_buf, sizeof(time_buf), "%02d:%02d", h12, t.tm_min);

    s_u8g2.setFont(u8g2_font_logisoso24_tn);
    draw_centered_str(38, time_buf);

    s_u8g2.setFont(u8g2_font_6x10_tf);
    s_u8g2.drawStr(106, 14, ampm);

    static const char* DAYS[] = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};
    static const char* MONS[] = {"Jan", "Feb", "Mar", "Apr", "May", "Jun",
                                 "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
    char date_buf[24];
    snprintf(date_buf, sizeof(date_buf), "%s, %s %02d",
             DAYS[t.tm_wday % 7], MONS[t.tm_mon % 12], t.tm_mday);
    s_u8g2.setFont(u8g2_font_7x13B_tf);
    draw_centered_str(58, date_buf);
}

static void render_status_page(const UiRenderState& st) {
    s_u8g2.setDrawColor(1);
    s_u8g2.drawBox(0, 0, 128, 12);
    s_u8g2.setDrawColor(0);
    s_u8g2.setFont(u8g2_font_6x10_tf);
    s_u8g2.drawStr(4, 10, "LIL BEAN STATUS");

    s_u8g2.setDrawColor(1);
    s_u8g2.setFont(u8g2_font_6x10_tf);

    char line[32];
    snprintf(line, sizeof(line), "BLE: %s",
             st.owner_authenticated ? "Owner Auth" :
             (st.owner_bonded ? "Bonded Away" : "Unpaired"));
    s_u8g2.drawStr(2, 24, line);

    if (st.battery_state == BAT_STATE_UNKNOWN) {
        snprintf(line, sizeof(line), "BAT: Unknown");
    } else {
        uint8_t pct = battery_mv_to_percentage(st.battery_mv);
        snprintf(line, sizeof(line), "BAT: %u%% (%umV %s)",
                 pct,
                 st.battery_mv,
                 st.battery_state == BAT_STATE_LOW ? "LOW" : "OK");
    }
    s_u8g2.drawStr(2, 36, line);

    const char* slot_str = (st.active_ota_slot == 0) ? "ota_0" :
                           (st.active_ota_slot == 1) ? "ota_1" : "?";
    snprintf(line, sizeof(line), "FW: v%s [%s]", LILBEAN_FW_VERSION_STR, slot_str);
    s_u8g2.drawStr(2, 48, line);

    snprintf(line, sizeof(line), "ID: %s", st.ble_name ? st.ble_name : "Lil Bean");
    s_u8g2.drawStr(2, 60, line);
}

static void render_server_page(const UiRenderState& st) {
    ServerSnapshot srv{};
    server_monitor_get_snapshot(&srv);

    s_u8g2.setDrawColor(1);
    s_u8g2.drawBox(0, 0, 128, 12);
    s_u8g2.setDrawColor(0);
    s_u8g2.setFont(u8g2_font_6x10_tf);

    char hdr[28];
    const char* subNames[] = {"OVERVIEW", "GRAPH", "GPU/DCK", "WEB"};
    snprintf(hdr, sizeof(hdr), "SRV: %s [%s]",
             srv.host[0] ? srv.host : "UNSET",
             subNames[st.server_subpage % 4]);
    s_u8g2.drawStr(3, 10, hdr);
    s_u8g2.setDrawColor(1);

    if (!srv.configured) {
        s_u8g2.setFont(u8g2_font_6x10_tf);
        draw_centered_str(32, "Configure WiFi &");
        draw_centered_str(44, "Server in App STUDIO");
        return;
    }

    if (!srv.wifi_connected) {
        s_u8g2.setFont(u8g2_font_6x10_tf);
        draw_centered_str(34, "Connecting Wi-Fi...");
        draw_centered_str(48, "On-Demand Mode");
        return;
    }

    char line[32];
    switch (st.server_subpage % 4) {
        case 1: { // 30-Min CPU/RAM Sparkline
            s_u8g2.drawFrame(4, 16, 120, 38);
            if (srv.hist_count > 1) {
                for (uint8_t i = 1; i < srv.hist_count; ++i) {
                    int x0 = 6 + ((i - 1) * 116) / 29;
                    int x1 = 6 + (i * 116) / 29;
                    int y0 = 52 - (srv.cpu_hist[i - 1] * 34) / 100;
                    int y1 = 52 - (srv.cpu_hist[i] * 34) / 100;
                    s_u8g2.drawLine(x0, y0, x1, y1);
                }
            }
            s_u8g2.setFont(u8g2_font_5x8_tf);
            snprintf(line, sizeof(line), "CPU:%u%% RAM:%u%%", srv.cpu_pct, srv.ram_pct);
            draw_centered_str(63, line);
            break;
        }
        case 2: { // GPU & Docker Containers
            s_u8g2.setFont(u8g2_font_6x10_tf);
            if (srv.gpu_pct != 0xFF) {
                snprintf(line, sizeof(line), "GPU: %u%% (%dC)", srv.gpu_pct, srv.gpu_temp_c);
            } else {
                snprintf(line, sizeof(line), "GPU: None");
            }
            s_u8g2.drawStr(4, 28, line);
            snprintf(line, sizeof(line), "Docker: %u/%u Up", srv.docker_running, srv.docker_total);
            s_u8g2.drawStr(4, 42, line);
            snprintf(line, sizeof(line), "Issues: %u", srv.docker_problems);
            s_u8g2.drawStr(4, 56, line);
            break;
        }
        case 3: { // Web Latency & Status
            s_u8g2.setFont(u8g2_font_6x10_tf);
            snprintf(line, sizeof(line), "HTTP: %u", srv.web_status);
            s_u8g2.drawStr(4, 30, line);
            snprintf(line, sizeof(line), "Ping: %u ms", srv.web_latency_ms);
            s_u8g2.drawStr(4, 44, line);
            s_u8g2.setFont(u8g2_font_5x8_tf);
            draw_centered_str(61, "1x Tap: Next Card");
            break;
        }
        case 0:
        default: { // Overview
            s_u8g2.setFont(u8g2_font_6x10_tf);
            snprintf(line, sizeof(line), "STAT: %s", srv.online ? "ONLINE" : "OFFLINE");
            s_u8g2.drawStr(4, 25, line);
            snprintf(line, sizeof(line), "CPU %u%%  RAM %u%%", srv.cpu_pct, srv.ram_pct);
            s_u8g2.drawStr(4, 38, line);
            snprintf(line, sizeof(line), "TEMP: %dC  DCK: %u/%u",
                     srv.temp_c, srv.docker_running, srv.docker_total);
            s_u8g2.drawStr(4, 51, line);
            s_u8g2.setFont(u8g2_font_5x8_tf);
            draw_centered_str(62, "1x Tap: Graph / GPU");
            break;
        }
    }
}

static void render_love_note_page(const UiRenderState& st) {
    s_u8g2.setDrawColor(1);
    s_u8g2.drawRFrame(2, 2, 124, 60, 4);
    s_u8g2.setFont(u8g2_font_6x10_tf);

    char hdr[24];
    if (st.note_total > 0) {
        snprintf(hdr, sizeof(hdr), "Love Note #%u/%u", st.note_idx + 1, st.note_total);
    } else {
        snprintf(hdr, sizeof(hdr), "Love Notes");
    }
    draw_centered_str(13, hdr);
    s_u8g2.drawHLine(8, 16, 112);

    if (!st.current_note || strlen(st.current_note) == 0) {
        s_u8g2.setFont(u8g2_font_6x10_tf);
        draw_centered_str(34, "Write love notes");
        draw_centered_str(46, "in companion app! <3");
    } else {
        const char* txt = st.current_note;
        size_t len = strlen(txt);
        if (len <= 15) {
            s_u8g2.setFont(u8g2_font_7x14B_tf);
            draw_centered_str(38, txt);
        } else {
            char line1[24] = {0};
            char line2[32] = {0};
            size_t split = 15;
            for (size_t i = (len > 16 ? 16 : len); i > 4; i--) {
                if (txt[i] == ' ') { split = i; break; }
            }
            strncpy(line1, txt, split);
            line1[split] = '\0';
            const char* rest = txt + split + (txt[split] == ' ' ? 1 : 0);
            strncpy(line2, rest, sizeof(line2) - 1);
            s_u8g2.setFont(u8g2_font_6x12_tf);
            draw_centered_str(32, line1);
            draw_centered_str(46, line2);
        }
    }
    s_u8g2.setFont(u8g2_font_5x7_tf);
    draw_centered_str(58, "1x Tap: Next Note");
}

static void render_decision_maker_page(uint32_t now_ms, const UiRenderState& st) {
    s_u8g2.setDrawColor(1);
    s_u8g2.setFont(u8g2_font_6x10_tf);
    draw_centered_str(12, "DATE DECISION MAKER");
    s_u8g2.drawHLine(10, 15, 108);

    s_u8g2.drawRFrame(8, 19, 112, 28, 5);
    s_u8g2.setFont(u8g2_font_7x14B_tf);
    if (st.decision_spinning) {
        const char* SPINS[] = {"* * *", "> SPINNING <", "~ ROLLING ~", "??? ??? ???"};
        draw_centered_str(38, SPINS[(now_ms / 120) % 4]);
    } else {
        char item_buf[24];
        snprintf(item_buf, sizeof(item_buf), "> %s <", st.current_decision ? st.current_decision : "Pizza");
        draw_centered_str(38, item_buf);
    }

    s_u8g2.setFont(u8g2_font_5x8_tf);
    draw_centered_str(58, "1x Tap to Spin!");
}

static void render_heartbeat_animation(uint32_t now_ms, const UiRenderState& st) {
    s_u8g2.setDrawColor(1);
    float pulse = fabsf(sinf(static_cast<float>(now_ms) / 140.0f));
    int heart_y = 6 + static_cast<int>(pulse * 4.0f);
    s_u8g2.drawXBMP(56, heart_y, 16, 16, XBM_HEART_16X16);

    int r1 = 12 + static_cast<int>(pulse * 8.0f);
    int r2 = 18 + static_cast<int>(pulse * 12.0f);
    s_u8g2.drawCircle(64, heart_y + 8, r1);
    s_u8g2.drawCircle(64, heart_y + 8, r2);

    s_u8g2.setFont(u8g2_font_7x13B_tf);
    if (st.heartbeat_return_active) {
        draw_centered_str(49, "Heartbeat Sent! <3");
    } else {
        draw_centered_str(49, "Heartbeat from Tatai");
    }
    s_u8g2.setFont(u8g2_font_5x8_tf);
    draw_centered_str(61, "2x Tap to Send Back");
}

static void render_nightlight_screen(const UiRenderState& st) {
    // 100% solid full white floodlight
    s_u8g2.setDrawColor(1);
    s_u8g2.drawBox(0, 0, 128, 64);

    // Subtle dark countdown in corner
    s_u8g2.setDrawColor(0);
    s_u8g2.setFont(u8g2_font_5x8_tf);
    char buf[12];
    snprintf(buf, sizeof(buf), "%us", st.nightlight_seconds_left);
    s_u8g2.drawStr(106, 61, buf);
}

static void render_finder_screen(const UiRenderState& st) {
    // Priority screen: EXACTLY 3 centered lines
    // Line 1: "Lost Lil Bean"
    // Line 2: Phone Number (dynamic centering and width protection)
    // Line 3: "Call me ASAP"
    s_u8g2.setDrawColor(1);

    s_u8g2.setFont(u8g2_font_7x13B_tf);
    draw_centered_str(16, "Lost Lil Bean");

    const char* phone = (st.finder_phone && st.finder_phone[0] != '\0')
                            ? st.finder_phone
                            : DEFAULT_FINDER_PHONE;
    s_u8g2.setFont(u8g2_font_9x15B_tf);
    int w = static_cast<int>(s_u8g2.getStrWidth(phone));
    if (w > 124) {
        s_u8g2.setFont(u8g2_font_7x13B_tf);
    }
    draw_centered_str(38, phone);

    s_u8g2.setFont(u8g2_font_7x13B_tf);
    draw_centered_str(57, "Call me ASAP");
}

static void render_low_bat_alert() {
    s_u8g2.setDrawColor(1);
    // Clean-room sleepy eyes above message
    s_u8g2.drawRBox(22, 10, 32, 22, 6);
    s_u8g2.drawRBox(74, 10, 32, 22, 6);
    s_u8g2.setDrawColor(0);
    s_u8g2.drawBox(20, 8, 36, 13);
    s_u8g2.drawBox(72, 8, 36, 13);
    s_u8g2.setDrawColor(1);

    s_u8g2.drawXBMP(108, 4, 16, 16, XBM_ZZZ_16X16);
    s_u8g2.setFont(u8g2_font_7x13B_tf);
    draw_centered_str(52, "Bean Needs Juice");
}

static void render_onboarding(uint32_t now_ms, const UiRenderState& st) {
    s_u8g2.setDrawColor(1);
    s_u8g2.setFont(u8g2_font_7x13B_tf);
    draw_centered_str(15, "Lil Bean Setup");

    s_u8g2.setFont(u8g2_font_6x10_tf);
    draw_centered_str(31, st.ble_name ? st.ble_name : "Lil Bean");

    if (st.pairing_window_open) {
        uint32_t sec = (st.pairing_remaining_ms + 999) / 1000;
        char buf[28];
        snprintf(buf, sizeof(buf), "Pair in App (%lus)", static_cast<unsigned long>(sec));
        draw_centered_str(46, buf);
        if ((now_ms / 500) % 2 == 0) {
            s_u8g2.drawDisc(64, 57, 3);
        } else {
            s_u8g2.drawCircle(64, 57, 3);
        }
    } else {
        draw_centered_str(46, "Unpaired");
        draw_centered_str(59, "4x Tap to Pair");
    }
}

static void render_passkey_screen(const UiRenderState& st) {
    s_u8g2.setDrawColor(1);
    s_u8g2.setFont(u8g2_font_6x12_tf);
    draw_centered_str(14, "PAIRING PASSKEY");

    char pk[10];
    snprintf(pk, sizeof(pk), "%06lu", static_cast<unsigned long>(st.passkey % 1000000));
    s_u8g2.setFont(u8g2_font_logisoso24_tn);
    draw_centered_str(44, pk);

    s_u8g2.setFont(u8g2_font_6x10_tf);
    draw_centered_str(60, "Enter on Phone");
}

static void render_ota_screen(const UiRenderState& st) {
    s_u8g2.setDrawColor(1);
    char line[32];

    if (st.device_mode == MODE_OTA_CONFIRM_WAIT) {
        uint32_t major = st.ota_target_version / 10000;
        uint32_t minor = (st.ota_target_version / 100) % 100;
        uint32_t patch = st.ota_target_version % 100;
        snprintf(line, sizeof(line), "Update v%lu.%lu.%lu?",
                 static_cast<unsigned long>(major),
                 static_cast<unsigned long>(minor),
                 static_cast<unsigned long>(patch));
        s_u8g2.setFont(u8g2_font_7x13B_tf);
        draw_centered_str(16, line);

        s_u8g2.setFont(u8g2_font_6x10_tf);
        draw_centered_str(33, "Hold touch 1.5s");
        draw_centered_str(46, "1x tap to cancel");

        uint32_t rem = st.ota_confirm_remaining_ms;
        int bar_w = static_cast<int>((rem * 108ULL) / OTA_CONFIRM_TIMEOUT_MS);
        if (bar_w < 0) bar_w = 0;
        if (bar_w > 108) bar_w = 108;
        s_u8g2.drawFrame(10, 53, 108, 7);
        if (bar_w > 2) s_u8g2.drawBox(11, 54, bar_w - 2, 5);
        return;
    }

    if (st.device_mode == MODE_OTA_RECEIVING) {
        s_u8g2.setFont(u8g2_font_7x13B_tf);
        draw_centered_str(16, "Updating...");

        uint32_t pct = (st.ota_total_bytes > 0)
                           ? ((st.ota_rx_bytes * 100ULL) / st.ota_total_bytes)
                           : 0;
        if (pct > 100) pct = 100;
        snprintf(line, sizeof(line), "%lu%%", static_cast<unsigned long>(pct));
        s_u8g2.setFont(u8g2_font_6x12_tf);
        draw_centered_str(33, line);

        s_u8g2.drawFrame(10, 42, 108, 12);
        int fill_w = static_cast<int>((pct * 104) / 100);
        if (fill_w > 0) {
            s_u8g2.drawBox(12, 44, fill_w, 8);
        }
        return;
    }

    if (st.device_mode == MODE_OTA_VERIFYING) {
        s_u8g2.setFont(u8g2_font_7x13B_tf);
        draw_centered_str(26, "Verifying...");
        s_u8g2.setFont(u8g2_font_6x10_tf);
        draw_centered_str(44, "SHA-256 & ECDSA");
        return;
    }

    if (st.device_mode == MODE_OTA_REBOOTING) {
        s_u8g2.setFont(u8g2_font_7x13B_tf);
        draw_centered_str(26, "Update Verified!");
        s_u8g2.setFont(u8g2_font_6x10_tf);
        draw_centered_str(44, "Rebooting...");
    }
}

bool display_init(bool high_brightness) {
    s_high_bright_pref = high_brightness;
    // Keep I2C initialized on GPIO8/GPIO9 for the MPU6050 6-axis IMU!
    Wire.begin(PIN_I2C_SDA, PIN_I2C_SCL);
    Wire.setClock(400000);

    // Initialize virtual 128x64 U8g2 canvas + physical 1.69" ST7789V 240x280 SPI TFT
    s_u8g2.initDisplay();
    s_u8g2.clearBuffer();
    s_display_ready = st7789_tft_init(high_brightness);
    return s_display_ready;
}

void display_set_brightness(bool high_brightness) {
    s_high_bright_pref = high_brightness;
    if (!s_display_ready) return;
    st7789_tft_set_backlight(high_brightness ? 245 : 85);
}

bool display_is_i2c_ok() {
    return s_display_ready;
}

void display_render_boot_frame(uint32_t elapsed_ms) {
    if (!s_display_ready) return;
    static constexpr const char* LINE1 = "Pretty girl";
    static constexpr const char* LINE2 = "Tatai";
    const size_t total_chars = strlen(LINE1);

    s_u8g2.clearBuffer();
    s_u8g2.setDrawColor(1);

    // Letter-by-letter reveal of "Pretty girl" (~95ms per letter)
    size_t visible = (elapsed_ms / 95) + 1;
    if (visible > total_chars) visible = total_chars;

    char partial[16];
    memcpy(partial, LINE1, visible);
    partial[visible] = '\0';

    s_u8g2.setFont(u8g2_font_7x14B_tf);
    int full_w = static_cast<int>(s_u8g2.getStrWidth(LINE1));
    int start_x = (128 - full_w) / 2;
    s_u8g2.drawStr(start_x, 26, partial);

    // Animated "Tatai" reveal underneath once "Pretty girl" finishes (~1050ms+)
    if (elapsed_ms >= 1050) {
        uint32_t sub_t = elapsed_ms - 1050;
        int target_y = 48;
        int y_off = 0;
        if (sub_t < 350) {
            y_off = static_cast<int>((350 - sub_t) / 22);
        } else if (sub_t < 550) {
            y_off = (sub_t < 450) ? -2 : 0;
        }

        s_u8g2.setFont(u8g2_font_9x15B_tf);
        draw_centered_str(target_y + y_off, LINE2);

        if (sub_t >= 400) {
            s_u8g2.drawXBMP(92, 34, 16, 16, XBM_HEART_16X16);
        }
    }

    st7789_tft_present_u8g2_frame(
        s_u8g2.getBufferPtr(),
        RGB565_PHOSPHOR_CREAM,
        RGB565_OLED_ESPRESSO,
        RGB565_CORAL_ROSE,
        "LIL BEAN LB-01",
        "BOOT",
        "PRETTY GIRL TATAI",
        false
    );
}

static void flush_to_st7789(const UiRenderState& st) {
    // Dynamic PWM backlight power saving:
    //  - Nightlight Torch: 100% (255)
    //  - Ambient 80 MHz Sleep: dimmed eco glow (22 / 255 -> saves ~88% IPS backlight current!)
    //  - Normal Active: user preference (245 high / 85 low)
    if (st.nightlight_active) {
        st7789_tft_set_backlight(255);
    } else if (st.is_ambient_sleep) {
        st7789_tft_set_backlight(22);
    } else {
        st7789_tft_set_backlight(s_high_bright_pref ? 245 : 85);
    }

    uint16_t fg = RGB565_PHOSPHOR_CREAM;
    uint16_t accent = RGB565_CORAL_ROSE;
    const char* bot_hud = "01 // POOKIE COMPANION";

    if (st.sos_active || st.device_mode == MODE_FINDER_LOST) {
        fg = RGB565_SOS_RED;
        accent = RGB565_SOS_RED;
        bot_hud = "! EMERGENCY LOST / SOS !";
    } else if (st.heartbeat_active || st.heartbeat_return_active) {
        fg = RGB565_CORAL_ROSE;
        bot_hud = "HEARTBEAT SYNC * TATAI";
    } else if (st.device_mode == MODE_LOW_BAT_ALERT) {
        fg = RGB565_AMBER_GOLD;
        accent = RGB565_AMBER_GOLD;
        bot_hud = "BEAN NEEDS JUICE";
    } else if (st.page == PAGE_SERVER) {
        fg = RGB565_MINT_CYAN;
        accent = RGB565_MINT_CYAN;
        bot_hud = "11 // SERVER TRACKER IOT";
    } else if (st.page == PAGE_LOVE_ANIM) {
        bot_hud = "12 // OLED VIDEO STREAM";
    } else if (st.page == PAGE_NOTE) {
        fg = RGB565_CORAL_ROSE;
        bot_hud = "04 // SECRET LOVE NOTES";
    } else if (st.page == PAGE_DECISION) {
        fg = RGB565_AMBER_GOLD;
        bot_hud = "05 // DATE SPINNER";
    } else if (st.page == PAGE_CLOCK) {
        bot_hud = "LIL BEAN CLOCK";
    } else if (st.page == PAGE_STATUS) {
        bot_hud = "SYSTEM TELEMETRY";
    } else if (st.is_ambient_sleep) {
        bot_hud = "SLEEP 80MHZ ECO";
    } else if (st.page == PAGE_FACE) {
        // Per-Expression ST7789V RGB565 Color Moods
        switch (st.mood) {
            case EXPR_HAPPY:
            case EXPR_WINK:
            case EXPR_AWAKE:
                fg = RGB565_CORAL_ROSE;
                break;
            case EXPR_STAR_EYES:
            case EXPR_SPARKLE_PUPIL:
                fg = RGB565_AMBER_GOLD;
                break;
            case EXPR_GOTCHA_ZERO:
            case EXPR_WINGED_MECHA:
            case EXPR_CYBER_SHADES:
            case EXPR_ROBO_SLITS:
                fg = RGB565_MINT_CYAN;
                break;
            case EXPR_FLAME_CROWN:
            case EXPR_MECHA_TRIANGLES:
                fg = RGB565_SOS_RED;
                break;
            default:
                fg = RGB565_PHOSPHOR_CREAM;
                break;
        }
    }

    const char* left_hud = st.owner_authenticated ? "BLE LINKED * TATAI" :
                           (st.pairing_window_open ? "PAIRING OPEN" : "STANDALONE * TATAI");
    char right_hud[20];
    if (st.battery_state != BAT_STATE_UNKNOWN && st.battery_mv > 0) {
        snprintf(right_hud, sizeof(right_hud), "%uMV", static_cast<unsigned>(st.battery_mv));
    } else {
        snprintf(right_hud, sizeof(right_hud), "500MAH");
    }

    st7789_tft_present_u8g2_frame(
        s_u8g2.getBufferPtr(),
        fg,
        RGB565_OLED_ESPRESSO,
        accent,
        left_hud,
        right_hud,
        bot_hud,
        st.nightlight_active
    );
}

void display_render(uint32_t now_ms, const UiRenderState& st) {
    if (!s_display_ready) {
        return;
    }

    s_u8g2.clearBuffer();

    // 0. Nightlight floodlight mode (ultimate visual priority -> full 280x240 pure white torch!)
    if (st.nightlight_active) {
        render_nightlight_screen(st);
        flush_to_st7789(st);
        return;
    }

    // 0.5. Acoustic Emergency SOS Screen
    if (st.sos_active && st.sos_trigger_type == 1) {
        s_u8g2.setDrawColor(1);
        s_u8g2.setFont(u8g2_font_7x13B_tf);
        draw_centered_str(18, "! EMERGENCY SOS !");
        s_u8g2.setFont(u8g2_font_6x10_tf);
        draw_centered_str(36, "Alerting Contact...");
        draw_centered_str(52, "GPS & Call Sent");
        flush_to_st7789(st);
        return;
    }

    // 1. Heartbeat animation (incoming from phone or return from tap)
    if (st.heartbeat_active || st.heartbeat_return_active) {
        render_heartbeat_animation(now_ms, st);
        flush_to_st7789(st);
        return;
    }

    // 2. OTA modal states have highest priority
    if (st.device_mode == MODE_OTA_CONFIRM_WAIT ||
        st.device_mode == MODE_OTA_RECEIVING ||
        st.device_mode == MODE_OTA_VERIFYING ||
        st.device_mode == MODE_OTA_REBOOTING) {
        render_ota_screen(st);
    }
    // 3. Passkey display / pairing complete modal
    else if (st.passkey_active) {
        render_passkey_screen(st);
    } else if (st.pair_success_active) {
        s_u8g2.setDrawColor(1);
        s_u8g2.drawXBMP(56, 8, 16, 16, XBM_HEART_16X16);
        s_u8g2.setFont(u8g2_font_7x13B_tf);
        draw_centered_str(44, "Paired! <3");
    }
    // 4. Finder screen (priority over low-battery animation!)
    else if (st.device_mode == MODE_FINDER_LOST) {
        render_finder_screen(st);
    }
    // 5. Temporary OTA error banner
    else if (st.ota_error_banner_active) {
        s_u8g2.setDrawColor(1);
        s_u8g2.setFont(u8g2_font_7x13B_tf);
        draw_centered_str(26, "OTA Failed");
        char err_buf[24];
        snprintf(err_buf, sizeof(err_buf), "Code: %u", st.ota_error_code);
        s_u8g2.setFont(u8g2_font_6x10_tf);
        draw_centered_str(44, err_buf);
    }
    // 6. PING_FIND ("Here! <3")
    else if (st.ping_active) {
        s_u8g2.setDrawColor(1);
        s_u8g2.drawXBMP(56, 8, 16, 16, XBM_HEART_16X16);
        s_u8g2.setFont(u8g2_font_9x15B_tf);
        draw_centered_str(46, "Here! <3");
    }
    // 7. First-entry low-battery alert ("Bean Needs Juice")
    else if (st.device_mode == MODE_LOW_BAT_ALERT) {
        render_low_bat_alert();
    }
    // 8. Unpaired onboarding screen (unless user tapped to peek pages)
    else if (st.device_mode == MODE_ONBOARDING) {
        render_onboarding(now_ms, st);
    }
    // 9. Everyday pages (Face / Love Notes / Decision Maker / Clock / Status)
    else {
        switch (st.page) {
            case PAGE_NOTE:
                render_love_note_page(st);
                break;
            case PAGE_DECISION:
                render_decision_maker_page(now_ms, st);
                break;
            case PAGE_CLOCK:
                render_clock_page(st);
                break;
            case PAGE_STATUS:
                render_status_page(st);
                break;
            case PAGE_SERVER:
                render_server_page(st);
                break;
            case PAGE_LOVE_ANIM:
                oled_video_render(s_u8g2, now_ms);
                break;
            case PAGE_FACE:
            default:
                if (st.is_ambient_sleep) {
                    render_ambient_sleep_page(now_ms, st.effective_shader);
                } else {
                    render_face_page(now_ms, st);
                }
                break;
        }
    }

    // Persistent small corner low-battery icon whenever battery is LOW
    // (drawn on Finder screen and everyday pages, omitted on full-width modal bars)
    if (st.battery_state == BAT_STATE_LOW &&
        st.device_mode != MODE_LOW_BAT_ALERT &&
        st.device_mode != MODE_OTA_CONFIRM_WAIT &&
        st.device_mode != MODE_OTA_RECEIVING &&
        !st.passkey_active) {
        draw_corner_low_bat();
    }

    // Small pairing-window pill when bonded & re-pair window opened via 4x tap
    if (st.pairing_window_open && st.owner_bonded &&
        !st.passkey_active && !st.pair_success_active &&
        st.device_mode != MODE_OTA_CONFIRM_WAIT &&
        st.device_mode != MODE_OTA_RECEIVING) {
        s_u8g2.setDrawColor(1);
        s_u8g2.setFont(u8g2_font_5x8_tf);
        char pbuf[16];
        snprintf(pbuf, sizeof(pbuf), "PAIR %lus",
                 static_cast<unsigned long>((st.pairing_remaining_ms + 999) / 1000));
        s_u8g2.drawStr(2, 8, pbuf);
    }

    // Discreet stealth dot in top right corner for silent touch SOS
    if (st.sos_active && st.sos_trigger_type == 2) {
        s_u8g2.setDrawColor(1);
        s_u8g2.drawDisc(124, 4, 2);
    }

    flush_to_st7789(st);
}

uint16_t display_measure_finder_line2_width(const char* text) {
    s_u8g2.setFont(u8g2_font_9x15B_tf);
    return s_u8g2.getStrWidth(text);
}

} // namespace lilbean
