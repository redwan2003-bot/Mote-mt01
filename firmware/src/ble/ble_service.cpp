#include "ble/ble_service.h"
#include "board_config.h"
#include "app_state.h"
#include "storage/nvs_store.h"
#include "battery/battery_monitor.h"
#include "ota/ota_manager.h"
#include "net/server_monitor.h"
#include "display/oled_video_player.h"

#include <Arduino.h>
#include <NimBLEDevice.h>
#include <NimBLEBeacon.h>
#include <esp_mac.h>
#include <string.h>
#include <stdio.h>

namespace lilbean {

static char s_device_name[24] = "Lil Bean";
static NimBLEServer* s_server = nullptr;
static NimBLECharacteristic* s_char_device_info = nullptr;
static NimBLECharacteristic* s_char_status = nullptr;
static NimBLECharacteristic* s_char_owner_ctrl = nullptr;
static NimBLECharacteristic* s_char_ota_ctrl = nullptr;
static NimBLECharacteristic* s_char_ota_data = nullptr;
static NimBLECharacteristic* s_char_ota_ack = nullptr;

static bool s_ble_ready = false;
static bool s_connected = false;
static uint16_t s_conn_handle = BLE_HS_CONN_HANDLE_NONE;
static uint16_t s_owner_conn_handle = BLE_HS_CONN_HANDLE_NONE;
static bool s_owner_auth = false;
static uint16_t s_pending_reject_handle = BLE_HS_CONN_HANDLE_NONE;
static uint32_t s_last_status_notify_ms = 0;

static NimBLEAdvertisementData s_adv_data_gatt;
static NimBLEAdvertisementData s_adv_data_beacon;
static NimBLEAdvertisementData s_scan_data;
static uint32_t s_last_adv_switch_ms = 0;
static bool s_adv_is_beacon = false;
static uint32_t s_sos_active_until_ms = 0;
static uint32_t s_sos_seq_num = 0;
static uint8_t  s_sos_trigger_type = 0;

static bool addr_matches_owner(const NimBLEAddress& id_addr) {
    const OwnerBinding& owner = nvs_get_owner();
    if (!owner.bonded) {
        return false;
    }
    return (id_addr.getType() == owner.addr_type) &&
           (memcmp(id_addr.getVal(), owner.addr_val, 6) == 0);
}

static bool is_authenticated_owner_conn(const NimBLEConnInfo& connInfo) {
    if (!s_owner_auth) return false;
    if (connInfo.getConnHandle() != s_owner_conn_handle) return false;
    if (!connInfo.isEncrypted() || !connInfo.isAuthenticated()) return false;
    return addr_matches_owner(connInfo.getIdAddress());
}

static DeviceInfoPayload build_device_info() {
    DeviceInfoPayload info{};
    info.protocol_version = PROTOCOL_VERSION;
    info.hardware_id = HW_ID_LILBEAN_V1;
    info.fw_version_code = LILBEAN_FW_VERSION_CODE;
    strncpy(info.fw_version_str, LILBEAN_FW_VERSION_STR, sizeof(info.fw_version_str) - 1);
    strncpy(info.hw_model_str, LILBEAN_HW_MODEL, sizeof(info.hw_model_str) - 1);
    info.max_ota_slot_size = ota_get_max_slot_size();

    uint8_t flags = 0;
    if (nvs_get_owner().bonded) flags |= DEV_FLAG_OWNER_BONDED;
    if (app_state_is_pairing_window_open()) flags |= DEV_FLAG_PAIRING_WINDOW_OPEN;
#if BAT_DIVIDER_POPULATED
    flags |= DEV_FLAG_BAT_DIV_POPULATED;
#endif
    if (ota_is_rollback_enabled()) flags |= DEV_FLAG_ROLLBACK_ENABLED;
    info.flags = flags;
    return info;
}

static StatusPayloadV2 build_status(bool include_sensitive) {
    StatusPayloadV2 v2{};
    StatusPayload& st = v2.base;
    st.protocol_version = static_cast<uint8_t>(PROTOCOL_VERSION);
    st.battery_state = static_cast<uint8_t>(battery_get_state());
    st.link_auth_state = static_cast<uint8_t>(app_state_get_link_auth_state());
    st.device_mode = static_cast<uint8_t>(app_state_get_device_mode());
    st.battery_mv = (include_sensitive && st.battery_state != BAT_STATE_UNKNOWN)
                        ? battery_get_mv()
                        : 0;
    st.active_ota_slot = ota_get_active_slot();
    st.pending_verify = ota_is_pending_verify() ? 1 : 0;
    st.uptime_sec = millis() / 1000;
    if (include_sensitive && nvs_get_owner().bonded) {
        memcpy(st.owner_tag, nvs_get_owner().owner_tag, 8);
    }
    v2.active_expr = app_state_get_active_expression();
    v2.pack_and_shader = static_cast<uint8_t>(
        ((app_state_get_pack_id() & 0x0F) << 4) | (app_state_get_shader_mode() & 0x0F)
    );
    return v2;
}

class LilBeanServerCallbacks : public NimBLEServerCallbacks {
    void onConnect(NimBLEServer* pServer, NimBLEConnInfo& connInfo) override {
        s_connected = true;
        s_conn_handle = connInfo.getConnHandle();
        Serial.printf("[BLE] Connected handle=%u addr=%s id=%s\n",
                      connInfo.getConnHandle(),
                      connInfo.getAddress().toString().c_str(),
                      connInfo.getIdAddress().toString().c_str());

        // Standard iOS Settings -> Bluetooth pairing trigger:
        // Request security immediately so iOS pops up system pairing modal
        NimBLEDevice::startSecurity(connInfo.getConnHandle());
    }

