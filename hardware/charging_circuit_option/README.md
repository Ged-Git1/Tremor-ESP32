# External Battery Charging Circuit Option (`TP4056` + `MAX17048`)

If you want to charge the 1S LiPo via a **separate external charging module** (such as a **reduced-current `TP4056`**) instead of the XIAO ESP32-S3's onboard USB-C charger, use the wiring below. It works with **zero firmware changes** on **`V8.2.8`+** and keeps the **5 ms `PIN_USB_DET` galvanic-isolation HV lockout** active for *both* USB ports.

## 1. Dual-Port `PIN_USB_DET` Lockout (2-Diode OR-Gate)
Use two `1N4148` diodes (or a single `BAT54C` dual common-cathode Schottky in SOT-23) feeding the existing `R32 (100 kΩ) / R33 (150 kΩ)` divider on **`D13` (`GPIO 40`)**:

```text
XIAO 5V (ESP32 USB-C) ──|>|──┐
                             ├─── R32 (100 kΩ) ──┬──► PIN_USB_DET (D13 / GPIO 40)
TP4056 IN+ (Charger 5V) ─|>|─┘                   └─── R33 (150 kΩ) ──► GND
```

- Plugging in **either** USB cable drives `D13` `HIGH` (`~2.7–2.9 V`), which latches HV **OFF within `5 ms`** in `vSafetyTask` and switches both companion apps to **`CHARGING`**.
- **Do not rely on `MAX17048` alone** for HV lockout — I2C polling is slower (`2 s`) and charge-rate drops to `0%/hr` once full while mains power is still attached.

## 2. Optional `MAX17048` Fuel Gauge Wiring
Connect a `MAX17048` breakout (`0x36`) directly to the existing BMI270 I2C bus:

| `MAX17048` Pin | Connects To |
| :--- | :--- |
| `CELL` / `VDD` | Battery `+` (`B+`) |
| `GND` | System `GND` (`OUT−` if TP4056 includes DW01 protection) |
| `SDA` | `D4` (`GPIO 5`) |
| `SCL` | `D5` (`GPIO 6`) |

Firmware **`V8.2.8`+** auto-detects `MAX17048` at boot (no config changes needed), streams `battMv` & `battPct` over BLE, and flips **`CHARGING → FULL`** at `≥ 99%` or `≥ 4.18 V`.

## 3. Reducing `TP4056` Charge Current (`R_PROG`)
Standard TP4056 modules ship with `R_PROG = 1.2 kΩ` (**`1 A`**), which is far too high for small wearable LiPos. Replace `R_PROG` (TP4056 pin 2 to `GND`) using $I_{\text{chg}} \approx 1200 / R_{\text{PROG}}$:

| `R_PROG` Value | Approx. Charge Current | Typical Wearable LiPo Size |
| :---: | :---: | :--- |
| `4.7 kΩ` | `~250 mA` | `300–500 mAh` |
| `6.8 kΩ` | `~180 mA` | `200–350 mAh` |
| `10 kΩ` | `~120 mA` | `150–250 mAh` |

## 4. Avoiding the "Never-Terminates" Load-Sharing Trap
A `TP4056` only terminates charge when current drops to **`I_chg / 10`** (`~12–25 mA`). If the ESP32 (`~85–100 mA` with BLE active) draws power from `B+` while charging at `120–250 mA`, the TP4056 will **never terminate** and will float the cell at `4.20 V` indefinitely.

- **Fix A (Simplest):** Connect TP4056 `OUT+/OUT−` to the battery side of `SW1` and turn **`SW1` OFF** when charging. *(If `SW1` is accidentally left ON, the diode OR-gate on `PIN_USB_DET` still guarantees HV stays locked OFF.)*
- **Fix B (Live BLE Readout While Charging):** Add a P-FET + Schottky power-path (`AO3401A` + `SS14` + `10 kΩ`, matching `Q_CHG` in [`hardware/v6_compact/`](../v6_compact/)) so `TP4056 IN+` powers the ESP32 directly while the TP4056 charges the isolated cell cleanly.
- **Never** plug in both the TP4056 USB and the XIAO USB-C at the same time with `SW1` ON.
