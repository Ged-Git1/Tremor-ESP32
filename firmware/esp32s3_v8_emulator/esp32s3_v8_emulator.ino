// ============================================================================
// TREMOR ESP32 — STANDALONE BLE EMULATOR FIRMWARE (V8.2.0-EMU)
// ============================================================================
// Bench / Wear OS app debugging emulator that runs on a bare Seeed Studio
// XIAO ESP32S3 over USB-C with NO PCB, NO BMI270 IMU, NO 80V boost, and NO
// buttons connected.
//
// SAFETY:
//   - Permanently holds all HV/driver GPIOs in their safe OFF states
//     (HV_SHDN=HIGH, DRV_EN=LOW, BOOST12_EN=LOW, IN_A/IN_B=LOW) so it is
//     completely safe even if flashed onto a populated PCB.
//
// BLE PROTOCOL (100% compatible with Tremor Watch & V8.2.0 mobile clients):
//   - Advertises as "Tremor-S3-V8.2.0-EMU" with Nordic UART Service UUID
//   - Streams 17-field CSV at 20 Hz with synthetic ~5.8 Hz tremor waveform,
//     realistic FES bursts / NEURO 10 Hz (1 s ON / 2 s OFF) pulses,
//     simulated 80 V rail ramp-up / decay on SUSPEND & RESUME, and
//     simulated battery & charging telemetry (battMv, battPct, chgState).
//   - Supports all V8.2.0 commands:
//       PING, MODE,FES|NEURO|TOGGLE, PAUSE[,0|1|TOGGLE], SUSPEND[,0|1],
//       RESUME, EMD,10-120, INT,100-500, GET, HELP
//   - Extra bench-test commands (BLE or USB Serial 115200):
//       EMU,TREMOR         -> synthetic 5.8 Hz tremor (default)
//       EMU,QUIET          -> quiet arm (tests FES Standby return)
//       EMU,FAULT          -> simulate latched HV fault (tests FAULT banner)
//       EMU,CLEAR          -> clear simulated fault
//       EMU,BATT,<0-100|-1>-> set simulated battery % (-1 = no MAX17048)
//       EMU,CHG,<0|1|2>    -> set charging state (0=Batt, 1=Charging, 2=Full)
// ============================================================================

#include <Arduino.h>
#include <math.h>
#include <freertos/FreeRTOS.h>
#include <freertos/task.h>
#include <freertos/semphr.h>

#if ESP_ARDUINO_VERSION >= ESP_ARDUINO_VERSION_VAL(4, 0, 0)
  #include <BLE.h>
#else
  #include <BLEDevice.h>
  #include <BLEServer.h>
  #include <BLEUtils.h>
  #include <BLE2902.h>
#endif

// Keep hardware HV/driver pins locked OFF in case flashed on a populated PCB
#define PIN_IN_A          1
#define PIN_IN_B          2
#define PIN_DRV_EN        7
#define PIN_HV_SHDN       8
#define PIN_BOOST12_EN    10

#define FIRMWARE_VERSION "V8.2.0-EMU"

#define SERVICE_UUID           "6E400001-B5A3-F393-E0A9-E50E24DCCA9E"
#define CHARACTERISTIC_UUID_RX "6E400002-B5A3-F393-E0A9-E50E24DCCA9E"
#define CHARACTERISTIC_UUID_TX "6E400003-B5A3-F393-E0A9-E50E24DCCA9E"

const float TAU_MIN_MS        = 10.0f;
const float TAU_MAX_MS        = 120.0f;
const int MIN_PULSE_US        = 100;
const int MAX_PULSE_CEILING   = 500;
const int NEURO_DEFAULT_US    = 200;
const float TREMOR_THRESHOLD  = 0.40f;
const float MAX_TREMOR_ACCEL  = 2.00f;

const uint16_t NEURO_ON_SAMPLES  = 100; // 1.0 s ON @ 100 Hz
const uint16_t NEURO_OFF_SAMPLES = 200; // 2.0 s OFF @ 100 Hz

// ============================================================================
// SHARED EMULATOR STATE
// ============================================================================
SemaphoreHandle_t stateMutex;
portMUX_TYPE cmdMux = portMUX_INITIALIZER_UNLOCKED;

volatile bool deviceConnected = false;
bool oldDeviceConnected = false;

