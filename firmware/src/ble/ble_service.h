#pragma once
#include <stdbool.h>
#include <stdint.h>
#include "protocol.h"

namespace lilbean {

bool ble_service_init();
void ble_service_poll(uint32_t now_ms);

bool        ble_service_is_ready();
bool        ble_service_is_connected();
bool        ble_service_is_owner_authenticated();
const char* ble_service_get_name();

void ble_service_notify_ota_ack(const OtaAckPayload& ack, bool also_indicate_ctrl);
void ble_service_notify_status_now();
void ble_service_notify_heartbeat_return();
void ble_service_trigger_emergency_sos(uint8_t trigger_type);
bool ble_service_is_emergency_active();
void ble_service_cancel_emergency_sos();
void ble_service_unpair_and_reset();

} // namespace lilbean
