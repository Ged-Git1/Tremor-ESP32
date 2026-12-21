# Pin Map — Seeed Studio XIAO ESP32S3 Plus (V6)

| XIAO Pin | ESP32-S3 GPIO | Firmware Macro | Signal Name | Function & Hardware Notes |
| --- | --- | --- | --- | --- |
| `D0` | GPIO 1 | `PIN_IN_A` | `IN_A` | IRS2004 Leg A Input control (`HO_A` / `LO_A`, positive phase gate). 100 kΩ pull-down (`R11`). Direct register bitmask `< 32`. |
| `D1` | GPIO 2 | `PIN_IN_B` | `IN_B` | IRS2004 Leg B Input control (`HO_B` / `LO_B`, negative phase gate). 100 kΩ pull-down (`R12`). Direct register bitmask `< 32`. |
| `D2` | GPIO 3 | `BTN_EMD_INC` | `BTN_EMD_INC` | EMD Delay Increment (`+5 ms`), Active-Low (`INPUT_PULLUP`). |
| `D3` | GPIO 4 | `BTN_EMD_DEC` | `BTN_EMD_DEC` | EMD Delay Decrement (`-5 ms`), Active-Low (`INPUT_PULLUP`). Hold with `BTN_EMD_INC` at boot for manual Safe Charge Mode. |
| `D4` | GPIO 5 | `I2C_SDA_PIN` | `I2C_SDA` | BMI270 IMU I2C SDA line (`R26` 4.7 kΩ pull-up). |
| `D5` | GPIO 6 | `I2C_SCL_PIN` | `I2C_SCL` | BMI270 IMU I2C SCL line (`R27` 4.7 kΩ pull-up). |
| `D6` | GPIO 43 | *(Reserved)* | `U0TXD` | Hardware UART TXD debugging. Kept free for boot messages & serial debug. |
| `D7` | GPIO 44 | *(Reserved)* | `U0RXD` | Hardware UART RXD debugging. Kept free for serial debug. |
| `D8` | GPIO 7 | `PIN_DRV_EN` | `DRV_EN` | IRS2004 `/SD` Enable (Active-High = Enabled). 100 kΩ pull-down (`R13`) keeps drivers off at boot. |
| `D9` | GPIO 8 | `PIN_HV_SHDN` | `HV_SHDN` | MAX1771 Shutdown (Active-High = Off, Low = Run). 100 kΩ pull-up (`R21`) keeps HV off at boot. |
| `D10` | GPIO 9 | `PIN_HV_SENSE` | `HV_SENSE` | 80 V Rail Analog Feedback (`ADC1_CH8`, `1.0 MΩ / 33 kΩ` divider = `1033/33` ratio). Uses ADC1 to avoid Wi-Fi/BLE ADC2 conflicts. |
| `D11` *(edge half-hole)* | GPIO 38 | `BTN_INT_INC` | `BTN_INT_INC` | Intensity Increment (`+25 µs`), Active-Low (`INPUT_PULLUP`), boot-safe GPIO. |
| `D12` *(edge half-hole)* | GPIO 39 | `BTN_INT_DEC` | `BTN_INT_DEC` | Intensity Decrement (`-25 µs`), Active-Low (`INPUT_PULLUP`), boot-safe GPIO. |
| `D13` *(edge half-hole)* | GPIO 40 | `PIN_USB_DET` | `USB_DET` | Hardware USB 5 V VBUS Sense (`R32 = 100 kΩ` from XIAO `5V`, `R33 = 150 kΩ` to `GND`). Sees `3.0 V` at `5.0 V` USB (`3.15 V` at `5.25 V` max). `HIGH` triggers immediate HV lockout. |
| `D16` *(edge half-hole)* | GPIO 10 | `PIN_BOOST12_EN` | `BOOST12_EN` | TPS61040 +12 V Auxiliary Boost Enable (Active-High; `R20` 100 kΩ pull-down to `GND`). Must NOT be tied directly to `VBAT` so firmware can disable +12 V during faults/USB charge mode. |

## Power Pads & Safety Notes
- **Underside `BAT+` / `BAT-`:** Connected to `VBAT` (via `J1` -> `SW1` master slide switch) and `GND`.
- **Series Button Resistors (PCB rev A / rev4 BOM):** `R28`–`R31` (`1 kΩ`, 0603) protect button GPIOs.
- **HV Divider (`R7 = 1.0 MΩ` 1206, `R8 = 33 kΩ` 0603, `C7 = 100 nF`):** Scales 80 V bus to ~2.56 V at `GPIO 9` (`ADC_11db` attenuation).
