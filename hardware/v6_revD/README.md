# Tremor ESP32 — PCB Revision D (`V7_Tremor_revD`)

> **Base:** Branched cleanly from the bench-verified **V6 Rev B** (`54 × 40 mm`, 2-layer double-sided PCB, KiCad 10.0.8) so **Rev A**, **Rev B**, and **Rev C Compact** remain untouched.
> **Source Roadmap:** [docs/developments.md](../../../docs/developments.md) (#7–#11) & `ET_PNS_Research_Report.md`.

---

## 1. Changes Applied Directly to the Routed PCB & Schematic

| Roadmap ID | Change | Before (Rev B) | Now (Rev D) | Reason |
| --- | --- | --- | --- | --- |
| **#7** | Peak current-limit resistor **`R9`** (`1206`) | `27 Ω` (`~24 mA`) | **`68 Ω` (`~9.5 mA`)** | Aligns peak output with FDA-cleared wrist devices (Felix `10 mA`, Cala Trio `8 mA`). Allows smoother `200–300 µs` pulse widths without stinging or cramping. *(Optional swaps: `56 Ω` ≈ `11.6 mA`, `100 Ω` ≈ `6.5 mA`.)* |
| **Retained** | `FBHV` noise filter cap **`C16`** (`0603`, `B.Cu`) | `1 nF` across `R6` | **`1 nF` across `R6`** | Prevents MAX1771 PFM false-triggering (`98 V` → steady `79.2 V`). |
| **Retained** | `R1` / `R2`, `R3`, `PIN_USB_DET`, `PIN_BOOST12_EN`, `PIN_HV_SENSE` | Verified Rev B | **Unchanged** | Preserves all `GEMINI.md` pin-map & safety invariants. |
| **Retained** | HV component voltage ratings | `C5` 160 V, `C6` 250 V, `C12` 250 V, `Q1`/`Q2`/`Q4–Q7` 200 V | **Unchanged** | Mandatory HV margin for 80 V boost rail. |

---

## 2. Rev D Modular Extension Blocks (Documented for Next Copper Spin / Add-On)

To keep the routed Rev B copper layout DRC-clean with zero broken nets, the following **optional Rev D blocks** are specified below and annotated directly on `V7_Tremor_revD.kicad_sch`. All digital/analog expansion runs on the existing **`D4`/`D5` I2C bus** so the `GEMINI.md` pin map stays locked.

> **Important Pin-Budget Note (Why I2C ADC/DAC?):** On the Seeed Studio XIAO ESP32-S3 Plus, **every `ADC1` pin (`GPIO 1–10`) is already assigned** (`D0–D5`, `D8–D10`, `D16`). Using I2C peripherals (`MCP4728` @ `0x60` + `ADS1015` @ `0x48`) avoids BLE/Wi-Fi `ADC2` conflicts and preserves 100% pin compatibility with `V8.x` firmware.

### A. Programmable Constant-Current Source (`0.5–15 mA`) — Roadmap #9
- **Parts:** `MCP4728` (quad 12-bit I2C DAC, `0x60`, `TSSOP-10`) + `TLV2372` / `LMV358` (rail-to-rail op-amp, `SOIC-8`) + solder jumper `JP_ILIM`.
- **Operation:** `V_DAC_A` drives the current-limit reference bias into the `Q2`/`Q3` stage via `TLV2372`, allowing software-selectable peak current (`0.5–15 mA`) without swapping `R9`.
- **Fallback:** `JP_ILIM` defaults to the fixed **`R9 = 68 Ω` (`~9.5 mA`)** hardware ceiling.

### B. Dynamic HV Rail Trimming (`40–80 V`) — Roadmap #9
- **Parts:** `MCP4728` Channel B + `R_TRIM` (`150 kΩ`, `1%`, `1206`, **200 V rated**).
- **Operation:** Injects a small trim current into the `FBHV` node (`MAX1771` feedback pin, `1.5 V` nominal). Increasing `V_DAC_B` from `0 V` to `3.3 V` pulls the boost rail smoothly **down** from `~80 V` to `~40 V` during low-intensity/low-impedance therapy to reduce boost power draw.
- **Safety:** At boot / fault / uninitialized DAC (`0 V` or Hi-Z), `R5A`/`R5B` + `R6` + `C16` keep regulation safely bounded at **`≤ 80 V`**.

### C. Electrode Impedance / Open-Lead Contact Detection — Roadmap #10
- **Parts:** `ADS1015` (12-bit I2C ADC, `0x48`, `TSSOP-10`) + `R_SENSE_TAP` (`10 kΩ`, `0603`) + `BAT54S` dual Schottky clamp (`SOT-23`, to `3V3`/`GND`) + `C_SENSE` (`1 nF`, `0603`).
- **Operation:** Taps the voltage drop across `R9` (`68 Ω`: `9.5 mA × 68 Ω = 0.65 V` peak) during an active biphasic pulse. If sensed peak falls below threshold while HV is armed (`≥ 40 V`), firmware detects an **open lead / peeling pad / dry gel** and auto-pauses to prevent a sudden jolt when re-pressed.

### D. Integrated TPNS 3-Ch PhotoMOS Mux & Wristband Option — Roadmap #8 & #11
- **Pads/Header:** Optional `J_TPNS` (`1×4`: `D6 / MUX_MED`, `D7 / MUX_RAD`, `D14 / MUX_ULN`, `GND`) connecting to [hardware/tpns_mux_addon/](../../tpns_mux_addon/) (`2× AQW214` / `TLP222G-2`, `3× 330 Ω`).
- **Electrode Sizing (#8):** Pair a larger **`COM_RET` return pad (`≥ 900 mm²`, e.g., `25 × 38 mm`)** with smaller active nerve pads (`~400 mm²`, e.g., `20 × 20 mm`) to keep RMS current density **`≤ 0.6 mA/cm²`**.
- **Battery (#11):** `J1` supports a **`3.7 V 500 mAh` LiPo** with integrated PCM for all-day waking wear (with optional external `TP4056` + `MAX17048` fuel gauge @ `0x36`).

---

## 3. Verification & Fabrication Notes
- **Voltage ratings checked:** `C5` (`160 V`), `C6` (`250 V`), `C12` (`250 V`), `Q1`/`Q2`/`Q4–Q7` (`200 V`), `R_TRIM` (`200 V`, `1206`).
- **Manufacturing:** Rev D uses the exact same `54 × 40 mm` 2-layer Gerber geometry as Rev B; you can either order Rev B Gerbers with **`R9 = 68 Ω`** populated or route the optional I2C extension blocks (`MCP4728`/`TLV2372`/`ADS1015`) on a larger/4-layer Rev D spin before generating new Gerbers.
- **Safety Warning:** Never attach electrodes while USB-C is plugged in.
