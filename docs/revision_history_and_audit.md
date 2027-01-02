# Revision History & Safety Audit Summary (V4 → V8.6.3-TPNS)

Imported from the **ESP32 Tremor Detection and Cancellation** engineering thread (`1e182ffd35b6e558`).

## Hardware Evolution
- **V4 → V5:**
  - Migrated MCU to **Seeed Studio XIAO ESP32S3 Plus**.
  - Replaced slow optocouplers (`H11A1`) with dual **IRS2004** 200 V half-bridge gate drivers (~520 ns built-in dead time, 3.3 V logic compatible).
  - Moved to an **all-N-channel H-bridge** (`4× FQD12N20`) powered from a **TPS61040 +12 V auxiliary boost** and **MAX1771 80 V boost** with a ~24 mA constant-current limiter (`FQD12P20` / `MMBTA92` / `27 Ω`).
  - Moved `HV_SENSE` to `D10` (`GPIO 9` / `ADC1_CH8`) to avoid ESP32-S3 ADC2 conflicts when BLE/Wi-Fi is active, and moved `BOOST12_EN` to edge half-hole `D16` (`GPIO 10`).
  - Relocated Intensity buttons off UART `D6`/`D7` (`GPIO 43`/`44`) to boot-safe edge half-holes `D11` (`GPIO 38`) and `D12` (`GPIO 39`) with 1 kΩ series resistors (`R28`–`R31`).
  - Added hardware **USB-C VBUS safety lockout** on `D13` (`GPIO 40` / `USB_DET`), updated divider `R33` from `200 kΩ` to `150 kΩ` (`R32 = 100 kΩ`) so `5.25 V` max USB yields `3.15 V` (`< 3.3 V` rail, cleanly above `VIH`).
  - Routed PCB rev A (`72 × 52 mm`, 2-layer, 1.6 mm FR-4, 1 oz) with `BAT+`/`BAT-` routed to underside pads.

- **PCB rev B (V6 Production Fix Pass — `54 × 40 mm`, 2-layer, double-sided, KiCad 10.0):**
  - Replaced custom `U5` with official Seeed Studio `XIAO-ESP32-S3-Plus-SMD` footprint (`(120.407, 91.876)`, `180°`), routed underside `BAT+` (`pad 32`) / `BAT-` (`pad 33`) directly to `VBAT` / `GND`, removed redundant `3 × 5 mm` `Edge.Cuts` cutout, and moved `HV_SENSE`, `HV_SHDN`, `DRV_EN`, and `SDA` vias clear of extra edge half-hole pads (`D15`, `D18`, `D19`).
  - Fixed `SW2`–`SW5` (`Omron B3F-1000`) button pinout from the internally shorted `6.5 mm` X-axis to the switched `4.5 mm` Y-axis (`pads 1 & 3 = B1..B4`, `pads 2 & 4 = GND`).
  - Widened high-current boost primary traces (`VBAT`, `SW_HV`, `CS`) from `0.4 mm` to `0.8–1.0 mm` trunks (necking down only where IC/HV pin clearances require).
  - Replaced `C5` BOM part (`Panasonic EEU-FR1E100`, 25 V) with verified **`Nichicon UVZ2C100MPD`** (`10 µF, 160 V, 105 °C`, Ø 8 mm, 3.5 mm pitch; DigiKey `493-1388-ND`).
  - Resolved all GND stitching/unconnected items (`9 → 0`), all starved thermals (`8 → 0`), all courtyard overlaps (`3 → 0` via `L1`, `U1`, `D5`, `R22` nudges), all silkscreen warnings (`292 → 0`), and both dangling vias (`2 → 0`).
  - Exported updated CPL (`V6_Tremor_revB-CPL.csv` / `V5_Tremor_revB-CPL.csv`), V6 rev B supplier BOM (`bom_v6_revB_suppliers.csv`), 2-layer Gerbers + drills (`hardware/gerbers/revB_2layer_v6/`), assembly PDFs, and full placement table (`docs/v6_revB_release_and_positions.md`).

