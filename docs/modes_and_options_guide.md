# Tremor ESP32 (`V8.6.3-TPNS`) — Modes & Options Guide

A complete reference explaining **how** each therapy mode, TPNS sub-pattern, tracking model, tuning control, Rev D/E hardware driver, and safety feature works — along with the **engineering/physiological reasoning**, **possible benefits**, and **trade-offs**. For illustrated pad layouts and wearable wristband construction rules, see [`electrode_placement_guide.md`](electrode_placement_guide.md).

> **Disclaimer & Safety Notice:** Tremor ESP32 is an open-source hardware, firmware, and software **research prototype** — **not** a certified, regulated, or clinically approved medical device. Always test output waveforms on dummy load resistors before any skin contact. **Never** attach electrodes while powered or connected via USB-C (`PIN_USB_DET` latches HV off for galvanic isolation). Never place electrodes across the chest, neck/carotid sinus, head, or broken skin, or use with implanted electronic devices (e.g., pacemakers).

---

## Quick-Reference Selection Guide

| Target Condition / Goal | Hardware | Recommended Mode & Options |
| :--- | :--- | :--- |
| **Essential Tremor (active / postural)** | V6 Rev B | **`FES`** + **`GYRO`** or **`BMFLC`** tracker + **`Auto Phase (PRC 32s)`** |
| **Essential Tremor (wrist sensory)** | Rev E / TPNS Mux | **`TPNS 2-Ch`**, **`CR 3-Ch`**, or **`TAPS Alt`** + `Cal 10s` + per-nerve ceilings (`≤ 180 µs`) |
| **Parkinsonian Rest Tremor (`4–6 Hz`)** | V6 Rev B or Rev E | **`FES`** (or **`Phase Alt`** on mux) + **`GYRO`** or **`BMFLC`** tracker |
| **Tourette Syndrome / Tic Urges** | V6 Rev B or Rev E | **`NEURO` (`1-Ch MED`)** at **`10–12 Hz`** + **`Ramp: ON`** + optional **`Jitter: ON`** |
| **Low-Fatigue / Sub-Motor Stabilization** | V6 Rev B or Rev E | **`SR Noise` (`TPNS_SR`, `≤ 60 µs`)** + `Adapt: ON` |
| **Focal Hand Dystonia / Sensory Retraining** | V6 Rev B or Rev E | Gentle sub-motor **`NEURO`** (`10–20 Hz`) or **`CR 3-Ch`** + **`Ramp: ON`** |
| **No-Hardware UI / Protocol Preview** | Any browser | **Web Bluetooth Demo Mode** (`apps/web_tremor/`) |

---

## 1. Top-Level Therapy Modes (`FES` | `NEURO` | `TPNS`)

### `FES` — Closed-Loop Functional Electrical Stimulation (`1-Ch MED`)
- **How It Works:** Tracks tremor oscillations in the **`3.5–12.0 Hz`** band and delivers **phase-locked biphasic pulses** (`20–500 µs`, scaled proportionally with tremor amplitude above `0.40 m/s²`) on the forearm extensor/antagonist channel. Stays in **Standby** until locked for `0.50 s` continuously and returns to Standby after `1.50 s` without lock.
- **Reasoning:** Real-time mechanical counter-activation opposes involuntary muscle bursts during the exact phase where motion peaks, compensating for muscle response lag via **EMD Delay** (`10–120 ms`).
- **Possible Benefits:** Immediate physical dampening of postural and kinetic tremor without stimulating during calm periods (saving battery and reducing fatigue).
- **Trade-Offs:** Suprathreshold muscle activation fatigues faster than purely sensory modes; high-frequency tremor (`> 8 Hz`) becomes harder to cancel mechanically due to muscle electromechanical delay. Requires forearm placement (`≤ 500 µs` ceiling).

