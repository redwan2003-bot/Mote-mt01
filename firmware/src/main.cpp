#include <Arduino.h>
#include "board_config.h"
#include "protocol.h"
#include "storage/nvs_store.h"
#include "battery/battery_monitor.h"
#include "input/touch_input.h"
#include "input/mpu6050_motion.h"
#include "input/hlk_zw111.h"
#include "input/haptic_motor.h"
#include "net/server_monitor.h"
#include "diag/hil_sim.h"
static MoteRitualState s_rituals;
#include "display/display_ui.h"
#include "ota/ota_manager.h"
#include "ble/ble_service.h"
#include "audio/mic_inmp441.h"
#include "audio/speaker_max98357.h"
#include "diag/hardware_diag.h"
#include "app_state.h"

namespace {

uint32_t s_last_render_ms = 0;

void refresh_ui_now() {
    uint32_t now = millis();
    lilbean::UiRenderState ui{};
    lilbean::app_state_fill_ui_state(now, &ui);
    lilbean::display_render(now, ui);
    s_last_render_ms = now;
}

} // namespace

void setup() {
    Serial.begin(115200);
    mote_rituals_init(&s_rituals);
    hil_sim_init();
    log_i("[MAIN] Setup start, free heap: %u", ESP.getFreeHeap());

    // 1. Initialize NVS & load persisted settings/owner first
    bool nvs_ok = lilbean::nvs_store_init() && lilbean::nvs_store_self_test();
    lilbean::app_state_init(false);
    log_i("[MAIN] NVS & AppState ready, free heap: %u", ESP.getFreeHeap());

    // 2. Early OLED, MPU6050 (runtime probe), haptic motor, & touch initialization
    bool oled_ok = lilbean::display_init(lilbean::nvs_get_settings().high_brightness);
    lilbean::mpu6050_init();
    lilbean::fp_init();
    lilbean::haptic_init();
    lilbean::server_monitor_init();
    lilbean::touch_init();
    log_i("[MAIN] Display & Touch ready, free heap: %u", ESP.getFreeHeap());

    // 3. Initialize OTA metadata, battery monitor, full-duplex I2S mic+speaker, and BLE immediately
    lilbean::ota_init(lilbean::ble_service_notify_ota_ack, refresh_ui_now);
    lilbean::battery_init();
    lilbean::mic_init();
    lilbean::speaker_play(lilbean::SPEAKER_CUE_BOOT);
    log_i("[MAIN] OTA, Battery, Mic & Speaker ready, free heap: %u", ESP.getFreeHeap());

    bool ble_ok = lilbean::ble_service_init();
    log_i("[MAIN] BLE init finished (ok=%d), free heap: %u", ble_ok, ESP.getFreeHeap());

    // 4. Rollback pending-verify local self-check
    lilbean::ota_run_boot_self_check(nvs_ok, oled_ok, ble_ok);
    lilbean::hardware_diag_init();

    // 5. Cold boot reveal: "Pretty girl" letter-by-letter + animated "Sumu"
    //    Also detects a continuous 2.5s hold at boot for physical re-pair window.
    bool boot_hold_continuous = (digitalRead(PIN_TOUCH) == HIGH);
    bool boot_repair_requested = false;
    uint32_t boot_start = millis();

    while (millis() - boot_start < 2600) {
        uint32_t now = millis();
        uint32_t elapsed = now - boot_start;

        if (digitalRead(PIN_TOUCH) != HIGH) {
            boot_hold_continuous = false;
        } else if (boot_hold_continuous && elapsed >= BOOT_REPAIR_HOLD_MS) {
            boot_repair_requested = true;
        }

        lilbean::display_render_boot_frame(elapsed);
        lilbean::speaker_poll(now);
        lilbean::ble_service_poll(now);
        delay(35);
    }

    // 6. Initialize application state machine & touch baseline
    lilbean::app_state_init(boot_repair_requested);
    lilbean::touch_reset();

    // Runtime sanity check for Finder line 2 width (< 128px)
    uint16_t w = lilbean::display_measure_finder_line2_width(lilbean::DEFAULT_FINDER_PHONE);
    Serial.printf("[UI] Finder Line 2 ('%s') width = %u px\n",
                  lilbean::DEFAULT_FINDER_PHONE, w);

    refresh_ui_now();
}