volatile bool cmdPending = false;
const uint16_t CMD_BUF_LEN = 64;
volatile char cmdBuf[CMD_BUF_LEN] = {0};

volatile uint8_t neuromodMode = 0;   // 0 = FES, 1 = NEURO
volatile float emdMs = 45.0f;
volatile int maxPulseUs = 350;
volatile bool userPaused = false;
volatile bool userSuspended = false;
volatile bool simFault = false;
volatile bool simQuiet = false;
volatile bool systemArmed = true;
volatile bool systemStandby = false;
volatile float simHvVolts = 79.8f;
volatile int simBattPct = 82;        // 0..100, or -1 to simulate no MAX17048
volatile int simBattMv = 4038;       // Derived from simBattPct (-1 when no fuel gauge)
volatile uint8_t simChgState = 0;    // 0=Battery, 1=Charging, 2=Full

struct {
  float tremorAcc;
  float trackedHz;
  bool locked;
  float emdMs;
  int intensityLimitUs;
  bool triggering;
  int activePulseWidthUs;
  float hvBusVolts;
  bool armed;
  bool fault;
  uint8_t neuromodMode;
  bool standby;
  bool paused;
  bool suspended;
} telemetryData;

#if ESP_ARDUINO_VERSION >= ESP_ARDUINO_VERSION_VAL(4, 0, 0)
BLEServer bleServer;
BLECharacteristic bleTxChar;
BLECharacteristic bleRxChar;
#else
BLEServer *pServer = NULL;
BLECharacteristic *pTxCharacteristic = NULL;
BLECharacteristic *pRxCharacteristic = NULL;

class EmuServerCallbacks : public BLEServerCallbacks {
  void onConnect(BLEServer *p) { deviceConnected = true; }
  void onDisconnect(BLEServer *p) { deviceConnected = false; }
};

class EmuRxCallbacks : public BLECharacteristicCallbacks {
  void onWrite(BLECharacteristic *pChar) {
    uint8_t *data = pChar->getData();
    size_t len = pChar->getLength();
    if (data && len > 0 && len < CMD_BUF_LEN) {
      portENTER_CRITICAL(&cmdMux);
      memcpy((void *)cmdBuf, data, len);
      cmdBuf[len] = '\0';
      cmdPending = true;
      portEXIT_CRITICAL(&cmdMux);
    }
  }
};
#endif

// ============================================================================
// BLE NOTIFY & COMMAND PARSER (V8.1.0 + EMU,* TEST COMMANDS)
// ============================================================================
void bleNotify(const char *msg) {
  if (!deviceConnected) return;
#if ESP_ARDUINO_VERSION >= ESP_ARDUINO_VERSION_VAL(4, 0, 0)
  bleTxChar.setValue((const uint8_t *)msg, strlen(msg));
  bleTxChar.notify();
#else
  if (pTxCharacteristic) {
    pTxCharacteristic->setValue((uint8_t *)msg, strlen(msg));
    pTxCharacteristic->notify();
  }
#endif
}

void setNeuromodMode(uint8_t mode) {
  mode = mode ? 1 : 0;
  if (neuromodMode != mode) {
    neuromodMode = mode;
    if (mode) {
      maxPulseUs = NEURO_DEFAULT_US;
    }
    Serial.printf("[EMU] Mode -> %s (intensity %d us)\n", mode ? "NEURO" : "FES", maxPulseUs);
  }
  char resp[64];
  snprintf(resp, sizeof(resp), "{\"ok\":1,\"mode\":\"%s\",\"intensityUs\":%d}",
           mode ? "NEURO" : "FES", maxPulseUs);
  bleNotify(resp);
}