### `NEURO` — Rhythmic Single-Channel Neuromodulation (`1-Ch MED`)
- **How It Works:** Fires a steady **`5–20 Hz`** (default **`10 Hz`**) biphasic pulse train over the **volar wrist median nerve** on a **`1.0 s ON / 2.0 s OFF`** comfort duty cycle (`20–180 µs`, starting gently at **`40 µs`** on every mode entry). Starts in a **`2.0 s OFF` grace window**.
- **Reasoning:** Modeled after University of Nottingham / Neupulse rhythmic median-nerve entrainment protocols. Regular afferent sensory volleys at `10–12 Hz` modulate sensorimotor cortex / cortico-striato-thalamo-cortical (CSTC) excitability rather than physically forcing a muscle against tremor.
- **Possible Benefits:** Well-tolerated for exploring suppression of **tic urges** and tremor modulation; low fatigue; works on single-channel **V6 Rev B** hardware with no mux required.
- **Trade-Offs:** Runs on a fixed schedule regardless of instantaneous tremor phase (unless **`Adapt`** scales it down).

### `TPNS` — Multi-Channel Transcutaneous Peripheral Nerve Array (`2–3 Ch Mux`)
- **How It Works:** Uses the galvanically isolated `400 V` `AQW214S` PhotoMOS mux (`D6`/`D7`/`D14`) with **break-before-make switching** (`2 ms` dead-time + `2 ms` settle on Core 1, never mid-pulse) to route stimulation across **Median (`MED`)**, **Radial (`RAD`)**, and **Ulnar (`ULN`)** wrist nerves. Remembered automatically when switching back from `FES` or `NEURO`.
- **Reasoning:** Multi-nerve targeting recruits broader proprioceptive and cutaneous afferent pathways into the cerebello-thalamo-cortical loop while distributing current density across different skin sites.
- **Possible Benefits:** Less skin irritation and sensory habituation than hammering a single nerve site; unlocks spatially patterned therapies (`2-Ch`, `3-Ch`, `Phase Alt`, `CR 3-Ch`, `TAPS Alt`).
- **Trade-Offs:** Requires the TPNS mux add-on, Rev D Compact, or Rev E Stacked hardware (hidden automatically on legacy non-TPNS firmware). All wrist modes are hard-capped at **`180 µs`**.

---

## 2. TPNS Sub-Patterns (`MODE,TPNS*`)

| Pattern | Channels | Cycle / Timing | `Freq` | `EMD` / `Phase` | `Jitter` | `Ramp` | `ULN` |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: |
| **`2-Ch MED↔RAD`** (`pat=2`) | `MED`, `RAD` | `1 s ON / 2 s OFF`, alternating each `3 s` cycle | Yes | — | Yes | Yes | Off |
| **`3-Ch Rotate`** (`pat=3`) | `MED`, `RAD`, `ULN` | `1 s ON / 2 s OFF`, sequential `MED → RAD → ULN` | Yes | — | Yes | Yes | **Yes** |
| **`Phase Alt`** (`pat=4`) | `MED`, `RAD` | Tremor-phase-gated (`MED` @ `phase`, `RAD` @ `phase+180°`, gated `≤ 8 Hz`) | — | Yes | N/A | N/A | Off |
| **`CR 3-Ch`** (`pat=5`) | `MED`, `RAD`, `ULN` | Tass Coordinated Reset: shuffled `3 ON / 2 silent` reset cycles | Yes | — | Yes | Yes | **Yes** |
| **`SR Noise`** (`pat=6`) | `MED` | Continuous random-interval impulses (`25–200 ms`, `≤ 60 µs`) | — | — | N/A | N/A | Off |
| **`TAPS Alt`** (`pat=7`) | `MED`, `RAD` | Rapid alternating bursts at calibrated tremor rate (`3.5–6.25 Hz`, `40 Hz` max) | — | — | N/A | N/A | Off |

### Detailed Reasoning & Possible Benefits

1. **`2-Ch MED↔RAD` (`MODE,TPNS2`)**
   - *Reasoning:* Distributes afferent stimulation across the two primary antagonist-distribution wrist nerves (median volar + radial lateral/dorsal) during `2 s` silent switching gaps.
   - *Possible Benefits:* Halves single-site duty cycle, reduces sensory adaptation, and matches standard dual-nerve tremor-therapy layouts.
