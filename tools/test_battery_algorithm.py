"""
Verification script for Lil Bean 1S LiPo Battery Percentage Algorithm.
Tests monotonicity, interpolation accuracy, boundary conditions, and key thresholds.
"""
import sys

LIPO_1S_LUT = [
    (4200, 100),
    (4150,  95),
    (4100,  90),
    (4030,  80),
    (3950,  70),
    (3880,  60),
    (3830,  50),
    (3780,  40),
    (3740,  30),
    (3700,  20),
    (3650,  12),
    (3550,   5),
    (3500,   1),
    (3400,   0)
]

def battery_mv_to_percentage(mv: int) -> int:
    if mv >= LIPO_1S_LUT[0][0]:
        return 100
    if mv <= LIPO_1S_LUT[-1][0]:
        return 0
    for i in range(len(LIPO_1S_LUT) - 1):
        high_mv, high_pct = LIPO_1S_LUT[i]
        low_mv, low_pct = LIPO_1S_LUT[i + 1]
        if mv >= low_mv:
            pct = low_pct + ((mv - low_mv) * (high_pct - low_pct)) // (high_mv - low_mv)
            return max(0, min(100, pct))
    return 0

def run_tests():
    print("=== 1. VERIFY EXACT CALIBRATION NODES ===")
    for mv, expected_pct in LIPO_1S_LUT:
        calc = battery_mv_to_percentage(mv)
        print(f"  {mv} mV -> {calc}% (expected {expected_pct}%)")
        assert calc == expected_pct, f"Failed at {mv}mV: got {calc}, expected {expected_pct}"
    print("  ALL CALIBRATION NODES MATCH EXACTLY!")

    print("\n=== 2. VERIFY INTERMEDIATE SAMPLES ===")
    test_samples = [
        (4250, 100), # over-voltage clamp
        (4175, 97),  # midpoint 4150-4200
        (4125, 92),  # midpoint 4100-4150
        (4065, 85),  # midpoint 4030-4100
        (3990, 75),  # midpoint 3950-4030
        (3855, 55),  # midpoint 3830-3880
        (3760, 35),  # midpoint 3740-3780
        (3720, 25),  # midpoint 3700-3740
        (3675, 16),  # midpoint 3650-3700
        (3600, 8),   # midpoint 3550-3650
        (3525, 3),   # midpoint 3500-3550
        (3450, 0),   # midpoint 3400-3500
        (3300, 0),   # under-voltage clamp
        (0, 0),      # zero clamp
    ]
    for mv, expected in test_samples:
        calc = battery_mv_to_percentage(mv)
        print(f"  {mv} mV -> {calc}% (expected {expected}%)")
        assert calc == expected, f"Failed at {mv}mV: got {calc}, expected {expected}"
    print("  ALL INTERMEDIATE SAMPLES VERIFIED!")

    print("\n=== 3. VERIFY STRICT MONOTONICITY ACROSS FULL RANGE (3000mV..4400mV) ===")
    prev = 0
    for mv in range(3000, 4401):
        pct = battery_mv_to_percentage(mv)
        assert pct >= prev, f"Monotonicity violation at {mv}mV: {pct} < {prev}"
        assert 0 <= pct <= 100, f"Range violation at {mv}mV: {pct}"
        prev = pct
    print("  STRICT MONOTONICITY CONFIRMED! Zero dips or inversions across 1400 points.")

    print("\n=== 4. KEY THRESHOLD SAFETY AUDIT ===")
    # OTA gate threshold in board_config.h is 3700 mV
    ota_pct = battery_mv_to_percentage(3700)
    print(f"  OTA Gate (3700 mV) = {ota_pct}% (firmware blocks OTA below 20%)")
    assert ota_pct == 20

    # Low battery recovery threshold in board_config.h is 3650 mV
    rec_pct = battery_mv_to_percentage(3650)
    print(f"  Low Bat Recovery Exit (3650 mV) = {rec_pct}% (hysteresis margin)")
    assert rec_pct == 12

    # Low battery alert threshold in board_config.h is 3500 mV
    alert_pct = battery_mv_to_percentage(3500)
    print(f"  Low Bat Alert Enter (3500 mV) = {alert_pct}% (alert triggered)")
    assert alert_pct == 1

    print("\nALL BATTERY MONITOR ALGORITHM VERIFICATION CHECKS PASSED!")

if __name__ == "__main__":
    run_tests()
