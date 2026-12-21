// ============================================================================
// TREMOR ESP32 — FIRMWARE V8.2.1
// ============================================================================
// V8.2.1 = V8.2.0 + Always-On BLE Boot-Fault & Runtime-Fault Diagnostics:
//   - If BMI270 init or 80V soft-start fails at boot, HV remains hardware-locked
//     OFF while BLE still starts and pushes exact fault reason ("err":...) +
//     live HV/battery telemetry to companion apps
//   - BMI270 init auto-tries 0x68 then 0x69 and reports an I2C bus scan on failure
//   - Runtime safety faults (USB lockout, HV OV/UV, watchdog) also push exact
//     fault reason over BLE & GET JSON
//
// V8.2 = V8.1 + Battery & Charging State Telemetry (USB_DET + MAX17048 auto-detect):
//   - Auto-detects optional MAX17048 I2C fuel gauge at 0x36 (zero extra library)
//   - Reports battMv, battPct (-1 when no fuel gauge), and chgState
//     (0=ON_BATTERY, 1=CHARGING, 2=FULL) in 17-field BLE CSV & GET JSON
//   - Boot-time Safe Charge Mode keeps HV hardware-locked OFF while enabling
//     read-only BLE telemetry so apps display live Charging/Full & Battery %
//
// V8.1 = V8 + BLE Pause (soft) and Suspend (full HV power-down) controls:
//   - PAUSE[,0|1|TOGGLE]: gates stimulation off while keeping HV armed
//   - SUSPEND[,0|1]: finishes in-flight pulse pair & powers down +12V/80V rails
//   - RESUME: resumes from PAUSE or soft-starts/re-arms HV from SUSPEND
//   - Telemetry CSV (14 fields) and GET JSON report paused & suspended state
//
// V8 = V7 + neuro-mode refinements (see docs/revision_history_and_audit.md):
//   - EMD,<ms> BLE range-check bug fixed; thread-safe cmdMux command staging
//   - NEURO intensity titratable via max_pulse_us, starting at recommended
//     200 µs on every entry into NEURO mode
//   - 2 s OFF grace window before first NEURO burst; consistent NEURO standby
//   - Dual-EMD 2 s hold no longer shifts tau_emd; WriteNR + explicit MODE,TOGGLE
//
// V7 = V6 + dual operating modes + BLE command channel for future mobile app:
//
//  1. NEUROMODULATION MODE (Neupulse-style median-nerve entrainment):
//       - Fixed 10 Hz biphasic pulse train (matches Houlgreave 2024
//         bioRxiv 2024.05.21.593297: 10 Hz rhythmic median nerve stimulation,
//         recommended 200 µs pulse width, titratable via INT / Intensity +/-
//         because hardware current is fixed at 24 mA).
//       - 1 s ON / 2 s OFF comfort duty cycle (starts in 2 s OFF grace window
//         on boot or mode switch before the first burst).
//       - Bypasses tremor-lock burst gating; SPLL keeps running purely as
//         telemetry so therapy sessions can be validated against tremor band.
//       - Toggle: hold BOTH EMD buttons (D2+D3) for 2 s, or BLE command.
//
//  2. BLE COMMAND CHANNEL (RX characteristic):
//       Commands (semicolon-separated, no reply unless requested):
//         PING            -> PONG
//         MODE,FES        -> tremor counteraction mode (V6 behaviour)
//         MODE,NEURO      -> neuromodulation mode (resets intensity to 200 µs)
//         MODE,TOGGLE     -> flip mode
//         PAUSE           -> soft pause (gates stimulation off; HV stays armed)
//         PAUSE,0|1|TOGGLE-> explicit pause control
//         SUSPEND         -> full HV suspend (powers down +12V & 80V rails)
//         SUSPEND,0|1     -> explicit suspend / resume control
//         RESUME          -> resume from PAUSE or SUSPEND (re-arms HV if needed)
//         EMD,45          -> set EMD delay in ms (10..120)
//         INT,350         -> set max pulse width in µs (100..500)
//         GET             -> JSON status reply (see handleBleCommand)
//         HELP            -> command list
//       Telemetry CSV on TX characteristic (17 fields):
//         tremorAcc, trackedHz, locked, emdMs, intensityLimitUs, triggering,
//         activePulseWidthUs, hvBusVolts, armed, fault, neuromodMode, standby,
//         paused, suspended, battMv, battPct, chgState
// ============================================================================

#include <Wire.h>
#include <SparkFun_BMI270_Arduino_Library.h>
#include <Preferences.h>
#include <freertos/FreeRTOS.h>
#include <freertos/task.h>
#include <freertos/semphr.h>
#include "soc/gpio_reg.h"  // Direct atomic GPIO register access (REG_WRITE)

// BLE Libraries (supports both Arduino-ESP32 v2.x/v3.x and v4.0+)
#if ESP_ARDUINO_VERSION >= ESP_ARDUINO_VERSION_VAL(4, 0, 0)
  #include <BLE.h>
#else
  #include <BLEDevice.h>
  #include <BLEServer.h>
  #include <BLEUtils.h>
  #include <BLE2902.h>
#endif

// ============================================================================
// V6 XIAO ESP32S3 PLUS HARDWARE PIN DEFINITIONS
// ============================================================================
#define PIN_IN_A          1     // D0  (GPIO 1)  - IRS2004 Leg A Input (HO_A / LO_A)
#define PIN_IN_B          2     // D1  (GPIO 2)  - IRS2004 Leg B Input (HO_B / LO_B)
#define BTN_EMD_INC       3     // D2  (GPIO 3)  - EMD Delay +5ms
#define BTN_EMD_DEC       4     // D3  (GPIO 4)  - EMD Delay -5ms
#define I2C_SDA_PIN       5     // D4  (GPIO 5)  - BMI270 SDA
#define I2C_SCL_PIN       6     // D5  (GPIO 6)  - BMI270 SCL
#define PIN_DRV_EN        7     // D8  (GPIO 7)  - IRS2004 /SD Enable (HIGH = Enabled)
#define PIN_HV_SHDN       8     // D9  (GPIO 8)  - MAX1771 SHDN (HIGH = Off, LOW = Run)
#define PIN_HV_SENSE      9     // D10 (GPIO 9 / ADC1_CH8) - 80V Divider Sense (ADC1 - avoids Wi-Fi ADC2 conflict)
#define PIN_BOOST12_EN    10    // D16 (GPIO 10, edge half-hole) - TPS61040 12V Enable (Active-High; R20 100k to GND)
#define BTN_INT_INC       38    // D11 (GPIO 38, edge half-hole) - Intensity +25us (Boot-safe)
#define BTN_INT_DEC       39    // D12 (GPIO 39, edge half-hole) - Intensity -25us (Boot-safe)
#define PIN_USB_DET       40    // D13 (GPIO 40, edge half-hole) - USB 5V VBUS Sense (R32=100k, R33=150k)

// TPNS PhotoMOS Electrode Mux Add-On (hardware/tpns_mux_addon/)
#define PIN_MUX_MED       43    // D6  (GPIO 43) - PhotoMOS U1.1 (Median nerve)
#define PIN_MUX_RAD       44    // D7  (GPIO 44) - PhotoMOS U1.3 (Radial nerve)
#define PIN_MUX_ULN       41    // D14 (GPIO 41, edge half-hole) - PhotoMOS U2.1 (Ulnar nerve)

// Atomic register bitmasks for GPIO 1 (PIN_IN_A) and GPIO 2 (PIN_IN_B) - both < 32
#define MASK_IN_A         (1UL << PIN_IN_A)
#define MASK_IN_B         (1UL << PIN_IN_B)
#define MASK_BOTH         (MASK_IN_A | MASK_IN_B)

// ============================================================================
// FIRMWARE VERSION
// ============================================================================
#define FIRMWARE_VERSION "V8.3.0-TPNS"

// ============================================================================
// BATTERY & CHARGING MONITOR (USB_DET + Optional MAX17048 I2C Fuel Gauge)
// ============================================================================
// chgState: 0 = ON_BATTERY, 1 = CHARGING (USB plugged), 2 = FULL (USB + >=99% or >=4.18V)
#define MAX17048_I2C_ADDR  0x36
#define MAX17048_REG_VCELL 0x02
#define MAX17048_REG_SOC   0x04
#define MAX17048_REG_VER   0x08
const int BATT_FULL_MV  = 4180;
const int BATT_FULL_PCT = 99;

bool max17048Present = false;
volatile int currentBattMv = -1;                // -1 when MAX17048 not connected
volatile int currentBattPct = -1;               // -1 when MAX17048 not connected
volatile bool usbVbusPresent = false;           // Live PIN_USB_DET state
volatile uint8_t currentChgState = 0;           // 0=Battery, 1=Charging, 2=Full

// ============================================================================
// NEUROMODULATION MODE CONFIGURATION (Neupulse-style 5-20 Hz entrainment)
// ============================================================================
const uint16_t FES_PERIOD_TICKS        = 2500;   // 25 ms FES cycle (40 Hz tetanic max)
const uint8_t  NEURO_FREQ_MIN_HZ       = 5;      // 200 ms period (20,000 ticks @ 100 kHz)
const uint8_t  NEURO_FREQ_MAX_HZ       = 20;     // 50 ms period (5,000 ticks @ 100 kHz; well above 25 ms floor)
const uint8_t  NEURO_FREQ_DEFAULT_HZ   = 10;     // Default 10 Hz (Neupulse protocol)
const uint16_t NEURO_DEFAULT_PULSE_US  = 40;     // 40 µs gentle starting point at 24 mA (0.96 µC); titrate up with INT+
const uint16_t NEURO_ON_SAMPLES        = 100;    // 1.0 s ON window @ 100 Hz control loop
const uint16_t NEURO_OFF_SAMPLES       = 200;    // 2.0 s OFF window (comfort duty cycle)
const uint16_t MODE_TOGGLE_HOLD_MS     = 2000;   // Hold both EMD buttons 2 s to toggle mode

