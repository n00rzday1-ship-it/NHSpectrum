/*
 * HUNTWARE — NHSpectrum ESP32-WROOM-32 companion
 * Target: ESP32 Dev Module / ESP32-WROOM-32, CH340 USB-UART
 * Arduino-ESP32 | 115200 8-N-1 | Protocol v1
 *
 * Passive Wi-Fi management and BLE activity plus explicitly synthetic
 * lab events for validating the Android alert pipeline. No RF attack TX,
 * deauthentication, injection, jamming, credential capture or handshake capture.
 */
#include <Arduino.h>
#include <esp_netif.h>
#include <esp_event.h>
#include <esp_bt.h>
#include <esp_bt_main.h>
#include <esp_gap_ble_api.h>
#include <esp32-hal-bt.h>
#include <atomic>
#include "Activity.h"
#include <esp_wifi.h>
#include <esp_timer.h>

static constexpr uint32_t SERIAL_BAUD = 115200;
static constexpr size_t MAX_COMMAND = 96;
static constexpr uint8_t DEFAULT_CHANNEL = 1;
static constexpr uint8_t MAX_AP_CACHE = 48;
static constexpr uint32_t AP_REPEAT_MS = 8000;

static char commandBuffer[MAX_COMMAND];
static size_t commandLength = 0;
static uint32_t sequenceNo = 0;
static uint8_t monitorChannel = DEFAULT_CHANNEL;
static bool wifiInitialized = false;
static bool monitorRunning = false;
static uint32_t apsSeen = 0, deauthSeen = 0, disassocSeen = 0;
static std::atomic<uint32_t> droppedEvents{0};
static uint32_t windowDrops=0, phaseStart=0;
static bool bleReady=false, blePhase=false;
static health::Bucket bucket;
static health::Trend wifiTrend, bleTrend;
static EventGroupHandle_t signals=nullptr;
static constexpr EventBits_t CONFIGURED=1, STARTED=2, FINISHED=4, FAILED=8, STOPPED=16;
static std::atomic<uint8_t> accepting{0}; // 0 off, 1 Wi-Fi, 3 BLE
static std::atomic<uint32_t> epoch{0};
static uint32_t lastHeartbeatMs = 0;

struct RadioEvent {
  uint8_t kind; // AP, management or transient BLE sample
  uint32_t epoch, token, name;
  bool privacy;
  char subtype[16];
  char ssid[33];
  char transmitter[18];
  char receiver[18];
  char bssid[18];
  int8_t rssi;
  uint8_t channel;
  uint16_t reason;
  uint32_t uptimeMs;
};
struct ApCache { char bssid[18]; uint32_t lastMs; };
static QueueHandle_t eventQueue = nullptr;
static ApCache apCache[MAX_AP_CACHE] = {};

static void emit(const String &line) { Serial.println(line); }
static uint32_t uptimeMs() { return (uint32_t)(esp_timer_get_time() / 1000ULL); }

static void macString(const uint8_t *m, char *out, size_t n) {
  snprintf(out, n, "%02X:%02X:%02X:%02X:%02X:%02X", m[0],m[1],m[2],m[3],m[4],m[5]);
}
static String jsonSafe(const char *s) {
  String out;
  while (*s) {
    const uint8_t c = (uint8_t)*s++;
    if (c == '"' || c == '\\') { out += '\\'; out += (char)c; }
    else if (c >= 0x20 && c < 0x7F) out += (char)c;
  }
  return out;
}
static bool shouldReport(const char *bssid, uint32_t now) {
  int freeSlot = -1;
  for (uint8_t i=0; i<MAX_AP_CACHE; ++i) {
    if (!apCache[i].bssid[0]) { if (freeSlot < 0) freeSlot=i; continue; }
    if (!strcmp(apCache[i].bssid,bssid)) {
      if (now - apCache[i].lastMs < AP_REPEAT_MS) return false;
      apCache[i].lastMs=now; return true;
    }
  }
  int slot = freeSlot >= 0 ? freeSlot : (now / AP_REPEAT_MS) % MAX_AP_CACHE;
  strlcpy(apCache[slot].bssid,bssid,sizeof(apCache[slot].bssid));
  apCache[slot].lastMs=now;
  return true;
}

