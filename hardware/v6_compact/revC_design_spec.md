# Tremor ESP32 — Rev C Compact Hardware Design Specification

## 1. Button Removal & Bluetooth-First Control Strategy

With **Tremor Watch** (Wear OS) and **Tremor Control** (Android phone) handling Mode (`FES` / `NEURO 10 Hz`), `PAUSE`, `SUSPEND`, `RESUME`, `Intensity`, and `EMD` over BLE, all four `6 × 6 mm` tuning buttons (`SW2`–`SW5`) and their series resistors (`R28`–`R31`) are **removed**.

### Why Keep One Micro SMD Button (`SW_PWR`) Instead of Zero Buttons
While tuning is 100% Bluetooth-driven, retaining **one flush/recessed `3 × 4 mm` SMD tactile button (`SW_PWR`)** is strongly recommended for an 80 V wearable EMS device:
1. **True Zero-Drain Power-On:** Wakes the soft-power P-FET from a `< 1 µA` hardware OFF state (a zero-button magnetic reed switch is fragile and easy to misplace).
2. **Instant Physical Emergency Stop:** If stimulation ever feels uncomfortable while the phone/watch is out of reach or disconnected, a **single short tap** on `SW_PWR` immediately triggers `SUSPEND` (drops HV to 0 V), and a **3-second hold** cleanly releases `PWR_HOLD` to cut battery power completely.
3. **Manual Safe-Boot Fallback:** Holding `SW_PWR` while plugging in USB-C still enters Safe Charge Mode (on top of the automatic `PIN_USB_DET` hardware lockout).

---

## 2. Soft-Power P-FET Latch Circuit (Replaces `SW1` Slide Switch)

Replaces the bulky 3 A THT slide switch (`E-Switch 500ASSP1M2QE`) with a tiny **SOT-23 P-channel load switch (`Q_PWR = AO3401A`)** rated `-30 V / -4.0 A` (`Rds(on) ≈ 50 mΩ` at `Vgs = -3.7 V`; voltage drop at `1.2 A` boost peak is only `60 mV`, dissipation `72 mW`).

### Topology & Signal Flow
```text
J1 (LiPo BAT+) ──┬──► XIAO BAT+ (pad 32)  [Always connected for USB-C charging via XIAO PMIC]
                 │    (Wait: see Charging Isolation Note below!)
                 │
                 └──► Q_PWR (AO3401A, Source = BAT+, Drain = VBAT_SW)
                         │
                         ├── R_PU (100 kΩ, 0402) from Gate to Source (keeps Q_PWR OFF at 0 µA)
                         │
                         └── Gate pulled LOW to turn ON by EITHER:
                               1. SW_PWR (momentary to GND via D_SW1, BAT54C diode A)
                               2. Q_HOLD (2N7002K N-FET) driven by MCU GPIO `PWR_HOLD` (D2 / GPIO 3)
                                  with R_HOLD_PD (100 kΩ) to GND so MCU reset defaults OFF.

SW_PWR node ──► D_SW2 (BAT54C diode B) ──► MCU GPIO `PWR_BTN` (D3 / GPIO 4, INPUT_PULLUP)
```

### Operating Sequence
1. **OFF State (`< 1 µA`):** `Q_PWR` gate is pulled to `BAT+` via `R_PU` (`100 kΩ`). `VBAT_SW` (feeding `U5` 3V3/5V or boost rails, `U1` +12 V boost, and `U2` 80 V boost) is completely disconnected.
2. **Power On:** User presses `SW_PWR` (~0.3 s). `Q_PWR` gate pulls LOW through `D_SW1` → `VBAT_SW` energizes XIAO `BAT+` → ESP32-S3 boots (~120 ms) and drives `PWR_HOLD` (`GPIO 3`) **HIGH** → `Q_HOLD` latches `Q_PWR` ON after user releases `SW_PWR`.
3. **In-Session Control:**
   - **Short tap (`< 1.5 s`):** `PWR_BTN` (`GPIO 4`) goes LOW → firmware toggles **Full HV Suspend** (`SUSPEND` / `RESUME`) as an instant tactile E-stop.
   - **Long hold (`>= 2.5 s`) or BLE `POWEROFF`:** Firmware disarms HV (`DRV_EN=LOW`, `HV_SHDN=HIGH`, `BOOST12_EN=LOW`), waits for any in-flight biphasic pair, saves NVS if needed, and drives `PWR_HOLD = LOW` → `Q_PWR` opens and cuts battery power cleanly.
