# JLCPCB Manufacturing Package — Tremor ESP32 Rev E Stacked (`46 × 38 mm`)

Ready-to-upload Gerbers, Excellon drill files, JLCPCB-formatted SMT BOMs, and Pick & Place CPLs for both stacked boards.

---

## Pre-Order Checklist (Important!)
1. **`RevE_LV_Top` Connectivity Verified (`0` Unconnected Items):** All 3 `GND` airwires (`U5.33`, `R_HPD.2`, `R_USB_PD.2`) and both `U6` `starved_thermal` errors are fixed (`0` unconnected, `0` annular ring, `0` silkscreen warnings), and `RevE_LV_Top_gerbers.zip` has been regenerated.
2. **Verify `HV_80V` via clearances on `RevE_HV_Bottom`:** After bumping vias to `0.55 / 0.30 mm`, 18 `HV_80V` vias sit at `0.277–0.298 mm` (vs `0.300 mm` rule). All pass JLCPCB's 4-layer fabrication limits (`0.09 mm`), but nudging the tightest `HV_80V` tracks in KiCad gives full `0.30 mm` margin.
3. **Verify SMT Rotation in JLCPCB 3D Preview:** Always visually confirm pin-1 alignment on `U6` (BMI270), `U1`, `U2`, `U3`, `U4`, `U7`, `U8`, `U9`, `U10`, `U11`, `Q1–Q7`, `D1–D7`, and `J1–J4` in JLCPCB's interactive placement viewer before checkout.
4. **Verify HV Component Ratings (per `GEMINI.md`):**
   - `C5A/C5B/C5C`: `2.2 µF 100 V` X7R (`1210`)
   - `C6`: `100 nF 250 V` X7R (`1206`)
   - `C12`: `1.0 µF 250 V` X7T (`2220`)
   - `R5A/R5B` (`261 kΩ`), `R7` (`1.0 MΩ`), `R10`/`R14` (`100 kΩ`), `R34` (`150 kΩ`): `200 V` rated (`1206`)
   - `Q1` (`200 V`), `Q2` (`-240 V`), `Q3` (`300 V`), `Q4–Q7` (`240 V`), `D2` (`600 V`), `D3` (`SMBJ100A`), `U7/U8` (`400 V` PhotoMOS).

---

## Board A — `RevE_LV_Top` (2-Layer)
| Setting | Value |
| :--- | :--- |
| **Gerber ZIP** | `RevE_LV_Top/RevE_LV_Top_gerbers.zip` |
| **SMT BOM** | `RevE_LV_Top/RevE_LV_Top_BOM_JLCPCB.csv` (12 line items) |
| **SMT CPL** | `RevE_LV_Top/RevE_LV_Top_CPL_JLCPCB.csv` (21 placements) |
| **Dimensions** | `46.0 × 38.0 mm` |
| **Layers** | **2 Layers** (`1.6 mm` FR-4, `1 oz` copper) |
| **Surface Finish** | **ENIG-RoHS** (recommended for `U6` BMI270 LGA-14) or LeadFree HASL |
| **SMT Assembly** | **Double-sided** (`Top` + `Bottom`; `U6` is on `Bottom`) |
| **Hand-Solder / DNP** | `U5` (Seeed XIAO ESP32-S3 Plus), `J_HDR_A` & `J_HDR_B` (`1×10` `2.54 mm` female stacking sockets), `H1–H4` (`M2` standoffs) |

---

## Board B — `RevE_HV_Bottom` (4-Layer)
| Setting | Value |
| :--- | :--- |
| **Gerber ZIP** | `RevE_HV_Bottom/RevE_HV_Bottom_gerbers.zip` |
| **SMT BOM** | `RevE_HV_Bottom/RevE_HV_Bottom_BOM_JLCPCB.csv` (43 line items) |
| **SMT CPL** | `RevE_HV_Bottom/RevE_HV_Bottom_CPL_JLCPCB.csv` (74 placements) |
| **Dimensions** | `46.0 × 38.0 mm` |
| **Layers** | **4 Layers** (`1.6 mm` FR-4, `JLC04161H-7628`, `1 oz` outer / `0.5 oz` inner) |
| **Surface Finish** | **ENIG-RoHS** (recommended for `0.5 mm` pitch `TSSOP-10` `U9`/`U11`) |
| **SMT Assembly** | **Double-sided** (`Top` + `Bottom`) |
| **Hand-Solder / DNP** | `J_HDR_A` & `J_HDR_B` (`1×10` `2.54 mm` male straight pin headers — solder facing **UP** to mate with Board A), `H1–H4` (`M2` standoffs) |
| **Blank LCSC Rows** | A few specialty parts (`L1`, `L2`, `R1/R2`, `R4`, `R5A/R5B`, `R7`, `R34`, `C12`, `J2–J4`, `SW_PWR`) have blank `LCSC Part #` so you can pick your preferred in-stock LCSC equivalent (matching voltage/footprint ratings) directly in JLCPCB's BOM matcher. |
