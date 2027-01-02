# 3D-Printable 4-Electrode TPU Wrist Bracelets

Wearable **4-contact (`COM`, `RAD`, `MED`, `ULN`)** TPU wrist bracelets sized for standard **`3.5 mm` TENS female snap connectors** (measured **`Ø 17.23 mm`** domed head OD, **`6.84 mm`** total thickness). Designed for use with the **TPNS 2-Ch / 3-Ch** wrist stimulation modes and the [Rev E Stacked enclosure](../revE_stacked/enclosure/README.md).

---

## Variants

| Folder | Clasp Style | Cradle Style | Best For |
| :--- | :--- | :--- | :--- |
| [`through_hole_separate_pin/`](through_hole_separate_pin/) **(Recommended)** | **Separate rigid pin** (`PLA` / `PETG` / `ASA` / `Nylon`) snapping into a `45°` countersunk socket (`Ø 7.8 → Ø 5.0 mm`) | Through-hole (`Ø 11.2 mm` drop-through, `1.4 mm` clamping shoulder, `Ø 17.8 mm` recess) | Easiest one-handed latching & longest pin durability with disposable hydrogel snap pads |
| [`through_hole_single_piece/`](through_hole_single_piece/) | Integrated single-piece TPU mushroom stud (`Z = 5.0 mm`) | Through-hole (`Ø 11.2 mm` drop-through, `1.4 mm` clamping shoulder, `Ø 17.8 mm` recess) | Single-material print when you only have TPU loaded |
| [`pocket_style/`](pocket_style/) | Integrated single-piece TPU mushroom stud | Enclosed `Ø 16.0 mm` retaining-lip pocket (`6.2 mm` height) | Permanent dry or snap-back contact mounting (no drop-through hole) |

---

## Sizes

| Size | Through-Hole Wrist Range (`SepPin` & Single-Piece) | Pod Centers (`COM, RAD, MED, ULN`) | Through-Hole Overall (`X × Y`) | Pocket-Style Wrist Range |
| :--- | :---: | :---: | :---: | :---: |
| **Small (`S`)** | `140–168 mm` | `39.0, 72.5, 106.0, 139.5 mm` | `205.0 × 27.0 mm` | `140–164 mm` |
| **Medium (`M`)** | `162–190 mm` | `41.5, 80.5, 119.5, 158.5 mm` | `227.0 × 27.0 mm` | `162–186 mm` |
| **Large (`L`)** | `184–212 mm` | `44.0, 88.5, 133.0, 177.5 mm` | `249.0 × 27.0 mm` | `184–208 mm` |

---

## Files

### `through_hole_separate_pin/` (Recommended)
- Straps (`3.8 mm` max height at bezels, `2.2 mm` band, `45°` countersunk socket `Ø 7.8 → Ø 5.0 mm`):
  - [Tremor_Bracelet_ThruHole_SepPin_Small.stl](through_hole_separate_pin/Tremor_Bracelet_ThruHole_SepPin_Small.stl)
  - [Tremor_Bracelet_ThruHole_SepPin_Medium.stl](through_hole_separate_pin/Tremor_Bracelet_ThruHole_SepPin_Medium.stl)
  - [Tremor_Bracelet_ThruHole_SepPin_Large.stl](through_hole_separate_pin/Tremor_Bracelet_ThruHole_SepPin_Large.stl)
- Separate rigid locking pins (`5.85 mm` total height, `Ø 7.3 mm` flush seat, `Ø 5.6 mm` captive bead, `Ø 6.0 mm` mushroom head):
  - [Tremor_Bracelet_Pin_FlatStrong.stl](through_hole_separate_pin/Tremor_Bracelet_Pin_FlatStrong.stl) — laid flat with bottom flattened to `Z = 0.0` so layer lines run lengthwise for maximum shear strength.
  - [Tremor_Bracelet_Pin_Round.stl](through_hole_separate_pin/Tremor_Bracelet_Pin_Round.stl) — upright axisymmetric pin for the smoothest symmetric head feel.
- Combined CAD:
  - [Tremor_Bracelet_ThruHole_SepPin_All.step](through_hole_separate_pin/Tremor_Bracelet_ThruHole_SepPin_All.step)

### `through_hole_single_piece/`
- Straps (`5.0 mm` max height at integrated stud, `3.8 mm` at bezels):
  - [Tremor_Bracelet_ThruHole_Small.stl](through_hole_single_piece/Tremor_Bracelet_ThruHole_Small.stl)
  - [Tremor_Bracelet_ThruHole_Medium.stl](through_hole_single_piece/Tremor_Bracelet_ThruHole_Medium.stl)
  - [Tremor_Bracelet_ThruHole_Large.stl](through_hole_single_piece/Tremor_Bracelet_ThruHole_Large.stl)
- Combined CAD:
  - [Tremor_Bracelet_ThruHole_All_Sizes.step](through_hole_single_piece/Tremor_Bracelet_ThruHole_All_Sizes.step)

### `pocket_style/`
- Straps (`6.2 mm` height with enclosed `Ø 16.0 mm` retaining-lip pockets):
  - [Tremor_Bracelet_Small.stl](pocket_style/Tremor_Bracelet_Small.stl)
  - [Tremor_Bracelet_Medium.stl](pocket_style/Tremor_Bracelet_Medium.stl)
  - [Tremor_Bracelet_Large.stl](pocket_style/Tremor_Bracelet_Large.stl)
- Combined CAD:
  - [Tremor_Bracelet_All_Sizes.step](pocket_style/Tremor_Bracelet_All_Sizes.step)

---

## Print & Assembly Settings

### TPU Straps (All Variants)
- **Material:** Shore **`95A` TPU**
- **Orientation:** Flat skin-contact side (`Z = 0`) down on the build plate
- **Supports:** **None (`0%`)**
- **Slicer settings:** `0.2 mm` layer height, `3` perimeters, `20–25%` gyroid infill

### Separate Rigid Locking Pin (`through_hole_separate_pin/` only)
- **Material:** **PLA, PETG, ASA, or Nylon**
- **Supports:** **None (`0%`)**
- **Slicer settings:** **`100%` infill**, `0.12–0.16 mm` layer height
- **Choice:** Print `Tremor_Bracelet_Pin_FlatStrong.stl` for maximum bending/shear resistance, or `Tremor_Bracelet_Pin_Round.stl` for the smoothest symmetric head.

### Assembly (`through_hole_separate_pin/`)
1. Push the mushroom head of the rigid pin from the **skin-contact side** through the `Ø 7.8 mm` countersunk socket until the `Ø 5.6 mm` captive bead pops past the `Ø 5.0 mm` bore and the conical base seats flush against the TPU.
2. Drop each `3.5 mm` snap lead connector into its labeled bezel (`COM`, `RAD`, `MED`, `ULN`) with the strain-relief neck aligned in the proximal notch.
3. Click the exposed female snap sockets through the `Ø 11.2 mm` holes onto your hydrogel wrist electrode studs.

> **Safety Reminder:** See the [Electrode Placement Guide](../../docs/electrode_placement_guide.md) before use. Never connect electrodes while charging via USB-C.