void handleCommand(char *cmd) {
  Serial.printf("[EMU] CMD: %s\n", cmd);
  for (char *p = cmd; *p; p++) {
    if (*p == '\r' || *p == '\n') *p = ';';
  }
  char *save = NULL;
  for (char *tok = strtok_r(cmd, ";", &save); tok; tok = strtok_r(NULL, ";", &save)) {
    while (*tok == ' ') tok++;
    if (*tok == '\0') continue;

    if (!strcasecmp(tok, "PING")) {
      bleNotify("PONG");
    } else if (!strncasecmp(tok, "MODE,", 5)) {
      char *arg = tok + 5;
      if (!strcasecmp(arg, "FES") || !strcasecmp(arg, "0"))        setNeuromodMode(0);
      else if (!strcasecmp(arg, "NEURO") || !strcasecmp(arg, "1")) setNeuromodMode(1);
      else if (!strcasecmp(arg, "TOGGLE"))                         setNeuromodMode(neuromodMode ? 0 : 1);
      else                                                         bleNotify("{\"ok\":0,\"err\":\"MODE use FES|NEURO|TOGGLE\"}");
    } else if (!strcasecmp(tok, "PAUSE") || !strncasecmp(tok, "PAUSE,", 6)) {
      const char *arg = (tok[5] == ',') ? (tok + 6) : "1";
      if (!strcasecmp(arg, "1") || !strcasecmp(arg, "ON")) {
        if (userSuspended) {
          bleNotify("{\"ok\":1,\"state\":\"SUSPENDED\"}");
        } else {
          userPaused = true;
          Serial.println("[EMU] Soft Pause ON (HV stays ~80V)");
          bleNotify("{\"ok\":1,\"state\":\"PAUSED\"}");
        }
      } else if (!strcasecmp(arg, "0") || !strcasecmp(arg, "OFF")) {
        if (userSuspended) {
          bleNotify("{\"ok\":0,\"err\":\"device suspended - send RESUME\"}");
        } else if (simFault) {
          bleNotify("{\"ok\":0,\"err\":\"fault latched - send EMU,CLEAR\"}");
        } else {
          userPaused = false;
          Serial.println("[EMU] Soft Pause OFF");
          bleNotify("{\"ok\":1,\"state\":\"ACTIVE\"}");
        }
      } else if (!strcasecmp(arg, "TOGGLE")) {
        if (userSuspended) {
          bleNotify("{\"ok\":0,\"err\":\"device suspended - send RESUME\"}");
        } else if (simFault) {
          bleNotify("{\"ok\":0,\"err\":\"fault latched - send EMU,CLEAR\"}");
        } else {
          userPaused = !userPaused;
          bleNotify(userPaused ? "{\"ok\":1,\"state\":\"PAUSED\"}" : "{\"ok\":1,\"state\":\"ACTIVE\"}");
        }
      } else {
        bleNotify("{\"ok\":0,\"err\":\"PAUSE use 0|1|ON|OFF|TOGGLE\"}");
      }
    } else if (!strcasecmp(tok, "SUSPEND") || !strncasecmp(tok, "SUSPEND,", 8)) {
      const char *arg = (tok[7] == ',') ? (tok + 8) : "1";
      if (!strcasecmp(arg, "1") || !strcasecmp(arg, "ON")) {
        userSuspended = true;
        userPaused = false;
        systemArmed = false;
        Serial.println("[EMU] Full HV Suspend ON (80V rail decaying to 0V)");
        bleNotify("{\"ok\":1,\"state\":\"SUSPENDED\"}");
      } else if (!strcasecmp(arg, "0") || !strcasecmp(arg, "OFF")) {
        if (simFault) {
          bleNotify("{\"ok\":0,\"err\":\"fault latched - send EMU,CLEAR\"}");
        } else {
          userSuspended = false;
          userPaused = false;
          systemArmed = true;
          Serial.println("[EMU] Resumed from HV Suspend (ramping to ~80V)");
          bleNotify("{\"ok\":1,\"state\":\"ACTIVE\"}");
        }
      } else {
        bleNotify("{\"ok\":0,\"err\":\"SUSPEND use 0|1|ON|OFF\"}");
      }
    } else if (!strcasecmp(tok, "RESUME")) {
      if (simFault) {
        bleNotify("{\"ok\":0,\"err\":\"fault latched - send EMU,CLEAR\"}");
      } else {
        userSuspended = false;
        userPaused = false;
        systemArmed = true;
        Serial.println("[EMU] Resumed -> ACTIVE");
        bleNotify("{\"ok\":1,\"state\":\"ACTIVE\"}");
      }
    } else if (!strncasecmp(tok, "EMD,", 4)) {
      float ms = atof(tok + 4);
      if (ms >= TAU_MIN_MS - 0.01f && ms <= TAU_MAX_MS + 0.01f) {
        emdMs = constrain(ms, TAU_MIN_MS, TAU_MAX_MS);
        Serial.printf("[EMU] EMD -> %.0f ms\n", emdMs);
        bleNotify("{\"ok\":1,\"emdMs\":\"updated\"}");
      } else {
        bleNotify("{\"ok\":0,\"err\":\"EMD range 10-120 ms\"}");
      }
    } else if (!strncasecmp(tok, "INT,", 4)) {
      int us = atoi(tok + 4);
      if (us >= MIN_PULSE_US && us <= MAX_PULSE_CEILING) {
        maxPulseUs = us;
        Serial.printf("[EMU] Intensity -> %d us\n", maxPulseUs);
        bleNotify("{\"ok\":1,\"intensityUs\":\"updated\"}");
      } else {
        bleNotify("{\"ok\":0,\"err\":\"INT range 100-500 us\"}");
      }
    } else if (!strncasecmp(tok, "EMU,", 4)) {
      char *arg = tok + 4;
      if (!strcasecmp(arg, "QUIET")) {
        simQuiet = true;
        bleNotify("{\"ok\":1,\"emu\":\"QUIET\"}");
      } else if (!strcasecmp(arg, "TREMOR")) {
        simQuiet = false;
        bleNotify("{\"ok\":1,\"emu\":\"TREMOR\"}");
      } else if (!strcasecmp(arg, "FAULT")) {
        simFault = true;
        systemArmed = false;
        bleNotify("{\"ok\":1,\"emu\":\"FAULT\"}");
      } else if (!strcasecmp(arg, "CLEAR")) {
        simFault = false;
        if (!userSuspended) systemArmed = true;
        bleNotify("{\"ok\":1,\"emu\":\"CLEARED\"}");
      } else if (!strncasecmp(arg, "BATT,", 5)) {
        int pct = atoi(arg + 5);
        if (pct < 0) {
          simBattPct = -1;
          simBattMv = -1;
        } else {
          simBattPct = constrain(pct, 0, 100);
          simBattMv = 3300 + simBattPct * 9;
        }
        char resp[64];
        snprintf(resp, sizeof(resp), "{\"ok\":1,\"battPct\":%d,\"battMv\":%d}", (int)simBattPct, (int)simBattMv);
        bleNotify(resp);
      } else if (!strncasecmp(arg, "CHG,", 4)) {
        int chg = constrain(atoi(arg + 4), 0, 2);
        simChgState = (uint8_t)chg;
        char resp[48];
        snprintf(resp, sizeof(resp), "{\"ok\":1,\"chgState\":%d}", chg);
        bleNotify(resp);
      } else {
        bleNotify("{\"ok\":0,\"err\":\"EMU use TREMOR|QUIET|FAULT|CLEAR|BATT,<pct>|CHG,<0-2>\"}");
      }
    } else if (!strcasecmp(tok, "GET")) {
      float hz = 0.0f, amp = 0.0f, hv = simHvVolts;
      int locked = 0, trig = 0, apw = 0;
      if (xSemaphoreTake(stateMutex, pdMS_TO_TICKS(5)) == pdTRUE) {
        hz = telemetryData.trackedHz;
        amp = telemetryData.tremorAcc;
        locked = telemetryData.locked ? 1 : 0;
        trig = telemetryData.triggering ? 1 : 0;
        apw = telemetryData.triggering ? telemetryData.activePulseWidthUs : 0;
        xSemaphoreGive(stateMutex);
      }
      char resp[352];
      snprintf(resp, sizeof(resp),
        "{\"fw\":\"%s\",\"mode\":\"%s\",\"emdMs\":%.1f,\"intensityUs\":%d,"
        "\"hz\":%.2f,\"amp\":%.2f,\"locked\":%d,\"trig\":%d,\"pulseUs\":%d,"
        "\"hv\":%.1f,\"armed\":%d,\"fault\":%d,\"standby\":%d,\"paused\":%d,\"suspended\":%d,"
        "\"battMv\":%d,\"battPct\":%d,\"chgState\":%d}",
        FIRMWARE_VERSION, neuromodMode ? "NEURO" : "FES",
        emdMs, maxPulseUs, hz, amp, locked, trig, apw,
        hv, systemArmed ? 1 : 0, simFault ? 1 : 0, systemStandby ? 1 : 0,
        userPaused ? 1 : 0, userSuspended ? 1 : 0,
        (int)simBattMv, (int)simBattPct, (int)simChgState);
      bleNotify(resp);
    } else if (!strcasecmp(tok, "HELP")) {
      bleNotify("CMD: MODE,FES|NEURO|TOGGLE; PAUSE[,0|1|TOGGLE]; SUSPEND[,0|1]; RESUME; EMD,10-120; INT,100-500; EMU,TREMOR|QUIET|FAULT|CLEAR|BATT|CHG; GET; PING");
    } else {
      bleNotify("{\"ok\":0,\"err\":\"unknown cmd\"}");
    }
  }
}

