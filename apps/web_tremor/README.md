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

## Feature Parity with Android Phone App
- **Live 20 Hz Diagnostics Graph:** DPR-scaled `<canvas>` (240-sample window: cyan tremor `m/s²` waveform + amber stimulation `µs` bars) + live KPI strip (`Hz`, `Acc`, `Pulse µs`, `HV V`, `Gyro`, `Band Pwr`).
- **Session Controls & Timer:** `Pause` / `Resume` / `Resume HV`, `Suspend HV`, `Mode Toggle (FES ↔ NEURO)`, battery/charging readout, and large `MM:SS` held **15-minute session countdown**.
- **Stimulation Tuning:** Intensity (`20–500 µs`, step `10`), **EMD Delay (`10–120 ms`)** in FES/Phase Alt, or **Frequency (`5–20 Hz`)** in NEURO.
- **TPNS & Adaptive Controls:** `TPNS 2-Ch`, `TPNS 3-Ch`, `Phase Alt`, manual bench `MUX` (`AUTO`/`MED`/`RAD`/`ULN`/`OFF`), Phase Offset (`0–359°`), `Jitter`, `Adapt`, `Calibrate (10s FFT)`, `Summary (GET_SUM)`, and per-nerve ceilings (`MED`/`RAD`/`ULN`).
- **Rev D/E Hardware Drivers (auto-shown when detected):** `MCP4728` Peak Current (`0.5–10.0 mA`), Dynamic HV Rail Trim (`74–80 V`), and `ADS1015` live contact badge (`Contact OK` / `OPEN LEAD` + `mV`) with `Open-Lead Guard` toggle.
- **Daily Trends (`0–4` Scale) & Comfort Rating:** Browser `localStorage` history (up to 90 sessions), chart plotting up to 14 sessions with green `1–5` comfort markers, auto-prompted `1–5` comfort rating modal, and JSON export/clear.
- **30-Column CSV Export:** Exact match to `TelemetrySample.CSV_HEADER`, saved as `tremor_<deviceId>_<YYYYMMDD_HHMMSS>.csv` via browser download and listed in the **Recordings & Console** tab.
- **SHA-256 Verified BLE OTA:** Uses Web Crypto `crypto.subtle.digest('SHA-256', ...)` with **180-byte chunks** (compatible with macOS CoreBluetooth 185 B ATT MTU as well as Windows).
- **BLE TX / RX Console:** Live message viewer (with optional 20 Hz CSV toggle) and manual command sender (`GET`, `PING`, `HELP`, `GET_SUM`).