4. **Charging Isolation Note:**
   - Wire `J1 (BAT+)` to `Q_PWR` **Source**, and `Q_PWR` **Drain (`VBAT_SW`)** to the `+12 V` and `80 V` boost stages **AND** XIAO `BAT+` (pad 32), **OR** add a low-Vf Schottky (`MBR120` / ideal-diode) bypass from XIAO `BAT+` to `J1`?
   - **Cleanest solution:** Connect `J1 (BAT+)` directly to **XIAO `BAT+` (pad 32)** *only* if you want USB-C charging while the device is OFF — Wait: if `J1` is directly on XIAO `BAT+`, the XIAO itself would stay powered! Instead, put `Q_PWR` between `J1 (BAT+)` and the **entire system (`VBAT_SW` → XIAO `BAT+`, `U1`, `U2`)**, AND add a small **reverse-blocking diode / second P-FET (`Q_CHG`, `AO3401A` driven ON whenever `USB_5V` is present via an N-FET)** bridging `XIAO BAT+` ↔ `J1 BAT+` during USB-C charging!
   - Result:
     - **Unplugged + OFF:** `Q_PWR` OFF, `Q_CHG` OFF → **true `< 1 µA` zero battery drain**.
     - **USB-C plugged in:** `USB_5V` turns `Q_CHG` ON so the XIAO's onboard LiPo charger charges the battery automatically (while `PIN_USB_DET == HIGH` locks HV permanently OFF in Safe Charge Mode!).

---

## 3. 2.5 mm TENS Electrode Jack (`J2`)

Replaces `Phoenix Contact 1715022` (`10 × 10 × 14 mm`) with a standard **2.5 mm right-angle SMD mono/TS jack**:
- **Recommended Part:** **Same Sky (CUI Devices) `SJ1-2513-SMT-TR`** (2.5 mm TS SMD jack, 3-pin with tip shunt switch, `11.5 × 5.0 × 3.8 mm`, rated `12–30 VDC` nominal contact rating — note: for 80 V / 24 mA *unloaded* plug/unplug, always instruct users to Pause/Suspend before unplugging; dielectric withstand voltage is **`500 VAC` for 1 min**, well above 80 V!).
- **Wiring:**
  - **Sleeve (Pin 1):** `ELEC_B` (H-bridge Leg B output)
  - **Tip (Pin 2):** `OUT_A` (AC-coupled through `C12` + `R14` bleed)
  - **Tip Switch (Pin 3, optional):** Connect via `100 kΩ` series resistor + `3.3 V` Zener/Schottky clamp (or isolate — **caution:** Tip carries `±80 V` pulses, so **do NOT connect Pin 3 directly to an ESP32 GPIO!** Leave Pin 3 unconnected unless using a dedicated isolated switch jack like a 4-pin isolated-switch 2.5 mm jack).
- **Mechanical Bonus:** Matches standard off-the-shelf 2.5 mm TENS snap-electrode lead wires (`2.5 mm plug → 2× 3.5 mm snap pads`), eliminates stripping bare wires into screw terminals, and cuts connector height from **`14.0 mm` → `3.8 mm`**.

---

## 4. Smaller 200 V+ MOSFETs & HV Component Verification

Every replacement maintains the full **80 V bus / 24 mA current-limited** safety margin:

