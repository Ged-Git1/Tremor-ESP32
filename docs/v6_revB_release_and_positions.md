# Tremor ESP32 V6 — PCB rev B Release Notes & Component Placement Table

- **Board:** `54.0 × 40.0 mm`, 2-layer FR-4, 1.6 mm, 1 oz Cu, double-sided assembly (`21` Front components + `2` M2.5 mounting holes + `55` Back SMD components = `78` footprints)
- **KiCad Version:** KiCad 10.0 (`V5_Tremor_revB.kicad_pcb`)
- **Board Origin (Bottom-Left `Edge.Cuts`):** `X = 109.38665 mm`, `Y = 121.77635 mm` (`Mid X = KiCad X - 109.38665`, `Mid Y = 121.77635 - KiCad Y`)
- **Active Firmware:** `firmware/esp32s3_xiao_tremor_v6/esp32s3_xiao_tremor_v6.ino`

## 1. DRC & Safety Verification Status

| Check | Original rev B Draft | Final V6 rev B |
| --- | ---: | ---: |
| DRC Errors | `22` | **`0`** |
| Unconnected Items | `9` | **`0`** |
| Copper / HV (`0.6 mm`) Clearances | violations present | **`0`** |
| Starved Thermals | `8` | **`0`** |
| Courtyard Overlaps | `3` | **`0`** |
| Silkscreen Warnings (`silk_over_copper`, `text_height`, `silk_overlap`, `silk_edge_clearance`) | `292` | **`0`** |
| Dangling Vias (`via_dangling`) | `2` | **`0`** |

## 2. Key V6 Engineering Fixes Applied to rev B

1. **Tactile Switch Pinout Fix (`SW2`–`SW5`, Omron `B3F-1000`):** Rewired all four 6×6 mm switches across their **switched `4.5 mm` Y-axis** (top pair pads `1 & 3` = `B1`–`B4`, bottom pair pads `2 & 4` = `GND`). Previously wired across the internally shorted `6.5 mm` X-axis, which would have dead-shorted all four buttons to `GND` and locked firmware in Safe Charge Mode on boot.
2. **Official Seeed Studio `XIAO-ESP32-S3-Plus-SMD` Footprint (`U5`):** Replaced the custom `U5` footprint with the official Seeed Studio SMD footprint aligned at `(120.40665, 91.87635)`, `180°`. Connected underside `BAT+` (`pad 32`) directly to `VBAT` and `BAT-` (`pad 33`) directly to `GND`, removed the redundant `3 × 5 mm` `Edge.Cuts` cutout, and moved the `HV_SENSE`, `HV_SHDN`, `DRV_EN`, and `SDA` vias clear of the extra edge half-hole pads (`D15`, `D18`, `D19`).
3. **High-Current Boost Primary Trace Widening:** Widened `VBAT`, `SW_HV`, and `CS` primary boost trunks from `0.4 mm` to **`0.8–1.0 mm`** (with automatic neckdowns only where tight IC/HV pin spacing requires) while preserving `0.6 mm` `HV_group_isolation` and `GND` plane continuity:
   - **`VBAT`:** 35 segments (`24/35` at `0.8–1.0 mm`; range `0.40–1.00 mm`)
   - **`SW_HV`:** 6 segments (`4/6` at `0.8–1.0 mm`; range `0.60–1.00 mm`)
   - **`CS`:** 9 segments (`7/9` at `0.8–1.0 mm`; range `0.70–1.00 mm`)
   - **`BAT_SW`:** 3 segments (`3/3` at **`0.80 mm`**)