static void onPromiscuous(void *buf, wifi_promiscuous_pkt_type_t type) {
  const uint32_t generation=epoch.load();
  if (accepting!=1 || type != WIFI_PKT_MGMT || !buf || !eventQueue) return;
  const auto *pkt = (const wifi_promiscuous_pkt_t*)buf;
  if (pkt->rx_ctrl.rx_state || pkt->rx_ctrl.sig_len<30) return;
  const uint16_t len = pkt->rx_ctrl.sig_len-4; // exclude FCS
  if (len < 26) return;
  const uint8_t *f = pkt->payload;
  const uint16_t fc = (uint16_t)f[0] | ((uint16_t)f[1] << 8);
  if (((fc >> 2) & 3) != 0) return; // management only
  const uint8_t st = (fc >> 4) & 15;
  const bool ap = st == 8 || st == 5; // beacon / probe response
  const bool mgmt = st == 10 || st == 12; // disassoc / deauth
  if (!ap && !mgmt) return;
  if (ap && len < 36) return;

  RadioEvent e{};
  e.epoch=generation;
  e.kind = ap ? 1 : 2;
  strlcpy(e.subtype, ap ? (st == 8 ? "BEACON" : "PROBE_RESPONSE") : (st == 12 ? "DEAUTH" : "DISASSOC"), sizeof(e.subtype));
  macString(f+10,e.transmitter,sizeof(e.transmitter));
  macString(f+4,e.receiver,sizeof(e.receiver));
  macString(f+16,e.bssid,sizeof(e.bssid));
  e.rssi = pkt->rx_ctrl.rssi;
  e.channel = pkt->rx_ctrl.channel;
  e.reason = mgmt ? ((uint16_t)f[24] | ((uint16_t)f[25] << 8)) : 0;
  e.uptimeMs = uptimeMs();

  if (ap) {
    e.token=health::key(f+16,6,true);
    e.privacy=(f[34]&0x10)!=0;
    uint16_t off=36;
    while (off+2<=len) {
      uint8_t id=f[off], sz=f[off+1]; off+=2;
      if (off+sz>len) break;
      if (id==0) {
        if (sz>32) return;
        uint8_t n=sz;
        e.name=health::key(f+off,n);
        for(uint8_t i=0;i<n;i++) {
          uint8_t ch=f[off+i];
          e.ssid[i]=(ch>=0x20 && ch<0x7F)?(char)ch:'_';
        }
        e.ssid[n]='\0'; break;
      }
      off+=sz;
    }
  }
  if (xQueueSend(eventQueue,&e,0)!=pdTRUE) droppedEvents++;
}

