#include "battery/battery_monitor.h"
#include "board_config.h"
#include <Arduino.h>

#if BAT_DIVIDER_POPULATED
#include "driver/gpio.h"
#include "esp_adc/adc_oneshot.h"
#include "esp_adc/adc_cali.h"
#include "esp_adc/adc_cali_scheme.h"
#endif

namespace lilbean {

static BatteryState s_bat_state = BAT_STATE_UNKNOWN;
static uint16_t s_bat_mv = 0;
static bool s_low_alert_pending = false;

#if BAT_DIVIDER_POPULATED
static bool s_alert_armed = true;
static uint32_t s_recovery_since_ms = 0;
static bool s_in_recovery = false;
static adc_oneshot_unit_handle_t s_adc_handle = nullptr;
static adc_cali_handle_t s_cali_handle = nullptr;
static adc_channel_t s_adc_channel = ADC_CHANNEL_0;
static bool s_adc_ready = false;

static constexpr size_t AVG_WINDOW = 8;
static uint16_t s_samples[AVG_WINDOW] = {};
static size_t s_sample_count = 0;
static size_t s_sample_idx = 0;
static uint32_t s_last_sample_ms = 0;

static uint16_t read_bat_mv_once() {
    if (!s_adc_ready) {
        return 0;
    }
    int32_t accum = 0;
    int valid = 0;
    for (int i = 0; i < 8; i++) {
        int raw = 0;
        if (adc_oneshot_read(s_adc_handle, s_adc_channel, &raw) == ESP_OK) {
            int pin_mv = 0;
            if (s_cali_handle && adc_cali_raw_to_voltage(s_cali_handle, raw, &pin_mv) == ESP_OK) {
                accum += pin_mv;
                valid++;
            } else {
                // Fallback linear scaling (approx 2500mV @ 12dB, 12-bit)
                accum += (raw * 2500) / 4095;
                valid++;
            }
        }
    }
    if (valid == 0) {
        return 0;
    }
    int32_t avg_pin_mv = accum / valid;
    int32_t bat_mv = (avg_pin_mv * BAT_DIVIDER_NUM) / BAT_DIVIDER_DEN;
    if (bat_mv < 0) bat_mv = 0;
    if (bat_mv > 6500) bat_mv = 6500;
    return static_cast<uint16_t>(bat_mv);
}

static void update_hysteresis(uint16_t mv, uint32_t now_ms) {
    if (mv == 0) {
        return;
    }
    if (s_bat_state == BAT_STATE_UNKNOWN) {
        s_bat_state = (mv < BAT_LOW_ENTER_MV) ? BAT_STATE_LOW : BAT_STATE_OK;
        if (s_bat_state == BAT_STATE_LOW && s_alert_armed) {
            s_low_alert_pending = true;
            s_alert_armed = false;
        }
        return;
    }

    if (s_bat_state == BAT_STATE_OK) {
        if (mv < BAT_LOW_ENTER_MV) {
            s_bat_state = BAT_STATE_LOW;
            s_in_recovery = false;
            if (s_alert_armed) {
                s_low_alert_pending = true;
                s_alert_armed = false;
            }
        } else if (!s_alert_armed && mv >= BAT_LOW_EXIT_MV) {
            if (!s_in_recovery) {
                s_in_recovery = true;
                s_recovery_since_ms = now_ms;
            } else if (now_ms - s_recovery_since_ms >= BAT_RECOVERY_SUSTAIN_MS) {
                s_alert_armed = true;
                s_in_recovery = false;
            }
        } else if (mv < BAT_LOW_EXIT_MV) {
            s_in_recovery = false;
        }
    } else { // BAT_STATE_LOW
        if (mv >= BAT_LOW_EXIT_MV) {
            s_bat_state = BAT_STATE_OK;
            s_in_recovery = true;
            s_recovery_since_ms = now_ms;
        }
    }
}
#endif

bool battery_init() {
#if BAT_DIVIDER_POPULATED
    for (int pin = 0; pin <= 4; pin++) {
        gpio_set_pull_mode((gpio_num_t)pin, GPIO_FLOATING);
    }

    adc_unit_t unit = ADC_UNIT_1;
    if (adc_oneshot_io_to_channel(PIN_BAT_ADC, &unit, &s_adc_channel) != ESP_OK || unit != ADC_UNIT_1) {
        s_bat_state = BAT_STATE_UNKNOWN;
        s_bat_mv = 0;
        return false;
    }

    adc_oneshot_unit_init_cfg_t init_cfg = {
        .unit_id = ADC_UNIT_1,
        .clk_src = ADC_DIGI_CLK_SRC_DEFAULT,
        .ulp_mode = ADC_ULP_MODE_DISABLE,
    };
    if (adc_oneshot_new_unit(&init_cfg, &s_adc_handle) != ESP_OK) {
        s_bat_state = BAT_STATE_UNKNOWN;
        s_bat_mv = 0;
        return false;
    }

    adc_oneshot_chan_cfg_t chan_cfg = {
        .atten = ADC_ATTEN_DB_12,
        .bitwidth = ADC_BITWIDTH_12,
    };
    // Configure target battery channel and all ADC1 channels for diagnostic scanning
    for (int ch = 0; ch <= 4; ch++) {
        adc_oneshot_config_channel(s_adc_handle, (adc_channel_t)ch, &chan_cfg);
    }

#if ADC_CALI_SCHEME_CURVE_FITTING_SUPPORTED
    adc_cali_curve_fitting_config_t cali_cfg = {
        .unit_id = ADC_UNIT_1,
        .chan = s_adc_channel,
        .atten = ADC_ATTEN_DB_12,
        .bitwidth = ADC_BITWIDTH_12,
    };
    if (adc_cali_create_scheme_curve_fitting(&cali_cfg, &s_cali_handle) != ESP_OK) {
        s_cali_handle = nullptr;
    }
#elif ADC_CALI_SCHEME_LINE_FITTING_SUPPORTED
    adc_cali_line_fitting_config_t cali_cfg = {
        .unit_id = ADC_UNIT_1,
        .atten = ADC_ATTEN_DB_12,
        .bitwidth = ADC_BITWIDTH_12,
    };
    if (adc_cali_create_scheme_line_fitting(&cali_cfg, &s_cali_handle) != ESP_OK) {
        s_cali_handle = nullptr;
    }
#endif

    s_adc_ready = true;

    // Run safe multi-bias hardware probe on all ADC1 pins (GPIO 0..4)
    log_i("=== STARTING ADC HARDWARE PROBE ===");
    for (int pin = 0; pin <= 4; pin++) {
        // 1. Floating
        gpio_set_pull_mode((gpio_num_t)pin, GPIO_FLOATING);
        delay(15);
        int raw_float = 0;
        adc_oneshot_read(s_adc_handle, (adc_channel_t)pin, &raw_float);
        int mv_float = 0;
        if (s_cali_handle) adc_cali_raw_to_voltage(s_cali_handle, raw_float, &mv_float);

        // 2. Weak Pull-down (~45k to GND)
        gpio_set_pull_mode((gpio_num_t)pin, GPIO_PULLDOWN_ONLY);
        delay(15);
        int raw_pd = 0;
        adc_oneshot_read(s_adc_handle, (adc_channel_t)pin, &raw_pd);
        int mv_pd = 0;
        if (s_cali_handle) adc_cali_raw_to_voltage(s_cali_handle, raw_pd, &mv_pd);

        // 3. Weak Pull-up (~45k to 3.3V)
        gpio_set_pull_mode((gpio_num_t)pin, GPIO_PULLUP_ONLY);
        delay(15);
        int raw_pu = 0;
        adc_oneshot_read(s_adc_handle, (adc_channel_t)pin, &raw_pu);
        int mv_pu = 0;
        if (s_cali_handle) adc_cali_raw_to_voltage(s_cali_handle, raw_pu, &mv_pu);

        // Restore floating
        gpio_set_pull_mode((gpio_num_t)pin, GPIO_FLOATING);

        log_i("[PROBE] GPIO%d: FLOAT=%d(%dmV) | PULLDOWN=%d(%dmV) | PULLUP=%d(%dmV)",
              pin, raw_float, mv_float, raw_pd, mv_pd, raw_pu, mv_pu);
    }
    log_i("=== END ADC HARDWARE PROBE ===");

    uint16_t first_mv = read_bat_mv_once();
    for (size_t i = 0; i < AVG_WINDOW; i++) {
        s_samples[i] = first_mv;
    }
    s_sample_count = AVG_WINDOW;
    s_bat_mv = first_mv;
    update_hysteresis(s_bat_mv, 0);
    s_last_sample_ms = 0;
    return true;
#else
    s_bat_state = BAT_STATE_UNKNOWN;
    s_bat_mv = 0;
    return true;
#endif
}

void battery_poll(uint32_t now_ms) {
#if BAT_DIVIDER_POPULATED
    if (!s_adc_ready) {
        return;
    }
    if (now_ms - s_last_sample_ms < 500) {
        return;
    }
    s_last_sample_ms = now_ms;

    uint16_t mv = read_bat_mv_once();
    s_samples[s_sample_idx] = mv;
    s_sample_idx = (s_sample_idx + 1) % AVG_WINDOW;
    if (s_sample_count < AVG_WINDOW) {
        s_sample_count++;
    }

    uint32_t sum = 0;
    for (size_t i = 0; i < s_sample_count; i++) {
        sum += s_samples[i];
    }
    s_bat_mv = static_cast<uint16_t>(sum / s_sample_count);
    update_hysteresis(s_bat_mv, now_ms);

    static uint32_t s_last_diag_ms = 0;
    if (now_ms - s_last_diag_ms >= 2000) {
        s_last_diag_ms = now_ms;
        int raw[5] = {0};
        int mv[5] = {0};
        for (int ch = 0; ch <= 4; ch++) {
            if (adc_oneshot_read(s_adc_handle, (adc_channel_t)ch, &raw[ch]) == ESP_OK) {
                if (s_cali_handle) {
                    adc_cali_raw_to_voltage(s_cali_handle, raw[ch], &mv[ch]);
                } else {
                    mv[ch] = (raw[ch] * 2500) / 4095;
                }
            }
        }
        log_i("[BAT_DIAG] Ch0(G0):%d(%dmV) | Ch1(G1):%d(%dmV) | Ch2(G2):%d(%dmV) | Ch3(G3):%d(%dmV) | Ch4(G4):%d(%dmV) => Bat=%umV (cali=%d)",
              raw[0], mv[0], raw[1], mv[1], raw[2], mv[2], raw[3], mv[3], raw[4], mv[4],
              s_bat_mv, (s_cali_handle != nullptr));
    }
#else
    (void)now_ms;
    s_bat_state = BAT_STATE_UNKNOWN;
    s_bat_mv = 0;
#endif
}

BatteryState battery_get_state() {
    return s_bat_state;
}

uint16_t battery_get_mv() {
    return s_bat_mv;
}

struct BatLutEntry {
    uint16_t mv;
    uint8_t  pct;
};

static constexpr BatLutEntry LIPO_1S_LUT[] = {
    { 4200, 100 },
    { 4150,  95 },
    { 4100,  90 },
    { 4030,  80 },
    { 3950,  70 },
    { 3880,  60 },
    { 3830,  50 },
    { 3780,  40 },
    { 3740,  30 },
    { 3700,  20 },
    { 3650,  12 },
    { 3550,   5 },
    { 3500,   1 },
    { 3400,   0 }
};
static constexpr size_t LIPO_LUT_SIZE = sizeof(LIPO_1S_LUT) / sizeof(LIPO_1S_LUT[0]);

uint8_t battery_mv_to_percentage(uint16_t mv) {
    if (mv >= LIPO_1S_LUT[0].mv) {
        return 100;
    }
    if (mv <= LIPO_1S_LUT[LIPO_LUT_SIZE - 1].mv) {
        return 0;
    }
    for (size_t i = 0; i < LIPO_LUT_SIZE - 1; i++) {
        if (mv >= LIPO_1S_LUT[i + 1].mv) {
            uint16_t v_high = LIPO_1S_LUT[i].mv;
            uint16_t v_low  = LIPO_1S_LUT[i + 1].mv;
            uint8_t  p_high = LIPO_1S_LUT[i].pct;
            uint8_t  p_low  = LIPO_1S_LUT[i + 1].pct;
            uint32_t pct = p_low + ((static_cast<uint32_t>(mv - v_low) * (p_high - p_low)) / (v_high - v_low));
            return static_cast<uint8_t>(pct > 100 ? 100 : pct);
        }
    }
    return 0;
}

uint8_t battery_get_percentage() {
#if BAT_DIVIDER_POPULATED
    if (s_bat_state == BAT_STATE_UNKNOWN || s_bat_mv == 0) {
        return 0;
    }
    return battery_mv_to_percentage(s_bat_mv);
#else
    return 0;
#endif
}

bool battery_consume_low_entry_alert() {
    if (s_low_alert_pending) {
        s_low_alert_pending = false;
        return true;
    }
    return false;
}

OtaErrorCode battery_check_ota_ready() {
#if !BAT_DIVIDER_POPULATED
    return OTA_ERR_BATTERY_UNKNOWN;
#else
    if (s_bat_state == BAT_STATE_UNKNOWN || !s_adc_ready) {
        return OTA_ERR_BATTERY_UNKNOWN;
    }
    if (s_bat_state == BAT_STATE_LOW || s_bat_mv < BAT_OTA_MIN_MV) {
        return OTA_ERR_BATTERY_LOW;
    }
    return OTA_ERR_NONE;
#endif
}

} // namespace lilbean
