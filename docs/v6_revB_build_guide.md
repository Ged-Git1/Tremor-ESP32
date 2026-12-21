# Tremor ESP32 V6 (PCB rev B) — Step-by-Step Build & Assembly Order

> **HIGH-VOLTAGE SAFETY:** This PCB generates an **80 V, 24 mA** EMS output. **Never** connect USB-C while stimulation electrodes (`J2`) are attached to a person. Verify every high-voltage part rating (`C5` 160 V, `C6` 250 V, `C12` 250 V, `Q1`/`Q2`/`Q4`–`Q7` 200 V) before soldering.

- **Board:** `54.0 × 40.0 mm`, 2-layer FR-4, 1.6 mm, 1 oz Cu, double-sided assembly (`78` total footprints: `55` Bottom SMD + `11` Top SMD + `10` Top THT + `2` M2.5 mounting holes)
- **Reference Drawings:** `hardware/schematics_and_assembly/V6_Tremor_revB_Back_Assembly.pdf`, `hardware/schematics_and_assembly/V6_Tremor_revB_Front_Assembly.pdf`, `hardware/schematics_and_assembly/V6_Tremor_revB_Schematic.pdf`
- **Master BOM:** `hardware/bom_v6_revB_suppliers.csv`

## Build Strategy Summary
1. **Bottom Side SMD first (`B.Cu`, 55 parts):** Reflow or hand-solder from `0603` up to `SMB` diodes while the top side is bare and flat.
2. **Top Side SMD second (`F.Cu`, 11 parts):** Solder `D1`/`U1` → `L1` → `TO-252` MOSFETs → `L2` → `U5` (XIAO ESP32S3 Plus flat reflow with underside `BAT+`/`BAT-` pads `32`/`33`).
3. **Top Side THT third (`F.Cu`, 10 parts):** Install strictly from shortest (`SW2`–`SW5`) to tallest (`C12`) so parts seat flush against the PCB when inverted.
4. **Standoffs & Bring-Up Checks last:** Clean all rosin/no-clean flux thoroughly from the 80 V area (`C5`, `C6`, `D2`, `D3`, `Q1`, `Q2`, `Q4`–`Q7`, `C12`, `J2`) with 99% IPA before applying power.

---

## Phase 1 — Bottom Side SMD (`B.Cu`, 55 Parts — Lowest to Tallest)
Assemble the entire **Bottom (`B.Cu`)** side first while the Top side is still completely bare so the PCB lies dead-flat on the bench or hotplate. Reference `hardware/schematics_and_assembly/V6_Tremor_revB_Back_Assembly.pdf`.