// ============================================================================
// 100 Hz SYNTHETIC TREMOR & STIMULATION SIMULATION TASK
// ============================================================================
void vSimTask(void *pvParameters) {
  TickType_t lastWake = xTaskGetTickCount();
  const TickType_t period = pdMS_TO_TICKS(10); // 100 Hz

  float tSec = 0.0f;
  uint16_t lockConfirm = 0;
  uint16_t unlockReturn = 0;
  uint16_t neuroSample = NEURO_ON_SAMPLES;
  bool inStandby = true;

  for (;;) {
    tSec += 0.01f;

    // Synthetic physiological tremor: ~5.8 Hz drifting slowly ±0.25 Hz
    float freqHz = 5.8f + 0.25f * sinf(2.0f * PI * 0.07f * tSec);
    float envAmp = simQuiet ? 0.05f : (1.15f + 0.35f * sinf(2.0f * PI * 0.12f * tSec));
    float phase = fmodf(2.0f * PI * freqHz * tSec, 2.0f * PI);
    float acc = envAmp * sinf(phase);
    float mag = fabsf(acc);
    bool isLocked = !simQuiet && (envAmp > TREMOR_THRESHOLD);

    // Simulate HV bus voltage: ~79.8 V when armed, smooth decay when suspended/faulted
    float targetHv = (systemArmed && !simFault && !userSuspended)
                       ? (79.8f + 0.25f * sinf(tSec * 3.0f))
                       : 0.0f;
    simHvVolts += (targetHv - simHvVolts) * 0.12f;
    if (simHvVolts < 0.2f && targetHv == 0.0f) simHvVolts = 0.0f;

    bool suppressed = (!systemArmed || simFault || userPaused || userSuspended);

    // FES standby-until-lock (0.50 s lock / 1.50 s unlock)
    if (suppressed) {
      inStandby = true;
      lockConfirm = 0;
      unlockReturn = 0;
    } else if (inStandby) {
      if (isLocked) {
        if (++lockConfirm >= 50) {
          inStandby = false;
          unlockReturn = 0;
        }
      } else {
        lockConfirm = 0;
      }
    } else {
      if (!isLocked) {
        if (++unlockReturn >= 150) {
          inStandby = true;
          lockConfirm = 0;
        }
      } else {
        unlockReturn = 0;
      }
    }

    uint8_t modeSnap = neuromodMode;
    bool pausedSnap = userPaused;
    bool suspendedSnap = userSuspended;
    bool effectiveStandby = modeSnap ? suppressed : inStandby;
    systemStandby = effectiveStandby;

    bool triggering = false;
    int activePulseWidth = 0;

    if (modeSnap) {
      // 10 Hz Neuromodulation: 1.0 s ON / 2.0 s OFF (starts in 2 s OFF grace window)
      if (suppressed) {
        neuroSample = NEURO_ON_SAMPLES;
      } else {
        bool inOn = (neuroSample < NEURO_ON_SAMPLES);
        neuroSample++;
        if (neuroSample >= NEURO_ON_SAMPLES + NEURO_OFF_SAMPLES) neuroSample = 0;
        if (inOn) {
          triggering = true;
          activePulseWidth = constrain((int)maxPulseUs, MIN_PULSE_US, MAX_PULSE_CEILING);
        }
      }
    } else {
      // FES mode: fires in the out-of-phase window around the tremor peak
      neuroSample = NEURO_ON_SAMPLES;
      float phaseAdvance = 2.0f * PI * freqHz * (emdMs / 1000.0f);
      float targetPhase = fmodf((phase + PI) - phaseAdvance + 4.0f * PI, 2.0f * PI);
      float diff = fabsf(targetPhase - phase);
      if (diff > PI) diff = 2.0f * PI - diff;
      // Trigger on positive tremor half-cycle peak so graph clearly shows bursts
      bool inBurstWindow = (sinf(phase - phaseAdvance) > 0.55f);
      if (!suppressed && !inStandby && isLocked && inBurstWindow) {
        triggering = true;
        float clamped = constrain(mag, TREMOR_THRESHOLD, MAX_TREMOR_ACCEL);
        activePulseWidth = map((long)(clamped * 1000),
                               (long)(TREMOR_THRESHOLD * 1000),
                               (long)(MAX_TREMOR_ACCEL * 1000),
                               MIN_PULSE_US, (int)maxPulseUs);
      }
    }

    if (xSemaphoreTake(stateMutex, 0) == pdTRUE) {
      telemetryData.tremorAcc = acc;
      telemetryData.trackedHz = isLocked ? freqHz : 0.0f;
      telemetryData.locked = isLocked;
      telemetryData.emdMs = emdMs;
      telemetryData.intensityLimitUs = maxPulseUs;
      telemetryData.triggering = triggering;
      telemetryData.activePulseWidthUs = activePulseWidth;
      telemetryData.hvBusVolts = simHvVolts;
      telemetryData.armed = systemArmed && !simFault && !suspendedSnap;
      telemetryData.fault = simFault;
      telemetryData.neuromodMode = modeSnap;
      telemetryData.standby = effectiveStandby;
      telemetryData.paused = pausedSnap;
      telemetryData.suspended = suspendedSnap;
      xSemaphoreGive(stateMutex);
    }

    vTaskDelayUntil(&lastWake, period);
  }
}