static void sendHello() {
  emit("{\"v\":1,\"type\":\"hello_ack\",\"seq\":"+String(++sequenceNo)+
       ",\"uptime_ms\":"+String(uptimeMs())+
       ",\"firmware\":\"huntware-wroom32-1.1.0\",\"flash_size_bytes\":"+String(ESP.getFlashChipSize())+",\"chip\":\"ESP32-WROOM-32\","
       "\"usb_bridge\":\"CH340-or-compatible-UART\","
       "\"capabilities\":[\"wifi.ap.observe\",\"wifi.management.deauth.observe\","
       "\"wifi.management.disassoc.observe\",\"wifi.channel.fixed\",\"radio.window.v1\",\"ble.passive\",\"lab.simulation\",\"self_test\"]}");
}
static void sendStatus() {
  emit("{\"v\":1,\"type\":\"status\",\"seq\":"+String(++sequenceNo)+
       ",\"uptime_ms\":"+String(uptimeMs())+
       ",\"firmware\":\"huntware-wroom32-1.1.0\",\"flash_size_bytes\":"+String(ESP.getFlashChipSize())+",\"chip\":\"ESP32-WROOM-32\""+
       ",\"wifi_channel\":"+String(monitorChannel)+
       ",\"wifi_scan_state\":\""+String(monitorRunning?"MONITOR":"STOPPED")+"\""+
       ",\"phase\":\""+String(!monitorRunning?"STOPPED":blePhase?"BLE":"WIFI")+"\""+
       ",\"ble_ready\":"+String(bleReady?"true":"false")+
       ",\"aps_seen\":"+String(apsSeen)+",\"deauth_events\":"+String(deauthSeen)+
       ",\"disassoc_events\":"+String(disassocSeen)+",\"dropped_events\":"+String(droppedEvents.load())+
       ",\"free_heap_bytes\":"+String(ESP.getFreeHeap())+"}");
}
static bool initWifi() {
  if (wifiInitialized) return true;
  if (esp_netif_init()!=ESP_OK) return false;
  esp_err_t loopStatus=esp_event_loop_create_default();
  if (loopStatus!=ESP_OK && loopStatus!=ESP_ERR_INVALID_STATE) return false;
  wifi_init_config_t cfg = WIFI_INIT_CONFIG_DEFAULT();
  esp_err_t e=esp_wifi_init(&cfg);
  if (e!=ESP_OK && e!=ESP_ERR_WIFI_INIT_STATE) return false;
  e=esp_wifi_set_mode(WIFI_MODE_NULL);
  if (e!=ESP_OK) return false;
  e=esp_wifi_start();
  if (e!=ESP_OK && e!=ESP_ERR_WIFI_NOT_STOPPED) return false;
  wifiInitialized=true;
  return true;
}
// GAP callbacks only enqueue observations and signal completion. The loop
// owns all aggregation and serial output. Never request a scan response.
static void gapEvent(esp_gap_ble_cb_event_t type,esp_ble_gap_cb_param_t *p) {
  if (!signals || !p) return;
  switch (type) {
    case ESP_GAP_BLE_SCAN_PARAM_SET_COMPLETE_EVT:
      xEventGroupSetBits(signals,p->scan_param_cmpl.status==ESP_BT_STATUS_SUCCESS?CONFIGURED:FAILED);
      break;
    case ESP_GAP_BLE_SCAN_START_COMPLETE_EVT:
      xEventGroupSetBits(signals,p->scan_start_cmpl.status==ESP_BT_STATUS_SUCCESS?STARTED:FAILED);
      break;
    case ESP_GAP_BLE_SCAN_STOP_COMPLETE_EVT:
      xEventGroupSetBits(signals,p->scan_stop_cmpl.status==ESP_BT_STATUS_SUCCESS?STOPPED:FAILED);
      break;
    case ESP_GAP_BLE_SCAN_RESULT_EVT: {
      const auto &r=p->scan_rst;
      if (r.search_evt==ESP_GAP_SEARCH_INQ_CMPL_EVT) {
        xEventGroupSetBits(signals,FINISHED);
        break;
      }
      const uint32_t generation=epoch.load();
      if (r.search_evt!=ESP_GAP_SEARCH_INQ_RES_EVT || accepting!=3 || r.rssi>=0 || r.rssi < -127) break;
      RadioEvent e{};
      e.epoch=generation; e.kind=3; e.rssi=r.rssi;
      e.token=health::key(r.bda,6,true);
      e.name=health::localName(r.ble_adv,r.adv_data_len);
      if (xQueueSend(eventQueue,&e,0)!=pdTRUE) ++droppedEvents;
      break;
    }
    default: break;
  }
}

