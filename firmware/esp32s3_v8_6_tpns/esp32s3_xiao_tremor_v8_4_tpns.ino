// ============================================================================
// TREMOR ESP32 — FIRMWARE V8.6.3-TPNS
// ============================================================================
// V8.6.3-TPNS = V8.6.2-TPNS + #14 Per-Nerve Weighting & #18 Rev E HW Adapt:
//   - #14 Per-Nerve Response Weighting (ADAPT_NW,0|1|TOGGLE, NVS "adapt_nw"):
//       * Tracks post-burst OFF-window tremor power separately for MED/RAD/ULN
//         in TPNS 2-Ch / 3-Ch / CR 3-Ch; biases weights (70..115%, clamped <=100%
//         ceiling) toward stronger-responding nerves (slew <=3%/cycle).
//   - #18 Rev D Compact / Rev E HW Adaptation (ADAPT_HW,0|1|TOGGLE, NVS "adapt_hw"):
//       * Current-first scaling on MCP4728 DAC A (0.5..targetCurrentMa mA) while
//         holding pulse width constant for cleaner strength-duration selectivity.
//       * Dynamic HV headroom tracking (MCP4728 DAC B + ADS1015 SENSE_TAP delta)
//         stepping 74..targetHvVolts V to minimize boost draw while preserving
//         compliance margin; instant snap back on open-lead / disable.
// V8.6.2-TPNS = V8.6.1-TPNS + #17 Multi-Knob ADAPT & #19 User Feedback:
//   - Optional Multi-Knob ADAPT (ADAPT_MK,0|1|TOGGLE, NVS "adapt_mk"):
//       * Adaptive duty cycle (extends OFF rest 2->4->6 s before lowering PW)
//       * Habituation countermeasure (auto JITTER / +/-1 Hz FREQ nudge)
//       * Live micro-phase tracking (+/-15 deg dither in FES / Phase Alt)
//       * Live TAPS Alt tremor-rate tracking (slow 15 s blend from activeHz)
//   - In-session user feedback (ADAPT_FB,STRONG|WEAK) & GET adaptSec/Mk/Off
// V8.6.1-TPNS = V8.6.0-TPNS + Response-Aware ADAPT v2.0:
//   - Fast-attack / slow-decay dual-timescale controller (5% / 10% micro-steps)
//   - OFF-window sampling (NEURO/TPNS/CR) + delta-power HOLD/BACKOFF guard
//   - Artifact rejection (broadband motion gate, 4x outlier cap, BMFLC/SPLL purity)
//   - Auto-refreshing session baseline (5 s blend w/ NVS cal_base + upward drift)
// V8.6.0-TPNS = V8.4/V8.5 + Rev D Compact / Rev E Hardware Drivers:
//   - Auto-detects MCP4728 quad DAC (0x60) for programmable peak current
//     (CURR,0.5-10.0 mA) and dynamic HV rail trim (HV,74-80 V)
//   - Auto-detects ADS1015 12-bit ADC (0x48, AIN0=SENSE_TAP) for pulse-aligned
//     open-lead contact detection (OPENLEAD,0|1|TOGGLE)
//   - 3-channel PhotoMOS electrode mux (MED/RAD/ULN), TPNS 2-Ch / 3-Ch /
//     tremor-phase-gated alternation (TPNS_PHASE, <=8 Hz)
//   - 10 s postural-hold Goertzel FFT calibration (CAL), jitter (+/-35%,
//     >=25 ms floor), closed-loop ADAPT v2.0 scaling, session summary (GET_SUM),
//     unique eFuse MAC suffix, and SHA-256 verified BLE OTA
//
//  1. NEUROMODULATION MODE (Neupulse-style 5-20 Hz entrainment):
//       - Default 10 Hz biphasic pulse train, 40 µs gentle starting width
//         (titratable 20..180 µs via INT / INT+ / INT-).
//       - 1 s ON / 2 s OFF comfort duty cycle (starts in 2 s OFF grace window
//         on boot or mode switch before the first burst).
//       - Toggle: hold BOTH EMD buttons (D2+D3) for 2 s, or BLE command.
//
//  2. BLE COMMAND CHANNEL (RX characteristic, semicolon-separated):
//       MODE,FES|NEURO|TPNS1|TPNS2|TPNS3|TPNS_PHASE|TOGGLE; MUX,MED|RAD|ULN|OFF|AUTO
//       PAUSE[,0|1|TOGGLE]; SUSPEND[,0|1]; RESUME; EMD,10-120; PHASE,0-359
//       INT,20-500; INT_CH,MED|RAD|ULN,20-180; FREQ,5-20; JITTER,0|1|TOGGLE
//       ADAPT,0|1|TOGGLE; ADAPT_SEC,15-600; CAL; CAL_ABORT; GET_SUM
//       CURR,0.5-10.0; HV,74-80; OPENLEAD,0|1|TOGGLE; GET; HELP; PING
//       OTA_BEGIN,<bytes>,<sha256>; OTA_END; OTA_ABORT
//       Telemetry CSV on TX characteristic (30 fields):
//         tremorAcc, trackedHz, locked, emdMs, intensityLimitUs, triggering,
//         activePulseWidthUs, hvBusVolts, armed, fault, neuromodMode, standby,
//         paused, suspended, battMv, battPct, chgState, sessionRemSec,
//         gyroMag, bandPwr, domAxis, muxCh, jitterOn, adaptOn,
//         dacPresent, adcPresent, senseTapMv, contactOk, adaptPct, adaptSt
// ============================================================================

#include <Wire.h>
#include <SparkFun_BMI270_Arduino_Library.h>
#include <Preferences.h>
#include <Update.h>
#include <SHA2Builder.h>
#include <freertos/FreeRTOS.h>
#include <freertos/task.h>
#include <freertos/semphr.h>
#include "soc/gpio_reg.h"  // Direct atomic GPIO register access (REG_WRITE)
#include "esp_rom_sys.h"   // Mask-ROM esp_rom_delay_us() for IRAM-safe 5 us sub-tick trim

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
#define BTN_INT_INC       38    // D11 (GPIO 38, edge half-hole) - Intensity +5us (<60) / +10us (>=60)
#define BTN_INT_DEC       39    // D12 (GPIO 39, edge half-hole) - Intensity -5us (<=60) / -10us (>60)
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
// FIRMWARE VERSION & UNIQUE DEVICE IDENTITY (eFuse MAC suffix)
// ============================================================================
#define FIRMWARE_VERSION "V8.6.3-TPNS"
char deviceIdHex[5] = "0000";
char bleDeviceName[32] = "Tremor-S3-" FIRMWARE_VERSION;

void initDeviceIdentity() {
  uint64_t mac = ESP.getEfuseMac();
  // Upper 16 bits of the 48-bit MAC (last 2 bytes in standard display order)
  uint16_t suffix = (uint16_t)((mac >> 32) & 0xFFFF);
  snprintf(deviceIdHex, sizeof(deviceIdHex), "%04X", suffix);
  snprintf(bleDeviceName, sizeof(bleDeviceName), "Tremor-S3-%s-%s", FIRMWARE_VERSION, deviceIdHex);
}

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
const uint32_t EMS_TICK_US             = 10;                       // 10 µs timer tick (100 kHz ISR; avoids Core 1 starvation)
const uint32_t EMS_TIMER_HZ            = 1000000UL / EMS_TICK_US;  // 100,000 Hz
const uint32_t FES_PERIOD_TICKS        = 25000UL / EMS_TICK_US;    // 2,500 ticks = 25 ms FES cycle (40 Hz max)
const uint8_t  NEURO_FREQ_MIN_HZ       = 5;      // 200 ms period (20,000 ticks @ 100 kHz)
const uint8_t  NEURO_FREQ_MAX_HZ       = 20;     // 50 ms period (5,000 ticks @ 100 kHz; well above 25 ms floor)
const uint8_t  NEURO_FREQ_DEFAULT_HZ   = 10;     // Default 10 Hz (Neupulse protocol)
const uint16_t NEURO_DEFAULT_PULSE_US  = 40;     // 40 µs gentle starting point at 24 mA (0.96 µC); titrate up with INT+
const uint16_t NEURO_ON_SAMPLES        = 100;    // 1.0 s ON window @ 100 Hz control loop
const uint16_t NEURO_OFF_SAMPLES       = 200;    // 2.0 s OFF window (comfort duty cycle)
const uint16_t NEURO_RAMP_SAMPLES      = 25;     // 250 ms trapezoidal ramp-in / ramp-out inside ON window
const uint16_t MODE_TOGGLE_HOLD_MS     = 2000;   // Hold both EMD buttons 2 s to toggle mode
volatile uint8_t rampEnabled           = 0;      // 0=square burst envelope, 1=trapezoidal soft ramp

// Tracker selection (0=SPLL accel-only, 1=GYRO-fused SPLL, 2=BMFLC gyro-fused)
const float GYRO_TO_ACCEL_EQUIV = 0.015f;       // ~100 deg/s <-> ~1.5 m/s^2 equivalent scale
const int   BMFLC_BINS          = 17;           // 3.5 .. 11.5 Hz @ 0.5 Hz step
const float BMFLC_FREQ_START_HZ = 3.5f;
const float BMFLC_FREQ_STEP_HZ  = 0.5f;
const float BMFLC_MU            = 0.025f;
const float BMFLC_LEAK          = 0.998f;
volatile uint8_t trackerMode    = 0;

static const char *trackerModeName(uint8_t m) {
  if (m == 1) return "GYRO";
  if (m == 2) return "BMFLC";
  return "SPLL";
}

// Automated Phase-Response Curve (PRC) sweep state (owned by vControlTask)
const uint8_t  PRC_NUM_ANGLES     = 8;          // 0, 45, 90, 135, 180, 225, 270, 315 deg
const uint16_t PRC_SETTLE_SAMPLES = 50;         // 0.5 s settle per angle @ 100 Hz
const uint16_t PRC_EVAL_SAMPLES   = 350;        // 3.5 s measure per angle (32 s total)
volatile bool     prcActive            = false;
volatile bool     prcResetPending      = false;
volatile bool     prcDoneNotifyPending = false;
volatile uint16_t prcSavedPhaseDeg     = 270;
volatile uint16_t prcBestDeg           = 270;
volatile float    prcBestPwr           = 0.0f;
volatile uint16_t prcWorstDeg          = 0;
volatile float    prcWorstPwr          = 0.0f;

volatile uint8_t neuroFreqHz = NEURO_FREQ_DEFAULT_HZ; // Adjustable 5-20 Hz in NEURO mode
volatile uint8_t tpnsPattern = 0;                     // 0=Single MED, 2=Alt MED<->RAD, 3=Rotate MED->RAD->ULN, 4=Tremor-phase-gated MED(0)/RAD(180)
volatile bool tpnsStepResetPending = false;           // Core 0 sets on MODE,TPNS2/TPNS3; Core 1 resets tpnsStep=0
volatile uint8_t muxChannel = 0;                      // 0=ALL_OFF, 1=MED, 2=RAD, 3=ULN (owned by Core 1)
volatile uint8_t muxManualOverride = 0;               // 0=Auto, 1=Manual bench MUX command active
volatile uint8_t muxManualTarget = 0;                 // Manual target channel (0..3)
volatile uint8_t muxSwitchingGuard = 0;               // 1 while break-before-make switching is in progress
volatile uint16_t fesPhaseDeg = 270;                  // Explicit FES/TPNS_PHASE base angle (default 3*PI/2 = 270 deg)
const float TPNS_PHASE_MAX_HZ = 8.0f;                 // Max tremor Hz for safe PhotoMOS half-cycle switching

void setMuxPinsAllOff() {
  digitalWrite(PIN_MUX_MED, LOW);
  digitalWrite(PIN_MUX_RAD, LOW);
  digitalWrite(PIN_MUX_ULN, LOW);
  muxChannel = 0;
}

void applyMuxChannelSafe(uint8_t targetCh); // Defined below timerMux/ISR globals

uint32_t neuroPeriodTicksForHz(uint8_t hz) {
  uint8_t clamped = (uint8_t)constrain((int)hz, NEURO_FREQ_MIN_HZ, NEURO_FREQ_MAX_HZ);
  return EMS_TIMER_HZ / clamped;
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

const int MIN_PULSE_US            = 20;
const int MAX_PULSE_CEILING       = 500;
const int NEURO_MAX_PULSE_CEILING = 180; // Wrist neuromodulation ceiling (NEURO & TPNS)
const int INTENSITY_FINE_MAX      = 60;
const int INTENSITY_STEP_FINE     = 5;
const int INTENSITY_STEP          = 10;
volatile int max_pulse_us         = 100;

static int stepPulseWidthUp(int cur, int ceiling) {
  int step = (cur < INTENSITY_FINE_MAX) ? INTENSITY_STEP_FINE : INTENSITY_STEP;
  int next = cur + step;
  if (cur < INTENSITY_FINE_MAX && next > INTENSITY_FINE_MAX) next = INTENSITY_FINE_MAX;
  return constrain(next, MIN_PULSE_US, ceiling);
}

static int stepPulseWidthDown(int cur, int ceiling) {
  int step = (cur <= INTENSITY_FINE_MAX) ? INTENSITY_STEP_FINE : INTENSITY_STEP;
  int next = cur - step;
  if (cur > INTENSITY_FINE_MAX && next < INTENSITY_FINE_MAX) next = INTENSITY_FINE_MAX;
  return constrain(next, MIN_PULSE_US, ceiling);
}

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
volatile bool nvsSaveRequested = false;         // Core 0 requests Core 1 to release Wire bus before flash write
volatile bool wireBusy = false;                 // Core 1 owns Wire bus during I2C transactions
volatile bool imuRecoveryInProgress = false;    // Core 1 is performing bounded I2C bus-clear & BMI270 re-init
uint8_t imuI2cAddr = BMI2_I2C_PRIM_ADDR;        // Active BMI270 I2C address (0x68 or 0x69)
volatile float currentHvVolts = 0.0f;           // Volatile for safe cross-task access (Core 0 Safety -> BLE)
volatile uint32_t controlWatchdogTicks = 0;               // Incremented at 100 kHz in ISR; reset by Core 1 (100 Hz)
const uint32_t WATCHDOG_TIMEOUT_TICKS = 30000UL / EMS_TICK_US; // 3,000 ticks = 30.0 ms (3x 10 ms control loop)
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
  uint8_t neuromodMode;
  bool standby;
  bool paused;
  bool suspended;
  float gyroMag;
  float bandPwr;
  uint8_t domAxis;
  uint8_t muxCh;
  bool jitterOn;
  bool adaptOn;
  bool dacPresent;
  bool adcPresent;
  int senseTapMv;
  bool contactOk;
  uint8_t adaptPct;
  uint8_t adaptSt;
} telemetryData;

// ============================================================================
// V8.6.0-TPNS: REV D COMPACT / REV E HARDWARE DRIVERS (MCP4728 + ADS1015)
// Single-owner Wire rule: Wire is touched ONLY in setup() and vControlTask
// (Core 1). Core 0 / BLE / ISR paths only touch volatile scalars.
// ============================================================================
#define I2C_MCP4728_ADDR       0x60   // Quad 12-bit DAC (CH A=I_LIM, CH B=HV trim)
#define I2C_ADS1015_ADDR       0x48   // 12-bit ADC (AIN0=SENSE_TAP, ADDR=GND)
#define ADS1015_REG_CONVERSION 0x00
#define ADS1015_REG_CONFIG     0x01
#define ADS1015_CFG_CONT_AIN0  0xC2E3 // OS=1, AIN0-GND, +/-4.096V (2mV/LSB), Cont, 3300SPS

const float CURR_MIN_MA = 0.5f;
const float CURR_MAX_MA = 10.0f;
const float HV_TRIM_MIN_V = 74.0f;
const float HV_TRIM_MAX_V = 80.0f;
const int   OPEN_LEAD_DELTA_MV = 25;
const int   OPEN_LEAD_MIN_PULSE_US = 80;      // Avoid false open-lead trips at 40 us gentle-start widths
const uint8_t OPEN_LEAD_STREAK_LIMIT = 8;     // Consecutive pulse-aligned misses before auto-pause

volatile bool mcp4728Present        = false;
volatile bool ads1015Present        = false;
volatile bool dacDirty              = false;  // Core 0 sets, Core 1 clears & writes I2C
volatile bool openLeadNotifyPending = false;
volatile bool openLeadResetPending  = false;
volatile bool contactOk             = true;
volatile int  senseTapMv            = 0;

volatile float targetCurrentMa      = 8.0f;   // 0.5..10.0 mA (CH A user ceiling)
volatile float targetHvVolts        = 80.0f;  // 74.0..80.0 V (CH B user ceiling via R34=150k)
volatile float activeCurrentMa      = 8.0f;   // #18A: Live DAC A output (<= targetCurrentMa)
volatile float activeHvVolts        = 80.0f;  // #18B: Live DAC B output (74..targetHvVolts)
volatile bool  openLeadGuardEnabled = true;
volatile bool  hvHeadroomResetPending = false;
volatile bool  adaptMetaNotifyPending = false;
volatile int   senseLastDeltaMv       = 0;
volatile bool  sensePulseSampleReady  = false;

// ============================================================================
// V8.4.0-TPNS: JITTER, PER-NERVE BOUNDS, ADAPT, 10s GOERTZEL CAL & SUMMARY
// ============================================================================
const uint16_t CAL_TOTAL_SAMPLES = 1000;        // 10.0 s @ 100 Hz
const int CAL_NUM_BINS = 33;                    // 4.00 .. 12.00 Hz, 0.25 Hz step
const float CAL_FREQ_START_HZ = 4.0f;
const float CAL_FREQ_STEP_HZ  = 0.25f;

volatile uint8_t jitterEnabled = 0;             // 0=fixed interval, 1=uniform +/-35% jitter (>=25ms floor)
const uint8_t  ADAPT_SCALE_MIN_PCT       = 20;   // Never auto-zero below 20% (and always >= MIN_PULSE_US)
const uint16_t ADAPT_BASE_SAMPLES        = 500;  // 5 s continuous / ~8.5 s rhythmic clean-OFF baseline snapshot
const uint16_t ADAPT_EVAL_SAMPLES        = 500;  // ~5-8.5 s post-step delta-Pwr evaluation window
const uint16_t ADAPT_HOLD_SAMPLES        = 1000; // ~10-17 s sweet-spot hold when delta-Pwr <= -15%
const uint16_t ADAPT_BACKOFF_SAMPLES     = 1500; // ~15-25 s backoff cooldown when delta-Pwr >= +15%
const uint16_t ADAPT_ATTACK_TICK_SAMPLES = 100;  // 1.0 s continuous / ~1.7 s rhythmic smooth ramp cadence
volatile uint8_t  adaptEnabled           = 0;    // 0=manual, 1=closed-loop ADAPT v2.0 scaling (20%..100%)
volatile uint16_t adaptIntervalSec       = 60;   // 15..600 s slow-decay cadence
volatile uint8_t  adaptMultiKnob         = 0;    // 0=PW-only, 1=#17 multi-knob (duty/habit/micro-PRC/TAPS)
volatile uint8_t  adaptNerveWeight       = 0;    // #14: 0=uniform, 1=per-nerve weighting (TPNS 2/3/CR)
volatile uint8_t  nerveWeightPct[3]      = {100, 100, 100}; // 70..115% (combined w/ adaptScalePct, <=100%)
volatile uint8_t  adaptHwMode            = 0;    // #18: 0=PW scaling, 1=MCP4728 I-first + HV headroom
volatile uint16_t adaptOffSec            = 2;    // 2, 4, or 6 s rhythmic OFF rest (ADAPT multi-knob)
volatile int8_t   adaptFeedbackPending   = 0;    // -1=STRONG, +1=WEAK (Core 0 sets, Core 1 applies)
volatile uint8_t  adaptScalePct          = 100;  // 20%..100% (floored at MIN_PULSE_US = 20 us; never auto-zeros)
volatile float    adaptSessionRef        = 0.8f; // Auto-refreshed session baseline (blended with cal_base)
volatile uint8_t  adaptState             = 0;    // 0=INIT, 1=ATTACK, 2=DECAY, 3=HOLD, 4=BACKOFF, 5=STEADY
volatile bool     adaptCalRefRefresh     = false;
volatile bool     adaptResetPending      = false; // Core 0 sets on mode/INT/RESUME; Core 1 clears state
volatile int nerveMaxPulseUs[3] = {100, 100, 100}; // Per-nerve ceilings: [0]=MED, [1]=RAD, [2]=ULN
volatile bool nerveOverrideSet[3] = {false, false, false};

static void resetAdaptScale() {
  adaptScalePct = 100;
  adaptOffSec = 2;
  adaptState = 0;
  nerveWeightPct[0] = 100;
  nerveWeightPct[1] = 100;
  nerveWeightPct[2] = 100;
  activeCurrentMa = targetCurrentMa;
  activeHvVolts = targetHvVolts;
  hvHeadroomResetPending = true;
  if (mcp4728Present) dacDirty = true;
  adaptResetPending = true;
}