### Step 1.1 — 0603 Resistors (`1.6 × 0.8 × 0.45 mm`, 26 parts)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 1 | **R1** | 1M | `R_0603` | Resistor 1% (12V aux rail) | Non-polarized | `Panasonic ERJ-3EKF1004V` (`P1.00MCCT-ND`) | 27.0, 31.0 |
| 2 | **R2** | 115k | `R_0603` | Resistor 1% (12V aux rail) | Non-polarized | `Panasonic ERJ-3EKF1153V` (`P115KCCT-ND`) | 28.8, 31.0 |
| 3 | **R3** | 10R | `R_0603` | Gate resistor (HV boost) | Non-polarized | `Panasonic ERJ-3EKF10R0V` (`P10.0HCCT-ND`) | 33.7, 22.6 |
| 4 | **R6** | 10k | `R_0603` | Resistor 1% (HV boost) | Non-polarized | `Panasonic ERJ-3EKF1002V` (`P10.0KCCT-ND`) | 33.0, 30.0 |
| 5 | **R8** | 33k | `R_0603` | Resistor 1% (HV boost) | Non-polarized | `Panasonic ERJ-3EKF3302V` (`P33.0KCCT-ND`) | 15.9, 8.4 |
| 6 | **R11** | 100k | `R_0603` | Pull-down (H-bridge) | Non-polarized | `Panasonic ERJ-3EKF1003V` (`P100KCCT-ND`) | 23.6, 7.9 |
| 7 | **R12** | 100k | `R_0603` | Pull-down (H-bridge) | Non-polarized | `Panasonic ERJ-3EKF1003V` (`P100KCCT-ND`) | 50.9, 10.4 |
| 8 | **R13** | 100k | `R_0603` | Pull-down (H-bridge) | Non-polarized | `Panasonic ERJ-3EKF1003V` (`P100KCCT-ND`) | 23.6, 14.2 |
| 9 | **R15** | 10R | `R_0603` | Gate resistor (H-bridge) | Non-polarized | `Panasonic ERJ-3EKF10R0V` (`P10.0HCCT-ND`) | 31.0, 2.6 |
| 10 | **R16** | 10R | `R_0603` | Gate resistor (H-bridge) | Non-polarized | `Panasonic ERJ-3EKF10R0V` (`P10.0HCCT-ND`) | 24.0, 2.6 |
| 11 | **R17** | 10R | `R_0603` | Gate resistor (H-bridge) | Non-polarized | `Panasonic ERJ-3EKF10R0V` (`P10.0HCCT-ND`) | 38.4, 2.6 |
| 12 | **R18** | 10R | `R_0603` | Gate resistor (H-bridge) | Non-polarized | `Panasonic ERJ-3EKF10R0V` (`P10.0HCCT-ND`) | 45.8, 2.6 |
| 13 | **R20** | 100k | `R_0603` | Resistor (12V aux rail) | Non-polarized | `Panasonic ERJ-3EKF1003V` (`P100KCCT-ND`) | 28.8, 34.2 |
| 14 | **R21** | 100k | `R_0603` | Resistor (HV boost) | Non-polarized | `Panasonic ERJ-3EKF1003V` (`P100KCCT-ND`) | 13.6, 35.0 |
| 15 | **R22** | 100k | `R_0603` | G-S pull-down (H-bridge) | Non-polarized | `Panasonic ERJ-3EKF1003V` (`P100KCCT-ND`) | 31.0, 4.2 |
| 16 | **R23** | 100k | `R_0603` | G-S pull-down (H-bridge) | Non-polarized | `Panasonic ERJ-3EKF1003V` (`P100KCCT-ND`) | 24.0, 4.6 |
| 17 | **R24** | 100k | `R_0603` | G-S pull-down (H-bridge) | Non-polarized | `Panasonic ERJ-3EKF1003V` (`P100KCCT-ND`) | 38.4, 4.6 |
| 18 | **R25** | 100k | `R_0603` | G-S pull-down (H-bridge) | Non-polarized | `Panasonic ERJ-3EKF1003V` (`P100KCCT-ND`) | 45.8, 4.6 |
| 19 | **R26** | 4.7k | `R_0603` | I2C pull-up (IMU) | Non-polarized | `Panasonic ERJ-3EKF4701V` (`P4.70KCCT-ND`) | 13.6, 25.0 |
| 20 | **R27** | 4.7k | `R_0603` | I2C pull-up (IMU) | Non-polarized | `Panasonic ERJ-3EKF4701V` (`P4.70KCCT-ND`) | 16.1, 25.0 |
| 21 | **R28** | 1k | `R_0603` | Series resistor (User controls) | Non-polarized | `Panasonic ERJ-3EKF1001V` (`P1.00KCCT-ND`) | 7.9, 4.3 |
| 22 | **R29** | 1k | `R_0603` | Series resistor (User controls) | Non-polarized | `Panasonic ERJ-3EKF1001V` (`P1.00KCCT-ND`) | 16.9, 4.3 |
| 23 | **R30** | 1k | `R_0603` | Series resistor (User controls) | Non-polarized | `Panasonic ERJ-3EKF1001V` (`P1.00KCCT-ND`) | 7.9, 12.5 |
| 24 | **R31** | 1k | `R_0603` | Series resistor (User controls) | Non-polarized | `Panasonic ERJ-3EKF1001V` (`P1.00KCCT-ND`) | 16.9, 12.5 |
| 25 | **R32** | 100k | `R_0603` | Resistor 1% (MCU) | Non-polarized | `Panasonic ERJ-3EKF1003V` (`P100KCCT-ND`) | 3.4, 35.0 |
| 26 | **R33** | 150k | `R_0603` | Resistor 1% (MCU) | Non-polarized | `Panasonic ERJ-3EKF1503V` (`P150KCCT-ND`) | 9.4, 8.4 |