| Ref | Function | Rev B Part (Package) | Rev C Part (Package) | Ratings & Worst-Case Stress |
| :--- | :--- | :--- | :--- | :--- |
| **`Q4–Q7`** | H-bridge (4× N-ch) | `FQD12N20` (DPAK, `66 mm²` ea) | **`Diodes Inc DMN24H11DS-7`** (**SOT-23**, `7.5 mm²` ea) | `240 V`, `250 mA`, `Rds(on) ≤ 10 Ω`. At `24 mA`: `Vdrop = 0.24 V`, `P = 5.8 mW` peak (`< 0.2 mW` avg). **−89% area.** |
| **`Q2`** | 24 mA Current Limiter (P-ch) | `FQD12P20` (DPAK, `66 mm²`) | **`Infineon BSP92P`** (**SOT-223**, `45 mm²`, `1.7 mm` tall) | `-240 V`, `-260 mA`, `Rds(on) ≈ 12 Ω`, `Pd = 1.8 W` on copper pad. Shorted-load `500 µs @ 40 Hz` (2% duty): `1.9 W` peak, `38 mW` avg — effortless thermally. |
| **`Q1`** | 80 V Boost Switch (N-ch) | `FQD12N20` (DPAK, `66 mm²`) | **`Infineon BSC320N20NS3 G`** (**TDSON-8 `5×6×1.0 mm`**) | `200 V`, `36 A`, `32 mΩ`. Half the area and `1.0 mm` tall vs. DPAK `2.3 mm`. |
| **`Q_PWR`, `Q_CHG`** | Soft-Power & Charge Bridge | `SW1` 3 A THT slide | **`AO3401A`** (**SOT-23**) | `-30 V`, `-4.0 A`, `50 mΩ` @ `-2.5 V`. `72 mW` at `1.2 A` peak. |
| **`R14`** | Output Bleed (`100 kΩ`) | `ERJ-T14J104U` (`2512`, 1 W) | **`Panasonic ERJ-8GEYJ104V`** (**`1206`**, 0.25 W, `200 V`) | Even continuous 80 V DC = `64 mW` (`< 26%` of 0.25 W); AC-coupled average `< 10 mW`. **4× smaller.** |
| **`D5, D6`** | Bootstrap Diodes | `US1D` (`SMA`) | **`Diodes Inc BAV21W-7-F`** (**`SOD-123`**, `250 V`, `250 mA`) | `trr = 50 ns`, carries tiny gate-charge pulses only. **−75% area.** |
| **`D2`** | HV Boost Rectifier | `ES1J` (`SMA`) | **`Vishay ES1JFL` / `onsemi ES1JFL`** (**`SOD-123FL`**, `600 V`, `1 A`) | Identical `600 V / 1 A / 35 ns` ratings in low-profile `SOD-123FL`. |
| **`C12`** | DC-Blocking Cap (`1.0 µF 250 V`) | `WIMA MKS4` 15 mm pitch (`18×8×15 mm`) | **Option A (Gold-Standard Film):** `WIMA MKS4` **10 mm pitch** (`13×6×12 mm`, `MKS4F041003F00KSSD`)<br>**Option B (Ultra-Slim SMD):** **`TDK C5750X7T2E105M250KA`** (`2220`, `250 V`, `5.7×5.0×2.5 mm`, flex-term preferred) | Option A keeps zero-DC-bias, self-healing film safety (`−46%` area, `−3 mm` height). Option B slashes height to `2.5 mm` (`−80%` area) — verify flex-termination SKU to prevent PCB-bend shorts. |
| **`C5`** | 80 V Bulk Cap (`10 µF 160 V`) | Radial THT Ø 8 × 11.5 mm | **Option A:** SMD `10 µF 160 V` (`8 × 10.2 mm`)<br>**Option B (Ultra-Slim):** `3× 2.2 µF 100 V` `1210` X7R (`2.5 mm` tall) + keep `D3` 100 V TVS | Option B eliminates the last tall cylinder if aiming for `< 8 mm` PCB height. |
| **`U6`** | 6-Axis IMU | Breakout module + 1×4 header | **Bare `Bosch BMI270` LGA-14** (`2.5 × 3.0 × 0.8 mm`) + `2× 0402 100 nF` | Soldered directly via JLCPCB SMT assembly; saves `~150 mm²` and `8 mm` height. |

---

## 5. Revised Rev C Pin Map (XIAO ESP32S3 Plus)

