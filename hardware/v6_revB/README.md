# V6 Rev B Hardware (`54 × 40 mm`, 2-Layer)

This is the **bench-verified** double-sided V6 Rev B PCB using the **Seeed Studio XIAO ESP32-S3 Plus** (`U5`), `SW1` slide power switch, four tactile tuning buttons (`SW2–SW5`), and `MKDS 1.5/2` output screw terminal (`J2`).

## Contents
- `kicad/` — KiCad 10 project, schematic (`V5_Tremor_revB.kicad_sch`), PCB (`V5_Tremor_revB.kicad_pcb`), custom design rules (`V5_Tremor_revB.kicad_dru`), symbol & footprint libraries.
- `manufacturing/` — JLCPCB Gerber zip, BOM, and CPL files (both full and SMD-only).
- `V5_Tremor_revB_placement.png` — Top & bottom component placement reference.
- `pin_map.md` — Locked `U5` GPIO/pad assignment table.
- `bom_v6_master.md` — Master bill of materials.

## Verified Bring-Up Notes
- **`C16` (`1 nF`, `50 V`, `0603` C0G/X7R across `R6`):** Added to both the schematic and PCB between `R6` and `C4` on `B.Cu` (`FBHV ↔ GND`). Suppresses switching spikes along the `FBHV` trace so `MAX1771` regulates cleanly at **`79.2 V`**.
- **IC Orientation Watchout:** On `B.Cu`, **`U4` (`IRS2004`) Pin 1 is Top-Left** — **180° opposite** `U3` (Pin 1 Bottom-Right).
- **Diode Polarity:** `D1` (`MBR0530`) cathode stripe faces left (`P12V` → `C2`).
- **Measured Bench Performance:** `79.2 V` steady HV rail, `±52.5 V` across `2.2 kΩ` dummy load (`23.9 mA` current limit, within `0.5%` of `24 mA` target), clean USB-C charge lockout on LiPo.

> **Before ordering a new batch:** Open `kicad/V5_Tremor_revB.kicad_pcb` in KiCad, press **`B`** to refill copper zones, run DRC, and re-export the Gerbers/BOM/CPL so **`C16`** is included in manufacturing output.
