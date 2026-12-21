# Rev C Compact BOM — JLCPCB Parts Audit (`@typecad/jlcpcb-parts`)

Checked [bom_revC_compact.csv](./bom_revC_compact.csv) against JLCPCB's Basic/Preferred component database using `jlcpcb-search` (`@typecad/jlcpcb-parts@1.2.0`).

> **Note on `@typecad/jlcpcb-parts`:** `jlcpcb-search` indexes JLCPCB's **Basic & Preferred** SMT library (zero/reduced feeder fee). High-voltage (`>= 100 V`), specialty IC, and connector parts are **JLCPCB Extended** or **Global Sourcing / hand-solder** parts and must be looked up on [jlcpcb.com/parts](https://jlcpcb.com/parts) during SMT order upload.

---

## 1. Verified JLCPCB Basic / Preferred Matches (54 of 82 Placements — \$0 Feeder Fee)

| Ref(s) | Qty | Value / Spec | Package | Verified LCSC | JLCPCB Part Number | Notes |
| :--- | :---: | :--- | :--- | :---: | :--- | :--- |
| `Q_PWR, Q_CHG` | 2 | `-30 V, -4 A` P-FET | `SOT-23` | **`C15127`** | `AO3401A` | Exact match |
| `Q_HOLD, Q_USB` | 2 | `60 V, 340 mA` N-FET | `SOT-23` | **`C22379475`** | `2N7002K` | Exact match |
| `D_SW` | 1 | Dual Schottky CC | `SOT-23` | **`C37704`** | `BAT54C,215` | Exact match |
| `SW_PWR` | 1 | `4 × 3 mm` micro tact | `SMD 4×3` | **`C720477`** | `TS-1088-AR02016` | Drop-in Basic/Pref alt for `PTS810` |
| `U1` | 1 | `+12 V` Boost IC | `SOT-23-5` | **`C7722`** | `TPS61040DBVR` | Exact match |
| `D1` | 1 | `40 V, 1 A` Schottky | `SOD-123` | **`C8598`** | `B5819W SL` | **Upgrade** over `MBR0530` (same `SOD-123`, Basic!) |
| `Q3` | 1 | `300 V` PNP | `SOT-23` | **`C20069146`** | `MMBTA92` | Exact match |
| `D4` | 1 | `12 V` Zener | `SOD-123` | **`C19077410`** | `BZT52C12` | Exact match |
| `C1` | 1 | `22 µF 25 V` X5R | `0805` | **`C45783`** | `CL21A226MAQNNNE` | Upgraded voltage margin (`25 V`) |
| `C2` | 1 | `4.7 µF 25 V` X5R | `0805` | **`C1779`** | `CL21A475KAQNNNE` | Exact package & voltage |
| `C3` | 1 | `10 µF 25 V` X5R | `0805` | **`C15850`** | `CL21A106KAYNNNE` | Exact match |
| `C13, C14` | 2 | `10 µF 10 V` X5R | `0603` | **`C19702`** | `CL10A106KP8NNNC` | Exact match |
| `C8–C11` | 4 | `1 µF 50 V` X5R | `0603` | **`C15849`** | `CL10A105KB8NNNC` | Exact package & voltage |
| `C4, C7, C15–C17` | 5 | `100 nF 50 V` X7R | `0402` | **`C307331`** | `CL05B104KB54PNC` | Upgraded voltage margin (`50 V`) |
| `R9` | 1 | `27 Ω 1%` | `0805` | **`C17594`** | `0805W8F270JT5E` | Exact match |
| `R10, R14` | 2 | `100 kΩ 1% 200 V 0.25 W` | `1206` | **`C17900`** | `1206W4F1003T5E` | Exact match (200 V rated) |
| `R_PU, R_HPD, R_UPD, R11–R13, R20–R25, R32` | 13 | `100 kΩ 1%` | `0402` | **`C25741`** | `0402WGF1003TCE` | Exact match |
| `R3, R15–R18` | 5 | `10 Ω 1%` | `0402` | **`C25077`** | `0402WGF100JTCE` | Exact match |
| `R26, R27` | 2 | `4.7 kΩ 1%` | `0402` | **`C25900`** | `0402WGF4701TCE` | Exact match |
| `R6` | 1 | `10.0 kΩ 1%` | `0402` | **`C25744`** | `0402WGF1002TCE` | Exact match |
| `R8` | 1 | `33 kΩ 1%` | `0402` | **`C25779`** | `0402WGF3302TCE` | Exact match |
| `R33` | 1 | `150 kΩ 1%` | `0402` | **`C25755`** | `0402WGF1503TCE` | Exact match |

*(Bonus note: `D5, D6` `BAV21WS` is available as **`C7420334`** in `SOD-323` if you shrink the `D5`/`D6` footprint from `SOD-123` to `SOD-323`.)*

---

## 2. JLCPCB Extended / Global Sourcing Parts (Not in Basic Library)

These **19 unique line items** (`26` placements + `U5` XIAO module) require JLCPCB **Extended** selection (`$3` feeder fee each) or **hand-solder / DigiKey** sourcing:

- **HV & Control ICs:** `U2` (`MAX1771CSA+`, `SOIC-8`), `U3/U4` (`IRS2004SPBF`, `SOIC-8`), `U6` (`Bosch BMI270`, `LGA-14` — strongly recommend JLCPCB SMT for LGA-14!).
- **200–240 V MOSFETs:** `Q1` (`BSC320N20NS3 G`, `TDSON-8`), `Q2` (`BSP92P`, `SOT-223`), `Q4–Q7` (`DMN24H11DS-7`, `SOT-23`).
- **High-Voltage Passives & Diodes:** `C5A–C5C` (`2.2 µF 100 V 1210` X7R), `C6` (`100 nF 250 V 1206` X7R), `C12` (`1.0 µF 250 V 2220` flex-term X7T), `D2` (`ES1JFL`, `SOD-123FL`), `D3` (`SMBJ100A`, `SMB`), `D5/D6` (`BAV21W`, `SOD-123` — or use Basic `C7420334` `SOD-323`).
- **Power Inductors & Precision Resistors:** `L1` (`10 µH 3×3 mm`), `L2` (`33 µH 6×6 mm`, `Isat >= 1 A`), `R4` (`0.2 Ω 0.5 W 1206`), `R5A/R5B` (`261 kΩ 1% 1206`), `R7` (`1.0 MΩ 1% 1206`), `R1` (`1.0 MΩ 1% 0402`), `R2` (`115 kΩ 1% 0402`).
- **Connectors & Module (Hand-Solder Recommended):** `U5` (`XIAO ESP32S3 Plus`), `J1` (`JST S2B-PH-SM4-TB`), `J2` (`Same Sky SJ1-2513-SMT-TR` 2.5 mm TENS jack).
