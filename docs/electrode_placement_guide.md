# Tremor ESP32 — Electrode Placement Guide (`V8.6.3-TPNS` / Rev B–E)

Because the Tremor ESP32 output stage is **symmetric, charge-balanced biphasic** (`24 mA` fixed limit on **V6 Rev B**, `~9.5 mA` on **Rev D**, or `0.5–10.0 mA` software-programmable `MCP4728` limit on **Rev D Compact / Rev E Stacked**), pad polarity (`OUT_A` vs `OUT_B`) is interchangeable in every mode.

Always apply pads to **clean, dry, intact skin**. Below `60 µs`, pulse width adjusts in **`5 µs` fine steps** (`20, 25, 30, 35, 40, 45, 50, 55, 60 µs`) and in **`10 µs` steps** above `60 µs`. Entering **any wrist mode (`NEURO` / `TPNS`)** resets pulse width gently to **`40 µs`** and hard-clamps the ceiling at **`≤ 180 µs`** (`≤ 500 µs` in forearm **`FES`**).

> **Research Prototype Notice:** Tremor ESP32 is an open-source research prototype — **not** a certified or clinically approved medical device. Verify output waveforms on dummy load resistors before any skin contact, and read the [Essential Placement Safety Rules](#essential-placement-safety-rules--pre-session-checklist) below. For the reasoning, benefits, and trade-offs of each mode, see [`modes_and_options_guide.md`](modes_and_options_guide.md).

---

## Quick-Reference Placement Matrix

| Mode / Pattern | Layout | Hardware | Active Channels *(App Graph Color)* | Pulse Width Range | Target Sensation |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **`FES`** (Phase-Locked) | **Layout 1** — Dorsal forearm *(or volar flexors)* | V6 Rev B, Rev D, Rev E (`J2` only) | `1-Ch` longitudinal forearm *(amber)* | `20–500 µs` | Smooth wrist/finger extension in anti-phase with tremor |
| **`NEURO`** (`5–20 Hz`, `10 Hz` default) | **Layout 2** — Volar wrist median nerve | V6 Rev B, Rev D, Rev E (`J2`) | `MED` *(amber `#F59E0B`)* | `40 µs` start, `20–180 µs` cap | Crisp thumb / index / middle tingle (below strong thumb twitch) |
| **`SR Noise`** (`TPNS_SR`) | **Layout 2** — Volar wrist median nerve *(1-Ch)* | V6 Rev B, Rev D, Rev E (`J2`) | `MED` *(amber `#F59E0B`)* | `40 µs` start, **`≤ 60 µs` hard cap** | Barely perceptible or sub-motor random sensory impulses |
| **`TPNS 2-Ch`** (`MED↔RAD`) | **Layout 3** — 2-Ch wrist + shared `COM` | TPNS mux, Rev D Compact, Rev E | `MED` *(amber)* ↔ `RAD` *(pink `#EC4899`)* | `40 µs` start, `≤ 180 µs` per nerve | Alternating median palm & radial thumb/webspace tingle (`1 s ON / 2 s OFF`) |
| **`Phase Alt`** (`TPNS_PHASE`) | **Layout 3** — 2-Ch wrist + shared `COM` | TPNS mux, Rev D Compact, Rev E | `MED` *(amber)* @ `phase` / `RAD` *(pink)* @ `phase+180°` | `40 µs` start, `≤ 180 µs` per nerve | Phase-locked alternating wrist sensory input (gated off `> 8 Hz`) |
| **`TAPS Alt`** (`TPNS_TAPS`) | **Layout 3** — 2-Ch wrist + shared `COM` | TPNS mux, Rev D Compact, Rev E | `MED` *(amber)* ↔ `RAD` *(pink)* @ calibrated rate | `40 µs` start, `≤ 180 µs` *(start low @ `24 mA`)* | Rapid alternating bursts at `Cal 10s` tremor frequency (`40 Hz` max) |
| **`TPNS 3-Ch Rotate`** | **Layout 4** — 3-Ch clock face + shared `COM` | TPNS mux, Rev D Compact, Rev E | `MED` *(amber)* → `RAD` *(pink)* → `ULN` *(green `#22C55E`)* | `40 µs` start, `≤ 180 µs` per nerve | Sequential 3-site wrist tingle (`1 s ON / 2 s OFF`) |
| **`CR 3-Ch`** (Coordinated Reset) | **Layout 4** — 3-Ch clock face + shared `COM` | TPNS mux, Rev D Compact, Rev E | Shuffled `MED` / `RAD` / `ULN` (`3 ON / 2 silent`) | `40 µs` start, `≤ 180 µs` per nerve | Non-periodic 3-nerve reset pulses for desynchronization |

---

## Layout 1: `FES` Mode — Dorsal Forearm Extensors (Antagonist Counteraction)

![FES Mode — Dorsal Forearm Electrode Placement](images/electrode_placement_fes.jpg)

### Finding the Motor Point
1. Rest your forearm palm-down and lift your wrist and fingers upward — feel the **extensor muscle belly** bulge on the upper-outer back of your forearm (roughly 2–3 cm below the elbow crease).
2. **Pad 1 (Proximal):** Place a `30 × 30 mm` to `40 × 40 mm` hydrogel pad directly over that upper extensor motor point.
3. **Pad 2 (Distal):** Place the second pad **4–6 cm further toward the wrist** along the same muscle belly, keeping a **2–3 cm clear skin gap** between pad edges so current travels deep into the muscle rather than shunting across the surface.
4. **Device / IMU Strap:** Strap the Tremor ESP32 unit snugly over the dorsal wrist so the BMI270 moves cleanly with the wrist (no loose wobble).

### Tuning & Target Response (`20–500 µs`)
- **Target sensation:** Smooth, gentle wrist/finger extension during each phase-locked burst without wrist cramping.
- **Tracker choice (`TRACK`):** Use **`GYRO`** for pronation–supination ("pill-rolling") wrist tremor or **`BMFLC`** for drifting/multi-harmonic tremors; **`SPLL`** is the lightweight linear-accel default.
- **Phase & timing (`EMD`, `PHASE`, `PRC`):** Fine-tune **`EMD` (`±5 ms`, `40–65 ms` typical)** or run **`Auto Phase (PRC 32 s)`** to sweep `0°–315°` in `45°` steps and automatically save the lowest-tremor phase angle.
- *(Note: If your tremor is predominantly wrist extension rather than flexion, mirror the same longitudinal two-pad layout onto the **volar forearm flexor muscle belly** on the inner forearm instead.)*

---

## Layout 2: `NEURO` (`5–20 Hz`) & `SR Noise` (`≤ 60 µs`) — 1-Ch Volar Wrist Median Nerve

![Neuromodulation and SR Noise — Volar Wrist Median Nerve Placement](images/electrode_placement_neuromod.jpg)

### Finding the Median Nerve (Houlgreave et al. / Neupulse Protocol)
1. Turn your forearm **palm-up** and gently pinch your thumb to your pinky while flexing your wrist slightly — the central tendon (*palmaris longus*) pops up down the midline. The **median nerve** runs directly beneath/slightly toward the thumb side of that midline tendon.
2. **Pad 1 (Distal — Wrist):** Place a small (`20 × 20 mm` or `25 × 25 mm`) hydrogel pad **1–2 cm proximal to the distal wrist crease**, centered over the median nerve.
3. **Pad 2 (Proximal — Forearm):** Place the second pad **3–4 cm further up the inner forearm midline** toward the elbow, keeping a **1.5–2 cm clear skin gap** between pad edges.
4. **Device / Strap:** Wear the Tremor ESP32 unit on the dorsal side of the wrist with the leads routed cleanly around the radial edge.

### Tuning & Target Response
- **`NEURO` (`5–20 Hz`, default `10 Hz`, `1 s ON / 2 s OFF`):** Enters gently at **`40 µs`** (`≤ 180 µs` cap). Titrate upward (`5 µs` steps below `60 µs`) until you feel a crisp, comfortable **tingling radiating into the thumb, index, and middle fingers** — just at or below a strong visible thumb twitch (*thenar* motor threshold). Enable **`Jitter` (`±35%`)** to reduce habituation and **`Ramp` (`250 ms` fade-in/out)** to soften burst onset/offset.
- **`SR Noise` (`TPNS_SR`, `≤ 60 µs` hard cap):** Uses the same single-channel `MED` pads (works on **both V6 Rev B and Rev E**). Set pulse width to a **barely perceptible or sub-threshold** level (`20–60 µs`) for low-fatigue continuous random-interval impulses (`25–200 ms`).
- **Avoid the ulnar side:** If tingling radiates into your **pinky or outer ring finger**, you are stimulating the ulnar nerve — shift both pads slightly toward the **thumb (radial) side**.

---

## Layout 3: 2-Ch Wrist TPNS Array (`TPNS 2-Ch`, `Phase Alt`, `TAPS Alt`)

![TPNS 2-Ch Wrist Array — Median and Radial with Shared Common](images/electrode_placement_tpns_2ch.jpg)

### Shared-Common 3-Pad Setup (`J2` + `J3` → Shared `ELEC_B`)
On **Rev E Stacked** (and the plug-in **TPNS Mux Add-On**), `J2`, `J3`, and `J4` already share the `ELEC_B` return internally. Only one active `400 V` PhotoMOS relay closes at a time, so **3 pads total** cover both nerves cleanly:

1. **`MED` Pad (`J2` tip, amber `#F59E0B`):** `20–25 mm` pad on the **volar wrist midline**, `1–2 cm` proximal to the wrist crease (targets palm of thumb, index, and middle fingers).
2. **`RAD` Pad (`J3` tip, pink `#EC4899`):** `20–25 mm` pad on the **thumb-side (radial) wrist edge** over the superficial radial nerve (targets dorsal thumb and thumb–index webspace).
3. **`COM` Return Pad (`ELEC_B`, slate-teal):** Larger **`30 × 50 mm` (or `40 × 40 mm`) pad (`2–3×` active pad area)** on the **dorsal (back) side of the wrist**. Connect one wire from either `J2` or `J3` sleeve — they are tied together on the PCB.
4. **Spacing:** Keep a **`≥ 10–15 mm` clear skin gap** between all adjacent pad edges so sweat cannot shunt current across the skin. *(Alternatively, for bench testing with classic dual lead wires, you may use two separate proximal forearm return pads instead of one shared dorsal `COM` pad.)*

### Mode-Specific Tuning Tips
- **`TPNS 2-Ch` (`MED↔RAD`):** Alternates `MED` and `RAD` on `1 s ON / 2 s OFF` cycles (`5–20 Hz`). Supports **`Jitter`** and **`Ramp`**, plus independent **`MED` / `RAD` comfort ceilings** (`≤ 180 µs`).
- **`Phase Alt` (`TPNS_PHASE`):** Fires `MED` at `PHASE` and `RAD` at `PHASE + 180°` (gated off above **`8 Hz`** for clean PhotoMOS switching). Tune with **`EMD Delay`**, **`Phase Offset`**, and **`Auto Phase (PRC 32 s)`**.
- **`TAPS Alt` (`TPNS_TAPS`):** Run **`Cal 10s`** first so alternating burst rate matches your measured tremor frequency (`3.5–6.25 Hz`, `40 Hz` intra-burst max). Pair with low-mA `MCP4728` current limiting on Rev D Compact / Rev E; on fixed `24 mA` V6 Rev B, start at **`20–40 µs`**.

---

## Layout 4: 3-Ch Wrist TPNS Array (`3-Ch Rotate`, `CR 3-Ch`) & 4-Snap Strap

![TPNS 3-Ch Wrist Array and 4-Snap Wearable Strap](images/electrode_placement_tpns_3ch_strap.jpg)

### 4-Contact Wrist Clock-Face Layout (`J2` + `J3` + `J4` + Shared `COM`)
All 3 nerves share one larger dorsal return pad (`ELEC_B`):

| Clock Position (Right Wrist) | Pad / Jack | Size | Target Sensation Zone |
| :--- | :--- | :--- | :--- |
| **12 o'clock (Dorsal / Top)** | **`COM` (`ELEC_B`)** under Rev E watch case | **`30 × 50 mm`** (`2–3×` active area) | Diffuse neutral return (low current density) |
| **6 o'clock (Volar Center)** | **`MED` (`J2` tip, amber `#F59E0B`)** | `20–25 mm` round or `20 × 30 mm` | Thumb, index, and middle fingers |
| **9 o'clock (Thumb / Radial)** | **`RAD` (`J3` tip, pink `#EC4899`)** | `20–25 mm` round or `20 × 30 mm` | Dorsal thumb & thumb–index webspace |
| **3 o'clock (Pinky / Ulnar)** | **`ULN` (`J4` tip, green `#22C55E`)** | `20–25 mm` round or `20 × 30 mm` | Pinky and outer ring finger |

- **Critical gap rule:** Maintain **`≥ 10–15 mm`** between every adjacent pad edge when the band is unstretched.
- **Per-nerve ceilings (`INT_CH`):** Skin thickness and nerve depth differ around the wrist (`ULN` and `RAD` often feel sharper than `MED`). Adjust `MED`, `RAD`, and `ULN` independently (`20–180 µs`) so every site feels equally comfortable.
- **Adaptive multi-nerve options (`V8.6.3-TPNS`):** Enable optional **`Nerve Weight` (`ADAPT_NW`)** in `2-Ch / 3-Ch / CR 3-Ch` to automatically bias drive toward the strongest-responding nerve(s) (strictly clamped `≤ 100%` of each ceiling), and on **Rev D Compact / Rev E** enable **`HW Adapt` (`ADAPT_HW`)** for `MCP4728` current-first scaling plus dynamic `74–80 V` HV headroom tracking.
- **Patterns using `ULN`:** `3-Ch Rotate` (`MED → RAD → ULN`) and **`CR 3-Ch`** (Tass Coordinated Reset: Fisher–Yates shuffled **`3 ON / 2 silent`** cycles with no back-to-back repeats). Both support **`Jitter`** and **`Ramp`**.

---

## Wearable Wristband Construction Options (Rev E / TPNS Mux)

A **4-contact shared-common wrist strap** (`COM`, `MED`, `RAD`, `ULN`) works natively on **Rev E Stacked** with zero PCB changes — you only need 4 conductors (`OUT_MED`, `OUT_RAD`, `OUT_ULN`, and one `ELEC_B` return).

### Option A — 4-Snap Elastic / Neoprene Hydrogel Wristband *(Recommended for Testing)*
Combines the low, stable skin impedance (`0.5–2 kΩ`) of disposable hydrogel pads with quick-on/quick-off convenience:
1. **Snap gender:** Standard snap TENS gel pads have a **male `3.5–3.9 mm` stud**, so mount **female sockets facing your skin** on the inside of the band (or push pre-molded insulated `3.5 mm` TENS female snap pigtails through punched holes).
2. **CRITICAL `80 V` Outer-Snap Safety:** Bare metal poppers passing through the strap carry **`80 V`** to the outside face — touching them with your opposite hand risks an **arm-to-arm (across-chest) shock**. Always use **fully shrouded PVC/silicone TENS snap boots** AND/OR stitch a **second insulating outer layer** (neoprene, elastic sleeve, or TPU caps) so **zero metal is touchable externally**.
3. **Wire strain relief:** Never pull straight wire tight along elastic. Route ultra-flexible **`26–28 AWG` silicone-insulated stranded wire** (or TENS tinsel wire) in a **zig-zag / S-wave channel** between two fabric layers so the band stretches freely without fatiguing joints. Use **brass snaps** (or crimp eyelets) rather than nickel-plated steel if soldering.
4. **Pad sizing & tuning:** Use `20–25 mm` hydrogel pads on `MED`/`RAD`/`ULN` and a **`30 × 50 mm` / `40 × 40 mm`** pad on `COM` (since `COM` carries `100%` of pulses). Sliding Velcro snap tabs make dialing in exact nerve spots easy before sewing fixed positions.

### Option B — 4-Contact Permanent Bracelet *(Dry / Semi-Dry)*
- **Best materials:** **Carbon-filled conductive silicone/elastomer** or **silver-plated conductive fabric** backed with soft closed-cell foam (avoids edge stinging and lifting over wrist tendons). Avoid bare copper or stainless steel directly on dry skin.
- **Impedance tip:** Dry permanent pads often measure `5–20 kΩ` (vs `0.5–2 kΩ` for hydrogel). A **light mist of water or thin film of ECG/TENS gel** drastically lowers impedance, improves comfort, and prevents false triggers on the Rev E **`ADS1015` open-lead contact guard**.
- **Scope note:** Wrist straps are ideal for **`NEURO`** and all **`TPNS`** patterns. For **forearm `FES`** (strong muscle contraction), longitudinal two-pad placement along the forearm muscle belly (**Layout 1**) remains far more effective.

---

## Essential Placement Safety Rules & Pre-Session Checklist

> [!CAUTION]
> - **Never** place electrodes across the chest/heart, across the front or sides of the neck (carotid sinus), over the head, or over broken/irritated skin.
> - **Never** wear electrodes while USB-C is plugged in (enforced in firmware by `PIN_USB_DET` galvanic isolation lockout, and physically disconnect leads before charging).
> - **Zero exposed outer metal (`80 V`):** On DIY snap-popper wristbands, verify all outer snap faces and wire joints are fully shrouded/insulated before wearing.
> - **Pause or Suspend HV** in the app (or power `SW_PWR` / `SW1` OFF) **before** repositioning or peeling off pads to avoid a shock from a half-lifted pad edge.
> - **`ADS1015` Open-Lead Contact Guard (Rev D Compact / Rev E):** If the app auto-pauses with an open-lead warning, re-seat or mist the dry pads, then tap **Resume**.
> - Do not use if you have an implanted pacemaker, ICD, DBS, or other active implanted medical device without clinician supervision.

### Quick Pre-Session Checklist
1. USB-C cable unplugged; electrode pads cleanly seated on dry, intact skin (`≥ 10–15 mm` gap on wrist arrays, `2–3 cm` on forearm `FES`).
2. Active mode matches pad layout (`FES` → Layout 1; `NEURO`/`SR` → Layout 2; `2-Ch`/`Phase`/`TAPS` → Layout 3; `3-Ch`/`CR` → Layout 4).
3. Start intensity low (`40 µs` default in wrist modes; `100–150 µs` in `FES`) and verify `COM` pad is `2–3×` larger than active nerve pads on multi-channel arrays.
4. Confirm **`MUX = AUTO`** in the app (not stuck on a bench test channel) before starting a timed `15:00` session.
