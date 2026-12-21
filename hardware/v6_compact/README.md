# Tremor ESP32 — Hardware Revision C (Compact BLE-First Wearable Plan)

> **Isolation Note:** This folder (`hardware/revC_compact/`) is a **standalone next-generation design plan**, completely separate from the verified **V6 rev B** production files (`hardware/kicad/revB/`, `hardware/bom_v6_revB_suppliers.csv`, `hardware/pin_map.md`). Nothing in rev A or rev B has been modified.

## Design Goals vs. Rev B

| Metric | Rev B (Current Production) | Rev C (Compact Target) | Improvement |
| :--- | :---: | :---: | :---: |
| **PCB Size** | `54 × 40 mm` (`2,160 mm²`) | **`39 × 33 mm`** (`1,287 mm²`) | **−40% area** |
| **PCB Layers** | 2-layer, double-sided | **4-layer** (`Sig / GND / PWR+Sig / Sig`) | Tighter routing & lower noise |
| **Max Component Height** | `~16.6 mm` (`C12` film / `J2` screw block) | **`~5.5–6.0 mm`** (Option B: flex-term `2220` `C12` + `3× 1210` `C5`) | **−65% height** |
| **Power Switch** | Bulky 3 A THT slide switch (`SW1`) | **Soft-power P-FET (`AO3401A`)** + 1 micro SMD button (`SW_PWR`) | `< 1 µA` off-state + BLE `POWEROFF` + 1-tap E-stop |
| **User Controls** | 4× `6×6 mm` THT buttons (`SW2–SW5`) | **BLE-first** (*Tremor Watch* + *Tremor Control*) + 1× `3×4 mm` `SW_PWR` | Removes 4 THT buttons & 4 resistors |
| **Electrode Port (`J2`)** | `10×10×14 mm` 5.0 mm screw block | **2.5 mm SMD TENS jack** (`3.8 mm` tall) + plug-detect | Standard TENS snap-leads, −10 mm height |
| **HV MOSFETs (`Q1, Q2, Q4–Q7`)** | 6× DPAK (`~400 mm²`) | `Q4–Q7`: **SOT-23**; `Q2`: **SOT-223**; `Q1`: **TDSON-8** (`~110 mm²`) | **−72% MOSFET area**, still 200–240 V |
| **IMU (`U6`)** | External breakout on 1×4 header | Bare **`BMI270` LGA-14** (`2.5 × 3.0 × 0.8 mm`) on-board | JLCPCB SMT, −8 mm stack height |
| **Target TPU Case (with LiPo)** | `62.6 × 49.1 × 29.9 mm` | **`~44 × 36 × 19 mm`** (w/ `35×25×8 mm` LiPo) or **`~55 × 36 × 20 mm`** (w/ `50×20×10 mm` LiPo) | Watch-sized wearable profile |

## Files in This Folder
- [`revC_design_spec.md`](./revC_design_spec.md) — Soft-power P-FET schematic & timing, 2.5 mm TENS jack, BLE-only vs. 1-button safety analysis, Rev C pin map, thermal/voltage derating, and 4-layer floorplan.
- [`bom_revC_compact.csv`](./bom_revC_compact.csv) — Complete Rev C compact Bill of Materials (84 placements, 56 JLCPCB Basic/Preferred) with package sizes, voltage/current ratings, and LCSC/DigiKey SKUs.
- [`bom_revC_jlcpcb_check.md`](./bom_revC_jlcpcb_check.md) — Automated JLCPCB Basic/Preferred catalog audit.
- [`RevC_Tremor_Schematic.pdf`](./RevC_Tremor_Schematic.pdf) — Exported KiCad 10 schematic (`0` ERC errors, `0` warnings).
- [`kicad/RevC_Tremor.kicad_pro`](./kicad/RevC_Tremor.kicad_pro) — KiCad 10 project, schematic, properly mirrored 4-layer `39 × 33 mm` PCB (`0` placement/clearance/silkscreen DRC violations, `100/100` placement score), and local `RevC_Tremor.pretty` official manufacturer footprint library.
- [`jlcpcb_revC/`](./jlcpcb_revC/) — Updated JLCPCB SMT BOM and upload instructions (re-export Gerbers + CPL after routing the fixed PCB).
