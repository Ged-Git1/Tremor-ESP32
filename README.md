# Tremor ESP32

**Tremor ESP32** is an open-source wearable neurostimulation research prototype built around the **Seeed Studio XIAO ESP32-S3 Plus**, a **BMI270** 6-axis IMU, and an **80 V, 24 mA hardware current-limited, charge-balanced biphasic output stage** with multi-layer safety protections (USB-C galvanic isolation lockout, continuous HV rail monitoring, and a 30 ms hardware ISR watchdog).

Controlled via companion **Android Phone** and **Wear OS Watch** Bluetooth LE apps with live diagnostic graphing, a non-resetting 15-minute session timer, and local CSV export, the platform supports:

- **Closed-Loop FES Mode** — real-time 3-axis bandpass filtering + phase-locked loop (SPLL) tracking involuntary **3.5–12 Hz** hand oscillations and firing electromechanical-delay-compensated antagonist muscle pulses (aimed at **essential tremor** and **Parkinsonian rest tremor**).
- **Neuromodulation Mode** — rhythmic **5–20 Hz** (default `10 Hz`) transcutaneous median-nerve stimulation at the volar wrist (`1 s ON / 2 s OFF`), inspired by University of Nottingham / Neupulse entrainment research for exploring non-invasive suppression of **Tourette syndrome tics / urge-to-tic intensity** and tremor modulation.
- **Experimental TPNS Array Mode** (`v8_tpns_mux` + `tpns_mux_addon`) — time-multiplexed **2- or 3-nerve** alternating wrist stimulation (`Median ↔ Radial` or `Median → Radial → Ulnar`) using galvanically isolated `400 V` PhotoMOS relays.

> **Disclaimer:** This is an open-source hardware, firmware, and software research prototype — **not** a certified, regulated, or clinically approved medical device. Always test with dummy load resistors before any skin contact, never connect electrodes while charging via USB, and never place electrodes across the chest, neck, head, or broken skin.

### Quick Downloads & Live Web App
- **Latest Release Binaries (`v8.6.3-tpns` — ESP32 `.bin`, Android Phone APK, Wear OS APK, `SHA256SUMS.txt`):** https://github.com/Ged-Git1/Tremor-ESP32/releases/tag/v8.6.3-tpns
- **Modes & Options Guide (reasoning, benefits & trade-offs):** [`docs/modes_and_options_guide.md`](docs/modes_and_options_guide.md)
- **Electrode Placement Guide (FES, NEURO, SR Noise, 2/3-Ch TPNS & 4-Snap Strap):** [`docs/electrode_placement_guide.md`](docs/electrode_placement_guide.md)
- **Zero-Install Web Bluetooth App (Windows & macOS — Chrome, Edge, Brave):** https://ged-git1.github.io/Tremor-ESP32/apps/web_tremor/

---

## Repository Structure