volatile uint8_t neuroFreqHz = NEURO_FREQ_DEFAULT_HZ; // Adjustable 5-20 Hz in NEURO mode
volatile uint8_t tpnsPattern = 0;                     // 0=Single MED, 2=Alt MED<->RAD, 3=Rotate MED->RAD->ULN
volatile uint8_t muxChannel = 0;                      // 0=ALL_OFF, 1=MED, 2=RAD, 3=ULN
volatile uint8_t muxManualOverride = 0;               // 0=Auto, 1=Manual bench MUX command active
volatile uint8_t muxManualTarget = 0;                 // Manual target channel (0..3)
volatile uint8_t muxSwitchingGuard = 0;               // 1 while break-before-make switching is in progress

void setMuxPinsAllOff() {
  digitalWrite(PIN_MUX_MED, LOW);
  digitalWrite(PIN_MUX_RAD, LOW);
  digitalWrite(PIN_MUX_ULN, LOW);
  muxChannel = 0;
}

void applyMuxChannelSafe(uint8_t targetCh); // Defined below timerMux/ISR globals

uint16_t neuroPeriodTicksForHz(uint8_t hz) {
  uint8_t clamped = (uint8_t)constrain((int)hz, NEURO_FREQ_MIN_HZ, NEURO_FREQ_MAX_HZ);
  return (uint16_t)(100000UL / clamped);
}

// ============================================================================
// HV SENSE & SAFETY THRESHOLDS
// ============================================================================
const float HV_DIVIDER_RATIO   = 1033.0f / 33.0f;
const float HV_BOOT_MIN_V      = 70.0f;   // Minimum target voltage to arm drivers at boot
const float HV_BOOT_MAX_V      = 85.0f;   // Maximum target voltage to arm drivers at boot
const float HV_FAULT_OV_V      = 88.0f;   // Armed sustained overvoltage threshold (3 consecutive 5 ms samples = 15 ms)
const float HV_FAULT_OV_HARD_V = 95.0f;   // Unconditional instant (5 ms) hard overvoltage ceiling (boot & runtime)
const float HV_FAULT_UV_V      = 65.0f;   // Armed undervoltage shutdown threshold
const uint8_t HV_OV_DEBOUNCE_SAMPLES   = 3;   // 15 ms continuous >88V while armed before fault
const uint8_t HV_BOOT_SETTLE_SAMPLES   = 5;   // 25 ms continuous inside 70-85V before arming PIN_DRV_EN
const unsigned long HV_BOOT_TIMEOUT_MS = 500; // Allow brief MAX1771 no-load startup overshoot to settle

// ============================================================================
// SIGNAL PROCESSING & SPLL CONFIGURATION
// ============================================================================
const float FS = 100.0f;
const float F_MIN = 3.5f;
const float F_MAX = 12.0f;
const float W_MIN = 2.0f * PI * F_MIN;
const float W_MAX = 2.0f * PI * F_MAX;
const float W_NOMINAL = 2.0f * PI * 6.0f;

const float KP = 5.0f;
const float KI = 22.0f;
const float TREMOR_THRESHOLD = 0.40f;
const float WINDOW_RAD = PI / 6.0f;

// Standby-until-lock qualification (100 Hz control loop -> 10 ms per sample)
const uint16_t LOCK_CONFIRM_SAMPLES   = 50;   // 0.50 s sustained SPLL frequency lock to exit Standby
const uint16_t UNLOCK_RETURN_SAMPLES  = 150;  // 1.50 s unlocked/quiet to return automatically to Standby

// Automatic session safety timer (pauses stimulation after 15 minutes)
const unsigned long SESSION_LIMIT_MS  = 15UL * 60UL * 1000UL; // 15 minutes (900,000 ms)

// ============================================================================
// DYNAMIC CALIBRATION (EMD & INTENSITY)
// ============================================================================
const float TAU_MIN  = 0.010f;
const float TAU_MAX  = 0.120f;
const float TAU_STEP = 0.005f;
volatile float tau_emd = 0.045f;

const int MIN_PULSE_US      = 20;
const int MAX_PULSE_CEILING = 500;
const int INTENSITY_STEP    = 10;
volatile int max_pulse_us   = 100;

const float MAX_TREMOR_ACCEL = 2.0f;

// ============================================================================
// GLOBALS & SHARED TASK DATA
// ============================================================================
Preferences prefs;
BMI270 imu;
SemaphoreHandle_t telemetryMutex;

volatile bool systemArmed = false;
volatile bool systemFault = false;
volatile bool systemStandby = true;             // Starts in Standby until SPLL locks onto tremor frequency
volatile bool userPaused = false;               // Soft pause: stimulation gated off, HV rail stays armed
volatile bool userSuspended = false;            // Full HV suspend: +12V & 80V rails off, BLE & IMU active
volatile bool sessionTickRunning = false;        // True while countdown is actively decrementing
volatile bool sessionExpired = false;            // True after hitting 0; only then does Resume reset to 15 min
volatile unsigned long sessionRemainingMs = SESSION_LIMIT_MS; // Held across manual pause/suspend
volatile unsigned long lastSessionTickMs = 0;    // Last millis() sampled by vControlTask
volatile bool sessionTimeoutNotifyPending = false; // Flag for vTelemetryTask to notify BLE apps on timeout

int getSessionRemainingSec() {
  unsigned long rem = sessionRemainingMs;
  if (rem == 0) return 0;
  return (int)((rem + 999UL) / 1000UL);
}
volatile bool nvsSaveInProgress = false;        // Blocks Core 1 & ISR stimulation during NVS flash writes
volatile float currentHvVolts = 0.0f;           // Volatile for safe cross-task access (Core 0 Safety -> BLE)
volatile uint16_t controlWatchdogTicks = 0;     // Incremented at 100 kHz in ISR; reset by Core 1 (100 Hz)
const uint16_t WATCHDOG_TIMEOUT_TICKS = 3000;   // 30.0 ms (3x 10ms control loop period)
portMUX_TYPE faultMsgMux = portMUX_INITIALIZER_UNLOCKED;
char faultReason[96] = "";                      // Human-readable boot/runtime fault reason for BLE apps
volatile bool faultAnnouncedBle = false;

void setFaultReason(const char *msg) {
  portENTER_CRITICAL(&faultMsgMux);
  if (faultReason[0] == '\0' && msg) {
    strncpy(faultReason, msg, sizeof(faultReason) - 1);
    faultReason[sizeof(faultReason) - 1] = '\0';
  }
  portEXIT_CRITICAL(&faultMsgMux);
}

void getFaultReason(char *dst, size_t dstLen) {
  portENTER_CRITICAL(&faultMsgMux);
  strncpy(dst, faultReason, dstLen - 1);
  dst[dstLen - 1] = '\0';
  portEXIT_CRITICAL(&faultMsgMux);
}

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

// NVS-deferred save bookkeeping (written from the telemetry task and from
// the BLE command handler, which also runs on the telemetry task)
bool pendingSave = false;
unsigned long lastSaveTime = 0;

// ============================================================================
// OPERATING MODE & BLE COMMAND CHANNEL
// ============================================================================
volatile uint8_t neuromodMode = 0;          // 0 = FES tremor counteraction, 1 = neuromodulation
portMUX_TYPE cmdMux = portMUX_INITIALIZER_UNLOCKED;
volatile bool cmdPending = false;           // Set by BLE write callback (NimBLE host task)
const uint16_t CMD_BUF_LEN = 64;
volatile char cmdBuf[CMD_BUF_LEN] = {0};    // Command text staged for the telemetry task

// ============================================================================
// BLE UART CONFIGURATION
// ============================================================================
#define SERVICE_UUID           "6E400001-B5A3-F393-E0A9-E50E24DCCA9E"
#define CHARACTERISTIC_UUID_RX "6E400002-B5A3-F393-E0A9-E50E24DCCA9E"
#define CHARACTERISTIC_UUID_TX "6E400003-B5A3-F393-E0A9-E50E24DCCA9E"

volatile bool deviceConnected = false;
bool oldDeviceConnected = false;

#if ESP_ARDUINO_VERSION >= ESP_ARDUINO_VERSION_VAL(4, 0, 0)
BLEServer bleServer;
BLECharacteristic bleTxChar;
BLECharacteristic bleRxChar;
#else
BLEServer *pServer = NULL;
BLECharacteristic *pTxCharacteristic = NULL;
BLECharacteristic *pRxCharacteristic = NULL;

class MyServerCallbacks: public BLEServerCallbacks {
    void onConnect(BLEServer* pServer) {
      deviceConnected = true;
    };
    void onDisconnect(BLEServer* pServer) {
      deviceConnected = false;
    }
};

class MyRxCallbacks : public BLECharacteristicCallbacks {
  void onWrite(BLECharacteristic *pChar) {
    uint8_t *data = pChar->getData();
    size_t len = pChar->getLength();
    if (data && len > 0 && len < CMD_BUF_LEN) {
      portENTER_CRITICAL(&cmdMux);
      memcpy((void*)cmdBuf, data, len);
      cmdBuf[len] = '\0';
      cmdPending = true;
      portEXIT_CRITICAL(&cmdMux);
    }
  }
};
#endif

// ============================================================================
// MODE SWITCHING & BLE COMMAND HANDLING
// ============================================================================
void bleNotify(const char *msg) {
  if (!deviceConnected) return;
#if ESP_ARDUINO_VERSION >= ESP_ARDUINO_VERSION_VAL(4, 0, 0)
  bleTxChar.setValue((const uint8_t*)msg, strlen(msg));
  bleTxChar.notify();
#else
  if (pTxCharacteristic) {
    pTxCharacteristic->setValue((uint8_t*)msg, strlen(msg));
    pTxCharacteristic->notify();
  }
#endif
}

// Forward declarations for power/suspend helpers (defined below ISR)
void emergencyShutdown();
bool initPowerRails();
void enterHvSuspend();
bool resumeFromPauseOrSuspend(const char **errOut);