2. **`3-Ch Rotate` (`MODE,TPNS3`)**
   - *Reasoning:* Adds the ulnar nerve (`ULN`) for a 3-site rotation across the wrist circumference, reducing per-nerve average current density by one third compared to single-channel stimulation.
   - *Possible Benefits:* Maximum skin comfort during longer sessions and broader sensory cortex engagement.
3. **`Phase Alt` (`MODE,TPNS_PHASE`)**
   - *Reasoning:* Combines **phase-locked timing** (like `FES`) with **dual-nerve spatial alternation** — stimulating `MED` on one half-cycle and `RAD` `180°` later. Gated off above **`8 Hz`** so PhotoMOS switching always completes cleanly with zero overlap.
   - *Possible Benefits:* Targets flexor/extensor spinal **reciprocal inhibition** and alternating afferent input locked to the tremor rhythm rather than a fixed timer.
4. **`CR 3-Ch` — Coordinated Reset (`MODE,TPNS_CR`)**
   - *Reasoning:* Based on Peter Tass's Coordinated Reset desynchronization theory. Instead of a predictable `MED → RAD → ULN` loop, each 5-cycle block runs a **Fisher–Yates shuffled permutation** of the 3 nerves (**3 active bursts** followed by **2 silent reset cycles**), ensuring no channel fires back-to-back across block boundaries.
   - *Possible Benefits:* Non-periodic, multi-site stimulation avoids locking neural oscillators into a new rhythm and aims to promote longer-lasting **desynchronization / carryover relief** after a session ends.
5. **`SR Noise` — Stochastic Resonance (`MODE,TPNS_SR`)**
   - *Reasoning:* Delivers barely perceptible or sub-perceptual (`≤ 60 µs` hard cap) **Poisson-like random-interval** impulses (`25–200 ms`, mean `~55 ms`, strictly obeying `≥ 25 ms` / `40 Hz` max) on `MED`. Works on **both V6 Rev B and Rev E**.
   - *Possible Benefits:* Adds weak random sensory noise to improve proprioceptive signal-to-noise ratio (stochastic resonance) and stabilize fine motor control with virtually zero muscle fatigue or tingling.
6. **`TAPS Alt` — Calibrated Alternating Bursts (`MODE,TPNS_TAPS`)**
   - *Reasoning:* Inspired by Transcutaneous Afferent Patterned Stimulation (e.g., Cala Trio/kIQ). Alternates `MED ↔ RAD` bursts at your **`Cal 10s`-measured tremor rate** (`3.5–6.25 Hz`, `80–150 ms` per half-cycle) using up to `40 Hz` intra-burst biphasic pulses (`180 µs` wrist cap).
   - *Possible Benefits:* Individualized tremor-matched afferent patterning designed to disrupt central tremor pacemakers. *Best paired with low-mA current limiting on Rev D/E (`MCP4728`); on fixed `24 mA` V6 Rev B, start at low pulse widths (`20–60 µs`).*

---

## 3. Stimulation & Timing Controls

### Max Pulse Width / Intensity (`INT,<20..500>`, `180 µs` Wrist Cap)
- **How It Works:** Global upper pulse-width limit. Firmware uses a **`100 kHz` (`10 µs`)** hardware timer with **symmetric mask-ROM `esp_rom_delay_us()` `5 µs` sub-tick trimming** on both positive and negative pulse ends (preserving exact biphasic charge balance with `< 0.04%` CPU overhead).
  - **`5 µs` fine steps below `60 µs`:** `20, 25, 30, 35, 40, 45, 50, 55, 60 µs`
  - **`10 µs` steps at/above `60 µs`:** up to **`180 µs`** in **`NEURO` / `TPNS`** (`NEURO_MAX_PULSE_CEILING`) or **`500 µs`** in **`FES`** (`MAX_PULSE_CEILING`).
  - **Gentle `40 µs` entry:** Every switch into `NEURO` or `TPNS` resets pulse width to `40 µs` (`0.96 µC` @ `24 mA`).