## Hardened Firmware Fixes Verified in V6 (`esp32s3_xiao_tremor_v6.ino`)
1. **Glitch-Free Power Sequencing:** Output levels (`HV_SHDN = HIGH`, `DRV_EN = LOW`, `BOOST12_EN = LOW`, `IN_A/IN_B = LOW`) are written *before* calling `pinMode(..., OUTPUT)`.
2. **Dedicated 5 ms HV & Watchdog Safety Task (`vSafetyTask`):** Started on Core 0 (Priority 3) *before* `initPowerRails()` so the 80 V rail and `USB_DET` are continuously monitored during soft-start and BLE init.
3. **Single-Owner ADC Reads:** `vSafetyTask` is the sole caller of `analogReadMilliVolts(PIN_HV_SENSE)`; `initPowerRails()` polls `currentHvVolts` and `systemFault` instead of making concurrent ADC reads.
4. **Strict 40 Hz Maximum Pulse Rate:** `onEmsTimer()` always waits out the full `periodTicks` (2500 ticks = 25 ms) before resetting `tick = 0`, preventing 100 Hz re-triggers when `emsBurstActive` drops and resumes quickly.
5. **Graceful Biphasic Pair Completion & 500 µs Hard Ceiling:** Once started (`tick > 0`), normal stops finish the active biphasic pair cleanly so charge balance is preserved; faults/watchdog/NVS aborts cut off immediately. `latchedWidth` is clamped to `MAX_PULSE_CEILING / 10` (50 ticks = 500 µs) in ISR, and NVS loads in `setup()` are bounded with `constrain()`.
6. **Refractory Period Preserved Across NVS Saves:** If an NVS flash save (`nvsSaveInProgress`) occurs during the post-pulse refractory window (`!pulsePairActive && tick > 0`), `tick` continues counting up to `periodTicks` instead of resetting early.
7. **Core-Agnostic Atomic GPIO Register Writes:** Uses `#include "soc/gpio_reg.h"` with `REG_WRITE(GPIO_OUT_W1TS_REG, ...)` and `REG_WRITE(GPIO_OUT_W1TC_REG, ...)` for compatibility with ESP-IDF 5.x / Arduino-ESP32 v3.x.
8. **BLE Concurrency Safety:** `deviceConnected` is declared `volatile bool`, `xSemaphoreGive(telemetryMutex)` is called immediately after `snprintf()` before `setValue()`/`notify()`, and the unused `pRxCharacteristic` variable was removed.

## Firmware Evolution: V7 → V8.0.0 → V8.1.0 (`esp32s3_xiao_tremor_v8.ino`)
- **V7.0.0 — Dual-Mode Neuromodulation & BLE Command Channel:**
  - Added **Neuromodulation Mode** (Neupulse-style 10 Hz rhythmic median-nerve entrainment, `1.0 s ON / 2.0 s OFF` duty cycle, SPLL running in background for telemetry) toggleable via 2 s dual-EMD hold (`SW2 + SW3`) or BLE.
  - Wired up the Nordic UART **RX command channel** (`MODE`, `EMD`, `INT`, `GET`, `PING`, `HELP`) with Arduino-ESP32 v2/v3 and v4.0+ (`<BLE.h>`) support, extending CSV telemetry to 12 fields (`mode`, `standby`).
- **V8.0.0 — Neuromodulation Clinical Safety & BLE Robustness Pass:**
  - Fixed `EMD,<ms>` BLE range-check unit bug (`ms * 1000.0f` rejected all valid millisecond inputs).
  - Protected `cmdBuf`/`cmdPending` with a `portMUX_TYPE cmdMux` spinlock between the NimBLE host callback and `vTelemetryTask`, and marked `tau_emd` and `max_pulse_us` `volatile`.
  - Made Neuromodulation pulse width titratable via `max_pulse_us` (resetting to the Houlgreave 2024 recommended `200 µs` on every entry into NEURO mode) so `INT+`/`INT−` and BLE `INT,<us>` control comfort on the fixed-24 mA hardware.
  - Added a `2.0 s OFF` grace window before the first NEURO burst on boot/mode-switch, fixed contradictory `standby` reporting in NEURO mode, switched single-button EMD steps to fire on release so the 2 s dual-EMD toggle never shifts `tau_emd`, added `BLEProperty::WriteNR` / `PROPERTY_WRITE_NR` for standard NUS mobile apps, guarded `bleNotify()` with `deviceConnected`, and required explicit `MODE,TOGGLE`.
