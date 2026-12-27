# Tremor ESP32 — Rev D Compact Expanded (`54 × 43 mm`, 4-Layer)

> **Base:** Expanded from **Rev C Compact** (`39 × 33 mm` → **`54 × 43 mm`**, 4-layer FR-4, Option B ultra-slim). `hardware/revC_compact/` and `hardware/kicad/revD/` remain untouched.

---

## 1. Integrated Subsystems Placed on the Board (`17` New Footprints)

### A. On-Board TPNS 3-Channel PhotoMOS Mux + `3× 2.5 mm` Outputs (Right Strip `X: 139–154 mm`)
- **`J2` (`MED`), `J3` (`RAD`), `J4` (`ULN`):** Three `2.5 mm` SMD TENS jacks (`Same Sky SJ1-2513-SMT-TR`); all share `ELEC_B` (`COM_RET`) return.
- **`U7`, `U8`:** Dual `400 V` bidirectional PhotoMOS relays (**`AQW214S`** / `TLP222G-2`, wide `SOP-8_PhotoMOS_W9.4mm` SMD on `B.Cu` with dashed HV isolation barrier).
- **`R28–R30`:** `330 Ω` (`0402`) LED drive resistors from `U5` **`D6`** (`MUX_MED`), **`D7`** (`MUX_RAD`), and **`D14`** (`MUX_ULN`).

### B. Programmable Constant-Current Source & Dynamic HV Rail (Bottom Strip `Y: 134–142 mm`)
- **`U9` (`MCP4728`):** Quad 12-bit I2C DAC (`0x60` on `D4`/`D5`, `TSSOP-10`) + **`C19`** (`100 nF` `0402` bypass).
- **`U10` (`TLV2372`):** Dual rail-to-rail op-amp (`SOIC-8`) driving **`R31`** (`10 kΩ` `0402` → `LIM_G`) for software-selectable `0.5–15 mA` peak current.
- **`R34`:** `150 kΩ` `1%` **`200 V`** (`1206`) from `DAC_B` → **`HV_FB`** for dynamic `40–80 V` boost rail trimming.
- **`R9`:** Updated from `27 Ω` (`~24 mA`) → **`68 Ω` `1%` (`0805`, `~9.5 mA`)** safe hardware default.

### C. Electrode Impedance / Open-Lead Contact Detection (Bottom Strip `Y: 134–142 mm`)
- **`U11` (`ADS1015`):** 12-bit I2C ADC (`0x48` on `D4`/`D5`, `TSSOP-10`) + **`C20`** (`100 nF` `0402` bypass).
  *(Uses I2C because all `ADC1` pins `GPIO 1–10` are occupied on the XIAO ESP32-S3 Plus.)*
- **`R35` (`10 kΩ` `0402`) + `C21` (`1 nF` `0402`) + `D7` (`BAT54S` `SOT-23`):** Protected sense tap from `LIM_S` (`R9`) clamped to `3V3`/`GND`.

### D. Retained Rev B/C Fixes
- **`C18`** (`1 nF` `0402` `HV_FB` filter cap across `R6`).
- All HV ratings preserved (`C12` `250 V` 2220, `C5A–C` `100 V` 1210, `Q1` `200 V` TDSON-8, `Q4–Q7` `240 V`).
- `PIN_USB_DET` (`D13`), `PIN_BOOST12_EN` (`D16`), `PIN_HV_SENSE` (`D10` / `ADC1_CH8`).

---

## 2. Routing & DRC Status (Before Fabrication)
- **Board Outline & Pours:** Expanded cleanly to **`54 × 43 mm`** with refilled `GND` copper pours.
- **Placement / Clearances:** **`0` courtyard overlaps**, **`0` shorting**, **`0` track crossings**, **`0` copper-edge violations**.
- **Next Step Before Ordering Gerbers:** Route the **`47` new ratsnest airwires** (listed in [drc_report.txt](drc_report.txt)) for the 17 newly placed expansion footprints in KiCad PCBNew (or Freerouting), and connect `U5` **`D14`** (`GPIO 41` edge half-hole) to `MUX_ULN` / `R30`.
- **Safety Warning:** Never attach electrodes while USB-C is plugged in. Keep LV `GND` strictly isolated from HV `ELEC_B` (`COM_RET`) under `U7`/`U8`.
