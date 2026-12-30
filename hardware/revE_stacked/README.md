# Tremor ESP32 — Revision E Stacked Two-PCB TPNS Design (`46 × 38 mm`)

A two-board stacked KiCad 10 hardware revision using **`2.54 mm` THT pin headers** (`J_HDR_A` + `J_HDR_B`) and **4× aligned M2 mounting holes** (`H1`–`H4`). Keeps BLE/IMU cleanly separated from the `80 V` boost, H-bridge, and TPNS PhotoMOS mux — **with zero `80 V` or `HV_FB` signals crossing the stacking pins**.

*(Leaves `revA`, `revB`, `revC_compact`, `revD`, and `revD_compact` untouched.)*

## Mechanical Stack Summary
- **Footprint:** Both boards **`46.0 × 38.0 mm`** (`1,748 mm²`), outline `(100, 100) → (146, 138)`.
- **Mated Height:** `~14–16 mm` with standard `2.54 mm` male/female pin headers + `8–10 mm` M2 nylon/brass standoffs.
- **Mounting Holes (`2.2 mm` NPTH M2):** `H1 (102.5, 102.5)`, `H2 (143.5, 102.5)`, `H3 (102.5, 135.5)`, `H4 (143.5, 135.5)`.

| Board | Layers | Subsystems | Key Files |
| :--- | :---: | :--- | :--- |
| **Board A (`RevE_LV_Top`)** | 2-layer | `U5` (XIAO ESP32-S3 Plus), `U6` (BMI270 IMU), `J1` (LiPo), soft-power load switch (`SW_PWR`, `Q_PWR`/`Q_CHG`/`Q_HOLD`/`Q_USB`, `D_SW`), `USB_DET` divider (`R32`/`R33`), RF keepout | [RevE_LV_Top.kicad_pro](RevE_LV_Top/RevE_LV_Top.kicad_pro), [Schematic PDF](RevE_LV_Top/RevE_LV_Top_Schematic.pdf) |
| **Board B (`RevE_HV_Bottom`)** | 4-layer | `+12 V` boost (`U1`), `80 V` boost (`U2` + `C18` `1 nF` `HV_FB` filter), `R9 = 68 Ω` (`~9.5 mA`), `MCP4728` (`U9`) + `TLV2372` (`U10`) + `R34` (`150 kΩ` 200 V) programmable `I_LIM`/HV trim, `ADS1015` (`U11`) + `D7` (`BAT54S`) open-lead sense, H-bridge (`U3`/`U4`/`Q4–Q7`/`C12`), TPNS 3-ch PhotoMOS mux (`U7`/`U8` `AQW214S`), **`3× 2.5 mm` TENS jacks (`J2`–`J4`)** | [RevE_HV_Bottom.kicad_pro](RevE_HV_Bottom/RevE_HV_Bottom.kicad_pro), [Schematic PDF](RevE_HV_Bottom/RevE_HV_Bottom_Schematic.pdf) |

---

## Inter-Board Stacking Pinout (`2× 1×10`, `2.54 mm` pitch — Identical `(X, Y)` on Both Boards)

### `J_HDR_A` at `(123.0, 102.5)` — Power, I2C & HV Control
| Pin | Net | Direction (A → B) | Notes |
| :---: | :--- | :---: | :--- |
| 1 | `VBAT_SW` | A → B | Parallel power pin 1/2 (boost startup current) |
| 2 | `VBAT_SW` | A → B | Parallel power pin 2/2 |
| 3 | `GND` | Shared | Power return |
| 4 | `GND` | Shared | Power return |
| 5 | `3V3` | A → B | Logic rail for `U9`/`U10`/`U11`/`D7`/`R21` |
| 6 | `I2C_SDA` | Bidir | `D4` / GPIO 5 (`U6`, `U9` `0x60`, `U11` `0x48`) |
| 7 | `I2C_SCL` | A → B | `D5` / GPIO 6 |
| 8 | `BOOST12_EN` | A → B | `D16` / GPIO 10 (`R20` 100 kΩ pull-down on Board B) |
| 9 | `HV_SHDN` | A → B | `D9` / GPIO 8 (`R21` 100 kΩ pull-up to `3V3` on Board B) |
| 10 | `HV_SENSE` | B → A | `D10` / GPIO 9 (`ADC1_CH8`, `0–2.6 V` scaled) |

### `J_HDR_B` at `(123.0, 135.5)` — H-Bridge & TPNS Mux Control
| Pin | Net | Direction (A → B) | Notes |
| :---: | :--- | :---: | :--- |
| 1 | `GND` | Shared | Signal return |
| 2 | `DRV_EN` | A → B | `D8` / GPIO 7 (`R13` 100 kΩ pull-down on Board B) |
| 3 | `IN_A` | A → B | `D0` / GPIO 1 (`R11` 100 kΩ pull-down on Board B) |
| 4 | `IN_B` | A → B | `D1` / GPIO 2 (`R12` 100 kΩ pull-down on Board B) |
| 5 | `GND` | Shared | Shielding between H-bridge & mux controls |
| 6 | `MUX_MED` | A → B | `D6` / GPIO 43 (`R28` 330 Ω on Board B) |
| 7 | `MUX_RAD` | A → B | `D7` / GPIO 44 (`R29` 330 Ω on Board B) |
| 8 | `MUX_ULN` | A → B | `D14` / GPIO 41 (`R30` 330 Ω on Board B) |
| 9 | `GND` | Shared | Mux LED return |
| 10 | `NC_KEY` | — | Optional keyed pin (clip male / plug female) |

---

## Safety & Layout Invariants
1. **Fail-safe on disconnect:** `R20`, `R21`, and `R11–R13` all live on **Board B**, so unplugging or loosening the stacking headers forces `+12 V`, `80 V`, and the H-bridge strictly **OFF**.
2. **No HV across headers:** `HV_80V`, `HV_FB`, `SW_HV`, `LIM_S`, `ELEC_A`/`B`, and `OUT_*` stay 100% on Board B.
3. **`In1.Cu` isolation cutout:** Board B's `GND` plane stops at `X = 138.8` so LV `GND` stays strictly isolated from HV `ELEC_A`/`ELEC_B`/`OUT_*` under `U7`/`U8` and `J2`–`J4`.
4. **Input decoupling:** `C1` (`22 µF`) sits directly beside `L2` on Board B.
5. **USB-C isolation warning:** Never connect electrodes while USB-C is plugged in.

## 3D Printable TPU Enclosure (`enclosure/`)
- **Enclosure & Pixel-Style Watch Strap:** [enclosure/README.md](enclosure/README.md) (`Case_And_Pixel_Strap_TPU.stl`, `PCB_Carrier_Shelf.stl`, `Top_Lid_TPU.stl`, plus parametric `.f3d` and `.step` CAD files — sized for Rev E stacked PCBs + `52 × 34 × 10 mm` `2000 mAh` LiPo, with external access only for the `3× 2.5 mm` jacks and `SW_PWR` power button).
- **JLCPCB Manufacturing Package:** [jlcpcb/JLCPCB_ORDER_NOTES.md](jlcpcb/JLCPCB_ORDER_NOTES.md)

## Next Step Before Fabrication
Both boards pass placement, courtyard, and schematic PDF checks with **`0` overlaps / `0` placement errors**. Open each `.kicad_pcb` in KiCad PCBNew (or Freerouting) to route the signal traces, re-run DRC, and export Gerbers/BOM/CPL.