All HV, driver, ADC1, I2C, and USB-C safety pins remain **100% identical to rev B** so V8.1.0 firmware requires minimal changes:

| XIAO Pin | GPIO | Rev B Function | Rev C Function | Notes |
| :--- | :---: | :--- | :--- | :--- |
| `D0` | `GPIO 1` | `PIN_IN_A` | `PIN_IN_A` | Unchanged (`< 32` direct register mask) |
| `D1` | `GPIO 2` | `PIN_IN_B` | `PIN_IN_B` | Unchanged (`< 32` direct register mask) |
| `D2` | `GPIO 3` | `BTN_EMD_INC` | **`PIN_PWR_HOLD`** | **NEW:** Active-HIGH output to `Q_HOLD` gate (`100 kΩ` pull-down) |
| `D3` | `GPIO 4` | `BTN_EMD_DEC` | **`PIN_PWR_BTN`** | **NEW:** `INPUT_PULLUP` sensed via `BAT54C` (short tap = Suspend/Resume, 2.5 s hold = Power Off) |
| `D4` / `D5` | `GPIO 5` / `6` | `I2C_SDA` / `I2C_SCL` | `I2C_SDA` / `I2C_SCL` | Unchanged (to on-board bare `BMI270`) |
| `D6` / `D7` | `GPIO 43` / `44` | UART0 debug | UART0 debug | Keep unconnected / test pads only |
| `D8` | `GPIO 7` | `PIN_DRV_EN` | `PIN_DRV_EN` | Unchanged |
| `D9` | `GPIO 8` | `PIN_HV_SHDN` | `PIN_HV_SHDN` | Unchanged |
| `D10` | `GPIO 9` | `PIN_HV_SENSE` | `PIN_HV_SENSE` | Unchanged (`ADC1_CH8`) |
| `D11` / `D12` | `GPIO 38` / `39` | `BTN_INT_INC` / `DEC` | **Unconnected / Spare** | Freed by removing tuning buttons |
| `D13` | `GPIO 40` | `PIN_USB_DET` | `PIN_USB_DET` | Unchanged (100 kΩ / 150 kΩ VBUS divider) |
| `D16` | `GPIO 10` | `PIN_BOOST12_EN` | `PIN_BOOST12_EN` | Unchanged |

---

## 6. Target 4-Layer PCB Stackup & Floorplan (`38 × 30 mm`)

- **Stackup (JLCPCB JLC04161H-7628, 1.6 mm, 1 oz outer / 0.5 oz inner):**
  - **L1 (Top):** `U5` (XIAO ESP32S3 Plus), `J1` (JST-PH), `SW_PWR`, `J2` (2.5 mm TENS jack), `C12`, `C5`, `L2`, `Q1`, `Q2`, `Q4–Q7`.
  - **L2 (Inner 1):** Solid **`GND` plane** (with cutout/keepout directly under XIAO RF antenna end and under high-voltage `SW_HV`/`OUT_A` creepage boundary).
  - **L3 (Inner 2):** `VBAT_SW`, `+12 V`, `3V3`, and I2C routing.
  - **L4 (Bottom):** `BMI270` LGA-14, `U1` (`TPS61040`), `U2` (`MAX1771`), `U3`/`U4` (`IRS2004`), soft-power `Q_PWR`/`Q_CHG`, and `0402`/`1206` passives.
- **HV Creepage & Clearance:** Maintain `>= 1.0 mm` copper clearance between `80 V` / `OUT_A` / `ELEC_B` nets and `3.3 V` / `GND` nets (IPC-2221B coated external layers for 100 V peak requires `0.4 mm`; `1.0 mm` provides >2.5× margin).
- **Firmware Delta for Rev C (`V9.0.0`):**
  - Assert `PIN_PWR_HOLD = HIGH` as the very first line of `setup()` (right after setting HV/driver pins safe!).
  - Replace the 4-button polling block with a single `PIN_PWR_BTN` handler (short tap = `SUSPEND` / `RESUME` E-stop, 2.5 s hold = safe `POWEROFF`).
  - Add BLE command `POWEROFF` so the watch/phone can cleanly power the device completely OFF remotely.