### Step 1.2 — 0603 Ceramic Capacitors (`1.6 × 0.8 × 0.8 mm`, 3 parts)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 27 | **C4** | 100nF | `R_0603` | Ceramic X7R (HV boost) | Non-polarized | `Multicomp Pro MC0603B104K500CT` (`490-1349-1-ND`) | 37.5, 30.0 |
| 28 | **C7** | 100nF | `R_0603` | Ceramic X7R (HV boost) | Non-polarized | `Multicomp Pro MC0603B104K500CT` (`490-1349-1-ND`) | 19.0, 8.4 |
| 29 | **C15** | 100nF | `R_0603` | Ceramic X7R (HV boost) | Non-polarized | `Multicomp Pro MC0603B104K500CT` (`490-1349-1-ND`) | 28.2, 26.0 |

### Step 1.3 — 0805 Resistors (`2.0 × 1.25 × 0.6 mm`, 1 part)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 30 | **R10** | 100k | `R_0805` | Resistor (Current limiter) | Non-polarized | `Panasonic ERJ-6ENF1003V` (`P100KAECT-ND`) | 44.5, 20.0 |

### Step 1.4 — 0805 Ceramic Capacitors (`2.0 × 1.25 × 1.25 mm`, 9 parts)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 31 | **C1** | 22uF | `R_0805` | Ceramic X5R (10V) (Power entry) | Non-polarized | `Multicomp Pro MC0805B226K10AX` (`490-1810-1-ND`) | 31.0, 35.0 |
| 32 | **C2** | 4.7uF | `R_0805` | Ceramic X7R (25V) (12V aux rail) | Non-polarized | `Samsung Electro-Mechanics CL21B475KAFNNNE` (`1276-2969-1-ND`) | 33.0, 32.2 |
| 33 | **C3** | 10uF | `R_0805` | Ceramic X5R (25V) (HV boost) | Non-polarized | `Murata GRM21BR61E106KA73L` (`490-5523-1-ND`) | 30.0, 26.0 |
| 34 | **C8** | 1uF | `R_0805` | Ceramic X7R bootstrap (50V) (H-bridge) | Non-polarized | `Murata GRM21BR71H105KA12L` (`490-4736-1-ND`) | 33.5, 10.4 |
| 35 | **C9** | 1uF | `R_0805` | Ceramic X7R (50V) (H-bridge) | Non-polarized | `Murata GRM21BR71H105KA12L` (`490-4736-1-ND`) | 23.6, 11.0 |
| 36 | **C10** | 1uF | `R_0805` | Ceramic X7R bootstrap (50V) (H-bridge) | Non-polarized | `Murata GRM21BR71H105KA12L` (`490-4736-1-ND`) | 41.4, 11.6 |
| 37 | **C11** | 1uF | `R_0805` | Ceramic X7R (50V) (H-bridge) | Non-polarized | `Murata GRM21BR71H105KA12L` (`490-4736-1-ND`) | 51.3, 12.9 |
| 38 | **C13** | 10uF | `R_0805` | Ceramic X5R (10V) (MCU) | Non-polarized | `Multicomp Pro MC0805B106K10AX` (`490-10657-1-ND`) | 7.2, 38.8 |
| 39 | **C14** | 10uF | `R_0805` | Ceramic X5R (10V) (MCU) | Non-polarized | `Multicomp Pro MC0805B106K10AX` (`490-10657-1-ND`) | 23.0, 29.9 |

### Step 1.5 — 1206 Resistors (`3.2 × 1.6 × 0.6 mm`, 5 parts)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 40 | **R4** | 0.2R | `R_1206` | Current sense 1% (0.5W) (HV boost) | Non-polarized | `Vishay WSL1206R2000FEA` (`WSL1206.2CT-ND`) | 40.6, 22.6 |
| 41 | **R5A** | 261k | `R_1206` | Resistor 1% (HV boost) | Non-polarized | `Panasonic ERJ-8ENF2613V` (`P261KCCT-ND`) | 51.0, 31.5 |
| 42 | **R5B** | 261k | `R_1206` | Resistor 1% (HV boost) | Non-polarized | `Panasonic ERJ-8ENF2613V` (`P261KCCT-ND`) | 52.4, 25.7 |
| 43 | **R7** | 1M | `R_1206` | Resistor 1% (HV boost) | Non-polarized | `Panasonic ERJ-8ENF1004V` (`P1.0MCT-ND`) | 41.5, 38.4 |
| 44 | **R9** | 27R | `R_1206` | Resistor 1% (Current limiter) | Non-polarized | `Panasonic ERJ-8ENF27R0V` (`P27.0ACT-ND`) | 52.0, 19.6 |