void setNeuromodMode(uint8_t mode, bool reply) {
  mode = mode ? 1 : 0;
  if (neuromodMode != mode) {
    neuromodMode = mode;
    if (mode) {
      // Restart the neuro protocol from the paper-recommended 200 us starting
      // width (Houlgreave 2024); titrate up/down via Intensity +/- or INT,<us>.
      max_pulse_us = NEURO_DEFAULT_PULSE_US;
    }
    pendingSave = true;
    lastSaveTime = millis();
    Serial.printf("[MODE] Switched to %s mode (intensity limit %d us).\n",
                  mode ? "NEUROMODULATION (10 Hz)" : "FES TREMOR", max_pulse_us);
  }
  if (reply) {
    char resp[64];
    snprintf(resp, sizeof(resp), "{\"ok\":1,\"mode\":\"%s\",\"intensityUs\":%d}",
             mode ? "NEURO" : "FES", max_pulse_us);
    bleNotify(resp);
  }
}

void handleBleCommand(char *cmd) {
  // Normalize terminators and allow semicolon-separated command chains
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
      if (!strcasecmp(arg, "FES") || !strcasecmp(arg, "0")) {
        tpnsPattern = 0; muxManualOverride = 0; setNeuromodMode(0, true);
      } else if (!strcasecmp(arg, "NEURO") || !strcasecmp(arg, "1")) {
        tpnsPattern = 0; muxManualOverride = 0; setNeuromodMode(1, true);
      } else if (!strcasecmp(arg, "TPNS2") || !strcasecmp(arg, "2")) {
        tpnsPattern = 2; muxManualOverride = 0; setNeuromodMode(1, true);
      } else if (!strcasecmp(arg, "TPNS3") || !strcasecmp(arg, "3")) {
        tpnsPattern = 3; muxManualOverride = 0; setNeuromodMode(1, true);
      } else if (!strcasecmp(arg, "TOGGLE")) {
        tpnsPattern = 0; muxManualOverride = 0; setNeuromodMode(neuromodMode ? 0 : 1, true);
      } else {
        bleNotify("{\"ok\":0,\"err\":\"MODE use FES|NEURO|TPNS2|TPNS3|TOGGLE\"}");
      }
    } else if (!strncasecmp(tok, "MUX,", 4)) {
      char *arg = tok + 4;
      if (!strcasecmp(arg, "AUTO"))     { muxManualOverride = 0; bleNotify("{\"ok\":1,\"mux\":\"AUTO\"}"); }
      else if (!strcasecmp(arg, "OFF")) { muxManualOverride = 1; muxManualTarget = 0; applyMuxChannelSafe(0); bleNotify("{\"ok\":1,\"mux\":\"OFF\"}"); }
      else if (!strcasecmp(arg, "MED")) { muxManualOverride = 1; muxManualTarget = 1; applyMuxChannelSafe(1); bleNotify("{\"ok\":1,\"mux\":\"MED\"}"); }
      else if (!strcasecmp(arg, "RAD")) { muxManualOverride = 1; muxManualTarget = 2; applyMuxChannelSafe(2); bleNotify("{\"ok\":1,\"mux\":\"RAD\"}"); }
      else if (!strcasecmp(arg, "ULN")) { muxManualOverride = 1; muxManualTarget = 3; applyMuxChannelSafe(3); bleNotify("{\"ok\":1,\"mux\":\"ULN\"}"); }
      else                              { bleNotify("{\"ok\":0,\"err\":\"MUX use MED|RAD|ULN|OFF|AUTO\"}"); }
    } else if (!strcasecmp(tok, "PAUSE") || !strncasecmp(tok, "PAUSE,", 6)) {
      const char *arg = (tok[5] == ',') ? (tok + 6) : "1";
      if (!strcasecmp(arg, "1") || !strcasecmp(arg, "ON")) {
        if (userSuspended) {
          bleNotify("{\"ok\":1,\"state\":\"SUSPENDED\"}");
        } else {
          userPaused = true;
          Serial.println("[CTRL] Soft Pause enabled via BLE (HV rail remains armed).");
          bleNotify("{\"ok\":1,\"state\":\"PAUSED\"}");
        }
      } else if (!strcasecmp(arg, "0") || !strcasecmp(arg, "OFF")) {
        const char *err = NULL;
        if (userSuspended) {
          bleNotify("{\"ok\":0,\"err\":\"device suspended - send RESUME\"}");
        } else if (resumeFromPauseOrSuspend(&err)) {
          bleNotify("{\"ok\":1,\"state\":\"ACTIVE\"}");
        } else {
          char resp[80];
          snprintf(resp, sizeof(resp), "{\"ok\":0,\"err\":\"%s\"}", err ? err : "resume failed");
          bleNotify(resp);
        }
      } else if (!strcasecmp(arg, "TOGGLE")) {
        if (userSuspended) {
          bleNotify("{\"ok\":0,\"err\":\"device suspended - send RESUME\"}");
        } else if (userPaused) {
          const char *err = NULL;
          if (resumeFromPauseOrSuspend(&err)) {
            bleNotify("{\"ok\":1,\"state\":\"ACTIVE\"}");
          } else {
            char resp[80];
            snprintf(resp, sizeof(resp), "{\"ok\":0,\"err\":\"%s\"}", err ? err : "resume failed");
            bleNotify(resp);
          }
        } else {
          userPaused = true;
          Serial.println("[CTRL] Soft Pause enabled via BLE (HV rail remains armed).");
          bleNotify("{\"ok\":1,\"state\":\"PAUSED\"}");
        }
      } else {
        bleNotify("{\"ok\":0,\"err\":\"PAUSE use 0|1|ON|OFF|TOGGLE\"}");
      }
    } else if (!strcasecmp(tok, "SUSPEND") || !strncasecmp(tok, "SUSPEND,", 8)) {
      const char *arg = (tok[7] == ',') ? (tok + 8) : "1";
      if (!strcasecmp(arg, "1") || !strcasecmp(arg, "ON")) {
        enterHvSuspend();
        bleNotify("{\"ok\":1,\"state\":\"SUSPENDED\"}");
      } else if (!strcasecmp(arg, "0") || !strcasecmp(arg, "OFF")) {
        const char *err = NULL;
        if (resumeFromPauseOrSuspend(&err)) {
          bleNotify("{\"ok\":1,\"state\":\"ACTIVE\"}");
        } else {
          char resp[80];
          snprintf(resp, sizeof(resp), "{\"ok\":0,\"err\":\"%s\"}", err ? err : "resume failed");
          bleNotify(resp);
        }
      } else {
        bleNotify("{\"ok\":0,\"err\":\"SUSPEND use 0|1|ON|OFF\"}");
      }
    } else if (!strcasecmp(tok, "RESUME")) {
      const char *err = NULL;
      if (resumeFromPauseOrSuspend(&err)) {
        bleNotify("{\"ok\":1,\"state\":\"ACTIVE\"}");
      } else {
        char resp[80];
        snprintf(resp, sizeof(resp), "{\"ok\":0,\"err\":\"%s\"}", err ? err : "resume failed");
        bleNotify(resp);
      }
    } else if (!strncasecmp(tok, "EMD,", 4)) {
      float ms = atof(tok + 4);
      if (ms >= TAU_MIN * 1000.0f - 0.01f && ms <= TAU_MAX * 1000.0f + 0.01f) {
        tau_emd = constrain(ms, TAU_MIN * 1000.0f, TAU_MAX * 1000.0f) / 1000.0f;
        pendingSave = true; lastSaveTime = millis();
        bleNotify("{\"ok\":1,\"emdMs\":\"saved-on-idle\"}");
      } else {
        bleNotify("{\"ok\":0,\"err\":\"EMD range 10-120 ms\"}");
      }
    } else if (!strncasecmp(tok, "INT,", 4)) {
      int us = atoi(tok + 4);
      if (us >= MIN_PULSE_US && us <= MAX_PULSE_CEILING) {
        max_pulse_us = us;
        pendingSave = true; lastSaveTime = millis();
        bleNotify("{\"ok\":1,\"intensityUs\":\"saved-on-idle\"}");
      } else {
        bleNotify("{\"ok\":0,\"err\":\"INT range 20-500 us\"}");
      }
    } else if (!strncasecmp(tok, "FREQ,", 5)) {
      int hz = atoi(tok + 5);
      if (hz >= NEURO_FREQ_MIN_HZ && hz <= NEURO_FREQ_MAX_HZ) {
        neuroFreqHz = (uint8_t)hz;
        pendingSave = true; lastSaveTime = millis();
        char resp[64];
        snprintf(resp, sizeof(resp), "{\"ok\":1,\"neuroHz\":%d}", (int)neuroFreqHz);
        bleNotify(resp);
      } else {
        bleNotify("{\"ok\":0,\"err\":\"FREQ range 5-20 Hz\"}");
      }
    } else if (!strcasecmp(tok, "GET")) {
      // Full diagnostic snapshot for the future mobile app
      float hz = 0.0f, amp = 0.0f, hv = currentHvVolts;
      int locked = 0, trig = 0, apw = 0;
      if (xSemaphoreTake(telemetryMutex, pdMS_TO_TICKS(5)) == pdTRUE) {
        hz = telemetryData.trackedHz; amp = telemetryData.tremorAcc;
        locked = telemetryData.locked ? 1 : 0;
        trig = telemetryData.triggering ? 1 : 0;
        apw = telemetryData.triggering ? telemetryData.activePulseWidthUs : 0;
        xSemaphoreGive(telemetryMutex);
      }
      char resp[448];
      char errCopy[96];
      getFaultReason(errCopy, sizeof(errCopy));
      int bmv = currentBattMv;
      int bpct = currentBattPct;
      uint8_t chg = currentChgState;
      int remSec = getSessionRemainingSec();
      if (systemFault && errCopy[0] != '\0') {
        snprintf(resp, sizeof(resp),
          "{\"fw\":\"%s\",\"mode\":\"%s\",\"emdMs\":%.1f,\"intensityUs\":%d,\"neuroHz\":%d,"
          "\"hz\":%.2f,\"amp\":%.2f,\"locked\":%d,\"trig\":%d,\"pulseUs\":%d,"
          "\"hv\":%.1f,\"armed\":%d,\"fault\":%d,\"standby\":%d,\"paused\":%d,\"suspended\":%d,"
          "\"battMv\":%d,\"battPct\":%d,\"chgState\":%d,\"sessionRemSec\":%d,\"err\":\"%s\"}",
          FIRMWARE_VERSION, neuromodMode ? "NEURO" : "FES",
          tau_emd * 1000.0f, max_pulse_us, (int)neuroFreqHz, hz, amp, locked, trig, apw,
          hv, systemArmed ? 1 : 0, systemFault ? 1 : 0, systemStandby ? 1 : 0,
          userPaused ? 1 : 0, userSuspended ? 1 : 0, bmv, bpct, (int)chg, remSec, errCopy);
      } else {
        snprintf(resp, sizeof(resp),
          "{\"fw\":\"%s\",\"mode\":\"%s\",\"emdMs\":%.1f,\"intensityUs\":%d,\"neuroHz\":%d,"
          "\"hz\":%.2f,\"amp\":%.2f,\"locked\":%d,\"trig\":%d,\"pulseUs\":%d,"
          "\"hv\":%.1f,\"armed\":%d,\"fault\":%d,\"standby\":%d,\"paused\":%d,\"suspended\":%d,"
          "\"battMv\":%d,\"battPct\":%d,\"chgState\":%d,\"sessionRemSec\":%d}",
          FIRMWARE_VERSION, neuromodMode ? "NEURO" : "FES",
          tau_emd * 1000.0f, max_pulse_us, (int)neuroFreqHz, hz, amp, locked, trig, apw,
          hv, systemArmed ? 1 : 0, systemFault ? 1 : 0, systemStandby ? 1 : 0,
          userPaused ? 1 : 0, userSuspended ? 1 : 0, bmv, bpct, (int)chg, remSec);
      }
      bleNotify(resp);
    } else if (!strcasecmp(tok, "HELP")) {
      bleNotify("CMD: MODE,FES|NEURO|TOGGLE; PAUSE[,0|1|TOGGLE]; SUSPEND[,0|1]; RESUME; EMD,10-120; INT,100-500; GET; PING");
    } else {
      char resp[48];
      snprintf(resp, sizeof(resp), "{\"ok\":0,\"err\":\"unknown cmd\"}");
      bleNotify(resp);
    }
  }
}

