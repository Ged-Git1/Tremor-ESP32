# TPNS 3-Channel PhotoMOS Electrode Mux Add-On

A compact, galvanically isolated plug-in multiplexer that lets your working **V6 Rev B** PCB drive a **2- or 3-nerve alternating TPNS wrist array** (`Median`, `Radial`, `Ulnar` + `COM_RET`) from the single existing `80 V, 24 mA` H-bridge — **with zero modifications to the Rev B PCB**.

## Files in This Folder
- **KiCad 10 Project:** `tpns_mux_addon.kicad_pro`
- **KiCad 10 Schematic:** `tpns_mux_addon.kicad_sch`
- **KiCad 10 2-Layer PCB (`30 × 25 mm`, THT):** `tpns_mux_addon.kicad_pcb`
- **Stripboard Wiring Diagram (SVG):** `tpns_mux_stripboard_diagram.svg`

## Bill of Materials
| Qty | Ref | Part / Spec | Package | Notes |
| :---: | :---: | :--- | :--- | :--- |
| 2 | `U1`, `U2` | **Panasonic `AQW214`** or **Toshiba `TLP222G-2`** (dual `400 V` bidirectional PhotoMOS) | DIP-8 (`W7.62 mm`) | Same pinout; infinite cycle life, silent, `1–1.5 ms` switching |
| 3 | `R1–R3` | `330 Ω` ±1–5%, `1/4 W` | Axial THT (`P7.62 mm`) | `~6 mA` LED drive from `3.3 V` ESP32-S3 GPIOs |
| 1 | `J1` | 2-pin header / screw terminal (`2.54 mm`) | `1×02` | `HV_A` & `COM_RET` from Rev B `J2` |
| 1 | `J2` | 4-pin header (`2.54 mm`) | `1×04` | LV control from Rev B `U5` (`D6`, `D7`, `D14`, `GND`) |
| 1 | `J3` | 4-pin header / electrode lead connector | `1×04` | `MED`, `RAD`, `ULN`, `COM_RET` to wrist pads |

> **2-Nerve Option (Median + Radial only):** You can omit `U2` and `R3` entirely and wire only `D6`, `D7`, `GND`, `HV_A`, and `COM_RET` for a classic Cala TAPS-style 2-nerve alternating setup.

## Wiring to V6 Rev B
| Mux Pin | Signal | Connects To on V6 Rev B |
| :--- | :--- | :--- |
| `J1.1` | `HV_A` | `J2` pin 1 (`OUT_A`, 80 V biphasic) |
| `J1.2` | `COM_RET` | `J2` pin 2 (`OUT_B`, common wrist return) |
| `J2.1` | `D6_MED` | `U5` **`D6`** (`GPIO 43` — unused outer pad) |
| `J2.2` | `D7_RAD` | `U5` **`D7`** (`GPIO 44` — unused outer pad) |
| `J2.3` | `D14_ULN` | `U5` **`D14`** (`GPIO 41` — unused half-hole, `pad 18` between `D3–D4`) |
| `J2.4` | `GND` | `U5` **`GND`** (LV LED return only — never tie to `COM_RET`!) |

## Stripboard Build Checklist
1. **Cut the copper tracks** at every red `X` in `tpns_mux_stripboard_diagram.svg` (columns **J** and **K** under `U1` and `U2`, rows `2–5` and `7–10`, plus column **C** on rows `2, 4, 7`).
2. Verify with a multimeter that **NO strip continuity crosses the dashed `80 V ISOLATION BARRIER`** between columns `J` and `K`.
3. Use **insulated jumper wires** for the vertical `GND` bus (column `H`, solder ONLY rows `3, 5, 8, 9, 10`) and vertical `HV_A` bus (column `N`, solder ONLY rows `3, 5, 8`), plus the `COM_RET` loop (column `P`).
4. Leave `U2` pins `5` and `6` unconnected (spare channel).
5. **Test with `2.2 kΩ` dummy load resistors** before placing pads on skin.

## Safety Invariants
- **Never hot-switch** a PhotoMOS relay while an `80 V` pulse is in flight. The companion firmware build (`firmware/esp32s3_xiao_tremor_v8_tpns/`) enforces **break-before-make** switching (`2 ms` OFF dead-time + `2 ms` ON settle) strictly when `!emsBurstActive && !pulsePairActive`.
- **Keep `GND` (LV) strictly isolated from `COM_RET` (HV)** on the mux board.
- Keep the twisted `J2` input pair short (`< 5–10 cm`).