### Step 1.6 — 1206 High-Voltage Capacitor (`3.2 × 1.6 × 1.6 mm`, 1 part — VERIFY 250 V!)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 45 | **C6** | 100nF 250V | `R_1206` | Ceramic X7R (250V) (HV boost) | Non-polarized | `Murata GRM31CR72E104KW03L` (`490-3542-1-ND`) | 46.5, 31.0 |

### Step 1.7 — 2512 Bleed Resistor (`6.3 × 3.2 × 0.65 mm`, 1 part)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 46 | **R14** | 100k 1W | `R_2512` | Bleed resistor (1W) (Output) | Non-polarized | `Panasonic ERJ-T14J104U` (`P100KLCT-ND`) | 29.0, 18.5 |

### Step 1.8 — SOT-23 Transistor & SOD-123 Zener (`~1.1–1.2 mm` height, 2 parts)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 47 | **D4** | BZT52C12 | `D_SOD-123` | 12V Zener (Current limiter) | Polarized — cathode band LEFT in bottom view (pad 1) | `Nexperia BZT52-C12,115` (`1727-2917-1-ND`) | 48.5, 23.5 |
| 48 | **Q3** | MMBTA92 | `SOT-23` | PNP (Current limiter) | 3-pin — single pin (Collector, pin 3) faces UP | `Diodes Inc MMBTA92-7-F` (`MMBTA92DICT-ND`) | 47.5, 20.5 |

### Step 1.9 — SOIC-8 Controller & Gate Driver ICs (`4.9 × 6.0 × 1.75 mm`, 3 parts — CHECK U4 180°!)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 49 | **U2** | MAX1771 | `SOIC-8` | Step-up controller (HV boost) | Polarized — Pin-1 dot BOTTOM-RIGHT in bottom view | `Maxim Integrated MAX1771CSA+` (`MAX1771CSA+-ND`) | 35.0, 26.0 |
| 50 | **U3** | IRS2004 | `SOIC-8` | Half-bridge driver (H-bridge) | Polarized — Pin-1 dot BOTTOM-RIGHT in bottom view | `Infineon IRS2004SPBF` (`IRS2004SPBF-ND`) | 28.5, 11.0 |
| 51 | **U4** | IRS2004 | `SOIC-8` | Half-bridge driver (H-bridge) | Polarized — Pin-1 dot TOP-LEFT in bottom view (180° vs U2/U3!) | `Infineon IRS2004SPBF` (`IRS2004SPBF-ND`) | 46.0, 11.0 |

### Step 1.10 — SMA & SMB High-Voltage Diodes (`2.2–2.4 mm` height, 4 parts)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 52 | **D2** | ES1J | `D_SMA` | Ultrafast rectifier (600V 1A) (HV boost) | Polarized — cathode band LEFT in bottom view (pad 1) | `Vishay ES1J-E3/63T` (`ES1J-FDICT-ND`) | 40.0, 33.0 |
| 53 | **D3** | SMBJ100A | `D_SMB` | TVS (100V) (HV boost) | Polarized — cathode band LEFT in bottom view (pad 1, TVS unidirectional) | `Bourns SMBJ100A` (`SMBJ100ACSCT-ND`) | 46.5, 27.5 |
| 54 | **D5** | US1D | `D_SMA` | Bootstrap diode (H-bridge) | Polarized — cathode band LEFT in bottom view (pad 1) | `Diodes Inc US1D-13-F` (`US1DDICT-ND`) | 28.5, 6.6 |
| 55 | **D6** | US1D | `D_SMA` | Bootstrap diode (H-bridge) | Polarized — cathode band RIGHT in bottom view (pad 1) | `Diodes Inc US1D-13-F` (`US1DDICT-ND`) | 46.0, 15.4 |

