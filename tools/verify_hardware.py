import serial
import time
import sys

def run_hardware_verification():
    port = "COM5"
    baud = 115200
    print(f"Connecting to {port} at {baud} baud...")

    try:
        ser = serial.Serial(port, baud, timeout=0.5)
    except Exception as e:
        print(f"FAILED to open {port}: {e}")
        sys.exit(1)

    time.sleep(1.0)
    ser.reset_input_buffer()
    ser.reset_output_buffer()

    print("\n>>> Triggering DIAG_ALL comprehensive hardware self-test suite...")
    ser.write(b"DIAG_ALL\n")
    ser.flush()

    diag_lines = []
    start_time = time.time()
    collecting = True

    while time.time() - start_time < 8.0 and collecting:
        line = ser.readline()
        if line:
            try:
                decoded = line.decode('utf-8', errors='replace').strip()
                if decoded:
                    diag_lines.append(decoded)
                    print(f"  [DEVICE] {decoded}")
                    if "HARDWARE_VERIFICATION_COMPLETE" in decoded:
                        collecting = False
            except Exception:
                pass

    time.sleep(0.5)

    print("\n>>> Testing Interactive Nightlight Command (TEST_NIGHTLIGHT_ON)...")
    ser.write(b"TEST_NIGHTLIGHT_ON\n")
    ser.flush()
    time.sleep(0.4)
    while ser.in_waiting:
        print(f"  [DEVICE] {ser.readline().decode('utf-8', errors='replace').strip()}")

    print(">>> Testing Interactive Nightlight Command (TEST_NIGHTLIGHT_OFF)...")
    ser.write(b"TEST_NIGHTLIGHT_OFF\n")
    ser.flush()
    time.sleep(0.4)
    while ser.in_waiting:
        print(f"  [DEVICE] {ser.readline().decode('utf-8', errors='replace').strip()}")

    print("\n>>> Testing Synthetic Touch Event Injection (INJECT_TOUCH 2 = Double Tap Heartbeat)...")
    ser.write(b"INJECT_TOUCH 2\n")
    ser.flush()
    time.sleep(0.5)
    while ser.in_waiting:
        print(f"  [DEVICE] {ser.readline().decode('utf-8', errors='replace').strip()}")

    print("\n>>> Testing Synthetic Stealth Panic Squeeze Injection (INJECT_TOUCH 9 = Panic Squeeze)...")
    ser.write(b"INJECT_TOUCH 9\n")
    ser.flush()
    time.sleep(0.5)
    while ser.in_waiting:
        print(f"  [DEVICE] {ser.readline().decode('utf-8', errors='replace').strip()}")

    ser.close()
    print("\n>>> Hardware Diagnostic Run Completed successfully.\n")

if __name__ == "__main__":
    run_hardware_verification()
