# MOTE (`MT-01`) v5 — Bambu Lab A1 Print & Assembly Guide

## 1. Bambu Studio Slicing Settings (Bambu Lab A1, 0.4 mm Nozzle)
- **File:** `hardware/mote_mt01_v5_print_plate.stl` (`179.0 × 63.0 × 21.5 mm`, 3 watertight bodies flush at `Z = 0.000 mm`)
- **Multi-Color / AMS Setup:** Import STL → right-click → **Split → To Objects** to assign separate filaments per part:
  - **Part 1 (Front Plate, left):** Matte Black PLA or PETG (printed face-down on Textured PEI for a uniform satin-matte front bezel).
  - **Part 2 (Mid-Frame Core, center):** Signal Orange (`#FF5A1F`) PLA/PETG (or orange for `Z = 0.0–1.4 mm` seam + matte black above via height-range filament swap).
  - **Part 3 (Rear Unibody Cup, right):** Frosted Smoked-Graphite Translucent PETG (printed dome-down).
- **Layer Height:** `0.16 mm` (Optimal)
- **Wall Loops:** `3` (ensures solid snap-fit hooks and rigid `2.0 mm` shell walls)
- **Infill:** `20%` Gyroid
- **Supports:** **Tree (Auto) — On Build Plate Only** for the Rear Cup's curved dome overhang and 45° fingerprint opening. Keep supports disabled inside the Front Plate display chamfer and Mid-Frame bays.

## 2. Pre-Assembly Electrical Mods
1. **TP4056 Safe Charge Current:** Replace the stock `1.2 kΩ` `R_prog` resistor with **`4.7 kΩ`** to cap charge current to **`~255 mA` (`~0.5C`)** for the 500 mAh `702030` LiPo.
2. **Direct Soldering Only:** Do **not** install 2.54 mm pin headers. Solder all interconnections directly with **30 AWG silicone wire** (`~40–60 mm` slack for hinged serviceability).
3. **HLK-ZW111 Bare Module:** Remove the outer decorative metal bezel ring so the bare `17.5 mm` OD module press-fits cleanly into the 45° Rear Cup collar.
4. **INMP441 Acoustic Isolation:** Seat a `1.0 mm` thick EVA foam or silicone ring (`Ø14 mm` OD, `Ø3 mm` center hole) into the top mic gasket pocket before pressing in the `INMP441` so internal speaker vibration never couples into the mic.

## 3. Step-by-Step Assembly Order
1. **Part 1 (Front Plate):** Drop `[1] 1.69" IPS LCD` face-down into the `31.4 × 48.4 mm` pocket; secure corners with tiny dabs of B-7000 or Kapton tape.
2. **Part 2 (Mid-Frame Core):** Route LCD FPC/wires through the bottom spine slot. Seat `[2] 702030 LiPo`, `[3] ESP32-S3 SuperMini`, and `[4] MAX98357A` into their bays. Stick `[6] MPU6050` flat on top of the LiPo with `1.0 mm` foam tape (`Z = 14.9–18.3 mm`).
3. **Part 3 (Rear Unibody Cup):** Seat `[9] TTP223` behind the upper Spark Dish, `[8] 24×15 mm` oval speaker behind the lower pill grille, `[5] TP4056` into the bottom USB-C rails, `[7] 10 mm` coin vibro in the lower-right pocket, `[10] INMP441` into the top mic collar, `[11] SS-12D00` into the right-flank slot, and `[12] HLK-ZW111` into the 45° upper-right bore.
4. **Final Snap-Close:** Power-test all peripherals, tuck slack wires into the center channel, align the 6 perimeter snap-fit hooks, and press Part 3 onto Part 2 + Part 1 until all 6 barbs click flush. Use the bottom pry-notch for tool-free reopening.
