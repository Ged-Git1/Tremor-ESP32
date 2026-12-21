# Tremor ESP32 V6 (PCB rev B) — Operating Manual (Firmware V8.1.0)

> **CRITICAL SAFETY WARNING — GALVANIC ISOLATION**
> - **NEVER** plug a USB-C cable into `U5` while stimulation electrodes (`J2`) are attached to human skin. USB-C ties circuit ground to charger/PC earth ground and breaks patient isolation.
> - **Always unplug the electrode leads (`J2`) before charging or debugging via USB-C.**
> - This device generates an **80 V compliance, 24 mA constant-current, charge-balanced biphasic EMS output** (`100–500 µs` pulse width, `40 Hz` max). Do not apply across the chest, neck/carotid sinus, head, or broken skin, or if you have a pacemaker/implanted electronic device.

---

## 1. Hardware Controls & Connections

| Control / Port | Location on PCB (Top) | Function |
| --- | --- | --- |
| **`J1`** (JST-PH 2-pin) | Top center | **1S LiPo Battery Input** (`3.7 V` nominal; use a cell with built-in PCM protection). Pin 1 (left) = `BAT+`, Pin 2 (right) = `GND`. |
| **`SW1`** (SPDT Slide Switch) | Top center-right | **Main Power Switch** (`OFF` / `ON`). Also used to reset any latched safety fault. |
| **`J2`** (2-Pos Screw Terminal) | Center | **Stimulation Electrode Output** (`OUT_A` / `ELEC_B`, AC-coupled via `C12` `1.0 µF 250 V` + `R14` `100 kΩ` bleed resistor). |
| **`U5` USB-C Port** | Top-left edge | **Battery Charging & Firmware Flashing ONLY** (electrodes must be disconnected). |
| **`SW4`** (Top-Left Button) | Bottom-left 2×2 grid | **Intensity + (`INT+`)** — Increases max pulse width by **`+25 µs`** (up to `500 µs`). |
| **`SW5`** (Top-Right Button) | Bottom-left 2×2 grid | **Intensity − (`INT−`)** — Decreases max pulse width by **`−25 µs`** (down to `100 µs`). |
| **`SW2`** (Bottom-Left Button) | Bottom-left 2×2 grid | **EMD Delay + (`EMD+`)** — Increases electromechanical phase-advance delay by **`+5 ms`** (up to `120 ms`; fires on release). |
| **`SW3`** (Bottom-Right Button) | Bottom-left 2×2 grid | **EMD Delay − (`EMD−`)** — Decreases electromechanical phase-advance delay by **`−5 ms`** (down to `10 ms`; fires on release). |
| **Hold `SW2 + SW3` for `2 s` (Running)** | Bottom row of 2×2 grid | **Toggle Operating Mode** — Switches between **FES Tremor Counteraction** and **10 Hz Neuromodulation** (without shifting `EMD`). |
| **Hold `SW2 + SW3` at Power-On** | Bottom row of 2×2 grid | **Manual Safe Mode** — Boots with HV boost and drivers locked OFF (same as USB-C Safe Charge Mode). |

---

## 2. Normal Battery Operation

1. **Pre-Check:** Confirm **no USB-C cable** is connected. Attach gel electrodes to the forearm and connect their leads to `J2`.
2. **Power On:** Slide `SW1` to **ON**.
   - The MCU initializes the BMI270 IMU (`D4`/`D5`), starts the 5 ms Core 0 safety monitor, brings up the `+12 V` auxiliary rail, and soft-starts the `~80 V` HV bus (`70–85 V` window within `300 ms`).
   - Once armed, the electrode terminals remain at **`0 V` (Standby)** — no stimulation fires at power-on.
