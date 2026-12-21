# JLCPCB 4-Layer PCB + SMT Upload Guide (Tremor ESP32 — Rev C Compact)

> [!TIP]
> **Verified Ready to Order (`0` ERC / `0` DRC / `0` Unconnected / `100/100` Placement Score):** Exported from the properly mirrored, official-footprint, fully routed 4-layer `39 × 33 mm` PCB ([`RevC_Tremor.kicad_pcb`](../kicad/RevC_Tremor.kicad_pcb)) with filled `In1.Cu` (`GND`) and `In2.Cu` (`VBAT_SW`) planes.

## 1. Files to Upload to JLCPCB
1. **Gerber ZIP:** [`RevC_Tremor_4Layer_Gerbers.zip`](./RevC_Tremor_4Layer_Gerbers.zip) (14 files: 4 copper layers `gtl/g1/g2/gbl`, solder mask `gts/gbs`, paste `gtp/gbp`, silkscreen `gto/gbo`, `Edge.Cuts` `gm1`, Excellon `PTH.drl` & `NPTH.drl`, and `.gbrjob`).
2. **PCB Assembly (PCBA) — Recommended Files (73 SMD parts, 1-to-1 BOM/CPL verified):**
   - **BOM:** [`RevC_Tremor_JLCPCB_BOM_SMT_Only.csv`](./RevC_Tremor_JLCPCB_BOM_SMT_Only.csv) (36 lines, **73 SMD placements**, **56 JLCPCB Basic/Preferred** with `C...` codes; includes bare `BMI270` LGA-14, `R_USB_G`, `R_USB_PD`; excludes 9 hand-solder parts: `U2`, `U3`, `U4`, `U5`, `C12`, `D3`, `J1`, `J2`, `R4`).
   - **CPL:** [`RevC_Tremor_JLCPCB_CPL_SMT_Only.csv`](./RevC_Tremor_JLCPCB_CPL_SMT_Only.csv)
   - **Hand-Solder Shopping List (9 parts):** [`RevC_Tremor_Hand_Solder_Parts.csv`](./RevC_Tremor_Hand_Solder_Parts.csv) (`U2`, `U3`, `U4`, `C12`, `D3`, `J1`, `R4`, `U5`, `J2` with DigiKey SKUs).
   - *(Full versions including all 82 electronic parts are also preserved as `*_Full.csv`.)*

## 2. Recommended JLCPCB PCB Settings
- **Layers:** `4`
- **Dimensions:** `39 × 33 mm`
- **PCB Thickness:** `1.6 mm`
- **Layer Stackup:** `JLC04161H-7628` (standard 4-layer, 1 oz outer / 0.5 oz inner)
- **Min Via Hole:** `0.25 mm` (all vias are `0.50/0.25 mm` or `0.60/0.30 mm`, standard no-extra-cost 4-layer capability)
- **Assembly Type:** **Standard PCBA** (required for **double-sided** Top + Bottom SMD assembly)

## 3. Final Pre-Checkout Checks in JLCPCB 3D Preview
- **Inspect 3D part rotations & Pin-1 markers** for all 12 bottom-side asymmetric parts (`U1`, `U2`, `U3`, `U4`, `U6` `BMI270`, `Q2`, `Q3`, `Q_PWR`, `Q_CHG`, `Q_HOLD`, `Q_USB`, `D_SW`) plus top-side `Q1` (`TDSON-8`), `Q4–Q7`, `J1`, and diodes (`D1–D6`).
- **Verify `SW_PWR` pad match:** The PCB uses official KiCad `SW_SPST_PTS810` (`4.2 × 3.2 mm`). If assembling with JLCPCB Basic `TS-1088-AR02016` (`C720477`, `4.0 × 3.0 mm`), check pad overlap in JLCPCB's 3D preview or select `C&K PTS810`.
- **Cross-check `J2` (`Same Sky SJ1-2513-SMT-TR`):** Confirm pad geometry against the Same Sky PDF mechanical drawing before ordering boards.
- **Hand-solder after arrival (9 parts — see [`RevC_Tremor_Hand_Solder_Parts.csv`](./RevC_Tremor_Hand_Solder_Parts.csv)):** `U2` (`MAX1771CSA+`), `U3/U4` (`IRS2004SPBF`), `C12` (`1.0 µF 250 V 2220`), `D3` (`SMBJ100A`), `J1` (`JST S2B-PH-SM4-TB`), `R4` (`0.2 Ω 0.5 W 1206`), `U5` (`Seeed Studio XIAO ESP32S3 Plus`, castellated + underside `BAT+`/`BAT-` pads), and `J2` (`Same Sky SJ1-2513-SMT-TR` 2.5 mm TENS jack).