// ============================================================================
// HIGH-SPEED BIPHASIC H-BRIDGE ENGINE (Latched Width + Direct IRAM Registers)
// ============================================================================
hw_timer_t *emsTimer = NULL;
portMUX_TYPE timerMux = portMUX_INITIALIZER_UNLOCKED;

volatile bool emsBurstActive = false;
volatile bool pulsePairActive = false;      // True while a biphasic pulse pair is actively in flight
volatile uint16_t pulseWidthTicks = 20;     // (1 tick = 10 µs)
const uint16_t interPhaseGapTicks = 4;      // 40 µs inter-phase ground clamp
volatile uint16_t periodTicks = FES_PERIOD_TICKS; // 25 ms FES period; set to 100 ms (10 Hz) in neuromod mode

void IRAM_ATTR onEmsTimer() {
  portENTER_CRITICAL_ISR(&timerMux);
  static uint16_t tick = 0;
  static uint16_t latchedWidth = 20;        // Latched at start of each 25ms cycle

  // 1. 30 ms Hardware ISR Watchdog: if vControlTask (100 Hz) stalls for >= 3000 ticks,
  //    immediately cut stimulation in hardware even if FreeRTOS tasks are hung
  bool watchdogExpired = false;
  if (controlWatchdogTicks < WATCHDOG_TIMEOUT_TICKS) {
    controlWatchdogTicks++;
  } else {
    emsBurstActive = false;
    watchdogExpired = true;
  }

  // 2. Hard Abort Condition: Instantaneous cutoff on fault, disarm, watchdog, or NVS write
  if (!systemArmed || systemFault || watchdogExpired || nvsSaveInProgress) {
    REG_WRITE(GPIO_OUT_W1TC_REG, MASK_BOTH);
    if (!systemArmed || systemFault || watchdogExpired || pulsePairActive) {
      tick = 0;
    } else if (tick > 0) {
      tick++;
      if (tick >= periodTicks) tick = 0;
    }
    pulsePairActive = false;
  }
  // 3. Normal Operation: Start a new cycle at tick == 0 ONLY if emsBurstActive is true,
  //    or continue an already-started cycle (tick > 0) so a pulse pair is NEVER cut mid-phase!
  else if (tick > 0 || emsBurstActive) {
    if (tick == 0) {
      // Latch and hard-clamp pulse width once per biphasic cycle
      latchedWidth = pulseWidthTicks;
      if (latchedWidth > MAX_PULSE_CEILING / 10) latchedWidth = MAX_PULSE_CEILING / 10;
      pulsePairActive = true;
    }
    tick++;

    const uint16_t posEndTick   = 1 + latchedWidth;
    const uint16_t negStartTick = posEndTick + interPhaseGapTicks;
    const uint16_t negEndTick   = negStartTick + latchedWidth;

    if (tick < posEndTick) {
      // Positive Phase: Leg A High-Side ON (Q4), Leg B Low-Side ON (Q7)
      REG_WRITE(GPIO_OUT_W1TC_REG, MASK_IN_B);
      REG_WRITE(GPIO_OUT_W1TS_REG, MASK_IN_A);
    }
    else if (tick < negStartTick) {
      // Inter-phase gap: Clamp both outputs LOW (recharges C8 bootstrap cap)
      REG_WRITE(GPIO_OUT_W1TC_REG, MASK_BOTH);
    }
    else if (tick < negEndTick) {
      // Negative Phase: Leg B High-Side ON (Q6), Leg A Low-Side ON (Q5)
      REG_WRITE(GPIO_OUT_W1TC_REG, MASK_IN_A);
      REG_WRITE(GPIO_OUT_W1TS_REG, MASK_IN_B);
    }
    else {
      // Biphasic pair complete! Clamp both outputs LOW (recharges C10 & bleeds C12)
      REG_WRITE(GPIO_OUT_W1TC_REG, MASK_BOTH);
      pulsePairActive = false;

      if (tick >= periodTicks) {
        tick = 0; // Always wait out the full 25 ms before another pair (40 Hz max)
      }
    }
  } else {
    // Idle state: keep both low-side FETs ON so bootstrap caps stay charged
    REG_WRITE(GPIO_OUT_W1TC_REG, MASK_BOTH);
    tick = 0;
    pulsePairActive = false;
  }
  portEXIT_CRITICAL_ISR(&timerMux);
}

// ============================================================================
// POWER SEQUENCING & FAULT SHUTDOWN HELPERS
// ============================================================================
float readHvVoltage() {
  uint32_t mv = analogReadMilliVolts(PIN_HV_SENSE);
  return (mv / 1000.0f) * HV_DIVIDER_RATIO;
}

void applyMuxChannelSafe(uint8_t targetCh) {
  if (targetCh > 3) targetCh = 0;
  if (muxChannel == targetCh && !muxSwitchingGuard) return;

  muxSwitchingGuard = 1;
  portENTER_CRITICAL(&timerMux);
  emsBurstActive = false;
  portEXIT_CRITICAL(&timerMux);

  // Wait up to 5 ms for any in-flight biphasic pulse pair to finish (charge balance)
  unsigned long waitStart = millis();
  while (pulsePairActive && (millis() - waitStart < 5)) {
    vTaskDelay(pdMS_TO_TICKS(1));
  }

  // Break-before-make: turn all relays OFF and wait 2 ms dead-time
  setMuxPinsAllOff();
  vTaskDelay(pdMS_TO_TICKS(2));

  if (targetCh == 1)      digitalWrite(PIN_MUX_MED, HIGH);
  else if (targetCh == 2) digitalWrite(PIN_MUX_RAD, HIGH);
  else if (targetCh == 3) digitalWrite(PIN_MUX_ULN, HIGH);

  if (targetCh != 0) {
    vTaskDelay(pdMS_TO_TICKS(2)); // PhotoMOS turn-on settle
  }
  muxChannel = targetCh;
  portENTER_CRITICAL(&timerMux);
  controlWatchdogTicks = 0;
  portEXIT_CRITICAL(&timerMux);
  muxSwitchingGuard = 0;
}

void emergencyShutdown() {
  systemFault = true;
  systemArmed = false;
  REG_WRITE(GPIO_OUT_W1TC_REG, MASK_BOTH);
  digitalWrite(PIN_DRV_EN, LOW);
  digitalWrite(PIN_HV_SHDN, HIGH);
  digitalWrite(PIN_BOOST12_EN, LOW);
  setMuxPinsAllOff();
}

bool initPowerRails() {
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

  Serial.println("[PWR] Starting +12V Auxiliary Rail...");
  digitalWrite(PIN_BOOST12_EN, HIGH);
  delay(25);

  Serial.println("[PWR] Soft-starting 80V Boost Stage...");
  digitalWrite(PIN_HV_SHDN, LOW);

  unsigned long startMs = millis();
  bool railReady = false;
  float peakHv = 0.0f;
  uint8_t settleCount = 0;

  while (millis() - startMs < HV_BOOT_TIMEOUT_MS) {
    if (systemFault) return false;
    float v = currentHvVolts;
    if (v > peakHv) peakHv = v;
    if (v >= HV_BOOT_MIN_V && v <= HV_BOOT_MAX_V) {
      if (++settleCount >= HV_BOOT_SETTLE_SAMPLES) {
        railReady = true;
        break;
      }
    } else {
      settleCount = 0;
    }
    delay(5);
  }

  if (!railReady) {
    char msg[96];
    snprintf(msg, sizeof(msg), "HV_BOOT_FAIL peak %.1fV now %.1fV (need 70-85V)",
             peakHv, (float)currentHvVolts);
    setFaultReason(msg);
    emergencyShutdown();
    Serial.printf("[FAULT] %s\n", msg);
    return false;
  }

  digitalWrite(PIN_DRV_EN, HIGH);
  delay(5);
  systemArmed = true;
  Serial.printf("[PWR] HV Bus Armed at %.1fV\n", (float)currentHvVolts);
  return true;
}