- **V8.1.0 — BLE Soft Pause (`PAUSE`) & Full HV Suspend (`SUSPEND` / `RESUME`):**
  - Added **`PAUSE[,0|1|TOGGLE]`** (soft pause: gates stimulation off cleanly while keeping the 80 V rail armed for instant resume; resets FES standby / NEURO 2 s grace window).
  - Added **`SUSPEND[,0|1]`** (full HV suspend: waits up to 5 ms for any in-flight biphasic pair to finish for charge balance, clamps H-bridge LOW, disarms, and powers down `DRV_EN`, `HV_SHDN`, and `BOOST12_EN` while BLE and IMU telemetry stay live).
  - Added **`RESUME`** to recover from Pause or re-run `initPowerRails()` soft-start (`70–85 V` verification) from Suspend. Strictly refuses to clear a latched `systemFault` or arm while `PIN_USB_DET == HIGH`.
  - Extended `GET` JSON and BLE CSV telemetry to 14 fields (`...,neuromodMode,standby,paused,suspended`); neither `paused` nor `suspended` is persisted to NVS so power-cycling always boots cleanly.
  - **Arduino-ESP32 v4.0.0 BLE GATT Fix:** Updated notify-only TX characteristic creation to use `BLEPermission::None` instead of `BLEPermission::ReadOpen` (v4.0.0 strictly validates property/permission pairs and previously dropped the TX characteristic from the GATT table).
- **Standalone BLE Bench Emulator (`firmware/esp32s3_xiao_tremor_v8_emu/`, `V8.1.0-EMU`):**
  - Runs on a bare XIAO ESP32S3 over USB-C with all HV/driver GPIOs permanently locked OFF, synthesizing a drifting `~5.8 Hz` tremor waveform, FES/NEURO stimulation bursts, HV rail ramp/decay, and `EMU,TREMOR|QUIET|FAULT|CLEAR` bench test commands.
- **Companion Applications (`apps/wearos_tremor/` & `apps/android_tremor/`):**
  - **Tremor Watch (Wear OS, Kotlin + Wear Compose):** Standalone Pixel Watch app (`com.tremoresp32.wear`) with `connectedDevice` foreground BLE service, Controls (`Pause`/`Suspend`/`Resume`/`Mode`), Live 20 Hz Waveform Graph, and Intensity/EMD Tuning; verified on Pixel Watch 4.
  - **Tremor Control (Android Phone, Kotlin + Material 3):** Phone companion app (`com.tremoresp32.phone`) with full dashboard controls, 12 s live 20 Hz waveform, and streaming local CSV diagnostic recording exported to `Documents/TremorESP32/` with `FileProvider` Share & Delete; verified on Android hardware.

## Hardware Evolution: Rev C → Rev D → Rev E Stacked
- **V6 Compact / Rev C (`39 × 33 mm`, 4-layer):** Slimmed BLE-only redesign (`In1.Cu` GND, `In2.Cu` VBAT_SW) with soft-power P-FET latch, `2.5 mm` TENS jack, MLCC HV bulk bank, and `C18` (`1 nF`) `HV_FB` filter across `R6`.
- **TPNS 3-Ch PhotoMOS Mux Add-On (`30 × 25 mm`):** Plug-in board using `2× AQW214S / TLP222G-2` (`400 V`) bidirectional PhotoMOS relays on `D6`/`D7`/`D14` (`MED`/`RAD`/`ULN`) with break-before-make switching.
- **Rev D (`54 × 40 mm`, 2-layer):** Updates V6 Rev B with `R9 = 68 Ω` (`~9.5 mA`, FDA-range peak current) and repositioned `C16` (`1 nF`) `FBHV` filter (`0` DRC errors).
- **Rev D Compact Expanded (`54 × 43 mm`, 4-layer):** Single-board all-in-one TPNS revision integrating `R9 = 68 Ω`, 3-ch `AQW214S` PhotoMOS mux + `3× 2.5 mm` jacks, `MCP4728` + `TLV2372` + `R34` (`150 kΩ`) programmable current/HV trim, and `ADS1015` + `BAT54S` open-lead sensing (`0` DRC errors).
- **Rev E Stacked Two-PCB TPNS (`46 × 38 mm`, 2L LV Top + 4L HV Bottom):** Splits MCU/IMU/power logic (`RevE_LV_Top`, 2L) from the `80 V` boost/H-bridge/mux (`RevE_HV_Bottom`, 4L) via `2× 1×10` `2.54 mm` headers with **zero `80 V` traces crossing the stack**, fail-safe pull-downs on Board B, and complete JLCPCB manufacturing pack (`Gerbers`, `BOM`, `CPL`).

