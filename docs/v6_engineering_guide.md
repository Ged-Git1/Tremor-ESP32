# ESP32 Essential Tremor Counteraction System (V6 Specification & Engineering Guide)

## 1. System Overview & Description

The **ESP32 Essential Tremor Counteraction System (V6 Edition)** is a wearable bioelectronic device engineered to detect pathological physiological tremor frequencies (**3.5 Hz to 12.0 Hz**) using a 6-axis inertial measurement unit (**BMI270**) and suppress them in real time via synchronized, proportional **Electrical Muscle Stimulation (EMS)**. The system utilizes an adaptive **Software Phase-Locked Loop (SPLL)** running on **Core 1** of the dual-core **Seeed Studio XIAO ESP32S3 Plus** to track instantaneous tremor phase and velocity, delivering charge-balanced biphasic stimulation pulses precisely timed to counteract antagonist muscle oscillations.

### Key V6 Safety & Architectural Features
- **Dual-Core FreeRTOS Task Hierarchy:**
  - **Core 0, Priority 3 (`vSafetyTask`, 5 ms period):** Sole owner of `HV_SENSE` ADC reads; enforces overvoltage (`> 88.0 V`), armed undervoltage (`< 65.0 V`), USB-C lockout (`USB_DET == HIGH`), and Core 1 watchdog supervision (`>= 30 ms`). Started *before* `initPowerRails()` so the 80 V rail is monitored throughout soft-start and BLE initialization.
  - **Core 1, Priority 2 (`vControlTask`, 100 Hz / 10 ms):** Reads BMI270 via I2C, runs 2nd-order bandpass filter + SPLL phase/frequency tracker, computes electromechanical delay (`tau_emd`) phase advance, maps tremor magnitude to proportional pulse width (`100 µs` – `max_pulse_us`, hard-clamped `<= 500 µs`), and kicks `controlWatchdogTicks = 0`.
  - **Core 0, Priority 1 (`vTelemetryTask`, 50 ms):** Handles debounced UI buttons (`EMD+/-`, `INT+/-`), lazy NVS flash writes with ISR stimulation lockout (`nvsSaveInProgress`), and 10-field CSV BLE UART telemetry (`Tremor-S3-V6`).
- **Hardware USB-C Safety Lockout:** A dedicated VBUS voltage divider (`R32 = 100 kΩ`, `R33 = 150 kΩ` on `USB_DET` / GPIO 40) detects USB-C connection (`3.0 V` at `5.0 V` USB, `3.15 V` at `5.25 V`), latching high-voltage boost stages off at boot or immediately during runtime.
- **Closed-Loop Staged Power Sequencing:** Pre-latches safe GPIO states before `pinMode(OUTPUT)`, ramps `+12 V` auxiliary rail (25 ms), soft-starts the `80 V` boost stage while polling `currentHvVolts` from `vSafetyTask` for `70.0 V – 85.0 V` (300 ms timeout), and only then arms the IRS2004 gate drivers (`DRV_EN`).
- **Zero-Latency Hardware ISR Watchdog & Waveform Integrity:** A 100 kHz hardware timer (`onEmsTimer`, 1 tick = 10 µs) enforces a 30 ms dead-man watchdog timeout, latches and clamps pulse width (`<= 500 µs`) at `tick == 0`, completes in-flight biphasic pulse pairs cleanly on normal stop (with 40 µs inter-phase ground clamp), enforces a strict 25 ms (`40 Hz` max) refractory period, and uses core-agnostic `REG_WRITE(GPIO_OUT_W1TS_REG / GPIO_OUT_W1TC_REG, ...)` macros in IRAM.

---

## 2. Critical Safety Warning

> **CRITICAL SAFETY WARNING:** Never connect the USB-C charging cable while the stimulation electrodes (`J2`) are attached to human skin. Connecting USB-C references system ground to the external charger or PC earth ground, breaching galvanic patient isolation. Always unplug the electrode cable before charging or debugging via USB-C.

---

## 3. Component Connection & Assembly Instructions