    void onDisconnect(NimBLEServer* pServer, NimBLEConnInfo& connInfo, int reason) override {
        Serial.printf("[BLE] Disconnected handle=%u reason=0x%x\n",
                      connInfo.getConnHandle(), reason);
        if (connInfo.getConnHandle() == s_owner_conn_handle) {
            s_owner_auth = false;
            s_owner_conn_handle = BLE_HS_CONN_HANDLE_NONE;
            app_state_on_owner_disconnected();
        }
        if (pServer->getConnectedCount() == 0) {
            s_connected = false;
            s_conn_handle = BLE_HS_CONN_HANDLE_NONE;
            s_adv_is_beacon = false;
            NimBLEAdvertising* adv = NimBLEDevice::getAdvertising();
            if (adv) {
                adv->setAdvertisementData(s_adv_data_gatt);
                adv->start();
            }
        } else {
            NimBLEDevice::startAdvertising();
        }
    }

    uint32_t onPassKeyDisplay() override {
        bool allow_pair = app_state_is_pairing_window_open();
        if (!allow_pair) {
            Serial.println("[BLE] Rejecting pairing attempt: pairing window closed.");
            s_pending_reject_handle = s_conn_handle;
            return (esp_random() % 899999) + 100000;
        }

        uint32_t passkey = esp_random() % 1000000;
        if (passkey == 123456) {
            passkey = 123457;
        }
        app_state_on_passkey_display(passkey);
        Serial.printf("[BLE] Pairing Passkey: %06lu\n", static_cast<unsigned long>(passkey));
        return passkey;
    }

    void onIdentity(NimBLEConnInfo& connInfo) override {
        if (connInfo.isEncrypted() && connInfo.isAuthenticated() && addr_matches_owner(connInfo.getIdAddress())) {
            s_owner_conn_handle = connInfo.getConnHandle();
            s_owner_auth = true;
            app_state_on_owner_authenticated(false);
        }
    }