4. **Verified Critical BOM & Footprint Fixes:**
   - **`C5`:** Replaced erroneous 25 V part with **`Nichicon UVZ2C100MPD`** (`10 µF, 160 V, 105 °C`, Ø 8 mm × 11.5 mm, 3.5 mm pitch; DigiKey `493-1388-ND`).
   - **`C6`:** Replaced underrated 50 V MLCC (`MC1206B104K500CT`) with **`Murata GRM31CR72E104KW03L`** (`100 nF, 250 V, X7R, 1206`; DigiKey `490-3542-1-ND`).
   - **`C12`:** Replaced erroneous 2.2 nF part (`PHE426MK4220JR05`) with **`WIMA MKS4F041004F00JSSD`** (`1.0 µF, 250 VDC, ±5% PET film`, 15 mm pitch, `18 × 8 × 15 mm`; DigiKey `1928-MKS4F041004F00JSSD-ND`).
   - **`J2`:** Replaced wrong 11-pin pluggable part (`1725665`) with **`Phoenix Contact 1715022`** (`MKDS 1,5/ 2`, 2-pos 5.0 mm screw terminal, 17.5 A / 400 V; DigiKey `277-1258-ND`).
   - **`SW1`:** Replaced 2.0 mm / 100 mA switch (`OS102011MS2QN1`) with **`E-Switch 500ASSP1M2QE`** (2.54 mm pitch, 3-pin THT SPDT, **3 A @ 28 VDC**; DigiKey `EG2481-ND`).
   - **`J1`:** Switched from overhanging right-angle `S2B-PH-K-S` to flush vertical **`JST B2B-PH-K-S(LF)(SN)`** (DigiKey `455-1704-ND`).
   - **`C2`, `C3`, `C8–C11`:** Upgraded Y5V/mismatched ceramic capacitor SKUs to verified X7R/X5R MLCCs (`Samsung CL21B475KAFNNNE`, `Murata GRM21BR61E106KA73L`, `Murata GRM21BR71H105KA12L`).
   - **KiCad 10 Metadata, 3D Models & Local Library:** Embedded hidden BOM properties on all 78 footprints, aligned KiCad 10 `.step` models on all 75 non-MH `V5_Tremor:*` footprints, created `V5_Tremor.pretty/` + `fp-lib-table` (`lib_footprint_issues: 77 -> 0`), and updated board silkscreen to `V6 TREMOR rev B`.
5. **GND Plane Stitching, Starved Thermals & Courtyard Fixes:** Added `GND` stitching vias and cleared `7` starved thermal pads via trace rerouting (`C7`, `R8`, `R10`, `C14`, `SW4.3`, `SW4.4`, `R20`) plus solid GND pad connection on `U1` pad 2 (`TPS61040` switch GND). Nudged `L1`, `U1`, `D5`, and `R22` (`0.15–0.40 mm`) to resolve all 3 courtyard overlaps while preserving `0.675 mm` HV clearance between `VB_A` and `OUT_A`.
6. **Clean Silkscreen (`0` Warnings):** Moved full component body outlines to `F.Fab`/`B.Fab`, converted silkscreen outlines to pad-clear IPC `fp_line` markings (with diode cathode bars & SOIC-8 pin-1 bevels), resized all 76 reference labels and 3 board markings to `>= 0.8 mm` height / `0.15 mm` stroke, and placed every label outside all component courtyards, pads, and board edges.

## 3. Components Modified / Relocated Since Original rev B Draft

| Ref | Side | Change |
| --- | --- | --- |
| `L1` | Top | Moved (33.500, 33.400) -> (33.500, 33.200) mm |
| `SW2` | Top | Rewired across switched 4.5 mm Y-axis (pads 1&3=signal, 2&4=GND) for Omron B3F-1000 |
| `SW3` | Top | Rewired across switched 4.5 mm Y-axis (pads 1&3=signal, 2&4=GND) for Omron B3F-1000 |
| `SW4` | Top | Rewired across switched 4.5 mm Y-axis (pads 1&3=signal, 2&4=GND) for Omron B3F-1000 |
| `SW5` | Top | Rewired across switched 4.5 mm Y-axis (pads 1&3=signal, 2&4=GND) for Omron B3F-1000 |
| `U1` | Top | Moved (29.000, 33.400) -> (29.000, 33.250) mm |
| `U5` | Top | Replaced custom footprint with official Seeed XIAO-ESP32-S3-Plus-SMD (rot=180°, direct BAT+/BAT- reflow, 3x5 mm cutout removed) |
| `D5` | Bottom | Moved (28.500, 7.000) -> (28.500, 6.600) mm |
| `R22` | Bottom | Moved (31.000, 4.600) -> (31.000, 4.200) mm |