```text
.
├── hardware/
│   ├── v6_revB/                  # V6 Rev B PCB (54×40 mm 2-layer, verified on bench)
│   ├── v6_revD/                  # V6 Rev D PCB (54×40 mm 2-layer, R9=68Ω + C16 1nF)
│   ├── v6_compact/               # V6 Compact / Rev C PCB (39×33 mm 4-layer, soft-power)
│   ├── revD_compact/             # Rev D Compact Expanded (54×43 mm 4-layer, TPNS + DAC/ADC)
│   ├── revE_stacked/             # Rev E Stacked 2-PCB TPNS (46×38 mm 2L+4L + JLCPCB pack)
│   ├── electrode_bracelets/      # 3D-printable 4-electrode TPU wrist bracelets (S/M/L + rigid pin)
│   ├── tpns_mux_addon/           # Plug-in 3-Ch PhotoMOS TPNS wrist array mux
│   └── charging_circuit_option/  # External TP4056 + MAX17048 + USB_DET OR-gate option
├── firmware/
│   ├── esp32s3_v8_production/    # V8.2.8 active firmware (FES + NEURO 5–20 Hz, 15m timer)
│   ├── esp32s3_v8_tpns_mux/      # V8.3.0-TPNS firmware (PhotoMOS array multiplexing)
│   ├── esp32s3_v8_6_tpns/        # V8.6.3-TPNS (ADAPT v2/MK/NW/HW, Phase Alt, BLE OTA, Rev E)
│   └── esp32s3_v8_emulator/      # V8.2.0-EMU bench emulator (no HV hardware required)
├── apps/
│   ├── android_phone/            # "Tremor Control" — Android phone app (Jetpack Compose)
│   ├── wearos_watch/             # "Tremor Watch" — Wear OS companion app
│   └── web_tremor/               # "Tremor Control" — Zero-install Web Bluetooth (Windows & macOS)
└── docs/
    ├── images/                   # Illustrated FES, NEURO/SR, 2-Ch & 3-Ch TPNS/strap placement diagrams
    ├── electrode_placement_guide.md # Illustrated pad layouts & 4-snap wristband construction guide
    ├── modes_and_options_guide.md # Reasoning, benefits & trade-offs for every mode and option
    ├── developments.md           # Research-derived roadmap & implementation status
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
| [`hardware/v6_revD/`](hardware/v6_revD/) | **V6 Rev D** (`54 × 40 mm`, 2-layer) | Updates Rev B with **`R9 = 68 Ω`** (`~9.5 mA` FDA-range peak current) and repositioned `C16` `1 nF` `FBHV` filter (`0` DRC errors). |
| [`hardware/v6_compact/`](hardware/v6_compact/) | **V6 Compact / Rev C** (`39 × 33 mm`, 4-layer) | Ultra-slim 4-layer redesign (`In1.Cu` GND, `In2.Cu` VBAT_SW). Adds soft-power P-FET latch, `2.5 mm` TENS jack, MLCC HV bulk bank (`C5A–C5C`), removes tactile buttons (BLE-only control), and includes **`C18` (`1 nF 50 V`)** `HV_FB` filter across `R6`. |
| [`hardware/revD_compact/`](hardware/revD_compact/) | **Rev D Compact Expanded** (`54 × 43 mm`, 4-layer) | Single-board all-in-one TPNS revision integrating `R9 = 68 Ω`, 3-ch `AQW214S` PhotoMOS mux + `3× 2.5 mm` jacks, `MCP4728` + `TLV2372` + `R34` programmable current/HV trim, and `ADS1015` + `BAT54S` open-lead sensing (`0` DRC errors). |
| [`hardware/revE_stacked/`](hardware/revE_stacked/) | **Rev E Stacked Two-PCB TPNS** (`46 × 38 mm`, 2L + 4L) | Splits LV (`RevE_LV_Top`, 2L) and HV (`RevE_HV_Bottom`, 4L) onto two `46 × 38 mm` boards mated via `2× 1×10` `2.54 mm` headers with zero `80 V` crossing the stack, fail-safe pull-downs on Board B, and ready-to-upload [`jlcpcb/`](hardware/revE_stacked/jlcpcb/) Gerbers/BOM/CPLs. |
| [`hardware/electrode_bracelets/`](hardware/electrode_bracelets/) | **4-Electrode TPU Wrist Bracelets** (`S` / `M` / `L`) | 3D-printable `COM`/`RAD`/`MED`/`ULN` snap-connector wristbands (`Ø 17.23 mm` snap heads) in **through-hole + separate rigid pin** (recommended, `Pin_FlatStrong` / `Pin_Round`), **through-hole single-piece**, and **pocket-style** variants (STLs + STEPs, `0%` supports). |
| [`hardware/tpns_mux_addon/`](hardware/tpns_mux_addon/) | **TPNS 3-Ch PhotoMOS Mux Add-On** (`30 × 25 mm`, 2-layer / stripboard) | Plugs onto **V6 Rev B** with zero PCB modifications (`J2` HV + `D6`, `D7`, `D14`, `GND`). Uses `2× AQW214 / TLP222G-2` dual `400 V` bidirectional PhotoMOS relays for alternating `MED`, `RAD`, `ULN` stimulation. |
| [`hardware/charging_circuit_option/`](hardware/charging_circuit_option/) | **External TP4056 + MAX17048 Charging Option** | Optional wiring guide to charge via an external reduced-current TP4056 module while preserving 5 ms `PIN_USB_DET` HV lockout via a 2-diode OR-gate and live fuel-gauge telemetry via `MAX17048`. |


---

## Firmware Variants

Each firmware folder is self-contained with its own `platformio.ini` (and Arduino IDE-compatible `.ino` filename).

| Folder | Version | Target | Highlights |
| :--- | :--- | :--- | :--- |
| [`firmware/esp32s3_v8_production/`](firmware/esp32s3_v8_production/) | `V8.2.8` | V6 Rev B & V6 Compact | Production firmware. 3-axis gravity-removed FES SPLL (`3.5–12 Hz`), **NEURO mode (`5–20 Hz`, `1 Hz` steps)**, `20–500 µs` (`10 µs` steps) intensity, **non-resetting 15-minute session timer**, `MAX17048` auto-detect + `PIN_USB_DET` charge telemetry, always-on BLE boot-fault diagnostics, and `500 ms` HV boot settle. |
| [`firmware/esp32s3_v8_tpns_mux/`](firmware/esp32s3_v8_tpns_mux/) | `V8.3.0-TPNS` | V6 Rev B + `tpns_mux_addon` | Extends `V8.2.8` with **break-before-make PhotoMOS mux switching** on `D6`/`D7`/`D14`. Adds `MODE,TPNS2` (`MED ↔ RAD`), `MODE,TPNS3` (`MED → RAD → ULN`), and `MUX,MED\|RAD\|ULN\|OFF\|AUTO` bench commands. |
| [`firmware/esp32s3_v8_6_tpns/`](firmware/esp32s3_v8_6_tpns/) | `V8.6.3-TPNS` | Rev B / Rev D / Rev D Compact / Rev E | Full research & Rev D/E firmware (`0` warnings): **`100 kHz` ISR + symmetric ROM `5 µs` sub-tick trim** (`5 µs` steps `< 60 µs`; max `500 µs` FES / `180 µs` NEURO & TPNS), **Response-Aware `ADAPT v2.0` + `#17` Multi-Knob + `#14` Per-Nerve Weighting (`ADAPT_NW`) + `#18` Rev E HW Adapt (`ADAPT_HW`)** (`2→4→6 s` OFF rest, habituation `Jitter`/`±1 Hz`, `±15°` micro-PRC, live `TAPS` Hz; `MED`/`RAD`/`ULN` post-burst weights clamped `≤ 100%`; `MCP4728` current-first + `ADS1015` `74–80 V` HV headroom; `ADAPT_FB,STRONG|WEAK`; `ADAPT_SEC,15-600`; 30-field CSV with live `adaptPct`/`adaptSt`), anti-habituation **`JITTER`**, **`RAMP`**, **`TRACK`** (`SPLL`/`GYRO`/`BMFLC`), **`PRC`** (`32 s` Auto Phase sweep), `10 s` Goertzel FFT **`CAL`**, per-nerve **`INT_CH`** ceilings, **`PHASE,<0-359>`** & **`TPNS_PHASE`**, **`TPNS_CR`**, **`TPNS_SR`** (`≤ 60 µs`), **`TPNS_TAPS`**, **SHA-256 verified BLE OTA**, unique eFuse MAC **`deviceId`**, MTU-safe 5-line `GET`, and I2C auto-detect for **`MCP4728`** (`CURR`/`HV`) + **`ADS1015`** (pulse-aligned `OPENLEAD`). |
| [`firmware/esp32s3_v8_emulator/`](firmware/esp32s3_v8_emulator/) | `V8.2.0-EMU` | Bare XIAO ESP32-S3 | Simulates tremor, SPLL lock, HV rail, and battery telemetry over BLE with **no HV board or IMU connected** — ideal for app development and testing. |

