#include "input/hlk_zw111.h"
#include "board_config.h"
#include <Arduino.h>

namespace lilbean {

// Standard HLK-ZW111 / FPMxx UART packet constants
static constexpr uint16_t FP_HEADER      = 0xEF01;
static constexpr uint32_t FP_DEFAULT_ADR = 0xFFFFFFFF;
static constexpr uint8_t  FP_PID_CMD     = 0x01;
static constexpr uint8_t  FP_PID_ACK     = 0x07;
static constexpr uint8_t  FP_CMD_GET_IMG = 0x01;
static constexpr uint8_t  FP_CMD_GEN_CHR = 0x02;
static constexpr uint8_t  FP_CMD_SEARCH  = 0x04;
static constexpr uint8_t  FP_CMD_READ_SYS= 0x0F;

static HardwareSerial s_fp_uart(1);
static bool             s_fp_present       = false;
static bool             s_prev_touch       = false;
static uint32_t         s_last_scan_ms     = 0;
static FingerprintEvent s_pending_evt      = FP_EVT_NONE;
static uint16_t         s_matched_page_id  = 0;

static void fp_send_cmd(const uint8_t* payload, uint16_t payload_len) {
    uint16_t pkg_len = payload_len + 2; // includes 2-byte checksum
    uint16_t sum = FP_PID_CMD + (pkg_len >> 8) + (pkg_len & 0xFF);
    for (uint16_t i = 0; i < payload_len; ++i) {
        sum += payload[i];
    }

    uint8_t hdr[9] = {
        0xEF, 0x01,
        0xFF, 0xFF, 0xFF, 0xFF,
        FP_PID_CMD,
        static_cast<uint8_t>(pkg_len >> 8),
        static_cast<uint8_t>(pkg_len & 0xFF)
    };
    s_fp_uart.write(hdr, sizeof(hdr));
    s_fp_uart.write(payload, payload_len);
    uint8_t chk[2] = { static_cast<uint8_t>(sum >> 8), static_cast<uint8_t>(sum & 0xFF) };
    s_fp_uart.write(chk, 2);
}

static int fp_read_ack(uint8_t* out_params, uint16_t max_params, uint32_t timeout_ms) {
    uint32_t start = millis();
    uint8_t buf[32];
    size_t idx = 0;
    while (millis() - start < timeout_ms) {
        while (s_fp_uart.available() && idx < sizeof(buf)) {
            buf[idx++] = static_cast<uint8_t>(s_fp_uart.read());
        }
        if (idx >= 12 && buf[0] == 0xEF && buf[1] == 0x01 && buf[6] == FP_PID_ACK) {
            uint16_t plen = (static_cast<uint16_t>(buf[7]) << 8) | buf[8];
            if (idx >= static_cast<size_t>(9 + plen)) {
                uint8_t confirm = buf[9];
                if (out_params && max_params > 0 && plen > 3) {
                    uint16_t copy_n = (plen - 3 < max_params) ? (plen - 3) : max_params;
                    for (uint16_t i = 0; i < copy_n; ++i) out_params[i] = buf[10 + i];
                }
                return confirm;
            }
        }
        delay(2);
    }
    return -1;
}

bool fp_init() {
    pinMode(PIN_FP_TOUCH, INPUT_PULLDOWN);
    s_fp_uart.begin(57600, SERIAL_8N1, PIN_FP_RX, PIN_FP_TX);
    while (s_fp_uart.available()) s_fp_uart.read();

    uint8_t cmd = FP_CMD_READ_SYS;
    fp_send_cmd(&cmd, 1);
    int ack = fp_read_ack(nullptr, 0, 120);
    s_fp_present = (ack == 0x00);
    if (s_fp_present) {
        log_i("[FP] HLK-ZW111 online on UART1 (RX=%d, TX=%d, TOUCH=%d)", PIN_FP_RX, PIN_FP_TX, PIN_FP_TOUCH);
    } else {
        log_i("[FP] HLK-ZW111 not detected at boot - running in touch-only fallback mode");
    }
    return s_fp_present;
}

void fp_poll(uint32_t now_ms) {
    if (!s_fp_present) return;

    bool touch = (digitalRead(PIN_FP_TOUCH) == HIGH);
    bool rising = touch && !s_prev_touch;
    s_prev_touch = touch;

    if (!rising || (now_ms - s_last_scan_ms < 800)) {
        return;
    }
    s_last_scan_ms = now_ms;

    // 1. Capture finger image
    while (s_fp_uart.available()) s_fp_uart.read();
    uint8_t c_img = FP_CMD_GET_IMG;
    fp_send_cmd(&c_img, 1);
    if (fp_read_ack(nullptr, 0, 180) != 0x00) return;

    // 2. Generate feature template in CharBuffer1
    uint8_t c_gen[2] = { FP_CMD_GEN_CHR, 0x01 };
    fp_send_cmd(c_gen, sizeof(c_gen));
    if (fp_read_ack(nullptr, 0, 180) != 0x00) return;

    // 3. 1:N Search across slots 0..99
    uint8_t c_srch[6] = { FP_CMD_SEARCH, 0x01, 0x00, 0x00, 0x00, 100 };
    uint8_t res[4] = {0};
    fp_send_cmd(c_srch, sizeof(c_srch));
    int match_ack = fp_read_ack(res, sizeof(res), 220);
    if (match_ack == 0x00) {
        s_matched_page_id = (static_cast<uint16_t>(res[0]) << 8) | res[1];
        s_pending_evt = FP_EVT_MATCHED;
        log_i("[FP] HLK-ZW111 Match! Slot #%u", s_matched_page_id);
    } else if (match_ack == 0x09) {
        s_pending_evt = FP_EVT_NO_MATCH;
        log_w("[FP] HLK-ZW111 No Match");
    }
}

bool fp_is_present() {
    return s_fp_present;
}

FingerprintEvent fp_consume_event(uint16_t* out_page_id) {
    FingerprintEvent e = s_pending_evt;
    if (e != FP_EVT_NONE) {
        if (out_page_id) *out_page_id = s_matched_page_id;
        s_pending_evt = FP_EVT_NONE;
    }
    return e;
}

} // namespace lilbean