void enterHvSuspend() {
  if (userSuspended) return;
  userSuspended = true;
  userPaused = false;

  // Stop starting new pulse pairs and wait up to 5 ms for any in-flight
  // biphasic pair to finish cleanly so charge balance is preserved.
  portENTER_CRITICAL(&timerMux);
  emsBurstActive = false;
  portEXIT_CRITICAL(&timerMux);

  unsigned long waitStart = millis();
  while (pulsePairActive && (millis() - waitStart < 5)) {
    vTaskDelay(pdMS_TO_TICKS(1));
  }

  // Disarm and power down +12V gate-driver and 80V boost rails (BLE & IMU stay active)
  portENTER_CRITICAL(&timerMux);
  systemArmed = false;
  emsBurstActive = false;
  REG_WRITE(GPIO_OUT_W1TC_REG, MASK_BOTH);
  portEXIT_CRITICAL(&timerMux);

  digitalWrite(PIN_DRV_EN, LOW);
  digitalWrite(PIN_HV_SHDN, HIGH);
  digitalWrite(PIN_BOOST12_EN, LOW);
  Serial.println("[PWR] Full HV Suspend active (80V & +12V rails OFF; BLE/IMU running).");
}

bool resumeFromPauseOrSuspend(const char **errOut) {
  if (systemFault) {
    if (errOut) *errOut = "fault latched - power cycle required";
    return false;
  }
  if (digitalRead(PIN_USB_DET) == HIGH) {
    emergencyShutdown();
    Serial.println("[SAFETY] Resume blocked: USB-C VBUS detected! Shutdown latched.");
    if (errOut) *errOut = "USB-C lockout active";
    return false;
  }

  if (userSuspended) {
    Serial.println("[PWR] Resuming from HV Suspend — soft-starting rails...");
    portENTER_CRITICAL(&timerMux);
    controlWatchdogTicks = 0;
    emsBurstActive = false;
    portEXIT_CRITICAL(&timerMux);

    if (!initPowerRails()) {
      if (errOut) *errOut = "HV rail soft-start failed";
      return false;
    }
    userSuspended = false;
    userPaused = false;
    Serial.println("[PWR] Resumed from HV Suspend.");
    return true;
  }

  if (userPaused) {
    userPaused = false;
    Serial.println("[CTRL] Resumed from Soft Pause.");
  }
  return true;
}

// ============================================================================
// OPTIONAL MAX17048 I2C FUEL GAUGE (Single-Owner Wire Bus: setup / vControlTask)
// ============================================================================
bool readMax17048Reg16(uint8_t reg, uint16_t *out) {
  Wire.beginTransmission(MAX17048_I2C_ADDR);
  Wire.write(reg);
  if (Wire.endTransmission(false) != 0) return false;
  if (Wire.requestFrom((uint8_t)MAX17048_I2C_ADDR, (uint8_t)2) != 2) return false;
  uint8_t hi = Wire.read();
  uint8_t lo = Wire.read();
  *out = ((uint16_t)hi << 8) | lo;
  return true;
}

void pollMax17048() {
  if (!max17048Present) return;
  uint16_t rawV = 0, rawSoc = 0;
  if (readMax17048Reg16(MAX17048_REG_VCELL, &rawV) &&
      readMax17048Reg16(MAX17048_REG_SOC, &rawSoc)) {
    // MAX17048 VCELL LSB = 78.125 uV = 78125 / 1,000,000 mV
    int mv = (int)(((uint64_t)rawV * 78125ULL) / 1000000ULL);
    int pct = (int)(rawSoc >> 8);
    if (pct > 100) pct = 100;
    currentBattMv = mv;
    currentBattPct = pct;
  }
}

void initMax17048() {
  uint16_t ver = 0;
  if (readMax17048Reg16(MAX17048_REG_VER, &ver)) {
    max17048Present = true;
    pollMax17048();
    Serial.printf("[BATT] MAX17048 detected (ver=0x%04X): %d mV (%d%%)\n",
                  ver, (int)currentBattMv, (int)currentBattPct);
  } else {
    max17048Present = false;
    currentBattMv = -1;
    currentBattPct = -1;
    Serial.println("[BATT] No MAX17048 on I2C 0x36 (USB charging status active via PIN_USB_DET).");
  }
}

uint8_t computeChgState(bool usbHigh, int mv, int pct) {
  if (!usbHigh) return 0; // On battery
  if (max17048Present && (pct >= BATT_FULL_PCT || mv >= BATT_FULL_MV)) return 2; // Full
  return 1; // Charging (or USB connected without fuel gauge)
}

// ============================================================================
// CORE 0 (PRIORITY 3): DEDICATED 5 MS HIGH-VOLTAGE & WATCHDOG SAFETY TASK
// ============================================================================
void vSafetyTask(void *pvParameters) {
  TickType_t xLastWakeTime = xTaskGetTickCount();
  const TickType_t xSafetyPeriod = pdMS_TO_TICKS(5);
  uint8_t ovDebounceCount = 0;

  for (;;) {
    float v = readHvVoltage();
    currentHvVolts = v;
    bool usbHigh = (digitalRead(PIN_USB_DET) == HIGH);
    usbVbusPresent = usbHigh;
    currentChgState = computeChgState(usbHigh, currentBattMv, currentBattPct);

    if (!systemFault) {
      if (usbHigh) {
        setFaultReason("USB_LOCKOUT (USB-C plugged in)");
        emergencyShutdown();
        Serial.println("[SAFETY] USB-C plugged in while armed! Emergency HV Shutdown latched.");
      } else if (v > HV_FAULT_OV_HARD_V) {
        char msg[80];
        snprintf(msg, sizeof(msg), "HV_OVERVOLT (%.1fV)", v);
        setFaultReason(msg);
        emergencyShutdown();
        Serial.printf("[FAULT] HV Rail exceeded hard ceiling (%.1fV). Shutdown latched!\n", v);
      } else if (systemArmed && v > HV_FAULT_OV_V) {
        if (++ovDebounceCount >= HV_OV_DEBOUNCE_SAMPLES) {
          char msg[80];
          snprintf(msg, sizeof(msg), "HV_OVERVOLT (%.1fV)", v);
          setFaultReason(msg);
          emergencyShutdown();
          Serial.printf("[FAULT] HV Rail sustained overvoltage (%.1fV). Shutdown latched!\n", v);
        }
      } else if (systemArmed && v < HV_FAULT_UV_V) {
        ovDebounceCount = 0;
        char msg[80];
        snprintf(msg, sizeof(msg), "HV_UNDERVOLT (%.1fV)", v);
        setFaultReason(msg);
        emergencyShutdown();
        Serial.printf("[FAULT] HV Rail undervoltage (%.1fV). Shutdown latched!\n", v);
      } else if (systemArmed && (controlWatchdogTicks >= WATCHDOG_TIMEOUT_TICKS)) {
        ovDebounceCount = 0;
        setFaultReason("WATCHDOG_TIMEOUT (>30ms)");
        emergencyShutdown();
        Serial.println("[FAULT] Core 1 Control Task Watchdog Timeout (>30ms)! Shutdown latched.");
      } else {
        ovDebounceCount = 0;
      }
    }

    vTaskDelayUntil(&xLastWakeTime, xSafetyPeriod);
  }
}

