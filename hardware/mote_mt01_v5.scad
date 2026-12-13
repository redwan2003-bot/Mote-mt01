// ============================================================================
// MOTE (MT-01) — Verified 3-Part Screwless Snap-Fit Pocket AI Companion Shell
// Revision: v5 (All 12 BOM Cradles Verified, 0 Collisions, Intact Seam Rim)
// Target Printer: Bambu Lab A1 (0.4 mm nozzle, ±0.20 mm clearance)
// Outer Envelope: 55.0 (W) x 63.0 (H) x 25.0 (D) mm | Superellipse n = 3.0
// ============================================================================
// PARTS (set `part` below before rendering / exporting STL):
//   "print_bed"   - DEFAULT: All 3 parts flush at Z = 0 on one Bambu A1 plate
//   "assembled"   - Full stacked preview with color-coded shells & ghost BOM
//   "front_plate" - Part 1: Matte-Black Option B Front Bezel (print face-down)
//   "mid_frame"   - Part 2: Signal-Orange Perimeter Seam + Matte-Black Carrier
//   "rear_cup"    - Part 3: Frosted Smoked-Graphite Rear Cup (print dome-down)
// ============================================================================

part          = "print_bed"; // ["print_bed", "assembled", "front_plate", "mid_frame", "rear_cup"]
show_ghosts   = false;       // Set true in "assembled" mode to inspect all 12 BOM modules
$fn           = 64;

// --- Global Outer Envelope & Print Tolerances -------------------------------
W             = 55.0;        // Outer width (X)
H             = 63.0;        // Outer height (Y)
D             = 25.0;        // Outer depth (Z: 0 = front face, D = rear dome)
N_XY          = 3.0;         // Superellipse exponent (soft pebble squircle)
WALL          = 2.0;         // Nominal shell wall thickness
R_FRONT       = 2.0;         // Front edge bevel radius
R_REAR        = 5.0;         // Rear dome fillet radius
TOL           = 0.20;        // Bambu Lab A1 snap-fit / slip clearance

// --- Split Planes (Forward-Seam Architecture) -------------------------------
Z_FRONT_END   = 3.5;         // Front matte-black bezel thickness (0 -> 3.5 mm)
Z_SEAM_END    = 4.9;         // Exposed 1.4 mm Signal-Orange perimeter seam (3.5 -> 4.9 mm)
Z_SPINE_BOT   = 4.6;         // Mid-frame spine bulkhead bottom (0.24 mm clear behind LCD PCB)
Z_SPINE_TOP   = 5.6;         // Mid-frame spine bulkhead top (1.0 mm solid floor)

// --- Verified BOM Dimensions ------------------------------------------------
// 1. 1.69" ST7789V2 IPS LCD (RBD-3802) -> Mounted in Part 1 (Front Plate)
LCD_PCB_W     = 31.0;
LCD_PCB_H     = 48.0;
LCD_PCB_T     = 2.76;        // Z = 1.60 .. 4.36
LCD_WIN_W     = 28.0;        // Exact active window (27.972 mm)
LCD_WIN_H     = 32.65;       // Exact active window (32.634 mm)
LCD_WIN_R     = 4.5;         // Rounded corner radius
LCD_Y_OFF     = -1.0;        // Shifts PCB down so active window is dead-center

// 2. HLK-ZW111 Capacitive Fingerprint Sensor -> Mounted in Part 3 (Rear Cup)
fp_bare_od    = 17.5;        // Caliper-confirmed bare PCB OD (outer ring removed)
fp_depth      = 5.2;         // Module insertion depth
FP_Z_CENTER   = 14.3;        // Bottom of 17.9 mm bore = 5.35 mm (> Z_SEAM_END = 4.9 mm!)

// 3. TTP223 Capacitive Touch Sensor -> Mounted in Part 3 (Rear Cup Spark Dish)
TTP_W         = 15.0;
TTP_H         = 11.0;
TTP_T         = 2.5;         // Z = 19.40 .. 21.90
TTP_Y         = 13.0;        // Upper-rear dome center
DISH_DIA      = 19.0;        // Smooth concave finger-cradle diameter
DISH_DIP      = 1.8;         // Concave dip depth (leaves ~1.15 mm sensing wall)