---

## Phase 2 — Top Side SMD (`F.Cu`, 11 Parts — Lowest to Tallest)
Flip the board to the **Top (`F.Cu`)** side. Reference `hardware/schematics_and_assembly/V6_Tremor_revB_Front_Assembly.pdf`. Solder all Top SMD parts *before* any through-hole components.

### Step 2.1 — SOD-123 Schottky Diode & SOT-23-5 Boost IC (`~1.1–1.45 mm` height, 2 parts)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 56 | **D1** | MBR0530 | `D_SOD-123` | Schottky (30V 0.5A) (12V aux rail) | Polarized — cathode band LEFT (pad 1) | `Diodes Inc MBR0530-7-F` (`MBR0530CT-ND`) | 38.6, 33.4 |
| 57 | **U1** | TPS61040 | `SOT-23-5` | Boost converter (12V aux rail) | 5-pin — 3 pins (1,2,3) face DOWN, 2 pins (4,5) face UP | `Texas Instruments TPS61040DBVR` (`296-17366-1-ND`) | 29.0, 33.2 |

### Step 2.2 — 4×4 mm Auxiliary Inductor (`4.0 × 4.0 × 1.8 mm`, 1 part)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 58 | **L1** | 10uH | `L_4x4` | Power inductor, Isat >=0.5A (12V aux rail) | Non-polarized (4×4×1.8 mm shielded SMD inductor) | `Bourns SRN4018-100M` (`SRN4018-100MCT-ND`) | 33.5, 33.2 |

### Step 2.3 — TO-252 (DPAK) 200 V Power MOSFETs (`6.6 × 10.0 × 2.3 mm`, 6 parts — WATCH Q2 P-CH!)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 59 | **Q1** | FQD12N20 | `TO-252` | N-ch MOSFET (200V) (HV boost) | Metal drain tab (pad 2) faces UP; gate/source leads face DOWN | `Fairchild / ON Semi FQD12N20TF` (`FQD12N20TFCT-ND`) | 36.0, 26.0 |
| 60 | **Q2** | FQD12P20 | `TO-252` | P-ch MOSFET (200V) (Current limiter) | Metal drain tab (pad 2) faces UP; gate/source leads face DOWN | `Fairchild / ON Semi FQD12P20TF` (`FQD12P20TFCT-ND`) | 44.5, 26.0 |
| 61 | **Q4** | FQD12N20 | `TO-252` | N-ch MOSFET (200V) (H-bridge) | Metal drain tab (pad 2) faces UP; gate/source leads face DOWN | `Fairchild / ON Semi FQD12N20TF` (`FQD12N20TFCT-ND`) | 32.6, 6.5 |
| 62 | **Q5** | FQD12N20 | `TO-252` | N-ch MOSFET (200V) (H-bridge) | Metal drain tab (pad 2) faces UP; gate/source leads face DOWN | `Fairchild / ON Semi FQD12N20TF` (`FQD12N20TFCT-ND`) | 25.2, 6.5 |
| 63 | **Q6** | FQD12N20 | `TO-252` | N-ch MOSFET (200V) (H-bridge) | Metal drain tab (pad 2) faces UP; gate/source leads face DOWN | `Fairchild / ON Semi FQD12N20TF` (`FQD12N20TFCT-ND`) | 40.0, 6.5 |
| 64 | **Q7** | FQD12N20 | `TO-252` | N-ch MOSFET (200V) (H-bridge) | Metal drain tab (pad 2) faces UP; gate/source leads face DOWN | `Fairchild / ON Semi FQD12N20TF` (`FQD12N20TFCT-ND`) | 47.4, 6.5 |

### Step 2.4 — 6×6 mm HV Boost Inductor (`6.1 × 6.1 × 3.2 mm`, 1 part)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 65 | **L2** | 33uH | `L_6x6` | Power inductor, Isat >=1A (HV boost) | Non-polarized (6.1×6.1×3.2 mm shielded HV boost inductor) | `Coilcraft MSS6132-333ML` (`MSS6132-333ML-ND`) | 28.5, 26.5 |

