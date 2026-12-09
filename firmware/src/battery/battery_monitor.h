#pragma once
#include <stdbool.h>
#include <stdint.h>
#include "protocol.h"

namespace lilbean {

bool battery_init();
void battery_poll(uint32_t now_ms);

BatteryState battery_get_state();
uint16_t battery_get_mv();
uint8_t battery_get_percentage();
uint8_t battery_mv_to_percentage(uint16_t mv);

// Returns true once upon first entry into BAT_STATE_LOW.
// Re-armed only after sustained recovery >= BAT_LOW_EXIT_MV for BAT_RECOVERY_SUSTAIN_MS.
bool battery_consume_low_entry_alert();

// OTA preflight readiness: OTA_ERR_NONE, OTA_ERR_BATTERY_UNKNOWN, or OTA_ERR_BATTERY_LOW
OtaErrorCode battery_check_ota_ready();

} // namespace lilbean