## 4. Updated Component Placement Tables

### Front Side (`Top` / `F.Cu` — 21 Parts)

| Ref | Value | Footprint | Board Mid X (mm) | Board Mid Y (mm) | KiCad X (mm) | KiCad Y (mm) | Rot (°) |
| --- | --- | --- | ---: | ---: | ---: | ---: | ---: |
| `C5` | 10uF 160V | `CP_Radial_D8_P3.5` | 45.500 | 35.500 | 154.88665 | 86.27635 | 0 |
| `C12` | 1.0uF 250V | `C_Film_P15` | 44.000 | 15.500 | 153.38665 | 106.27635 | 0 |
| `D1` | MBR0530 | `D_SOD-123` | 38.600 | 33.400 | 147.98665 | 88.37635 | 0 |
| `J1` | LiPo 1S | `JST_PH_2` | 27.000 | 37.600 | 136.38665 | 84.17635 | 0 |
| `J2` | Electrodes | `TerminalBlock_2P_P5.0` | 28.500 | 15.500 | 137.88665 | 106.27635 | 0 |
| `L1` | 10uH | `L_4x4` | 33.500 | 33.200 | 142.88665 | 88.57635 | 0 |
| `L2` | 33uH | `L_6x6` | 28.500 | 26.500 | 137.88665 | 95.27635 | 0 |
| `Q1` | FQD12N20 | `TO-252` | 36.000 | 26.000 | 145.38665 | 95.77635 | 0 |
| `Q2` | FQD12P20 | `TO-252` | 44.500 | 26.000 | 153.88665 | 95.77635 | 0 |
| `Q4` | FQD12N20 | `TO-252` | 32.600 | 6.500 | 141.98665 | 115.27635 | 0 |
| `Q5` | FQD12N20 | `TO-252` | 25.200 | 6.500 | 134.58665 | 115.27635 | 0 |
| `Q6` | FQD12N20 | `TO-252` | 40.000 | 6.500 | 149.38665 | 115.27635 | 0 |
| `Q7` | FQD12N20 | `TO-252` | 47.400 | 6.500 | 156.78665 | 115.27635 | 0 |
| `SW1` | Power | `SW_Slide_SPDT_P2.54` | 35.000 | 37.600 | 144.38665 | 84.17635 | 0 |
| `SW2` | 6x6 tact | `SW_PUSH_6mm` | 7.900 | 4.300 | 117.28665 | 117.47635 | 0 |
| `SW3` | 6x6 tact | `SW_PUSH_6mm` | 16.900 | 4.300 | 126.28665 | 117.47635 | 0 |
| `SW4` | 6x6 tact | `SW_PUSH_6mm` | 7.900 | 12.500 | 117.28665 | 109.27635 | 0 |
| `SW5` | 6x6 tact | `SW_PUSH_6mm` | 16.900 | 12.500 | 126.28665 | 109.27635 | 0 |
| `U1` | TPS61040 | `SOT-23-5` | 29.000 | 33.250 | 138.38665 | 88.52635 | 0 |
| `U5` | XIAO ESP32S3 Plus | `XIAO-ESP32-S3-Plus-SMD` | 11.020 | 29.900 | 120.40665 | 91.87635 | 180 |
| `U6` | BMI270 module | `PinHeader_1x04` | 1.400 | 9.200 | 110.78665 | 112.57635 | 0 |

### Back Side (`Bottom` / `B.Cu` — 55 Parts)