static bool completed(EventBits_t bit) {
  const auto bits=xEventGroupWaitBits(signals,bit|FAILED,pdTRUE,pdFALSE,pdMS_TO_TICKS(600));
  return (bits&bit) && !(bits&FAILED);
}
static bool initBle() {
  signals=xEventGroupCreate();
  if (!signals || btStarted()) return false;
  esp_bt_controller_mem_release(ESP_BT_MODE_CLASSIC_BT);
  esp_bt_controller_config_t config=BT_CONTROLLER_INIT_CONFIG_DEFAULT();
  config.mode=ESP_BT_MODE_BLE;
  if (esp_bt_controller_init(&config)!=ESP_OK ||
      esp_bt_controller_enable(ESP_BT_MODE_BLE)!=ESP_OK ||
      esp_bluedroid_init()!=ESP_OK || esp_bluedroid_enable()!=ESP_OK ||
      esp_ble_gap_register_callback(gapEvent)!=ESP_OK) return false;
  static esp_ble_scan_params_t params{};
  params.scan_type=BLE_SCAN_TYPE_PASSIVE;
  params.own_addr_type=BLE_ADDR_TYPE_PUBLIC;
  params.scan_filter_policy=BLE_SCAN_FILTER_ALLOW_ALL;
  params.scan_interval=0x80; params.scan_window=0x50;
  params.scan_duplicate=BLE_SCAN_DUPLICATE_DISABLE;
  return esp_ble_gap_set_scan_params(&params)==ESP_OK && completed(CONFIGURED);
}