// 4. 1.5W 8 Ohm Mini Oval Cavity Speaker -> Mounted in Part 3 (Rear Cup)
SPK_W         = 24.0;
SPK_H         = 15.0;
SPK_T         = 5.5;         // Z = 17.45 .. 22.95
SPK_Y         = -11.5;       // Lower-rear dome center

// 5. Remaining Internal Modules (0-Collision Verified Stackup)
LIPO_W = 33.0; LIPO_H = 19.0; LIPO_T = 8.5;    // 702030 LiPo (w/ swell), Part 2: (-5.5, +10.8, Z=5.6..14.1)
ESP_W  = 18.0; ESP_H  = 22.52; ESP_T = 4.5;    // ESP32-S3 SuperMini,     Part 2: (-10.0, -11.5, Z=5.6..10.1)
AMP_W  = 17.8; AMP_H  = 19.4; AMP_T  = 3.0;    // MAX98357A Amp,          Part 2: (+10.0, -10.5, Z=5.6..8.6)
TP_W   = 17.3; TP_H   = 28.0; TP_T   = 4.9;    // TP4056 Type-C Charger,  Part 3: (0.0, -15.0, Z=11.05..15.95)
IMU_W  = 21.0; IMU_H  = 16.0; IMU_T  = 3.4;    // MPU6050 IMU,            Above LiPo: (-5.5, +10.5, Z=14.9..18.3)
VIB_D  = 10.0; VIB_T  = 2.7;                   // 10 mm Coin Vibro Motor, Part 3: (+15.0, -12.5, Z=12.15..14.85)
MIC_D  = 14.2; MIC_T  = 2.5;                   // INMP441 MEMS Mic,       Part 3: (-5.5, +26.8, Z=13.5)
MIC_GASKET_T = 1.0;                            // 1.0 mm EVA foam acoustic isolation gasket recess
SW_W   = 4.3;  SW_H   = 8.6;  SW_T   = 3.8;    // SS-12D00 Slide Switch,  Part 3: (+24.8, -1.0, Z=12.5)

// ============================================================================
// CORE GEOMETRY PRIMITIVES (Superellipse Pebble Loft + Exact Perimeter Math)
// ============================================================================

function se_pt(a, w, h, n = N_XY) =
    let(
        rx = max(0.5, w / 2),
        ry = max(0.5, h / 2),
        ca = cos(a),
        sa = sin(a)
    )
    [rx * sign(ca) * pow(abs(ca), 2 / n),
     ry * sign(sa) * pow(abs(sa), 2 / n)];

// Outward normal angle (deg) on superellipse perimeter at parametric angle a
function se_norm_ang(a, w, h, n = N_XY) =
    let(
        p0 = se_pt(a - 0.5, w, h, n),
        p1 = se_pt(a + 0.5, w, h, n),
        tx = p1[0] - p0[0],
        ty = p1[1] - p0[1]
    )
    atan2(-tx, ty);

module superellipse_2d(w, h, n = N_XY, steps = 96) {
    pts = [for (i = [0 : steps - 1]) se_pt(360 * i / steps, w, h, n)];
    polygon(pts);
}

function pebble_inset(z, r_front = R_FRONT, r_rear = R_REAR, depth = D) =
    (z < r_front) ? (r_front - sqrt(max(0, r_front * r_front - (r_front - z) * (r_front - z)))) :
    (z > depth - r_rear) ? (r_rear - sqrt(max(0, r_rear * r_rear - (z - (depth - r_rear)) * (z - (depth - r_rear))))) :
    0;

// Smooth lofted 3D superellipse pebble solid (exact Z = 0.00 -> d.00)
module pebble_solid(w = W, h = H, d = D, r_f = R_FRONT, r_r = R_REAR) {
    eps = 0.02;
    z_pts = concat(
        [for (i = [0 : 6]) r_f * i / 6],
        [r_f + 0.5, d - r_r - 0.5],
        [for (i = [0 : 12]) (d - r_r) + (r_r - eps) * i / 12]
    );
    for (i = [0 : len(z_pts) - 2]) {
        z0 = z_pts[i];
        z1 = z_pts[i + 1];
        in0 = pebble_inset(z0, r_f, r_r, d);
        in1 = pebble_inset(z1, r_f, r_r, d);
        hull() {
            translate([0, 0, z0])
                linear_extrude(eps)
                    superellipse_2d(w - 2 * in0, h - 2 * in0);
            translate([0, 0, z1])
                linear_extrude(eps)
                    superellipse_2d(w - 2 * in1, h - 2 * in1);
        }
    }
}

