#pragma once
#include <stdbool.h>
#include <stdint.h>

namespace lilbean {

enum FingerprintEvent : uint8_t {
    FP_EVT_NONE        = 0,
    FP_EVT_MATCHED     = 1,
    FP_EVT_NO_MATCH    = 2,
    FP_EVT_ENROLLED_OK = 3,
};

// Initialize HLK-ZW111 UART1 (57600 bps) + TOUCH_OUT IRQ pin (GPIO14)
bool fp_init();

// Non-blocking poll (checks TOUCH_OUT rising edge and triggers 1:N auto-identify)
void fp_poll(uint32_t now_ms);

bool fp_is_present();
FingerprintEvent fp_consume_event(uint16_t* out_page_id = nullptr);

} // namespace lilbean