static void resetPhase() {
  accepting=0; ++epoch;
  if (eventQueue) xQueueReset(eventQueue);
  bucket.clear();
  phaseStart=millis(); windowDrops=droppedEvents.load();
}
static void stopMonitor() {
  accepting=0;
  if (blePhase && !(xEventGroupGetBits(signals)&FINISHED)) {
    if (esp_ble_gap_stop_scanning()!=ESP_OK || !completed(STOPPED|FINISHED)) bleReady=false;
  }
  if (wifiInitialized) esp_wifi_set_promiscuous(false);
  monitorRunning=false; blePhase=false;
  wifiTrend.reset(); bleTrend.reset(); resetPhase();
}
static bool listenWifi() {
  blePhase=false;
  resetPhase();
  wifi_promiscuous_filter_t filter{};
  filter.filter_mask=WIFI_PROMIS_FILTER_MASK_MGMT;
  if (esp_wifi_set_promiscuous_filter(&filter)!=ESP_OK ||
      esp_wifi_set_promiscuous_rx_cb(&onPromiscuous)!=ESP_OK ||
      esp_wifi_set_promiscuous(true)!=ESP_OK) return false;
  if (esp_wifi_set_channel(monitorChannel,WIFI_SECOND_CHAN_NONE)!=ESP_OK) {
    esp_wifi_set_promiscuous(false); return false;
  }
  accepting=1;
  return true;
}
static bool startMonitor() {
  if (monitorRunning) return true;
  if (!eventQueue || !initWifi()) return false;
  static bool tried=false;
  if (!tried) { tried=true; bleReady=initBle(); }
  monitorRunning=listenWifi();
  return monitorRunning;
}
static void sendWindow(bool wifi) {
  const bool lost=windowDrops!=droppedEvents.load() || uxQueueMessagesWaiting(eventQueue)>0;
  auto r=bucket.finish(wifi,wifi?wifiTrend:bleTrend,lost);
  if (!r.count) return;
  String line="{\"v\":1,\"type\":\"radio_window\",\"seq\":"+String(++sequenceNo)+
    ",\"uptime_ms\":"+String(uptimeMs())+",\"source\":\""+String(wifi?"wifi":"ble")+"\""+
    ",\"channel\":"+String(wifi?monitorChannel:0)+",\"count\":"+String(r.count)+
    ",\"peak\":"+String(r.peak)+",\"flags\":"+String(r.flags)+",\"levels\":[";
  for (int i=0;i<20;++i) { if (i) line+=','; line+=String(r.levels[i]); }
  emit(line+"]}");
}
static void advanceRadio() {
  if (!monitorRunning) return;
  const uint32_t elapsed=millis()-phaseStart;
  if (blePhase) {
    if (xEventGroupGetBits(signals)&FINISHED) {
      accepting=0;
      if (elapsed>=2500 && elapsed<4200) sendWindow(false);
      else bleTrend.reset();
    } else if (elapsed>=4200) {
      stopMonitor(); bleReady=false;
    } else return;
  } else {
    if (elapsed<6000) return;
    accepting=0;
    if (esp_wifi_set_promiscuous(false)!=ESP_OK) { stopMonitor(); sendStatus(); return; }
    if (elapsed<7000) sendWindow(true); else wifiTrend.reset();
    if (bleReady) {
      resetPhase();
      xEventGroupClearBits(signals,STARTED|FINISHED|STOPPED|FAILED);
      if (esp_ble_gap_start_scanning(3)==ESP_OK && completed(STARTED)) {
        blePhase=true; accepting=3; sendStatus(); return;
      }
      esp_ble_gap_stop_scanning();
      bleReady=false; bleTrend.reset();
    }
  }
  monitorRunning=listenWifi();
  sendStatus();
}
static void sendSelfTest() {
  wifi_mode_t mode=WIFI_MODE_NULL;
  bool radio=wifiInitialized && esp_wifi_get_mode(&mode)==ESP_OK;
  bool queue=eventQueue!=nullptr;
  bool heap=ESP.getFreeHeap()>12000;
  bool ok=radio&&queue&&heap;
  emit("{\"v\":1,\"type\":\"self_test\",\"seq\":"+String(++sequenceNo)+
       ",\"ok\":"+String(ok?"true":"false")+
       ",\"wifi\":\""+String(radio?"READY":"NOT_READY")+"\""+
       ",\"queue\":\""+String(queue?"READY":"NOT_READY")+"\""+
       ",\"monitor\":\""+String(monitorRunning?"RUNNING":"STOPPED")+"\""+
       ",\"free_heap_bytes\":"+String(ESP.getFreeHeap())+"}");
}
static void sendHelp() {
  emit("{\"v\":1,\"type\":\"help\",\"commands\":[\"hello\",\"status\",\"self_test\",\"scan_start_passive\",\"scan_stop\",\"set_channel 1..13\",\"lab_run_tests\",\"lab_simulate_deauth\",\"lab_simulate_evil_twin\",\"lab_simulate_ble_flood\"]}");
}
static void emitLab(const char *test,const char *detail) {
  emit("{\"v\":1,\"type\":\"lab_simulation\",\"seq\":"+String(++sequenceNo)+
       ",\"simulated\":true,\"test\":\""+String(test)+"\",\"detail\":\""+String(detail)+"\"}");
}
static void runLabTests() {
  emitLab("DEAUTH_DETECTOR","Synthetic deauthentication observation; no RF frame transmitted");
  emitLab("EVIL_TWIN_HEURISTIC","Synthetic same-SSID security mismatch; validate Android alert path");
  emitLab("BLE_ADVERTISEMENT_RATE","Synthetic BLE advertisement-rate burst; no BLE packets transmitted");
  emit("{\"v\":1,\"type\":\"lab_test_summary\",\"seq\":"+String(++sequenceNo)+",\"ok\":true,\"tests\":3}");
}
static void handleCommand(const char *cmd) {
  if (!strcmp(cmd,"hello")) sendHello();
  else if (!strcmp(cmd,"help") || !strcmp(cmd,"/help")) sendHelp();
  else if (!strcmp(cmd,"status")) sendStatus();
  else if (!strcmp(cmd,"self_test") || !strcmp(cmd,"self-test")) sendSelfTest();
  else if (!strcmp(cmd,"scan_start_passive") || !strcmp(cmd,"scanap") || !strcmp(cmd,"scan start")) {
    bool ok=startMonitor();
    emit("{\"v\":1,\"type\":\"ack\",\"command\":\"scan_start_passive\",\"ok\":"+String(ok?"true":"false")+"}");
  } else if (!strcmp(cmd,"scan_stop") || !strcmp(cmd,"stopscan") || !strcmp(cmd,"scan stop")) {
    stopMonitor();
    emit("{\"v\":1,\"type\":\"ack\",\"command\":\"scan_stop\",\"ok\":true}");
  } else if (!strncmp(cmd,"set_channel ",12)) {
    int ch=atoi(cmd+12);
    if (ch<1 || ch>13) emit("{\"v\":1,\"type\":\"error\",\"error\":\"channel_must_be_1_to_13\"}");
    else {
      const bool running=monitorRunning;
      if (running) stopMonitor();
      monitorChannel=(uint8_t)ch;
      bool ok=!running || startMonitor();
      emit("{\"v\":1,\"type\":\"ack\",\"command\":\"set_channel\",\"ok\":"+String(ok?"true":"false")+"}");
    }
  } else if (!strcmp(cmd,"lab_run_tests")) runLabTests();
  else if (!strcmp(cmd,"lab_simulate_deauth")) emitLab("DEAUTH_DETECTOR","Synthetic deauth event; receive-only test");
  else if (!strcmp(cmd,"lab_simulate_evil_twin")) emitLab("EVIL_TWIN_HEURISTIC","Synthetic SSID/security mismatch");
  else if (!strcmp(cmd,"lab_simulate_ble_flood")) emitLab("BLE_ADVERTISEMENT_RATE","Synthetic BLE rate anomaly");
  else emit("{\"v\":1,\"type\":\"error\",\"error\":\"unsupported_command\",\"hint\":\"send help\"}");
}