// ============================================================================
// CORE 1 (PRIORITY 2): REAL-TIME DSP & SPLL TASK
// ============================================================================
void vControlTask(void *pvParameters) {
  TickType_t xLastWakeTime = xTaskGetTickCount();
  const TickType_t xFrequency = pdMS_TO_TICKS(10);

  // Per-axis gravity removal & 3.5-12 Hz bandpass (f0=6.5 Hz, BW=8.5 Hz @ 100 Hz)
  bool gravInit = false;
  float grav[3] = {0.0f, 0.0f, 1.0f};
  float bp_w1[3] = {0.0f, 0.0f, 0.0f};
  float bp_w2[3] = {0.0f, 0.0f, 0.0f};
  float rmsSq[3] = {0.0f, 0.0f, 0.0f};
  int domAxis = 2;

  float prevX = 0.0f;
  uint16_t samplesSinceZc = 0;
  float theta = 0.0f, omega = W_NOMINAL, integrator = W_NOMINAL;
  float inPhaseLpf = 0.0f;
  float quadErrLpf = 1.0f;
  uint16_t lockConfirmCount = 0;
  uint16_t unlockReturnCount = 0;
  uint16_t neuroScheduleSample = NEURO_ON_SAMPLES; // Start in 2 s OFF grace window on boot/mode switch
  bool inStandby = true;
  systemStandby = true;

  const float b0 = 0.20614f, b1 = 0.0f, b2 = -0.20614f;
  const float a1 = -1.45713f, a2 = 0.58771f;
  uint16_t battPollCounter = 0;

  for (;;) {
    imu.getSensorData();
    if (++battPollCounter >= 200) { // Poll optional MAX17048 every 2.0 s on same Wire task
      battPollCounter = 0;
      pollMax17048();
    }

    float rawG[3] = {imu.data.accelX, imu.data.accelY, imu.data.accelZ};
    if (!gravInit) {
      grav[0] = rawG[0]; grav[1] = rawG[1]; grav[2] = rawG[2];
      gravInit = true;
    }

    float bpOut[3];
    for (int ax = 0; ax < 3; ax++) {
      grav[ax] = (0.97f * grav[ax]) + (0.03f * rawG[ax]);
      float linAccel = (rawG[ax] - grav[ax]) * 9.81f;
      float w = linAccel - (a1 * bp_w1[ax]) - (a2 * bp_w2[ax]);
      bpOut[ax] = (b0 * w) + (b1 * bp_w1[ax]) + (b2 * bp_w2[ax]);
      bp_w2[ax] = bp_w1[ax];
      bp_w1[ax] = w;
      rmsSq[ax] = (0.92f * rmsSq[ax]) + (0.08f * (bpOut[ax] * bpOut[ax]));
    }

    // Select dominant tremor axis with 25% hysteresis to work in any wrist orientation
    for (int ax = 0; ax < 3; ax++) {
      if (ax != domAxis && rmsSq[ax] > (rmsSq[domAxis] * 1.25f + 0.01f)) {
        domAxis = ax;
      }
    }

    float x = bpOut[domAxis];
    float tremorAmp = sqrtf(2.0f * rmsSq[domAxis]);
    float denom = fmaxf(tremorAmp, 0.5f);

    // Upward zero-crossing frequency assist while acquiring lock across 3.5-12 Hz
    samplesSinceZc++;
    if (prevX <= 0.0f && x > 0.0f && tremorAmp > TREMOR_THRESHOLD) {
      if (samplesSinceZc >= 7 && samplesSinceZc <= 35) {
        float wZc = constrain((2.0f * PI * FS) / (float)samplesSinceZc, W_MIN, W_MAX);
        if (inStandby && inPhaseLpf < 0.25f) {
          integrator = (0.5f * integrator) + (0.5f * wZc);
        }
      }
      samplesSinceZc = 0;
    }
    prevX = x;

    // Normalized quadrature SPLL: x = A*sin(theta + phi)
    // +x*cos(theta)/A -> +0.5*sin(phi) (pushes omega toward true frequency/phase)
    float phaseError = (x * cosf(theta)) / denom;
    float inPhase    = (x * sinf(theta)) / denom;

    inPhaseLpf = (0.92f * inPhaseLpf) + (0.08f * inPhase);
    quadErrLpf = (0.92f * quadErrLpf) + (0.08f * phaseError);

    integrator += (KI * phaseError) * (1.0f / FS);
    integrator = constrain(integrator, W_MIN, W_MAX);
    omega = integrator + (KP * phaseError);
    omega = constrain(omega, W_MIN, W_MAX);

    theta += omega * (1.0f / FS);
    while (theta >= 2.0f * PI) theta -= 2.0f * PI;
    while (theta < 0.0f)       theta += 2.0f * PI;

    // Antagonist counter-phase target (3*PI/2) advanced by electromechanical delay (tau_emd)
    float phaseAdvance = omega * tau_emd;
    float targetTheta = (1.5f * PI) - phaseAdvance;
    while (targetTheta >= 2.0f * PI) targetTheta -= 2.0f * PI;
    while (targetTheta < 0.0f)       targetTheta += 2.0f * PI;

    float diff = theta - targetTheta;
    while (diff > PI)  diff -= 2.0f * PI;
    while (diff < -PI) diff += 2.0f * PI;

    bool isLocked = (tremorAmp > TREMOR_THRESHOLD) && (inPhaseLpf > 0.25f) && (fabsf(quadErrLpf) < 0.25f);

    // Standby-until-lock state machine & non-resetting 15-minute session timer:
    // Manual pause/suspend freezes sessionRemainingMs. It only resets to 15:00
    // when resumed AFTER reaching 0.
    bool suppressed = (!systemArmed || systemFault || userPaused || userSuspended);
    if (suppressed) {
      sessionTickRunning = false;
      inStandby = true;
      lockConfirmCount = 0;
      unlockReturnCount = 0;
    } else {
      unsigned long nowMs = millis();
      if (!sessionTickRunning) {
        if (sessionExpired) {
          sessionRemainingMs = SESSION_LIMIT_MS;
          sessionExpired = false;
        }
        lastSessionTickMs = nowMs;
        sessionTickRunning = true;
      } else {
        unsigned long dt = nowMs - lastSessionTickMs;
        lastSessionTickMs = nowMs;
        if (dt >= sessionRemainingMs) {
          sessionRemainingMs = 0;
          sessionExpired = true;
          sessionTickRunning = false;
          userPaused = true;
          suppressed = true;
          sessionTimeoutNotifyPending = true;
          inStandby = true;
          lockConfirmCount = 0;
          unlockReturnCount = 0;
          Serial.println("[CTRL] 15-minute session limit reached. Soft Pause enabled.");
        } else {
          sessionRemainingMs -= dt;
        }
      }
    }

    if (suppressed) {
      // Already reset above; skip lock state transitions
    } else if (inStandby) {
      if (isLocked) {
        if (lockConfirmCount < LOCK_CONFIRM_SAMPLES) {
          lockConfirmCount++;
        }
        if (lockConfirmCount >= LOCK_CONFIRM_SAMPLES) {
          inStandby = false;
          unlockReturnCount = 0;
          Serial.printf("[CTRL] Tremor frequency locked (%.2f Hz). Exiting Standby at saved intensity (%d us).\n",
                        integrator / (2.0f * PI), max_pulse_us);
        }
      } else {
        if (lockConfirmCount >= 2) lockConfirmCount -= 2;
        else lockConfirmCount = 0;
      }
    } else {
      if (!isLocked) {
        if (unlockReturnCount < UNLOCK_RETURN_SAMPLES) {
          unlockReturnCount++;
        }
        if (unlockReturnCount >= UNLOCK_RETURN_SAMPLES) {
          inStandby = true;
          lockConfirmCount = 0;
          Serial.println("[CTRL] Tremor lock lost. Returning to Standby.");
        }
      } else {
        unlockReturnCount = 0;
      }
    }
    uint8_t modeSnap = neuromodMode;
    bool pausedSnap = userPaused;
    bool suspendedSnap = userSuspended;
    bool effectiveStandby = modeSnap ? suppressed : inStandby;
    systemStandby = effectiveStandby;

    int activePulseWidth = MIN_PULSE_US;
    bool rawTrigger;

    if (modeSnap) {
      // ---- Neuromodulation / TPNS mode: 5-20 Hz train, optional 2/3-nerve mux ----
      // Cycles 1 s ON / 2 s OFF. In TPNS2/TPNS3 modes, advances the PhotoMOS relay
      // during the 2 s OFF gap using break-before-make switching.
      static uint8_t tpnsStep = 0;
      if (suppressed) {
        neuroScheduleSample = NEURO_ON_SAMPLES;
        rawTrigger = false;
        if (!muxManualOverride) applyMuxChannelSafe(0);
      } else {
        bool inOnWindow = (neuroScheduleSample < NEURO_ON_SAMPLES);
        uint8_t desiredCh = 1; // Default: Median nerve
        if (muxManualOverride) {
          desiredCh = muxManualTarget;
        } else if (tpnsPattern == 2) {
          desiredCh = (tpnsStep % 2 == 0) ? 1 : 2; // MED <-> RAD
        } else if (tpnsPattern == 3) {
          desiredCh = (uint8_t)(1 + (tpnsStep % 3)); // MED -> RAD -> ULN
        }
        // Only switch PhotoMOS relay during OFF window (never mid-burst)
        if (!inOnWindow && muxChannel != desiredCh) {
          applyMuxChannelSafe(desiredCh);
        } else if (inOnWindow && muxChannel == 0 && desiredCh != 0) {
          applyMuxChannelSafe(desiredCh);
        }
        neuroScheduleSample++;
        if (neuroScheduleSample >= NEURO_ON_SAMPLES + NEURO_OFF_SAMPLES) {
          neuroScheduleSample = 0;
          tpnsStep = (uint8_t)((tpnsStep + 1) % 6);
        }
        rawTrigger = inOnWindow && !muxSwitchingGuard && (muxChannel != 0);
        activePulseWidth = constrain((int)max_pulse_us, MIN_PULSE_US, MAX_PULSE_CEILING);
      }
    } else {
      // ---- FES mode: phase-locked tremor-synchronised burst (MED channel) ----
      neuroScheduleSample = NEURO_ON_SAMPLES; // Reset to 2 s OFF grace window if switched to NEURO
      if (!muxManualOverride) {
        applyMuxChannelSafe(suppressed ? 0 : 1);
      }
      rawTrigger = !suppressed && !inStandby && isLocked && !muxSwitchingGuard && (fabsf(diff) <= WINDOW_RAD);
      if (rawTrigger) {
        float constrainedMag = constrain(tremorAmp, TREMOR_THRESHOLD, MAX_TREMOR_ACCEL);
        activePulseWidth = map(constrainedMag * 1000, TREMOR_THRESHOLD * 1000, MAX_TREMOR_ACCEL * 1000, MIN_PULSE_US, (int)max_pulse_us);
      }
    }

    uint8_t neuroHzSnap = (uint8_t)constrain((int)neuroFreqHz, NEURO_FREQ_MIN_HZ, NEURO_FREQ_MAX_HZ);
    bool triggerActive = false;
    portENTER_CRITICAL(&timerMux);
    controlWatchdogTicks = 0;
    triggerActive = rawTrigger && !nvsSaveInProgress;
    emsBurstActive = triggerActive;
    periodTicks = modeSnap ? neuroPeriodTicksForHz(neuroHzSnap) : FES_PERIOD_TICKS;
    pulseWidthTicks = activePulseWidth / 10;
    portEXIT_CRITICAL(&timerMux);

    if (xSemaphoreTake(telemetryMutex, 0) == pdTRUE) {
      telemetryData.tremorAcc = x;
      telemetryData.trackedHz = modeSnap ? (float)neuroHzSnap : (integrator / (2.0f * PI));
      telemetryData.locked = isLocked;
      telemetryData.emdMs = tau_emd * 1000.0f;
      telemetryData.intensityLimitUs = max_pulse_us;
      telemetryData.triggering = triggerActive;
      telemetryData.activePulseWidthUs = activePulseWidth;
      telemetryData.neuromodMode = modeSnap;
      telemetryData.standby = effectiveStandby;
      telemetryData.paused = pausedSnap;
      telemetryData.suspended = suspendedSnap;
      xSemaphoreGive(telemetryMutex);
    }

    vTaskDelayUntil(&xLastWakeTime, xFrequency);
  }
}

