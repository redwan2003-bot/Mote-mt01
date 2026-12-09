#include "net/server_monitor.h"
#include "input/haptic_motor.h"
#include <Arduino.h>
#include <ArduinoJson.h>
#include <HTTPClient.h>
#include <Preferences.h>
#include <WiFi.h>
#include <string.h>

namespace lilbean {

static constexpr const char* NVS_SRV_NS = "srvmon";

static Preferences    s_srv_prefs;
static char           s_wifi_ssid[32] = {0};
static char           s_wifi_pass[32] = {0};
static char           s_srv_host[48]  = {0};
static uint16_t       s_srv_port      = 9876;
static char           s_srv_token[32] = {0};

static bool           s_active        = false;
static uint32_t       s_last_poll_ms  = 0;
static ServerSnapshot s_snap{};

void server_monitor_init() {
    memset(&s_snap, 0, sizeof(s_snap));
    s_snap.temp_c = -1;
    s_snap.gpu_pct = 0xFF;

    if (s_srv_prefs.begin(NVS_SRV_NS, true)) {
        String ssid = s_srv_prefs.getString("ssid", "");
        String pass = s_srv_prefs.getString("pass", "");
        String host = s_srv_prefs.getString("host0", "");
        s_srv_port  = s_srv_prefs.getUShort("port0", 9876);
        String tok  = s_srv_prefs.getString("tok0", "");
        s_srv_prefs.end();

        strncpy(s_wifi_ssid, ssid.c_str(), sizeof(s_wifi_ssid) - 1);
        strncpy(s_wifi_pass, pass.c_str(), sizeof(s_wifi_pass) - 1);
        strncpy(s_srv_host, host.c_str(), sizeof(s_srv_host) - 1);
        strncpy(s_srv_token, tok.c_str(), sizeof(s_srv_token) - 1);
    }
    s_snap.configured = (s_wifi_ssid[0] != '\0' && s_srv_host[0] != '\0');
    if (s_srv_host[0] != '\0') {
        strncpy(s_snap.host, s_srv_host, sizeof(s_snap.host) - 1);
    }
}

bool server_monitor_set_wifi(const char* ssid, const char* pass) {
    if (!ssid || ssid[0] == '\0') return false;
    strncpy(s_wifi_ssid, ssid, sizeof(s_wifi_ssid) - 1);
    s_wifi_ssid[sizeof(s_wifi_ssid) - 1] = '\0';
    if (pass) {
        strncpy(s_wifi_pass, pass, sizeof(s_wifi_pass) - 1);
        s_wifi_pass[sizeof(s_wifi_pass) - 1] = '\0';
    } else {
        s_wifi_pass[0] = '\0';
    }

    if (s_srv_prefs.begin(NVS_SRV_NS, false)) {
        s_srv_prefs.putString("ssid", s_wifi_ssid);
        s_srv_prefs.putString("pass", s_wifi_pass);
        s_srv_prefs.end();
    }
    s_snap.configured = (s_wifi_ssid[0] != '\0' && s_srv_host[0] != '\0');
    return true;
}

bool server_monitor_set_target(uint8_t slot, const char* host, uint16_t port, const char* token) {
    if (slot >= 4 || !host || host[0] == '\0') return false;
    if (slot == 0) {
        strncpy(s_srv_host, host, sizeof(s_srv_host) - 1);
        s_srv_host[sizeof(s_srv_host) - 1] = '\0';
        s_srv_port = (port == 0) ? 9876 : port;
        if (token) {
            strncpy(s_srv_token, token, sizeof(s_srv_token) - 1);
            s_srv_token[sizeof(s_srv_token) - 1] = '\0';
        } else {
            s_srv_token[0] = '\0';
        }
        strncpy(s_snap.host, s_srv_host, sizeof(s_snap.host) - 1);
    }

    if (s_srv_prefs.begin(NVS_SRV_NS, false)) {
        char kh[12], kp[12], kt[12];
        snprintf(kh, sizeof(kh), "host%u", slot);
        snprintf(kp, sizeof(kp), "port%u", slot);
        snprintf(kt, sizeof(kt), "tok%u", slot);
        s_srv_prefs.putString(kh, host);
        s_srv_prefs.putUShort(kp, port);
        s_srv_prefs.putString(kt, token ? token : "");
        s_srv_prefs.end();
    }
    s_snap.configured = (s_wifi_ssid[0] != '\0' && s_srv_host[0] != '\0');
    return true;
}

void server_monitor_set_active(bool active) {
    if (s_active == active) return;
    s_active = active;
    if (active) {
        if (s_wifi_ssid[0] != '\0') {
            WiFi.mode(WIFI_STA);
            WiFi.begin(s_wifi_ssid, s_wifi_pass);
            s_last_poll_ms = 0; // Poll immediately once connected
            log_i("[SRV] On-Demand Wi-Fi connecting to %s...", s_wifi_ssid);
        }
    } else {
        WiFi.disconnect(true);
        WiFi.mode(WIFI_OFF);
        s_snap.wifi_connected = false;
        log_i("[SRV] Wi-Fi powered OFF (zero idle drain)");
    }
}

bool server_monitor_is_active() {
    return s_active;
}

static void push_history(uint8_t cpu, uint8_t ram) {
    if (s_snap.hist_count < 30) {
        s_snap.cpu_hist[s_snap.hist_count] = cpu;
        s_snap.ram_hist[s_snap.hist_count] = ram;
        s_snap.hist_count++;
    } else {
        memmove(s_snap.cpu_hist, s_snap.cpu_hist + 1, 29);
        memmove(s_snap.ram_hist, s_snap.ram_hist + 1, 29);
        s_snap.cpu_hist[29] = cpu;
        s_snap.ram_hist[29] = ram;
    }
}

void server_monitor_poll(uint32_t now_ms) {
    if (!s_active || !s_snap.configured) return;

    s_snap.wifi_connected = (WiFi.status() == WL_CONNECTED);
    if (!s_snap.wifi_connected) {
        s_snap.online = false;
        return;
    }

    if (s_last_poll_ms != 0 && (now_ms - s_last_poll_ms < 5000)) {
        return;
    }
    s_last_poll_ms = now_ms;

    HTTPClient http;
    char url[96];
    snprintf(url, sizeof(url), "http://%s:%u/stats", s_srv_host, s_srv_port);
    http.setTimeout(1800);
    if (!http.begin(url)) {
        s_snap.online = false;
        return;
    }
    if (s_srv_token[0] != '\0') {
        char auth[48];
        snprintf(auth, sizeof(auth), "Bearer %s", s_srv_token);
        http.addHeader("Authorization", auth);
    }

    uint32_t t0 = millis();
    int code = http.GET();
    s_snap.web_latency_ms = static_cast<uint16_t>(millis() - t0);
    s_snap.web_status = (code > 0) ? static_cast<uint16_t>(code) : 0;

    if (code == 200) {
        String body = http.getString();
        JsonDocument doc;
        if (deserializeJson(doc, body) == DeserializationError::Ok) {
            s_snap.online = true;
            const char* h = doc["host"] | s_srv_host;
            strncpy(s_snap.host, h, sizeof(s_snap.host) - 1);
            s_snap.cpu_pct = static_cast<uint8_t>(doc["cpu"] | 0.0f);

            uint32_t memUsed = doc["mem_used_mb"] | 0;
            uint32_t memTot  = doc["mem_total_mb"] | 1;
            s_snap.ram_pct = static_cast<uint8_t>((memUsed * 100UL) / (memTot > 0 ? memTot : 1));
            s_snap.temp_c  = doc["temp"] | -1;

            JsonArray gpus = doc["gpus"].as<JsonArray>();
            if (!gpus.isNull() && gpus.size() > 0) {
                s_snap.gpu_pct = static_cast<uint8_t>(gpus[0]["util"] | 0.0f);
                s_snap.gpu_temp_c = gpus[0]["temp"] | -1;
            } else {
                s_snap.gpu_pct = 0xFF;
            }

            s_snap.docker_running  = doc["docker_running"] | 0;
            s_snap.docker_total    = doc["docker_total"] | 0;
            s_snap.docker_problems = doc["docker_problems"] | 0;

            bool prev_alert = s_snap.alert_active;
            s_snap.alert_active = (s_snap.cpu_pct >= 90 || s_snap.temp_c >= 85 || s_snap.docker_problems > 0);
            if (s_snap.alert_active && !prev_alert) {
                haptic_trigger(HAPTIC_ALERT);
            }
            push_history(s_snap.cpu_pct, s_snap.ram_pct);
        }
    } else {
        if (s_snap.online) {
            haptic_trigger(HAPTIC_ALERT);
        }
        s_snap.online = false;
        s_snap.alert_active = true;
    }
    http.end();
}

void server_monitor_get_snapshot(ServerSnapshot* out) {
    if (out) *out = s_snap;
}

} // namespace lilbean
