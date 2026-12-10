#include "input/mpu6050_motion.h"
#include "board_config.h"
#include <Arduino.h>
#include <Wire.h>
#include <stdlib.h>

namespace lilbean {

static constexpr uint8_t MPU_ADDR_PRIMARY   = 0x68;
static constexpr uint8_t MPU_ADDR_SECONDARY = 0x69;
static constexpr uint8_t REG_ACCEL_XOUT_H   = 0x3B;
static constexpr uint8_t REG_ACCEL_CONFIG   = 0x1C;
static constexpr uint8_t REG_PWR_MGMT_1     = 0x6B;
static constexpr uint8_t REG_WHO_AM_I       = 0x75;

static bool     s_present            = false;
static bool     s_asleep             = false;
static uint8_t  s_i2c_addr           = MPU_ADDR_PRIMARY;
static uint32_t s_last_poll_ms       = 0;
static uint32_t s_last_motion_ms     = 0;
static uint32_t s_last_shake_ms      = 0;
static uint32_t s_last_nudge_ms      = 0;

static int16_t  s_prev_ax_mg         = 0;
static int16_t  s_prev_ay_mg         = 0;
static int16_t  s_prev_az_mg         = 1000;
static float    s_filt_gx            = 0.0f;
static float    s_filt_gy            = 0.0f;
static int8_t   s_gaze_x             = 0;
static int8_t   s_gaze_y             = 0;
static bool     s_shake_flag         = false;
static bool     s_nudge_flag         = false;
static bool     s_upside_down_flag   = false;
static uint32_t s_upside_down_since  = 0;
static uint32_t s_last_upside_ms     = 0;

static bool write_reg(uint8_t addr, uint8_t reg, uint8_t val) {
    Wire.beginTransmission(addr);
    Wire.write(reg);
    Wire.write(val);
    return (Wire.endTransmission() == 0);
}

static bool probe_addr(uint8_t addr) {
    Wire.beginTransmission(addr);
    if (Wire.endTransmission() != 0) {
        return false;
    }
    Wire.beginTransmission(addr);
    Wire.write(REG_WHO_AM_I);
    if (Wire.endTransmission(false) != 0) {
        return false;
    }
    if (Wire.requestFrom(static_cast<int>(addr), 1) != 1) {
        return false;
    }
    uint8_t who = Wire.read();
    // Standard MPU6050 = 0x68, common MPU6500/clone GY-521 = 0x70 / 0x71 / 0x72 / 0x98
    return (who != 0x00 && who != 0xFF);
}

bool mpu6050_init() {
    s_present = false;
    if (probe_addr(MPU_ADDR_PRIMARY)) {
        s_i2c_addr = MPU_ADDR_PRIMARY;
        s_present = true;
    } else if (probe_addr(MPU_ADDR_SECONDARY)) {
        s_i2c_addr = MPU_ADDR_SECONDARY;
        s_present = true;
    }

    if (!s_present) {
        log_i("[MPU6050] Not detected on I2C (0x68/0x69) - running in zero-gaze fallback mode");
        return false;
    }

    // Wake up sensor and configure +/- 2g full-scale range (16384 LSB/g)
    write_reg(s_i2c_addr, REG_PWR_MGMT_1, 0x00);
    write_reg(s_i2c_addr, REG_ACCEL_CONFIG, 0x00);
    s_asleep = false;
    s_last_motion_ms = millis();
    log_i("[MPU6050] Online at 0x%02X (Gaze + Shake + Nudge active)", s_i2c_addr);
    return true;
}

void mpu6050_set_sleep(bool sleep_enable) {
    if (!s_present || s_asleep == sleep_enable) {
        return;
    }
    if (write_reg(s_i2c_addr, REG_PWR_MGMT_1, sleep_enable ? 0x40 : 0x00)) {
        s_asleep = sleep_enable;
        if (sleep_enable) {
            s_gaze_x = 0;
            s_gaze_y = 0;
        } else {
            s_last_motion_ms = millis();
        }
    }
}

void mpu6050_poll(uint32_t now_ms) {
    if (!s_present || s_asleep) {
        return;
    }
    if (now_ms - s_last_poll_ms < 35) {
        return;
    }
    s_last_poll_ms = now_ms;

    Wire.beginTransmission(s_i2c_addr);
    Wire.write(REG_ACCEL_XOUT_H);
    if (Wire.endTransmission(false) != 0) {
        return;
    }
    if (Wire.requestFrom(static_cast<int>(s_i2c_addr), 6) != 6) {
        return;
    }

    int16_t raw_ax = static_cast<int16_t>((Wire.read() << 8) | Wire.read());
    int16_t raw_ay = static_cast<int16_t>((Wire.read() << 8) | Wire.read());
    int16_t raw_az = static_cast<int16_t>((Wire.read() << 8) | Wire.read());

    int16_t ax_mg = static_cast<int16_t>((static_cast<int32_t>(raw_ax) * 1000) / 16384);
    int16_t ay_mg = static_cast<int16_t>((static_cast<int32_t>(raw_ay) * 1000) / 16384);
    int16_t az_mg = static_cast<int16_t>((static_cast<int32_t>(raw_az) * 1000) / 16384);

    int32_t delta = abs(ax_mg - s_prev_ax_mg) + abs(ay_mg - s_prev_ay_mg) + abs(az_mg - s_prev_az_mg);
    int32_t xy_mag = abs(ax_mg) + abs(ay_mg);

    s_prev_ax_mg = ax_mg;
    s_prev_ay_mg = ay_mg;
    s_prev_az_mg = az_mg;

    if (delta > 95) {
        s_last_motion_ms = now_ms;
    }

    // Shake vs Gentle Nudge classification
    if ((xy_mag > 2200 || delta > 1850) && (now_ms - s_last_shake_ms > 2800)) {
        s_last_shake_ms = now_ms;
        s_shake_flag = true;
    } else if (delta > 520 && delta <= 1600 &&
               (now_ms - s_last_nudge_ms > 1500) &&
               (now_ms - s_last_shake_ms > 1500)) {
        s_last_nudge_ms = now_ms;
        s_nudge_flag = true;
    }

    // Upside-down detection (az_mg < -600 sustained >= 250ms)
    if (az_mg < -600) {
        if (s_upside_down_since == 0) {
            s_upside_down_since = now_ms;
        } else if ((now_ms - s_upside_down_since >= 250) && (now_ms - s_last_upside_ms > 3000)) {
            s_last_upside_ms = now_ms;
            s_upside_down_flag = true;
        }
    } else {
        s_upside_down_since = 0;
    }

    // Gaze mapping: relax to center (0, 0) after 1800 ms of stillness
    float target_gx = 0.0f;
    float target_gy = 0.0f;
    if (now_ms - s_last_motion_ms <= 1800) {
        target_gx = static_cast<float>(ax_mg) / 180.0f;
        target_gy = static_cast<float>(ay_mg) / 210.0f;
        if (target_gx < -4.0f) target_gx = -4.0f;
        if (target_gx >  4.0f) target_gx =  4.0f;
        if (target_gy < -3.0f) target_gy = -3.0f;
        if (target_gy >  3.0f) target_gy =  3.0f;
    }

    s_filt_gx += (target_gx - s_filt_gx) * 0.28f;
    s_filt_gy += (target_gy - s_filt_gy) * 0.28f;

    s_gaze_x = static_cast<int8_t>(s_filt_gx > 0 ? (s_filt_gx + 0.4f) : (s_filt_gx - 0.4f));
    s_gaze_y = static_cast<int8_t>(s_filt_gy > 0 ? (s_filt_gy + 0.4f) : (s_filt_gy - 0.4f));
}

bool mpu6050_is_present() {
    return s_present;
}

int8_t mpu6050_get_gaze_x() {
    return s_gaze_x;
}

int8_t mpu6050_get_gaze_y() {
    return s_gaze_y;
}

bool mpu6050_consume_shake() {
    bool v = s_shake_flag;
    s_shake_flag = false;
    return v;
}

bool mpu6050_consume_nudge() {
    bool v = s_nudge_flag;
    s_nudge_flag = false;
    return v;
}

bool mpu6050_consume_upside_down() {
    bool v = s_upside_down_flag;
    s_upside_down_flag = false;
    return v;
}

} // namespace lilbean