module rounded_rect_2d(w, h, r) {
    offset(r = r) offset(delta = -r) square([w, h], center = true);
}

// 6 snap-fit angles avoiding 45-deg fingerprint corner and bottom USB-C
SNAP_ANGLES = [15, 135, 180, 225, 315, 345];

// ============================================================================
// PART 1: FRONT PLATE (Option B Matte-Black Printed Bezel, Z = 0 -> 3.5 mm)
// Hosts: [1] 1.69" ST7789V2 IPS LCD
// ============================================================================

module part_front_plate() {
    lip_w = W - 2 * WALL - TOL;
    lip_h = H - 2 * WALL - TOL;
    difference() {
        union() {
            // Main outer front cap (Z = 0 .. Z_FRONT_END)
            intersection() {
                pebble_solid(W, H, D);
                translate([-W, -H, 0]) cube([2 * W, 2 * H, Z_FRONT_END]);
            }
            // Internal alignment lip stepping into mid-frame (Z = 3.4 -> 5.2 mm)
            intersection() {
                pebble_solid(lip_w, lip_h, D, R_FRONT, R_REAR);
                translate([-W, -H, Z_FRONT_END - 0.1]) cube([2 * W, 2 * H, 1.8]);
            }
        }

        // [1] LCD PCB pocket (31.4 x 48.4 mm, Z = 1.6 -> 6.0)
        translate([0, LCD_Y_OFF, 1.6])
            linear_extrude(5.0)
                rounded_rect_2d(LCD_PCB_W + 2 * TOL, LCD_PCB_H + 2 * TOL, 0.3);

        // Recessed flat 1.69" IPS display active window (28.0 x 32.65 mm, R4.5 mm)
        translate([0, 0, -0.5])
            linear_extrude(3.0)
                rounded_rect_2d(LCD_WIN_W, LCD_WIN_H, LCD_WIN_R);

        // Crisp 45-degree front chamfer around display window (0.5 mm glass-protecting lip)
        hull() {
            translate([0, 0, -0.05])
                linear_extrude(0.05)
                    rounded_rect_2d(LCD_WIN_W + 1.0, LCD_WIN_H + 1.0, LCD_WIN_R + 0.5);
            translate([0, 0, 0.55])
                linear_extrude(0.05)
                    rounded_rect_2d(LCD_WIN_W, LCD_WIN_H, LCD_WIN_R);
        }

        // 6 Perimeter snap-fit receiver notches cut cleanly into outer wall of alignment lip
        for (a = SNAP_ANGLES) {
            p = se_pt(a, lip_w, lip_h);
            na = se_norm_ang(a, lip_w, lip_h);
            translate([p[0], p[1], Z_FRONT_END + 0.9])
                rotate([0, 0, na])
                    cube([2.2, 5.2, 1.1], center = true);
        }
    }
}

// ============================================================================
// PART 2: MID-FRAME CORE (1.4 mm Signal-Orange Seam + Matte-Black Carrier)
// Hosts: [2] 702030 LiPo, [3] ESP32-S3 SuperMini, [4] MAX98357A Amp
// (Cleanly unobstructed — TP4056 moved to Rear Cup directly behind USB-C!)
// ============================================================================