// ============================================================================
// 20 Hz BLE TELEMETRY & COMMAND TASK
// ============================================================================
void vBleTask(void *pvParameters) {
  String serialLine;
  for (;;) {
    // 1. Dequeue BLE command
    bool hasCmd = false;
    char cmd[CMD_BUF_LEN];
    portENTER_CRITICAL(&cmdMux);
    if (cmdPending) {
      memcpy(cmd, (const void *)cmdBuf, CMD_BUF_LEN);
      cmd[CMD_BUF_LEN - 1] = '\0';
      cmdPending = false;
      hasCmd = true;
    }
    portEXIT_CRITICAL(&cmdMux);
    if (hasCmd) {
      handleCommand(cmd);
    }

    // 2. Also accept commands typed over USB Serial (115200 baud)
    while (Serial.available()) {
      char c = (char)Serial.read();
      if (c == '\n' || c == '\r') {
        if (serialLine.length() > 0) {
          char buf[CMD_BUF_LEN];
          serialLine.toCharArray(buf, sizeof(buf));
          serialLine = "";
          handleCommand(buf);
        }
      } else if (serialLine.length() < CMD_BUF_LEN - 1) {
        serialLine += c;
      }
    }

    // 3. Stream 17-field CSV at 20 Hz when connected
    if (deviceConnected) {
      char txString[160];
      bool haveData = false;
      if (xSemaphoreTake(stateMutex, pdMS_TO_TICKS(10)) == pdTRUE) {
        snprintf(txString, sizeof(txString), "%.2f,%.2f,%d,%.0f,%d,%d,%d,%.1f,%d,%d,%d,%d,%d,%d,%d,%d,%d\n",
                 telemetryData.tremorAcc, telemetryData.trackedHz, telemetryData.locked ? 1 : 0,
                 telemetryData.emdMs, telemetryData.intensityLimitUs, telemetryData.triggering ? 1 : 0,
                 telemetryData.triggering ? telemetryData.activePulseWidthUs : 0, telemetryData.hvBusVolts,
                 telemetryData.armed ? 1 : 0, telemetryData.fault ? 1 : 0,
                 telemetryData.neuromodMode, telemetryData.standby ? 1 : 0,
                 telemetryData.paused ? 1 : 0, telemetryData.suspended ? 1 : 0,
                 (int)simBattMv, (int)simBattPct, (int)simChgState);
        xSemaphoreGive(stateMutex);
        haveData = true;
      }
      if (haveData) {
        bleNotify(txString);
      }
    }

    if (!deviceConnected && oldDeviceConnected) {
      vTaskDelay(pdMS_TO_TICKS(500));
#if ESP_ARDUINO_VERSION >= ESP_ARDUINO_VERSION_VAL(4, 0, 0)
      BLE.startAdvertising();
#else
      pServer->startAdvertising();
#endif
      oldDeviceConnected = false;
      Serial.println("[EMU] BLE disconnected — advertising restarted.");
    }
    if (deviceConnected && !oldDeviceConnected) {
      oldDeviceConnected = true;
      Serial.println("[EMU] BLE client connected!");
    }

    vTaskDelay(pdMS_TO_TICKS(50)); // 20 Hz
  }
}