static int effectiveAdaptPct(uint8_t chIdx) {
  extern volatile uint8_t neuromodMode;
  if (!adaptEnabled) return 100;
  int pct = (int)adaptScalePct;
  if (adaptNerveWeight && chIdx < 3 && neuromodMode &&
      (tpnsPattern == 2 || tpnsPattern == 3 || tpnsPattern == 5)) {
    pct = (pct * (int)nerveWeightPct[chIdx]) / 100;
  }
  return constrain(pct, (int)ADAPT_SCALE_MIN_PCT, 100);
}

static int applyAdaptScale(int chMaxUs, int ceiling, uint8_t chIdx = 0) {
  int clamped = constrain(chMaxUs, MIN_PULSE_US, ceiling);
  if (!adaptEnabled) return clamped;
  // #18A: When HW adapt is active with MCP4728, hold pulse width steady and scale peak current instead
  if (adaptHwMode && mcp4728Present) return clamped;
  int scaled = (clamped * effectiveAdaptPct(chIdx)) / 100;
  int rounded = ((scaled + 2) / 5) * 5;
  return constrain(rounded, MIN_PULSE_US, clamped);
}

static int applyBurstRamp(int targetUs, uint16_t sampleInOnWin) {
  if (!rampEnabled || targetUs <= MIN_PULSE_US || sampleInOnWin >= NEURO_ON_SAMPLES) {
    return targetUs;
  }
  uint16_t dist = sampleInOnWin;
  uint16_t fromEnd = (uint16_t)((NEURO_ON_SAMPLES - 1) - sampleInOnWin);
  if (fromEnd < dist) dist = fromEnd;
  if (dist >= NEURO_RAMP_SAMPLES) return targetUs;
  float frac = (float)dist / (float)NEURO_RAMP_SAMPLES;
  int ramped = MIN_PULSE_US + (int)lroundf((float)(targetUs - MIN_PULSE_US) * frac);
  return constrain(ramped, MIN_PULSE_US, targetUs);
}

// 10 s postural-hold Goertzel DFT calibration state (owned by vControlTask)
volatile bool calActive = false;
volatile bool calDoneNotifyPending = false;
volatile uint16_t calSampleCount = 0;
volatile float calPeakHz = 6.0f;
volatile float calBaselinePower = 0.8f;
volatile float calSeedHzPending = 0.0f;         // >0 signals vControlTask to seed SPLL integrator

// Session summary metrics (for GET_SUM JSON) — guarded by statsMux
portMUX_TYPE statsMux = portMUX_INITIALIZER_UNLOCKED;
unsigned long sessActiveSec = 0;
float sessPowerSum = 0.0f;
unsigned long sessPowerSamples = 0;
float sessPeakPower = 0.0f;
uint16_t sessPauseCount = 0;
volatile float currentBandPower = 0.0f;

static void incPauseCount() {
  portENTER_CRITICAL(&statsMux);
  sessPauseCount++;
  portEXIT_CRITICAL(&statsMux);
}

const int SR_MAX_PULSE_US = 60; // Gentle sub-motor cap for Stochastic Resonance (TPNS_SR)

// Light PRNG (xorshift32) for jittered / CR / stochastic inter-pulse intervals
static uint32_t rngState = 0xA5A51234UL;
static uint32_t nextRandU32() {
  rngState ^= rngState << 13;
  rngState ^= rngState >> 17;
  rngState ^= rngState << 5;
  return rngState;
}

uint32_t stochasticPeriodTicks() {
  // Exponential (Poisson-like) inter-pulse interval around ~55 ms mean,
  // strictly clamped to [25 ms (40 Hz max), 200 ms] invariant!
  float u = (float)(nextRandU32() & 0xFFFFUL) / 65536.0f; // [0, 1)
  if (u > 0.995f) u = 0.995f;
  float ms = 25.0f - (30.0f * logf(1.0f - u));
  uint32_t ticks = (uint32_t)(ms * (1000.0f / (float)EMS_TICK_US));
  const uint32_t maxTicks = 200000UL / EMS_TICK_US;
  if (ticks < FES_PERIOD_TICKS) ticks = FES_PERIOD_TICKS;
  if (ticks > maxTicks) ticks = maxTicks;
  return ticks;
}
uint32_t jitteredPeriodTicks(uint8_t baseHz) {
  uint32_t baseTicks = neuroPeriodTicksForHz(baseHz);
  if (!jitterEnabled) return baseTicks;
  rngState ^= rngState << 13;
  rngState ^= rngState >> 17;
  rngState ^= rngState << 5;
  float frac = (float)(rngState & 0xFFFFUL) / 65535.0f; // 0.0 .. 1.0
  float factor = 0.65f + (0.70f * frac);                // 0.65 .. 1.35 (+/-35%)
  uint32_t ticks = (uint32_t)(baseTicks * factor);
  const uint32_t maxTicks = 250000UL / EMS_TICK_US;     // 250 ms ceiling
  if (ticks < FES_PERIOD_TICKS) ticks = FES_PERIOD_TICKS; // Strict >= 25 ms (40 Hz max) invariant!
  if (ticks > maxTicks) ticks = maxTicks;
  return ticks;
}

uint8_t tremorLevelFromPower(float avgPwr) {
  if (avgPwr < 0.25f) return 0;
  if (avgPwr < 0.65f) return 1;
  if (avgPwr < 1.25f) return 2;
  if (avgPwr < 2.20f) return 3;
  return 4;
}

// NVS-deferred save bookkeeping — guarded by saveMux (written from Core 0 & Core 1)
portMUX_TYPE saveMux = portMUX_INITIALIZER_UNLOCKED;
volatile bool pendingSave = false;
unsigned long lastSaveTime = 0;

static void markPendingSave() {
  portENTER_CRITICAL(&saveMux);
  pendingSave = true;
  lastSaveTime = millis();
  portEXIT_CRITICAL(&saveMux);
}

static void syncAllNerveCeilings(int us, bool clearOverrides) {
  int clamped = constrain(us, MIN_PULSE_US, NEURO_MAX_PULSE_CEILING);
  for (int i = 0; i < 3; i++) {
    nerveMaxPulseUs[i] = clamped;
    if (clearOverrides) nerveOverrideSet[i] = false;
  }
}

// ============================================================================
// OPERATING MODE & BLE COMMAND CHANNEL
// ============================================================================
volatile uint8_t neuromodMode = 0;          // 0 = FES tremor counteraction, 1 = neuromodulation
static int activeMaxPulseCeiling() {
  return neuromodMode ? NEURO_MAX_PULSE_CEILING : MAX_PULSE_CEILING;
}
portMUX_TYPE cmdMux = portMUX_INITIALIZER_UNLOCKED;
volatile bool cmdPending = false;           // Set by BLE write callback (NimBLE host task)
const uint16_t CMD_BUF_LEN = 128;
volatile char cmdBuf[CMD_BUF_LEN] = {0};    // Command text staged for the telemetry task

// ============================================================================
// BLE UART CONFIGURATION
// ============================================================================
#define SERVICE_UUID           "6E400001-B5A3-F393-E0A9-E50E24DCCA9E"
#define CHARACTERISTIC_UUID_RX "6E400002-B5A3-F393-E0A9-E50E24DCCA9E"
#define CHARACTERISTIC_UUID_TX "6E400003-B5A3-F393-E0A9-E50E24DCCA9E"
#define CHARACTERISTIC_UUID_OTA_DATA "6E400005-B5A3-F393-E0A9-E50E24DCCA9E"

// ============================================================================
// SHA-256 VERIFIED BLE OTA STATE (HV strictly suspended during update)
// ============================================================================
const size_t OTA_CHUNK_BUF_SIZE = 512;
volatile bool otaInProgress = false;
volatile uint32_t otaExpectedSize = 0;
volatile uint32_t otaReceivedBytes = 0;
char otaExpectedSha256[65] = {0};
SHA256Builder otaSha256;

portMUX_TYPE otaMux = portMUX_INITIALIZER_UNLOCKED;
volatile bool otaChunkPending = false;
volatile size_t otaChunkLen = 0;
uint8_t otaChunkBuf[OTA_CHUNK_BUF_SIZE];

static bool isValidSha256Hex(const char *s) {
  if (!s || strlen(s) != 64) return false;
  for (int i = 0; i < 64; i++) {
    char c = s[i];
    if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F'))) return false;
  }
  return true;
}

static void abortOtaClean() {
  if (otaInProgress) {
    Update.abort();
  }
  otaInProgress = false;
  otaExpectedSize = 0;
  otaReceivedBytes = 0;
  otaExpectedSha256[0] = '\0';
  portENTER_CRITICAL(&otaMux);
  otaChunkPending = false;
  otaChunkLen = 0;
  portEXIT_CRITICAL(&otaMux);
}

volatile bool deviceConnected = false;
bool oldDeviceConnected = false;

#if ESP_ARDUINO_VERSION >= ESP_ARDUINO_VERSION_VAL(4, 0, 0)
BLEServer bleServer;
BLECharacteristic bleTxChar;
BLECharacteristic bleRxChar;
BLECharacteristic bleOtaDataChar;
#else
BLEServer *pServer = NULL;
BLECharacteristic *pTxCharacteristic = NULL;
BLECharacteristic *pRxCharacteristic = NULL;
BLECharacteristic *pOtaDataCharacteristic = NULL;

class MyOtaDataCallbacks : public BLECharacteristicCallbacks {
  void onWrite(BLECharacteristic *pChar) {
    uint8_t *data = pChar->getData();
    size_t len = pChar->getLength();
    if (data && len > 0 && len <= OTA_CHUNK_BUF_SIZE) {
      portENTER_CRITICAL(&otaMux);
      if (!otaChunkPending) {
        memcpy(otaChunkBuf, data, len);
        otaChunkLen = len;
        otaChunkPending = true;
      }
      portEXIT_CRITICAL(&otaMux);
    }
  }
};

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

// Explicit fixed IRAM section avoids GCC __COUNTER__ section mismatch warning
void __attribute__((noinline, section(".iram1.onEmsTimer"))) onEmsTimer();

