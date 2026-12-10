#pragma once
#include <stdbool.h>
#include <stdint.h>

namespace lilbean {

// Runtime-probed MPU6050 (GY-521) on shared I2C bus (GPIO8 SDA, GPIO9 SCL, 0x68/0x69).
// Gracefully no-ops with (0, 0) gaze if the sensor is not yet wired into the circuit.
bool mpu6050_init();
void mpu6050_poll(uint32_t now_ms);
void mpu6050_set_sleep(bool sleep_enable);

bool    mpu6050_is_present();
int8_t  mpu6050_get_gaze_x(); // [-4, +4] px
int8_t  mpu6050_get_gaze_y(); // [-3, +3] px
bool    mpu6050_consume_shake();
bool    mpu6050_consume_nudge();
bool    mpu6050_consume_upside_down();

} // namespace lilbean