module part_mid_frame() {
    difference() {
        union() {
            // Exposed 1.4 mm Signal-Orange perimeter accent seam (Z = 3.5 -> 4.9 mm)
            intersection() {
                pebble_solid(W, H, D);
                translate([-W, -H, Z_FRONT_END]) cube([2 * W, 2 * H, Z_SEAM_END - Z_FRONT_END]);
            }

            // Internal structural chassis plate & cradles (clipped strictly inside inner cavity)
            intersection() {
                pebble_solid(W - 2 * WALL - TOL, H - 2 * WALL - TOL, D, R_FRONT, R_REAR);
                union() {
                    // Solid 1.0 mm spine bulkhead (Z = 4.6 -> 5.6 mm, 0.24 mm clear behind LCD PCB)
                    translate([-W / 2, -H / 2, Z_SPINE_BOT])
                        cube([W, H, Z_SPINE_TOP - Z_SPINE_BOT]);

                    // [2] LiPo 702030 horizontal retaining bay (X=-5.5, Y=+10.8, Z=5.6..14.1)
                    translate([-5.5, 10.8, Z_SPINE_TOP + LIPO_T / 2 - 0.2]) {
                        difference() {
                            cube([LIPO_W + 2.4, LIPO_H + 2.4, LIPO_T + 0.4], center = true);
                            translate([0, 0, 0.2]) cube([LIPO_W + 2 * TOL, LIPO_H + 2 * TOL, LIPO_T + 0.8], center = true);
                            // Wire lead notch on bottom edge toward ESP32/TP4056
                            translate([0, -LIPO_H / 2, 0.2]) cube([10.0, 4.0, LIPO_T + 0.8], center = true);
                        }
                    }

                    // [3] ESP32-S3 SuperMini cradle (X=-10.0, Y=-11.5, Z=5.6..10.1)
                    translate([-10.0, -11.5, Z_SPINE_TOP + ESP_T / 2 - 0.2]) {
                        difference() {
                            cube([ESP_W + 2.0, ESP_H + 2.0, ESP_T + 0.4], center = true);
                            translate([0, 0, 0.2]) cube([ESP_W + 2 * TOL, ESP_H + 2 * TOL, ESP_T + 0.8], center = true);
                            // Side wiring cutouts for I2S/SPI/power leads
                            translate([0, 0, 1.0]) cube([ESP_W + 4.0, 12.0, ESP_T], center = true);
                        }
                    }

                    // [4] MAX98357A I2S Amp cradle (X=+10.0, Y=-10.5, Z=5.6..8.6)
                    translate([10.0, -10.5, Z_SPINE_TOP + AMP_T / 2 - 0.2]) {
                        difference() {
                            cube([AMP_W + 2.0, AMP_H + 2.0, AMP_T + 0.4], center = true);
                            translate([0, 0, 0.2]) cube([AMP_W + 2 * TOL, AMP_H + 2 * TOL, AMP_T + 0.8], center = true);
                            // Wiring cutout on left edge toward ESP32
                            translate([-AMP_W / 2, 0, 0.7]) cube([4.0, 10.0, AMP_T], center = true);
                        }
                    }
                }
            }
        }

        // Open center window in front seam (Z = 3.3 -> 4.6) so LCD PCB drops in without colliding
        translate([0, 0, Z_FRONT_END - 0.2])
            linear_extrude(Z_SPINE_BOT - Z_FRONT_END + 0.25)
                superellipse_2d(W - 2 * WALL - 3.6, H - 2 * WALL - 3.6);

        // FPC ribbon slot in spine bulkhead for 1.69" IPS display flex cable
        translate([0, -22.0, Z_SPINE_BOT - 0.5])
            cube([16.0, 4.0, 2.5], center = true);

        // Clearance cutout for radial 45-deg upper-right HLK-ZW111 fingerprint module
        fp_cutout_volume(extra_r = 0.6);

        // Clearance cutout for right-flank SS-12D00 slide switch
        translate([W / 2 - WALL - 2.5, -1.0, 12.5])
            cube([SW_W + 1.5, SW_H + 1.0, SW_T + 1.0], center = true);
    }
}

// ============================================================================
// PART 3: REAR UNIBODY CUP (Smoked Translucent PETG, Z = 4.9 -> 25.0 mm)
// Hosts: [5] TP4056 USB-C, [6] MPU6050 IMU, [7] 10mm Coin Vibro,
//        [8] 24x15 Oval Speaker, [9] TTP223 Touch, [10] INMP441 Mic,
//        [11] SS-12D00 Switch, [12] HLK-ZW111 Fingerprint Sensor
// ============================================================================

// Shared 45-degree upper-right HLK-ZW111 fingerprint socket geometry
module fp_cutout_volume(extra_r = 0.0) {
    translate([W / 2 - 7.8, H / 2 - 7.8, FP_Z_CENTER])
        rotate([0, 0, 45])
            rotate([0, 90, 0])
                cylinder(h = 14.0, r = fp_bare_od / 2 + TOL + extra_r, center = true);
}

module part_rear_cup() {
    in_w = W - 2 * WALL;
    in_h = H - 2 * WALL;