    void onAuthenticationComplete(NimBLEConnInfo& connInfo) override {
        if (!connInfo.isEncrypted() || !connInfo.isAuthenticated()) {
            Serial.println("[BLE] Auth failed or not MITM-authenticated.");
            app_state_on_auth_failed();
            s_pending_reject_handle = connInfo.getConnHandle();
            return;
        }

        NimBLEAddress id_addr = connInfo.getIdAddress();
        const OwnerBinding& owner = nvs_get_owner();
        bool matches_existing = addr_matches_owner(id_addr);

        if (matches_existing) {
            s_owner_conn_handle = connInfo.getConnHandle();
            s_owner_auth = true;
            app_state_on_owner_authenticated(false);
            Serial.printf("[BLE] Bonded owner authenticated (id=%s)\n", id_addr.toString().c_str());
            return;
        }

        // Not existing owner: only permit if physical pairing window is open!
        if (!app_state_is_pairing_window_open()) {
            Serial.printf("[BLE] Unauthorized peer %s rejected (window closed)\n",
                          id_addr.toString().c_str());
            NimBLEDevice::deleteBond(id_addr);
            app_state_on_auth_failed();
            s_pending_reject_handle = connInfo.getConnHandle();
            return;
        }

        // Enforce single-owner policy: delete any prior bond before saving new owner
        if (owner.bonded) {
            NimBLEAddress old_addr(owner.addr_val, owner.addr_type);
            if (old_addr != id_addr) {
                NimBLEDevice::deleteBond(old_addr);
            }
        }
        int num_bonds = NimBLEDevice::getNumBonds();
        for (int i = num_bonds - 1; i >= 0; i--) {
            NimBLEAddress b = NimBLEDevice::getBondedAddress(i);
            if (b != id_addr) {
                NimBLEDevice::deleteBond(b);
            }
        }

        uint8_t new_tag[8];
        uint32_t r0 = esp_random();
        uint32_t r1 = esp_random();
        memcpy(new_tag, &r0, 4);
        memcpy(new_tag + 4, &r1, 4);

        nvs_set_owner(id_addr.getType(), id_addr.getVal(), new_tag);
        s_owner_conn_handle = connInfo.getConnHandle();
        s_owner_auth = true;
        app_state_on_owner_authenticated(true);
        Serial.printf("[BLE] New single owner bonded: %s\n", id_addr.toString().c_str());
    }
};

class DeviceInfoCallbacks : public NimBLECharacteristicCallbacks {
    void onRead(NimBLECharacteristic* pCharacteristic, NimBLEConnInfo& connInfo) override {
        DeviceInfoPayload info = build_device_info();
        pCharacteristic->setValue(reinterpret_cast<const uint8_t*>(&info), sizeof(info));
    }
};

class StatusCallbacks : public NimBLECharacteristicCallbacks {
    void onRead(NimBLECharacteristic* pCharacteristic, NimBLEConnInfo& connInfo) override {
        bool auth = is_authenticated_owner_conn(connInfo);
        StatusPayloadV2 st = build_status(auth);
        pCharacteristic->setValue(reinterpret_cast<const uint8_t*>(&st), sizeof(st));
    }
};

class OwnerCtrlCallbacks : public NimBLECharacteristicCallbacks {
    void onWrite(NimBLECharacteristic* pCharacteristic, NimBLEConnInfo& connInfo) override {
        NimBLEAttValue val = pCharacteristic->getValue();
        const uint8_t* bytes = val.data();
        size_t len = val.size();

        uint8_t op = (len > 0) ? bytes[0] : 0;
        OwnerCtrlAck resp{op, OWNER_STATUS_ERR_AUTH};

        if (!is_authenticated_owner_conn(connInfo)) {
            pCharacteristic->indicate(reinterpret_cast<const uint8_t*>(&resp), sizeof(resp),
                                      connInfo.getConnHandle());
            return;
        }

        if (len == 0) {
            resp.status = OWNER_STATUS_ERR_ARG;
            pCharacteristic->indicate(reinterpret_cast<const uint8_t*>(&resp), sizeof(resp),
                                      connInfo.getConnHandle());
            return;
        }

        switch (op) {
            case OWNER_OP_HEARTBEAT_ACK: {
                if (len != sizeof(OwnerHeartbeatCmd)) {
                    resp.status = OWNER_STATUS_ERR_ARG;
                } else {
                    OwnerHeartbeatCmd cmd{};
                    memcpy(&cmd, bytes, sizeof(cmd));
                    app_state_on_heartbeat_ack(cmd.unix_epoch_sec, cmd.tz_offset_min);
                    resp.status = OWNER_STATUS_OK;
                }
                break;
            }
            case OWNER_OP_SET_MOOD: {
                if (len == sizeof(OwnerSetMoodCmd)) {
                    OwnerSetMoodCmd cmd{};
                    memcpy(&cmd, bytes, sizeof(cmd));
                    resp.status = app_state_on_set_mood(cmd.mood_id, false)
                                      ? OWNER_STATUS_OK
                                      : OWNER_STATUS_ERR_ARG;
                } else if (len == sizeof(OwnerSetMoodExCmd)) {
                    OwnerSetMoodExCmd cmd{};
                    memcpy(&cmd, bytes, sizeof(cmd));
                    bool live_only = (cmd.flags & MOOD_FLAG_LIVE_ONLY) != 0;
                    resp.status = app_state_on_set_mood(cmd.expr_id, live_only)
                                      ? OWNER_STATUS_OK
                                      : OWNER_STATUS_ERR_ARG;
                } else {
                    resp.status = OWNER_STATUS_ERR_ARG;
                }
                break;
            }
            case OWNER_OP_SET_SHADER: {
                if (len != sizeof(OwnerSetShaderCmd)) {
                    resp.status = OWNER_STATUS_ERR_ARG;
                } else {
                    OwnerSetShaderCmd cmd{};
                    memcpy(&cmd, bytes, sizeof(cmd));
                    bool live_only = (cmd.flags & MOOD_FLAG_LIVE_ONLY) != 0;
                    resp.status = app_state_on_set_shader(cmd.shader_mode, live_only)
                                      ? OWNER_STATUS_OK
                                      : OWNER_STATUS_ERR_ARG;
                }
                break;
            }
            case OWNER_OP_SET_PACK: {
                if (len != sizeof(OwnerSetPackCmd)) {
                    resp.status = OWNER_STATUS_ERR_ARG;
                } else {
                    OwnerSetPackCmd cmd{};
                    memcpy(&cmd, bytes, sizeof(cmd));
                    resp.status = app_state_on_set_pack(cmd.pack_id)
                                      ? OWNER_STATUS_OK
                                      : OWNER_STATUS_ERR_ARG;
                }
                break;
            }
            case OWNER_OP_SET_COMBO: {
                if (len != sizeof(OwnerSetComboCmd)) {
                    resp.status = OWNER_STATUS_ERR_ARG;
                } else {
                    OwnerSetComboCmd cmd{};
                    memcpy(&cmd, bytes, sizeof(cmd));
                    GotchaCombo combo{};
                    combo.step_count = cmd.step_count;
                    memcpy(combo.steps, cmd.steps, 4);
                    combo.step_dur_100ms = cmd.step_dur_100ms;
                    combo.shader_override = cmd.shader_override;
                    combo.reserved = 0;
                    resp.status = app_state_on_set_combo(cmd.slot, combo, cmd.flags)
                                      ? OWNER_STATUS_OK
                                      : OWNER_STATUS_ERR_ARG;
                }
                break;
            }
            case OWNER_OP_SET_WIFI_CREDS: {
                if (len != sizeof(OwnerSetWifiCredsCmd)) {
                    resp.status = OWNER_STATUS_ERR_ARG;
                } else {
                    OwnerSetWifiCredsCmd cmd{};
                    memcpy(&cmd, bytes, sizeof(cmd));
                    cmd.ssid[sizeof(cmd.ssid) - 1] = '\0';
                    cmd.pass[sizeof(cmd.pass) - 1] = '\0';
                    resp.status = server_monitor_set_wifi(cmd.ssid, cmd.pass)
                                      ? OWNER_STATUS_OK
                                      : OWNER_STATUS_ERR_ARG;
                }
                break;
            }
            case OWNER_OP_SET_SERVER_TARGET: {
                if (len != sizeof(OwnerSetServerTargetCmd)) {
                    resp.status = OWNER_STATUS_ERR_ARG;
                } else {
                    OwnerSetServerTargetCmd cmd{};
                    memcpy(&cmd, bytes, sizeof(cmd));
                    cmd.host[sizeof(cmd.host) - 1] = '\0';
                    cmd.token[sizeof(cmd.token) - 1] = '\0';
                    resp.status = server_monitor_set_target(cmd.slot, cmd.host, cmd.port, cmd.token)
                                      ? OWNER_STATUS_OK
                                      : OWNER_STATUS_ERR_ARG;
                }
                break;
            }
            case OWNER_OP_SET_SERVER_MONITOR: {
                if (len != sizeof(OwnerSetServerMonitorCmd)) {
                    resp.status = OWNER_STATUS_ERR_ARG;
                } else {
                    OwnerSetServerMonitorCmd cmd{};
                    memcpy(&cmd, bytes, sizeof(cmd));
                    app_state_on_set_server_monitor(cmd.enable != 0);
                    resp.status = OWNER_STATUS_OK;
                }
                break;
            }
            case OWNER_OP_VIDEO_FRAME: {
                if (len < 4) {
                    resp.status = OWNER_STATUS_ERR_ARG;
                } else {
                    uint8_t flags = bytes[1];
                    uint16_t dst_offset = static_cast<uint16_t>(bytes[2]) |
                                          (static_cast<uint16_t>(bytes[3]) << 8);
                    bool ok = oled_video_push_chunk(flags, dst_offset, bytes + 4, len - 4);
                    if (ok && (flags & VIDEO_FLAG_CLEAR) == 0) {
                        app_state_wake_up(millis());
                        app_state_set_page(PAGE_LOVE_ANIM);
                    }
                    resp.status = ok ? OWNER_STATUS_OK : OWNER_STATUS_ERR_ARG;
                    if ((flags & VIDEO_FLAG_NO_ACK) != 0) {
                        return;
                    }
                }
                break;
            }
            case OWNER_OP_SET_FINDER_PHONE: {
                if (len != sizeof(OwnerSetFinderPhoneCmd)) {
                    resp.status = OWNER_STATUS_ERR_ARG;
                } else {
                    OwnerSetFinderPhoneCmd cmd{};
                    memcpy(&cmd, bytes, sizeof(cmd));
                    cmd.phone[sizeof(cmd.phone) - 1] = '\0';
                    resp.status = app_state_on_set_finder_phone(cmd.phone)
                                      ? OWNER_STATUS_OK
                                      : OWNER_STATUS_ERR_ARG;
                }
                break;
            }
            case OWNER_OP_UNPAIR_OWNER: {
                if (len != 1) {
                    resp.status = OWNER_STATUS_ERR_ARG;
                } else {
                    resp.status = OWNER_STATUS_OK;
                    pCharacteristic->indicate(reinterpret_cast<const uint8_t*>(&resp), sizeof(resp),
                                              connInfo.getConnHandle());
                    app_state_on_unpair_owner();
                    return;
                }
                break;
            }
            case OWNER_OP_PING_FIND: {
                if (len != 1) {
                    resp.status = OWNER_STATUS_ERR_ARG;
                } else {
                    app_state_on_ping_find();
                    resp.status = OWNER_STATUS_OK;
                }
                break;
            }
            case OWNER_OP_HEARTBEAT_SEND: {
                app_state_on_incoming_heartbeat();
                resp.status = OWNER_STATUS_OK;
                break;
            }
            case OWNER_OP_SET_LOVE_NOTE: {
                if (len != sizeof(OwnerSetLoveNoteCmd)) {
                    resp.status = OWNER_STATUS_ERR_ARG;
                } else {
                    OwnerSetLoveNoteCmd cmd{};
                    memcpy(&cmd, bytes, sizeof(cmd));
                    cmd.note_text[sizeof(cmd.note_text) - 1] = '\0';
                    resp.status = app_state_on_set_love_note(cmd.note_idx, cmd.note_text)
                                      ? OWNER_STATUS_OK
                                      : OWNER_STATUS_ERR_ARG;
                }
                break;
            }
            case OWNER_OP_SET_DECISION_ITEMS: {
                if (len != sizeof(OwnerSetDecisionCmd)) {
                    resp.status = OWNER_STATUS_ERR_ARG;
                } else {
                    OwnerSetDecisionCmd cmd{};
                    memcpy(&cmd, bytes, sizeof(cmd));
                    resp.status = app_state_on_set_decision_choices(cmd.choice_count, cmd.choices)
                                      ? OWNER_STATUS_OK
                                      : OWNER_STATUS_ERR_ARG;
                }
                break;
            }
            case OWNER_OP_TRIGGER_NIGHTLIGHT: {
                if (len != sizeof(OwnerNightlightCmd)) {
                    resp.status = OWNER_STATUS_ERR_ARG;
                } else {
                    OwnerNightlightCmd cmd{};
                    memcpy(&cmd, bytes, sizeof(cmd));
                    app_state_on_toggle_nightlight(cmd.enable != 0);
                    resp.status = OWNER_STATUS_OK;
                }
                break;
            }
            case OWNER_OP_SET_FEATURE_FLAGS: {
                if (len != sizeof(OwnerSetFeatureFlagsCmd)) {
                    resp.status = OWNER_STATUS_ERR_ARG;
                } else {
                    OwnerSetFeatureFlagsCmd cmd{};
                    memcpy(&cmd, bytes, sizeof(cmd));
                    app_state_set_feature_flags(cmd.flags);
                    resp.status = OWNER_STATUS_OK;
                }
                break;
            }
            default:
                resp.status = OWNER_STATUS_ERR_ARG;
                break;
        }

        pCharacteristic->indicate(reinterpret_cast<const uint8_t*>(&resp), sizeof(resp),
                                  connInfo.getConnHandle());
    }
};

class OtaCtrlCallbacks : public NimBLECharacteristicCallbacks {
    void onWrite(NimBLECharacteristic* pCharacteristic, NimBLEConnInfo& connInfo) override {
        bool auth = is_authenticated_owner_conn(connInfo);
        uint16_t mtu = connInfo.getMTU();
        NimBLEAttValue val = pCharacteristic->getValue();
        const uint8_t* bytes = val.data();
        size_t len = val.size();

        if (!auth) {
            OtaAckPayload ack = ota_get_last_ack();
            ack.ota_state = OTA_STATE_ERROR;
            ack.error_code = OTA_ERR_UNAUTHENTICATED;
            pCharacteristic->indicate(reinterpret_cast<const uint8_t*>(&ack), sizeof(ack),
                                      connInfo.getConnHandle());
            return;
        }

        if (len == 0) {
            return;
        }

        uint8_t op = bytes[0];
        if (op == OTA_OP_BEGIN) {
            ota_handle_begin_cmd(bytes, len, true, mtu);
        } else if (op == OTA_OP_FINISH) {
            ota_handle_finish_cmd(bytes, len, true);
        } else if (op == OTA_OP_ABORT) {
            ota_handle_abort_cmd(bytes, len, true);
        } else {
            OtaAckPayload ack = ota_get_last_ack();
            ack.error_code = OTA_ERR_IMAGE_SIZE;
            pCharacteristic->indicate(reinterpret_cast<const uint8_t*>(&ack), sizeof(ack),
                                      connInfo.getConnHandle());
        }
    }
};

class OtaDataCallbacks : public NimBLECharacteristicCallbacks {
    void onWrite(NimBLECharacteristic* pCharacteristic, NimBLEConnInfo& connInfo) override {
        bool auth = is_authenticated_owner_conn(connInfo);
        uint16_t mtu = connInfo.getMTU();
        NimBLEAttValue val = pCharacteristic->getValue();
        ota_handle_data_chunk(val.data(), val.size(), auth, mtu);
    }
};

class OtaAckCallbacks : public NimBLECharacteristicCallbacks {
    void onRead(NimBLECharacteristic* pCharacteristic, NimBLEConnInfo& connInfo) override {
        if (!is_authenticated_owner_conn(connInfo)) {
            OtaAckPayload zero{};
            zero.ota_state = OTA_STATE_ERROR;
            zero.error_code = OTA_ERR_UNAUTHENTICATED;
            pCharacteristic->setValue(reinterpret_cast<const uint8_t*>(&zero), sizeof(zero));
            return;
        }
        OtaAckPayload ack = ota_get_last_ack();
        pCharacteristic->setValue(reinterpret_cast<const uint8_t*>(&ack), sizeof(ack));
    }
};

static NimBLECharacteristic* create_char_helper(NimBLEService* svc,
                                                const char* uuid_str,
                                                uint16_t properties,
                                                uint16_t max_len) {
    NimBLEUUID uuid(uuid_str);
    NimBLECharacteristic* ch = new (std::nothrow) NimBLECharacteristic(uuid, properties, max_len, svc);
    if (!ch) {
        log_e("[BLE] Failed to allocate characteristic %s", uuid_str);
        return nullptr;
    }
    svc->addCharacteristic(ch);
    return ch;
}

bool ble_service_init() {
    log_i("[BLE] ble_service_init start, free heap: %u", ESP.getFreeHeap());
    uint8_t mac[6] = {};
    esp_efuse_mac_get_default(mac);
    snprintf(s_device_name, sizeof(s_device_name), "Lil Bean-%02X%02X", mac[4], mac[5]);
    log_i("[BLE] Device Name: %s", s_device_name);

    if (!NimBLEDevice::init(s_device_name)) {
        log_e("[BLE] NimBLEDevice::init failed!");
        return false;
    }
    log_i("[BLE] NimBLEDevice::init OK, free heap: %u", ESP.getFreeHeap());

    NimBLEDevice::setPower(7); // ESP_PWR_LVL_P3 (+3 dBm) for ultra-low power everyday operation
    NimBLEDevice::setMTU(517);
    NimBLEDevice::setSecurityAuth(true, true, true);
    NimBLEDevice::setSecurityIOCap(BLE_HS_IO_DISPLAY_ONLY);

    s_server = NimBLEDevice::createServer();
    if (!s_server) {
        log_e("[BLE] createServer failed!");
        return false;
    }
    s_server->setCallbacks(new LilBeanServerCallbacks());
    s_server->advertiseOnDisconnect(true);
    log_i("[BLE] createServer OK, free heap: %u", ESP.getFreeHeap());

    NimBLEService* svc = s_server->createService(UUID_SERVICE);
    if (!svc) {
        log_e("[BLE] createService failed!");
        return false;
    }
    log_i("[BLE] createService OK, free heap: %u", ESP.getFreeHeap());

    log_i("[BLE] Registering GATT characteristics...");
    s_char_device_info = create_char_helper(
        svc,
        UUID_DEVICE_INFO,
        NIMBLE_PROPERTY::READ,
        sizeof(DeviceInfoPayload)
    );
    if (!s_char_device_info) return false;
    s_char_device_info->setCallbacks(new DeviceInfoCallbacks());
    DeviceInfoPayload init_info = build_device_info();
    s_char_device_info->setValue(reinterpret_cast<const uint8_t*>(&init_info), sizeof(init_info));

    s_char_status = create_char_helper(
        svc,
        UUID_STATUS,
        NIMBLE_PROPERTY::READ | NIMBLE_PROPERTY::NOTIFY,
        sizeof(StatusPayloadV2)
    );
    if (!s_char_status) return false;
    s_char_status->setCallbacks(new StatusCallbacks());
    StatusPayloadV2 init_st = build_status(false);
    s_char_status->setValue(reinterpret_cast<const uint8_t*>(&init_st), sizeof(init_st));

    s_char_owner_ctrl = create_char_helper(
        svc,
        UUID_OWNER_CTRL,
        NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::WRITE_NR |
            NIMBLE_PROPERTY::WRITE_ENC | NIMBLE_PROPERTY::WRITE_AUTHEN |
            NIMBLE_PROPERTY::INDICATE,
        512
    );
    if (!s_char_owner_ctrl) return false;
    s_char_owner_ctrl->setCallbacks(new OwnerCtrlCallbacks());

    s_char_ota_ctrl = create_char_helper(
        svc,
        UUID_OTA_CTRL,
        NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::WRITE_ENC |
            NIMBLE_PROPERTY::WRITE_AUTHEN | NIMBLE_PROPERTY::INDICATE,
        128
    );
    if (!s_char_ota_ctrl) return false;
    s_char_ota_ctrl->setCallbacks(new OtaCtrlCallbacks());

    s_char_ota_data = create_char_helper(
        svc,
        UUID_OTA_DATA,
        NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::WRITE_NR |
            NIMBLE_PROPERTY::WRITE_ENC | NIMBLE_PROPERTY::WRITE_AUTHEN,
        OTA_DATA_MAX_LEN
    );
    if (!s_char_ota_data) return false;
    s_char_ota_data->setCallbacks(new OtaDataCallbacks());

    s_char_ota_ack = create_char_helper(
        svc,
        UUID_OTA_ACK,
        NIMBLE_PROPERTY::READ | NIMBLE_PROPERTY::READ_ENC |
            NIMBLE_PROPERTY::READ_AUTHEN | NIMBLE_PROPERTY::NOTIFY,
        sizeof(OtaAckPayload)
    );
    if (!s_char_ota_ack) return false;
    s_char_ota_ack->setCallbacks(new OtaAckCallbacks());
    log_i("[BLE] All 6 GATT characteristics registered successfully.");

    log_i("[BLE] Starting server...");
    if (!s_server->start()) {
        log_e("[BLE] s_server->start failed!");
        return false;
    }
    log_i("[BLE] server started OK, free heap: %u", ESP.getFreeHeap());

    NimBLEAdvertising* adv = NimBLEDevice::getAdvertising();
    s_adv_data_gatt.setFlags(BLE_HS_ADV_F_DISC_GEN | BLE_HS_ADV_F_BREDR_UNSUP);
    s_adv_data_gatt.addServiceUUID(NimBLEUUID(UUID_SERVICE));

    // Apple iBeacon data format for native iOS CoreLocation background wake-up and proximity radar
    s_adv_data_beacon.setFlags(BLE_HS_ADV_F_DISC_GEN | BLE_HS_ADV_F_BREDR_UNSUP);
    NimBLEBeacon beacon;
    beacon.setManufacturerId(0x4C00); // Apple Inc.
    beacon.setProximityUUID(NimBLEUUID(UUID_SERVICE));
    beacon.setMajor(1);
    beacon.setMinor(static_cast<uint16_t>((mac[4] << 8) | mac[5]));
    beacon.setSignalPower(-59); // Standard -59 dBm measured power at 1 meter
    s_adv_data_beacon.setManufacturerData(beacon.getData());

    s_scan_data.setName(s_device_name);

    adv->setAdvertisementData(s_adv_data_gatt);
    adv->setScanResponseData(s_scan_data);
    adv->enableScanResponse(true);
    adv->start();

    s_ble_ready = true;
    Serial.printf("[BLE] Advertising %s started (Apple iBeacon interleaved).\n", s_device_name);
    return true;
}

void ble_service_poll(uint32_t now_ms) {
    if (!s_ble_ready) {
        return;
    }

    if (s_pending_reject_handle != BLE_HS_CONN_HANDLE_NONE && s_server) {
        uint16_t h = s_pending_reject_handle;
        s_pending_reject_handle = BLE_HS_CONN_HANDLE_NONE;
        s_server->disconnect(h, BLE_ERR_AUTH_FAIL);
    }

    if (now_ms - s_last_status_notify_ms >= 2500) {
        s_last_status_notify_ms = now_ms;
        if (s_owner_auth && s_owner_conn_handle != BLE_HS_CONN_HANDLE_NONE && s_char_status) {
            StatusPayloadV2 st = build_status(true);
            s_char_status->notify(reinterpret_cast<const uint8_t*>(&st), sizeof(st), s_owner_conn_handle);
        }
    }

    if (s_sos_active_until_ms != 0 && static_cast<int32_t>(now_ms - s_sos_active_until_ms) >= 0) {
        ble_service_cancel_emergency_sos();
    }

    // Interleaved advertising: alternate between Lil Bean GATT and Apple iBeacon every 1500 ms when disconnected (unless SOS active)
    if (!s_connected && s_sos_active_until_ms == 0 && (now_ms - s_last_adv_switch_ms >= 1500)) {
        s_last_adv_switch_ms = now_ms;
        s_adv_is_beacon = !s_adv_is_beacon;
        NimBLEAdvertising* adv = NimBLEDevice::getAdvertising();
        if (adv && adv->isAdvertising()) {
            adv->stop();
            adv->setAdvertisementData(s_adv_is_beacon ? s_adv_data_beacon : s_adv_data_gatt);
            adv->start();
        }
    }
}

bool ble_service_is_ready() {
    return s_ble_ready;
}

bool ble_service_is_connected() {
    return s_connected;
}

bool ble_service_is_owner_authenticated() {
    return s_owner_auth;
}

const char* ble_service_get_name() {
    return s_device_name;
}

void ble_service_notify_ota_ack(const OtaAckPayload& ack, bool also_indicate_ctrl) {
    if (!s_ble_ready || !s_owner_auth || s_owner_conn_handle == BLE_HS_CONN_HANDLE_NONE) {
        return;
    }
    if (s_char_ota_ack) {
        s_char_ota_ack->notify(reinterpret_cast<const uint8_t*>(&ack), sizeof(ack), s_owner_conn_handle);
    }
    if (also_indicate_ctrl && s_char_ota_ctrl) {
        s_char_ota_ctrl->indicate(reinterpret_cast<const uint8_t*>(&ack), sizeof(ack), s_owner_conn_handle);
    }
}

void ble_service_notify_status_now() {
    if (!s_ble_ready || !s_owner_auth || s_owner_conn_handle == BLE_HS_CONN_HANDLE_NONE || !s_char_status) {
        return;
    }
    StatusPayloadV2 st = build_status(true);
    s_char_status->notify(reinterpret_cast<const uint8_t*>(&st), sizeof(st), s_owner_conn_handle);
    s_last_status_notify_ms = millis();
}

void ble_service_notify_heartbeat_return() {
    if (!s_ble_ready || !s_owner_auth || s_owner_conn_handle == BLE_HS_CONN_HANDLE_NONE) {
        return;
    }
    if (s_char_owner_ctrl) {
        OwnerCtrlAck ack{OWNER_OP_HEARTBEAT_RETURN, OWNER_STATUS_OK};
        s_char_owner_ctrl->indicate(reinterpret_cast<const uint8_t*>(&ack), sizeof(ack), s_owner_conn_handle);
    }
}

void ble_service_trigger_emergency_sos(uint8_t trigger_type) {
    if (!s_ble_ready) return;
    s_sos_trigger_type = trigger_type;
    s_sos_seq_num++;
    s_sos_active_until_ms = millis() + 45000;

    log_w("[BLE] EMERGENCY SOS DISPATCH! type=%u, seq=%lu. Boosting TX power to +20 dBm!",
          trigger_type, (unsigned long)s_sos_seq_num);

    // 1. Boost radio TX power to absolute hardware maximum (+20 dBm)
    NimBLEDevice::setPower(14); // ESP_PWR_LVL_P20 (+20 dBm)

    // 2. If authenticated GATT link is open, send indication immediately
    if (s_owner_auth && s_owner_conn_handle != BLE_HS_CONN_HANDLE_NONE && s_char_owner_ctrl) {
        OwnerEmergencySosPayload payload{
            OWNER_OP_EMERGENCY_SOS,
            trigger_type,
            battery_get_mv(),
            s_sos_seq_num
        };
        s_char_owner_ctrl->indicate(reinterpret_cast<const uint8_t*>(&payload), sizeof(payload), s_owner_conn_handle);
    }

    // 3. Simultaneously broadcast high-power emergency advertising burst for 1% range / disconnected phones
    NimBLEAdvertising* adv = NimBLEDevice::getAdvertising();
    if (adv) {
        adv->stop();
        NimBLEAdvertisementData adv_data;
        adv_data.setFlags(BLE_HS_ADV_F_DISC_GEN | BLE_HS_ADV_F_BREDR_UNSUP);

        // Manufacturer Data with Lil Bean Hardware ID 0x4C42
        uint8_t mfg[10];
        mfg[0] = 0x42; // Company ID LSB (0x4C42 Little Endian)
        mfg[1] = 0x4C; // Company ID MSB
        mfg[2] = OWNER_OP_EMERGENCY_SOS;
        mfg[3] = trigger_type;
        uint16_t mv = battery_get_mv();
        mfg[4] = static_cast<uint8_t>((mv >> 8) & 0xFF);
        mfg[5] = static_cast<uint8_t>(mv & 0xFF);
        mfg[6] = static_cast<uint8_t>((s_sos_seq_num >> 24) & 0xFF);
        mfg[7] = static_cast<uint8_t>((s_sos_seq_num >> 16) & 0xFF);
        mfg[8] = static_cast<uint8_t>((s_sos_seq_num >> 8) & 0xFF);
        mfg[9] = static_cast<uint8_t>(s_sos_seq_num & 0xFF);

        adv_data.setManufacturerData(std::string(reinterpret_cast<const char*>(mfg), sizeof(mfg)));
        adv->setAdvertisementData(adv_data);
        adv->setMinInterval(40); // 25ms
        adv->setMaxInterval(64); // 40ms
        adv->start();
    }
}

bool ble_service_is_emergency_active() {
    return (s_sos_active_until_ms != 0);
}

void ble_service_cancel_emergency_sos() {
    if (s_sos_active_until_ms == 0) return;
    s_sos_active_until_ms = 0;
    log_i("[BLE] Emergency SOS ended. Reverting TX power to low-power +3 dBm.");
    // Revert TX power to +3 dBm (ESP_PWR_LVL_P3) for everyday power saving
    NimBLEDevice::setPower(7); // ESP_PWR_LVL_P3 (+3 dBm)

    NimBLEAdvertising* adv = NimBLEDevice::getAdvertising();
    if (adv) {
        adv->stop();
        adv->setMinInterval(160); // 100ms
        adv->setMaxInterval(250); // 156ms
        adv->setAdvertisementData(s_adv_data_gatt);
        adv->start();
    }
}

void ble_service_unpair_and_reset() {
    uint16_t old_handle = s_owner_conn_handle;
    s_owner_auth = false;
    s_owner_conn_handle = BLE_HS_CONN_HANDLE_NONE;
    if (s_server && old_handle != BLE_HS_CONN_HANDLE_NONE) {
        s_server->disconnect(old_handle);
    }
    nvs_clear_owner();
    NimBLEDevice::deleteAllBonds();
    s_adv_is_beacon = false;
    NimBLEAdvertising* adv = NimBLEDevice::getAdvertising();
    if (adv) {
        adv->setAdvertisementData(s_adv_data_gatt);
        adv->start();
    }
}

} // namespace lilbean