// ============================================================================
// CORE 0 (PRIORITY 1): TELEMETRY, NVS FLASH LOCK & UI TASK
// ============================================================================
void vTelemetryTask(void *pvParameters) {
  unsigned long lastDebounceTime = 0;
  bool lastEmdInc = HIGH, lastEmdDec = HIGH;
  bool lastIntInc = HIGH, lastIntDec = HIGH;
  unsigned long bothEmdDownSince = 0;
  bool emdDualActive = false;
  bool modeToggleLatched = false;

  for (;;) {
    unsigned long now = millis();

    // ---- BLE command channel: atomically dequeue any staged write command ----
    bool hasCmd = false;
    char cmd[CMD_BUF_LEN];
    portENTER_CRITICAL(&cmdMux);
    if (cmdPending) {
      memcpy(cmd, (const void*)cmdBuf, CMD_BUF_LEN);
      cmd[CMD_BUF_LEN - 1] = '\0';
      cmdPending = false;
      hasCmd = true;
    }
    portEXIT_CRITICAL(&cmdMux);
    if (hasCmd) {
      handleBleCommand(cmd);
    }

    if (now - lastDebounceTime > 40) {
      bool currEmdInc = digitalRead(BTN_EMD_INC);
      bool currEmdDec = digitalRead(BTN_EMD_DEC);
      bool currIntInc = digitalRead(BTN_INT_INC);
      bool currIntDec = digitalRead(BTN_INT_DEC);

      // Track dual-EMD press so holding both buttons to toggle mode never
      // shifts tau_emd (even at 10 ms / 120 ms endpoints or staggered presses).
      if (currEmdInc == LOW && currEmdDec == LOW) {
        emdDualActive = true;
        if (bothEmdDownSince == 0) bothEmdDownSince = now;
        if (!modeToggleLatched && now - bothEmdDownSince >= MODE_TOGGLE_HOLD_MS) {
          modeToggleLatched = true;
          setNeuromodMode(neuromodMode ? 0 : 1, false);
        }
      } else {
        bothEmdDownSince = 0;
        modeToggleLatched = false;
        if (!emdDualActive) {
          // Single-button adjustment fires cleanly on release:
          // FES mode -> EMD delay (+/-5 ms), NEURO mode -> frequency (+/-1 Hz, 5-20 Hz)
          if (lastEmdInc == LOW && currEmdInc == HIGH) {
            if (neuromodMode) {
              if (neuroFreqHz < NEURO_FREQ_MAX_HZ) { neuroFreqHz++; pendingSave = true; lastSaveTime = now; }
            } else {
              if (tau_emd + TAU_STEP <= TAU_MAX + 0.0001f) { tau_emd += TAU_STEP; pendingSave = true; lastSaveTime = now; }
            }
          }
          if (lastEmdDec == LOW && currEmdDec == HIGH) {
            if (neuromodMode) {
              if (neuroFreqHz > NEURO_FREQ_MIN_HZ) { neuroFreqHz--; pendingSave = true; lastSaveTime = now; }
            } else {
              if (tau_emd - TAU_STEP >= TAU_MIN - 0.0001f) { tau_emd -= TAU_STEP; pendingSave = true; lastSaveTime = now; }
            }
          }
        } else if (currEmdInc == HIGH && currEmdDec == HIGH) {
          emdDualActive = false;
        }
      }

      if (lastIntInc == HIGH && currIntInc == LOW) {
        if (max_pulse_us + INTENSITY_STEP <= MAX_PULSE_CEILING) { max_pulse_us += INTENSITY_STEP; pendingSave = true; lastSaveTime = now; }
      }
      if (lastIntDec == HIGH && currIntDec == LOW) {
        if (max_pulse_us - INTENSITY_STEP >= MIN_PULSE_US) { max_pulse_us -= INTENSITY_STEP; pendingSave = true; lastSaveTime = now; }
      }

      lastEmdInc = currEmdInc; lastEmdDec = currEmdDec;
      lastIntInc = currIntInc; lastIntDec = currIntDec;
      lastDebounceTime = now;
    }

    if (pendingSave && (now - lastSaveTime > 1500)) {
      bool canSaveNow = false;
      portENTER_CRITICAL(&timerMux);
      if (!emsBurstActive && !pulsePairActive) {
        nvsSaveInProgress = true;
        emsBurstActive = false;
        REG_WRITE(GPIO_OUT_W1TC_REG, MASK_BOTH);
        canSaveNow = true;
      }
      portEXIT_CRITICAL(&timerMux);

      if (canSaveNow) {
        prefs.putFloat("tau_emd", tau_emd);
        prefs.putInt("max_pulse", max_pulse_us);
        prefs.putUInt("neuromod", neuromodMode);
        prefs.putUInt("neuro_freq", neuroFreqHz);

        portENTER_CRITICAL(&timerMux);
        nvsSaveInProgress = false;
        portEXIT_CRITICAL(&timerMux);

        pendingSave = false;
        Serial.println("[NVS] EMD, Intensity, and Mode settings saved safely with NVS lock.");
      }
    }

    if (deviceConnected) {
      char txString[160];
      bool haveData = false;
      if (xSemaphoreTake(telemetryMutex, pdMS_TO_TICKS(10)) == pdTRUE) {
        float hvSnap = currentHvVolts;
        int bmv = currentBattMv;
        int bpct = currentBattPct;
        uint8_t chg = currentChgState;
        int remSec = getSessionRemainingSec();
        // CSV: acc,hz,locked,emdMs,intLimitUs,trig,pulseUs,hvV,armed,fault,mode,standby,paused,suspended,battMv,battPct,chgState,sessionRemSec
        snprintf(txString, sizeof(txString), "%.2f,%.2f,%d,%.0f,%d,%d,%d,%.1f,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d\n",
                 telemetryData.tremorAcc, telemetryData.trackedHz, telemetryData.locked ? 1 : 0,
                 telemetryData.emdMs, telemetryData.intensityLimitUs, telemetryData.triggering ? 1 : 0,
                 telemetryData.triggering ? telemetryData.activePulseWidthUs : 0, hvSnap,
                 systemArmed ? 1 : 0, systemFault ? 1 : 0,
                 telemetryData.neuromodMode, telemetryData.standby ? 1 : 0,
                 telemetryData.paused ? 1 : 0, telemetryData.suspended ? 1 : 0,
                 bmv, bpct, (int)chg, remSec);
        xSemaphoreGive(telemetryMutex);
        haveData = true;
      }
      if (haveData) {
#if ESP_ARDUINO_VERSION >= ESP_ARDUINO_VERSION_VAL(4, 0, 0)
        bleTxChar.setValue((const uint8_t*)txString, strlen(txString));
        bleTxChar.notify();
#else
        pTxCharacteristic->setValue((uint8_t*)txString, strlen(txString));
        pTxCharacteristic->notify();
#endif
      }
      if (systemFault && !faultAnnouncedBle) {
        char errCopy[96];
        getFaultReason(errCopy, sizeof(errCopy));
        if (errCopy[0] != '\0') {
          char errJson[160];
          snprintf(errJson, sizeof(errJson), "{\"fw\":\"%s\",\"err\":\"%s\"}", FIRMWARE_VERSION, errCopy);
          bleNotify(errJson);
        }
        faultAnnouncedBle = true;
      }
      if (sessionTimeoutNotifyPending) {
        sessionTimeoutNotifyPending = false;
        bleNotify("{\"event\":\"SESSION_TIMEOUT\",\"state\":\"PAUSED\",\"limitMin\":15}");
      }
    }

    if (!deviceConnected && oldDeviceConnected) {
        vTaskDelay(pdMS_TO_TICKS(500));
#if ESP_ARDUINO_VERSION >= ESP_ARDUINO_VERSION_VAL(4, 0, 0)
        BLE.startAdvertising();
#else
        pServer->startAdvertising();
#endif
        oldDeviceConnected = deviceConnected;
        faultAnnouncedBle = false;
    }
    if (deviceConnected && !oldDeviceConnected) {
        oldDeviceConnected = deviceConnected;
        faultAnnouncedBle = false;
    }

    vTaskDelay(pdMS_TO_TICKS(50));
  }
}

