#pragma once
#include <stdbool.h>
#include <stdint.h>
#include <stddef.h>
#include "protocol.h"

namespace lilbean {

using OtaAckNotifyFn = void (*)(const OtaAckPayload& ack, bool also_indicate_ctrl);
using OtaUiRefreshFn = void (*)();

void ota_init(OtaAckNotifyFn notify_fn, OtaUiRefreshFn ui_refresh_fn = nullptr);

// Boot-time rollback self-check; returns true if running image is confirmed valid.
bool ota_run_boot_self_check(bool nvs_ok, bool oled_ok, bool ble_ok);

// Partition status helpers for CHAR_DEVICE_INFO / CHAR_STATUS
uint8_t ota_get_active_slot();     // 0=ota_0, 1=ota_1, 0xFF=unknown
bool    ota_is_pending_verify();
bool    ota_is_rollback_enabled();
uint32_t ota_get_max_slot_size();

// BLE command handlers (thread-safe, called from NimBLE host task)
OtaAckPayload ota_handle_begin_cmd(const uint8_t* data, size_t len, bool owner_auth, uint16_t att_mtu);
OtaAckPayload ota_handle_finish_cmd(const uint8_t* data, size_t len, bool owner_auth);
OtaAckPayload ota_handle_abort_cmd(const uint8_t* data, size_t len, bool owner_auth);
void          ota_handle_data_chunk(const uint8_t* data, size_t len, bool owner_auth, uint16_t att_mtu);

// Physical touch & main loop polling (called from loopTask)
void ota_on_touch_confirm();
void ota_on_touch_cancel();
void ota_poll(uint32_t now_ms);

// State accessors for UI & CHAR_STATUS
OtaState     ota_get_state();
OtaAckPayload ota_get_last_ack();
uint32_t     ota_get_target_version();
uint32_t     ota_get_confirm_remaining_ms(uint32_t now_ms);
uint32_t     ota_get_rx_bytes();
uint32_t     ota_get_total_bytes();
uint8_t      ota_get_error_code();
bool         ota_is_error_banner_active(uint32_t now_ms);

} // namespace lilbean