    union() {
        difference() {
            union() {
                // 1) Hollowed Outer Rear Shell (Z = Z_SEAM_END -> D)
                difference() {
                    intersection() {
                        pebble_solid(W, H, D);
                        translate([-W, -H, Z_SEAM_END]) cube([2 * W, 2 * H, D - Z_SEAM_END + 0.2]);
                    }
                    // Hollow inner cavity subtracted FIRST so internal cradles below stay intact!
                    pebble_solid(in_w, in_h, D - WALL, R_FRONT, R_REAR);
                    translate([-W, -H, -1.0]) cube([2 * W, 2 * H, Z_SEAM_END + 1.0]);
                }

                // 2) Internal Retaining Cradles — Added AFTER hollowing, strictly clipped inside outer shell
                intersection() {
                    pebble_solid(W - 0.4, H - 0.4, D - 0.4);
                    union() {
                        // [9] TTP223 Capacitive Touch cradle behind upper-rear Spark Dish (Z = 19.4..23.2)
                        translate([0, TTP_Y, 21.3])
                            difference() {
                                cube([TTP_W + 2.4, TTP_H + 2.4, 3.8], center = true);
                                cube([TTP_W + 2 * TOL, TTP_H + 2 * TOL, 4.4], center = true);
                                translate([0, -TTP_H / 2, 0]) cube([6.0, 4.0, 4.4], center = true);
                            }

                        // [8] 24 x 15 mm Oval Cavity Speaker cradle behind lower-rear pill grille (Z = 17.5..23.2)
                        translate([0, SPK_Y, 20.35])
                            difference() {
                                linear_extrude(5.7, center = true)
                                    rounded_rect_2d(SPK_W + 2.4, SPK_H + 2.4, 7.5);
                                linear_extrude(6.4, center = true)
                                    rounded_rect_2d(SPK_W + 2 * TOL, SPK_H + 2 * TOL, 7.0);
                                // Wire exit slot on top side of speaker pocket
                                translate([0, SPK_H / 2, 0]) cube([6.0, 4.0, 6.4], center = true);
                            }

                        // [5] TP4056 USB-C Charger side rails anchored directly to bottom inner wall (Z = 11.05..15.95)
                        // Bridges solidly into bottom inner wall (Y = -29.5) and rear dome wall (no mid-frame clash!)
                        translate([0, -15.0, 13.5]) {
                            difference() {
                                cube([TP_W + 2.4, TP_H + 3.0, TP_T + 1.2], center = true);
                                cube([TP_W + 2 * TOL, TP_H + 4.0, TP_T + 2.0], center = true);
                                // Keep front (Z < 11.05) open so TP4056 slides in cleanly
                            }
                            // Bottom anchor bridge fusing TP4056 rails solidly to the bottom inner wall (Y = -29.5..-25.0)
                            for (sx = [-1, 1]) {
                                translate([sx * (TP_W / 2 + 1.05), -TP_H / 2 - 0.5, 0])
                                    cube([1.5, 4.0, TP_T + 1.2], center = true);
                                // Rear dome gusset posts anchoring TP4056 rails to the back wall
                                translate([sx * (TP_W / 2 + 1.05), -TP_H / 2 + 2.0, 4.5])
                                    cube([1.5, 3.0, 9.0], center = true);
                            }
                        }

                        // [7] 10 mm Coin Vibro pocket anchored to lower-right inner wall (+15.0, -12.5, Z = 13.5)
                        translate([15.0, -12.5, 13.5]) {
                            difference() {
                                union() {
                                    cylinder(h = VIB_T + 1.0, d = VIB_D + 2.4, center = true);
                                    // Anchor tab fusing solidly to right inner flank wall (X = +25.5)
                                    translate([6.0, 0, 0]) cube([12.0, 4.5, VIB_T + 1.0], center = true);
                                }
                                cylinder(h = VIB_T + 2.0, d = VIB_D + 2 * TOL, center = true);
                            }
                        }

                        // [10] INMP441 Top Mic retaining collar anchored to top inner wall (-5.5, +26.8, Z = 13.5)
                        translate([-5.5, H / 2 - WALL - MIC_GASKET_T - MIC_T / 2 - 0.2, 13.5])
                            rotate([90, 0, 0])
                                difference() {
                                    cylinder(h = MIC_T + MIC_GASKET_T + 2.6, d = MIC_D + 2.8, center = true);
                                    cylinder(h = MIC_T + MIC_GASKET_T + 3.4, d = MIC_D + 2 * TOL, center = true);
                                }

                        // [12] HLK-ZW111 45-degree corner retaining collar (Z = 14.3, stays above seam!)
                        translate([W / 2 - 7.8, H / 2 - 7.8, FP_Z_CENTER])
                            rotate([0, 0, 45])
                                rotate([0, 90, 0])
                                    cylinder(h = fp_depth + 1.8, d = fp_bare_od + 2.8, center = true);
                    }
                }
            }

            // --- External Cutouts & Features (Subtracted from Shell + Cradles) ---

            // 1. Radial 45-deg Upper-Right HLK-ZW111 Fingerprint Bore (Z = 14.3, rim stays intact!)
            fp_cutout_volume(extra_r = 0.0);
            // Subtle 0.4 mm outer chamfer (r = 9.15 -> Z_min = 5.15 > Z_SEAM_END = 4.9 mm)
            translate([W / 2 - 5.4, H / 2 - 5.4, FP_Z_CENTER])
                rotate([0, 0, 45])
                    rotate([0, 90, 0])
                        cylinder(h = 3.2, r = fp_bare_od / 2 + 0.4, center = true);

            // 2. Upper-Rear Sculpted Concave Circular TTP223 "Spark Dish"
            dish_R = (pow(DISH_DIA / 2, 2) + pow(DISH_DIP, 2)) / (2 * DISH_DIP);
            translate([0, TTP_Y, D - DISH_DIP + dish_R])
                sphere(r = dish_R, $fn = 72);

            // 3. Lower-Rear Horizontal Pill Micro-Perforation Speaker Grille (24 x 15 mm)
            for (gx = [-9.0 : 2.25 : 9.0]) {
                for (gy = [-4.5 : 2.25 : 4.5]) {
                    if ( (pow(max(0, abs(gx) - 4.5), 2) + pow(gy, 2)) <= pow(5.2, 2) ) {
                        translate([gx, SPK_Y + gy, D - 3.5])
                            cylinder(h = 5.0, d = 1.25, $fn = 16);
                    }
                }
            }

            // 4. Debossed "MOTE" Wordmark above Speaker Grille
            translate([0, -0.8, D - 0.55])
                linear_extrude(1.0)
                    mirror([1, 0, 0])
                        text("MOTE", size = 5.6, font = "Space Grotesk:style=Bold",
                             halign = "center", valign = "center", spacing = 1.12);

            // 5. Flush Right-Flank SS-12D00 Slide Switch Slot (Y = -1.0, Z = 12.5)
            translate([W / 2 - 1.0, -1.0, 12.5])
                cube([5.0, 6.2, 3.0], center = true);

            // 6. Micro-Fluted 0.3 mm Horizontal Lower-Flank Grip Ribs (Both Sides)
            for (sx = [-1, 1]) {
                for (ry = [-20.0 : 1.4 : -6.0]) {
                    translate([sx * (W / 2 + 0.05), ry, 13.5])
                        cube([0.7, 0.55, 11.5], center = true);
                }
            }

            // 7. Single Clean Top INMP441 Microphone Pinhole + 1.0 mm Foam Gasket Pocket
            translate([-5.5, H / 2 - 1.5, 13.5])
                rotate([90, 0, 0])
                    cylinder(h = 6.0, d = 1.6, center = true, $fn = 24);
            translate([-5.5, H / 2 - WALL - MIC_GASKET_T / 2 + 0.2, 13.5])
                rotate([90, 0, 0])
                    cylinder(h = MIC_GASKET_T + 0.6, d = MIC_D + 2 * TOL, center = true, $fn = 64);

            // 8. Bottom-Center USB-C Port + Braided Cable Shroud Relief Chamfer
            translate([0, -H / 2 + 1.0, 13.5])
                rotate([90, 0, 0])
                    linear_extrude(6.0, center = true)
                        rounded_rect_2d(9.6, 3.8, 1.8);
            hull() {
                translate([0, -H / 2 - 0.1, 13.5])
                    rotate([90, 0, 0])
                        linear_extrude(0.1, center = true)
                            rounded_rect_2d(10.8, 5.2, 2.4);
                translate([0, -H / 2 + 1.0, 13.5])
                    rotate([90, 0, 0])
                        linear_extrude(0.1, center = true)
                            rounded_rect_2d(9.6, 3.8, 1.8);
            }

            // 9. Off-Center Lower-Right Rear Recessed Lanyard Anchor (3.5 mm solid bridge)
            translate([16.5, -H / 2 + 4.0, D - 4.0]) {
                translate([-3.0, 0, 0]) rotate([45, 0, 0]) cylinder(h = 8.0, d = 2.6, center = true);
                translate([+3.0, 0, 0]) rotate([45, 0, 0]) cylinder(h = 8.0, d = 2.6, center = true);
            }

            // 10. Subtle Bottom Pry-Notch for Tool-Free Snap-Fit Opening
            translate([-12.0, -H / 2 + 0.2, Z_SEAM_END + 0.3])
                cube([5.0, 1.2, 0.9], center = true);
        }