static void emitEvent(const RadioEvent &e) {
  if (e.epoch!=epoch.load() || !monitorRunning) return;
  if (e.kind==3) {
    if (blePhase) bucket.observe(e.token,e.name,e.rssi);
    return;
  }
  if (blePhase || e.channel!=monitorChannel) return;
  if (e.kind==1) {
    bucket.observe(e.token,e.name,e.rssi,e.privacy);
    if (!shouldReport(e.bssid,millis())) return;
    apsSeen++;
    emit("{\"v\":1,\"type\":\"wifi_ap_observation\",\"seq\":"+String(++sequenceNo)+
      ",\"uptime_ms\":"+String(e.uptimeMs)+",\"ssid\":\""+jsonSafe(e.ssid)+"\""+
      ",\"bssid\":\""+String(e.bssid)+"\",\"rssi_dbm\":"+String(e.rssi)+
      ",\"channel\":"+String(e.channel)+"}");
  } else {
    if (!strcmp(e.subtype,"DEAUTH")) deauthSeen++; else disassocSeen++;
    emit("{\"v\":1,\"type\":\"wifi_management_event\",\"seq\":"+String(++sequenceNo)+
      ",\"uptime_ms\":"+String(e.uptimeMs)+",\"subtype\":\""+String(e.subtype)+"\""+
      ",\"transmitter\":\""+String(e.transmitter)+"\",\"receiver\":\""+String(e.receiver)+"\""+
      ",\"bssid\":\""+String(e.bssid)+"\",\"reason_code\":"+String(e.reason)+
      ",\"rssi_dbm\":"+String(e.rssi)+",\"channel\":"+String(e.channel)+"}");
  }
}

void setup() {
  Serial.begin(SERIAL_BAUD);
  delay(250);
  eventQueue=xQueueCreate(48,sizeof(RadioEvent));
  sendHello();
  if (!eventQueue) emit("{\"v\":1,\"type\":\"fatal\",\"error\":\"event_queue_allocation_failed\"}");
  else { initWifi(); sendSelfTest(); }
}
void loop() {
  while (Serial.available()>0) {
    char c=(char)Serial.read();
    if (c=='\n' || c=='\r') {
      if (commandLength) { commandBuffer[commandLength]='\0'; handleCommand(commandBuffer); commandLength=0;
        if (!strncmp(commandBuffer,"scan",4) || !strncmp(commandBuffer,"set_channel ",12) || !strcmp(commandBuffer,"stopscan")) sendStatus(); }
    } else if ((uint8_t)c>=0x20 && (uint8_t)c<=0x7E) {
      if (commandLength<MAX_COMMAND-1) commandBuffer[commandLength++]=c;
      else { commandLength=0; emit("{\"v\":1,\"type\":\"error\",\"error\":\"command_too_long\"}"); }
    }
  }
  RadioEvent event{};
  for (int i=0;i<48 && eventQueue && xQueueReceive(eventQueue,&event,0)==pdTRUE;++i) emitEvent(event);
  advanceRadio();
  uint32_t now=millis();
  if (now-lastHeartbeatMs>=5000) { lastHeartbeatMs=now; sendStatus(); }
  delay(2);
}