// ============================================================================
// MODE SWITCHING & BLE COMMAND HANDLING
// ============================================================================
void bleNotify(const char *msg) {
  if (!deviceConnected || !msg) return;
  char buf[256];
  size_t len = strlen(msg);
  if (len == 0) return;
  if (len >= sizeof(buf) - 1) len = sizeof(buf) - 2;
  memcpy(buf, msg, len);
  if (buf[len - 1] != '\n') {
    buf[len++] = '\n';
  }
  buf[len] = '\0';
#if ESP_ARDUINO_VERSION >= ESP_ARDUINO_VERSION_VAL(4, 0, 0)
  bleTxChar.setValue((const uint8_t*)buf, len);
  bleTxChar.notify();
#else
  if (pTxCharacteristic) {
    pTxCharacteristic->setValue((uint8_t*)buf, len);
    pTxCharacteristic->notify();
  }
#endif
  // Brief pacing so chained ACKs / multi-part GET never overwrite the GATT TX buffer
  vTaskDelay(pdMS_TO_TICKS(6));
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
    resetAdaptScale();
    if (mode) {
      // Gentle 40 us start on every entry into NEURO/TPNS (titrate up via INT / INT_CH).
      // Preset recall follows MODE,* with INT & INT_CH in Packet 2.
      max_pulse_us = NEURO_DEFAULT_PULSE_US;
      syncAllNerveCeilings(NEURO_DEFAULT_PULSE_US, false);
    }
    markPendingSave();
    Serial.printf("[MODE] Switched to %s mode (intensity limit %d us).\n",
                  mode ? "NEUROMODULATION" : "FES TREMOR", max_pulse_us);
  }
  if (reply) {
    char resp[88];
    snprintf(resp, sizeof(resp), "{\"ok\":1,\"mode\":\"%s\",\"tpnsPat\":%u,\"intensityUs\":%d}",
             mode ? "NEURO" : "FES", (unsigned)tpnsPattern, max_pulse_us);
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
      uint8_t prevPat = tpnsPattern;
      bool validMode = true;
      if (!strcasecmp(arg, "FES") || !strcasecmp(arg, "0")) {
        tpnsPattern = 0; muxManualOverride = 0; setNeuromodMode(0, true);
      } else if (!strcasecmp(arg, "NEURO") || !strcasecmp(arg, "1") || !strcasecmp(arg, "TPNS1")) {
        tpnsPattern = 0; muxManualOverride = 0; setNeuromodMode(1, true);
      } else if (!strcasecmp(arg, "TPNS2") || !strcasecmp(arg, "2")) {
        tpnsPattern = 2; muxManualOverride = 0; tpnsStepResetPending = true; setNeuromodMode(1, true);
      } else if (!strcasecmp(arg, "TPNS3") || !strcasecmp(arg, "3")) {
        tpnsPattern = 3; muxManualOverride = 0; tpnsStepResetPending = true; setNeuromodMode(1, true);
      } else if (!strcasecmp(arg, "TPNS_PHASE") || !strcasecmp(arg, "4")) {
        tpnsPattern = 4; muxManualOverride = 0; setNeuromodMode(1, true);
      } else if (!strcasecmp(arg, "TPNS_CR") || !strcasecmp(arg, "5")) {
        tpnsPattern = 5; muxManualOverride = 0; tpnsStepResetPending = true; setNeuromodMode(1, true);
      } else if (!strcasecmp(arg, "TPNS_SR") || !strcasecmp(arg, "6")) {
        tpnsPattern = 6; muxManualOverride = 0; setNeuromodMode(1, true);
      } else if (!strcasecmp(arg, "TPNS_TAPS") || !strcasecmp(arg, "7")) {
        tpnsPattern = 7; muxManualOverride = 0; tpnsStepResetPending = true; setNeuromodMode(1, true);
      } else if (!strcasecmp(arg, "TOGGLE")) {
        tpnsPattern = 0; muxManualOverride = 0; setNeuromodMode(neuromodMode ? 0 : 1, true);
      } else {
        validMode = false;
        bleNotify("{\"ok\":0,\"err\":\"MODE use FES|NEURO|TPNS1|TPNS2|TPNS3|TPNS_PHASE|TPNS_CR|TPNS_SR|TPNS_TAPS|TOGGLE\"}");
      }
      if (validMode && tpnsPattern != prevPat) {
        if (prcActive && (neuromodMode && tpnsPattern != 4)) {
          prcActive = false;
          fesPhaseDeg = prcSavedPhaseDeg;
        }
        resetAdaptScale();
        markPendingSave();
      }
    } else if (!strncasecmp(tok, "MUX,", 4)) {
      // Single-owner mux rule: Core 0 only sets target/override; Core 1 applies safely.
      char *arg = tok + 4;
      if (!strcasecmp(arg, "AUTO"))     { muxManualOverride = 0; bleNotify("{\"ok\":1,\"mux\":\"AUTO\"}"); }
      else if (!strcasecmp(arg, "OFF")) { muxManualTarget = 0; muxManualOverride = 1; bleNotify("{\"ok\":1,\"mux\":\"OFF\"}"); }
      else if (!strcasecmp(arg, "MED")) { muxManualTarget = 1; muxManualOverride = 1; bleNotify("{\"ok\":1,\"mux\":\"MED\"}"); }
      else if (!strcasecmp(arg, "RAD")) { muxManualTarget = 2; muxManualOverride = 1; bleNotify("{\"ok\":1,\"mux\":\"RAD\"}"); }
      else if (!strcasecmp(arg, "ULN")) { muxManualTarget = 3; muxManualOverride = 1; bleNotify("{\"ok\":1,\"mux\":\"ULN\"}"); }
      else                              { bleNotify("{\"ok\":0,\"err\":\"MUX use MED|RAD|ULN|OFF|AUTO\"}"); }
    } else if (!strcasecmp(tok, "PAUSE") || !strncasecmp(tok, "PAUSE,", 6)) {
      const char *arg = (tok[5] == ',') ? (tok + 6) : "1";
      if (!strcasecmp(arg, "1") || !strcasecmp(arg, "ON")) {
        if (userSuspended) {
          bleNotify("{\"ok\":1,\"state\":\"SUSPENDED\"}");
        } else {
          userPaused = true;
          incPauseCount();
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
          incPauseCount();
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
        markPendingSave();
        char resp[56];
        snprintf(resp, sizeof(resp), "{\"ok\":1,\"emdMs\":%.1f}", (float)(tau_emd * 1000.0f));
        bleNotify(resp);
      } else {
        bleNotify("{\"ok\":0,\"err\":\"EMD range 10-120 ms\"}");
      }
    } else if (!strncasecmp(tok, "INT,", 4)) {
      int us = atoi(tok + 4);
      if (us >= MIN_PULSE_US && us <= MAX_PULSE_CEILING) {
        int modeCeil = activeMaxPulseCeiling();
        if (us > modeCeil) us = modeCeil;
        max_pulse_us = us;
        // Keep single-channel MED ceiling & non-overridden TPNS channels synced (capped at 180 us for wrist nerve)
        bool singleChMode = (!neuromodMode || tpnsPattern == 0);
        int chUs = min(us, NEURO_MAX_PULSE_CEILING);
        for (int i = 0; i < 3; i++) {
          if (!nerveOverrideSet[i] || (singleChMode && i == 0)) {
            nerveMaxPulseUs[i] = chUs;
          }
        }
        resetAdaptScale();
        markPendingSave();
        char resp[56];
        snprintf(resp, sizeof(resp), "{\"ok\":1,\"intensityUs\":%d}", us);
        bleNotify(resp);
      } else {
        bleNotify("{\"ok\":0,\"err\":\"INT range 20-500 us (NEURO/TPNS max 180)\"}");
      }
    } else if (!strncasecmp(tok, "INT_CH,", 7)) {
      char *p = tok + 7;
      int ch = -1;
      if (!strncasecmp(p, "MED,", 4))      { ch = 0; p += 4; }
      else if (!strncasecmp(p, "RAD,", 4)) { ch = 1; p += 4; }
      else if (!strncasecmp(p, "ULN,", 4)) { ch = 2; p += 4; }
      int us = atoi(p);
      if (ch >= 0 && us >= MIN_PULSE_US && us <= MAX_PULSE_CEILING) {
        if (us > NEURO_MAX_PULSE_CEILING) us = NEURO_MAX_PULSE_CEILING;
        nerveMaxPulseUs[ch] = us;
        nerveOverrideSet[ch] = true;
        resetAdaptScale();
        markPendingSave();
        char resp[72];
        snprintf(resp, sizeof(resp), "{\"ok\":1,\"ch\":%d,\"us\":%d}", ch + 1, us);
        bleNotify(resp);
      } else {
        bleNotify("{\"ok\":0,\"err\":\"INT_CH use MED|RAD|ULN,20-180\"}");
      }
    } else if (!strncasecmp(tok, "JITTER,", 7)) {
      char *arg = tok + 7;
      if (!strcasecmp(arg, "1") || !strcasecmp(arg, "ON"))      jitterEnabled = 1;
      else if (!strcasecmp(arg, "0") || !strcasecmp(arg, "OFF")) jitterEnabled = 0;
      else if (!strcasecmp(arg, "TOGGLE"))                      jitterEnabled = jitterEnabled ? 0 : 1;
      else { bleNotify("{\"ok\":0,\"err\":\"JITTER use 0|1|TOGGLE\"}"); continue; }
      markPendingSave();
      char resp[48];
      snprintf(resp, sizeof(resp), "{\"ok\":1,\"jitter\":%d}", (int)jitterEnabled);
      bleNotify(resp);
    } else if (!strncasecmp(tok, "RAMP,", 5)) {
      char *arg = tok + 5;
      if (!strcasecmp(arg, "1") || !strcasecmp(arg, "ON"))      rampEnabled = 1;
      else if (!strcasecmp(arg, "0") || !strcasecmp(arg, "OFF")) rampEnabled = 0;
      else if (!strcasecmp(arg, "TOGGLE"))                      rampEnabled = rampEnabled ? 0 : 1;
      else { bleNotify("{\"ok\":0,\"err\":\"RAMP use 0|1|TOGGLE\"}"); continue; }
      markPendingSave();
      char resp[48];
      snprintf(resp, sizeof(resp), "{\"ok\":1,\"ramp\":%d}", (int)rampEnabled);
      bleNotify(resp);
    } else if (!strncasecmp(tok, "ADAPT,", 6)) {
      char *arg = tok + 6;
      if (!strcasecmp(arg, "1") || !strcasecmp(arg, "ON"))      { adaptEnabled = 1; resetAdaptScale(); }
      else if (!strcasecmp(arg, "0") || !strcasecmp(arg, "OFF")) { adaptEnabled = 0; resetAdaptScale(); }
      else if (!strcasecmp(arg, "TOGGLE"))                      { adaptEnabled = adaptEnabled ? 0 : 1; resetAdaptScale(); }
      else { bleNotify("{\"ok\":0,\"err\":\"ADAPT use 0|1|TOGGLE\"}"); continue; }
      markPendingSave();
      char resp[48];
      snprintf(resp, sizeof(resp), "{\"ok\":1,\"adapt\":%d}", (int)adaptEnabled);
      bleNotify(resp);
    } else if (!strncasecmp(tok, "ADAPT_SEC,", 10)) {
      int sec = atoi(tok + 10);
      if (sec >= 15 && sec <= 600) {
        adaptIntervalSec = (uint16_t)sec;
        markPendingSave();
        char resp[56];
        snprintf(resp, sizeof(resp), "{\"ok\":1,\"adaptSec\":%d}", sec);
        bleNotify(resp);
      } else {
        bleNotify("{\"ok\":0,\"err\":\"ADAPT_SEC range 15-600\"}");
      }
    } else if (!strncasecmp(tok, "ADAPT_MK,", 9)) {
      char *arg = tok + 9;
      if (!strcasecmp(arg, "1") || !strcasecmp(arg, "ON"))      adaptMultiKnob = 1;
      else if (!strcasecmp(arg, "0") || !strcasecmp(arg, "OFF")) { adaptMultiKnob = 0; adaptOffSec = 2; }
      else if (!strcasecmp(arg, "TOGGLE")) {
        adaptMultiKnob = adaptMultiKnob ? 0 : 1;
        if (!adaptMultiKnob) adaptOffSec = 2;
      } else {
        bleNotify("{\"ok\":0,\"err\":\"ADAPT_MK use 0|1|TOGGLE\"}");
        continue;
      }
      markPendingSave();
      char resp[64];
      snprintf(resp, sizeof(resp), "{\"ok\":1,\"adaptMk\":%d,\"adaptOff\":%u}",
               (int)adaptMultiKnob, (unsigned)adaptOffSec);
      bleNotify(resp);
    } else if (!strncasecmp(tok, "ADAPT_NW,", 9)) {
      char *arg = tok + 9;
      if (!strcasecmp(arg, "1") || !strcasecmp(arg, "ON"))      adaptNerveWeight = 1;
      else if (!strcasecmp(arg, "0") || !strcasecmp(arg, "OFF")) adaptNerveWeight = 0;
      else if (!strcasecmp(arg, "TOGGLE"))                      adaptNerveWeight = adaptNerveWeight ? 0 : 1;
      else {
        bleNotify("{\"ok\":0,\"err\":\"ADAPT_NW use 0|1|TOGGLE\"}");
        continue;
      }
      nerveWeightPct[0] = 100;
      nerveWeightPct[1] = 100;
      nerveWeightPct[2] = 100;
      markPendingSave();
      char resp[72];
      snprintf(resp, sizeof(resp), "{\"ok\":1,\"adaptNw\":%d,\"nw\":[100,100,100]}",
               (int)adaptNerveWeight);
      bleNotify(resp);
    } else if (!strncasecmp(tok, "ADAPT_HW,", 9)) {
      if (!mcp4728Present) {
        bleNotify("{\"ok\":0,\"err\":\"ADAPT_HW requires MCP4728 DAC\"}");
        continue;
      }
      char *arg = tok + 9;
      if (!strcasecmp(arg, "1") || !strcasecmp(arg, "ON"))      adaptHwMode = 1;
      else if (!strcasecmp(arg, "0") || !strcasecmp(arg, "OFF")) adaptHwMode = 0;
      else if (!strcasecmp(arg, "TOGGLE"))                      adaptHwMode = adaptHwMode ? 0 : 1;
      else {
        bleNotify("{\"ok\":0,\"err\":\"ADAPT_HW use 0|1|TOGGLE\"}");
        continue;
      }
      activeCurrentMa = targetCurrentMa;
      activeHvVolts = targetHvVolts;
      hvHeadroomResetPending = true;
      dacDirty = true;
      markPendingSave();
      char resp[80];
      snprintf(resp, sizeof(resp), "{\"ok\":1,\"adaptHw\":%d,\"actMa\":%.1f,\"actHv\":%.1f}",
               (int)adaptHwMode, (float)activeCurrentMa, (float)activeHvVolts);
      bleNotify(resp);
    } else if (!strncasecmp(tok, "ADAPT_FB,", 9)) {
      if (!adaptEnabled) {
        bleNotify("{\"ok\":0,\"err\":\"ADAPT_FB requires ADAPT ON\"}");
        continue;
      }
      char *arg = tok + 9;
      const char *label = nullptr;
      if (!strcasecmp(arg, "STRONG")) {
        uint8_t nextPct = (adaptScalePct >= (ADAPT_SCALE_MIN_PCT + 10))
                          ? (uint8_t)(adaptScalePct - 10) : ADAPT_SCALE_MIN_PCT;
        adaptScalePct = nextPct;
        adaptSessionRef = constrain((float)adaptSessionRef * 1.15f, 0.25f, 8.0f);
        adaptState = 4; // BACKOFF
        adaptFeedbackPending = -1;
        label = "STRONG";
      } else if (!strcasecmp(arg, "WEAK")) {
        adaptScalePct = (adaptScalePct <= 90) ? (uint8_t)(adaptScalePct + 10) : 100;
        adaptSessionRef = constrain((float)adaptSessionRef * 0.85f, 0.25f, 8.0f);
        adaptOffSec = 2;
        adaptState = 1; // ATTACK
        adaptFeedbackPending = 1;
        label = "WEAK";
      } else {
        bleNotify("{\"ok\":0,\"err\":\"ADAPT_FB use STRONG|WEAK\"}");
        continue;
      }
      char resp[112];
      snprintf(resp, sizeof(resp),
               "{\"ok\":1,\"adaptFb\":\"%s\",\"adaptPct\":%u,\"adaptRef\":%.2f,\"adaptSt\":%u,\"adaptOff\":%u}",
               label, (unsigned)adaptScalePct, (float)adaptSessionRef, (unsigned)adaptState, (unsigned)adaptOffSec);
      bleNotify(resp);
    } else if (!strncasecmp(tok, "TRACK,", 6)) {
      char *arg = tok + 6;
      if (!strcasecmp(arg, "SPLL") || !strcasecmp(arg, "0"))       trackerMode = 0;
      else if (!strcasecmp(arg, "GYRO") || !strcasecmp(arg, "1"))  trackerMode = 1;
      else if (!strcasecmp(arg, "BMFLC") || !strcasecmp(arg, "2")) trackerMode = 2;
      else { bleNotify("{\"ok\":0,\"err\":\"TRACK use SPLL|GYRO|BMFLC\"}"); continue; }
      markPendingSave();
      char resp[56];
      snprintf(resp, sizeof(resp), "{\"ok\":1,\"track\":\"%s\"}", trackerModeName(trackerMode));
      bleNotify(resp);
    } else if (!strcasecmp(tok, "PRC")) {
      if (systemFault || !systemArmed || userPaused || userSuspended || calActive) {
        bleNotify("{\"ok\":0,\"err\":\"PRC requires active armed non-CAL state\"}");
      } else if (neuromodMode && tpnsPattern != 4) {
        bleNotify("{\"ok\":0,\"err\":\"PRC requires FES or TPNS_PHASE mode\"}");
      } else if (prcActive) {
        bleNotify("{\"ok\":0,\"err\":\"PRC already running\"}");
      } else {
        prcSavedPhaseDeg = fesPhaseDeg;
        prcResetPending = true;
        prcActive = true;
        bleNotify("{\"ok\":1,\"prc\":\"STARTED\",\"sec\":32,\"angles\":8}");
      }
    } else if (!strcasecmp(tok, "PRC_ABORT")) {
      if (prcActive) {
        prcActive = false;
        fesPhaseDeg = prcSavedPhaseDeg;
      }
      char resp[72];
      snprintf(resp, sizeof(resp), "{\"ok\":1,\"prc\":\"ABORTED\",\"phaseDeg\":%u}", (unsigned)fesPhaseDeg);
      bleNotify(resp);
    } else if (!strcasecmp(tok, "CAL")) {
      if (systemFault || !systemArmed) {
        bleNotify("{\"ok\":0,\"err\":\"CAL requires armed non-fault state\"}");
      } else if (calActive) {
        bleNotify("{\"ok\":0,\"err\":\"CAL already running\"}");
      } else {
        if (prcActive) { prcActive = false; fesPhaseDeg = prcSavedPhaseDeg; }
        calSampleCount = 0;
        calActive = true;
        bleNotify("{\"ok\":1,\"cal\":\"STARTED\",\"sec\":10}");
      }
    } else if (!strcasecmp(tok, "CAL_ABORT")) {
      calActive = false;
      calSampleCount = 0;
      bleNotify("{\"ok\":1,\"cal\":\"ABORTED\"}");
    } else if (!strcasecmp(tok, "GET_SUM")) {
      unsigned long actSecSnap, pwrSamplesSnap;
      float pwrSumSnap, pwrPeakSnap;
      uint16_t pausesSnap;
      portENTER_CRITICAL(&statsMux);
      actSecSnap = sessActiveSec;
      pwrSumSnap = sessPowerSum;
      pwrSamplesSnap = sessPowerSamples;
      pwrPeakSnap = sessPeakPower;
      pausesSnap = sessPauseCount;
      portEXIT_CRITICAL(&statsMux);
      float avgPwr = (pwrSamplesSnap > 0) ? (pwrSumSnap / (float)pwrSamplesSnap) : 0.0f;
      int lvl = (int)tremorLevelFromPower(avgPwr);
      char resp[180];
      snprintf(resp, sizeof(resp),
               "{\"sum\":1,\"deviceId\":\"%s\",\"activeSec\":%lu,\"avgPwr\":%.2f,\"peakPwr\":%.2f,\"pauses\":%u,\"level\":%d,\"calHz\":%.2f}",
               deviceIdHex, actSecSnap, avgPwr, pwrPeakSnap,
               (unsigned)pausesSnap, lvl, (float)calPeakHz);
      bleNotify(resp);
    } else if (!strncasecmp(tok, "OTA_BEGIN,", 10)) {
      char *p = tok + 10;
      uint32_t sz = (uint32_t)strtoul(p, &p, 10);
      if (*p == ',') p++;
      // Immediately force HV & PhotoMOS relays OFF before touching flash!
      enterHvSuspend();
      abortOtaClean();
      if (sz == 0 || !isValidSha256Hex(p)) {
        bleNotify("{\"ota\":\"ERR\",\"err\":\"use OTA_BEGIN,<bytes>,<64-hex-sha256>\"}");
      } else if (!Update.begin(sz)) {
        char resp[96];
        snprintf(resp, sizeof(resp), "{\"ota\":\"ERR\",\"err\":\"Update.begin failed (%u)\"}", (unsigned)Update.getError());
        bleNotify(resp);
      } else {
        strncpy(otaExpectedSha256, p, 64);
        otaExpectedSha256[64] = '\0';
        otaExpectedSize = sz;
        otaReceivedBytes = 0;
        otaSha256.begin();
        otaInProgress = true;
        char resp[96];
        snprintf(resp, sizeof(resp), "{\"ota\":\"READY\",\"size\":%lu}", (unsigned long)sz);
        bleNotify(resp);
        Serial.printf("[OTA] Ready for %lu bytes (SHA-256 verified).\n", (unsigned long)sz);
      }
    } else if (!strcasecmp(tok, "OTA_END")) {
      if (!otaInProgress) {
        bleNotify("{\"ota\":\"ERR\",\"err\":\"no OTA active\"}");
      } else {
        otaSha256.calculate();
        char hexDigest[65];
        otaSha256.getChars(hexDigest);
        hexDigest[64] = '\0';

        if (strcasecmp(hexDigest, otaExpectedSha256) != 0) {
          Update.abort();
          otaInProgress = false;
          bleNotify("{\"ota\":\"ERR\",\"err\":\"sha256 mismatch\"}");
          Serial.printf("[OTA] SHA-256 MISMATCH! got=%s exp=%s\n", hexDigest, otaExpectedSha256);
        } else if (otaReceivedBytes != otaExpectedSize || !Update.end(true)) {
          Update.abort();
          otaInProgress = false;
          bleNotify("{\"ota\":\"ERR\",\"err\":\"size or Update.end failed\"}");
          Serial.println("[OTA] Size mismatch or Update.end failed.");
        } else {
          otaInProgress = false;
          bleNotify("{\"ota\":\"OK\",\"rebooting\":1}");
          Serial.println("[OTA] SHA-256 verified! Rebooting into new firmware...");
          vTaskDelay(pdMS_TO_TICKS(450));
          ESP.restart();
        }
      }
    } else if (!strcasecmp(tok, "OTA_ABORT")) {
      abortOtaClean();
      bleNotify("{\"ota\":\"ABORTED\"}");
      Serial.println("[OTA] Aborted by user.");
    } else if (!strncasecmp(tok, "FREQ,", 5)) {
      int hz = atoi(tok + 5);
      if (hz >= NEURO_FREQ_MIN_HZ && hz <= NEURO_FREQ_MAX_HZ) {
        neuroFreqHz = (uint8_t)hz;
        markPendingSave();
        char resp[64];
        snprintf(resp, sizeof(resp), "{\"ok\":1,\"neuroHz\":%d}", (int)neuroFreqHz);
        bleNotify(resp);
      } else {
        bleNotify("{\"ok\":0,\"err\":\"FREQ range 5-20 Hz\"}");
      }
    } else if (!strncasecmp(tok, "PHASE,", 6)) {
      char *arg = tok + 6;
      char *endp = NULL;
      long deg = strtol(arg, &endp, 10);
      if (endp != NULL && endp != arg && *endp == '\0' && deg >= 0L && deg <= 359L) {
        fesPhaseDeg = (uint16_t)deg;
        markPendingSave();
        char resp[64];
        snprintf(resp, sizeof(resp), "{\"ok\":1,\"phaseDeg\":%u}", (unsigned)fesPhaseDeg);
        bleNotify(resp);
      } else {
        bleNotify("{\"ok\":0,\"err\":\"PHASE range 0-359 deg\"}");
      }
    } else if (!strncasecmp(tok, "CURR,", 5)) {
      if (!mcp4728Present) {
        bleNotify("{\"ok\":0,\"err\":\"MCP4728 DAC not detected\"}");
      } else {
        float ma = atof(tok + 5);
        if (ma >= CURR_MIN_MA - 0.01f && ma <= CURR_MAX_MA + 0.01f) {
          targetCurrentMa = constrain(ma, CURR_MIN_MA, CURR_MAX_MA);
          activeCurrentMa = targetCurrentMa;
          hvHeadroomResetPending = true;
          dacDirty = true;
          markPendingSave();
          char resp[72];
          snprintf(resp, sizeof(resp), "{\"ok\":1,\"currMa\":%.1f,\"actMa\":%.1f,\"dac\":1}",
                   (float)targetCurrentMa, (float)activeCurrentMa);
          bleNotify(resp);
        } else {
          bleNotify("{\"ok\":0,\"err\":\"CURR range 0.5-10.0 mA\"}");
        }
      }
    } else if (!strncasecmp(tok, "HV,", 3)) {
      if (!mcp4728Present) {
        bleNotify("{\"ok\":0,\"err\":\"MCP4728 DAC not detected\"}");
      } else {
        float hv = atof(tok + 3);
        if (hv >= HV_TRIM_MIN_V - 0.01f && hv <= HV_TRIM_MAX_V + 0.01f) {
          targetHvVolts = constrain(hv, HV_TRIM_MIN_V, HV_TRIM_MAX_V);
          activeHvVolts = targetHvVolts;
          hvHeadroomResetPending = true;
          dacDirty = true;
          markPendingSave();
          char resp[72];
          snprintf(resp, sizeof(resp), "{\"ok\":1,\"targetHv\":%.1f,\"actHv\":%.1f,\"dac\":1}",
                   (float)targetHvVolts, (float)activeHvVolts);
          bleNotify(resp);
        } else {
          bleNotify("{\"ok\":0,\"err\":\"HV range 74-80 V\"}");
        }
      }
    } else if (!strncasecmp(tok, "OPENLEAD,", 9)) {
      char *arg = tok + 9;
      if (!strcasecmp(arg, "1") || !strcasecmp(arg, "ON"))      openLeadGuardEnabled = true;
      else if (!strcasecmp(arg, "0") || !strcasecmp(arg, "OFF")) openLeadGuardEnabled = false;
      else if (!strcasecmp(arg, "TOGGLE"))                      openLeadGuardEnabled = !openLeadGuardEnabled;
      else { bleNotify("{\"ok\":0,\"err\":\"OPENLEAD use 0|1|TOGGLE\"}"); continue; }
      openLeadResetPending = true;
      contactOk = true;
      markPendingSave();
      char resp[64];
      snprintf(resp, sizeof(resp), "{\"ok\":1,\"openLeadGuard\":%d}", openLeadGuardEnabled ? 1 : 0);
      bleNotify(resp);
    } else if (!strcasecmp(tok, "GET")) {
      // Split into 3 compact <175 B JSON lines (safe for macOS 185 B ATT MTU)
      float hz = 0.0f, amp = 0.0f, hv = currentHvVolts;
      int locked = 0, trig = 0, apw = 0;
      if (xSemaphoreTake(telemetryMutex, pdMS_TO_TICKS(5)) == pdTRUE) {
        hz = telemetryData.trackedHz; amp = telemetryData.tremorAcc;
        locked = telemetryData.locked ? 1 : 0;
        trig = telemetryData.triggering ? 1 : 0;
        apw = telemetryData.triggering ? telemetryData.activePulseWidthUs : 0;
        xSemaphoreGive(telemetryMutex);
      }
      char resp[224];
      snprintf(resp, sizeof(resp),
        "{\"fw\":\"%s\",\"deviceId\":\"%s\",\"mode\":\"%s\",\"tpnsPat\":%u,"
        "\"emdMs\":%.1f,\"intensityUs\":%d,\"neuroHz\":%d,\"phaseDeg\":%u,"
        "\"adaptSec\":%u,\"adaptMk\":%d,\"adaptOff\":%u}",
        FIRMWARE_VERSION, deviceIdHex, neuromodMode ? "NEURO" : "FES",
        (unsigned)tpnsPattern, tau_emd * 1000.0f, max_pulse_us,
        (int)neuroFreqHz, (unsigned)(fesPhaseDeg % 360),
        (unsigned)adaptIntervalSec, adaptMultiKnob ? 1 : 0, (unsigned)adaptOffSec);
      bleNotify(resp);

      snprintf(resp, sizeof(resp),
        "{\"medUs\":%d,\"radUs\":%d,\"ulnUs\":%d,\"jitter\":%d,\"adapt\":%d,"
        "\"dac\":%d,\"adc\":%d,\"currMa\":%.1f,\"targetHv\":%.1f,"
        "\"senseMv\":%d,\"contactOk\":%d,\"openLeadGuard\":%d}",
        (int)nerveMaxPulseUs[0], (int)nerveMaxPulseUs[1], (int)nerveMaxPulseUs[2],
        jitterEnabled ? 1 : 0, adaptEnabled ? 1 : 0,
        mcp4728Present ? 1 : 0, ads1015Present ? 1 : 0,
        (float)targetCurrentMa, (float)targetHvVolts,
        (int)senseTapMv, contactOk ? 1 : 0, openLeadGuardEnabled ? 1 : 0);
      bleNotify(resp);

      snprintf(resp, sizeof(resp),
        "{\"hz\":%.2f,\"amp\":%.2f,\"locked\":%d,\"trig\":%d,\"pulseUs\":%d,\"hv\":%.1f,"
        "\"armed\":%d,\"fault\":%d,\"standby\":%d,\"paused\":%d,\"suspended\":%d}",
        hz, amp, locked, trig, apw, hv,
        systemArmed ? 1 : 0, systemFault ? 1 : 0, systemStandby ? 1 : 0,
        userPaused ? 1 : 0, userSuspended ? 1 : 0);
      bleNotify(resp);

      snprintf(resp, sizeof(resp),
        "{\"battMv\":%d,\"battPct\":%d,\"chgState\":%d,\"sessionRemSec\":%d,\"ramp\":%d,\"track\":\"%s\",\"prc\":%d,\"adaptPct\":%u,\"adaptRef\":%.2f,\"adaptSt\":%u}",
        (int)currentBattMv, (int)currentBattPct, (int)currentChgState, getSessionRemainingSec(),
        rampEnabled ? 1 : 0, trackerModeName(trackerMode), prcActive ? 1 : 0,
        (unsigned)adaptScalePct, (float)adaptSessionRef, (unsigned)adaptState);
      bleNotify(resp);

      snprintf(resp, sizeof(resp),
        "{\"adaptNw\":%d,\"nw\":[%u,%u,%u],\"adaptHw\":%d,\"actMa\":%.1f,\"actHv\":%.1f}",
        adaptNerveWeight ? 1 : 0,
        (unsigned)nerveWeightPct[0], (unsigned)nerveWeightPct[1], (unsigned)nerveWeightPct[2],
        adaptHwMode ? 1 : 0, (float)activeCurrentMa, (float)activeHvVolts);
      bleNotify(resp);

      if (systemFault) {
        char errCopy[96];
        getFaultReason(errCopy, sizeof(errCopy));
        if (errCopy[0] != '\0') {
          snprintf(resp, sizeof(resp), "{\"err\":\"%s\"}", errCopy);
          bleNotify(resp);
        }
      }
    } else if (!strcasecmp(tok, "HELP")) {
      bleNotify("CMD: MODE,FES|NEURO|TPNS1|TPNS2|TPNS3|TPNS_PHASE|TPNS_CR|TPNS_SR|TPNS_TAPS|TOGGLE; MUX; PAUSE; SUSPEND; RESUME; GET; PING");
      bleNotify("CMD: EMD,10-120; PHASE,0-359; INT,20-500; INT_CH; FREQ,5-20; JITTER; RAMP; TRACK; PRC; CAL; GET_SUM");
      bleNotify("CMD: ADAPT; ADAPT_SEC; ADAPT_MK; ADAPT_NW; ADAPT_HW; ADAPT_FB; CURR; HV; OPENLEAD");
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
volatile uint32_t isrCurrentTick = 0;       // Current 10 us tick inside active period (for ADS1015 alignment)
volatile uint16_t pulseWidthUs = 100;       // Exact pulse width in µs (20..500; sub-tick trim via ROM delay)
const uint32_t interPhaseGapTicks = 40UL / EMS_TICK_US; // 4 ticks = 40 µs inter-phase ground clamp (35 µs when +5 µs trim)
volatile uint32_t periodTicks = FES_PERIOD_TICKS; // 25 ms FES period; updated for 5-20 Hz neuromod mode

void __attribute__((noinline, section(".iram1.onEmsTimer"))) onEmsTimer() {
  portENTER_CRITICAL_ISR(&timerMux);
  static uint32_t tick = 0;
  static uint16_t latchedWholeTicks = 10;   // Whole 10 µs ticks per phase (2..50)
  static uint16_t latchedExtraUs = 0;       // Sub-tick trim in µs (0 or 5 via mask-ROM delay)

  // 1. 30 ms Hardware ISR Watchdog: if vControlTask (100 Hz) stalls for >= 3000 ticks,
  //    immediately cut stimulation in hardware even if FreeRTOS tasks are hung
  bool watchdogExpired = false;
  if (controlWatchdogTicks < WATCHDOG_TIMEOUT_TICKS) {
    controlWatchdogTicks = controlWatchdogTicks + 1;
  } else {
    emsBurstActive = false;
    watchdogExpired = true;
  }

  // 2. Hard Abort Condition: Instantaneous cutoff on fault, disarm, watchdog, NVS write, or IMU recovery
  if (!systemArmed || systemFault || watchdogExpired || nvsSaveInProgress || imuRecoveryInProgress) {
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
      // Latch and hard-clamp exact pulse width in µs once per biphasic cycle
      const uint16_t modeCeil = neuromodMode ? (uint16_t)NEURO_MAX_PULSE_CEILING : (uint16_t)MAX_PULSE_CEILING;
      uint16_t clampedUs = pulseWidthUs;
      if (clampedUs > modeCeil)                    clampedUs = modeCeil;
      if (clampedUs > (uint16_t)MAX_PULSE_CEILING) clampedUs = (uint16_t)MAX_PULSE_CEILING;
      if (clampedUs < (uint16_t)MIN_PULSE_US)      clampedUs = (uint16_t)MIN_PULSE_US;
      latchedWholeTicks = (uint16_t)(clampedUs / EMS_TICK_US);
      latchedExtraUs    = (uint16_t)(clampedUs % EMS_TICK_US);
      pulsePairActive = true;
    }
    tick++;

    const uint32_t posEndTick   = 1 + latchedWholeTicks;
    const uint32_t negStartTick = posEndTick + interPhaseGapTicks;
    const uint32_t negEndTick   = negStartTick + latchedWholeTicks;

    if (tick < posEndTick) {
      // Positive Phase: Leg A High-Side ON (Q4), Leg B Low-Side ON (Q7)
      REG_WRITE(GPIO_OUT_W1TC_REG, MASK_IN_B);
      REG_WRITE(GPIO_OUT_W1TS_REG, MASK_IN_A);
    }
    else if (tick == posEndTick) {
      // Exact sub-tick end trim (symmetric with negative phase for charge balance)
      if (latchedExtraUs > 0) esp_rom_delay_us(latchedExtraUs);
      REG_WRITE(GPIO_OUT_W1TC_REG, MASK_BOTH);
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
    else if (tick == negEndTick) {
      // Exact sub-tick end trim + complete biphasic pair! Clamp both outputs LOW
      if (latchedExtraUs > 0) esp_rom_delay_us(latchedExtraUs);
      REG_WRITE(GPIO_OUT_W1TC_REG, MASK_BOTH);
      pulsePairActive = false;
    }
    else {
      // Refractory period: keep both low-side FETs ON (recharges C10 & bleeds C12)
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
  isrCurrentTick = tick;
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
  setMuxPinsAllOff();
  Serial.println("[PWR] Full HV Suspend active (80V, +12V & PhotoMOS mux OFF; BLE/IMU running).");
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
    resetAdaptScale();
    Serial.println("[PWR] Resumed from HV Suspend.");
    return true;
  }

  if (userPaused) {
    userPaused = false;
    contactOk = true;
    openLeadResetPending = true;
    Serial.println("[CTRL] Resumed from Soft Pause.");
  }
  resetAdaptScale();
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
// OPTIONAL REV D COMPACT / REV E DRIVERS: MCP4728 (0x60) & ADS1015 (0x48)
// Single-Owner Wire Bus: called ONLY from setup() and vControlTask (Core 1)
// ============================================================================
static bool mcp4728WriteChannel(uint8_t ch, uint16_t code) {
  if (!mcp4728Present || ch > 3) return false;
  Wire.beginTransmission(I2C_MCP4728_ADDR);
  Wire.write((uint8_t)(0x40 | (ch << 1)));          // Multi-write single channel, UDAC=0
  Wire.write((uint8_t)((code >> 8) & 0x0F));        // VREF=0 (VDD 3.3V), PD=00, GX=0
  Wire.write((uint8_t)(code & 0xFF));
  return (Wire.endTransmission() == 0);
}

static uint16_t dacCodeAFromMa(float ma) {
  ma = constrain(ma, CURR_MIN_MA, CURR_MAX_MA);
  long code = lroundf((ma / 10.0f) * 4095.0f);
  return (uint16_t)constrain(code, 0L, 4095L);
}

static uint16_t dacCodeBFromHv(float hv) {
  // KCL at HV_FB (1.50V): V_HV = 85.02 - 3.48 * V_DAC_B (R5=522k, R6=10k, R34=150k)
  hv = constrain(hv, HV_TRIM_MIN_V, HV_TRIM_MAX_V);
  float vDacB = constrain((85.02f - hv) / 3.48f, 1.44f, 3.30f);
  long code = lroundf((vDacB / 3.30f) * 4095.0f);
  return (uint16_t)constrain(code, 0L, 4095L);
}

void initMcp4728() {
  Wire.beginTransmission(I2C_MCP4728_ADDR);
  mcp4728Present = (Wire.endTransmission() == 0);
  if (mcp4728Present) {
    activeCurrentMa = targetCurrentMa;
    activeHvVolts = targetHvVolts;
    mcp4728WriteChannel(0, dacCodeAFromMa(activeCurrentMa));
    mcp4728WriteChannel(1, dacCodeBFromHv(activeHvVolts));
    Serial.printf("[DAC] MCP4728 detected at 0x60 (I=%.1f mA, HV=%.1f V)\n",
                  (float)activeCurrentMa, (float)activeHvVolts);
  } else {
    Serial.println("[DAC] No MCP4728 on I2C 0x60 (fixed hardware R9 / 80V rail active).");
  }
}

void syncMcp4728IfDirty() {
  if (!mcp4728Present || !dacDirty || pulsePairActive) return; // Never write DAC mid-pulse
  dacDirty = false; // Clear before I2C write so concurrent Core 0 updates aren't lost
  float ma = activeCurrentMa;
  float hv = activeHvVolts;
  mcp4728WriteChannel(0, dacCodeAFromMa(ma));
  mcp4728WriteChannel(1, dacCodeBFromHv(hv));
}

void initAds1015() {
  Wire.beginTransmission(I2C_ADS1015_ADDR);
  Wire.write((uint8_t)ADS1015_REG_CONFIG);
  if (Wire.endTransmission(false) != 0 ||
      Wire.requestFrom((uint8_t)I2C_ADS1015_ADDR, (uint8_t)2) != 2) {
    ads1015Present = false;
    Serial.println("[ADC] No ADS1015 on I2C 0x48 (open-lead sense disabled).");
    return;
  }
  Wire.read(); Wire.read();

  Wire.beginTransmission(I2C_ADS1015_ADDR);
  Wire.write((uint8_t)ADS1015_REG_CONFIG);
  Wire.write((uint8_t)(ADS1015_CFG_CONT_AIN0 >> 8));
  Wire.write((uint8_t)(ADS1015_CFG_CONT_AIN0 & 0xFF));
  ads1015Present = (Wire.endTransmission() == 0);
  if (ads1015Present) {
    Serial.println("[ADC] ADS1015 detected at 0x48 (AIN0 SENSE_TAP open-lead monitor active).");
  }
}

void pollAds1015(bool pulseAligned, int pulseUs) {
  if (!ads1015Present) return;

  static float senseIdleMv = 0.0f;
  static bool senseIdleInit = false;
  static uint8_t openLeadStreak = 0;

  if (openLeadResetPending) {
    openLeadResetPending = false;
    openLeadStreak = 0;
  }

  Wire.beginTransmission(I2C_ADS1015_ADDR);
  Wire.write((uint8_t)ADS1015_REG_CONVERSION);
  if (Wire.endTransmission(false) != 0) return;
  if (Wire.requestFrom((uint8_t)I2C_ADS1015_ADDR, (uint8_t)2) != 2) return;

  int16_t raw = (int16_t)((Wire.read() << 8) | Wire.read());
  int16_t raw12 = raw >> 4;
  int mv = (int)raw12 * 2; // PGA +/-4.096V -> 2 mV/LSB
  senseTapMv = mv;

  if (!pulseAligned) {
    if (!senseIdleInit) {
      senseIdleMv = (float)mv;
      senseIdleInit = true;
    } else {
      senseIdleMv += 0.05f * ((float)mv - senseIdleMv);
    }
    // Keep contactOk=false latched while paused by open-lead until user resumes
  } else if (pulseUs >= OPEN_LEAD_MIN_PULSE_US) {
    int delta = abs(mv - (int)lroundf(senseIdleMv));
    senseLastDeltaMv = delta;
    sensePulseSampleReady = true;
    if (openLeadGuardEnabled) {
      if (delta < OPEN_LEAD_DELTA_MV) {
        if (openLeadStreak < OPEN_LEAD_STREAK_LIMIT) openLeadStreak++;
        if (openLeadStreak >= OPEN_LEAD_STREAK_LIMIT && contactOk) {
          contactOk = false;
          userPaused = true;
          incPauseCount();
          openLeadNotifyPending = true;
          // #18B: Snap HV headroom back to full target ceiling on open-lead fault
          activeHvVolts = targetHvVolts;
          hvHeadroomResetPending = true;
          if (mcp4728Present) dacDirty = true;
          adaptMetaNotifyPending = true;
          Serial.printf("[ADC] Open-lead detected (sense=%d mV, idle=%.0f mV). Soft Pause enabled.\n",
                        mv, senseIdleMv);
        }
      } else {
        openLeadStreak = 0;
        contactOk = true;
      }
    } else {
      openLeadStreak = 0;
      contactOk = true;
    }
  } else {
    openLeadStreak = 0;
    contactOk = true;
  }
}

// ============================================================================
// CORE 0 (PRIORITY 3): DEDICATED 5 MS HIGH-VOLTAGE & WATCHDOG SAFETY TASK
// ============================================================================
void vSafetyTask(void *pvParameters) {
  TickType_t xLastWakeTime = xTaskGetTickCount();
  const TickType_t xSafetyPeriod = pdMS_TO_TICKS(5);
  uint8_t ovDebounceCount = 0;
  uint16_t imuRecovTicks = 0;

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
        if (imuRecoveryInProgress && imuRecovTicks < 400) {
          // Bounded <= 2.0 s window while Core 1 re-initializes BMI270 with MASK_BOTH clamped LOW
          imuRecovTicks++;
        } else {
          setFaultReason("WATCHDOG_TIMEOUT (>30ms)");
          emergencyShutdown();
          Serial.println("[FAULT] Core 1 Control Task Watchdog Timeout (>30ms)! Shutdown latched.");
        }
      } else {
        ovDebounceCount = 0;
        if (!imuRecoveryInProgress) imuRecovTicks = 0;
      }
    }

    vTaskDelayUntil(&xLastWakeTime, xSafetyPeriod);
  }
}

// ============================================================================
// CORE 1 I2C BUS-CLEAR & BMI270 RECOVERY HELPER (Single-Owner Wire Task)
// ============================================================================
static bool recoverImuI2cBus() {
  // 1. Stop new stimulation and let any in-flight biphasic pulse pair finish cleanly
  portENTER_CRITICAL(&timerMux);
  emsBurstActive = false;
  controlWatchdogTicks = 0;
  portEXIT_CRITICAL(&timerMux);

  for (int i = 0; i < 30 && pulsePairActive; i++) {
    delayMicroseconds(100);
    portENTER_CRITICAL(&timerMux);
    controlWatchdogTicks = 0;
    portEXIT_CRITICAL(&timerMux);
  }

  portENTER_CRITICAL(&timerMux);
  imuRecoveryInProgress = true;
  emsBurstActive = false;
  controlWatchdogTicks = 0;
  REG_WRITE(GPIO_OUT_W1TC_REG, MASK_BOTH);
  portEXIT_CRITICAL(&timerMux);

  // 2. Bit-bang 9 SCL clock pulses + STOP condition to release a stuck I2C slave (SDA held LOW)
  Wire.end();
  pinMode(I2C_SDA_PIN, INPUT_PULLUP);
  pinMode(I2C_SCL_PIN, OUTPUT);
  for (int i = 0; i < 9; i++) {
    digitalWrite(I2C_SCL_PIN, LOW);
    delayMicroseconds(5);
    digitalWrite(I2C_SCL_PIN, HIGH);
    delayMicroseconds(5);
  }
  pinMode(I2C_SDA_PIN, OUTPUT);
  digitalWrite(I2C_SDA_PIN, LOW);
  delayMicroseconds(5);
  digitalWrite(I2C_SCL_PIN, HIGH);
  delayMicroseconds(5);
  pinMode(I2C_SDA_PIN, INPUT_PULLUP);
  delayMicroseconds(5);
  pinMode(I2C_SCL_PIN, INPUT_PULLUP);

  // 3. Re-initialize Wire at 100 kHz and re-initialize BMI270 (trying active address, then alternate)
  Wire.begin(I2C_SDA_PIN, I2C_SCL_PIN);
  Wire.setClock(100000);
  Wire.setTimeOut(10);

  bool ok = (imu.beginI2C(imuI2cAddr) == BMI2_OK);
  if (!ok) {
    uint8_t altAddr = (imuI2cAddr == BMI2_I2C_PRIM_ADDR) ? BMI2_I2C_SEC_ADDR : BMI2_I2C_PRIM_ADDR;
    ok = (imu.beginI2C(altAddr) == BMI2_OK);
    if (ok) {
      imuI2cAddr = altAddr;
    }
  }
  if (ok) {
    if (ads1015Present) initAds1015();
    if (mcp4728Present) dacDirty = true;
  }

  // 4. Exit recovery and refresh watchdog
  portENTER_CRITICAL(&timerMux);
  controlWatchdogTicks = 0;
  imuRecoveryInProgress = false;
  portEXIT_CRITICAL(&timerMux);
  return ok;
}

// ============================================================================
// CORE 1 (PRIORITY 2): REAL-TIME DSP & SPLL TASK
// ============================================================================
void vControlTask(void *pvParameters) {
  TickType_t xLastWakeTime = xTaskGetTickCount();
  const TickType_t xFrequency = pdMS_TO_TICKS(10);

  // Per-axis gravity removal & 3.5-12 Hz bandpass (f0=6.5 Hz, BW=8.5 Hz @ 100 Hz)
  // Channels 0..2 = linear accel (m/s^2), channels 3..5 = scaled gyro (rad/deg equiv)
  bool gravInit = false;
  float grav[3] = {0.0f, 0.0f, 1.0f};
  float bp_w1[6] = {0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f};
  float bp_w2[6] = {0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f};
  float rmsSq[6] = {0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f};
  int domAxis = 2;

  // BMFLC incremental complex oscillator bank (3.5..11.5 Hz @ 0.5 Hz, zero per-tick sin/cos)
  static float bmCos[BMFLC_BINS], bmSin[BMFLC_BINS];
  static float bmDCos[BMFLC_BINS], bmDSin[BMFLC_BINS];
  static float bmA[BMFLC_BINS], bmB[BMFLC_BINS];
  static float bmFreq[BMFLC_BINS];
  static uint16_t bmRenormCnt = 0;
  for (int k = 0; k < BMFLC_BINS; k++) {
    bmFreq[k] = BMFLC_FREQ_START_HZ + k * BMFLC_FREQ_STEP_HZ;
    float dRad = (2.0f * PI * bmFreq[k]) / FS;
    bmDCos[k] = cosf(dRad);
    bmDSin[k] = sinf(dRad);
    bmCos[k] = 1.0f;
    bmSin[k] = 0.0f;
    bmA[k] = 0.0f;
    bmB[k] = 0.0f;
  }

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
  uint8_t adcIdlePollCounter = 0;
  uint8_t imuFailStreak = 0;
  uint16_t imuFrozenStreak = 0;
  float lastRaw6[6] = {0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f};
  bool hasLastRaw6 = false;
  unsigned long lastImuRecoveryMs = 0;

  for (;;) {
    bool sampleFinite = true;
    bool skipWireThisTick = (nvsSaveRequested || nvsSaveInProgress);
    if (!skipWireThisTick) {
      wireBusy = true;
      int8_t imuErr = imu.getSensorData();
      syncMcp4728IfDirty();
      if (++battPollCounter >= 200) { // Poll optional MAX17048 every 2.0 s on same Wire task
        battPollCounter = 0;
        pollMax17048();
      }
      wireBusy = false;

      float curRaw6[6] = {
        imu.data.accelX, imu.data.accelY, imu.data.accelZ,
        imu.data.gyroX, imu.data.gyroY, imu.data.gyroZ
      };
      sampleFinite = isfinite(curRaw6[0]) && isfinite(curRaw6[1]) && isfinite(curRaw6[2]) &&
                     isfinite(curRaw6[3]) && isfinite(curRaw6[4]) && isfinite(curRaw6[5]);
      if (imuErr != BMI2_OK || !sampleFinite) {
        if (imuFailStreak < 255) imuFailStreak++;
      } else {
        imuFailStreak = 0;
        if (hasLastRaw6 && memcmp(curRaw6, lastRaw6, sizeof(lastRaw6)) == 0) {
          if (imuFrozenStreak < 1000) imuFrozenStreak++;
        } else {
          imuFrozenStreak = 0;
          memcpy(lastRaw6, curRaw6, sizeof(lastRaw6));
          hasLastRaw6 = true;
        }
      }

      unsigned long nowRecMs = millis();
      if ((imuFailStreak >= 5 || imuFrozenStreak >= 150) &&
          !nvsSaveRequested && !nvsSaveInProgress &&
          (nowRecMs - lastImuRecoveryMs >= 3000UL)) {
        lastImuRecoveryMs = nowRecMs;
        Serial.printf("[IMU] Sensor stalled (fail=%u, frozen=%u) — recovering I2C bus...\n",
                      (unsigned)imuFailStreak, (unsigned)imuFrozenStreak);
        wireBusy = true;
        bool recOk = recoverImuI2cBus();
        wireBusy = false;
        xLastWakeTime = xTaskGetTickCount();
        imuFailStreak = 0;
        imuFrozenStreak = 0;
        if (recOk) {
          gravInit = false;
          memset(bp_w1, 0, sizeof(bp_w1));
          memset(bp_w2, 0, sizeof(bp_w2));
          memset(rmsSq, 0, sizeof(rmsSq));
          hasLastRaw6 = false;
          Serial.println("[IMU] I2C bus recovered & BMI270 re-initialized.");
        } else {
          Serial.println("[IMU] Recovery failed; will retry in 3 s.");
        }
        continue;
      }
    }

    float rawG[3];
    float rawGyro[3];
    if (sampleFinite) {
      rawG[0] = imu.data.accelX; rawG[1] = imu.data.accelY; rawG[2] = imu.data.accelZ;
      rawGyro[0] = imu.data.gyroX; rawGyro[1] = imu.data.gyroY; rawGyro[2] = imu.data.gyroZ;
    } else {
      rawG[0] = grav[0]; rawG[1] = grav[1]; rawG[2] = grav[2];
      rawGyro[0] = 0.0f; rawGyro[1] = 0.0f; rawGyro[2] = 0.0f;
    }
    float gyroMag = sqrtf(sq(rawGyro[0]) + sq(rawGyro[1]) + sq(rawGyro[2]));
    if (!gravInit) {
      grav[0] = rawG[0]; grav[1] = rawG[1]; grav[2] = rawG[2];
      gravInit = true;
    }

    // Apply post-calibration frequency seed once
    if (calSeedHzPending > 0.0f) {
      float seedHz = constrain((float)calSeedHzPending, F_MIN, F_MAX);
      integrator = 2.0f * PI * seedHz;
      omega = integrator;
      calSeedHzPending = 0.0f;
    }

    // 10 s postural-hold Goertzel DFT calibration (3 axes, 4..12 Hz, 0.25 Hz step)
    static float gS1[3][CAL_NUM_BINS];
    static float gS2[3][CAL_NUM_BINS];
    static float gCoeff[CAL_NUM_BINS];
    static bool gCoeffInit = false;
    if (!gCoeffInit) {
      for (int k = 0; k < CAL_NUM_BINS; k++) {
        float fk = CAL_FREQ_START_HZ + k * CAL_FREQ_STEP_HZ;
        gCoeff[k] = 2.0f * cosf((2.0f * PI * fk) / FS);
      }
      gCoeffInit = true;
    }
    if (calActive) {
      uint16_t cnt = calSampleCount;
      if (cnt == 0) {
        memset(gS1, 0, sizeof(gS1));
        memset(gS2, 0, sizeof(gS2));
      }
      for (int ax = 0; ax < 3; ax++) {
        float sample = (rawG[ax] - grav[ax]) * 9.81f;
        for (int k = 0; k < CAL_NUM_BINS; k++) {
          float s0 = sample + gCoeff[k] * gS1[ax][k] - gS2[ax][k];
          gS2[ax][k] = gS1[ax][k];
          gS1[ax][k] = s0;
        }
      }
      cnt++;
      calSampleCount = cnt;
      if (cnt >= CAL_TOTAL_SAMPLES) {
        float bestTfd = -1.0f;
        float bestHz = 6.0f;
        for (int k = 0; k < CAL_NUM_BINS; k++) {
          float tfd = 0.0f;
          for (int ax = 0; ax < 3; ax++) {
            float pwr = gS1[ax][k]*gS1[ax][k] + gS2[ax][k]*gS2[ax][k] - gCoeff[k]*gS1[ax][k]*gS2[ax][k];
            if (pwr < 0.0f) pwr = 0.0f;
            tfd += sqrtf(pwr) / (CAL_TOTAL_SAMPLES * 0.5f);
          }
          if (tfd > bestTfd) {
            bestTfd = tfd;
            bestHz = CAL_FREQ_START_HZ + k * CAL_FREQ_STEP_HZ;
          }
        }
        calPeakHz = bestHz;
        calBaselinePower = fmaxf(bestTfd, 0.25f);
        adaptCalRefRefresh = true;
        calSeedHzPending = bestHz;
        neuroFreqHz = (uint8_t)constrain((int)(bestHz + 0.5f), NEURO_FREQ_MIN_HZ, NEURO_FREQ_MAX_HZ);
        markPendingSave();
        calActive = false;
        calDoneNotifyPending = true;
        Serial.printf("[CAL] Peak=%.2f Hz, TFD=%.2f, neuroHz=%d\n", bestHz, bestTfd, (int)neuroFreqHz);
      }
    }

    float bpOut[6];
    float linTotalSq = 0.0f;
    for (int ax = 0; ax < 3; ax++) {
      grav[ax] = (0.97f * grav[ax]) + (0.03f * rawG[ax]);
      float linAccel = (rawG[ax] - grav[ax]) * 9.81f;
      linTotalSq += linAccel * linAccel;
      float w = linAccel - (a1 * bp_w1[ax]) - (a2 * bp_w2[ax]);
      bpOut[ax] = (b0 * w) + (b1 * bp_w1[ax]) + (b2 * bp_w2[ax]);
      bp_w2[ax] = bp_w1[ax];
      bp_w1[ax] = w;
      rmsSq[ax] = (0.92f * rmsSq[ax]) + (0.08f * (bpOut[ax] * bpOut[ax]));
    }
    for (int ax = 0; ax < 3; ax++) {
      int ch = ax + 3;
      float gSig = rawGyro[ax] * GYRO_TO_ACCEL_EQUIV;
      float w = gSig - (a1 * bp_w1[ch]) - (a2 * bp_w2[ch]);
      bpOut[ch] = (b0 * w) + (b1 * bp_w1[ch]) + (b2 * bp_w2[ch]);
      bp_w2[ch] = bp_w1[ch];
      bp_w1[ch] = w;
      rmsSq[ch] = (0.92f * rmsSq[ch]) + (0.08f * (bpOut[ch] * bpOut[ch]));
    }

    // Select dominant tremor axis with 25% hysteresis (accel-only for SPLL, 6-axis for GYRO/BMFLC)
    uint8_t trackSnap = trackerMode;
    int maxAxes = (trackSnap >= 1) ? 6 : 3;
    if (domAxis >= maxAxes) domAxis = 2;
    for (int ax = 0; ax < maxAxes; ax++) {
      if (ax != domAxis && rmsSq[ax] > (rmsSq[domAxis] * 1.25f + 0.01f)) {
        domAxis = ax;
      }
    }

    float x = bpOut[domAxis];
    float tremorAmp = sqrtf(2.0f * rmsSq[domAxis]);
    float accelBandPwr = rmsSq[0] + rmsSq[1] + rmsSq[2];
    float gyroBandPwr  = rmsSq[3] + rmsSq[4] + rmsSq[5];
    float bandPwr = (trackSnap >= 1) ? fmaxf(accelBandPwr, gyroBandPwr) : accelBandPwr;
    bool isMotionArtifact = (linTotalSq > 9.0f) && (linTotalSq > 16.0f * (accelBandPwr + 0.25f));
    currentBandPower = bandPwr;
    float denom = fmaxf(tremorAmp, 0.5f);

    // Update BMFLC bank continuously when trackerMode == 2 (near-zero lag multi-tone tracker)
    float bmflcTheta = theta;
    float bmflcHz = integrator / (2.0f * PI);
    bool bmflcLocked = false;
    float bmflcPurity = 0.0f;
    if (trackSnap == 2) {
      float yHat = 0.0f, yQuad = 0.0f;
      bmRenormCnt++;
      bool doRenorm = (bmRenormCnt >= 100);
      if (doRenorm) bmRenormCnt = 0;
      for (int k = 0; k < BMFLC_BINS; k++) {
        float c = bmCos[k], s = bmSin[k];
        float nc = c * bmDCos[k] - s * bmDSin[k];
        float ns = s * bmDCos[k] + c * bmDSin[k];
        if (doRenorm) {
          float inv = 1.0f / fmaxf(sqrtf(nc * nc + ns * ns), 1e-6f);
          nc *= inv;
          ns *= inv;
        }
        bmCos[k] = nc;
        bmSin[k] = ns;
        yHat  += bmA[k] * nc + bmB[k] * ns;
        yQuad += -bmA[k] * ns + bmB[k] * nc;
      }
      float err = constrain(x - yHat, -3.0f, 3.0f);
      float sumW = 0.0f, sumWF = 0.0f;
      float bmBinW[BMFLC_BINS];
      for (int k = 0; k < BMFLC_BINS; k++) {
        bmA[k] = BMFLC_LEAK * bmA[k] + BMFLC_MU * err * bmCos[k];
        bmB[k] = BMFLC_LEAK * bmB[k] + BMFLC_MU * err * bmSin[k];
        float wSq = bmA[k] * bmA[k] + bmB[k] * bmB[k];
        bmBinW[k] = wSq;
        sumW += wSq;
        sumWF += wSq * bmFreq[k];
      }
      if (sumW > 1e-4f) {
        bmflcHz = constrain(sumWF / sumW, F_MIN, F_MAX);
        float maxPairW = 0.0f;
        for (int k = 0; k < BMFLC_BINS - 1; k++) {
          float pairW = bmBinW[k] + bmBinW[k + 1];
          if (pairW > maxPairW) maxPairW = pairW;
        }
        bmflcPurity = constrain((maxPairW / sumW - 0.15f) / 0.50f, 0.0f, 1.0f);
      }
      bmflcTheta = atan2f(yHat, yQuad);
      if (bmflcTheta < 0.0f) bmflcTheta += 2.0f * PI;
      bmflcLocked = (tremorAmp > TREMOR_THRESHOLD) && (sumW > 0.04f) && ((yHat * yHat + yQuad * yQuad) > 0.04f);
    }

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
    float spllPurity = (fabsf(quadErrLpf) < 0.35f) ? constrain(inPhaseLpf / 0.45f, 0.0f, 1.0f) : 0.0f;
    float spectralPurity = (trackSnap == 2) ? bmflcPurity : spllPurity;

    integrator += (KI * phaseError) * (1.0f / FS);
    integrator = constrain(integrator, W_MIN, W_MAX);
    omega = integrator + (KP * phaseError);
    omega = constrain(omega, W_MIN, W_MAX);

    theta += omega * (1.0f / FS);
    while (theta >= 2.0f * PI) theta -= 2.0f * PI;
    while (theta < 0.0f)       theta += 2.0f * PI;

    // Select active phase/frequency/lock source (SPLL/GYRO vs BMFLC)
    float activeTheta = (trackSnap == 2) ? bmflcTheta : theta;
    float activeOmega = (trackSnap == 2) ? (2.0f * PI * bmflcHz) : omega;
    float activeHz    = (trackSnap == 2) ? bmflcHz : (integrator / (2.0f * PI));

    // Programmable phase target (default 270 deg = 3*PI/2 antagonist counter-phase)
    // advanced by electromechanical delay (tau_emd)
    float phaseAdvance = activeOmega * tau_emd;
    float basePhaseRad = ((float)(fesPhaseDeg % 360)) * (PI / 180.0f);
    float targetTheta = basePhaseRad - phaseAdvance;
    while (targetTheta >= 2.0f * PI) targetTheta -= 2.0f * PI;
    while (targetTheta < 0.0f)       targetTheta += 2.0f * PI;

    float diff = activeTheta - targetTheta;
    while (diff > PI)  diff -= 2.0f * PI;
    while (diff < -PI) diff += 2.0f * PI;

    // Anti-phase target (+180 deg) for tremor-phase-gated TPNS MED/RAD alternation
    float targetThetaAlt = targetTheta + PI;
    if (targetThetaAlt >= 2.0f * PI) targetThetaAlt -= 2.0f * PI;
    float diffAlt = activeTheta - targetThetaAlt;
    while (diffAlt > PI)  diffAlt -= 2.0f * PI;
    while (diffAlt < -PI) diffAlt += 2.0f * PI;

    bool isLocked = (trackSnap == 2)
      ? bmflcLocked
      : ((tremorAmp > TREMOR_THRESHOLD) && (inPhaseLpf > 0.25f) && (fabsf(quadErrLpf) < 0.25f));

    // Standby-until-lock state machine & non-resetting 15-minute session timer:
    // Manual pause/suspend freezes sessionRemainingMs. It only resets to 15:00
    // when resumed AFTER reaching 0.
    bool suppressed = (!systemArmed || systemFault || userPaused || userSuspended);
    bool timerHold = suppressed || calActive;
    if (timerHold) {
      sessionTickRunning = false;
      if (suppressed) {
        inStandby = true;
        lockConfirmCount = 0;
        unlockReturnCount = 0;
      }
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
    uint8_t patSnap = tpnsPattern;
    bool pausedSnap = userPaused;
    bool suspendedSnap = userSuspended;
    bool effectiveStandby = (modeSnap && patSnap != 4) ? suppressed : (suppressed || inStandby);
    systemStandby = effectiveStandby;

    // Automated Phase-Response Curve (PRC) sweep: steps 0..315 deg in 45 deg increments (4 s/step)
    static uint8_t prcIdx = 0;
    static uint16_t prcSampleInStep = 0;
    static float prcPwrAccum = 0.0f;
    static uint16_t prcPwrCnt = 0;
    static float prcBestLocal = 1e9f;
    static float prcWorstLocal = -1.0f;
    static uint16_t prcBestDegLocal = 270;
    static uint16_t prcWorstDegLocal = 0;
    if (prcActive) {
      if (suppressed || calActive || (modeSnap && patSnap != 4)) {
        prcActive = false;
        fesPhaseDeg = prcSavedPhaseDeg;
      } else {
        if (prcResetPending) {
          prcResetPending = false;
          prcIdx = 0;
          prcSampleInStep = 0;
          prcPwrAccum = 0.0f;
          prcPwrCnt = 0;
          prcBestLocal = 1e9f;
          prcWorstLocal = -1.0f;
          prcBestDegLocal = prcSavedPhaseDeg;
          prcWorstDegLocal = 0;
          fesPhaseDeg = 0;
        }
        if (prcSampleInStep >= PRC_SETTLE_SAMPLES) {
          prcPwrAccum += bandPwr;
          prcPwrCnt++;
        }
        prcSampleInStep++;
        if (prcSampleInStep >= PRC_SETTLE_SAMPLES + PRC_EVAL_SAMPLES) {
          float avg = (prcPwrCnt > 0) ? (prcPwrAccum / (float)prcPwrCnt) : bandPwr;
          uint16_t deg = (uint16_t)(prcIdx * 45);
          if (avg < prcBestLocal) { prcBestLocal = avg; prcBestDegLocal = deg; }
          if (avg > prcWorstLocal) { prcWorstLocal = avg; prcWorstDegLocal = deg; }
          prcIdx++;
          prcSampleInStep = 0;
          prcPwrAccum = 0.0f;
          prcPwrCnt = 0;
          if (prcIdx >= PRC_NUM_ANGLES) {
            prcBestDeg = prcBestDegLocal;
            prcBestPwr = prcBestLocal;
            prcWorstDeg = prcWorstDegLocal;
            prcWorstPwr = prcWorstLocal;
            fesPhaseDeg = prcBestDegLocal;
            markPendingSave();
            prcActive = false;
            prcDoneNotifyPending = true;
            Serial.printf("[PRC] Best=%u deg (pwr=%.2f), Worst=%u deg (pwr=%.2f)\n",
                          (unsigned)prcBestDegLocal, prcBestLocal, (unsigned)prcWorstDegLocal, prcWorstLocal);
          } else {
            fesPhaseDeg = (uint16_t)(prcIdx * 45);
          }
        }
      }
    }

    // TPNS pattern state (hoisted above ADAPT v2.0 so crCycleIdx is visible to OFF-window gate)
    static uint8_t tpnsStep = 0;
    static uint8_t crOrder[3] = {1, 2, 3};
    static uint8_t crCycleIdx = 0;
    static uint8_t crLastCh = 0;
    static uint16_t tapsTick = 0;
    static uint8_t tapsSide = 0;
    if (tpnsStepResetPending) {
      tpnsStepResetPending = false;
      tpnsStep = 0;
      crCycleIdx = 0;
      crLastCh = 0;
      tapsTick = 0;
      tapsSide = 0;
    }

    // Session statistics + ADAPT v2.0 + #17 multi-knob closed-loop controller
    static uint16_t secSampleCnt = 0;
    static float    adaptShortEma = 0.0f;
    static float    adaptFastEma = 0.0f;
    static float    adaptSlowAccum = 0.0f;
    static uint32_t adaptSlowCnt = 0;
    static uint16_t adaptAttackCnt = 0;
    static bool     adaptEvalActive = false;
    static float    adaptEvalAccum = 0.0f;
    static uint16_t adaptEvalCnt = 0;
    static float    adaptPrevStepPwr = 0.0f;
    static uint16_t adaptHoldRemaining = 0;
    static uint16_t adaptBackoffRemaining = 0;
    static bool     adaptBaseDone = false;
    static uint16_t adaptBaseSamples = 0;
    static float    adaptBaseSum = 0.0f;
    // #17 Multi-knob state (owned exclusively by Core 1)
    static uint32_t adaptActiveTicks = 0;
    static float    adaptMinQuietEma = 999.0f;
    static uint16_t adaptHabCooldown = 0;
    static int8_t   adaptFreqNudgeDir = 1;
    static uint8_t  microPrcStage = 0;       // 0=idle, 1=probe +15 deg, 2=probe -15 deg
    static uint16_t microPrcCooldown = 3000; // 30 s between probes
    static uint16_t microPrcSample = 0;
    static uint16_t microPrcSavedDeg = 270;
    static float    microPrcBasePwr = 0.0f;
    static float    microPrcPlusPwr = 0.0f;
    static float    microPrcAccum = 0.0f;
    static uint16_t microPrcCnt = 0;
    static float    tapsLiveHz = 5.0f;
    // #14 Per-nerve response weighting state (Core 1 exclusive)
    static int8_t   nwLastBurstIdx = -1;
    static float    nwWinSum = 0.0f;
    static uint16_t nwWinCnt = 0;
    static float    nwPostEma[3] = {0.0f, 0.0f, 0.0f};
    static bool     nwEmaInit[3] = {false, false, false};
    static uint8_t  nwObsCnt[3] = {0, 0, 0};
    static uint8_t  nwLastPat = 0;
    // #18B Dynamic HV headroom tracking state (Core 1 exclusive)
    static float    senseDeltaPeakMv = 60.0f;
    static float    senseDeltaEmaMv = 0.0f;
    static uint16_t hvTrackSamples = 0;
    float lastCleanPwr = 0.0f;

    bool microAllowed = (!suppressed && !calActive && !prcActive &&
                         adaptEnabled && adaptMultiKnob &&
                         (!modeSnap || patSnap == 4));
    if (!microAllowed && microPrcStage != 0) {
      fesPhaseDeg = microPrcSavedDeg;
      microPrcStage = 0;
      microPrcCooldown = 3000;
    }

    if (!suppressed && !calActive) {
      portENTER_CRITICAL(&statsMux);
      if (++secSampleCnt >= 100) {
        secSampleCnt = 0;
        sessActiveSec++;
      }
      sessPowerSum += bandPwr;
      sessPowerSamples++;
      if (bandPwr > sessPeakPower) sessPeakPower = bandPwr;
      portEXIT_CRITICAL(&statsMux);

      if (adaptResetPending || !adaptEnabled) {
        adaptResetPending = false;
        adaptShortEma = 0.0f;
        adaptFastEma = 0.0f;
        adaptSlowAccum = 0.0f;
        adaptSlowCnt = 0;
        adaptAttackCnt = 0;
        adaptEvalActive = false;
        adaptEvalAccum = 0.0f;
        adaptEvalCnt = 0;
        adaptPrevStepPwr = 0.0f;
        adaptHoldRemaining = 0;
        adaptBackoffRemaining = 0;
        adaptBaseDone = false;
        adaptBaseSamples = 0;
        adaptBaseSum = 0.0f;
        adaptSessionRef = fmaxf((float)calBaselinePower, 0.35f);
        adaptScalePct = 100;
        adaptOffSec = 2;
        adaptState = 0;
        adaptActiveTicks = 0;
        adaptMinQuietEma = 999.0f;
        adaptHabCooldown = 0;
        adaptFreqNudgeDir = 1;
        tapsLiveHz = constrain((float)calPeakHz, 3.5f, 6.25f);
        nwLastBurstIdx = -1;
        nwWinSum = 0.0f;
        nwWinCnt = 0;
        for (int i = 0; i < 3; i++) {
          nwPostEma[i] = 0.0f;
          nwEmaInit[i] = false;
          nwObsCnt[i] = 0;
          nerveWeightPct[i] = 100;
        }
        nwLastPat = patSnap;
        hvHeadroomResetPending = true;
        if (microPrcStage != 0) {
          fesPhaseDeg = microPrcSavedDeg;
          microPrcStage = 0;
        }
        microPrcCooldown = 3000;
      }

      if (adaptEnabled) {
        if (adaptNerveWeight == 0 || !modeSnap || (patSnap != 2 && patSnap != 3 && patSnap != 5) || patSnap != nwLastPat) {
          nwLastBurstIdx = -1;
          nwWinSum = 0.0f;
          nwWinCnt = 0;
          for (int i = 0; i < 3; i++) {
            nwPostEma[i] = 0.0f;
            nwEmaInit[i] = false;
            nwObsCnt[i] = 0;
            nerveWeightPct[i] = 100;
          }
          nwLastPat = patSnap;
        }
        if (adaptCalRefRefresh) {
          adaptCalRefRefresh = false;
          adaptSessionRef = constrain((float)calBaselinePower, 0.25f, 8.0f);
          tapsLiveHz = constrain((float)calPeakHz, 3.5f, 6.25f);
          adaptBaseDone = true;
        }

        // #19: Apply immediate Core 0 user feedback (STRONG/WEAK)
        int8_t fb = adaptFeedbackPending;
        if (fb != 0) {
          adaptFeedbackPending = 0;
          adaptEvalActive = false;
          adaptEvalAccum = 0.0f;
          adaptEvalCnt = 0;
          adaptSlowAccum = 0.0f;
          adaptSlowCnt = 0;
          if (fb < 0) {
            adaptBackoffRemaining = 2000;
            adaptHoldRemaining = 0;
            adaptState = 4;
          } else {
            adaptBackoffRemaining = 0;
            adaptHoldRemaining = 0;
            adaptOffSec = 2;
            adaptState = 1;
          }
        }

        // #17 Lever 4: Live TAPS Alt tremor-rate tracking (~15 s slow blend)
        if (adaptMultiKnob && isLocked && activeHz >= 3.5f && activeHz <= 6.25f) {
          tapsLiveHz = (0.99933f * tapsLiveHz) + (0.00067f * activeHz);
        }

        // #14: Sample strictly in quiet OFF windows during rhythmic modes to avoid twitch artifact
        bool hasRhythmicOffWin = (modeSnap && (patSnap == 0 || patSnap == 2 || patSnap == 3 || patSnap == 5));
        bool adaptSampleAllowed = !isMotionArtifact && (
          !hasRhythmicOffWin ||
          (patSnap == 5 && crCycleIdx >= 3) ||
          (neuroScheduleSample >= (NEURO_ON_SAMPLES + 25))
        );

        // #15: Outlier cap (<= 4x ref) + narrowband spectral purity weighting
        float curRefBase = fmaxf((float)adaptSessionRef, 0.25f);
        lastCleanPwr = fminf(bandPwr, 4.0f * curRefBase) * (0.25f + 0.75f * spectralPurity);

        if (adaptSampleAllowed) {
          float curRef = curRefBase;
          float cleanPwr = lastCleanPwr;

          if (!adaptBaseDone) {
            // #16: Auto session-start baseline (blended 65% live / 35% saved cal_base)
            adaptBaseSum += cleanPwr;
            if (++adaptBaseSamples >= ADAPT_BASE_SAMPLES) {
              float initPwr = adaptBaseSum / (float)adaptBaseSamples;
              float blended = 0.65f * initPwr + 0.35f * fmaxf((float)calBaselinePower, 0.35f);
              adaptSessionRef = constrain(blended, 0.25f, 8.0f);
              adaptShortEma = initPwr;
              adaptFastEma = initPwr;
              adaptBaseDone = true;
              adaptState = 5;
              Serial.printf("[ADAPT] Session baseline=%.2f (init=%.2f, cal=%.2f)\n",
                            (float)adaptSessionRef, initPwr, (float)calBaselinePower);
            }
          } else {
            adaptActiveTicks++;
            if (adaptHabCooldown > 0) adaptHabCooldown--;

            // Upward-only slow baseline drift so suppression is never normalized away
            if (adaptFastEma > 1.6f * curRef) {
              float nextRef = curRef + 0.0002f * (0.85f * adaptFastEma - curRef);
              adaptSessionRef = fminf(8.0f, nextRef);
              curRef = adaptSessionRef;
            }

            // #13: Fast-attack (1 s short EMA + ~3 s fast EMA) + slow-decay accumulator
            adaptShortEma = (0.99f * adaptShortEma) + (0.01f * cleanPwr);
            adaptFastEma  = (0.9967f * adaptFastEma) + (0.0033f * cleanPwr);
            adaptSlowAccum += cleanPwr;
            adaptSlowCnt++;

            if (adaptFastEma < adaptMinQuietEma && adaptFastEma < 0.65f * curRef) {
              adaptMinQuietEma = adaptFastEma;
            }

            // #17 Lever 2: Habituation countermeasure (auto JITTER / +/-1 Hz FREQ nudge)
            if (adaptMultiKnob && hasRhythmicOffWin &&
                adaptActiveTicks >= 18000UL && adaptHabCooldown == 0 &&
                adaptMinQuietEma < 0.65f * curRef &&
                adaptFastEma > 1.45f * adaptMinQuietEma &&
                adaptFastEma > 0.75f * curRef &&
                adaptScalePct >= 80) {
              if (!jitterEnabled) {
                jitterEnabled = 1;
                Serial.println("[ADAPT-MK] Habituation detected — JITTER auto-enabled.");
              } else {
                int nextHz = (int)neuroFreqHz + (int)adaptFreqNudgeDir;
                if (nextHz > 14) { adaptFreqNudgeDir = -1; nextHz = (int)neuroFreqHz - 1; }
                else if (nextHz < 8) { adaptFreqNudgeDir = 1; nextHz = (int)neuroFreqHz + 1; }
                neuroFreqHz = (uint8_t)constrain(nextHz, 8, 14);
                Serial.printf("[ADAPT-MK] Habituation detected — FREQ nudged to %u Hz.\n", (unsigned)neuroFreqHz);
              }
              adaptHabCooldown = 12000; // 120 s cooldown
              adaptMinQuietEma = adaptFastEma;
            }

            // #17 Lever 3: Live micro-phase tracking (+/-15 deg dither in FES / Phase Alt)
            if (microAllowed && isLocked) {
              if (microPrcStage == 0) {
                if (microPrcCooldown > 0) {
                  microPrcCooldown--;
                } else if (adaptFastEma > 0.60f * curRef) {
                  microPrcSavedDeg = fesPhaseDeg;
                  microPrcBasePwr = adaptFastEma;
                  microPrcStage = 1;
                  microPrcSample = 0;
                  microPrcAccum = 0.0f;
                  microPrcCnt = 0;
                  fesPhaseDeg = (uint16_t)((microPrcSavedDeg + 15) % 360);
                }
              } else {
                if (microPrcSample >= 50) {
                  microPrcAccum += cleanPwr;
                  microPrcCnt++;
                }
                if (++microPrcSample >= 400) {
                  float avgPwr = (microPrcCnt > 0) ? (microPrcAccum / (float)microPrcCnt) : cleanPwr;
                  if (microPrcStage == 1) {
                    microPrcPlusPwr = avgPwr;
                    microPrcStage = 2;
                    microPrcSample = 0;
                    microPrcAccum = 0.0f;
                    microPrcCnt = 0;
                    fesPhaseDeg = (uint16_t)((microPrcSavedDeg + 345) % 360);
                  } else {
                    float minusPwr = avgPwr;
                    float bestPwr = microPrcBasePwr;
                    uint16_t bestDeg = microPrcSavedDeg;
                    if (microPrcPlusPwr < bestPwr * 0.90f && microPrcPlusPwr <= minusPwr) {
                      bestPwr = microPrcPlusPwr;
                      bestDeg = (uint16_t)((microPrcSavedDeg + 15) % 360);
                    } else if (minusPwr < bestPwr * 0.90f) {
                      bestPwr = minusPwr;
                      bestDeg = (uint16_t)((microPrcSavedDeg + 345) % 360);
                    }
                    fesPhaseDeg = bestDeg;
                    if (bestDeg != microPrcSavedDeg) {
                      Serial.printf("[ADAPT-MK] Micro-PRC phase %u -> %u deg (pwr %.2f -> %.2f)\n",
                                    (unsigned)microPrcSavedDeg, (unsigned)bestDeg, microPrcBasePwr, bestPwr);
                    }
                    microPrcStage = 0;
                    microPrcCooldown = 3000;
                  }
                }
              }
            }

            // #14: Post-step delta-Pwr evaluation window (HOLD sweet spot / BACKOFF rebound)
            if (adaptEvalActive) {
              adaptEvalAccum += cleanPwr;
              if (++adaptEvalCnt >= ADAPT_EVAL_SAMPLES) {
                float evalPwr = adaptEvalAccum / (float)adaptEvalCnt;
                float deltaRatio = (evalPwr - adaptPrevStepPwr) / fmaxf(adaptPrevStepPwr, 0.10f);
                if (deltaRatio <= -0.15f) {
                  adaptHoldRemaining = ADAPT_HOLD_SAMPLES;
                  adaptState = 3;
                  Serial.printf("[ADAPT] HOLD pct=%u%% (delta=%.0f%%)\n",
                                (unsigned)adaptScalePct, deltaRatio * 100.0f);
                } else if (deltaRatio >= 0.15f && evalPwr > 0.50f * curRef) {
                  uint8_t nextPct = (adaptScalePct >= (ADAPT_SCALE_MIN_PCT + 10))
                                    ? (uint8_t)(adaptScalePct - 10) : ADAPT_SCALE_MIN_PCT;
                  adaptScalePct = nextPct;
                  adaptBackoffRemaining = ADAPT_BACKOFF_SAMPLES;
                  adaptSlowAccum = 0.0f;
                  adaptSlowCnt = 0;
                  adaptState = 4;
                  Serial.printf("[ADAPT] BACKOFF pct=%u%% (delta=+%.0f%%)\n",
                                (unsigned)adaptScalePct, deltaRatio * 100.0f);
                } else {
                  adaptState = 5;
                }
                adaptEvalActive = false;
                adaptEvalAccum = 0.0f;
                adaptEvalCnt = 0;
              }
            }

            if (adaptHoldRemaining > 0) {
              if (adaptFastEma > 1.50f * curRef) {
                adaptHoldRemaining = 0;
              } else {
                adaptHoldRemaining--;
              }
            }
            if (adaptBackoffRemaining > 0) adaptBackoffRemaining--;

            // #13: Fast attack ramp-up (+5% or +10% micro-steps on tremor flare)
            // Single-step eval pauses further attacks ONLY once short EMA settles near fast EMA
            if (++adaptAttackCnt >= ADAPT_ATTACK_TICK_SAMPLES) {
              adaptAttackCnt = 0;
              if (adaptFastEma > 0.75f * curRef && (adaptScalePct < 100 || adaptOffSec > 2) &&
                  !adaptEvalActive && adaptBackoffRemaining == 0 && adaptHoldRemaining == 0) {
                if (adaptMultiKnob && adaptOffSec > 2) {
                  adaptOffSec = 2; // Snap rest extension back to 2 s immediately on flare
                }
                uint8_t stepUp = (adaptFastEma > 1.25f * curRef || adaptShortEma > 1.25f * curRef) ? 10 : 5;
                adaptScalePct = (adaptScalePct <= (uint8_t)(100 - stepUp))
                                ? (uint8_t)(adaptScalePct + stepUp) : 100;
                adaptSlowAccum = 0.0f;
                adaptSlowCnt = 0;
                adaptState = 1;
                if (adaptShortEma <= 1.20f * fmaxf(adaptFastEma, 0.05f)) {
                  adaptEvalActive = true;
                  adaptEvalAccum = 0.0f;
                  adaptEvalCnt = 0;
                  adaptPrevStepPwr = fmaxf(adaptShortEma, adaptFastEma);
                }
                Serial.printf("[ADAPT] ATTACK pct=%u%% off=%us (ema=%.2f short=%.2f ref=%.2f)\n",
                              (unsigned)adaptScalePct, (unsigned)adaptOffSec, adaptFastEma, adaptShortEma, curRef);
              }
            }

            // #13 + #17 Lever 1: Slow decay (extends OFF rest 2->4->6 s before dropping PW below 60%)
            uint16_t offSecNow = (adaptMultiKnob && hasRhythmicOffWin) ? adaptOffSec : 2;
            uint32_t effRate = hasRhythmicOffWin
              ? (((uint32_t)offSecNow * 100UL - 25UL) * 100UL) / (100UL + (uint32_t)offSecNow * 100UL)
              : 100UL;
            uint32_t decayTarget = (uint32_t)constrain((int)adaptIntervalSec, 15, 600) * effRate;
            if (adaptSlowCnt >= decayTarget) {
              float slowAvg = adaptSlowAccum / (float)adaptSlowCnt;
              if (slowAvg < 0.35f * curRef && !adaptEvalActive) {
                if (adaptMultiKnob && hasRhythmicOffWin && adaptScalePct <= 60 && adaptOffSec < 6) {
                  adaptOffSec = (uint16_t)(adaptOffSec + 2);
                  adaptState = 2;
                  Serial.printf("[ADAPT-MK] DECAY rest extended -> %us (pct=%u%% avg=%.2f ref=%.2f)\n",
                                (unsigned)adaptOffSec, (unsigned)adaptScalePct, slowAvg, curRef);
                } else if (adaptScalePct > ADAPT_SCALE_MIN_PCT) {
                  uint8_t stepDown = (slowAvg < 0.15f * curRef) ? 10 : 5;
                  adaptScalePct = (adaptScalePct >= (uint8_t)(ADAPT_SCALE_MIN_PCT + stepDown))
                                  ? (uint8_t)(adaptScalePct - stepDown) : ADAPT_SCALE_MIN_PCT;
                  adaptState = 2;
                  Serial.printf("[ADAPT] DECAY pct=%u%% (avg=%.2f ref=%.2f)\n",
                                (unsigned)adaptScalePct, slowAvg, curRef);
                }
              } else if (!adaptEvalActive && adaptHoldRemaining == 0 && adaptBackoffRemaining == 0) {
                adaptState = 5;
              }
              adaptSlowAccum = 0.0f;
              adaptSlowCnt = 0;
            }
          }
        }
      }
    }

    int activePulseWidth = MIN_PULSE_US;
    bool rawTrigger;

    // Apply manual bench MUX override exclusively on Core 1 (when safe)
    if (!systemFault && !userSuspended && muxManualOverride && muxChannel != muxManualTarget) {
      applyMuxChannelSafe(muxManualTarget);
    }

    if (calActive) {
      // Gate stimulation & mux strictly OFF during 10 s postural-hold FFT calibration
      rawTrigger = false;
      activePulseWidth = 0;
      if (!muxManualOverride && muxChannel != 0) applyMuxChannelSafe(0);
    } else if (modeSnap && patSnap == 4) {
      // ---- Tremor-phase-gated TPNS alternation: MED (phase) <-> RAD (phase + 180 deg) ----
      // Uses SPLL lock and enforces break-before-make PhotoMOS switching (never fires on
      // the same tick as a switch). Gated off above TPNS_PHASE_MAX_HZ (8 Hz).
      neuroScheduleSample = NEURO_ON_SAMPLES;
      float currentHz = integrator / (2.0f * PI);
      if (suppressed || inStandby || !isLocked) {
        rawTrigger = false;
        activePulseWidth = 0;
        if (suppressed && !muxManualOverride && muxChannel != 0) applyMuxChannelSafe(0);
      } else if (currentHz > TPNS_PHASE_MAX_HZ) {
        rawTrigger = false;
        activePulseWidth = 0;
      } else {
        bool inPrimaryHalf = (fabsf(diff) <= (0.5f * PI));
        uint8_t desiredCh = muxManualOverride ? muxManualTarget : (inPrimaryHalf ? 1 : 2);
        if (muxChannel != desiredCh) {
          rawTrigger = false;
          activePulseWidth = 0;
          applyMuxChannelSafe(desiredCh);
        } else {
          uint8_t activeIdx = (muxChannel >= 1 && muxChannel <= 3) ? (muxChannel - 1) : 0;
          int chMaxUs = constrain((int)nerveMaxPulseUs[activeIdx], MIN_PULSE_US, NEURO_MAX_PULSE_CEILING);
          int scaledChMaxUs = applyAdaptScale(chMaxUs, NEURO_MAX_PULSE_CEILING, activeIdx);
          bool inPhaseWin = inPrimaryHalf ? (fabsf(diff) <= WINDOW_RAD) : (fabsf(diffAlt) <= WINDOW_RAD);
          rawTrigger = inPhaseWin && !muxSwitchingGuard && (muxChannel != 0) && (scaledChMaxUs >= MIN_PULSE_US);
          activePulseWidth = rawTrigger ? constrain(scaledChMaxUs, MIN_PULSE_US, NEURO_MAX_PULSE_CEILING) : 0;
        }
      }
    } else if (modeSnap && patSnap == 6) {
      // ---- Stochastic Resonance (TPNS_SR): gentle random-interval sub-motor sensory noise ----
      neuroScheduleSample = NEURO_ON_SAMPLES;
      uint8_t desiredCh = suppressed ? 0 : (muxManualOverride ? muxManualTarget : 1);
      bool switchedThisTick = false;
      if (muxChannel != desiredCh) {
        applyMuxChannelSafe(desiredCh);
        switchedThisTick = true;
      }
      int srCap = min(constrain((int)max_pulse_us, MIN_PULSE_US, SR_MAX_PULSE_US), NEURO_MAX_PULSE_CEILING);
      int scaledSr = applyAdaptScale(srCap, SR_MAX_PULSE_US);
      rawTrigger = !switchedThisTick && !suppressed && !muxSwitchingGuard && (muxChannel != 0) && (scaledSr >= MIN_PULSE_US);
      activePulseWidth = rawTrigger ? constrain(scaledSr, MIN_PULSE_US, SR_MAX_PULSE_US) : 0;
    } else if (modeSnap && patSnap == 7) {
      // ---- TAPS-style alternating MED <-> RAD sensory bursts at calibrated tremor rate ----
      neuroScheduleSample = NEURO_ON_SAMPLES;
      if (suppressed) {
        tapsTick = 0;
        rawTrigger = false;
        activePulseWidth = 0;
        if (!muxManualOverride && muxChannel != 0) applyMuxChannelSafe(0);
      } else {
        float tapsHz = (adaptEnabled && adaptMultiKnob)
          ? constrain(tapsLiveHz, 3.5f, 6.25f)
          : constrain((float)calPeakHz, 3.5f, 6.25f);
        uint16_t halfSamples = (uint16_t)constrain((int)lroundf(FS / (2.0f * tapsHz)), 8, 15);
        tapsTick++;
        if (tapsTick >= halfSamples) {
          tapsTick = 0;
          tapsSide = tapsSide ? 0 : 1;
        }
        uint8_t desiredCh = muxManualOverride ? muxManualTarget : (tapsSide ? 2 : 1);
        bool switchedThisTick = false;
        if (muxChannel != desiredCh) {
          applyMuxChannelSafe(desiredCh);
          switchedThisTick = true;
        }
        uint8_t activeIdx = (muxChannel >= 1 && muxChannel <= 3) ? (muxChannel - 1) : 0;
        int chMaxUs = constrain((int)nerveMaxPulseUs[activeIdx], MIN_PULSE_US, NEURO_MAX_PULSE_CEILING);
        int scaledChMaxUs = applyAdaptScale(chMaxUs, NEURO_MAX_PULSE_CEILING, activeIdx);
        rawTrigger = !switchedThisTick && !muxSwitchingGuard && (muxChannel != 0) && (scaledChMaxUs >= MIN_PULSE_US);
        activePulseWidth = rawTrigger ? constrain(scaledChMaxUs, MIN_PULSE_US, NEURO_MAX_PULSE_CEILING) : 0;
      }
    } else if (modeSnap) {
      // ---- Neuromodulation / TPNS / Coordinated Reset (CR) mode ----
      // Cycles 1 s ON / 2 s OFF. In TPNS2/TPNS3/TPNS_CR modes, advances the PhotoMOS relay
      // during the 2 s OFF gap using break-before-make switching.
      if (suppressed) {
        neuroScheduleSample = NEURO_ON_SAMPLES;
        rawTrigger = false;
        if (!muxManualOverride && muxChannel != 0) applyMuxChannelSafe(0);
      } else {
        bool inOnWindow = (neuroScheduleSample < NEURO_ON_SAMPLES);
        bool crSilent = (patSnap == 5 && crCycleIdx >= 3); // 3 ON / 2 silent reset cycles (Tass CR)
        uint8_t desiredCh = 1; // Default: Median nerve
        if (muxManualOverride) {
          desiredCh = muxManualTarget;
        } else if (patSnap == 2) {
          desiredCh = (tpnsStep % 2 == 0) ? 1 : 2; // MED <-> RAD
        } else if (patSnap == 3) {
          desiredCh = (uint8_t)(1 + (tpnsStep % 3)); // MED -> RAD -> ULN
        } else if (patSnap == 5) {
          if (crSilent) {
            desiredCh = 0;
          } else {
            if (crCycleIdx == 0 && neuroScheduleSample == 0) {
              crOrder[0] = 1; crOrder[1] = 2; crOrder[2] = 3;
              for (int i = 2; i > 0; i--) {
                int j = (int)(nextRandU32() % (uint32_t)(i + 1));
                uint8_t tmp = crOrder[i]; crOrder[i] = crOrder[j]; crOrder[j] = tmp;
              }
              if (crOrder[0] == crLastCh) {
                uint8_t tmp = crOrder[0]; crOrder[0] = crOrder[1]; crOrder[1] = tmp;
              }
            }
            desiredCh = crOrder[crCycleIdx];
          }
        }
        bool switchedThisTick = false;
        // Only switch PhotoMOS relay during OFF window (never mid-burst)
        if (!inOnWindow && muxChannel != desiredCh) {
          applyMuxChannelSafe(desiredCh);
          switchedThisTick = true;
        } else if (inOnWindow && muxChannel == 0 && desiredCh != 0 && !crSilent) {
          applyMuxChannelSafe(desiredCh);
          switchedThisTick = true;
        }
        uint16_t curSampleInOn = neuroScheduleSample;
        // #14: Per-nerve post-burst OFF-window tremor power accumulation (TPNS 2/3/CR)
        bool nwTrackActive = (!suppressed && !calActive && !muxManualOverride &&
                              adaptEnabled && adaptNerveWeight &&
                              (patSnap == 2 || patSnap == 3 || patSnap == 5));
        if (nwTrackActive) {
          if (inOnWindow && !crSilent && muxChannel >= 1 && muxChannel <= 3) {
            if (curSampleInOn == 0 || nwLastBurstIdx != (int8_t)(muxChannel - 1)) {
              nwLastBurstIdx = (int8_t)(muxChannel - 1);
              nwWinSum = 0.0f;
              nwWinCnt = 0;
            }
          } else if (!inOnWindow && curSampleInOn >= (NEURO_ON_SAMPLES + 25) &&
                     !isMotionArtifact && nwLastBurstIdx >= 0 && nwLastBurstIdx < 3) {
            nwWinSum += lastCleanPwr;
            nwWinCnt++;
          }
        }
        uint16_t offSamples = (adaptEnabled && adaptMultiKnob)
          ? (uint16_t)(constrain((int)adaptOffSec, 2, 6) * 100)
          : NEURO_OFF_SAMPLES;
        neuroScheduleSample++;
        if (neuroScheduleSample >= NEURO_ON_SAMPLES + offSamples) {
          if (nwTrackActive && nwLastBurstIdx >= 0 && nwLastBurstIdx < 3 && nwWinCnt >= 50) {
            float winAvg = nwWinSum / (float)nwWinCnt;
            uint8_t idx = (uint8_t)nwLastBurstIdx;
            nwPostEma[idx] = nwEmaInit[idx] ? (0.80f * nwPostEma[idx] + 0.20f * winAvg) : winAvg;
            nwEmaInit[idx] = true;
            if (nwObsCnt[idx] < 255) nwObsCnt[idx]++;
            nwLastBurstIdx = -1;
            nwWinSum = 0.0f;
            nwWinCnt = 0;
            int numCh = (patSnap == 2) ? 2 : 3;
            bool allReady = true;
            float sumPost = 0.0f;
            for (int i = 0; i < numCh; i++) {
              if (nwObsCnt[i] < 3) allReady = false;
              sumPost += nwPostEma[i];
            }
            if (allReady) {
              float meanPost = fmaxf(sumPost / (float)numCh, 0.05f);
              bool changed = false;
              for (int i = 0; i < numCh; i++) {
                float adv = (meanPost - nwPostEma[i]) / meanPost;
                int tgt = constrain(100 + (int)lroundf(adv * 45.0f), 70, 115);
                int curW = (int)nerveWeightPct[i];
                int step = constrain(tgt - curW, -3, 3);
                if (step != 0) {
                  nerveWeightPct[i] = (uint8_t)constrain(curW + step, 70, 115);
                  changed = true;
                }
              }
              if (numCh == 2) nerveWeightPct[2] = 100;
              if (changed) {
                adaptMetaNotifyPending = true;
                Serial.printf("[ADAPT-NW] Weights MED=%u%% RAD=%u%% ULN=%u%% (post %.2f/%.2f/%.2f)\n",
                              (unsigned)nerveWeightPct[0], (unsigned)nerveWeightPct[1], (unsigned)nerveWeightPct[2],
                              nwPostEma[0], nwPostEma[1], nwPostEma[2]);
              }
            }
          }
          neuroScheduleSample = 0;
          tpnsStep = (uint8_t)((tpnsStep + 1) % 6);
          if (patSnap == 5) {
            if (!crSilent && desiredCh != 0) crLastCh = desiredCh;
            crCycleIdx = (uint8_t)((crCycleIdx + 1) % 5); // 3 active + 2 silent cycles
          }
        }
        // Single-channel NEURO (patSnap == 0) uses max_pulse_us directly; TPNS/CR uses per-nerve ceiling (all capped at 180 us)
        int chMaxUs;
        uint8_t chIdxForAdapt = 0;
        if (patSnap == 0) {
          chMaxUs = constrain((int)max_pulse_us, MIN_PULSE_US, NEURO_MAX_PULSE_CEILING);
        } else {
          chIdxForAdapt = (muxChannel >= 1 && muxChannel <= 3) ? (muxChannel - 1) : 0;
          chMaxUs = constrain((int)nerveMaxPulseUs[chIdxForAdapt], MIN_PULSE_US, NEURO_MAX_PULSE_CEILING);
        }
        int scaledChMaxUs = applyAdaptScale(chMaxUs, NEURO_MAX_PULSE_CEILING, chIdxForAdapt);
        rawTrigger = !switchedThisTick && !crSilent && inOnWindow && !muxSwitchingGuard && (muxChannel != 0) && (scaledChMaxUs >= MIN_PULSE_US);
        int rampedUs = (inOnWindow && !crSilent) ? applyBurstRamp(scaledChMaxUs, curSampleInOn) : MIN_PULSE_US;
        activePulseWidth = constrain(rampedUs, MIN_PULSE_US, NEURO_MAX_PULSE_CEILING);
      }
    } else {
      // ---- FES mode: phase-locked tremor-synchronised burst (MED channel) ----
      neuroScheduleSample = NEURO_ON_SAMPLES; // Reset to 2 s OFF grace window if switched to NEURO
      bool switchedThisTick = false;
      if (!muxManualOverride) {
        uint8_t desiredCh = suppressed ? 0 : 1;
        if (muxChannel != desiredCh) {
          applyMuxChannelSafe(desiredCh);
          switchedThisTick = true;
        }
      }
      int chMaxUs = constrain((int)max_pulse_us, MIN_PULSE_US, MAX_PULSE_CEILING);
      int scaledChMaxUs = applyAdaptScale(chMaxUs, MAX_PULSE_CEILING);
      rawTrigger = !switchedThisTick && !suppressed && !inStandby && isLocked && !muxSwitchingGuard && (fabsf(diff) <= WINDOW_RAD) && (scaledChMaxUs >= MIN_PULSE_US);
      if (rawTrigger) {
        float constrainedMag = constrain(tremorAmp, TREMOR_THRESHOLD, MAX_TREMOR_ACCEL);
        activePulseWidth = map(constrainedMag * 1000, TREMOR_THRESHOLD * 1000, MAX_TREMOR_ACCEL * 1000, MIN_PULSE_US, scaledChMaxUs);
      }
    }

    // #18A: Current-first scaling on MCP4728 DAC A (0.5 .. targetCurrentMa mA)
    if (mcp4728Present) {
      float desiredCurrMa = (float)targetCurrentMa;
      if (adaptEnabled && adaptHwMode) {
        uint8_t chIdx = (muxChannel >= 1 && muxChannel <= 3) ? (muxChannel - 1) : 0;
        int effPct = effectiveAdaptPct(chIdx);
        float rawMa = constrain((float)targetCurrentMa * ((float)effPct / 100.0f), CURR_MIN_MA, (float)targetCurrentMa);
        desiredCurrMa = constrain(roundf(rawMa * 10.0f) * 0.1f, CURR_MIN_MA, (float)targetCurrentMa);
      }
      if (fabsf(desiredCurrMa - (float)activeCurrentMa) >= 0.09f) {
        if (fabsf(desiredCurrMa - (float)activeCurrentMa) >= 0.29f) hvHeadroomResetPending = true;
        activeCurrentMa = desiredCurrMa;
        dacDirty = true;
        adaptMetaNotifyPending = true;
      }
    }

    // #18B: Dynamic HV headroom tracking (MCP4728 DAC B + ADS1015 SENSE_TAP margin)
    if (!adaptEnabled || !adaptHwMode || !mcp4728Present || !ads1015Present || !contactOk || hvHeadroomResetPending) {
      hvHeadroomResetPending = false;
      hvTrackSamples = 0;
      senseDeltaPeakMv = 60.0f;
      senseDeltaEmaMv = 0.0f;
      if (mcp4728Present && (!adaptEnabled || !adaptHwMode || !contactOk) &&
          fabsf((float)activeHvVolts - (float)targetHvVolts) >= 0.4f) {
        activeHvVolts = targetHvVolts;
        dacDirty = true;
        adaptMetaNotifyPending = true;
      }
    } else if (sensePulseSampleReady) {
      sensePulseSampleReady = false;
      float dMv = (float)senseLastDeltaMv;
      senseDeltaPeakMv = fmaxf(senseDeltaPeakMv * 0.998f, fmaxf(dMv, 60.0f));
      senseDeltaEmaMv = (hvTrackSamples == 0) ? dMv : (0.85f * senseDeltaEmaMv + 0.15f * dMv);
      if (dMv < (float)(2 * OPEN_LEAD_DELTA_MV) && activeHvVolts < targetHvVolts) {
        activeHvVolts = fminf((float)targetHvVolts, (float)activeHvVolts + 2.0f);
        dacDirty = true;
        adaptMetaNotifyPending = true;
        hvTrackSamples = 0;
      } else if (++hvTrackSamples >= 15) {
        hvTrackSamples = 0;
        if (senseDeltaEmaMv >= 0.92f * senseDeltaPeakMv && senseDeltaEmaMv >= 60.0f && activeHvVolts > HV_TRIM_MIN_V) {
          activeHvVolts = fmaxf(HV_TRIM_MIN_V, (float)activeHvVolts - 1.0f);
          dacDirty = true;
          adaptMetaNotifyPending = true;
        } else if (senseDeltaEmaMv < 0.85f * senseDeltaPeakMv && activeHvVolts < targetHvVolts) {
          activeHvVolts = fminf((float)targetHvVolts, (float)activeHvVolts + 2.0f);
          dacDirty = true;
          adaptMetaNotifyPending = true;
        }
      }
    }

    uint8_t neuroHzSnap = (uint8_t)constrain((int)neuroFreqHz, NEURO_FREQ_MIN_HZ, NEURO_FREQ_MAX_HZ);
    uint32_t nextPeriod;
    if (modeSnap && patSnap == 6) {
      nextPeriod = stochasticPeriodTicks(); // 25..200 ms Poisson-like SR intervals
    } else if (modeSnap && (patSnap == 4 || patSnap == 7)) {
      nextPeriod = FES_PERIOD_TICKS; // 25 ms (40 Hz max) for phase-gated & TAPS alternating bursts
    } else if (modeSnap) {
      nextPeriod = jitteredPeriodTicks(neuroHzSnap);
    } else {
      nextPeriod = FES_PERIOD_TICKS;
    }
    uint16_t clampedPulseUs = (uint16_t)constrain(activePulseWidth, MIN_PULSE_US, MAX_PULSE_CEILING);
    bool triggerActive = false;
    portENTER_CRITICAL(&timerMux);
    controlWatchdogTicks = 0;
    triggerActive = rawTrigger && !nvsSaveInProgress;
    emsBurstActive = triggerActive;
    periodTicks = nextPeriod;
    pulseWidthUs = clampedPulseUs;
    portEXIT_CRITICAL(&timerMux);

    // Poll optional ADS1015 on same single-owner Wire task with pulse alignment
    // so inter-pulse idle reads never cause false open-lead pauses.
    if (ads1015Present && !nvsSaveRequested && !nvsSaveInProgress) {
      if (triggerActive) {
        adcIdlePollCounter = 0;
        uint32_t tickSnap, perSnap;
        bool pairActive;
        portENTER_CRITICAL(&timerMux);
        tickSnap = isrCurrentTick;
        perSnap = periodTicks;
        pairActive = pulsePairActive;
        portEXIT_CRITICAL(&timerMux);

        uint32_t pulseWindowTicks = (uint32_t)(2U * ((clampedPulseUs + 9U) / EMS_TICK_US)) + interPhaseGapTicks + (400UL / EMS_TICK_US);
        bool inPulseWin = pairActive || (tickSnap > 0 && tickSnap <= pulseWindowTicks);
        bool nearNextPulse = (tickSnap == 0) || (perSnap > tickSnap && (perSnap - tickSnap) <= (2000UL / EMS_TICK_US));
        if (!inPulseWin && nearNextPulse) {
          unsigned long waitUs = 0;
          while (!pulsePairActive && waitUs < 2200) {
            delayMicroseconds(50);
            waitUs += 50;
          }
          if (pulsePairActive) {
            delayMicroseconds((uint32_t)min(activePulseWidth, 300));
            inPulseWin = true;
          }
          portENTER_CRITICAL(&timerMux);
          controlWatchdogTicks = 0;
          portEXIT_CRITICAL(&timerMux);
        }
        if (inPulseWin && !nvsSaveRequested && !nvsSaveInProgress) {
          wireBusy = true;
          pollAds1015(true, activePulseWidth);
          wireBusy = false;
        }
      } else if (++adcIdlePollCounter >= 10) {
        adcIdlePollCounter = 0;
        wireBusy = true;
        pollAds1015(false, 0);
        wireBusy = false;
      }
    }

    if (xSemaphoreTake(telemetryMutex, 0) == pdTRUE) {
      telemetryData.tremorAcc = x;
      telemetryData.trackedHz = (modeSnap && patSnap == 7)
        ? constrain((float)calPeakHz, 3.5f, 6.25f)
        : ((modeSnap && patSnap != 4) ? (float)neuroHzSnap : activeHz);
      telemetryData.locked = isLocked;
      telemetryData.emdMs = tau_emd * 1000.0f;
      telemetryData.intensityLimitUs = max_pulse_us;
      telemetryData.triggering = triggerActive;
      telemetryData.activePulseWidthUs = activePulseWidth;
      telemetryData.neuromodMode = modeSnap;
      telemetryData.standby = effectiveStandby;
      telemetryData.paused = pausedSnap;
      telemetryData.suspended = suspendedSnap;
      telemetryData.gyroMag = gyroMag;
      telemetryData.bandPwr = bandPwr;
      telemetryData.domAxis = (uint8_t)domAxis;
      telemetryData.muxCh = muxChannel;
      telemetryData.jitterOn = (jitterEnabled != 0);
      telemetryData.adaptOn = (adaptEnabled != 0);
      telemetryData.dacPresent = mcp4728Present;
      telemetryData.adcPresent = ads1015Present;
      telemetryData.senseTapMv = senseTapMv;
      telemetryData.contactOk = contactOk;
      telemetryData.adaptPct = adaptScalePct;
      telemetryData.adaptSt = adaptState;
      xSemaphoreGive(telemetryMutex);
    }

    vTaskDelayUntil(&xLastWakeTime, xFrequency);
  }
}

// Shared BLE OTA binary chunk drain (runs on Core 0 task stack, never in NimBLE callback)
static bool processOtaTick() {
  if (!otaInProgress) return false;
  bool hasChunk = false;
  size_t chunkLenLocal = 0;
  uint8_t localBuf[OTA_CHUNK_BUF_SIZE];
  portENTER_CRITICAL(&otaMux);
  if (otaChunkPending) {
    chunkLenLocal = otaChunkLen;
    memcpy(localBuf, otaChunkBuf, chunkLenLocal);
    otaChunkPending = false;
    hasChunk = true;
  }
  portEXIT_CRITICAL(&otaMux);
  if (hasChunk) {
    size_t written = Update.write(localBuf, chunkLenLocal);
    if (written != chunkLenLocal) {
      abortOtaClean();
      bleNotify("{\"ota\":\"ERR\",\"err\":\"flash write failed\"}");
      Serial.println("[OTA] Flash write failed — aborted.");
    } else {
      otaSha256.add(localBuf, chunkLenLocal);
      otaReceivedBytes += (uint32_t)written;
      char ack[64];
      snprintf(ack, sizeof(ack), "{\"ota\":\"ACK\",\"rx\":%lu}", (unsigned long)otaReceivedBytes);
      bleNotify(ack);
    }
  }
  if (!deviceConnected) {
    abortOtaClean();
    Serial.println("[OTA] BLE disconnected mid-update — aborted safely.");
  }
  return true;
}

// ============================================================================
// NVS DIFF SNAPSHOT (Avoids Unnecessary SPI Flash Writes on Mode Switches)
// ============================================================================
struct NvsSnapshot {
  float tau_emd;
  int max_pulse;
  uint8_t neuromod;
  uint8_t neuro_freq;
  uint8_t jitter;
  uint8_t ramp;
  uint8_t track;
  uint8_t adapt;
  uint16_t adapt_s;
  uint8_t adapt_mk;
  uint8_t adapt_nw;
  uint8_t adapt_hw;
  int np0;
  int np1;
  int np2;
  uint16_t fes_phase;
  uint8_t tpns_pat;
  float cal_base;
  float curr_ma;
  float tgt_hv;
  bool open_grd;
};

static NvsSnapshot savedNvs;

static void snapshotCurrentNvs(struct NvsSnapshot &dst) {
  dst.tau_emd    = tau_emd;
  dst.max_pulse  = max_pulse_us;
  dst.neuromod   = neuromodMode;
  dst.neuro_freq = neuroFreqHz;
  dst.jitter     = jitterEnabled;
  dst.ramp       = rampEnabled;
  dst.track      = trackerMode;
  dst.adapt      = adaptEnabled;
  dst.adapt_s    = adaptIntervalSec;
  dst.adapt_mk   = adaptMultiKnob;
  dst.adapt_nw   = adaptNerveWeight;
  dst.adapt_hw   = adaptHwMode;
  dst.np0        = nerveMaxPulseUs[0];
  dst.np1        = nerveMaxPulseUs[1];
  dst.np2        = nerveMaxPulseUs[2];
  dst.fes_phase  = fesPhaseDeg;
  dst.tpns_pat   = tpnsPattern;
  dst.cal_base   = calBaselinePower;
  dst.curr_ma    = targetCurrentMa;
  dst.tgt_hv     = targetHvVolts;
  dst.open_grd   = openLeadGuardEnabled;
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

    if (processOtaTick()) {
      vTaskDelay(pdMS_TO_TICKS(5));
      continue;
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
          tpnsPattern = 0;
          muxManualOverride = 0;
          setNeuromodMode(neuromodMode ? 0 : 1, false);
        }
      } else {
        bothEmdDownSince = 0;
        modeToggleLatched = false;
        if (!emdDualActive) {
          // Single-button adjustment fires cleanly on release:
          // FES / TPNS_PHASE -> EMD delay (+/-5 ms), NEURO / TPNS 2-3 Ch -> frequency (+/-1 Hz, 5-20 Hz)
          if (lastEmdInc == LOW && currEmdInc == HIGH) {
            if (neuromodMode && tpnsPattern != 4) {
              if (neuroFreqHz < NEURO_FREQ_MAX_HZ) { neuroFreqHz = (uint8_t)(neuroFreqHz + 1); markPendingSave(); }
            } else {
              if (tau_emd + TAU_STEP <= TAU_MAX + 0.0001f) { tau_emd += TAU_STEP; markPendingSave(); }
            }
          }
          if (lastEmdDec == LOW && currEmdDec == HIGH) {
            if (neuromodMode && tpnsPattern != 4) {
              if (neuroFreqHz > NEURO_FREQ_MIN_HZ) { neuroFreqHz = (uint8_t)(neuroFreqHz - 1); markPendingSave(); }
            } else {
              if (tau_emd - TAU_STEP >= TAU_MIN - 0.0001f) { tau_emd -= TAU_STEP; markPendingSave(); }
            }
          }
        } else if (currEmdInc == HIGH && currEmdDec == HIGH) {
          emdDualActive = false;
        }
      }

      if (lastIntInc == HIGH && currIntInc == LOW) {
        resetAdaptScale();
        int ceilUs = activeMaxPulseCeiling();
        int nextMax = stepPulseWidthUp(max_pulse_us, ceilUs);
        if (nextMax != max_pulse_us) {
          max_pulse_us = nextMax;
          bool singleCh = (!neuromodMode || tpnsPattern == 0);
          for (int i = 0; i < 3; i++) {
            if (!nerveOverrideSet[i] || (singleCh && i == 0)) {
              nerveMaxPulseUs[i] = stepPulseWidthUp((int)nerveMaxPulseUs[i], NEURO_MAX_PULSE_CEILING);
            }
          }
          markPendingSave();
        }
      }
      if (lastIntDec == HIGH && currIntDec == LOW) {
        resetAdaptScale();
        int ceilUs = activeMaxPulseCeiling();
        int nextMax = stepPulseWidthDown(max_pulse_us, ceilUs);
        if (nextMax != max_pulse_us) {
          max_pulse_us = nextMax;
          bool singleCh = (!neuromodMode || tpnsPattern == 0);
          for (int i = 0; i < 3; i++) {
            if (!nerveOverrideSet[i] || (singleCh && i == 0)) {
              nerveMaxPulseUs[i] = stepPulseWidthDown((int)nerveMaxPulseUs[i], NEURO_MAX_PULSE_CEILING);
            }
          }
          markPendingSave();
        }
      }

      lastEmdInc = currEmdInc; lastEmdDec = currEmdDec;
      lastIntInc = currIntInc; lastIntDec = currIntDec;
      lastDebounceTime = now;
    }

    bool shouldSave = false;
    portENTER_CRITICAL(&saveMux);
    shouldSave = pendingSave && (now - lastSaveTime > 1500);
    portEXIT_CRITICAL(&saveMux);

    if (shouldSave) {
      NvsSnapshot cur;
      snapshotCurrentNvs(cur);
      bool anyChanged =
        (cur.tau_emd    != savedNvs.tau_emd)    || (cur.max_pulse  != savedNvs.max_pulse)  ||
        (cur.neuromod   != savedNvs.neuromod)   || (cur.neuro_freq != savedNvs.neuro_freq) ||
        (cur.jitter     != savedNvs.jitter)     || (cur.ramp       != savedNvs.ramp)       ||
        (cur.track      != savedNvs.track)      || (cur.adapt      != savedNvs.adapt)      ||
        (cur.adapt_s    != savedNvs.adapt_s)    || (cur.adapt_mk   != savedNvs.adapt_mk)   ||
        (cur.adapt_nw   != savedNvs.adapt_nw)   || (cur.adapt_hw   != savedNvs.adapt_hw)   ||
        (cur.np0        != savedNvs.np0)        ||
        (cur.np1        != savedNvs.np1)        || (cur.np2        != savedNvs.np2)        ||
        (cur.fes_phase  != savedNvs.fes_phase)  || (cur.tpns_pat   != savedNvs.tpns_pat)   ||
        (cur.cal_base   != savedNvs.cal_base)   || (cur.curr_ma    != savedNvs.curr_ma)    ||
        (cur.tgt_hv     != savedNvs.tgt_hv)     || (cur.open_grd   != savedNvs.open_grd);

      if (!anyChanged) {
        portENTER_CRITICAL(&saveMux);
        if (now - lastSaveTime > 1500) pendingSave = false;
        portEXIT_CRITICAL(&saveMux);
      } else {
        // Handshake with Core 1 so SPI flash writes never stall an in-flight I2C transaction
        nvsSaveRequested = true;
        int waitMs = 0;
        while (wireBusy && waitMs < 30) {
          vTaskDelay(pdMS_TO_TICKS(1));
          waitMs++;
        }

        if (wireBusy) {
          nvsSaveRequested = false;
        } else {
          bool canSaveNow = false;
          portENTER_CRITICAL(&timerMux);
          if (!emsBurstActive && !pulsePairActive && !imuRecoveryInProgress) {
            nvsSaveInProgress = true;
            emsBurstActive = false;
            REG_WRITE(GPIO_OUT_W1TC_REG, MASK_BOTH);
            canSaveNow = true;
          }
          portEXIT_CRITICAL(&timerMux);

          if (canSaveNow) {
            int writtenKeys = 0;
            if (cur.tau_emd    != savedNvs.tau_emd)    { prefs.putFloat("tau_emd", cur.tau_emd); writtenKeys++; }
            if (cur.max_pulse  != savedNvs.max_pulse)  { prefs.putInt("max_pulse", cur.max_pulse); writtenKeys++; }
            if (cur.neuromod   != savedNvs.neuromod)   { prefs.putUInt("neuromod", cur.neuromod); writtenKeys++; }
            if (cur.neuro_freq != savedNvs.neuro_freq) { prefs.putUInt("neuro_freq", cur.neuro_freq); writtenKeys++; }
            if (cur.jitter     != savedNvs.jitter)     { prefs.putUInt("jitter", cur.jitter); writtenKeys++; }
            if (cur.ramp       != savedNvs.ramp)       { prefs.putUInt("ramp", cur.ramp); writtenKeys++; }
            if (cur.track      != savedNvs.track)      { prefs.putUInt("track", cur.track); writtenKeys++; }
            if (cur.adapt      != savedNvs.adapt)      { prefs.putUInt("adapt", cur.adapt); writtenKeys++; }
            if (cur.adapt_s    != savedNvs.adapt_s)    { prefs.putUInt("adapt_s", cur.adapt_s); writtenKeys++; }
            if (cur.adapt_mk   != savedNvs.adapt_mk)   { prefs.putUInt("adapt_mk", cur.adapt_mk); writtenKeys++; }
            if (cur.adapt_nw   != savedNvs.adapt_nw)   { prefs.putUInt("adapt_nw", cur.adapt_nw); writtenKeys++; }
            if (cur.adapt_hw   != savedNvs.adapt_hw)   { prefs.putUInt("adapt_hw", cur.adapt_hw); writtenKeys++; }
            if (cur.np0        != savedNvs.np0)        { prefs.putInt("np0", cur.np0); writtenKeys++; }
            if (cur.np1        != savedNvs.np1)        { prefs.putInt("np1", cur.np1); writtenKeys++; }
            if (cur.np2        != savedNvs.np2)        { prefs.putInt("np2", cur.np2); writtenKeys++; }
            if (cur.fes_phase  != savedNvs.fes_phase)  { prefs.putUInt("fes_phase", cur.fes_phase); writtenKeys++; }
            if (cur.tpns_pat   != savedNvs.tpns_pat)   { prefs.putUInt("tpns_pat", cur.tpns_pat); writtenKeys++; }
            if (cur.cal_base   != savedNvs.cal_base)   { prefs.putFloat("cal_base", cur.cal_base); writtenKeys++; }
            if (cur.curr_ma    != savedNvs.curr_ma)    { prefs.putFloat("curr_ma", cur.curr_ma); writtenKeys++; }
            if (cur.tgt_hv     != savedNvs.tgt_hv)     { prefs.putFloat("tgt_hv", cur.tgt_hv); writtenKeys++; }
            if (cur.open_grd   != savedNvs.open_grd)   { prefs.putUInt("open_grd", cur.open_grd ? 1 : 0); writtenKeys++; }
            savedNvs = cur;

            portENTER_CRITICAL(&timerMux);
            nvsSaveInProgress = false;
            portEXIT_CRITICAL(&timerMux);
            nvsSaveRequested = false;

            portENTER_CRITICAL(&saveMux);
            if (now - lastSaveTime > 1500) pendingSave = false;
            portEXIT_CRITICAL(&saveMux);
            Serial.printf("[NVS] Saved %d changed key(s) safely with Wire/NVS lock.\n", writtenKeys);
          } else {
            nvsSaveRequested = false;
          }
        }
      }
    }

    if (deviceConnected && !hasCmd) {
      char txString[232];
      bool haveData = false;
      if (xSemaphoreTake(telemetryMutex, pdMS_TO_TICKS(10)) == pdTRUE) {
        float hvSnap = currentHvVolts;
        int bmv = currentBattMv;
        int bpct = currentBattPct;
        uint8_t chg = currentChgState;
        int remSec = getSessionRemainingSec();
        // CSV fields 1-28 unchanged (backwards-compatible); 29-30 appended:
        // ...,adaptPct,adaptSt
        snprintf(txString, sizeof(txString),
                 "%.2f,%.2f,%d,%.0f,%d,%d,%d,%.1f,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%.1f,%.2f,%d,%d,%d,%d,%d,%d,%d,%d,%u,%u\n",
                 telemetryData.tremorAcc, telemetryData.trackedHz, telemetryData.locked ? 1 : 0,
                 telemetryData.emdMs, telemetryData.intensityLimitUs, telemetryData.triggering ? 1 : 0,
                 telemetryData.triggering ? telemetryData.activePulseWidthUs : 0, hvSnap,
                 systemArmed ? 1 : 0, systemFault ? 1 : 0,
                 telemetryData.neuromodMode, telemetryData.standby ? 1 : 0,
                 telemetryData.paused ? 1 : 0, telemetryData.suspended ? 1 : 0,
                 bmv, bpct, (int)chg, remSec,
                 telemetryData.gyroMag, telemetryData.bandPwr, (int)telemetryData.domAxis,
                 (int)telemetryData.muxCh, telemetryData.jitterOn ? 1 : 0, telemetryData.adaptOn ? 1 : 0,
                 telemetryData.dacPresent ? 1 : 0, telemetryData.adcPresent ? 1 : 0,
                 telemetryData.senseTapMv, telemetryData.contactOk ? 1 : 0,
                 (unsigned)telemetryData.adaptPct, (unsigned)telemetryData.adaptSt);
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
          char errJson[180];
          snprintf(errJson, sizeof(errJson), "{\"fw\":\"%s\",\"deviceId\":\"%s\",\"err\":\"%s\"}", FIRMWARE_VERSION, deviceIdHex, errCopy);
          bleNotify(errJson);
        }
        faultAnnouncedBle = true;
      }
      if (sessionTimeoutNotifyPending) {
        sessionTimeoutNotifyPending = false;
        bleNotify("{\"event\":\"SESSION_TIMEOUT\",\"state\":\"PAUSED\",\"limitMin\":15}");
      }
      if (calDoneNotifyPending) {
        calDoneNotifyPending = false;
        char calJson[160];
        snprintf(calJson, sizeof(calJson),
                 "{\"event\":\"CAL_DONE\",\"deviceId\":\"%s\",\"peakHz\":%.2f,\"bandPwr\":%.2f,\"neuroHz\":%d}",
                 deviceIdHex, (float)calPeakHz, (float)calBaselinePower, (int)neuroFreqHz);
        bleNotify(calJson);
      }
      if (prcDoneNotifyPending) {
        prcDoneNotifyPending = false;
        float redPct = (prcWorstPwr > 1e-4f) ? (((float)prcWorstPwr - (float)prcBestPwr) / (float)prcWorstPwr) * 100.0f : 0.0f;
        char prcJson[168];
        snprintf(prcJson, sizeof(prcJson),
                 "{\"event\":\"PRC_DONE\",\"bestDeg\":%u,\"bestPwr\":%.2f,\"worstDeg\":%u,\"worstPwr\":%.2f,\"reductionPct\":%.0f}",
                 (unsigned)prcBestDeg, (float)prcBestPwr, (unsigned)prcWorstDeg, (float)prcWorstPwr, redPct);
        bleNotify(prcJson);
      }
      if (openLeadNotifyPending) {
        openLeadNotifyPending = false;
        char olJson[144];
        snprintf(olJson, sizeof(olJson),
                 "{\"event\":\"OPEN_LEAD\",\"state\":\"PAUSED\",\"senseMv\":%d}",
                 (int)senseTapMv);
        bleNotify(olJson);
      }
      static unsigned long lastAdaptMetaMs = 0;
      if (adaptMetaNotifyPending && (now - lastAdaptMetaMs >= 3000)) {
        adaptMetaNotifyPending = false;
        lastAdaptMetaMs = now;
        char metaJson[112];
        snprintf(metaJson, sizeof(metaJson),
                 "{\"adaptNw\":%d,\"nw\":[%u,%u,%u],\"adaptHw\":%d,\"actMa\":%.1f,\"actHv\":%.1f}",
                 adaptNerveWeight ? 1 : 0,
                 (unsigned)nerveWeightPct[0], (unsigned)nerveWeightPct[1], (unsigned)nerveWeightPct[2],
                 adaptHwMode ? 1 : 0, (float)activeCurrentMa, (float)activeHvVolts);
        bleNotify(metaJson);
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
  initDeviceIdentity();
  Serial.printf("[BLE] Advertising as %s (deviceId=%s)\n", bleDeviceName, deviceIdHex);
#if ESP_ARDUINO_VERSION >= ESP_ARDUINO_VERSION_VAL(4, 0, 0)
  BLE.begin(bleDeviceName);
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
  bleOtaDataChar = bleSvc.createCharacteristic(
      BLEUUID(CHARACTERISTIC_UUID_OTA_DATA),
      BLEProperty::Write | BLEProperty::WriteNR,
      BLEPermission::WriteOpen);
  bleOtaDataChar.onWrite([](BLECharacteristic &chr, const BLEConnInfo &conn) {
    size_t len = 0;
    const uint8_t *data = chr.getValue(&len);
    if (data && len > 0 && len <= OTA_CHUNK_BUF_SIZE) {
      portENTER_CRITICAL(&otaMux);
      if (!otaChunkPending) {
        memcpy(otaChunkBuf, data, len);
        otaChunkLen = len;
        otaChunkPending = true;
      }
      portEXIT_CRITICAL(&otaMux);
    }
  });
  bleServer.start();
  BLE.getAdvertising().addServiceUUID(BLEUUID(SERVICE_UUID));
  BLE.startAdvertising();
#else
  BLEDevice::init(bleDeviceName);
  pServer = BLEDevice::createServer();
  pServer->setCallbacks(new MyServerCallbacks());
  BLEService *pService = pServer->createService(SERVICE_UUID);
  pTxCharacteristic = pService->createCharacteristic(CHARACTERISTIC_UUID_TX, BLECharacteristic::PROPERTY_NOTIFY);
  pTxCharacteristic->addDescriptor(new BLE2902());
  pRxCharacteristic = pService->createCharacteristic(
      CHARACTERISTIC_UUID_RX,
      BLECharacteristic::PROPERTY_WRITE | BLECharacteristic::PROPERTY_WRITE_NR);
  pRxCharacteristic->setCallbacks(new MyRxCallbacks());
  pOtaDataCharacteristic = pService->createCharacteristic(
      CHARACTERISTIC_UUID_OTA_DATA,
      BLECharacteristic::PROPERTY_WRITE | BLECharacteristic::PROPERTY_WRITE_NR);
  pOtaDataCharacteristic->setCallbacks(new MyOtaDataCallbacks());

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

    if (processOtaTick()) {
      vTaskDelay(pdMS_TO_TICKS(5));
      continue;
    }

    if (deviceConnected && !hasCmd) {
      char txString[200];
      float hvSnap = safetyTaskRunning ? (float)currentHvVolts : 0.0f;
      snprintf(txString, sizeof(txString),
               "0.00,0.00,0,%.0f,%d,0,0,%.1f,0,1,%d,1,0,1,%d,%d,%d,%d,0.0,0.00,2,0,%d,%d,%d,%d,%d,%d\n",
               tau_emd * 1000.0f, (int)max_pulse_us, hvSnap, (int)neuromodMode,
               (int)currentBattMv, (int)currentBattPct, (int)currentChgState,
               (int)(SESSION_LIMIT_MS / 1000UL),
               jitterEnabled ? 1 : 0, adaptEnabled ? 1 : 0,
               mcp4728Present ? 1 : 0, ads1015Present ? 1 : 0,
               (int)senseTapMv, contactOk ? 1 : 0);
      bleNotify(txString);

      // Push exact boot-fault reason on connect (after brief settle) & every 5 s
      if ((!sentConnectFault && tickCount >= 2) || (tickCount % 10 == 0)) {
        char errCopy[96];
        getFaultReason(errCopy, sizeof(errCopy));
        if (errCopy[0] != '\0') {
          char errJson[180];
          snprintf(errJson, sizeof(errJson), "{\"fw\":\"%s\",\"deviceId\":\"%s\",\"err\":\"%s\"}", FIRMWARE_VERSION, deviceIdHex, errCopy);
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
  Wire.setClock(100000);
  Wire.setTimeOut(10); // Strictly below 30 ms hardware watchdog

  pinMode(BTN_EMD_INC, INPUT_PULLUP);
  pinMode(BTN_EMD_DEC, INPUT_PULLUP);
  pinMode(BTN_INT_INC, INPUT_PULLUP);
  pinMode(BTN_INT_DEC, INPUT_PULLUP);
  pinMode(PIN_USB_DET, INPUT);

  telemetryMutex = xSemaphoreCreateMutex();

  prefs.begin("tremor_cal", false);
  tau_emd = constrain(prefs.getFloat("tau_emd", 0.045f), TAU_MIN, TAU_MAX);
  neuromodMode = prefs.getUInt("neuromod", 0) ? 1 : 0;
  int bootCeil = activeMaxPulseCeiling();
  max_pulse_us = constrain(prefs.getInt("max_pulse", 100), MIN_PULSE_US, bootCeil);
  neuroFreqHz = (uint8_t)constrain((int)prefs.getUInt("neuro_freq", NEURO_FREQ_DEFAULT_HZ), NEURO_FREQ_MIN_HZ, NEURO_FREQ_MAX_HZ);
  jitterEnabled = prefs.getUInt("jitter", 0) ? 1 : 0;
  rampEnabled = prefs.getUInt("ramp", 0) ? 1 : 0;
  trackerMode = (uint8_t)constrain((int)prefs.getUInt("track", 0), 0, 2);
  adaptEnabled = prefs.getUInt("adapt", 0) ? 1 : 0;
  adaptIntervalSec = (uint16_t)constrain((int)prefs.getUInt("adapt_s", 60), 15, 600);
  adaptMultiKnob = prefs.getUInt("adapt_mk", 0) ? 1 : 0;
  adaptNerveWeight = prefs.getUInt("adapt_nw", 0) ? 1 : 0;
  adaptHwMode = prefs.getUInt("adapt_hw", 0) ? 1 : 0;
  int nerveDef = min((int)max_pulse_us, NEURO_MAX_PULSE_CEILING);
  nerveMaxPulseUs[0] = constrain(prefs.getInt("np0", nerveDef), MIN_PULSE_US, NEURO_MAX_PULSE_CEILING);
  nerveMaxPulseUs[1] = constrain(prefs.getInt("np1", nerveDef), MIN_PULSE_US, NEURO_MAX_PULSE_CEILING);
  nerveMaxPulseUs[2] = constrain(prefs.getInt("np2", nerveDef), MIN_PULSE_US, NEURO_MAX_PULSE_CEILING);
  fesPhaseDeg = (uint16_t)(prefs.getUInt("fes_phase", 270) % 360);
  uint8_t loadedPat = (uint8_t)constrain((int)prefs.getUInt("tpns_pat", 0), 0, 7);
  tpnsPattern = (loadedPat == 1) ? 0 : loadedPat;
  calBaselinePower = constrain(prefs.getFloat("cal_base", 0.8f), 0.25f, 10.0f);
  targetCurrentMa = constrain(prefs.getFloat("curr_ma", 8.0f), CURR_MIN_MA, CURR_MAX_MA);
  targetHvVolts = constrain(prefs.getFloat("tgt_hv", 80.0f), HV_TRIM_MIN_V, HV_TRIM_MAX_V);
  activeCurrentMa = targetCurrentMa;
  activeHvVolts = targetHvVolts;
  openLeadGuardEnabled = prefs.getUInt("open_grd", 1) ? true : false;
  snapshotCurrentNvs(savedNvs);
  Serial.printf("[NVS] Loaded: emd=%.0f ms, phase=%u deg, int=%d us (MED=%d RAD=%d ULN=%d), mode=%s (pat=%u), neuroHz=%d, jitter=%d, adapt=%d, curr=%.1fmA, tgtHv=%.1fV, openGrd=%d\n",
                tau_emd * 1000.0f, (unsigned)fesPhaseDeg, max_pulse_us,
                nerveMaxPulseUs[0], nerveMaxPulseUs[1], nerveMaxPulseUs[2],
                neuromodMode ? "NEURO" : "FES", (unsigned)tpnsPattern, (int)neuroFreqHz, (int)jitterEnabled, (int)adaptEnabled,
                (float)targetCurrentMa, (float)targetHvVolts, openLeadGuardEnabled ? 1 : 0);

  bool usbAtBoot = (digitalRead(PIN_USB_DET) == HIGH);
  bool btnSafeAtBoot = (digitalRead(BTN_EMD_INC) == LOW && digitalRead(BTN_EMD_DEC) == LOW);
  if (usbAtBoot || btnSafeAtBoot) {
    const char *reason = usbAtBoot ? "USB_SAFE_CHARGE (HV locked OFF)" : "BTN_SAFE_MODE (HV locked OFF)";
    Serial.printf("[CHG] %s\n", reason);
    runLatchedFaultBleLoop(reason, false);
  }

  initMax17048();
  initMcp4728();
  initAds1015();

  bool imuOk = (imu.beginI2C(BMI2_I2C_PRIM_ADDR) == BMI2_OK);
  if (imuOk) {
    imuI2cAddr = BMI2_I2C_PRIM_ADDR;
  } else {
    // Auto-fallback to alternate BMI270 I2C address 0x69 (SDO=HIGH breakouts)
    imuOk = (imu.beginI2C(BMI2_I2C_SEC_ADDR) == BMI2_OK);
    if (imuOk) {
      imuI2cAddr = BMI2_I2C_SEC_ADDR;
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
  emsTimer = timerBegin(EMS_TIMER_HZ);
  timerAttachInterrupt(emsTimer, &onEmsTimer);
  timerAlarm(emsTimer, 1, true, 0);
#else
  emsTimer = timerBegin(0, 800, true); // 80 MHz / 800 = 100 kHz (10 µs tick)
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