### Build & Flash (PlatformIO)
```powershell
# Production V8.2.8
pio run -d firmware/esp32s3_v8_production -t upload

# TPNS Mux V8.3.0-TPNS
pio run -d firmware/esp32s3_v8_tpns_mux -t upload

# Latest ADAPT v2.0 + Multi-Knob + Nerve Wt + Rev D/E HW Adapt (V8.6.3-TPNS)
pio run -d firmware/esp32s3_v8_6_tpns -t upload

# Bare-board BLE Emulator
pio run -d firmware/esp32s3_v8_emulator -t upload
```

---

## Companion Android Applications

Both apps share a custom slate-navy & teal **tremor-wave → biphasic-pulse** adaptive launcher icon and connect over Nordic UART BLE (`6E400001-B5A3-F393-E0A9-E50E24DCCA9E`).

| Folder | App Name | Features |
| :--- | :--- | :--- |
| [`apps/android_phone/`](apps/android_phone/) | **Tremor Control** (Android Phone) | **3-way `FES \| NEURO \| TPNS` selector** with mode-gated controls, live tremor, **mux-color-coded** pulse graph (`MED`/`RAD`/`ULN`) + **dashed `Adapt %` overlay**, **5-slot custom Presets** tab, **3-page Guide** (`Reference` / `Why` / **`Placement`**), `32.sp` held **15-min countdown**, Pause / Suspend HV / Resume, `20–500 µs` FES / **`20–180 µs` NEURO+TPNS** (`5 µs` steps `< 60 µs`), **TPNS 2/3-Ch, Phase Alt, CR 3-Ch, SR Noise & TAPS Alt**, **Phase Offset**, **live `ADAPT v2.0` (`adaptPct`/`adaptSt`/`adaptRef`/`ADAPT_MK`/`ADAPT_SEC`/`ADAPT_FB`)**, **Jitter / Ramp / `SPLL`/`GYRO`/`BMFLC` / `PRC 32s` / 10s FFT Cal**, **SHA-256 BLE OTA**, **Rev D/E `MCP4728`/`ADS1015`**, **Daily Trends (`0–4`) + `1–5` comfort**, and **32-column CSV export**. |
| [`apps/wearos_watch/`](apps/wearos_watch/) | **Tremor Watch** (Wear OS) | Wrist-ready live **mux-color-coded** graph (`MED`/`RAD`/`ULN`), **5-slot Presets** page, **3-page Guide** (`Reference` / `Why` / **`Placement`**), compact `MM:SS` timer, Pause / Suspend HV / Resume / **3-way Mode cycle**, `20–500 µs` FES / **`20–180 µs` NEURO+TPNS** (`5 µs` steps `< 60 µs`), **EMD / `5–20 Hz` stepper**, TPNS pattern cycle, Jitter, **live `Adapt: XX% <STATE>` + `Multi-Knob` + `Strong`/`Weak` feedback**, & 10s Calibrate chips, `deviceId` tracking, and battery readout. |
| [`apps/web_tremor/`](apps/web_tremor/) | **Tremor Control** (Windows & macOS Web Bluetooth) | Zero-install single-page HTML/JS app for **Chrome, Edge, and Brave** (offline via `serve.py` or live via GitHub Pages). Full parity: **3-way `FES \| NEURO \| TPNS`**, **mux-color-coded** 20 Hz graph + **dashed `Adapt %` overlay**, **5-slot Presets** (JSON export/import), **3-page Guide** (`Reference` / `Why` / **`Placement` with diagrams**), `180 µs` wrist cap / `5 µs` steps `< 60 µs`, **live `ADAPT v2.0` (`ADAPT_MK`/`ADAPT_SEC`/`ADAPT_FB`)**, **Ramp / `SPLL`/`GYRO`/`BMFLC` / `PRC` / `CR`/`SR`/`TAPS`**, 15-min timer, Rev D/E `MCP4728`/`ADS1015`, `0–4` Daily Trends + `1–5` comfort, 32-column CSV export, **180 B-chunk SHA-256 BLE OTA**, console, and Demo Mode. |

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