// ============================================================================
// BLE INITIALIZATION & SAFE CHARGE BLE LOOP
// ============================================================================
void initBleServer() {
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
  // Command channel: the write callback runs in the NimBLE host task context,
  // so it only stages bytes + raises a flag; vTelemetryTask / safeChargeBleLoop parses them.
  bleRxChar.onWrite([](BLECharacteristic &chr, const BLEConnInfo &conn) {
    size_t len = 0;
    const uint8_t *data = chr.getValue(&len);
    if (data && len > 0 && len < CMD_BUF_LEN) {
      portENTER_CRITICAL(&cmdMux);
      memcpy((void*)cmdBuf, data, len);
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
  pServer->setCallbacks(new MyServerCallbacks());
  BLEService *pService = pServer->createService(SERVICE_UUID);
  pTxCharacteristic = pService->createCharacteristic(CHARACTERISTIC_UUID_TX, BLECharacteristic::PROPERTY_NOTIFY);
  pTxCharacteristic->addDescriptor(new BLE2902());
  pRxCharacteristic = pService->createCharacteristic(
      CHARACTERISTIC_UUID_RX,
      BLECharacteristic::PROPERTY_WRITE | BLECharacteristic::PROPERTY_WRITE_NR);
  pRxCharacteristic->setCallbacks(new MyRxCallbacks());

  pService->start();
  BLEAdvertising *pAdvertising = BLEDevice::getAdvertising();
  pAdvertising->addServiceUUID(SERVICE_UUID);
  pAdvertising->setScanResponse(true);
  pAdvertising->setMinPreferred(0x06);
  pAdvertising->setMinPreferred(0x12);
  BLEDevice::startAdvertising();
#endif
}

void lockHvPinsSafe() {
  digitalWrite(PIN_HV_SHDN, HIGH);
  digitalWrite(PIN_DRV_EN, LOW);
  digitalWrite(PIN_BOOST12_EN, LOW);
  digitalWrite(PIN_IN_A, LOW);
  digitalWrite(PIN_IN_B, LOW);
  digitalWrite(PIN_MUX_MED, LOW);
  digitalWrite(PIN_MUX_RAD, LOW);
  digitalWrite(PIN_MUX_ULN, LOW);
  pinMode(PIN_HV_SHDN, OUTPUT);
  pinMode(PIN_DRV_EN, OUTPUT);
  pinMode(PIN_BOOST12_EN, OUTPUT);
  pinMode(PIN_IN_A, OUTPUT);
  pinMode(PIN_IN_B, OUTPUT);
  pinMode(PIN_MUX_MED, OUTPUT);
  pinMode(PIN_MUX_RAD, OUTPUT);
  pinMode(PIN_MUX_ULN, OUTPUT);
  muxChannel = 0;
}

void runLatchedFaultBleLoop(const char *reason, bool safetyTaskRunning) {
  // HV rails are hardware-locked OFF (never armed, timer never started).
  // Stream low-rate (2 Hz) diagnostics & push exact fault reason JSON over BLE
  // so companion apps show the exact cause instead of failing to connect.
  lockHvPinsSafe();
  setFaultReason(reason);
  systemFault = true;
  systemArmed = false;
  userSuspended = true;
  if (!max17048Present) initMax17048();
  initBleServer();

  uint8_t tickCount = 0;
  bool sentConnectFault = false;
  for (;;) {
    bool usbHigh = (digitalRead(PIN_USB_DET) == HIGH);
    usbVbusPresent = usbHigh;
    if ((tickCount % 4) == 0) pollMax17048(); // every 2.0 s
    if (!safetyTaskRunning) {
      currentChgState = computeChgState(usbHigh, currentBattMv, currentBattPct);
    }

    bool hasCmd = false;
    char cmd[CMD_BUF_LEN];
    portENTER_CRITICAL(&cmdMux);
    if (cmdPending) {
      memcpy(cmd, (const void*)cmdBuf, CMD_BUF_LEN);
      cmd[CMD_BUF_LEN - 1] = '\0';
      cmdPending = false;
      hasCmd = true;
    }
    portEXIT_CRITICAL(&cmdMux);
    if (hasCmd) {
      handleBleCommand(cmd);
    }

    if (deviceConnected) {
      char txString[160];
      float hvSnap = safetyTaskRunning ? (float)currentHvVolts : 0.0f;
      snprintf(txString, sizeof(txString),
               "0.00,0.00,0,%.0f,%d,0,0,%.1f,0,1,%d,1,0,1,%d,%d,%d,%d\n",
               tau_emd * 1000.0f, (int)max_pulse_us, hvSnap, (int)neuromodMode,
               (int)currentBattMv, (int)currentBattPct, (int)currentChgState,
               (int)(SESSION_LIMIT_MS / 1000UL));
      bleNotify(txString);

      // Push exact boot-fault reason on connect (after brief settle) & every 5 s
      if ((!sentConnectFault && tickCount >= 2) || (tickCount % 10 == 0)) {
        char errCopy[96];
        getFaultReason(errCopy, sizeof(errCopy));
        if (errCopy[0] != '\0') {
          char errJson[160];
          snprintf(errJson, sizeof(errJson), "{\"fw\":\"%s\",\"err\":\"%s\"}", FIRMWARE_VERSION, errCopy);
          bleNotify(errJson);
        }
        sentConnectFault = true;
      }
    }

    if (!deviceConnected && oldDeviceConnected) {
      vTaskDelay(pdMS_TO_TICKS(500));
#if ESP_ARDUINO_VERSION >= ESP_ARDUINO_VERSION_VAL(4, 0, 0)
      BLE.startAdvertising();
#else
      pServer->startAdvertising();
#endif
      oldDeviceConnected = deviceConnected;
      sentConnectFault = false;
    }
    if (deviceConnected && !oldDeviceConnected) {
      oldDeviceConnected = deviceConnected;
      sentConnectFault = false;
      tickCount = 0;
    }

    tickCount++;
    vTaskDelay(pdMS_TO_TICKS(500));
  }
}

void buildI2cScanSummary(char *out, size_t outLen) {
  size_t pos = 0;
  int found = 0;
  for (uint8_t addr = 0x08; addr <= 0x77; addr++) {
    Wire.beginTransmission(addr);
    if (Wire.endTransmission() == 0) {
      int n = snprintf(out + pos, (pos < outLen) ? (outLen - pos) : 0,
                       "%s0x%02X", found ? "," : "", addr);
      if (n > 0) pos += (size_t)n;
      found++;
      if (pos >= outLen - 6) break;
    }
  }
  if (found == 0) {
    snprintf(out, outLen, "none");
  }
}

// ============================================================================
// SETUP
// ============================================================================
void setup() {
  // Always assert safe HV-off outputs before anything else
  lockHvPinsSafe();

  Serial.begin(115200);
  Wire.begin(I2C_SDA_PIN, I2C_SCL_PIN);

  pinMode(BTN_EMD_INC, INPUT_PULLUP);
  pinMode(BTN_EMD_DEC, INPUT_PULLUP);
  pinMode(BTN_INT_INC, INPUT_PULLUP);
  pinMode(BTN_INT_DEC, INPUT_PULLUP);
  pinMode(PIN_USB_DET, INPUT);

  telemetryMutex = xSemaphoreCreateMutex();

  prefs.begin("tremor_cal", false);
  tau_emd = constrain(prefs.getFloat("tau_emd", 0.045f), TAU_MIN, TAU_MAX);
  max_pulse_us = constrain(prefs.getInt("max_pulse", 350), MIN_PULSE_US, MAX_PULSE_CEILING);
  neuromodMode = prefs.getUInt("neuromod", 0) ? 1 : 0;
  neuroFreqHz = (uint8_t)constrain((int)prefs.getUInt("neuro_freq", NEURO_FREQ_DEFAULT_HZ), NEURO_FREQ_MIN_HZ, NEURO_FREQ_MAX_HZ);
  Serial.printf("[NVS] Loaded calibration: emd=%.0f ms, int=%d us, mode=%s, neuroHz=%d\n",
                tau_emd * 1000.0f, max_pulse_us, neuromodMode ? "NEURO" : "FES", (int)neuroFreqHz);

  bool usbAtBoot = (digitalRead(PIN_USB_DET) == HIGH);
  bool btnSafeAtBoot = (digitalRead(BTN_EMD_INC) == LOW && digitalRead(BTN_EMD_DEC) == LOW);
  if (usbAtBoot || btnSafeAtBoot) {
    const char *reason = usbAtBoot ? "USB_SAFE_CHARGE (HV locked OFF)" : "BTN_SAFE_MODE (HV locked OFF)";
    Serial.printf("[CHG] %s\n", reason);
    runLatchedFaultBleLoop(reason, false);
  }

  initMax17048();

  bool imuOk = (imu.beginI2C(BMI2_I2C_PRIM_ADDR) == BMI2_OK);
  if (!imuOk) {
    // Auto-fallback to alternate BMI270 I2C address 0x69 (SDO=HIGH breakouts)
    imuOk = (imu.beginI2C(BMI2_I2C_SEC_ADDR) == BMI2_OK);
    if (imuOk) {
      Serial.println("[IMU] BMI270 initialized at alternate I2C address 0x69.");
    }
  }
  if (!imuOk) {
    char scanBuf[40];
    buildI2cScanSummary(scanBuf, sizeof(scanBuf));
    char errMsg[96];
    snprintf(errMsg, sizeof(errMsg), "IMU_NOT_FOUND D4/D5 (i2c:%s)", scanBuf);
    Serial.printf("[ERROR] %s\n", errMsg);
    runLatchedFaultBleLoop(errMsg, false);
  }

  analogReadResolution(12);
  analogSetPinAttenuation(PIN_HV_SENSE, ADC_11db);
  controlWatchdogTicks = 0;
  xTaskCreatePinnedToCore(vSafetyTask, "HV_Safety", 3072, NULL, 3, NULL, 0);

  if (!initPowerRails()) {
    char errMsg[96];
    getFaultReason(errMsg, sizeof(errMsg));
    if (errMsg[0] == '\0') strncpy(errMsg, "HV_BOOT_FAIL (check 12V & 80V rails)", sizeof(errMsg) - 1);
    Serial.printf("[FATAL] %s — starting BLE diagnostic mode (HV locked OFF).\n", errMsg);
    runLatchedFaultBleLoop(errMsg, true);
  }

  initBleServer();

#if ESP_ARDUINO_VERSION >= ESP_ARDUINO_VERSION_VAL(3, 0, 0)
  emsTimer = timerBegin(100000);
  timerAttachInterrupt(emsTimer, &onEmsTimer);
  timerAlarm(emsTimer, 1, true, 0);
#else
  emsTimer = timerBegin(0, 800, true);
  timerAttachInterrupt(emsTimer, &onEmsTimer, true);
  timerAlarmWrite(emsTimer, 1, true);
  timerAlarmEnable(emsTimer);
#endif

  controlWatchdogTicks = 0;
  xTaskCreatePinnedToCore(vControlTask,   "Control_DSP",  4096, NULL, 2, NULL, 1);
  xTaskCreatePinnedToCore(vTelemetryTask, "Telemetry_UI", 4096, NULL, 1, NULL, 0);
}

void loop() {
  vTaskDelete(NULL);
}
