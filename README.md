# Tremor ESP32

**Tremor ESP32** is an open-source wearable neurostimulation research prototype built around the **Seeed Studio XIAO ESP32-S3 Plus**, a **BMI270** 6-axis IMU, and an **80 V, 24 mA hardware current-limited, charge-balanced biphasic output stage** with multi-layer safety protections (USB-C galvanic isolation lockout, continuous HV rail monitoring, and a 30 ms hardware ISR watchdog).

Controlled via companion **Android Phone** and **Wear OS Watch** Bluetooth LE apps with live diagnostic graphing, a non-resetting 15-minute session timer, and local CSV export, the platform supports:

- **Closed-Loop FES Mode** — real-time 3-axis bandpass filtering + phase-locked loop (SPLL) tracking involuntary **3.5–12 Hz** hand oscillations and firing electromechanical-delay-compensated antagonist muscle pulses (aimed at **essential tremor** and **Parkinsonian rest tremor**).
- **Neuromodulation Mode** — rhythmic **5–20 Hz** (default `10 Hz`) transcutaneous median-nerve stimulation at the volar wrist (`1 s ON / 2 s OFF`), inspired by University of Nottingham / Neupulse entrainment research for exploring non-invasive suppression of **Tourette syndrome tics / urge-to-tic intensity** and tremor modulation.
- **Experimental TPNS Array Mode** (`v8_tpns_mux` + `tpns_mux_addon`) — time-multiplexed **2- or 3-nerve** alternating wrist stimulation (`Median ↔ Radial` or `Median → Radial → Ulnar`) using galvanically isolated `400 V` PhotoMOS relays.

> **Disclaimer:** This is an open-source hardware, firmware, and software research prototype — **not** a certified, regulated, or clinically approved medical device. Always test with dummy load resistors before any skin contact, never connect electrodes while charging via USB, and never place electrodes across the chest, neck, head, or broken skin.

---

## Repository Structure

```text
.
├── hardware/
│   ├── v6_revB/                  # V6 Rev B PCB (54×40 mm 2-layer, verified on bench)
│   ├── v6_compact/               # V6 Compact / Rev C PCB (39×33 mm 4-layer, soft-power)
│   ├── tpns_mux_addon/           # Plug-in 3-Ch PhotoMOS TPNS wrist array mux
│   └── charging_circuit_option/  # External TP4056 + MAX17048 + USB_DET OR-gate option
├── firmware/
│   ├── esp32s3_v8_production/    # V8.2.8 active firmware (FES + NEURO 5–20 Hz, 15m timer)
│   ├── esp32s3_v8_tpns_mux/      # V8.3.0-TPNS firmware (PhotoMOS array multiplexing)
│   └── esp32s3_v8_emulator/      # V8.2.0-EMU bench emulator (no HV hardware required)
├── apps/
│   ├── android_phone/            # "Tremor Control" — Android phone app (Jetpack Compose)
│   └── wearos_watch/             # "Tremor Watch" — Wear OS companion app
└── docs/
    ├── images/                   # Illustrated FES & Neuromodulation electrode placement diagrams
    ├── v6_engineering_guide.md
    ├── v6_revB_build_guide.md
    ├── v6_revB_operating_manual.md
    ├── v6_revB_release_and_positions.md
    └── revision_history_and_audit.md
```

---

## Hardware Variants

| Folder | Description | Key Features |
| :--- | :--- | :--- |
| [`hardware/v6_revB/`](hardware/v6_revB/) | **V6 Rev B** (`54 × 40 mm`, 2-layer) | Hand-assembled & bench-verified design. Includes `SW1` slide switch, `SW2–SW5` tuning buttons, `MKDS 1.5/2` output terminal, and **`C16` (`1 nF 50 V`)** `FBHV` noise filter across `R6`. |
| [`hardware/v6_compact/`](hardware/v6_compact/) | **V6 Compact / Rev C** (`39 × 33 mm`, 4-layer) | Ultra-slim 4-layer redesign (`In1.Cu` GND, `In2.Cu` VBAT_SW). Adds soft-power P-FET latch, `2.5 mm` TENS jack, MLCC HV bulk bank (`C5A–C5C`), removes tactile buttons (BLE-only control), and includes **`C18` (`1 nF 50 V`)** `HV_FB` filter across `R6`. |
| [`hardware/tpns_mux_addon/`](hardware/tpns_mux_addon/) | **TPNS 3-Ch PhotoMOS Mux Add-On** (`30 × 25 mm`, 2-layer / stripboard) | Plugs onto **V6 Rev B** with zero PCB modifications (`J2` HV + `D6`, `D7`, `D14`, `GND`). Uses `2× AQW214 / TLP222G-2` dual `400 V` bidirectional PhotoMOS relays for alternating `MED`, `RAD`, `ULN` stimulation. |
| [`hardware/charging_circuit_option/`](hardware/charging_circuit_option/) | **External TP4056 + MAX17048 Charging Option** | Optional wiring guide to charge via an external reduced-current TP4056 module while preserving 5 ms `PIN_USB_DET` HV lockout via a 2-diode OR-gate and live fuel-gauge telemetry via `MAX17048`. |