## Firmware Evolution: V8.2.8 → V8.3.0-TPNS → V8.6.0-TPNS (`esp32s3_xiao_tremor_v8_4_tpns.ino`)
- **V8.2.8 (Production, non-mux V6):** Added `5–20 Hz` (`1 Hz` step) NEURO frequency control, `MAX17048` battery/charging telemetry + boot-time Safe Charge Mode, non-resetting 15-minute session timer, and always-on BLE boot-fault/runtime-fault diagnostics.
- **V8.3.0-TPNS:** Added break-before-make PhotoMOS mux switching (`MODE,TPNS2`, `MODE,TPNS3`, `MUX,MED|RAD|ULN|OFF|AUTO`).
- **V8.4.0–V8.5.1-TPNS:** Added anti-habituation `JITTER` (`±35%`, `≥ 25 ms` floor), `10 s` Goertzel FFT postural-hold calibration (`CAL`), per-nerve `INT_CH` comfort ceilings (`MED`/`RAD`/`ULN`), closed-loop `ADAPT` scaling (`0–100%`), `GET_SUM` session summaries, unique eFuse MAC `deviceId`, explicit `PHASE,<0-359>` angle control, `MODE,TPNS_PHASE` (gated `≤ 8 Hz`), and **SHA-256 verified BLE OTA** (`default_8MB.csv`, HV suspend lockout during flashing).
- **V8.6.0-TPNS (Rev D/E Drivers, Code Audit & `5 µs` Resolution):**
  - Auto-detects `MCP4728` (`0x60`: `CURR,<0.5-10.0>`, `HV,<74-80>`) and `ADS1015` (`0x48`: `OPENLEAD,0|1|TOGGLE` auto-pause) on single-owner `Wire`, extending BLE CSV to **28 fields** (backwards-compatible with Rev B).
  - **Code Audit Safety & Concurrency Fixes (zero compiler warnings):** Fixed `onEmsTimer()` IRAM placement (`section(".iram1.onEmsTimer")`); synchronized `max_pulse_us` and `nerveMaxPulseUs[]` (enforcing `40 µs` gentle start and fixing physical `INT+/-` buttons); enforced single-owner Core 1 mux switching and `setMuxPinsAllOff()` in `enterHvSuspend()`; lowered I2C timeout to `10 ms` @ `400 kHz` (`< 30 ms` watchdog); aligned `ADS1015` sampling to active pulse windows to prevent inter-pulse aliasing false pauses; guarded cross-core save/stats state with `saveMux`/`statsMux`; persisted `calBaselinePower` (`"cal_base"`); added `tpnsStepResetPending`; fixed dual-EMD hold and `TPNS_PHASE` single-button adjustment; deduplicated `processOtaTick()`; added `6 ms` pacing & trailing `\n` framing in `bleNotify()`; and split `GET` into 4 compact MTU-safe JSON lines (including `medUs`/`radUs`/`ulnUs`, `jitter`, `adapt`) with numeric `EMD`/`INT` ACKs.
  - **`5 µs` Pulse-Width Graduation Below `60 µs`:** Keeps the proven `100 kHz` (`10 µs`) H-bridge ISR timer (avoiding Core 1 starvation) with `uint32_t` period/watchdog counters and exact symmetric `esp_rom_delay_us()` sub-tick trimming on the two pulse-end edges (`5 µs` steps below `60 µs`: `20, 25, 30, 35, 40, 45, 50, 55, 60`, then `10 µs` steps `70..500 µs`, preserving exact `25 ms` refractory floor and `30 ms` watchdog).
  - **`ADAPT` `20 µs` Floor & Reset Fix:** Closed-loop `ADAPT` scaling now floors at `20 µs` (`MIN_PULSE_US`, `20%` scale minimum — never silently drops stimulation to `0%`) and resets to `100%` (clearing the rolling tremor-power accumulator) on mode/pattern switch, `RESUME`, or manual `INT`/`INT_CH`/physical button adjustment.
  - **`180 µs` Wrist Neuromodulation Ceiling:** Added `NEURO_MAX_PULSE_CEILING = 180` across firmware (`INT`, `INT_CH`, physical buttons, NVS load, `vControlTask`, and defense-in-depth `onEmsTimer()` ISR clamp) and companion apps (Web, Android Phone, Wear OS), capping `NEURO` and all `TPNS` wrist-nerve modes at `180 µs` while keeping forearm `FES` at `500 µs`.
  - **4 Optional Prototype Methodologies (Firmware + Web/Phone/Watch):**
    1. **Trapezoidal Burst Ramp (`RAMP,0|1|TOGGLE`):** Optional `250 ms` ramp-in / ramp-out inside `NEURO`/`TPNS`/`CR` `1 s ON` windows (`1 µs` sub-tick smoothness, default OFF, NVS `"ramp"`).
    2. **Gyro-Fused & BMFLC Tracker (`TRACK,SPLL|GYRO|BMFLC`):** Optional 6-axis accel+gyro tracking and `17`-bin (`3.5–11.5 Hz`) incremental-oscillator BMFLC multi-tone phase tracker (default `SPLL`, NVS `"track"`).
    3. **Automated Phase-Response Curve Sweep (`PRC` / `PRC_ABORT`):** `32 s` sweep across `0°–315°` in `45°` steps (`0.5 s` settle + `3.5 s` measure) in `FES`/`TPNS_PHASE` that auto-locks onto the minimum-tremor phase and emits `PRC_DONE`.
    4. **Coordinated Reset (`MODE,TPNS_CR`), Stochastic Resonance (`MODE,TPNS_SR`), & TAPS Alternating Bursts (`MODE,TPNS_TAPS`):** Randomized `3 ON / 2 silent` 3-nerve CR sequence, random-interval gentle sub-motor SR (`≤ 60 µs`, `≥ 25 ms`), and tremor-frequency alternating `MED ↔ RAD` bursts (`40 Hz` max, all preserving `180 µs` wrist cap & break-before-make PhotoMOS safety).

