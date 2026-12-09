#include "ota/ota_manager.h"
#include "board_config.h"
#include "ota_public_key.h"
#include "battery/battery_monitor.h"

#include <Arduino.h>
#include <freertos/FreeRTOS.h>
#include <freertos/semphr.h>
#include <esp_ota_ops.h>
#include <esp_partition.h>
#include <esp_system.h>
#include <mbedtls/ecdsa.h>
#include <mbedtls/ecp.h>
#include <mbedtls/sha256.h>
#include <string.h>

namespace lilbean {

static SemaphoreHandle_t s_ota_mutex = nullptr;
static OtaAckNotifyFn s_notify_fn = nullptr;
static OtaUiRefreshFn s_ui_refresh_fn = nullptr;

static OtaState     s_state = OTA_STATE_IDLE;
static OtaErrorCode s_error = OTA_ERR_NONE;
static uint32_t     s_session_id = 0;
static uint16_t     s_hw_id = 0;
static uint32_t     s_target_fw_ver = 0;
static uint32_t     s_image_size = 0;
static uint8_t      s_expected_sha256[32] = {};
static uint8_t      s_sig_rs[64] = {};
static uint16_t     s_max_chunk_payload = OTA_DATA_MAX_PAYLOAD;

static uint32_t     s_staged_offset = 0;
static uint32_t     s_written_offset = 0;
static uint32_t     s_confirm_deadline_ms = 0;
static uint32_t     s_last_rx_ms = 0;
static uint32_t     s_error_banner_until_ms = 0;

static constexpr size_t WRITE_BUF_SIZE = 4096;
static uint8_t      s_write_buf[WRITE_BUF_SIZE];
static size_t       s_write_buf_len = 0;
static bool         s_flush_pending = false;
static bool         s_begin_flash_pending = false;
static bool         s_finish_pending = false;
static bool         s_abort_pending = false;

static const esp_partition_t* s_update_part = nullptr;
static esp_ota_handle_t       s_ota_handle = 0;
static bool                   s_ota_handle_active = false;
static bool                   s_pending_verify = false;

static OtaAckPayload make_ack_locked() {
    OtaAckPayload ack{};
    ack.ota_state = static_cast<uint8_t>(s_state);
    ack.error_code = static_cast<uint8_t>(s_error);
    ack.session_id = s_session_id;
    ack.next_accepted_offset = s_staged_offset;
    ack.max_chunk_payload = s_max_chunk_payload;
    return ack;
}

static void emit_ack(const OtaAckPayload& ack, bool also_indicate_ctrl) {
    if (s_notify_fn) {
        s_notify_fn(ack, also_indicate_ctrl);
    }
}

static uint16_t compute_chunk_cap(uint16_t att_mtu) {
    if (att_mtu <= 11) {
        return 0;
    }
    uint16_t cap = static_cast<uint16_t>(att_mtu - 11);
    if (cap > OTA_DATA_MAX_PAYLOAD) {
        cap = OTA_DATA_MAX_PAYLOAD;
    }
    return cap;
}

static bool verify_lbo1_ecdsa(
    uint16_t hw_id,
    uint32_t fw_version_code,
    uint32_t image_size,
    const uint8_t sha256[32],
    const uint8_t sig_rs[64]
) {
    LboCanonicalRecord rec{};
    rec.magic[0] = 'L';
    rec.magic[1] = 'B';
    rec.magic[2] = 'O';
    rec.magic[3] = '1';
    rec.hardware_id = hw_id;
    rec.fw_version_code = fw_version_code;
    rec.image_size = image_size;
    memcpy(rec.image_sha256, sha256, 32);

    uint8_t rec_hash[32] = {};
    mbedtls_sha256_context sha_ctx;
    mbedtls_sha256_init(&sha_ctx);
    int rc = mbedtls_sha256_starts(&sha_ctx, 0);
    if (rc == 0) {
        rc = mbedtls_sha256_update(&sha_ctx, reinterpret_cast<const unsigned char*>(&rec), sizeof(rec));
    }
    if (rc == 0) {
        rc = mbedtls_sha256_finish(&sha_ctx, rec_hash);
    }
    mbedtls_sha256_free(&sha_ctx);
    if (rc != 0) {
        return false;
    }

    mbedtls_ecp_group grp;
    mbedtls_ecp_point Q;
    mbedtls_mpi r, s;
    mbedtls_ecp_group_init(&grp);
    mbedtls_ecp_point_init(&Q);
    mbedtls_mpi_init(&r);
    mbedtls_mpi_init(&s);

    bool ok = false;
    do {
        if (mbedtls_ecp_group_load(&grp, MBEDTLS_ECP_DP_SECP256R1) != 0) break;
        if (mbedtls_ecp_point_read_binary(&grp, &Q, OTA_SIGNING_PUBKEY_RAW65, sizeof(OTA_SIGNING_PUBKEY_RAW65)) != 0) break;
        if (mbedtls_ecp_check_pubkey(&grp, &Q) != 0) break;
        if (mbedtls_mpi_read_binary(&r, sig_rs, 32) != 0) break;
        if (mbedtls_mpi_read_binary(&s, sig_rs + 32, 32) != 0) break;
        if (mbedtls_ecdsa_verify(&grp, rec_hash, sizeof(rec_hash), &Q, &r, &s) != 0) break;
        ok = true;
    } while (false);

    mbedtls_mpi_free(&s);
    mbedtls_mpi_free(&r);
    mbedtls_ecp_point_free(&Q);
    mbedtls_ecp_group_free(&grp);
    return ok;
}

static void reset_session_locked(OtaState new_state, OtaErrorCode err) {
    s_state = new_state;
    s_error = err;
    s_write_buf_len = 0;
    s_flush_pending = false;
    s_begin_flash_pending = false;
    s_finish_pending = false;
    s_abort_pending = false;
    if (new_state == OTA_STATE_ERROR) {
        s_error_banner_until_ms = millis() + 3500;
    }
}

static void abort_esp_ota_if_active() {
    if (s_ota_handle_active) {
        esp_ota_abort(s_ota_handle);
        s_ota_handle = 0;
        s_ota_handle_active = false;
    }
}

void ota_init(OtaAckNotifyFn notify_fn, OtaUiRefreshFn ui_refresh_fn) {
    s_notify_fn = notify_fn;
    s_ui_refresh_fn = ui_refresh_fn;
    if (!s_ota_mutex) {
        s_ota_mutex = xSemaphoreCreateMutex();
    }
    const esp_partition_t* running = esp_ota_get_running_partition();
    esp_ota_img_states_t img_state = ESP_OTA_IMG_UNDEFINED;
    if (running && esp_ota_get_state_partition(running, &img_state) == ESP_OK) {
        s_pending_verify = (img_state == ESP_OTA_IMG_PENDING_VERIFY);
    }
}

bool ota_run_boot_self_check(bool nvs_ok, bool oled_ok, bool ble_ok) {
    const esp_partition_t* running = esp_ota_get_running_partition();
    if (!running) {
        return false;
    }
    esp_ota_img_states_t img_state = ESP_OTA_IMG_UNDEFINED;
    esp_err_t err = esp_ota_get_state_partition(running, &img_state);
    if (err != ESP_OK || img_state != ESP_OTA_IMG_PENDING_VERIFY) {
        s_pending_verify = false;
        return true;
    }

    s_pending_verify = true;
    bool healthy = (nvs_ok && oled_ok && ble_ok);
    if (healthy) {
        if (esp_ota_mark_app_valid_cancel_rollback() == ESP_OK) {
            s_pending_verify = false;
            Serial.println("[OTA] Pending-verify self-check PASSED; rollback cancelled.");
            return true;
        }
        return false;
    } else {
        Serial.println("[OTA] Pending-verify self-check FAILED; triggering rollback!");
        esp_ota_mark_app_invalid_rollback_and_reboot();
        return false;
    }
}

uint8_t ota_get_active_slot() {
    const esp_partition_t* running = esp_ota_get_running_partition();
    if (!running) return 0xFF;
    if (running->subtype == ESP_PARTITION_SUBTYPE_APP_OTA_0) return 0;
    if (running->subtype == ESP_PARTITION_SUBTYPE_APP_OTA_1) return 1;
    return 0xFF;
}

bool ota_is_pending_verify() {
    return s_pending_verify;
}

bool ota_is_rollback_enabled() {
#if defined(CONFIG_BOOTLOADER_APP_ROLLBACK_ENABLE) && CONFIG_BOOTLOADER_APP_ROLLBACK_ENABLE
    return true;
#else
    return false;
#endif
}

uint32_t ota_get_max_slot_size() {
    const esp_partition_t* next = esp_ota_get_next_update_partition(nullptr);
    if (next) {
        return next->size;
    }
    return MAX_OTA_SLOT_BYTES;
}

OtaAckPayload ota_handle_begin_cmd(const uint8_t* data, size_t len, bool owner_auth, uint16_t att_mtu) {
    xSemaphoreTake(s_ota_mutex, portMAX_DELAY);

    OtaAckPayload ack{};
    uint16_t chunk_cap = compute_chunk_cap(att_mtu);

    if (!owner_auth) {
        ack = make_ack_locked();
        ack.ota_state = OTA_STATE_ERROR;
        ack.error_code = OTA_ERR_UNAUTHENTICATED;
        xSemaphoreGive(s_ota_mutex);
        return ack;
    }

    if (att_mtu < OTA_MIN_ATT_MTU || chunk_cap == 0) {
        ack = make_ack_locked();
        ack.ota_state = OTA_STATE_ERROR;
        ack.error_code = OTA_ERR_MTU_TOO_SMALL;
        xSemaphoreGive(s_ota_mutex);
        return ack;
    }

    if (s_state != OTA_STATE_IDLE && s_state != OTA_STATE_ERROR) {
        ack = make_ack_locked();
        ack.ota_state = static_cast<uint8_t>(s_state);
        ack.error_code = OTA_ERR_BUSY;
        xSemaphoreGive(s_ota_mutex);
        return ack;
    }

    if (len != sizeof(OtaBeginCmd)) {
        ack = make_ack_locked();
        ack.ota_state = OTA_STATE_ERROR;
        ack.error_code = OTA_ERR_IMAGE_SIZE;
        xSemaphoreGive(s_ota_mutex);
        return ack;
    }

    OtaBeginCmd cmd{};
    memcpy(&cmd, data, sizeof(cmd));

    auto reject_begin = [&](OtaErrorCode code) {
        s_state = OTA_STATE_ERROR;
        s_error = code;
        s_session_id = cmd.session_id;
        s_staged_offset = 0;
        s_max_chunk_payload = chunk_cap;
        s_error_banner_until_ms = millis() + 3500;
        OtaAckPayload out = make_ack_locked();
        xSemaphoreGive(s_ota_mutex);
        emit_ack(out, true);
        return out;
    };

    if (cmd.session_id == 0) {
        return reject_begin(OTA_ERR_SESSION_MISMATCH);
    }
    if (cmd.hardware_id != HW_ID_LILBEAN_V1) {
        return reject_begin(OTA_ERR_HW_MISMATCH);
    }
    if (cmd.target_fw_version_code <= LILBEAN_FW_VERSION_CODE) {
        return reject_begin(OTA_ERR_VERSION_POLICY);
    }

    uint32_t max_slot = ota_get_max_slot_size();
    if (cmd.image_size == 0 || cmd.image_size > max_slot) {
        return reject_begin(OTA_ERR_IMAGE_SIZE);
    }

    OtaErrorCode bat_err = battery_check_ota_ready();
    if (bat_err != OTA_ERR_NONE) {
        return reject_begin(bat_err);
    }

    if (!verify_lbo1_ecdsa(cmd.hardware_id, cmd.target_fw_version_code, cmd.image_size,
                           cmd.image_sha256, cmd.ecdsa_sig_r_s)) {
        return reject_begin(OTA_ERR_BAD_SIGNATURE);
    }

    s_session_id = cmd.session_id;
    s_hw_id = cmd.hardware_id;
    s_target_fw_ver = cmd.target_fw_version_code;
    s_image_size = cmd.image_size;
    memcpy(s_expected_sha256, cmd.image_sha256, 32);
    memcpy(s_sig_rs, cmd.ecdsa_sig_r_s, 64);
    s_max_chunk_payload = chunk_cap;
    s_staged_offset = 0;
    s_written_offset = 0;
    s_write_buf_len = 0;
    s_flush_pending = false;
    s_begin_flash_pending = false;
    s_finish_pending = false;
    s_abort_pending = false;
    s_state = OTA_STATE_AWAITING_TOUCH_CONFIRM;
    s_error = OTA_ERR_NONE;
    s_confirm_deadline_ms = millis() + OTA_CONFIRM_TIMEOUT_MS;

    ack = make_ack_locked();
    xSemaphoreGive(s_ota_mutex);
    emit_ack(ack, true);
    return ack;
}

OtaAckPayload ota_handle_finish_cmd(const uint8_t* data, size_t len, bool owner_auth) {
    xSemaphoreTake(s_ota_mutex, portMAX_DELAY);

    if (!owner_auth) {
        OtaAckPayload ack = make_ack_locked();
        ack.error_code = OTA_ERR_UNAUTHENTICATED;
        xSemaphoreGive(s_ota_mutex);
        return ack;
    }
    if (len != sizeof(OtaFinishCmd)) {
        OtaAckPayload ack = make_ack_locked();
        ack.error_code = OTA_ERR_IMAGE_SIZE;
        xSemaphoreGive(s_ota_mutex);
        emit_ack(ack, true);
        return ack;
    }

    OtaFinishCmd cmd{};
    memcpy(&cmd, data, sizeof(cmd));

    if (s_state != OTA_STATE_RECEIVING) {
        OtaAckPayload ack = make_ack_locked();
        ack.error_code = OTA_ERR_BUSY;
        xSemaphoreGive(s_ota_mutex);
        emit_ack(ack, true);
        return ack;
    }
    if (cmd.session_id != s_session_id) {
        OtaAckPayload ack = make_ack_locked();
        ack.error_code = OTA_ERR_SESSION_MISMATCH;
        xSemaphoreGive(s_ota_mutex);
        emit_ack(ack, true);
        return ack;
    }
    if (cmd.final_size != s_image_size || s_staged_offset != s_image_size) {
        OtaAckPayload ack = make_ack_locked();
        ack.error_code = OTA_ERR_IMAGE_SIZE;
        xSemaphoreGive(s_ota_mutex);
        emit_ack(ack, true);
        return ack;
    }

    s_finish_pending = true;
    OtaAckPayload ack = make_ack_locked();
    xSemaphoreGive(s_ota_mutex);
    return ack;
}

OtaAckPayload ota_handle_abort_cmd(const uint8_t* data, size_t len, bool owner_auth) {
    xSemaphoreTake(s_ota_mutex, portMAX_DELAY);

    if (!owner_auth) {
        OtaAckPayload ack = make_ack_locked();
        ack.error_code = OTA_ERR_UNAUTHENTICATED;
        xSemaphoreGive(s_ota_mutex);
        return ack;
    }

    uint32_t req_sid = 0;
    if (len == sizeof(OtaAbortCmd)) {
        OtaAbortCmd cmd{};
        memcpy(&cmd, data, sizeof(cmd));
        req_sid = cmd.session_id;
    }

    if (s_session_id != 0 && req_sid != 0 && req_sid != s_session_id &&
        (s_state == OTA_STATE_AWAITING_TOUCH_CONFIRM || s_state == OTA_STATE_RECEIVING)) {
        OtaAckPayload ack = make_ack_locked();
        ack.error_code = OTA_ERR_SESSION_MISMATCH;
        xSemaphoreGive(s_ota_mutex);
        emit_ack(ack, true);
        return ack;
    }

    s_abort_pending = true;
    s_state = OTA_STATE_IDLE;
    s_error = OTA_ERR_NONE;
    s_staged_offset = 0;
    s_write_buf_len = 0;
    s_flush_pending = false;
    s_begin_flash_pending = false;
    s_finish_pending = false;

    OtaAckPayload ack = make_ack_locked();
    xSemaphoreGive(s_ota_mutex);
    emit_ack(ack, true);
    return ack;
}

void ota_handle_data_chunk(const uint8_t* data, size_t len, bool owner_auth, uint16_t att_mtu) {
    xSemaphoreTake(s_ota_mutex, portMAX_DELAY);

    auto reject_chunk = [&](OtaErrorCode code) {
        OtaAckPayload ack = make_ack_locked();
        ack.error_code = static_cast<uint8_t>(code);
        xSemaphoreGive(s_ota_mutex);
        emit_ack(ack, false);
    };

    if (!owner_auth) {
        reject_chunk(OTA_ERR_UNAUTHENTICATED);
        return;
    }
    if (s_state != OTA_STATE_RECEIVING || s_begin_flash_pending) {
        reject_chunk(OTA_ERR_BUSY);
        return;
    }
    if (len <= sizeof(OtaDataHeader)) {
        reject_chunk(OTA_ERR_IMAGE_SIZE);
        return;
    }

    OtaDataHeader hdr{};
    memcpy(&hdr, data, sizeof(hdr));
    size_t payload_len = len - sizeof(hdr);

    if (hdr.session_id != s_session_id) {
        reject_chunk(OTA_ERR_SESSION_MISMATCH);
        return;
    }

    uint16_t cap = compute_chunk_cap(att_mtu);
    if (cap == 0 || payload_len > s_max_chunk_payload || payload_len > cap) {
        reject_chunk(OTA_ERR_IMAGE_SIZE);
        return;
    }

    if (hdr.offset != s_staged_offset) {
        reject_chunk(OTA_ERR_OFFSET_MISMATCH);
        return;
    }

    if (s_staged_offset + payload_len > s_image_size) {
        reject_chunk(OTA_ERR_IMAGE_SIZE);
        return;
    }

    if (s_write_buf_len + payload_len > WRITE_BUF_SIZE) {
        reject_chunk(OTA_ERR_BUSY);
        return;
    }

    memcpy(s_write_buf + s_write_buf_len, data + sizeof(hdr), payload_len);
    s_write_buf_len += payload_len;
    s_staged_offset += static_cast<uint32_t>(payload_len);
    s_last_rx_ms = millis();

    bool defer_ack_for_flush = (s_write_buf_len >= 3584) || (s_staged_offset == s_image_size);
    if (defer_ack_for_flush) {
        s_flush_pending = true;
        xSemaphoreGive(s_ota_mutex);
        return;
    }

    OtaAckPayload ack = make_ack_locked();
    xSemaphoreGive(s_ota_mutex);
    emit_ack(ack, false);
}

void ota_on_touch_confirm() {
    xSemaphoreTake(s_ota_mutex, portMAX_DELAY);
    if (s_state == OTA_STATE_AWAITING_TOUCH_CONFIRM) {
        s_begin_flash_pending = true;
    }
    xSemaphoreGive(s_ota_mutex);
}

void ota_on_touch_cancel() {
    xSemaphoreTake(s_ota_mutex, portMAX_DELAY);
    if (s_state == OTA_STATE_AWAITING_TOUCH_CONFIRM) {
        reset_session_locked(OTA_STATE_ERROR, OTA_ERR_TOUCH_DENIED);
        OtaAckPayload ack = make_ack_locked();
        xSemaphoreGive(s_ota_mutex);
        emit_ack(ack, true);
        return;
    }
    xSemaphoreGive(s_ota_mutex);
}

static bool verify_written_partition_readback(
    const esp_partition_t* part,
    uint32_t image_size,
    const uint8_t expected_sha[32],
    uint16_t hw_id,
    uint32_t fw_ver,
    const uint8_t sig_rs[64],
    OtaErrorCode* out_err
) {
    uint8_t buf[4096];
    mbedtls_sha256_context ctx;
    mbedtls_sha256_init(&ctx);
    if (mbedtls_sha256_starts(&ctx, 0) != 0) {
        mbedtls_sha256_free(&ctx);
        *out_err = OTA_ERR_HASH_MISMATCH;
        return false;
    }

    uint32_t off = 0;
    while (off < image_size) {
        size_t chunk = image_size - off;
        if (chunk > sizeof(buf)) chunk = sizeof(buf);
        if (esp_partition_read(part, off, buf, chunk) != ESP_OK) {
            mbedtls_sha256_free(&ctx);
            *out_err = OTA_ERR_HASH_MISMATCH;
            return false;
        }
        mbedtls_sha256_update(&ctx, buf, chunk);
        off += static_cast<uint32_t>(chunk);
        yield();
    }

    uint8_t actual_sha[32] = {};
    mbedtls_sha256_finish(&ctx, actual_sha);
    mbedtls_sha256_free(&ctx);

    if (memcmp(actual_sha, expected_sha, 32) != 0) {
        *out_err = OTA_ERR_HASH_MISMATCH;
        return false;
    }

    if (!verify_lbo1_ecdsa(hw_id, fw_ver, image_size, actual_sha, sig_rs)) {
        *out_err = OTA_ERR_BAD_SIGNATURE;
        return false;
    }

    *out_err = OTA_ERR_NONE;
    return true;
}

void ota_poll(uint32_t now_ms) {
    xSemaphoreTake(s_ota_mutex, portMAX_DELAY);

    // 1. Handle deferred abort from BLE
    if (s_abort_pending) {
        s_abort_pending = false;
        xSemaphoreGive(s_ota_mutex);
        abort_esp_ota_if_active();
        return;
    }

    // 2. Touch confirm timeout
    if (s_state == OTA_STATE_AWAITING_TOUCH_CONFIRM && !s_begin_flash_pending) {
        if (static_cast<int32_t>(now_ms - s_confirm_deadline_ms) >= 0) {
            reset_session_locked(OTA_STATE_ERROR, OTA_ERR_TOUCH_TIMEOUT);
            OtaAckPayload ack = make_ack_locked();
            xSemaphoreGive(s_ota_mutex);
            emit_ack(ack, true);
            return;
        }
    }

    // 3. Begin flash erase & OTA handle after physical touch confirmation
    if (s_begin_flash_pending) {
        s_begin_flash_pending = false;
        uint32_t sz = s_image_size;
        xSemaphoreGive(s_ota_mutex);

        // Re-check battery readiness right before erasing flash
        OtaErrorCode bat_err = battery_check_ota_ready();
        if (bat_err != OTA_ERR_NONE) {
            xSemaphoreTake(s_ota_mutex, portMAX_DELAY);
            reset_session_locked(OTA_STATE_ERROR, bat_err);
            OtaAckPayload ack = make_ack_locked();
            xSemaphoreGive(s_ota_mutex);
            emit_ack(ack, true);
            return;
        }

        const esp_partition_t* next = esp_ota_get_next_update_partition(nullptr);
        esp_ota_handle_t handle = 0;
        esp_err_t err = next ? esp_ota_begin(next, sz, &handle) : ESP_ERR_NOT_FOUND;

        xSemaphoreTake(s_ota_mutex, portMAX_DELAY);
        if (err != ESP_OK) {
            Serial.printf("[OTA] esp_ota_begin failed: 0x%x\n", err);
            reset_session_locked(OTA_STATE_ERROR, OTA_ERR_FLASH_WRITE);
            OtaAckPayload ack = make_ack_locked();
            xSemaphoreGive(s_ota_mutex);
            emit_ack(ack, true);
            return;
        }

        s_update_part = next;
        s_ota_handle = handle;
        s_ota_handle_active = true;
        s_staged_offset = 0;
        s_written_offset = 0;
        s_write_buf_len = 0;
        s_last_rx_ms = millis();
        s_state = OTA_STATE_RECEIVING;
        s_error = OTA_ERR_NONE;
        OtaAckPayload ack = make_ack_locked();
        xSemaphoreGive(s_ota_mutex);
        emit_ack(ack, true);
        return;
    }

    // 4. Flush 4KB write buffer to flash
    if (s_state == OTA_STATE_RECEIVING && s_flush_pending && s_write_buf_len > 0) {
        uint8_t local_buf[WRITE_BUF_SIZE];
        size_t flush_len = s_write_buf_len;
        memcpy(local_buf, s_write_buf, flush_len);
        s_write_buf_len = 0;
        s_flush_pending = false;
        esp_ota_handle_t handle = s_ota_handle;
        xSemaphoreGive(s_ota_mutex);

        esp_err_t werr = esp_ota_write(handle, local_buf, flush_len);

        xSemaphoreTake(s_ota_mutex, portMAX_DELAY);
        if (werr != ESP_OK) {
            Serial.printf("[OTA] esp_ota_write failed: 0x%x\n", werr);
            xSemaphoreGive(s_ota_mutex);
            abort_esp_ota_if_active();
            xSemaphoreTake(s_ota_mutex, portMAX_DELAY);
            reset_session_locked(OTA_STATE_ERROR, OTA_ERR_FLASH_WRITE);
            OtaAckPayload ack = make_ack_locked();
            xSemaphoreGive(s_ota_mutex);
            emit_ack(ack, true);
            return;
        }
        s_written_offset += static_cast<uint32_t>(flush_len);
        OtaAckPayload ack = make_ack_locked();
        xSemaphoreGive(s_ota_mutex);
        emit_ack(ack, false);
        return;
    }

    // 5. Handle OTA_FINISH verification & activation
    if (s_state == OTA_STATE_RECEIVING && s_finish_pending) {
        s_finish_pending = false;
        uint8_t tail_buf[WRITE_BUF_SIZE];
        size_t tail_len = s_write_buf_len;
        if (tail_len > 0) {
            memcpy(tail_buf, s_write_buf, tail_len);
            s_write_buf_len = 0;
        }

        esp_ota_handle_t handle = s_ota_handle;
        const esp_partition_t* part = s_update_part;
        uint32_t expected_sz = s_image_size;
        uint8_t expected_sha[32];
        uint8_t sig_rs[64];
        memcpy(expected_sha, s_expected_sha256, 32);
        memcpy(sig_rs, s_sig_rs, 64);
        uint16_t hw_id = s_hw_id;
        uint32_t fw_ver = s_target_fw_ver;

        s_state = OTA_STATE_VERIFYING;
        s_error = OTA_ERR_NONE;
        OtaAckPayload ver_ack = make_ack_locked();
        xSemaphoreGive(s_ota_mutex);

        emit_ack(ver_ack, false);
        if (s_ui_refresh_fn) s_ui_refresh_fn();

        if (tail_len > 0) {
            if (esp_ota_write(handle, tail_buf, tail_len) != ESP_OK) {
                abort_esp_ota_if_active();
                xSemaphoreTake(s_ota_mutex, portMAX_DELAY);
                reset_session_locked(OTA_STATE_ERROR, OTA_ERR_FLASH_WRITE);
                OtaAckPayload ack = make_ack_locked();
                xSemaphoreGive(s_ota_mutex);
                emit_ack(ack, true);
                return;
            }
            s_written_offset += static_cast<uint32_t>(tail_len);
        }

        if (s_written_offset != expected_sz) {
            abort_esp_ota_if_active();
            xSemaphoreTake(s_ota_mutex, portMAX_DELAY);
            reset_session_locked(OTA_STATE_ERROR, OTA_ERR_IMAGE_SIZE);
            OtaAckPayload ack = make_ack_locked();
            xSemaphoreGive(s_ota_mutex);
            emit_ack(ack, true);
            return;
        }

        // Verify entire inactive partition read-back SHA-256 + ECDSA P-256
        OtaErrorCode verify_err = OTA_ERR_NONE;
        if (!verify_written_partition_readback(part, expected_sz, expected_sha,
                                               hw_id, fw_ver, sig_rs, &verify_err)) {
            abort_esp_ota_if_active();
            xSemaphoreTake(s_ota_mutex, portMAX_DELAY);
            reset_session_locked(OTA_STATE_ERROR, verify_err);
            OtaAckPayload ack = make_ack_locked();
            xSemaphoreGive(s_ota_mutex);
            emit_ack(ack, true);
            return;
        }

        if (esp_ota_end(handle) != ESP_OK) {
            s_ota_handle = 0;
            s_ota_handle_active = false;
            xSemaphoreTake(s_ota_mutex, portMAX_DELAY);
            reset_session_locked(OTA_STATE_ERROR, OTA_ERR_OTA_ACTIVATE);
            OtaAckPayload ack = make_ack_locked();
            xSemaphoreGive(s_ota_mutex);
            emit_ack(ack, true);
            return;
        }
        s_ota_handle = 0;
        s_ota_handle_active = false;

        if (esp_ota_set_boot_partition(part) != ESP_OK) {
            xSemaphoreTake(s_ota_mutex, portMAX_DELAY);
            reset_session_locked(OTA_STATE_ERROR, OTA_ERR_OTA_ACTIVATE);
            OtaAckPayload ack = make_ack_locked();
            xSemaphoreGive(s_ota_mutex);
            emit_ack(ack, true);
            return;
        }

        xSemaphoreTake(s_ota_mutex, portMAX_DELAY);
        s_state = OTA_STATE_REBOOTING;
        s_error = OTA_ERR_NONE;
        OtaAckPayload rbt_ack = make_ack_locked();
        xSemaphoreGive(s_ota_mutex);

        emit_ack(rbt_ack, true);
        if (s_ui_refresh_fn) s_ui_refresh_fn();
        delay(450);
        esp_restart();
        return;
    }

    // 6. Receiving inactivity timeout (30s)
    if (s_state == OTA_STATE_RECEIVING && (now_ms - s_last_rx_ms >= OTA_RX_TIMEOUT_MS)) {
        reset_session_locked(OTA_STATE_ERROR, OTA_ERR_TOUCH_TIMEOUT);
        OtaAckPayload ack = make_ack_locked();
        xSemaphoreGive(s_ota_mutex);
        abort_esp_ota_if_active();
        emit_ack(ack, true);
        return;
    }

    // 7. Auto-clear OTA_STATE_ERROR back to IDLE after banner expires
    if (s_state == OTA_STATE_ERROR && static_cast<int32_t>(now_ms - s_error_banner_until_ms) >= 0) {
        s_state = OTA_STATE_IDLE;
    }

    xSemaphoreGive(s_ota_mutex);
}

OtaState ota_get_state() {
    return s_state;
}

OtaAckPayload ota_get_last_ack() {
    xSemaphoreTake(s_ota_mutex, portMAX_DELAY);
    OtaAckPayload ack = make_ack_locked();
    xSemaphoreGive(s_ota_mutex);
    return ack;
}

uint32_t ota_get_target_version() {
    return s_target_fw_ver;
}

uint32_t ota_get_confirm_remaining_ms(uint32_t now_ms) {
    if (s_state != OTA_STATE_AWAITING_TOUCH_CONFIRM) return 0;
    int32_t diff = static_cast<int32_t>(s_confirm_deadline_ms - now_ms);
    return (diff > 0) ? static_cast<uint32_t>(diff) : 0;
}

uint32_t ota_get_rx_bytes() {
    return s_staged_offset;
}

uint32_t ota_get_total_bytes() {
    return s_image_size;
}

uint8_t ota_get_error_code() {
    return static_cast<uint8_t>(s_error);
}

bool ota_is_error_banner_active(uint32_t now_ms) {
    return (s_state == OTA_STATE_ERROR) && (static_cast<int32_t>(s_error_banner_until_ms - now_ms) > 0);
}

} // namespace lilbean