- **Reasoning:** At `24 mA`, a `10 µs` jump at low pulse widths is a large relative charge increase (`20 → 30 µs` is `+50%` charge). `5 µs` steps below `60 µs` make low-threshold titration comfortable and repeatable, while the **`180 µs` wrist cap** prevents excessive sensory/motor drive over superficial wrist nerves.
- **Possible Benefits:** Smooth sensory-threshold calibration, safer wrist operation, and preserved full range (`500 µs`) for deeper forearm `FES` muscles.

### EMD Delay (`EMD,<10..120>`) & Phase Offset (`PHASE,<0..359>`)
- **Active In:** `FES` and `TPNS Phase Alt` (hidden in rhythmic modes).
- **How It Works:** `EMD Delay` advances the trigger angle by `ω × τ_emd` to compensate for muscle contraction lag (`10–120 ms`, default `45 ms`). `Phase Offset` sets the base target angle (`0°–359°`, default `270°`; quick presets at `0°`, `90°`, `180°`, `270°`).
- **Reasoning:** Muscle force peaks tens of milliseconds *after* an electrical pulse fires. Without phase compensation, stimulation arrives late and can miss or even reinforce tremor.
- **Possible Benefits:** Precise alignment to antagonist counter-phase across different individuals, tremor frequencies, and pad placements.

### Neuromodulation Frequency (`FREQ,<5..20>`)
- **Active In:** `NEURO`, `TPNS 2-Ch`, `TPNS 3-Ch`, and `CR 3-Ch`.
- **Reasoning & Possible Benefits:** Allows tuning between slower rhythms (`5–8 Hz`), Neupulse-style **`10–12 Hz`** (widely studied for tic/urge suppression and sensorimotor gating), and firmer tingling trains (`15–20 Hz`). All frequencies stay far below the `40 Hz` (`25 ms`) hardware floor.

---

## 4. Comfort, Adaptive & Tracking Options

### `Jitter` (`JITTER,0|1|TOGGLE`, `±35%` Interval Randomization)
- **Active In:** `NEURO`, `TPNS 2-Ch`, `TPNS 3-Ch`, `CR 3-Ch` (`N/A` in phase-locked, `SR`, and `TAPS` modes).
- **Reasoning & Possible Benefits:** Uses an `xorshift32` PRNG to vary inter-pulse spacing by `±35%` (strictly clamped `≥ 25 ms` / `40 Hz` max). Regular fixed-rate pulses cause spinal/cortical sensory receptors to habituate quickly; irregular timing keeps afferent signaling fresh and harder for the nervous system to filter out.

### `Ramp` (`RAMP,0|1|TOGGLE`, `250 ms` Trapezoidal Envelope)
- **Active In:** `NEURO`, `TPNS 2-Ch`, `TPNS 3-Ch`, `CR 3-Ch` (default `OFF`, saved in NVS `"ramp"`).
- **Reasoning & Possible Benefits:** Linearly ramps pulse width from `20 µs → target` over the first `250 ms` and `target → 20 µs` over the last `250 ms` of every `1 s ON` burst. Eliminates sharp onset/offset "zap" sensations and reflexive startle twitches at higher comfort settings while preserving steady sensory dosing in the middle of the burst.