void setup() {
  // Always lock HV/driver pins OFF first (safe even on a populated PCB)
  digitalWrite(PIN_HV_SHDN, HIGH);
  digitalWrite(PIN_DRV_EN, LOW);
  digitalWrite(PIN_BOOST12_EN, LOW);
  digitalWrite(PIN_IN_A, LOW);
  digitalWrite(PIN_IN_B, LOW);
  pinMode(PIN_HV_SHDN, OUTPUT);
  pinMode(PIN_DRV_EN, OUTPUT);
  pinMode(PIN_BOOST12_EN, OUTPUT);
  pinMode(PIN_IN_A, OUTPUT);
  pinMode(PIN_IN_B, OUTPUT);

  Serial.begin(115200);
  delay(400);
  Serial.println("\n========================================");
  Serial.println("  TREMOR ESP32 BLE EMULATOR " FIRMWARE_VERSION);
  Serial.println("  Advertising: Tremor-S3-" FIRMWARE_VERSION);
  Serial.println("  No PCB / IMU / HV hardware required.");
  Serial.println("========================================");

  stateMutex = xSemaphoreCreateMutex();

#if ESP_ARDUINO_VERSION >= ESP_ARDUINO_VERSION_VAL(4, 0, 0)
  BLE.begin("Tremor-S3-" FIRMWARE_VERSION);
  bleServer = BLE.createServer();
  bleServer.onConnect([](BLEServer &s, const BLEConnInfo &conn) {
    deviceConnected = true;
  });
  bleServer.onDisconnect([](BLEServer &s, const BLEConnInfo &conn, uint8_t reason) {
    deviceConnected = false;
  });
  bleServer.advertiseOnDisconnect(true);
  BLEService bleSvc = bleServer.createService(BLEUUID(SERVICE_UUID));
  bleTxChar = bleSvc.createCharacteristic(
      BLEUUID(CHARACTERISTIC_UUID_TX),
      BLEProperty::Notify,
      BLEPermission::None);
  bleRxChar = bleSvc.createCharacteristic(
      BLEUUID(CHARACTERISTIC_UUID_RX),
      BLEProperty::Write | BLEProperty::WriteNR,
      BLEPermission::WriteOpen);
  bleRxChar.onWrite([](BLECharacteristic &chr, const BLEConnInfo &conn) {
    size_t len = 0;
    const uint8_t *data = chr.getValue(&len);
    if (data && len > 0 && len < CMD_BUF_LEN) {
      portENTER_CRITICAL(&cmdMux);
      memcpy((void *)cmdBuf, data, len);
      cmdBuf[len] = '\0';
      cmdPending = true;
      portEXIT_CRITICAL(&cmdMux);
    }
  });
  bleServer.start();
  BLE.getAdvertising().addServiceUUID(BLEUUID(SERVICE_UUID));
  BLE.startAdvertising();
#else
  BLEDevice::init("Tremor-S3-" FIRMWARE_VERSION);
  pServer = BLEDevice::createServer();
  pServer->setCallbacks(new EmuServerCallbacks());
  BLEService *pService = pServer->createService(SERVICE_UUID);
  pTxCharacteristic = pService->createCharacteristic(CHARACTERISTIC_UUID_TX, BLECharacteristic::PROPERTY_NOTIFY);
  pTxCharacteristic->addDescriptor(new BLE2902());
  pRxCharacteristic = pService->createCharacteristic(
      CHARACTERISTIC_UUID_RX,
      BLECharacteristic::PROPERTY_WRITE | BLECharacteristic::PROPERTY_WRITE_NR);
  pRxCharacteristic->setCallbacks(new EmuRxCallbacks());
  pService->start();
  BLEAdvertising *pAdv = BLEDevice::getAdvertising();
  pAdv->addServiceUUID(SERVICE_UUID);
  pAdv->setScanResponse(true);
  BLEDevice::startAdvertising();
#endif

  xTaskCreatePinnedToCore(vSimTask, "Emu_Sim", 4096, NULL, 2, NULL, 1);
  xTaskCreatePinnedToCore(vBleTask, "Emu_BLE", 4096, NULL, 1, NULL, 0);
}

void loop() {
  vTaskDelete(NULL);
}