| Ref | Value | Footprint | Board Mid X (mm) | Board Mid Y (mm) | KiCad X (mm) | KiCad Y (mm) | Rot (°) |
| --- | --- | --- | ---: | ---: | ---: | ---: | ---: |
| `C1` | 22uF | `R_0805` | 31.000 | 35.000 | 140.38665 | 86.77635 | 0 |
| `C2` | 4.7uF | `R_0805` | 33.000 | 32.200 | 142.38665 | 89.57635 | 0 |
| `C3` | 10uF | `R_0805` | 30.000 | 26.000 | 139.38665 | 95.77635 | 0 |
| `C4` | 100nF | `R_0603` | 37.500 | 30.000 | 146.88665 | 91.77635 | 0 |
| `C6` | 100nF 250V | `R_1206` | 46.500 | 31.000 | 155.88665 | 90.77635 | 0 |
| `C7` | 100nF | `R_0603` | 19.000 | 8.400 | 128.38665 | 113.37635 | 0 |
| `C8` | 1uF | `R_0805` | 33.500 | 10.400 | 142.88665 | 111.37635 | 0 |
| `C9` | 1uF | `R_0805` | 23.600 | 11.000 | 132.98665 | 110.77635 | 180 |
| `C10` | 1uF | `R_0805` | 41.400 | 11.600 | 150.78665 | 110.17635 | 0 |
| `C11` | 1uF | `R_0805` | 51.300 | 12.900 | 160.68665 | 108.87635 | 0 |
| `C13` | 10uF | `R_0805` | 7.210 | 38.800 | 116.59665 | 82.97635 | 0 |
| `C14` | 10uF | `R_0805` | 23.000 | 29.900 | 132.38665 | 91.87635 | 0 |
| `C15` | 100nF | `R_0603` | 28.200 | 26.000 | 137.58665 | 95.77635 | 0 |
| `D2` | ES1J | `D_SMA` | 40.000 | 33.000 | 149.38665 | 88.77635 | 0 |
| `D3` | SMBJ100A | `D_SMB` | 46.500 | 27.500 | 155.88665 | 94.27635 | 0 |
| `D4` | BZT52C12 | `D_SOD-123` | 48.500 | 23.500 | 157.88665 | 98.27635 | 0 |
| `D5` | US1D | `D_SMA` | 28.500 | 6.600 | 137.88665 | 115.17635 | 0 |
| `D6` | US1D | `D_SMA` | 46.000 | 15.400 | 155.38665 | 106.37635 | 0 |
| `Q3` | MMBTA92 | `SOT-23` | 47.500 | 20.500 | 156.88665 | 101.27635 | 0 |
| `R1` | 1M | `R_0603` | 27.000 | 31.000 | 136.38665 | 90.77635 | 0 |
| `R2` | 115k | `R_0603` | 28.800 | 31.000 | 138.18665 | 90.77635 | 0 |
| `R3` | 10R | `R_0603` | 33.700 | 22.600 | 143.08665 | 99.17635 | 0 |
| `R4` | 0.2R | `R_1206` | 40.600 | 22.600 | 149.98665 | 99.17635 | 0 |
| `R5A` | 261k | `R_1206` | 51.000 | 31.500 | 160.38665 | 90.27635 | 0 |
| `R5B` | 261k | `R_1206` | 52.400 | 25.700 | 161.78665 | 96.07635 | 0 |
| `R6` | 10k | `R_0603` | 33.000 | 30.000 | 142.38665 | 91.77635 | 0 |
| `R7` | 1M | `R_1206` | 41.500 | 38.400 | 150.88665 | 83.37635 | 0 |
| `R8` | 33k | `R_0603` | 15.900 | 8.400 | 125.28665 | 113.37635 | 0 |
| `R9` | 27R | `R_1206` | 52.000 | 19.600 | 161.38665 | 102.17635 | 0 |
| `R10` | 100k | `R_0805` | 44.500 | 20.000 | 153.88665 | 101.77635 | 0 |
| `R11` | 100k | `R_0603` | 23.600 | 7.900 | 132.98665 | 113.87635 | 0 |
| `R12` | 100k | `R_0603` | 50.900 | 10.400 | 160.28665 | 111.37635 | 0 |
| `R13` | 100k | `R_0603` | 23.600 | 14.200 | 132.98665 | 107.57635 | 0 |
| `R14` | 100k 1W | `R_2512` | 29.000 | 18.500 | 138.38665 | 103.27635 | 0 |
| `R15` | 10R | `R_0603` | 31.000 | 2.600 | 140.38665 | 119.17635 | 0 |
| `R16` | 10R | `R_0603` | 24.000 | 2.600 | 133.38665 | 119.17635 | 0 |
| `R17` | 10R | `R_0603` | 38.400 | 2.600 | 147.78665 | 119.17635 | 0 |
| `R18` | 10R | `R_0603` | 45.800 | 2.600 | 155.18665 | 119.17635 | 0 |
| `R20` | 100k | `R_0603` | 28.800 | 34.200 | 138.18665 | 87.57635 | 0 |
| `R21` | 100k | `R_0603` | 13.560 | 35.000 | 122.94665 | 86.77635 | 0 |
| `R22` | 100k | `R_0603` | 31.000 | 4.200 | 140.38665 | 117.57635 | 0 |
| `R23` | 100k | `R_0603` | 24.000 | 4.600 | 133.38665 | 117.17635 | 0 |
| `R24` | 100k | `R_0603` | 38.400 | 4.600 | 147.78665 | 117.17635 | 0 |
| `R25` | 100k | `R_0603` | 45.800 | 4.600 | 155.18665 | 117.17635 | 0 |
| `R26` | 4.7k | `R_0603` | 13.560 | 25.000 | 122.94665 | 96.77635 | 0 |
| `R27` | 4.7k | `R_0603` | 16.100 | 25.000 | 125.48665 | 96.77635 | 0 |
| `R28` | 1k | `R_0603` | 7.900 | 4.300 | 117.28665 | 117.47635 | 0 |
| `R29` | 1k | `R_0603` | 16.900 | 4.300 | 126.28665 | 117.47635 | 0 |
| `R30` | 1k | `R_0603` | 7.900 | 12.500 | 117.28665 | 109.27635 | 0 |
| `R31` | 1k | `R_0603` | 16.900 | 12.500 | 126.28665 | 109.27635 | 0 |
| `R32` | 100k | `R_0603` | 3.400 | 35.000 | 112.78665 | 86.77635 | 0 |
| `R33` | 150k | `R_0603` | 9.400 | 8.400 | 118.78665 | 113.37635 | 0 |
| `U2` | MAX1771 | `SOIC-8` | 35.000 | 26.000 | 144.38665 | 95.77635 | 0 |
| `U3` | IRS2004 | `SOIC-8` | 28.500 | 11.000 | 137.88665 | 110.77635 | 0 |
| `U4` | IRS2004 | `SOIC-8` | 46.000 | 11.000 | 155.38665 | 110.77635 | 0 |