### Step 2.5 — Seeed Studio XIAO ESP32S3 Plus SMD Module (`21 × 17.5 × 4.5 mm`, 1 part)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 66 | **U5** | XIAO ESP32S3 Plus | `XIAO-ESP32-S3-Plus-SMD` | Seeed Studio (MCU) | USB-C faces LEFT edge; reflow underside BAT+/BAT- pads 32/33 flat to PCB | `Seeed Studio 113991107` (`1597-XIAO-ESP32S3-PLUS-ND`) | 11.0, 29.9 |

---

## Phase 3 — Top Side Through-Hole (`F.Cu`, 10 Parts — Shortest to Tallest)
Install THT parts from shortest to tallest so each component sits flush when the board is inverted for soldering. **Soldering caution:** On the bottom side, `C7` sits `0.50 mm` from `SW3`/`SW5` leads and `U3` sits `0.63 mm` from `J2` leads — keep THT solder fillets neat and flux-cleaned.

### Step 3.1 — 6×6 mm Tactile Pushbuttons (`4.3 mm` height, 4 parts)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 67 | **SW2** | 6x6 tact | `SW_PUSH_6mm` | Push button (User controls) | 4-pin THT — long 6.5 mm span horizontal (pads 1&3 top, 2&4 bottom) | `Omron B3F-1000` (`SW400-ND`) | 7.9, 4.3 |
| 68 | **SW3** | 6x6 tact | `SW_PUSH_6mm` | Push button (User controls) | 4-pin THT — long 6.5 mm span horizontal (pads 1&3 top, 2&4 bottom) | `Omron B3F-1000` (`SW400-ND`) | 16.9, 4.3 |
| 69 | **SW4** | 6x6 tact | `SW_PUSH_6mm` | Push button (User controls) | 4-pin THT — long 6.5 mm span horizontal (pads 1&3 top, 2&4 bottom) | `Omron B3F-1000` (`SW400-ND`) | 7.9, 12.5 |
| 70 | **SW5** | 6x6 tact | `SW_PUSH_6mm` | Push button (User controls) | 4-pin THT — long 6.5 mm span horizontal (pads 1&3 top, 2&4 bottom) | `Omron B3F-1000` (`SW400-ND`) | 16.9, 12.5 |

### Step 3.2 — JST-PH 2-Pin Vertical LiPo Header (`6.0 mm` height, 1 part)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 71 | **J1** | LiPo 1S | `JST_PH_2` | B2B-PH-K-S Vertical (LiPo 1S with PCM) (Power entry) | Polarized vertical JST-PH — Pin 1 (BAT+) LEFT, Pin 2 (GND) RIGHT | `JST B2B-PH-K-S(LF)(SN)` (`455-1704-ND`) | 27.0, 37.6 |

### Step 3.3 — SPDT 3 A Main Power Slide Switch (`~8.5 mm` height, 1 part)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 72 | **SW1** | Power | `SW_Slide_SPDT_P2.54` | 3A 28VDC power slide switch (Power entry) | 3-pin straight THT slide switch (2.54 mm pitch, 3 A) | `E-Switch 500ASSP1M2QE` (`EG2481-ND`) | 35.0, 37.6 |

### Step 3.4 — BMI270 6-Axis IMU Breakout on 1×4 Vertical Header (`~11 mm` height, 1 part)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 73 | **U6** | BMI270 module | `PinHeader_1x04` | 6-axis IMU breakout (IMU) | Vertical 1×4 header (2.54 mm) — Pin 1 (3V3) at BOTTOM; solder BMI270 breakout on top | `Bosch Sensortec / Adafruit BMI270 Breakout` (`1528-3561-ND`) | 1.4, 9.2 |

### Step 3.5 — 10 µF 160 V Radial Electrolytic Capacitor (`Ø 8 × 11.5 mm` height, 1 part — CHECK POLARITY!)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 74 | **C5** | 10uF 160V | `CP_Radial_D8_P3.5` | Electrolytic 160V 105°C (HV boost) | POLARIZED 160 V — long '+' lead LEFT (pad 1), white '-' stripe RIGHT (pad 2 GND) | `Nichicon UVZ2C100MPD` (`493-1388-ND`) | 45.5, 35.5 |