> **Important Note on `C16` (Rev B) / `C18` (Rev C):** Bench bring-up showed that `MAX1771`'s fast PFM comparator can false-trigger on switching noise along the `FBHV`/`HV_FB` trace, causing startup overshoot past `95 V`. Adding a **`1 nF` `50 V` C0G/X7R capacitor** directly across **`R6` (`10 kΩ`)** locks the rail cleanly at **`79.2 V`**. Re-export Gerbers/BOM/CPL after refilling zones in KiCad (`B`) before ordering new boards.

---

## Firmware Variants

Each firmware folder is self-contained with its own `platformio.ini` (and Arduino IDE-compatible `.ino` filename).

| Folder | Version | Target | Highlights |
| :--- | :--- | :--- | :--- |
| [`firmware/esp32s3_v8_production/`](firmware/esp32s3_v8_production/) | `V8.2.8` | V6 Rev B & V6 Compact | Production firmware. 3-axis gravity-removed FES SPLL (`3.5–12 Hz`), **NEURO mode (`5–20 Hz`, `1 Hz` steps)**, `20–500 µs` (`10 µs` steps) intensity, **non-resetting 15-minute session timer**, `MAX17048` auto-detect + `PIN_USB_DET` charge telemetry, always-on BLE boot-fault diagnostics, and `500 ms` HV boot settle. |
| [`firmware/esp32s3_v8_tpns_mux/`](firmware/esp32s3_v8_tpns_mux/) | `V8.3.0-TPNS` | V6 Rev B + `tpns_mux_addon` | Extends `V8.2.8` with **break-before-make PhotoMOS mux switching** on `D6`/`D7`/`D14`. Adds `MODE,TPNS2` (`MED ↔ RAD`), `MODE,TPNS3` (`MED → RAD → ULN`), and `MUX,MED\|RAD\|ULN\|OFF\|AUTO` bench commands. |
| [`firmware/esp32s3_v8_emulator/`](firmware/esp32s3_v8_emulator/) | `V8.2.0-EMU` | Bare XIAO ESP32-S3 | Simulates tremor, SPLL lock, HV rail, and battery telemetry over BLE with **no HV board or IMU connected** — ideal for app development and testing. |

### Build & Flash (PlatformIO)
```powershell
# Production V8.2.8
pio run -d firmware/esp32s3_v8_production -t upload

# TPNS Mux V8.3.0-TPNS
pio run -d firmware/esp32s3_v8_tpns_mux -t upload

# Bare-board BLE Emulator
pio run -d firmware/esp32s3_v8_emulator -t upload
```

---

## Companion Android Applications

Both apps share a custom slate-navy & teal **tremor-wave → biphasic-pulse** adaptive launcher icon and connect over Nordic UART BLE (`6E400001-B5A3-F393-E0A9-E50E24DCCA9E`).

| Folder | App Name | Features |
| :--- | :--- | :--- |
| [`apps/android_phone/`](apps/android_phone/) | **Tremor Control** (Android Phone) | Live tremor & pulse graph, `32.sp` held **15-minute session countdown**, Pause / Suspend HV / Resume / Mode toggle, **`20–500 µs` (`10 µs` step)** intensity slider, **EMD slider in FES** / **`5–20 Hz` Frequency slider in NEURO**, battery/charging status, boot-fault banner, and **19-column local CSV session recording**. |
| [`apps/wearos_watch/`](apps/wearos_watch/) | **Tremor Watch** (Wear OS) | Wrist-ready live graph, compact `MM:SS` session countdown, Pause / Suspend HV / Resume / Mode controls, `20–500 µs` intensity stepper, **EMD stepper in FES** / **`5–20 Hz` Frequency stepper in NEURO**, and battery/charging readout. |

### Build (Gradle)
```powershell
# Android Phone APK + unit tests
cd apps/android_phone
./gradlew assembleDebug testDebugUnitTest

# Wear OS Watch APK + unit tests
cd apps/wearos_watch
./gradlew assembleDebug testDebugUnitTest
```

---

## Electrode Placement Diagrams

- **FES Mode (Dorsal Forearm Extensors):** [`docs/images/electrode_placement_fes.jpg`](docs/images/electrode_placement_fes.jpg)
- **Neuromodulation Mode (Volar Wrist Median Nerve):** [`docs/images/electrode_placement_neuromod.jpg`](docs/images/electrode_placement_neuromod.jpg)

---

## Safety Architecture (Preserved Across All Production Builds)
1. Safe output levels (`HV_SHDN = HIGH`, `DRV_EN = LOW`, `BOOST12_EN = LOW`, `IN_A/IN_B = LOW`) written *before* `pinMode(..., OUTPUT)`.
2. `PIN_USB_DET` galvanic-isolation lockout latches HV OFF within `5 ms` whenever USB VBUS is present.
3. Dedicated `vSafetyTask` (Core 0, Priority 3, `5 ms`) owns `analogReadMilliVolts(PIN_HV_SENSE)`.
4. `30 ms` hardware ISR watchdog (`onEmsTimer()`) clamps both H-bridge inputs low if `vControlTask` stalls.
5. Biphasic pulse width hard-clamped `≤ 500 µs` with full `≥ 25 ms` (`40 Hz` max) refractory period.
6. NVS flash writes locked behind `!emsBurstActive && !pulsePairActive` with `nvsSaveInProgress = true`.