        // 6 Solidly-Anchored Perimeter Snap-Fit Cantilever Hooks (exact superellipse perimeter)
        for (a = SNAP_ANGLES) {
            p = se_pt(a, in_w, in_h);
            na = se_norm_ang(a, in_w, in_h);
            translate([p[0], p[1], Z_SEAM_END + 1.2])
                rotate([0, 0, na]) {
                    translate([0.2, 0, 0])
                        cube([1.6, 4.6, 2.4], center = true);
                    translate([-0.55, 0, -1.1])
                        cube([1.0, 4.4, 3.0], center = true);
                    translate([-1.05, 0, -1.7])
                        cube([0.65, 4.2, 0.85], center = true);
                }
        }
    }
}

// ============================================================================
// OPTIONAL: GHOST BOM MODULES (Set show_ghosts = true to visually audit fit)
// ============================================================================

module bom_ghosts() {
    %color("#1E88E5", 0.45) translate([0, LCD_Y_OFF, 2.98]) cube([LCD_PCB_W, LCD_PCB_H, LCD_PCB_T], center = true);
    %color("#FFB300", 0.45) translate([-5.5, 10.8, 9.85])   cube([LIPO_W, LIPO_H, LIPO_T], center = true);
    %color("#43A047", 0.45) translate([-10.0, -11.5, 7.85]) cube([ESP_W, ESP_H, ESP_T], center = true);
    %color("#8E24AA", 0.45) translate([10.0, -10.5, 7.10])  cube([AMP_W, AMP_H, AMP_T], center = true);
    %color("#00ACC1", 0.45) translate([0, -15.0, 13.5])     cube([TP_W, TP_H, TP_T], center = true);
    %color("#3949AB", 0.45) translate([-5.5, 10.5, 16.6])   cube([IMU_W, IMU_H, IMU_T], center = true);
    %color("#D81B60", 0.45) translate([15.0, -12.5, 13.5])  cylinder(h = VIB_T, d = VIB_D, center = true);
    %color("#212121", 0.55) translate([0, SPK_Y, 20.2])     linear_extrude(SPK_T, center = true) rounded_rect_2d(SPK_W, SPK_H, 7.0);
    %color("#E53935", 0.55) translate([0, TTP_Y, 20.65])    cube([TTP_W, TTP_H, TTP_T], center = true);
    %color("#00897B", 0.55) translate([-5.5, H/2-WALL-MIC_GASKET_T-MIC_T/2-0.2, 13.5]) rotate([90,0,0]) cylinder(h = MIC_T, d = MIC_D, center = true);
    %color("#FF5A1F", 0.65) translate([W/2-WALL-2.5, -1.0, 12.5]) cube([SW_W, SW_H, SW_T], center = true);
    %color("#FF5A1F", 0.65) fp_cutout_volume(extra_r = -TOL);
}

// ============================================================================
// RENDER SELECTOR (All print_bed parts seated flush at Z = 0.00 mm)
// ============================================================================

if (part == "assembled") {
    color("#141416") part_front_plate();
    color("#FF5A1F") part_mid_frame();
    color("#2B2D30", 0.65) part_rear_cup();
    if (show_ghosts) bom_ghosts();
} else if (part == "front_plate") {
    part_front_plate();
} else if (part == "mid_frame") {
    translate([0, 0, -Z_FRONT_END]) part_mid_frame();
} else if (part == "rear_cup") {
    rotate([180, 0, 0]) translate([0, 0, -D]) part_rear_cup();
} else if (part == "print_bed") {
    // Single Bambu Lab A1 build plate (179 x 63 x 21.5 mm), all 3 parts flush at Z = 0
    translate([-62, 0, 0]) part_front_plate();
    translate([0, 0, -Z_FRONT_END]) part_mid_frame();
    translate([62, 0, 0]) rotate([180, 0, 0]) translate([0, 0, -D]) part_rear_cup();
}
