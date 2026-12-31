# JLCPCB Manufacturing Package — Tremor ESP32 Rev E Stacked (`46 × 38 mm`)

Ready-to-upload Gerbers, Excellon drill files, JLCPCB-formatted SMT BOMs (pre-filled with verified LCSC Part #s), Pick & Place CPLs, and full matched assembly order tables for both stacked boards.

---

## Verified JLCPCB Assembly Orders
Both ready-to-upload BOMs and detailed assembly order reference CSVs (with clickable JLCPCB part links, Basic/Extended status, and swap notes) are included:

- **Board A — `RevE_LV_Top`:**
  - Upload BOM: [RevE_LV_Top_BOM_JLCPCB.csv](RevE_LV_Top/RevE_LV_Top_BOM_JLCPCB.csv)
  - Reference Order Table: [RevE_LV_Top_JLCPCB_Assembly_Order.csv](RevE_LV_Top/RevE_LV_Top_JLCPCB_Assembly_Order.csv) (est. parts `~$14.45` for 2 assembled / 5 PCBs before fees)
- **Board B — `RevE_HV_Bottom`:**
  - Upload BOM: [RevE_HV_Bottom_BOM_JLCPCB.csv](RevE_HV_Bottom/RevE_HV_Bottom_BOM_JLCPCB.csv)
  - Reference Order Table: [RevE_HV_Bottom_JLCPCB_Assembly_Order.csv](RevE_HV_Bottom/RevE_HV_Bottom_JLCPCB_Assembly_Order.csv) (est. parts `~$80.75` for 2 assembled / 5 PCBs before fees)

> **Real-time stock note:** JLCPCB stock and pricing fluctuate daily — always re-verify matches, quantities (assembled board count vs PCB count), and pin-1/rotation in JLCPCB's interactive 3D placement preview before checkout.
> - **Key swap notes:** `R33` uses **`C25755`** (`150 kΩ` Basic exact; `C25757` `160 kΩ` Extended also works). For `R7` (`1.0 MΩ 1206`), **`C17927`** (`UNI-ROYAL 1206W4F1004T5E`) is a verified `200 V` alternative if `C53224228` is out of stock.

---

## Pre-Order Checklist (Important!)
1. **`RevE_LV_Top` Connectivity Verified (`0` Unconnected Items):** All 3 `GND` airwires (`U5.33`, `R_HPD.2`, `R_USB_PD.2`) and both `U6` `starved_thermal` errors are fixed (`0` unconnected, `0` annular ring, `0` silkscreen warnings), and `RevE_LV_Top_gerbers.zip` has been regenerated.
2. **Verify `HV_80V` via clearances on `RevE_HV_Bottom`:** After bumping vias to `0.55 / 0.30 mm`, 18 `HV_80V` vias sit at `0.277–0.298 mm` (vs `0.300 mm` rule). All pass JLCPCB's 4-layer fabrication limits (`0.09 mm`), but nudging the tightest `HV_80V` tracks in KiCad gives full `0.30 mm` margin.
3. **Verify SMT Rotation in JLCPCB 3D Preview:** Always visually confirm pin-1 alignment on `U6` (BMI270), `U1`, `U2`, `U3`, `U4`, `U7`, `U8`, `U9`, `U10`, `U11`, `Q1–Q7`, `D1–D7`, `SW_PWR` (`4.2 mm` long edge horizontal), and `J1` (open end facing outward) before checkout.
4. **Verify HV Component Ratings (per `GEMINI.md`):**
   - `C5A/C5B/C5C`: `2.2 µF 100 V` X7R (`1210`, `C49326820`)
   - `C6`: `100 nF 250 V` X7R (`1206`, `C106241`)
   - `C12`: `2.2 µF 250 V` X7T (`2220`, `C435266` — upgraded from `1.0 µF` for half the pulse droop)
   - `R5A/R5B` (`261 kΩ`, `C488758`), `R7` (`1.0 MΩ`, `C53224228` or verified `200 V` `C17927`), `R10`/`R14` (`100 kΩ`, `C17900`), `R34` (`150 kΩ`, `C17916`): `200 V` rated (`1206`)
   - `R9`: **`68 Ω`** (`C17802` — do **not** accept `C17800` which is `681 Ω`!)
   - `C4, C7, C15, C19, C20`: **`50 V`** (`C307331` Basic — do **not** use `16 V` `C1525` on the `+12 V` rail)
   - `Q1` (`200 V`, `C501501`), `Q2` (`250 V`, `C19829430`), `Q3` (`300 V`, `C85182`), `Q4–Q7` (`240 V`, `C248309`), `D2` (`600 V`, `C42387332`), `D3` (`SMBJ100A`, `C353408`)
   - `U7/U8`: **`SMD-8P` wide body** (`GAQW214EH`, `C19188597`, `400 V`, `130 mA`) — do **not** use narrow `SOP-8` `GAQW214S` (`C7435121`)!
   - `L2`: **`33 µH` `5040` (`5.0 × 5.0 × 4.0 mm`)** (`jieerrui PNR5040-330-M`, `C55381767`, `1.35 A`) — fits cleanly inside the `5.60 mm` `SRP6060FA` pad span (do **not** use `6×6 mm` `YNR6028-330M` `C341059`, which overhangs the pads); verify `0°/90°` orientation in JLCPCB 3D preview (alt `C86618` Sunlord `SWPA5040S330MT`).

---

## Board A — `RevE_LV_Top` (2-Layer)
| Setting | Value |
| :--- | :--- |
| **Gerber ZIP** | `RevE_LV_Top/RevE_LV_Top_gerbers.zip` |
| **SMT BOM** | `RevE_LV_Top/RevE_LV_Top_BOM_JLCPCB.csv` (12 line items, all LCSC #s pre-filled) |
| **Assembly Order** | `RevE_LV_Top/RevE_LV_Top_JLCPCB_Assembly_Order.csv` |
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
| **SMT BOM** | `RevE_HV_Bottom/RevE_HV_Bottom_BOM_JLCPCB.csv` (44 line items, all SMT LCSC #s pre-filled) |
| **Assembly Order** | `RevE_HV_Bottom/RevE_HV_Bottom_JLCPCB_Assembly_Order.csv` |
| **SMT CPL** | `RevE_HV_Bottom/RevE_HV_Bottom_CPL_JLCPCB.csv` (74 placements) |
| **Dimensions** | `46.0 × 38.0 mm` |
| **Layers** | **4 Layers** (`1.6 mm` FR-4, `JLC04161H-7628`, `1 oz` outer / `0.5 oz` inner) |
| **Surface Finish** | **ENIG-RoHS** (recommended for `0.5 mm` pitch `TSSOP-10` `U9`/`U11`) |
| **SMT Assembly** | **Double-sided** (`Top` + `Bottom`) |
| **Hand-Solder / DNP** | **`J2, J3, J4`** (`Same Sky SJ1-2513-SMT-TR` `2.5 mm` SMT jacks — not on LCSC; hand-solder or use JLCPCB Global Sourcing), `J_HDR_A` & `J_HDR_B` (`1×10` `2.54 mm` male straight pin headers — solder facing **UP** to mate with Board A), `H1–H4` (`M2` standoffs) |
| **Blank LCSC Rows** | All SMT parts now have verified JLCPCB/LCSC Part #s pre-filled. Only **`J2, J3, J4`** (`Same Sky SJ1-2513-SMT-TR`) are left blank as DNP / hand-solder (or JLCPCB Global Sourcing). |