3. **Operating Modes:**
   - **FES Tremor Counteraction Mode (`MODE,FES`, default):**
     - The 100 Hz DSP/SPLL tracks tremor acceleration in the **`3.5–12.0 Hz`** band.
     - The unit stays in **Standby** until it detects a sustained, phase-locked tremor (`> 0.40 m/s²` and low phase error `< 0.22`) for **`0.50 s`** continuously.
     - Once locked, it exits Standby and delivers out-of-phase biphasic stimulation bursts scaled proportionally from `100 µs` (at `0.40 m/s²`) up to your **saved intensity ceiling (`max_pulse_us`)** (default `350 µs` on a brand-new chip).
     - If tremor stops or lock is lost for **`1.50 s`**, the device automatically returns to **Standby** and waits for a fresh `0.50 s` lock before stimulating again.
   - **Neuromodulation Mode (`MODE,NEURO`, 10 Hz Entrainment):**
     - Toggle by holding **`SW2 + SW3` for 2 s** while running, or sending `MODE,NEURO` / `MODE,TOGGLE` over BLE.
     - Delivers a Neupulse-style **10 Hz** biphasic pulse train on a **`1.0 s ON / 2.0 s OFF`** comfort duty cycle (ungated by tremor lock; SPLL continues running purely as telemetry).
     - Automatically begins in a **`2.0 s OFF` grace window** on boot, mode switch, or resume before the first burst fires.
     - Every entry into NEURO mode resets pulse width to the paper-recommended **`200 µs`** starting point; use **`SW4`/`SW5` (`INT+`/`INT−`)** or BLE **`INT,<100..500>`** to titrate intensity to comfortable sensory/visible-twitch level.
4. **Adjusting Intensity & Timing:**
   - Tap **`SW4` (`INT+`) / `SW5` (`INT−`)** to adjust intensity in `25 µs` steps (`100–500 µs`) in both FES and Neuromodulation modes.
   - Tap **`SW2` (`EMD+`) / `SW3` (`EMD−`)** to tune phase-advance timing in `5 ms` steps (`10–120 ms`, default `45 ms`) for FES mode.
   - Mode, EMD, and Intensity settings are **saved automatically to flash (NVS)** `1.5 s` after your last change (only when no pulse pair is in flight).
5. **Pausing, Suspending, or Powering Off:**
   - Use BLE **`PAUSE`** for an instant soft pause (stimulation gated off, 80 V rail stays armed) or **`SUSPEND`** to power down the `+12 V` and `80 V` rails completely while keeping BLE & IMU alive (useful for saving battery or repositioning electrodes). Send **`RESUME`** to restart.
   - Slide `SW1` to **OFF** before removing electrodes permanently or storing the device.

---

## 3. Charging & Safe Charge Mode

1. **Disconnect the electrodes from `J2`** (and remove pads from skin).
2. Plug a USB-C cable into `U5`.
   - **At boot:** `PIN_USB_DET` detects `5 V` VBUS and immediately latches the device in **Safe Charge Mode** (`HV_SHDN = HIGH`, `DRV_EN = LOW`, `BOOST12_EN = LOW`).
   - **If plugged in while running:** `vSafetyTask` triggers an immediate **Emergency HV Shutdown** within `5 ms` and latches HV off until USB-C is removed and `SW1` is power-cycled.
3. While in Safe Charge Mode, the XIAO ESP32S3 Plus charges the 1S LiPo via `J1` / `VBAT` (with `SW1` ON).

---

## 4. Live Diagnostics & Control (Bluetooth LE & Companion Apps)

Because USB-C locks out the HV rail, live monitoring and remote control are performed wirelessly over **BLE** using either the dedicated companion apps or any Nordic UART (NUS) client (*nRF Connect* / *Serial Bluetooth Terminal*):

- **Wear OS App (*Tremor Watch*, `apps/wearos_tremor/`):** Standalone Pixel Watch / Wear OS app with background BLE foreground service, **Controls** (`Pause`, `Suspend HV`, `Resume`, `Mode Toggle`, `Disconnect`), **Live 20 Hz Graph**, and **Intensity / EMD Tuning**.
- **Android Phone App (*Tremor Control*, `apps/android_tremor/`):** Material 3 phone dashboard with all controls, a 12-second 20 Hz diagnostic graph, and **local CSV session recording** (15-column timestamped CSV saved in-app and exported to **`Documents/TremorESP32/`** with one-tap Share/Delete).
- *(Note: The ESP32-S3 accepts one active BLE client at a time — disconnect the watch before connecting the phone, or vice versa. For bench app testing without the PCB, flash `firmware/esp32s3_xiao_tremor_v8_emu/` over USB-C.)*

- **BLE Device Name:** `Tremor-S3-V8.1.0` (or `Tremor-S3-V8.1.0-EMU` in bench emulator mode)
- **Service UUID:** `6E400001-B5A3-F393-E0A9-E50E24DCCA9E`
- **RX Write / WriteNR UUID:** `6E400002-B5A3-F393-E0A9-E50E24DCCA9E` (commands, semicolon-separated)
- **TX Notify UUID:** `6E400003-B5A3-F393-E0A9-E50E24DCCA9E` (`20 Hz` / every `50 ms` + command replies)

### BLE Command Reference (RX)