## Electrode Placement Guide & Diagrams

See [`docs/electrode_placement_guide.md`](docs/electrode_placement_guide.md) for the full placement matrix, tuning tips, and 4-snap elastic wristband / permanent bracelet construction rules.

- **FES Mode (Dorsal Forearm Extensors):** [`docs/images/electrode_placement_fes.jpg`](docs/images/electrode_placement_fes.jpg)
- **NEURO & SR Noise (Volar Wrist Median Nerve):** [`docs/images/electrode_placement_neuromod.jpg`](docs/images/electrode_placement_neuromod.jpg)
- **TPNS 2-Ch Wrist Array (`MED` + `RAD` + Shared `COM`):** [`docs/images/electrode_placement_tpns_2ch.jpg`](docs/images/electrode_placement_tpns_2ch.jpg)
- **TPNS 3-Ch Wrist Array & 4-Snap Wearable Strap (`MED` + `RAD` + `ULN` + Shared `COM`):** [`docs/images/electrode_placement_tpns_3ch_strap.jpg`](docs/images/electrode_placement_tpns_3ch_strap.jpg)

---

## Safety Architecture (Preserved Across All Production Builds)
1. Safe output levels (`HV_SHDN = HIGH`, `DRV_EN = LOW`, `BOOST12_EN = LOW`, `IN_A/IN_B = LOW`) written *before* `pinMode(..., OUTPUT)`.
2. `PIN_USB_DET` galvanic-isolation lockout latches HV OFF within `5 ms` whenever USB VBUS is present.
3. Dedicated `vSafetyTask` (Core 0, Priority 3, `5 ms`) owns `analogReadMilliVolts(PIN_HV_SENSE)`.
4. `30 ms` hardware ISR watchdog (`onEmsTimer()`) clamps both H-bridge inputs low if `vControlTask` stalls.
5. Biphasic pulse width hard-clamped `≤ 500 µs` (`≤ 180 µs` in wrist NEURO/TPNS modes) with full `≥ 25 ms` (`40 Hz` max) refractory period.
6. NVS flash writes locked behind `!emsBurstActive && !pulsePairActive` with `nvsSaveInProgress = true`.