### Step 3.6 — 2-Pos 5.0 mm Electrode Screw Terminal (`13.8 mm` height, 1 part)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 75 | **J2** | Electrodes | `TerminalBlock_2P_P5.0` | Screw terminal block MKDS 1.5/2 (400V 17.5A) (Output) | 2-pos 5.0 mm screw terminal — wire entry faces DOWN (over Q4/Q5) | `Phoenix Contact 1715022` (`277-1258-ND`) | 28.5, 15.5 |

### Step 3.7 — 1.0 µF 250 V DC-Blocking Box Film Capacitor (`18 × 8 × 15.0 mm` height, 1 part — TALLEST)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 76 | **C12** | 1.0uF 250V | `C_Film_P15` | Film PET (250VDC 5% DC-blocking) (Output) | Non-polarized 250 V box film cap (15 mm pitch, 18×8×15 mm) | `WIMA MKS4F041004F00JSSD` (`1928-MKS4F041004F00JSSD-ND`) | 44.0, 15.5 |

---

## Phase 4 — Mechanical Hardware (2 Parts)
Install standoffs after final flux cleaning and visual inspection.

### Step 4.1 — M2.5 Mounting Standoffs & Screws (`2.7 mm` NPTH holes, 2 parts)

| # | Ref | Component Name / Value | Package | Description & Circuit Role | Orientation / Build Notes | MPN (DigiKey PN) | Pos X, Y (mm) |
| ---: | :---: | :--- | :--- | :--- | :--- | :--- | :---: |
| 77 | **H1** | M2.5 | `MountingHole_2.7mm_M2.5` | Screw + standoff (Mechanical) | Unplated 2.7 mm hole — install M2.5 nylon/brass standoff last | `Wurth Elektronik 965025031` (`732-2621-ND`) | 1.8, 1.8 |
| 78 | **H2** | M2.5 | `MountingHole_2.7mm_M2.5` | Screw + standoff (Mechanical) | Unplated 2.7 mm hole — install M2.5 nylon/brass standoff last | `Wurth Elektronik 965025031` (`732-2621-ND`) | 51.8, 37.8 |

---

## Phase 5 — Pre-Power Inspection & Staged Bring-Up Checklist
1. **IPA Flux Wash:** Scrub the entire HV boost & H-bridge zone (`U2`, `D2`, `D3`, `C5`, `C6`, `Q1`, `Q2`, `Q4`–`Q7`, `C12`, `J2`, `R5A`/`R5B`, `R7`) with 99% isopropyl alcohol and let dry completely. Flux residue under 80 V causes leakage and HV_SENSE drift.
2. **Continuity & Short Check (Power OFF, No Battery, No USB):**
   - Verify no short (`> 1 kΩ`) across `VBAT–GND`, `P12V–GND`, `3V3–GND`, and `HVP–GND`.
   - Verify `SW2`–`SW5` read open (`> 100 kΩ`) unpressed and `< 5 Ω` to `GND` only while pressed.
   - Double-check `Q2` is **P-channel `FQD12P20`** while `Q1, Q4, Q5, Q6, Q7` are **N-channel `FQD12N20`**.
   - Double-check `U4` pin-1 orientation is **180° rotated** relative to `U2` and `U3`, and `D6` cathode stripe faces **opposite** `D2`/`D5`.
3. **USB-C Flash & Safe-Charge Test (No Battery, No Electrodes):**
   - Plug in USB-C, flash `firmware/esp32s3_xiao_tremor_v6/esp32s3_xiao_tremor_v6.ino`.
   - Confirm Serial Monitor prints `[CHG] USB-C VBUS detected! Safe Charge Mode active.` and `HVP` stays at `0 V`.
4. **Battery Bring-Up with Dummy Load (Unplug USB-C first!):**
   - Connect a `1 kΩ / 2 W` test resistor across `J2` (never human skin for first bring-up).
   - Connect a 1S LiPo (with PCM) to `J1` and flip `SW1` ON.
   - Verify `+12 V` rail (`~11.95 V` at `C2`), `HVP` rail (`~79.8 V` at `C5`), and confirm `J2` outputs `0 V` in Standby until sustained 4–12 Hz shake locks the SPLL for `0.5 s`.
