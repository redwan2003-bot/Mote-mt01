#pragma once
#include <stdbool.h>
#include <stdint.h>

namespace lilbean {

struct ServerSnapshot {
    bool     configured;
    bool     wifi_connected;
    bool     online;
    bool     alert_active;
    char     host[32];
    uint8_t  cpu_pct;
    uint8_t  ram_pct;
    uint8_t  disk_pct;
    int8_t   temp_c;       // -1 if N/A
    uint8_t  gpu_pct;      // 0xFF if none
    int8_t   gpu_temp_c;
    uint16_t docker_running;
    uint16_t docker_total;
    uint16_t docker_problems;
    uint16_t web_latency_ms;
    uint16_t web_status;
    uint8_t  cpu_hist[30];
    uint8_t  ram_hist[30];
    uint8_t  hist_count;
};

void server_monitor_init();
void server_monitor_set_active(bool active);
bool server_monitor_is_active();
void server_monitor_poll(uint32_t now_ms);
void server_monitor_get_snapshot(ServerSnapshot* out);

// NVS-backed config setters (called from BLE)
bool server_monitor_set_wifi(const char* ssid, const char* pass);
bool server_monitor_set_target(uint8_t slot, const char* host, uint16_t port, const char* token);

} // namespace lilbean