1. **Power Entry & Battery Integration:**
   - Solder the 1S LiPo battery connector (`J1`) so `BAT+` feeds the master slide switch (`SW1`) and connects to the XIAO ESP32S3 Plus underside `BAT+` pad.
   - Connect `BAT-` to system ground (`GND`).
   - Connect the XIAO `5V` VBUS pin exclusively to the top of the `R32` (100 kΩ) / `R33` (150 kΩ) resistor divider feeding `USB_DET` (`D13` / GPIO 40).

2. **Auxiliary & High-Voltage Power Rails:**
   - Mount the `TPS61040` boost converter (`U1`) with `L1` (10 µH), `D1` (`MBR0530`), `C2` (4.7 µF 25 V), `R20` (100 kΩ pull-down on `BOOST12_EN`), and feedback resistors `R1` (1.0 MΩ) and `R2` (115 kΩ) to generate the `+12 V` (`11.95 V` nominal) gate-drive rail.
   - Assemble the `MAX1771` high-voltage boost regulator (`U2`), inductor `L2` (33 µH), MOSFET `Q1` (`FQD12N20`), gate resistor `R3` (10 Ω), current-sense resistor `R4` (0.2 Ω 0.5 W), rectifier `D2` (`ES1J`), bulk caps `C5` (10 µF 160 V) / `C6` (100 nF 250 V), TVS crowbar `D3` (`SMBJ100A`), and feedback/sense dividers `R5A`/`R5B` (2× 261 kΩ), `R6` (10 kΩ), `R7` (1.0 MΩ), `R8` (33 kΩ), `C7` (100 nF) to regulate and sense the `80 V` bus.
   - Install the ~24 mA constant current limiter (`R9 = 27 Ω`, `Q2 = FQD12P20`, `Q3 = MMBTA92`, `D4 = BZT52C12`, `R10 = 100 kΩ`) directly in series with the HV rail.

3. **H-Bridge Gate Drivers & Output Stage:**
   - Connect dual `IRS2004` half-bridge drivers (`U3`, `U4`) to `IN_A` (`D0` / GPIO 1), `IN_B` (`D1` / GPIO 2), and `DRV_EN` (`D8` / GPIO 7) with 100 kΩ input pull-downs (`R11`–`R13`), bootstrap diodes (`D5`, `D6` = `US1D`), and bootstrap/bypass capacitors (`C8`–`C11` = 1 µF 25 V).
   - Wire the four `FQD12N20` N-channel H-bridge MOSFETs (`Q4`–`Q7`) with individual 10 Ω gate resistors (`R15`–`R18`) and 100 kΩ gate-source pull-downs (`R22`–`R25`).
   - Place the `2.2 µF 250 V` DC-blocking film capacitor (`C12`) and `100 kΩ 1 W` bleed resistor (`R14`) at the electrode output terminals (`J2`).

4. **Sensors & User Controls:**
   - Connect the `BMI270` IMU module (`U6`) to hardware I2C on `D4` (GPIO 5, SDA) and `D5` (GPIO 6, SCL) with 4.7 kΩ pull-ups (`R26`, `R27`).
   - Wire the four tactile pushbuttons (`SW2`–`SW5`) to `D2` (GPIO 3, `EMD+`), `D3` (GPIO 4, `EMD-`), `D11` (GPIO 38, `INT+`), and `D12` (GPIO 39, `INT-`) with their other legs tied to `GND` (with optional `R28`–`R31` 1 kΩ series protection resistors per PCB rev A).

---

## 4. Reference Files in This Repository
- Firmware: `../firmware/esp32s3_xiao_tremor_v6/esp32s3_xiao_tremor_v6.ino`
- Pin Map: `../hardware/pin_map.md`
- V6 Master BOM: `../hardware/bom_v6_master.md`
- V6 rev B Supplier BOM CSV: `../hardware/bom_v6_revB_suppliers.csv`
- V6 rev B Release Notes & Component Positions: `v6_revB_release_and_positions.md`
- V6 rev B Pick-and-Place CPL: `../hardware/kicad/revB/V6_Tremor_revB-CPL.csv`
- V6 rev B Gerbers & Drills: `../hardware/gerbers/revB_2layer_v6/`
- Assembly Drawings: `../hardware/schematics_and_assembly/V6_Tremor_revB_Front_Assembly.pdf`, `V6_Tremor_revB_Back_Assembly.pdf`
