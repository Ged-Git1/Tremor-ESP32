# Master Bill of Materials (V6 — 51 Line Items, 74 Total Parts)

> **CRITICAL SAFETY WARNING:** Never connect the USB-C charging cable while the stimulation electrodes (`J2`) are attached to human skin. Connecting USB-C references system ground to the external charger or PC earth ground, breaching galvanic patient isolation. Always unplug the electrode cable before charging or debugging via USB-C.

## PCB Specifications
- **PCB rev B (latest — `hardware/kicad/revB/`):** `54 × 40 mm`, 2-layer, components on **both sides** (KiCad 10.0.8), 2× M2.5 mounting holes (`H1`, `H2`), includes CPL pick-and-place CSV (`V5_Tremor_revB-CPL.csv`) and 8-page assembly PDF (`V5_Tremor_revB__Assembly.pdf`).
- **PCB rev A (`hardware/kicad/revA/` & `hardware/gerbers/revA_2layer/`):** `72 × 52 mm`, 2-layer (components on top side only), 1.6 mm FR-4, 1 oz copper both layers, 3× M2.5 mounting holes (`H1`–`H3`, 2.7 mm NPTH), complete 5-sheet schematic PDF (`V5_Tremor_Schematic_revA.pdf`) and 2-layer Gerbers.

## V6 Master Component List

| Section | Reference(s) | Qty | Value / Part | Package / Footprint | Net / Function |
| --- | --- | ---: | --- | --- | --- |
| Power Entry | `J1` | 1 | JST-PH 2-pin Vertical (`B2B-PH-K-S`) | JST-PH Vertical THT (2.0 mm) | `BAT+ -> BAT_SW`, `BAT- -> GND` (1S LiPo + PCM) |
| Power Entry | `SW1` | 1 | SPDT slide switch (`E-Switch 500ASSP1M2QE`, 3 A) | 3-pin THT (2.54 mm pitch) | `BAT_SW -> VBAT` (Master power switch) |
| Power Entry | `C1` | 1 | 22 µF 10 V X5R | 0805 | `VBAT - GND` (Input bulk decoupling at `L2`) |
| Power Entry | `R32, R33` | 2 | 100 kΩ / 150 kΩ 1% | 0603 | `R32` (`5V -> USB_DET`), `R33` (`USB_DET -> GND`) |
| MCU Module | `U5` | 1 | Seeed Studio XIAO ESP32S3 Plus | XIAO Castellated | Underside `BAT+`/`BAT-` to `VBAT`/`GND`; `5V` pin to `USB_DET` |
| MCU Decoupling | `C13, C14` | 2 | 10 µF 10 V X5R | 0805 | `C13` (`3V3 - GND`), `C14` (`VBAT - GND` at `U5` pad) |
| 12 V Auxiliary Rail | `U1` | 1 | TPS61040 Boost Converter | SOT-23-5 | `VIN=VBAT`, `EN=BOOST12_EN` (`D16` / GPIO 10) |
| 12 V Auxiliary Rail | `L1` | 1 | 10 µH Power Inductor | 4×4 mm SMD | `VBAT -> SW12` (`Isat >= 0.5 A`) |
| 12 V Auxiliary Rail | `D1` | 1 | MBR0530 Schottky Diode | SOD-123 | `SW12 -> +12V` (30 V, 0.5 A) |
| 12 V Auxiliary Rail | `R1, R2` | 2 | 1.0 MΩ / 115 kΩ 1% | 0603 | `R1` (`+12V -> FB12`), `R2` (`FB12 -> GND`) -> `Vout = 11.95 V` |
| 12 V Auxiliary Rail | `C2, R20` | 2 | 4.7 µF 25 V / 100 kΩ | 0805 / 0603 | `C2` (`+12V - GND`), `R20` (`BOOST12_EN -> GND` pull-down) |
| HV Boost Stage | `U2` | 1 | MAX1771 DC-DC Controller | SOIC-8 | `V+ = +12V`, `SHDN = HV_SHDN` (`D9` / GPIO 8) |
| HV Boost Stage | `C3, C15, C4` | 3 | 10 µF / 100 nF / 100 nF | 0805 / 0603 | `C3`/`C15` (`+12V` bypass), `C4` (`REF - GND`) |
| HV Boost Stage | `R21, L2` | 2 | 100 kΩ / 33 µH | 0603 / >=6×6 mm | `R21` (`HV_SHDN` pull-up), `L2` (`VBAT -> SW_HV`, `Isat >= 1 A`) |
| HV Boost Stage | `Q1, R3, R4` | 3 | FQD12N20 / 10 Ω / 0.2 Ω | DPAK / 0603 / 1206 | `Q1` N-ch MOSFET, `R3` gate resistor, `R4` current sense (0.5 W) |
| HV Boost Stage | `D2, C5, C6` | 3 | ES1J / 10 µF 160 V / 100 nF 250 V | SMA / Radial THT Ø8 mm P3.5 / 1206 | `D2` rectifier (600 V, 1 A), `C5` (`Nichicon UVZ2C100MPD`, 160 V 105 °C), `C6` (`Murata GRM31CR72E104KW03L`, 250 V X7R) |
| HV Boost Stage | `D3, R5A, R5B` | 3 | SMBJ100A / 2× 261 kΩ | SMB / 1206 | `D3` TVS crowbar (100 V), `R5A`/`R5B` (522 kΩ total string for 80 V) |
| HV Boost Stage | `R6, R7, R8, C7` | 4 | 10 kΩ / 1.0 MΩ / 33 kΩ / 100 nF | 0603 / 1206 / 0603 | Feedback and ADC divider network (`HV_SENSE` on `D10` / GPIO 9) |
| Current Limiter | `R9, Q2, Q3` | 3 | 27 Ω / FQD12P20 / MMBTA92 | 1206 / DPAK / SOT-23 | ~24 mA constant current limiter ceiling (`~0.65 V / R9`) |
| Current Limiter | `D4, R10` | 2 | BZT52C12 / 100 kΩ | SOD-123 / 0805 | `D4` (12 V Zener `Vgs` clamp), `R10` (`LIM_G` pull-down) |
| H-Bridge & Drivers | `U3, U4` | 2 | IRS2004 Gate Drivers | SOIC-8 | Half-bridge drivers (`IN_A`/`IN_B`, `DRV_EN` on `D8` / GPIO 7) |
| H-Bridge & Drivers | `D5, D6, C8-C11` | 6 | US1D / 4× 1 µF 50 V X7R | SMA / 0805 | Bootstrap diodes (`US1D`), bootstrap/bypass capacitors (`Murata GRM21BR71H105KA12L`) |
| H-Bridge & Drivers | `Q4 - Q7` | 4 | FQD12N20 N-ch MOSFETs | DPAK (TO-252) | All-N-channel H-bridge switches (200 V) |
| H-Bridge & Drivers | `R15-R18, R22-R25` | 8 | 4× 10 Ω / 4× 100 kΩ | 0603 | Gate resistors (10 Ω) and gate-source pull-down resistors (100 kΩ) |
| H-Bridge & Drivers | `R11, R12, R13` | 3 | 100 kΩ Pull-downs | 0603 | `IN_A`, `IN_B`, `DRV_EN` pull-downs (keeps drivers off at boot) |
| Output Stage | `C12, R14, J2` | 3 | 1.0 µF 250 V / 100 kΩ / MKDS 1.5/2 | Radial THT P15 / 2512 / 5.0 mm THT | `C12` (`WIMA MKS4F041004F00JSSD`, DC-blocking film), `R14` (1 W bleed), `J2` (`Phoenix Contact 1715022`, 5.0 mm terminal) |
| IMU & Controls | `U6, R26, R27` | 3 | BMI270 Module / 4.7 kΩ | Header / 0603 | BMI270 6-axis IMU breakout (I2C on `D4`/`D5` / GPIO 5/6) |
| IMU & Controls | `SW2 - SW5` | 4 | 6×6 mm Tactile Buttons | THT / SMD 6×6 | `EMD+`, `EMD-`, `INT+`, `INT-` (wired to internal pull-ups; PCB rev4 adds `R28–R31` 1 kΩ series resistors) |