void loop() {
    static uint32_t s_last_alive_ms = 0;
    uint32_t now = millis();
    hil_sim_poll(&s_rituals, now);
    mote_rituals_poll(&s_rituals, now);
    int raw_pin = digitalRead(PIN_TOUCH);

    static int s_prev_raw = -1;
    if (raw_pin != s_prev_raw) {
        s_prev_raw = raw_pin;
        log_i("[PIN10] GPIO10 = %d (pressed=%d)", raw_pin, (int)lilbean::touch_is_pressed());
    }

    if (now - s_last_alive_ms >= 1000) {
        s_last_alive_ms = now;
        log_i("[MAIN] Loop! uptime=%lu s, free heap=%u | Bat=%u mV | Touch=%d | RawPin10=%d",
              (unsigned long)(now / 1000),
              ESP.getFreeHeap(),
              lilbean::battery_get_mv(),
              (int)lilbean::touch_is_pressed(),
              raw_pin);
    }

    lilbean::DeviceMode mode = lilbean::app_state_get_device_mode();
    bool modal_ota = (mode == lilbean::MODE_OTA_CONFIRM_WAIT);

    // 1. Service touch input throughout all animations
    lilbean::TouchEvent evt = lilbean::touch_poll(now, modal_ota);
    if (evt != lilbean::TOUCH_EVT_NONE) {
        log_i("[INPUT] Touch Event: %d (pressed=%d, raw7=%d)", (int)evt, (int)lilbean::touch_is_pressed(), raw_pin);
        lilbean::app_state_handle_touch(evt, now);
    }

    // 2. Service battery monitor, MPU6050 motion, mic audio, OTA state/flash, BLE, and app state
    lilbean::battery_poll(now);
    lilbean::mpu6050_poll(now);
    if (lilbean::mpu6050_consume_shake()) {
        log_i("[MPU6050] Shake detected -> EXPR_HYPNOTIC_RINGS!");
        lilbean::app_state_on_motion_shake(now);
    } else if (lilbean::mpu6050_consume_upside_down()) {
        log_i("[MPU6050] Upside-down detected -> Startled reaction!");
        lilbean::app_state_on_motion_upside_down(now);
    } else if (lilbean::mpu6050_consume_nudge()) {
        lilbean::app_state_on_motion_nudge(now);
    }

    lilbean::mic_poll(now);
    if (lilbean::mic_consume_sound_detected()) {
        lilbean::app_state_wake_up(now);
    }
    if (lilbean::mic_consume_blow_detected()) {
        if (lilbean::app_state_is_feature_enabled(lilbean::FEAT_FLAG_MIC_BLOW_PET)) {
            log_i("[MIC] Blow/Clap detected! Triggering Gotcha sparkle/star reaction!");
            lilbean::app_state_on_mic_clap(now);
        }
    }
    if (lilbean::mic_consume_distress_detected()) {
        if (lilbean::app_state_is_feature_enabled(lilbean::FEAT_FLAG_EMERGENCY_SOS)) {
            log_w("[MAIN] Voice distress detected! Triggering Personal Security SOS!");
            lilbean::app_state_wake_up(now);
            lilbean::app_state_trigger_sos(1); // 1 = Acoustic voice trigger
        }
    }
    lilbean::ota_poll(now);
    lilbean::ble_service_poll(now);
    lilbean::haptic_poll(now);
    lilbean::speaker_poll(now);
    lilbean::fp_poll(now);
    {
        uint16_t fp_slot = 0;
        lilbean::FingerprintEvent fpe = lilbean::fp_consume_event(&fp_slot);
        if (fpe == lilbean::FP_EVT_MATCHED) {
            lilbean::app_state_wake_up(now);
            lilbean::app_state_set_page(lilbean::PAGE_NOTE);
            lilbean::haptic_trigger(lilbean::HAPTIC_HEARTBEAT);
            lilbean::speaker_play(lilbean::SPEAKER_CUE_SPARKLE);
        } else if (fpe == lilbean::FP_EVT_NO_MATCH) {
            lilbean::haptic_trigger(lilbean::HAPTIC_ALERT);
        }
    }
    lilbean::server_monitor_poll(now);
    lilbean::hardware_diag_poll();
    lilbean::app_state_poll(now);

    // 3. Render OLED:
    // - Fast OTA RX: 150ms
    // - Ambient Sleepy Mode: 2000ms (0.5 FPS, low power)
    // - Active Companion Mode: 33ms (~30 FPS)
    uint32_t frame_ms;
    if (lilbean::ota_get_state() == lilbean::OTA_STATE_RECEIVING) {
        frame_ms = 150;
    } else if (lilbean::app_state_is_ambient_sleep()) {
        frame_ms = 2000;
    } else {
        frame_ms = 33;
    }
    if (now - s_last_render_ms >= frame_ms) {
        refresh_ui_now();
    }

    // Dynamic power management: scale CPU to 80 MHz during ambient sleep, restore 160 MHz when active
    static bool s_was_ambient = false;
    bool is_ambient = lilbean::app_state_is_ambient_sleep();
    if (is_ambient != s_was_ambient) {
        s_was_ambient = is_ambient;
        if (is_ambient) {
            lilbean::mpu6050_set_sleep(true);
            setCpuFrequencyMhz(80);
            log_i("[POWER] Scaled CPU to 80 MHz + MPU6050 sleep for low-power ambient mode");
        } else {
            setCpuFrequencyMhz(160);
            lilbean::mpu6050_set_sleep(false);
            log_i("[POWER] Restored CPU to 160 MHz + MPU6050 active for companion mode");
        }
    }

    uint32_t loop_delay = (lilbean::ota_get_state() == lilbean::OTA_STATE_RECEIVING) ? 1 :
                          (is_ambient ? 40 : 5);
    delay(loop_delay);
}
