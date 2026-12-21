# Revision History & Safety Audit Summary (V4 → V8.1.0)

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