## Supplier Part Number Notes
See `bom_v6_revB_suppliers.csv` (and `bom_v5_rev4_suppliers.csv`) for the full 53-row supplier BOM with verified Manufacturer and DigiKey part numbers.

> **Sourcing Verification Note:** All high-voltage, power-path, and footprint-critical parts have been verified against distributor datasheets:
> - `C5`: **`Nichicon UVZ2C100MPD`** (`10 µF, 160 V, 105 °C`, Ø 8 mm × 11.5 mm, 3.5 mm pitch; DigiKey `493-1388-ND`).
> - `C6`: **`Murata GRM31CR72E104KW03L`** (`100 nF, 250 V, X7R, 1206`; DigiKey `490-3542-1-ND`).
> - `C12`: **`WIMA MKS4F041004F00JSSD`** (`1.0 µF, 250 VDC, ±5% PET film`, 15 mm pitch, `18 × 8 × 15 mm`; DigiKey `1928-MKS4F041004F00JSSD-ND`).
> - `J1`: **`JST B2B-PH-K-S(LF)(SN)`** (2-pin vertical JST-PH, 2.0 mm pitch; DigiKey `455-1704-ND`).
> - `J2`: **`Phoenix Contact 1715022`** (`MKDS 1,5/ 2`, 2-pos 5.0 mm screw terminal, 17.5 A / 400 V; DigiKey `277-1258-ND`).
> - `SW1`: **`E-Switch 500ASSP1M2QE`** (SPDT THT slide switch, 2.54 mm pitch, 3 A @ 28 VDC; DigiKey `EG2481-ND`).
> - `C2` (`CL21B475KAFNNNE`), `C3` (`GRM21BR61E106KA73L`), and `C8–C11` (`GRM21BR71H105KA12L`) upgraded from Y5V/mismatched SKUs to verified X7R/X5R MLCCs.
> - Double-check CPC/Farnell codes and `U5`/`U6` module SKUs in-cart before ordering.