- **V8.6.1-TPNS (Response-Aware `ADAPT v2.0` — `#13–#16`):**
  - Replaced the coarse `60 s` `±20%` timer with a dual-EMA fast-attack/slow-decay controller (`adaptShortEma` `τ ≈ 1 s` + `adaptFastEma` `τ ≈ 3 s`, `5%`/`10%` micro-steps, `5 µs`-rounded output, `ADAPT_SEC,15-600`).
  - Added rhythmic `OFF`-window sampling (skipping `ON` + `250 ms` ring-down), settle-aware `ΔPwr` `HOLD`/`BACKOFF` guard (`±15%`), broadband artifact gating + `4× ref` outlier cap + `BMFLC`/`SPLL` narrowband purity weighting, and auto-blended session baseline (`65%` live / `35%` `cal_base`).
  - Extended BLE CSV to **30 fields** (**32-column** exported CSV with `adaptPct` & `adaptSt` live at 20 Hz) and added color-coded live `ADAPT v2.0` readouts across Web, Android Phone, and Wear OS.
- **V8.6.2-TPNS (Multi-Knob `ADAPT`, App Controls & Placement Guide — `#17` & `#19`):**
  - Added optional **`ADAPT_MK,0|1|TOGGLE`** (NVS `"adapt_mk"`, default `OFF`): extends rhythmic `OFF` rest `2 → 4 → 6 s` at `≤ 60%` (snaps to `2 s` on flare), habituation countermeasure (`Jitter` then `FREQ ±1 Hz` within `8–14 Hz`), live `±15°` micro-PRC dither in `FES`/`Phase Alt` (auto-restored on pause/abort), and live `TAPS Alt` rate tracking (`τ ≈ 15 s`, `3.5–6.25 Hz`).
  - Added **`ADAPT_FB,STRONG|WEAK`** (`±10%`, `adaptRef × 1.15 / × 0.85`, resets `adaptOffSec = 2` on `WEAK`) and appended `adaptSec`/`adaptMk`/`adaptOff` to `GET` JSON Line 1 (under macOS `175 B` MTU).
  - Updated **Rev E HV Bottom BOM `L2`** to **`C55381767`** (`jieerrui PNR5040-330-M`, `33 µH`, `1.35 A`, `5040`) and added **Rev E 3D TPU case** exports.
  - Updated companion apps with `Multi-Knob`, `Off Xs`, `Decay` (`15/30/60/120 s`), `Too Strong (−10%)` / `No Effect (+10%)`, dashed teal **`Adapt %`** live-graph overlay (Web & Phone), and **Page 3: Electrode Placement Guide** (all 3 apps).