### Mechanical Mounting Holes (`NPTH` — 2 Holes)

| Ref | Spec | Footprint | Board Mid X (mm) | Board Mid Y (mm) | KiCad X (mm) | KiCad Y (mm) |
| --- | --- | --- | ---: | ---: | ---: | ---: |
| `H1` | M2.5 | `MountingHole_2.7mm_M2.5` | 1.800 | 1.800 | 111.18665 | 119.97635 |
| `H2` | M2.5 | `MountingHole_2.7mm_M2.5` | 51.800 | 37.800 | 161.18665 | 83.97635 |

## 5. Manufacturing Package Files

- **KiCad Board / Project / Rules:** `hardware/kicad/revB/V5_Tremor_revB.kicad_pcb`, `V5_Tremor_revB.kicad_pro`, `V5_Tremor_revB.kicad_dru`
- **Pick-and-Place CPL (JLCPCB format):** `hardware/kicad/revB/V6_Tremor_revB-CPL.csv` (and synced `V5_Tremor_revB-CPL.csv`)
- **Pick-and-Place Position (KiCad native):** `hardware/kicad/revB/V6_Tremor_revB-kicad-pos.csv`
- **V6 rev B Supplier BOM:** `hardware/bom_v6_revB_suppliers.csv`
- **2-Layer Gerbers & Excellon Drills:** `hardware/gerbers/revB_2layer_v6/`
- **Assembly & Silkscreen Drawings:** `hardware/schematics_and_assembly/V6_Tremor_revB_Front_Assembly.pdf`, `V6_Tremor_revB_Back_Assembly.pdf`
