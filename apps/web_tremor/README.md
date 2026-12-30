# Tremor Control — Web Bluetooth App (Windows & macOS)

A zero-dependency, single-page **Web Bluetooth** companion app (`index.html`) with full feature parity to the Android Phone app (`Tremor Control`, `V8.6.0-TPNS`) — no installers, no npm/Node build step, and no Apple code-signing required.

## Browser Support
- **Windows:** Google Chrome, Microsoft Edge, Brave
- **macOS:** Google Chrome, Microsoft Edge, Brave *(Safari does not support Web Bluetooth)*

> **Note:** Web Bluetooth requires a **secure context** (`https://` or `http://127.0.0.1` / `localhost`). Opening `index.html` directly via `file://` will disable Bluetooth.

## Quick Start (Local — Works Offline)
From the `apps/web_tremor/` folder:

**Windows (PowerShell):**
```powershell
python serve.py
```

**macOS / Linux (Terminal):**
```bash
python3 serve.py
```

Your browser will open `http://127.0.0.1:8080/`. Click **Connect** to pair with `Tremor-S3-...`, or click **Demo Mode** to preview the entire UI with simulated 20 Hz telemetry (no hardware required).

## One-Click HTTPS via GitHub Pages (Zero Local Setup)
You can host `index.html` directly from your GitHub repo so any Windows or Mac computer can open it with a single bookmark:
1. Open your repository on GitHub → **Settings** → **Pages**.
2. Under **Build and deployment**, set **Source** to **Deploy from a branch** (`main`, `/ (root)`).
3. Save and open:
   `https://<your-username>.github.io/<repo>/apps/web_tremor/`

**Live instance:** https://ged-git1.github.io/Tremor-ESP32/apps/web_tremor/

## Feature Parity with Android Phone App
- **Live 20 Hz Diagnostics Graph:** DPR-scaled `<canvas>` (240-sample window: cyan tremor `m/s²` waveform + **mux-color-coded** stimulation `µs` bars: `MED` amber, `RAD` pink, `ULN` green) + live KPI strip (`Hz`, `Acc`, `Pulse µs`, `HV V`, `Gyro`, `Band Pwr`).
- **3-Way Therapy Mode Selector (`FES` | `NEURO` | `TPNS`):** Automatically hides or greys out irrelevant controls per mode (and hides `TPNS` on legacy non-TPNS firmware). `NEURO` runs single-channel Median nerve (`1-Ch MED`), while `TPNS` recalls your last chosen sub-pattern (`2-Ch MED↔RAD`, `3-Ch Rotate`, `Phase Alt`, `CR 3-Ch`, `SR Noise`, `TAPS Alt`).
- **Session Controls & Timer:** `Pause` / `Resume` / `Resume HV`, `Suspend HV`, battery/charging readout, and large `MM:SS` held **15-minute session countdown** (Demo Mode also auto-pauses and prompts for a comfort rating at `00:00`).
- **Stimulation Tuning:** Intensity (`20–500 µs` FES, **`20–180 µs` wrist NEURO/TPNS**, **`5 µs` steps below `60 µs`**, `10 µs` steps from `60 µs` upward), **EMD Delay (`10–120 ms`)** & **Phase Offset (`0–359°`)** in FES/Phase Alt, or **Frequency (`5–20 Hz`)** in NEURO / TPNS 2-Ch / 3-Ch / CR 3-Ch.
- **TPNS, Adaptive & Research Prototypes:** `2-Ch MED↔RAD`, `3-Ch Rotate`, `Phase Alt`, **`CR 3-Ch`** (randomized Coordinated Reset `3 ON / 2 silent`), **`SR Noise`** (`≤ 60 µs` random-interval sub-motor), **`TAPS Alt`** (calibrated-rate `MED ↔ RAD`), manual bench `MUX` (`AUTO`/`MED`/`RAD`/`ULN`/`OFF`), `Jitter` (disabled as `N/A` in `FES`/`Phase Alt`/`SR`/`TAPS`), **`Ramp`** (`250 ms` trapezoidal fade-in/out), **`Adapt`** (`20–100%`, `≥ 20 µs` floor with auto-reset), **`SPLL` / `GYRO` / `BMFLC` tracker selector**, **`Auto Phase (PRC 32s)`**, `Calibrate (10s FFT)`, `Summary (GET_SUM)`, and per-nerve ceilings (`MED`/`RAD`/`ULN` `20–180 µs`, with `ULN` enabled in `3-Ch Rotate` / `CR 3-Ch` or manual `MUX=ULN`).
- **5-Slot Custom Presets:** Save, rename, overwrite, clear, export/import JSON, and recall full configurations via safe `90 ms`-paced multi-packet updates (`localStorage`).
- **Guide Tab:** Built-in reference explaining every therapy mode, TPNS pattern, tuning/adaptive/Rev E hardware option, live graph color legend, presets, and safety behavior.
- **Rev D/E Hardware Drivers (auto-shown when detected):** `MCP4728` Peak Current (`0.5–10.0 mA`), Dynamic HV Rail Trim (`74–80 V`), and `ADS1015` live contact badge (`Contact OK` / `OPEN LEAD` + `mV`) with `Open-Lead Guard` toggle.
- **Daily Trends (`0–4` Scale) & Comfort Rating:** Browser `localStorage` history (up to 90 sessions), chart plotting up to 14 sessions with green `1–5` comfort markers, auto-prompted `1–5` comfort rating modal, and JSON export/clear.
- **30-Column CSV Export:** Exact match to `TelemetrySample.CSV_HEADER`, saved as `tremor_<deviceId>_<YYYYMMDD_HHMMSS>.csv` via browser download and listed in the **Recordings & Console** tab.
- **SHA-256 Verified BLE OTA:** Uses Web Crypto `crypto.subtle.digest('SHA-256', ...)` with **180-byte chunks** (compatible with macOS CoreBluetooth 185 B ATT MTU as well as Windows).
- **BLE TX / RX Console:** Live message viewer (with optional 20 Hz CSV toggle) and manual command sender (`GET`, `PING`, `HELP`, `GET_SUM`).