- **V8.6.3-TPNS (Per-Nerve Weighting & Rev E Hardware-Level Adaptation — `#14` & `#18`):**
  - Added optional **`ADAPT_NW,0|1|TOGGLE`** (NVS `"adapt_nw"`, default `OFF`): tracks post-burst `OFF`-window tremor power per nerve (`MED`/`RAD`/`ULN`) in `TPNS 2-Ch / 3-Ch / CR 3-Ch` and gently biases weights (`70–115%`, slew `≤ 3%/cycle`, clamped `≤ 100%` comfort ceiling).
  - Added optional **`ADAPT_HW,0|1|TOGGLE`** (NVS `"adapt_hw"`, requires `MCP4728`): **current-first scaling** on DAC A (`0.5–targetCurrentMa`, holding PW constant) and **dynamic HV headroom tracking** on DAC B + `ADS1015` `SENSE_TAP` (`74–targetHvVolts V`, instant snap back on open-lead/disable, DAC writes gated outside `pulsePairActive`).
  - Added 5th MTU-safe `GET` JSON line (`adaptNw`, `nw`, `adaptHw`, `actMa`, `actHv`) + throttled (`≥ 3 s`) live push, plus Web (with Demo Mode), Android Phone, and Wear OS controls & guide updates.

## Companion Apps (2026-12-29 → 2027-01-02 Parity Pass)
- **Web Bluetooth App (`apps/web_tremor/`):** Zero-install single-page HTML/JS app for Windows & macOS (Chrome, Edge, Brave) hosted on GitHub Pages with full Android parity, `180 B`-chunk SHA-256 BLE OTA, live TX/RX console, and offline Demo Mode (with fixed `00:00` session timeout auto-pause).
- **Shared UX Upgrades (Web, Android Phone & Wear OS):**
  - 3-way top-level therapy mode selector (**`FES` | `NEURO` | `TPNS`**) that hides/greys out irrelevant options per mode and hides `TPNS` on legacy non-TPNS firmware.
  - **Mux-color-coded live 20 Hz graph** (`MED` Amber, `RAD` Pink, `ULN` Green) + dashed teal **`Adapt %`** overlay (Web & Phone).
  - **5-slot custom Presets** with safe `90 ms`-paced multi-packet recall (+ JSON export/import on Web).
  - **3-page Guide** tab/page covering **Controls Reference**, **Modes & Benefits**, and **Electrode Placement** (plus Rev E drivers, graph colors, and safety controls).
  - **`5 µs` pulse-width graduation below `60 µs`** and immediate `GET` sync for `medUs`/`radUs`/`ulnUs`.
