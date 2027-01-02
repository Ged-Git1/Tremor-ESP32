# Rev E Stacked — 3D Printable TPU Watch-Strap Enclosure

Parametric Autodesk Fusion enclosure with an integrated **Google Pixel Watch–style pin-and-tuck strap** along both long edges (`±Y`), sized for the **Rev E stacked PCBs (`46 × 38 mm`)** and a **`2000 mAh` LiPo (`52 × 34 × 10 mm`)**.

The outer shell is sealed on the wrist-facing bottom, `-X` side, and both `±Y` sides — providing external access **only** to the **3× `2.5 mm` TENS jack ports (`+X` edge)** and the **`SW_PWR` tactile power button (on the snap-fit top lid)**.

---

## Files

| File | Description |
| :--- | :--- |
| [Case_And_Pixel_Strap_TPU.stl](Case_And_Pixel_Strap_TPU.stl) | Main case body (`58.6 × 44.8 × 35.4 mm`) + integrated Pixel-style strap (`264.8 mm` end-to-end) |
| [PCB_Carrier_Shelf.stl](PCB_Carrier_Shelf.stl) | Removable drop-in separator tray (`52.4 × 38.6 mm`) with `4×` M2 corner standoffs & LiPo wire slot |
| [Top_Lid_TPU.stl](Top_Lid_TPU.stl) | Snap-fit TPU lid with integrated `SW_PWR` domed button, flex-relief groove & plunger |
| [ESP32 Tremor Case & Strap Rev E.step](ESP32%20Tremor%20Case%20%26%20Strap%20Rev%20E.step) | Neutral CAD interchange assembly (includes editable solid bodies + fit-check references) |
| [ESP32 Tremor Case & Strap Rev E.f3d](ESP32%20Tremor%20Case%20%26%20Strap%20Rev%20E.f3d) | Native parametric Autodesk Fusion archive (`batt_l/w/h`, `pcb_l/w/gap`, `wall_t`, `strap_w/t`) |

---

## Fit & Design Summary
- **Battery Pocket (bottom, sealed `1.8 mm` floor):** `53.0 × 35.0 × 10.5 mm` (`Z = 1.8 .. 12.3 mm`) — fits a `52 × 34 × 10 mm` `2000 mAh` LiPo pouch.
- **PCB Chamber (upper):** `53.0 × 39.2 mm` (`Z = 12.3 .. 35.4 mm`) with continuous `2.1 mm` ledges along `±Y` walls supporting `PCB_Carrier_Shelf`.
- **Board Alignment:** `4×` M2 standoff bosses offset to `X_pcb = +2.9 mm` so `RevE_HV_Bottom` seats right beside the `+X` jack wall (`3.8 mm` clearance beneath for `U7`/`U8` PhotoMOS relays).
- **External Ports / Controls Only:**
  - `3× Ø 6.6 mm` cutouts on `+X` wall (`Z = 21.6 mm`, `Y = -9.5 / 0.0 / +9.5 mm`) for `J3` (`RAD`), `J4` (`ULN`), `J2` (`MED`).
  - Integrated `SW_PWR` tactile button on `Top_Lid_TPU` at `(X = +16.9, Y = +10.0)`.
- **Strap (`±Y` long edges, `2.6 mm` thick flush at `Z = 0`):** Smooth `28 → 22 mm` waterfall taper, flared `29 mm` tuck-under collar (`23.2 × 4.0 mm` slot) + filleted mushroom pin on Side A (`+Y`), **9× `Ø 4.6 mm` sizing holes** (`8.0 mm` pitch) on Side B (`-Y`), and shallow `0.4 mm` underside comfort grooves.

---

## Recommended Print Settings
- **Material:** Shore **`95A` TPU** (recommended for all parts; `PCB_Carrier_Shelf` can optionally be printed in PLA/PETG for extra rigidity over the LiPo pouch).
- **Supports:** **None** (zero supports needed).
- **Orientation:**
  - `Case_And_Pixel_Strap_TPU.stl`: Flat as modeled (`Z = 0` on bed).
  - `Top_Lid_TPU.stl`: Flipped **top-face down**.
  - `PCB_Carrier_Shelf.stl`: Flat base-down (standoffs pointing up).
- **Slicer Settings:** `0.2 mm` layer height, `3` perimeters, `15–20%` gyroid infill.

---

## Assembly Order
1. Drop the `2000 mAh` LiPo (`52 × 34 × 10 mm`) into the bottom pocket.
2. Route the battery cable up through the `6 × 16 mm` slot on the `-X` end of `PCB_Carrier_Shelf`, then seat the tray onto the `±Y` ledges.
3. Mount the Rev E stacked PCBs onto the `4×` M2 bosses (aligning `J2–J4` with the `3×` `+X` jack ports) and connect `J1`.
4. Press `Top_Lid_TPU` down to snap the perimeter bead into the top-rim groove (button dome over `SW_PWR` at `+X, +Y`). Peel open to charge or flash via USB-C.

## Related
- **4-Electrode TPU Wrist Bracelets (`S`/`M`/`L`):** [`../../electrode_bracelets/README.md`](../../electrode_bracelets/README.md) — matching `COM`/`RAD`/`MED`/`ULN` snap-connector wristbands in through-hole + separate rigid pin (recommended), through-hole single-piece, and pocket-style variants.

> **Safety Reminder:** Never connect electrodes while USB-C is plugged in. Always verify battery polarity (`J1 Pin 1 = BAT_RAW (+)`, `Pin 2 = GND (-)`) before plugging in the LiPo pack.
