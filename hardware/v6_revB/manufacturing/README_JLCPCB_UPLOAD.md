# JLCPCB Upload Package — Tremor ESP32 V6 (PCB rev B)

## 1. Files to Upload on JLCPCB

| JLCPCB Step | File to Upload | Notes |
| --- | --- | --- |
| **1. Add Gerber File** | `V6_Tremor_revB_Gerbers.zip` | Clean 2-layer Gerber + separate `PTH.drl` & `NPTH.drl` (11 files, `54.0 × 40.0 mm`). |
| **2a. PCBA — SMD Only (Recommended)** | `V6_Tremor_revB_JLCPCB_BOM_SMD_Only.csv` + `V6_Tremor_revB_JLCPCB_CPL_SMD_Only.csv` | **65 SMD components** (`10` Top SMD + `55` Bottom SMD). Hand-solder the 11 THT parts & breakout modules (`U5`, `U6`, `J1`, `J2`, `SW1–SW5`, `C5`, `C12`) yourself to avoid THT surcharge & module stock issues. |
| **2b. PCBA — Full Board (Alternative)** | `V6_Tremor_revB_JLCPCB_BOM.csv` + `V6_Tremor_revB_JLCPCB_CPL.csv` | All **76 placed components**. Uncheck `U5` (XIAO ESP32S3 Plus) and `U6` (BMI270 breakout) in JLCPCB's BOM review if soldering modules yourself. |

## 2. Recommended JLCPCB PCB Order Settings
- **Layers:** `2`
- **Dimensions:** `54.0 × 40.0 mm` (auto-detected from `Edge_Cuts.gm1`)
- **PCB Thickness:** `1.6 mm`
- **Outer Copper Weight:** `1 oz`
- **Surface Finish:** **ENIG (Immersion Gold)** or **Lead-Free HASL** *(ENIG strongly recommended for flat castellated reflow of `U5` XIAO ESP32S3 Plus and its underside `BAT+`/`BAT-` pads)*
- **Min Track / Via:** `0.20 mm` track, `0.30 mm` drill / `0.60 mm` via pad (standard JLCPCB capability — no extra fee)
- **PCBA Assembly Side:** **Both Sides** (10 Top SMD + 55 Bottom SMD) — *or select **Bottom Only** if you prefer to reflow the 10 large Top parts (`Q1, Q2, Q4–Q7, L1, L2, D1, U1`) together with `U5` XIAO yourself.*

## 3. Critical Checks Before Paying in JLCPCB 3D Preview
1. **Verify High-Voltage Part Ratings in BOM Match:**
   - `C6`: **250 V** `100 nF 1206 X7R` (`GRM31CR72E104KW03L` — never allow auto-substitute to 50 V!)
   - `Q1, Q4, Q5, Q6, Q7`: **200 V** N-ch DPAK (`FQD12N20TF` or 200 V equivalent)
   - `Q2`: **200 V** P-ch DPAK (`FQD12P20TF` or 200 V equivalent)
   - `D2`: **600 V 1 A** ultrafast SMA (`ES1J`); `D3`: **100 V** TVS SMB (`SMBJ100A`); `D5, D6`: **200 V 1 A** ultrafast SMA (`US1D`)
2. **Verify Pin-1 & Cathode Orientation in JLCPCB's Interactive 3D Placement Preview:**
   - All 2-pin passives (`0603`/`0805`/`1206`/`2512`) already have true pad-derived `0°`/`90°` rotations.
   - Visually confirm pin-1 dot / tab / cathode band on:
     - **Top:** `U1` (SOT-23-5, pins 1–3 at bottom), `Q1, Q2, Q4–Q7` (TO-252, metal drain tab facing UP), `D1` (SOD-123, cathode stripe LEFT).
     - **Bottom:** `U2, U3` (SOIC-8, pin 1 bottom-right in bottom view), `U4` (SOIC-8, pin 1 top-left in bottom view — 180° opposite `U2`/`U3`), `Q3` (SOT-23, single collector pin 3 UP), `D2, D3, D4, D5` (cathode stripe LEFT in bottom view), `D6` (cathode stripe RIGHT in bottom view).
3. **Hand-Soldered Parts (if using SMD-Only PCBA):**
   - `U5`: Seeed Studio XIAO ESP32S3 Plus (reflow flat with `BAT+`/`BAT-` pads 32/33)
   - `U6`: BMI270 6-axis IMU breakout (`1×4` 2.54 mm vertical header)
   - `C5`: `Nichicon UVZ2C100MPD` (`10 µF 160 V 105 °C`, Ø 8 mm, 3.5 mm pitch — watch polarity `+` left / `-` right)
   - `C12`: `WIMA MKS4F041004F00JSSD` (`1.0 µF 250 VDC`, 15 mm pitch, `18 × 8 mm`)
   - `J1`: `JST B2B-PH-K-S(LF)(SN)` (vertical 2-pin JST-PH, 2.0 mm pitch)
   - `J2`: `Phoenix Contact 1715022` (`MKDS 1,5/ 2`, 2-pos 5.0 mm screw terminal)
   - `SW1`: `E-Switch 500ASSP1M2QE` (3 A SPDT slide switch, 2.54 mm pitch)
   - `SW2–SW5`: `Omron B3F-1000` (`6×6 mm` tactile pushbuttons)
