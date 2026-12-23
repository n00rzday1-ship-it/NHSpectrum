// Serial-only diagnostics for bench testing. No Wi-Fi/BLE initialization.
#include <Arduino.h>

namespace {
char line[64];
size_t used = 0;
bool discard = false;
uint32_t sequence = 0;
uint32_t lastReport = 0;

void header(const char* type) {
    Serial.printf("{\"v\":1,\"type\":\"%s\",\"seq\":%lu,\"uptime_ms\":%lu",
                  type, static_cast<unsigned long>(++sequence), static_cast<unsigned long>(millis()));
}

void hello() {
    header("hello_ack");
    Serial.printf(",\"firmware\":\"huntware-wroom32-health-1.0.0\",\"chip\":\"ESP32-WROOM-32\","
                  "\"flash_size_bytes\":%lu,\"capabilities\":[\"status\",\"self_test\"]}\n",
                  static_cast<unsigned long>(ESP.getFlashChipSize()));
}

void report(bool test) {
    const auto heap = ESP.getFreeHeap();
    header(test ? "self_test" : "status");
    if (test) Serial.printf(",\"ok\":%s", ESP.getFlashChipSize() > 0 && heap > 12000 ? "true" : "false");
    Serial.printf(",\"wifi\":\"OFF\",\"wifi_scan_state\":\"OFF\",\"queue\":\"UNUSED\","
                  "\"free_heap_bytes\":%lu}\n", static_cast<unsigned long>(heap));
}

void dispatch() {
    line[used] = 0;
    if (strcmp(line,"hello") == 0) hello();
    else if (strcmp(line,"status") == 0) report(false);
    else if (strcmp(line,"self_test") == 0) report(true);
    else { header("error"); Serial.println(",\"error\":\"unsupported_command\"}"); }
}
}

void setup() {
    Serial.begin(115200);
    delay(250);
    hello();
}

void loop() {
    while (Serial.available() > 0) {
        int c = Serial.read();
        if (c == '\n' || c == '\r') {
            if (used > 0 && !discard) dispatch();
            used = 0;
            discard = false;
        } else if (c < 32 || c > 126 || used >= sizeof(line) - 1) {
            discard = true;
        } else if (!discard) {
            line[used++] = static_cast<char>(c);
        }
    }
    const uint32_t now = millis();
    if (now - lastReport >= 5000) {
        lastReport = now;
        report(false);
    }
    delay(5);
}