| Command | Action |
| --- | --- |
| `MODE,FES` / `MODE,NEURO` / `MODE,TOGGLE` | Switch operating mode (`NEURO` resets intensity to `200 µs` and begins with a `2 s OFF` grace window) |
| `PAUSE` / `PAUSE,1` / `PAUSE,0` / `PAUSE,TOGGLE` | **Soft Pause:** Gates stimulation off immediately; HV rail stays armed for instant resume |
| `SUSPEND` / `SUSPEND,1` / `SUSPEND,0` | **Full HV Suspend:** Completes any in-flight pulse pair and shuts down `+12 V` & `80 V` rails (BLE & IMU stay active) |
| `RESUME` | Resumes from either Pause or Suspend (re-runs HV soft-start if suspended; refused if fault or USB-C lockout is active) |
| `EMD,<10..120>` | Set EMD phase-advance delay in ms (saved to NVS on idle) |
| `INT,<100..500>` | Set max pulse width / neuromodulation pulse width in µs (saved to NVS on idle) |
| `GET` | Returns full JSON status snapshot including `fw`, `mode`, `hv`, `armed`, `fault`, `standby`, `paused`, `suspended` |
| `PING` / `HELP` | Replies `PONG` or prints the command list |

### Live Telemetry Stream (TX, 14-Field CSV)
```text
tremorAcc,trackedHz,locked,emdMs,intensityLimitUs,triggering,activePulseWidthUs,hvBusVolts,armed,fault,neuromodMode,standby,paused,suspended
```

| Field | Example | Meaning |
| --- | :---: | --- |
| `tremorAcc` | `0.85` | Band-pass filtered tremor acceleration (`m/s²`) |
| `trackedHz` | `5.92` | SPLL-tracked tremor frequency (`3.5–12.0 Hz`) |
| `locked` | `1` | `1` = SPLL frequency/phase locked, `0` = unlocked |
| `emdMs` | `45` | Current EMD phase-advance delay (`10–120 ms`) |
| `intensityLimitUs` | `350` | Saved max pulse width / NEURO pulse width (`100–500 µs`) |
| `triggering` | `1` | `1` = actively firing pulses |
| `activePulseWidthUs` | `210` | Live pulse width (`µs`; `0` when not triggering) |
| `hvBusVolts` | `79.8` | Measured HV bus voltage (`V` via `HV_SENSE`) |
| `armed` | `1` | `1` = HV rails & gate drivers armed (`0` when suspended or faulted) |
| `fault` | `0` | `1` = safety fault latched (HV cut off; power-cycle required) |
| `neuromodMode` | `0` | `0` = FES tremor counteraction, `1` = 10 Hz Neuromodulation |
| `standby` | `0` | `1` = stimulation suppressed (FES waiting for lock, paused, suspended, or faulted) |
| `paused` | `0` | `1` = Soft Pause active via BLE |
| `suspended` | `0` | `1` = Full HV Suspend active via BLE (`+12 V` & `80 V` rails OFF) |

*(USB Serial at `115200 baud` prints boot, Safe Charge, and fault log lines for bench debugging only.)*

---

## 5. Built-In Safety Protections & Troubleshooting

| Condition | Hardware / Firmware Behavior | Recovery |
| --- | --- | --- |
| **USB-C plugged in** | Latches HV OFF immediately (`PIN_USB_DET`) | Unplug USB-C and cycle `SW1` OFF → ON |
| **HV Overvoltage (`> 88 V`)** | `vSafetyTask` (5 ms) latches emergency shutdown; `D3` (`SMBJ100A`) clamps hardware spikes | Cycle `SW1` OFF → ON; inspect `R5A`/`R5B`/`R6` if recurring |
| **HV Undervoltage (`< 65 V` while armed)** | `vSafetyTask` latches shutdown (low battery or shorted output) | Recharge LiPo battery (disconnect electrodes first) |
| **Control Loop Stall (`> 30 ms`)** | 100 kHz hardware ISR watchdog clamps `IN_A`/`IN_B` LOW immediately; `vSafetyTask` latches shutdown | Cycle `SW1` OFF → ON |
| **No stimulation on movement** | Normal while in **Standby** — requires `0.50 s` of rhythmic `3.5–12 Hz` motion `> 0.40 m/s²` to lock | Check `locked`, `hvBusVolts`, `armed`, and `fault` in BLE telemetry |
| **Boot halts (`BMI270 not found`)** | Halts before enabling HV rails | Check `U6` 1×4 header seating and `R26`/`R27` (`4.7 kΩ`) I2C pull-ups |
