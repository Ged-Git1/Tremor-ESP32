# Tremor ESP32 — Proposed Developments & Roadmap

> **Source Basis:** Derived from [ET_PNS_Research_Report.md](file:///D:/AI/ET_PNS_Research_Report.md) (2026-12-24), covering FDA 510(k) summaries (`K250096`, `K222237`, `K203288`, `K261026`), published patents (`US20250195877A1`, `US12629522B1`, `US20230277841A1`, `US20250281735A1`, `US9452287B2`), companion-app analysis, and peer-reviewed clinical studies (`PMC12687095`, `PMC13637423`, `PMC11927668`, `PMID 30701655`, `PMID 32864188`, `PMID 42875648`).
>
> **Scope:** Actionable improvements mapped onto the existing Tremor ESP32 hardware (`V6 Rev B`, `V6 Compact`, `tpns_mux_addon`), firmware (`V8.2.8` / `V8.3.0-TPNS`), and Android / Wear OS companion apps, while preserving all safety invariants in `GEMINI.md`.

---

## Tier 1 — High-Impact Firmware & App Improvements (Zero Hardware Changes)

### 1. Randomized Pulse-to-Pulse Interval (Anti-Habituation) — ✅ Implemented (`V8.4.0-TPNS`)
- **Status:** Added `JITTER` toggle in [esp32s3_xiao_tremor_v8_4_tpns.ino](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/firmware/esp32s3_xiao_tremor_v8_4_tpns/esp32s3_xiao_tremor_v8_4_tpns.ino), Android Phone **TPNS & Adaptive Controls** card, and Wear OS **Jitter** chip; persisted in NVS and logged via CSV field `jitterOn`.
- **Suggestion:** Add an optional **jittered pulse-interval mode** in `V8.2.8` and `V8.3.0-TPNS` (e.g., randomizing intervals within `50–150 ms` around `10 Hz` inside the current safe `≥ 25 ms` refractory floor, or offering a dedicated low-current experimental sensory burst mode after swapping `R9` to `68 Ω`).
- **Reasoning:** Fixed-frequency stimulation can lose effectiveness over time through neural habituation/adaptation. Randomizing the inter-pulse interval spreads stimulation energy across frequencies rather than locking to a single steady tone.
- **Reference:** *ET_PNS_Research_Report.md* §3.1b, §3.6, §3.7 — **Felix NeuroAI (`FDA K250096` Table 8.2 & IFU v1.2)** uses uniformly randomized `2–18 ms` intervals (`56–500 Hz`, mean `10 ms` / `100 Hz`) specifically for anti-habituation; **Cala (`US20250195877A1`, `US9452287B2`)** also introduces temporal/parameter variability for the same reason.

### 2. On-Device Postural-Hold Calibration (`10–30 s` FFT) — ✅ Implemented (`V8.4.0-TPNS`)
- **Status:** Implemented `10 s` Goertzel spectral calibration (`CAL` BLE command) in [esp32s3_xiao_tremor_v8_4_tpns.ino](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/firmware/esp32s3_xiao_tremor_v8_4_tpns/esp32s3_xiao_tremor_v8_4_tpns.ino), returning `CAL_DONE` JSON with dominant peak frequency and tremor band power. Exposed in Android Phone app and Wear OS (**Calibrate 10s** chip).
- **Suggestion:** Add a **`CAL` BLE command** and one-tap app button that records `10 s` of 3-axis BMI270 data during a postural hold, computes a per-axis FFT, sums `TFD = Σ{|F(x)|, |F(y)|, |F(z)|}`, and returns the dominant peak frequency (`4–12 Hz`) plus tremor power. Use that peak to seed both the **FES SPLL initial frequency** and the **TPNS alternation rate**.
- **Reasoning:** Currently, FES acquires frequency blindly at runtime and TPNS uses a manually set `neuroFreqHz`. A quick `10 s` FFT postural calibration gives an accurate, repeatable, patient-specific starting frequency in seconds.
- **Reference:** *ET_PNS_Research_Report.md* §2.3 — **Cala kIQ / kIQ Plus (`FDA K222237`, `US20250195877A1`)** uses a `10–30 s` postural hold (`x/y/z` axes, `TFD = Σ{f(x), f(y), f(z)}`, peak in `4–12 Hz` band).

### 3. Per-Nerve Comfort Ceiling Calibration (`CalibrationBound`) — ✅ Implemented (`V8.4.0-TPNS`)
- **Status:** Added per-channel `INT_CH` (`MED`/`RAD`/`ULN`) bounds persisted in NVS in [esp32s3_xiao_tremor_v8_4_tpns.ino](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/firmware/esp32s3_xiao_tremor_v8_4_tpns/esp32s3_xiao_tremor_v8_4_tpns.ino), with independent sliders in the Android Phone **TPNS & Adaptive Controls** card.
- **Suggestion:** Upgrade `V8.3.0-TPNS` to store independent **`max_pulse_us[3]`** (`MED`, `RAD`, `ULN`) in NVS (instead of one shared `max_pulse_us`) and expose separate ramp/slider bounds per nerve in the Android/Wear OS apps.
- **Reasoning:** The median, radial, and ulnar nerves sit at different depths and have noticeably different sensory/motor thresholds (ulnar is often much more sensitive). A single global ceiling either under-drives less sensitive nerves or over-stimulates sensitive ones.
- **Reference:** *ET_PNS_Research_Report.md* §3.6, §3.7 — **Felix NeuroAI (`IFU v1.2`, app disassembly, `US20250281735A1`)** enforces per-nerve `CalibrationBound {lower, upper}` for `{radial, median, ulnar}` and clamps all controller outputs strictly below those preset ceilings.

### 4. Closed-Loop Tremor-Gated Intensity + "No Stimulation" Legal Action — ✅ Implemented (`V8.4.0-TPNS`)
- **Status:** Added local closed-loop `ADAPT` mode (`0%` = legal off) in [esp32s3_xiao_tremor_v8_4_tpns.ino](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/firmware/esp32s3_xiao_tremor_v8_4_tpns/esp32s3_xiao_tremor_v8_4_tpns.ino), controlled from the Android Phone app and logged via CSV field `adaptOn`.
- **Suggestion:** Add a **local `ADAPT` / `AUTO` mode** on the ESP32-S3 (no cloud required) that evaluates rolling `4–12 Hz` tremor power every **`1–10 min` with hysteresis** — stepping pulse width down (or turning output **OFF**) when tremor subsides, and stepping back up only within the user's hard per-nerve comfort ceiling.
- **Reasoning:** Continuous fixed stimulation wastes battery and increases skin exposure during quiet periods. Keeping adaptation local avoids cloud dependency and latency while capturing the core closed-loop benefit described in the FDA summary.
- **Reference:** *ET_PNS_Research_Report.md* §3.1a, §3.6, §3.7 — **Felix NeuroAI (`FDA K250096` §6.6, `IFU v1.2`, `US20250281735A1`)** describes the controller as an accelerometer-driven on/off + intensity controller with hysteresis (`1 s–10 min` update cadence) where *"the optimal parameter may actually be no stimulation."*

### 5. Richer CSV Logging & On-Device Feature Metrics — ✅ Implemented (`V8.4.0–V8.6.0-TPNS`)
- **Status:** Extended BLE CSV telemetry to 28 fields (backwards-compatible) adding `gyroMag`, `bandPwr`, `domAxis`, `muxCh`, `jitterOn`, `adaptOn`, `dacPresent`, `adcPresent`, `senseTapMv`, `contactOk`, and updated the Android Phone app to export **30-column CSV logs** (including unique eFuse MAC `deviceId` and `tremor_<deviceId>_<timestamp>.csv` filenames) plus a **`1–5` post-session comfort rating dialog** triggered on session timeout or recording stop.
- **Suggestion:** Extend the Android app's local CSV export and ESP32 telemetry to record **gyroscope axes (`gyroX/Y/Z`)**, **`4–12 Hz` tremor-band PSD power**, **dominant axis**, **active mux channel**, and a **1–5 post-session comfort/tremor rating prompt** in the phone app.
- **Reasoning:** Richer, labeled session data lets you objectively compare **FES vs NEURO vs TPNS2 vs TPNS3** over time and provides the exact feature set required if you later experiment with contextual bandit or SARSA reinforcement learning.
- **Reference:** *ET_PNS_Research_Report.md* §2.5, §3.6, §3.7 — **Cala (`US20250195877A1`)** extracts peak frequency, PSD integral, Q-factor, spectral/approximate entropy, cycle amplitude/duration stats, and time-of-day features; **Felix** logs `accel + gyro` continuously alongside periodic comfort/satisfaction surveys.

### 6. Hold-Last-Parameters Fallback & Daily Trend Summary — ✅ Implemented (`V8.4.0–V8.6.0-TPNS`)
- **Status:** Added `GET_SUM` JSON session summary command in [esp32s3_xiao_tremor_v8_4_tpns.ino](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/firmware/esp32s3_xiao_tremor_v8_4_tpns/esp32s3_xiao_tremor_v8_4_tpns.ino), local JSON persistence in [SessionHistoryStore.kt](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/apps/android_tremor/app/src/main/java/com/tremoresp32/phone/data/SessionHistoryStore.kt) (up to 90 sessions), and a **Daily Trends (`0–4` Tremor Scale + `1–5` Comfort)** Compose chart & recent-session log in [TremorPhoneApp.kt](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/apps/android_tremor/app/src/main/java/com/tremoresp32/phone/ui/TremorPhoneApp.kt).
- **Suggestion:** Formalize explicit link-loss behavior (hold last safe parameters on BLE disconnect; auto-pause on device error with manual resume) and add a **daily session summary / `0–4` tremor-level trend view** in the Android app (active minutes, avg/peak tremor power, pause count).
- **Reasoning:** Prevents abrupt stimulation jumps during transient BLE dropouts and makes multi-week effectiveness tracking intuitive at a glance.
- **Reference:** *ET_PNS_Research_Report.md* §3.6, §4 — **Felix `IFU v1.2`** specifies hold-last-parameters on BLE/internet loss and pause-on-error; **SMETSP (`FDA K261026`, 2026)** quantifies home tremor trends on a simple `0–4` scale.

---

## Tier 2 — Lower-Power, More Comfortable Output Tuning (Minimal Parts Swap)

### 7. Lower Hardware Peak Current (`R9`: `27 Ω → 68 Ω` or `56 Ω`) — ✅ Implemented (`Rev D`, `Rev D Compact`, `Rev E Stacked`)
- **Status:** `R9 = 68 Ω` (`~9.5 mA` hardware ceiling) is incorporated into [hardware/kicad/revD/](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/hardware/kicad/revD/), [hardware/revD_compact/](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/hardware/revD_compact/), and [hardware/revE_stacked/](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/hardware/revE_stacked/) *(optional physical `0603` resistor swap on existing Rev B builds)*.
- **Suggestion:** Swap the single `0603` current-limit resistor **`R9`** from `27 Ω` (`~24 mA`) to **`68 Ω` (`~9.5 mA`)** or **`56 Ω` (`~11.6 mA`)** (with `100 Ω` = `~6.5 mA` as an ultra-gentle sensory option).
- **Reasoning:** At `24 mA`, your current hardware delivers **2.4×–3×** the peak current of both FDA-cleared wrist devices — which is why pulses felt too strong even at short widths. Dropping to `~9.5–11.6 mA` unlocks smoother `200–300 µs` pulse widths with much gentler sensory recruitment and less risk of unwanted muscle cramping.
- **Reference:** *ET_PNS_Research_Report.md* §3.1b — **FDA `K250096` Table 8.2:** **Felix NeuroAI** = **`10 mA`** max (`3.0 µC` @ `300 µs`); **Cala Trio** = **`8 mA`** max (`2.4 µC` @ `300 µs`).

### 8. Current-Density Optimization on Wrist Electrodes
- **Suggestion:** Use a **larger return pad** on `COM_RET` (e.g., `25 × 38 mm` / `≥ 900 mm²`) paired with smaller active nerve pads (`~20 × 20 mm` / `~400 mm²`) for TPNS experiments, keeping RMS current density well below `0.6 mA/cm²`.
- **Reasoning:** Concentrating current through a small return pad raises local skin irritation and stinging. An oversized common return keeps discomfort low and protects skin during longer sessions.
- **Reference:** *ET_PNS_Research_Report.md* §3.1b, §3.4, §3.6 — **Felix `IFU v1.2`** specifies **`≤ 0.61 mA/cm²` RMS** (`397 mm²` stimulating, `948 mm²` return); **Cala Trio** specifies **`0.5 mA/cm²` RMS**. Even with professional bands, skin irritation occurred in `33.7%` of TRANQUIL active-arm users (`PMC12687095`).

---

## Tier 3 — Future Hardware Revision Ideas (Rev D / Next PCB)

### 9. Programmable Constant-Current Source & Dynamic HV Rail — ✅ Implemented (`Rev D Compact` / `Rev E Stacked` + `V8.6.0-TPNS`)
- **Status:**
  - **Hardware:** `MCP4728` quad 12-bit I2C DAC (`U9`, `0x60`) + `TLV2372` (`U10`) + `R34` (`150 kΩ` 200 V) integrated on [RevD_Compact](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/hardware/revD_compact/) (`54 × 43 mm` 4L) and [RevE_HV_Bottom](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/hardware/revE_stacked/RevE_HV_Bottom/) (`46 × 38 mm` 4L).
  - **Firmware & App (`V8.6.0-TPNS`):** Zero-library single-owner `Wire` auto-detection at boot (backwards-compatible when absent), BLE commands `CURR,<0.5-10.0>` (DAC A) & `HV,<74-80>` (DAC B, exact KCL `V_HV = 85.02 - 3.48 * V_DAC_B`), NVS persistence, and auto-shown `RevEHardwareCard` sliders in [TremorPhoneApp.kt](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/apps/android_tremor/app/src/main/java/com/tremoresp32/phone/ui/TremorPhoneApp.kt).
- **Suggestion:** Replace the fixed `R9` resistor with a **DAC + op-amp constant-current sink** (`I = V_DAC / R_sense`) and add a **MCU-trimmed feedback path** to lower the `40–80 V` boost rail dynamically when high voltage isn't required.
- **Reasoning:** Allows software-selectable peak current (`0.5–15 mA`) without hardware rework, enables arbitrary pulse envelopes, and cuts boost-converter power draw dramatically for all-day battery life.
- **Reference:** *ET_PNS_Research_Report.md* §3.2 — **Fasikl `US20230277841A1`** uses a `TPS61390RGT` boost + 3-diode multiplier trimmed `40–80 V` via MCU DAC, paired with an op-amp constant-current stage driven by `MCU_DAC_OUT2`.

### 10. Electrode Impedance / Open-Lead Contact Detection — ✅ Implemented (`Rev D Compact` / `Rev E Stacked` + `V8.6.0-TPNS`)
- **Status:**
  - **Hardware:** `ADS1015` 12-bit I2C ADC (`U11`, `0x48`, `AIN0 = SENSE_TAP`) + `R35` (`10 kΩ`) + `D7` (`BAT54S` clamp) + `C21` (`1 nF`) integrated on `RevD_Compact` and `RevE_HV_Bottom`.
  - **Firmware & App (`V8.6.0-TPNS`):** Auto-detected at boot (`3300 SPS` continuous `±4.096 V`), monitors active pulse delta across `R9`, auto-pauses with `{"event":"OPEN_LEAD"}` when an open lead persists (`OPENLEAD,0|1|TOGGLE` guard), and displays live Contact OK / OPEN LEAD status & mV in the Android app + 30-column CSV.
- **Suggestion:** Add a **low-voltage current-sense feedback tap** (amplified sense across `R9` or an isolated divider) so the ESP32 can verify real current flowed during each test/therapy pulse and detect a **peeling pad, dry gel, or open lead**.
- **Reasoning:** Auto-pausing on high impedance prevents delivering a sudden jolt when a loose electrode is pressed back onto the skin and logs contact quality across sessions.
- **Reference:** *ET_PNS_Research_Report.md* §2.5, §3.6 — **Cala (`US20250195877A1`)** tracks AC/BC skin impedance as a therapy feature; **Felix `IFU v1.2`** surfaces red-LED electrode-fitting misalignment errors.

### 11. Dry / Magnetic Multi-Electrode Wristband & All-Day Battery
- **Suggestion:** For a wearable enclosure revision, explore **reusable dry conductive silicone/rubber electrodes** or a **magnetic snap-in replaceable band** paired with a **`~500 mAh` LiPo** for all-day waking wear, plus a brief **wrist-photo placement check** workflow in the app.
- **Reasoning:** Hydrogel pads dry out and irritate skin during repeated daily use; consistent pad alignment over the median/radial/ulnar nerves strongly affects repeatability.
- **Reference:** *ET_PNS_Research_Report.md* §2.2, §3.4, §3.6 — **Cala kIQ Plus (`K222237`)** moved from hydrogel to **dry electrodes**; **Felix** uses a magnetic wristband with a `3.7 V 500 mAh` cell and app-prompted placement photos.

### 12. Signed / SHA-256 Verified BLE OTA Firmware Updates — ✅ Implemented (`V8.5.0-TPNS`)
- **Status:** Implemented in [esp32s3_xiao_tremor_v8_4_tpns.ino](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/firmware/esp32s3_xiao_tremor_v8_4_tpns/esp32s3_xiao_tremor_v8_4_tpns.ino) (`default_8MB.csv` dual-OTA partition table in [platformio.ini](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/firmware/esp32s3_xiao_tremor_v8_4_tpns/platformio.ini), `OTA_DATA` UUID `6E400005-B5A3-F393-E0A9-E50E24DCCA9E`, `OTA_BEGIN`/`OTA_END`/`OTA_ABORT`, `<Update.h>` + `<SHA2Builder.h>`, `enterHvSuspend()` safety lockout during flashing) and the Android Phone app ([TremorBleService.kt](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/apps/android_tremor/app/src/main/java/com/tremor/esp32/TremorBleService.kt), [TremorRepository.kt](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/apps/android_tremor/app/src/main/java/com/tremor/esp32/TremorRepository.kt), [TremorPhoneApp.kt](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/apps/android_tremor/app/src/main/java/com/tremor/esp32/TremorPhoneApp.kt)). Compiled cleanly (`RAM 10.2%`, `Flash 22.5%`); Android `assembleDebug testDebugUnitTest` passed (`BUILD SUCCESSFUL`). *Requires one initial USB-C flash of `V8.5.0-TPNS` to enable future wireless OTA updates.*
- **Suggestion:** Add **BLE DFU / OTA firmware updates** to the Android companion app with **`SHA-256` checksum verification** (and dual-partition rollback on ESP32-S3).
- **Reasoning:** Removes the need to open the enclosure or plug in USB-C every time firmware is tuned, while preventing bricked or corrupted flashes during wireless updates.
- **Reference:** *ET_PNS_Research_Report.md* §3.6 — **Felix companion app v1.1.0.35** performs BLE DFU using versioned firmware images verified with **`sha256` checksums**.

---

## Tier 4 — Next-Generation Closed-Loop Adaptive Control (Response-Aware `ADAPT v2`)

> **Historical Pre-V8.6.1 Baseline (`V8.6.0-TPNS`):** `ADAPT` averages raw `bandPwr` once every `adaptIntervalSec` (`60 s` default) against a static NVS `calBaselinePower` and steps `adaptScalePct` by a coarse `±20%` (`< 0.35×` down, `> 0.75×` up, range `20–100%`, floored at `MIN_PULSE_US = 20 µs`). Because it tracks only *average level* once per minute and adjusts *one knob*, it cannot yet distinguish whether stimulation actually suppressed tremor, caused rebound/twitch artifact, or encountered a hand bump.

### 13. Fast-Attack / Slow-Decay Dual-Timescale Controller & Smooth Stepping — ✅ Implemented (`V8.6.1-TPNS` / `ADAPT v2.0`)
- **Status:** Implemented in [esp32s3_xiao_tremor_v8_4_tpns.ino](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/firmware/esp32s3_xiao_tremor_v8_4_tpns/esp32s3_xiao_tremor_v8_4_tpns.ino) using dual EMAs (`adaptShortEma` `τ ≈ 1 s` + `adaptFastEma` `τ ≈ 3 s`), `+5%`/`+10%` fast attack cadence (`1 s` continuous / `~1.7 s` rhythmic), `−5%`/`−10%` slow decay micro-steps (widened `ADAPT_SEC,15-600`, default `60 s`), and `5 µs`-rounded `applyAdaptScale()` floored strictly at `20%` / `≥ 20 µs`.
- **Suggestion:** Replace the single `60 s` `±20%` timer with dual timescales:
  - **Fast attack (`2–5 s` EMA):** Rapidly ramp intensity back up (`+5%/s` or proportional PI step) when a sudden postural/action tremor spike exceeds threshold.
  - **Slow decay (`30–60 s` sustained quiet):** Step down gently in fine **`5%` / `5 µs` micro-steps** only after prolonged calm.
- **Reasoning:** Eliminates the `2–3 minute` climb delay during sudden tremor flares while preventing abrupt `20%` "pumping" sensations on the skin.

### 14. Response-to-Response Effectiveness Tracking (OFF-Window Sampling, `ΔPwr` Guard & Per-Nerve Weighting) — ✅ Implemented (`V8.6.1–V8.6.3-TPNS`)
- **Status:** **`OFF`-window sampling** (`NEURO` / `TPNS` / `CR 3-Ch` skipping `ON` + `250 ms` ring-down) and **single-step `ΔPwr` response guard** (`HOLD` for `1000` samples when `ΔPwr ≤ −15%`, `BACKOFF −10%` + `1500`-sample cooldown when `ΔPwr ≥ +15%`, settle-gated via `adaptShortEma`) were added in `V8.6.1-TPNS`. **Per-nerve response weighting (`ADAPT_NW,0|1|TOGGLE`, NVS `"adapt_nw"`)** was added in `V8.6.3-TPNS`: tracks post-burst `OFF`-window tremor power separately for `MED`/`RAD`/`ULN` (`0.80/0.20` EMA, `≥ 3` obs/ch) in `TPNS 2-Ch / 3-Ch / CR 3-Ch`, biasing weights (`70–115%`, slew `≤ 3%/cycle`, strictly clamped `≤ 100%` of each nerve's comfort ceiling) toward stronger-responding nerves. Exposed across Web, Phone, and Watch apps.
- **Suggestion:**
  - **Measure strictly in `OFF` windows (`NEURO` / `TPNS`):** Sample residual tremor during the `2 s OFF` (or `CR 3-Ch` silent reset) periods rather than during `1 s ON` bursts to avoid evoked-muscle-twitch IMU artifact inflating `bandPwr`.
  - **Delta-response guard (`ΔPwr`):** After every upward intensity step, compare the next quiet window's tremor power against the prior window — **hold** the sweet spot if tremor drops (`ΔPwr < −15%`), or **back off `−10%`** if tremor worsens immediately after an increase (`ΔPwr > +15%`).
  - **Per-nerve response weighting (`TPNS 2-Ch / 3-Ch`):** Track post-burst tremor suppression separately after `MED`, `RAD`, and `ULN` bursts and bias intensity or burst share toward the strongest-responding nerve(s).
- **Reasoning:** Turns `ADAPT` from a passive level thermostat into a cause-and-effect closed-loop controller that avoids positive-feedback over-stimulation and isolates true carryover relief.

### 15. Artifact Rejection & Narrowband Tremor Purity — ✅ Implemented (`V8.6.1-TPNS` / `ADAPT v2.0`)
- **Status:** Implemented in [esp32s3_xiao_tremor_v8_4_tpns.ino](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/firmware/esp32s3_xiao_tremor_v8_4_tpns/esp32s3_xiao_tremor_v8_4_tpns.ino) with broadband motion-artifact gating (`linTotalSq > 9 && > 16×(accelBandPwr + 0.25)`), `4× ref` outlier clamping, and `0.25 + 0.75 × spectralPurity` weighting (adjacent-bin `BMFLC` peak-pair ratio or `SPLL` lock coherence).
- **Suggestion:** Add outlier clamping (e.g., cap single-sample contributions at `≤ 4× ref`) or take the **median of `5 s` sub-windows**, gate out `< 2.5 Hz` gross voluntary motion, and weight adaptation by **narrowband spectral purity** (`peak_bin / total_band`) computed from the existing `17`-bin `BMFLC` oscillator bank.
- **Reasoning:** Real tremor concentrates power in `1–2` adjacent frequency bins, whereas hand bumps, typing, and walking spread broadband energy. Filtering out transient artifacts prevents false upward escalations.

### 16. Auto-Refreshing Session Baseline — ✅ Implemented (`V8.6.1-TPNS` / `ADAPT v2.0`)
- **Status:** Implemented in [esp32s3_xiao_tremor_v8_4_tpns.ino](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/firmware/esp32s3_xiao_tremor_v8_4_tpns/esp32s3_xiao_tremor_v8_4_tpns.ino) — captures `500` clean samples at session start (`65%` live / `35%` saved `cal_base`), refreshes immediately on mid-session `CAL`, allows gentle upward-only drift when `adaptFastEma > 1.6× ref`, and reports `adaptPct`, `adaptRef`, and `adaptSt` via `GET` JSON line 4.
- **Suggestion:** Sample a brief silent **session-start baseline** (e.g., first `5 s` before bursts begin, blended with NVS `calBaselinePower`) and/or track a rolling **session 80th-percentile reference** instead of relying solely on a static saved `calBaselinePower`.
- **Reasoning:** Prevents intensity from prematurely dropping to the `20 µs` floor on calmer days (after a high-tremor `Cal 10s`) or staying pegged at `100%` on worse days.

### 17. Multi-Knob Adaptation (Duty Cycle, Anti-Habituation, Micro-PRC & Live `TAPS` Rate) — ✅ Implemented (`V8.6.2-TPNS`)
- **Status:** Implemented as optional **`ADAPT_MK,0|1|TOGGLE`** (NVS `"adapt_mk"`, default `OFF`) in [esp32s3_xiao_tremor_v8_4_tpns.ino](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/firmware/esp32s3_xiao_tremor_v8_4_tpns/esp32s3_xiao_tremor_v8_4_tpns.ino) and exposed across Web, Phone, and Watch apps:
  - **Adaptive Duty Cycle:** Extends rhythmic `OFF` rest (`2 → 4 → 6 s`) when `adaptScalePct ≤ 60%` before lowering pulse width further; snaps back to `2 s` immediately on flare/attack.
  - **Habituation Countermeasure:** Detects post-suppression creep in rhythmic modes (after `3 min`, `120 s` cooldown), auto-enabling `Jitter` first and then nudging `FREQ ±1 Hz` within `8–14 Hz`.
  - **Live Micro-Phase Tracking (`FES` / `Phase Alt`):** Runs a subtle `±15°` dither probe every `30 s` when locked and adopts angles reducing tremor `≥ 10%` (auto-restores on pause/abort).
  - **Live Tremor-Rate Tracking (`TAPS Alt`):** Slowly blends `tapsLiveHz` (`τ ≈ 15 s`) from `activeHz` when locked within `3.5–6.25 Hz`.
- **Suggestion:** Let `ADAPT` coordinate existing `V8.6.0-TPNS` levers instead of shrinking pulse width alone:
  - **Adaptive Duty Cycle (Rest Extension):** When tremor quiets, keep a crisp comfortable pulse width and stretch the `OFF` rest (`1 s ON / 2 s OFF` → `1 s / 4 s` → `1 s / 6 s`) to cut fatigue and battery draw.
  - **Habituation Countermeasure:** If tremor drops during minutes `1–4` then creeps back up at steady intensity, auto-enable **`Jitter`**, nudge **`FREQ` by `±1–2 Hz`**, or switch to **`CR 3-Ch`**.
  - **Live Micro-Phase Tracking (`FES` / `Phase Alt`):** Run a subtle **`±15°` extremum-seeking dither** when suppression degrades (e.g., strap shift), drifting `fesPhaseDeg` toward the lower-tremor direction without stopping for a full `32 s` `PRC` sweep.
  - **Live Tremor-Rate Tracking (`TAPS Alt`):** Periodically refresh `TAPS Alt` alternation rate from `BMFLC` / background Goertzel during quiet gaps so bursts follow mid-session frequency drift (e.g., `5.8 Hz → 4.6 Hz`).
- **Reasoning:** Preserves comfortable sensory recruitment and adapts timing, pattern, and phase — not just pulse width.

### 18. Rev D Compact / Rev E Hardware-Level Adaptation (`MCP4728` + `ADS1015`) — ✅ Implemented (`V8.6.3-TPNS`)
- **Status:** Implemented as optional **`ADAPT_HW,0|1|TOGGLE`** (NVS `"adapt_hw"`, requires detected `MCP4728`) in [esp32s3_xiao_tremor_v8_4_tpns.ino](file:///c:/Users/Administrator/.gemini/antigravity/scratch/tremor-esp32/firmware/esp32s3_xiao_tremor_v8_4_tpns/esp32s3_xiao_tremor_v8_4_tpns.ino) and exposed in Web, Phone, and Watch apps:
  - **Current-First Scaling (`MCP4728` DAC A):** Holds pulse width constant at `chMaxUs` and scales `activeCurrentMa` in `0.1 mA` steps within `[0.5 mA, targetCurrentMa]` using `effectiveAdaptPct()`. Restores `targetCurrentMa` immediately on disable/reset.
  - **Dynamic HV Headroom (`MCP4728` DAC B + `ADS1015` `SENSE_TAP`):** Tracks pulse-aligned `|senseTapMv − senseIdleMv|` against a slow-decaying peak (`0.998`), stepping `activeHvVolts` down `1 V` toward `74 V` when compliance margin is `≥ 92%` (`≥ 60 mV`), bouncing `+2 V` immediately if `< 50 mV`, and snapping back to `targetHvVolts` on open-lead fault or disable. DAC writes are gated strictly outside `pulsePairActive`.
- **Suggestion:**
  - **Current-first scaling (`MCP4728` DAC A, `0.5–10.0 mA`):** Scale peak current smoothly while holding a fixed comfortable pulse width for more predictable nerve-fiber selectivity on the strength–duration curve.
  - **Dynamic HV headroom (`MCP4728` DAC B + `ADS1015` `SENSE_TAP`):** Auto-trim the `74–80 V` rail just above actual skin compliance voltage as hydrogel pads hydrate or dry over a session.
- **Reasoning:** Exploits the Rev D Compact / Rev E programmable analog front-end for finer comfort control and lower boost-converter losses.

### 19. Adaptive Transparency & User-in-the-Loop Feedback (Companion Apps) — ✅ Implemented (`V8.6.1–V8.6.2-TPNS`)
- **Status:** Live `adaptPct`/`adaptSt`/`adaptRef` readouts (`V8.6.1-TPNS`), dashed `adaptPct` live-graph overlay, `ADAPT_SEC` decay chips (`15/30/60/120 s`), **`Multi-Knob`** toggle (`ADAPT_MK`), **`Too Strong (−10%)` / `No Effect (+10%)`** user feedback (`ADAPT_FB,STRONG|WEAK`), and **Page 3: Electrode Placement** added across Web, Android Phone, and Wear OS Watch apps (with 32-column CSV export).
- **Suggestion:** Expose live **`adaptScalePct`** and **tremor-vs-baseline ratio** in the companion apps (status readout, graph overlay, and CSV log), and allow an optional in-session **`"Too strong" / "No effect"`** tap or post-session `1–5` comfort rating to gently tune the adaptive target ceiling/floor in NVS.
- **Reasoning:** Gives users visibility into why stimulation ramped up or down and incorporates subjective comfort alongside IMU metrics.

> **Recommended Starting Bundle (`ADAPT v2.0`):** Combining **#13** (fast attack / slow decay), **#14** (`OFF`-window sampling + `ΔPwr` guard), **#15** (outlier cap + narrowband purity), and **#16** (auto session baseline) delivers the biggest real-world closed-loop improvement purely in Core 1 firmware with zero extra hardware.

---

## Implementation Status Summary (as of 2026-12-29)
- **Phase 1 (`V8.4.0-TPNS` — Software Features #1–#6):** Complete & built cleanly (`firmware/esp32s3_xiao_tremor_v8_4_tpns/`, Android Phone & Wear OS apps). Production `V8.2.8` and `V8.3.0-TPNS` remain untouched.
- **Phase 2 (`V8.5.0-TPNS` — Feature #12 SHA-256 BLE OTA + Unique `deviceId`):** Complete & built cleanly (`default_8MB.csv`, `OTA_DATA` UUID, HV suspend lockout, eFuse MAC 4-hex-char suffix).
- **Phase Offsets & Tremor-Phase-Gated TPNS (`V8.5.1-TPNS`):** Added explicit `PHASE,<0-359>` angle control and `MODE,TPNS_PHASE` (alternating `MED` @ phase / `RAD` @ phase + 180°, gated ≤ 8 Hz) in firmware and companion apps.
- **Hardware Revisions (`Rev D`, `Rev D Compact`, `Rev E Stacked`):**
  - `Rev D` (`hardware/kicad/revD/`): `R9 = 68 Ω` + `C16 = 1 nF` HV_FB filter (`0` DRC errors).
  - `Rev D Compact` (`hardware/revD_compact/`, `54 × 43 mm` 4L): Full TPNS 3-ch PhotoMOS mux + `3× 2.5 mm` jacks + `MCP4728`/`TLV2372` + `ADS1015`/`BAT54S` (`0` DRC errors).
  - `Rev E Stacked` (`hardware/revE_stacked/`, `46 × 38 mm` 2-board stack): `RevE_LV_Top` (2L) + `RevE_HV_Bottom` (4L) with `2× 1×10` `2.54 mm` headers, zero `80 V` crossing the stack, and JLCPCB Gerbers/BOM/CPL.
- **Rev D/E Drivers + Trends & Comfort Rating (`V8.6.0-TPNS`):**
  - Firmware auto-detects `MCP4728` (`0x60`) & `ADS1015` (`0x48`) on single-owner `Wire` (`400 kHz`, `10 ms` timeout), adding `CURR`, `HV`, `OPENLEAD`, pulse-aligned open-lead auto-pause, and 28-field BLE telemetry (backwards-compatible with Rev B/D).
  - Code audit completed with **zero compiler warnings**: fixed `onEmsTimer()` IRAM placement, `max_pulse_us` / `nerveMaxPulseUs[]` sync, single-owner Core 1 mux + `setMuxPinsAllOff()` on suspend, `saveMux`/`statsMux` spinlocks, `calBaselinePower` NVS persistence, `6 ms`-paced `\n`-framed `bleNotify()`, and MTU-safe 4-line `GET` with `medUs`/`radUs`/`ulnUs`.
  - Kept the proven **`100 kHz` (`10 µs`)** H-bridge ISR timer (`uint32_t` period/watchdog counters) with symmetric mask-ROM `esp_rom_delay_us()` sub-tick trimming to deliver **`5 µs` pulse-width graduation below `60 µs`** (`20, 25, 30, 35, 40, 45, 50, 55, 60`, then `10 µs` steps `70..500 µs`) without starving Core 1.
  - Updated closed-loop **`ADAPT`** scaling to floor at **`20 µs`** (`MIN_PULSE_US`, `20%` minimum — never auto-zeros stimulation in quiet tremor) and reset to `100%` (clearing the rolling interval accumulator) on mode/pattern switch, `RESUME`, or manual `INT`/`INT_CH`/physical button adjustment.
  - Added **`180 µs` pulse-width ceiling** (`NEURO_MAX_PULSE_CEILING = 180`) for all wrist **`NEURO` and `TPNS`** modes (firmware BLE/buttons/NVS/control/ISR + Web/Phone/Watch sliders, steppers, presets, and graph scaling), keeping forearm **`FES`** at **`500 µs`**.
  - Added **4 optional research prototypes** in `V8.6.0-TPNS` (all off/unchanged by default, exposed across Web/Phone/Watch): **`RAMP`** (`250 ms` trapezoidal burst fade-in/out), **`TRACK,SPLL|GYRO|BMFLC`** (6-axis gyro fusion & `17`-bin BMFLC phase tracker), **`PRC` / `PRC_ABORT`** (`32 s` automated `0°–315°` phase sweep), and **`MODE,TPNS_CR` / `TPNS_SR` / `TPNS_TAPS`** (Coordinated Reset `3 ON / 2 silent`, stochastic resonance `≤ 60 µs`, and tremor-rate alternating `MED ↔ RAD` bursts).
  - See [modes_and_options_guide.md](modes_and_options_guide.md) for the full reasoning, possible benefits, trade-offs, and selection table across every mode and option, and [electrode_placement_guide.md](electrode_placement_guide.md) for illustrated pad layouts and 4-snap wristband rules.
- **Companion Apps (Android Phone, Wear OS & Web Bluetooth):**
  - Added zero-install single-page **Web Bluetooth app** (`apps/web_tremor/`, live on GitHub Pages) with `180 B`-chunk SHA-256 BLE OTA, console, and offline Demo Mode (with `00:00` session timeout auto-pause).
  - Added **3-way `FES | NEURO | TPNS` mode selector** with automatic hide/grey-out of irrelevant options, **mux-color-coded live graph** (`MED` amber / `RAD` pink / `ULN` green), **5-slot custom Presets** (paced multi-packet recall), **Guide** tab/page, `5 µs` stepping below `60 µs`, persistent `SessionHistoryStore`, `0–4` Daily Trends chart, `1–5` comfort rating dialog, and 30-column CSV export.
- **Remaining Physical / Mechanical Items:**
  - **#8:** Larger `COM_RET` wrist return pad (`≥ 900 mm²`) paired with `~400 mm²` active nerve pads for lower RMS current density.
  - **#11:** Wearable enclosure / dry conductive silicone or magnetic snap-in multi-electrode wristband + `~500 mAh` LiPo + optional wrist-photo placement check.
- **Response-Aware `ADAPT v2.0` (`V8.6.1-TPNS`, `#13–#16`):** Implemented dual-EMA fast-attack/slow-decay (`5%`/`10%` micro-steps, `5 µs`-rounded output, `ADAPT_SEC,15-600`), `OFF`-window sampling + settle-aware `ΔPwr` `HOLD`/`BACKOFF` guard, broadband artifact gating + `4× ref` outlier cap + `BMFLC`/`SPLL` purity weighting, auto-blended session baseline (`65%` live / `35%` `cal_base`), and `GET` JSON observability (`adaptPct`, `adaptRef`, `adaptSt`). Verified by 7/7 simulation tests and zero-warning PlatformIO build.
- **Multi-Knob Adaptation & App Controls (`V8.6.2-TPNS`, `#17` & `#19`):** Added optional `ADAPT_MK` (adaptive `2→4→6 s` OFF rest extension, habituation `Jitter`/`±1 Hz` nudge, `±15°` micro-PRC dither, live `TAPS` Hz tracking) and `ADAPT_FB,STRONG|WEAK`, plus `ADAPT_SEC` chips (`15/30/60/120 s`), dashed `adaptPct` live-graph overlay, and **Placement Guide** tab/page across Web, Phone, and Watch apps.
- **Per-Nerve Weighting & Rev E Hardware-Level Adaptation (`V8.6.3-TPNS`, `#14` & `#18`):** Added **`ADAPT_NW`** (per-nerve post-burst `OFF`-window weighting across `MED`/`RAD`/`ULN` in `TPNS 2/3/CR`, clamped `≤ 100%`) and **`ADAPT_HW`** (`MCP4728` current-first scaling `[0.5, targetCurrentMa] mA` + `ADS1015` dynamic HV headroom `[74, targetHvVolts] V`), 5th MTU-safe `GET` line + throttled `≥ 3 s` live push, and Web/Phone/Watch controls & Demo Mode simulation. Verified `5/5` Python simulation tests and zero-warning PlatformIO build.
- **Remaining Roadmap Items:** Only physical/mechanical **`#8`** (oversized `COM_RET` pad) and **`#11`** (Rev E TPU enclosure / 4-snap wristband build & bench validation on arriving Rev E PCBs) remain.