### `Adapt` (`ADAPT,0|1|TOGGLE`, Response-Aware `ADAPT v2.0`, `20–100%`)
- **How It Works (`V8.6.1-TPNS`):** Replaces the legacy 60-second timer with a **dual-timescale, artifact-resistant closed-loop controller**:
  - **Auto session baseline:** Samples the first `500` clean readings (`~5 s` continuous / `~8.5 s` rhythmic) blended **`65%` live / `35%` saved `cal_base`**, refreshes immediately on mid-session `CAL`, and drifts gently upward only if tremor remains high (never normalizing away suppression).
  - **`OFF`-window & artifact filtering:** In rhythmic modes (`NEURO`, `TPNS 2-Ch`, `3-Ch`, `CR 3-Ch`), samples strictly during quiet `OFF` windows (skipping `ON` bursts + `250 ms` ring-down) to avoid twitch artifact. Rejects gross motion knocks (`linTotalSq > 9 && > 16× accelBandPwr`), clamps outliers at `4× ref`, and weights energy by **`BMFLC`/`SPLL` narrowband purity**.
  - **Fast attack / slow decay (`5%` / `10%` micro-steps, `5 µs`-rounded):** Ramps **UP** quickly on tremor flares (`adaptShortEma` `τ ≈ 1 s` + `adaptFastEma` `τ ≈ 3 s`, checking every `~1 s`) and steps **DOWN** slowly after sustained calm (`ADAPT_SEC,15-600`, default `60 s`).
  - **`ΔPwr` response guard:** After each settled step-up, evaluates the next `500` clean samples: **holds** the sweet spot if tremor drops `≤ −15%` (`HOLD`), or **backs off `−10%`** with cooldown if tremor worsens `≥ +15%` (`BACKOFF`).
  - **Safety & observability:** Always **floored at `20 µs` (`MIN_PULSE_US`, `20%` minimum)**, **auto-resets to `100%`** on mode/pattern switch, `RESUME`, `ADAPT` toggle, or manual `INT`/`INT_CH`/physical button change, and reports `adaptPct`, `adaptRef`, and `adaptSt` (`0=INIT, 1=ATTACK, 2=DECAY, 3=HOLD, 4=BACKOFF, 5=STEADY`) live at 20 Hz (30-field CSV + `GET` JSON).
  - **Optional Multi-Knob (`ADAPT_MK`, `V8.6.2-TPNS`):** Coordinates 4 additional levers when toggled ON: (1) extends rhythmic `OFF` rest **`2 → 4 → 6 s`** at `≤ 60%` before lowering pulse width further (snaps to `2 s` on flare); (2) counters habituation by auto-enabling **`Jitter`** or nudging **`FREQ ±1 Hz`** (`8–14 Hz`); (3) runs subtle **`±15°` micro-PRC** probes every `30 s` in `FES`/`Phase Alt`; (4) slowly tracks **`TAPS Alt`** rate (`3.5–6.25 Hz`) from live locked tremor frequency. Companion apps also expose **`ADAPT_SEC` (`15/30/60/120 s`)** decay chips and **`Too Strong (−10%)` / `No Effect (+10%)`** feedback (`ADAPT_FB`).
  - **Optional Per-Nerve Weighting (`ADAPT_NW`, `V8.6.3-TPNS`):** In **`TPNS 2-Ch / 3-Ch / CR 3-Ch`**, tracks post-burst `OFF`-window tremor power separately for `MED`, `RAD`, and `ULN` (`≥ 3` cycles/nerve) and gently biases per-nerve weights (`70–115%`, slew `≤ 3%/cycle`, strictly clamped `≤ 100%` of each nerve's ceiling) toward the strongest-responding nerve(s).
- **Reasoning & Possible Benefits:** Reacts in seconds to sudden tremor flares, ignores hand bumps and twitch artifacts, avoids pushing past an uncomfortable rebound point, and preserves comfortable micro-steps — all locally on Core 1.

### Tremor Tracker Models (`TRACK,SPLL|GYRO|BMFLC`, NVS `"track"`)
- **`SPLL` (Default):** Classic single-tone quadrature phase-locked loop on the dominant linear accelerometer axis (`accelX/Y/Z`, `3.5–12 Hz`). Minimal CPU overhead and well-tested.
- **`GYRO` (6-Axis Rotational Fusion):** Lets the 3 gyro axes (`gyroX/Y/Z`, scaled to accel-equivalent units) compete directly with the 3 accel axes via `25%` hysteresis. **Reasoning:** Pronation–supination ("pill-rolling") wrist tremor produces a huge, clean angular-velocity signal with almost zero gravity-leakage noise when the hand turns.
- **`BMFLC` (Bandlimited Multiple Fourier Linear Combiner):** Runs a `17`-bin (`3.5–11.5 Hz` @ `0.5 Hz` step) bank of incremental complex oscillators (zero per-tick `sinf/cosf`) with leaky LMS weights to reconstruct both `yHat` and exact `90°` quadrature `yQuad` (`atan2f`). **Reasoning & Possible Benefits:** Tracks rapidly drifting frequencies and multi-harmonic tremors with **near-zero phase lag**, giving faster lock and cleaner phase accuracy in `FES`, `Phase Alt`, and `PRC`.

### `Calibrate (10s FFT)` (`CAL` / `CAL_ABORT`)
- **How It Works:** Holds stimulation and PhotoMOS mux strictly OFF and freezes the 15-minute session timer while computing a `33`-bin (`4.00–12.00 Hz`, `0.25 Hz` step) **3-axis Goertzel DFT** over `10.0 s`. Updates `calPeakHz`, `calBaselinePower` (saved to NVS `"cal_base"`), seeds the tracker, and sets `neuroFreqHz` / `TAPS Alt` rate.
- **Reasoning & Possible Benefits:** Eliminates manual frequency guessing; personalizes `Adapt` baselines, `TAPS Alt` alternation rate, and initial SPLL lock to each user's actual tremor signature.

### `Auto Phase` (`PRC` / `PRC_ABORT`, `32 s` Phase-Response Curve Sweep)
- **Active In:** `FES` and `TPNS Phase Alt`.
- **How It Works:** Sweeps `PHASE` across `8` angles (`0°, 45°, 90°, 135°, 180°, 225°, 270°, 315°`), spending `0.5 s` settling + `3.5 s` averaging `bandPwr` at each angle (`32 s` total). Saves the lowest-tremor angle to NVS and emits `PRC_DONE` (including `%` reduction from worst to best angle). Safely aborts and restores your prior angle if paused, suspended, calibrated, or switched away.
- **Reasoning & Possible Benefits:** Individual anatomy, pad placement, and tremor mechanics mean the optimal suppressing phase is not always `270°`. `PRC` automates phase tuning in half a minute rather than relying on manual trial-and-error.

### Per-Nerve Comfort Ceilings (`INT_CH,MED|RAD|ULN,<20..180>`)
- **Reasoning & Possible Benefits:** Skin thickness, impedance, and nerve depth differ around the wrist (`ULN` and `RAD` often feel sharper than `MED` at identical pulse widths). Independent ceilings let every nerve sit right at its own comfortable sensory threshold.

### Manual Bench MUX Override (`MUX,AUTO|MED|RAD|ULN|OFF`)
- **Reasoning & Possible Benefits:** Lets you force one PhotoMOS relay channel ON (or all OFF) for multimeter/oscilloscope bench testing with zero firmware edits. Always return to **`AUTO`** for normal operation.

---

## 5. Rev D Compact / Rev E Hardware Options (Auto-Detected on I2C)

| Option | Chip (`I2C`) | Range | Reasoning & Possible Benefits |
| :--- | :--- | :--- | :--- |
| **Peak Current Limit (`CURR`)** | `MCP4728` DAC A (`0x60`) | `0.5–10.0 mA` | Replaces fixed `R9` current limit with software-programmable constant current. Enables true gentle sub-motor currents for **`SR Noise`**, **`TAPS Alt`**, and sensitive wrists without changing resistors. |
| **Dynamic HV Rail Trim (`HV`)** | `MCP4728` DAC B (`0x60`) | `74–80 V` | Adjusts MAX1771 boost headroom electronically via `R34` (`150 kΩ`), lowering quiescent power draw and compliance voltage when skin impedance is low. |
| **Open-Lead Contact Guard (`OPENLEAD`)** | `ADS1015` ADC (`0x48`) | Auto-pause toggle | Pulse-aligned `SENSE_TAP` monitoring detects poor pad contact or detached leads (`8` consecutive misses at `≥ 80 µs`) and triggers **Soft Pause**, preventing sudden shocks if a loose pad is re-pressed against skin. |
| **HW Adapt: Current-First & HV Headroom (`ADAPT_HW`, `V8.6.3-TPNS`)** | `MCP4728` + `ADS1015` | `0.5 mA–target`, `74 V–target` | When `Adapt` is ON, holds pulse width fixed while scaling peak current (`DAC A`, `0.1 mA` steps) for cleaner strength–duration fiber selectivity, and trims the boost rail (`DAC B`) down toward `74 V` whenever `SENSE_TAP` shows ample compliance margin (bouncing `+2 V` on dip or snapping back to ceiling on open-lead). |

---

## 6. Session Tools & Safety Architecture

- **5-Slot Custom Presets:** Save, rename, overwrite, clear, and recall complete configurations (Web adds JSON export/import). Recall sends **4 ordered, `90 ms`-paced packets** (`MODE` first, then `INT`/`INT_CH`, then `JITTER`/`ADAPT`/Rev E, then `GET`) so mode transitions never overwrite saved intensity ceilings.
- **Held 15-Minute Session Timer:** Counts down only while actively delivering therapy; freezes across `Pause`, `Suspend`, and `CAL`. Resets to `15:00` *only* after reaching `00:00` (preventing accidental marathon sessions from repeated pauses).
- **Daily Trends (`0–4` Scale) & Comfort Rating (`1–5`):** Tracks average/peak tremor power and session comfort ratings locally over up to 90 sessions to help compare protocols (`FES` vs `NEURO` vs `CR 3-Ch` vs `TAPS Alt`) objectively over days.
- **32-Column Local CSV Export:** Streams timestamped `20 Hz` IMU, tracking, pulse-width, mux-channel, battery, Rev E contact metrics, and live **`adaptPct` / `adaptSt`** state (`tremor_<deviceId>_<timestamp>.csv`) for offline analysis in Python/Excel/MATLAB.
- **Live `Adapt %` Graph Overlay & 3-Page In-App Guide (`V8.6.2-TPNS`):** Web & Android Phone live 20 Hz graphs overlay a **dashed teal `Adapt %` line** (`20–100%`) when `Adapt` is enabled. All 3 companion apps (Web, Android Phone, Wear OS) include a **3-page Guide** covering **Controls Reference**, **Modes & Benefits**, and **Electrode Placement** (Web embeds the 4 placement diagrams).
- **SHA-256 Verified BLE OTA:** Wireless firmware updates with dual-partition rollback (`default_8MB.csv`, `180 B` chunks compatible with macOS CoreBluetooth MTUs) and automatic **`enterHvSuspend()`** lockout during flashing.
- **Web Bluetooth Demo Mode:** Full 20 Hz simulator in `apps/web_tremor/` (including `CR 3-Ch`, `SR Noise`, `TAPS Alt`, `Ramp`, per-nerve bar heights, `CAL_DONE`, `PRC_DONE`, and `00:00` session timeout) for previewing and verifying UI changes with zero hardware attached.
- **Soft Pause vs Full HV Suspend:**
  - **`PAUSE`:** Stops stimulation immediately while keeping `+12 V` and `80 V` rails armed for instant resume.
  - **`SUSPEND`:** Finishes any in-flight biphasic pulse pair, then shuts down `+12 V`, `80 V`, and all PhotoMOS relays (`setMuxPinsAllOff()`) while keeping BLE & IMU alive — ideal for repositioning pads or saving battery.
- **Core Hardware & Firmware Safety Invariants:**
  1. Glitch-free boot (safe output levels written *before* `pinMode(..., OUTPUT)`).
  2. `PIN_USB_DET` galvanic-isolation lockout latches HV OFF within `5 ms` whenever USB VBUS is present.
  3. Dedicated `vSafetyTask` (Core 0, Priority 3, `5 ms`) is sole owner of `analogReadMilliVolts(PIN_HV_SENSE)`.
  4. `30 ms` hardware ISR watchdog (`onEmsTimer()`) clamps both H-bridge inputs low if `vControlTask` stalls.
  5. Charge-balanced biphasic pairs hard-clamped `≤ 500 µs` (`≤ 180 µs` wrist NEURO/TPNS) with `≥ 25 ms` (`40 Hz` max) refractory floor.
  6. Atomic `REG_WRITE` GPIO updates and spinlock-guarded cross-core state (`saveMux`, `statsMux`, `cmdMux`, `otaMux`, `faultMsgMux`).
  7. NVS flash writes strictly locked behind `!emsBurstActive && !pulsePairActive` with `nvsSaveInProgress = true`.
