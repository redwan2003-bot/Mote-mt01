#!/usr/bin/env python3
import serial
import time
import sys

def run_touch_tests():
    port = "COM5"
    baud = 115200
    print(f"================================================================")
    print(f"   LIL BEAN TOUCH FEATURES 1-BY-1 VERIFICATION TEST RUNNER     ")
    print(f"================================================================")
    print(f"Connecting to {port} at {baud} baud (DTR=False, RTS=False)...")

    ser = serial.Serial()
    ser.port = port
    ser.baudrate = baud
    ser.timeout = 1.0
    ser.dtr = False
    ser.rts = False

    try:
        ser.open()
    except Exception as e:
        print(f"FAILED to open {port}: {e}")
        sys.exit(1)

    time.sleep(3.0) # Allow boot animation to finish
    ser.reset_input_buffer()
    ser.reset_output_buffer()

    print("\n>>> Sending TEST_TOUCH_ALL command...")
    ser.write(b"TEST_TOUCH_ALL\n")
    ser.flush()

    captured_lines = []
    start_time = time.time()
    collecting = True

    while time.time() - start_time < 12.0 and collecting:
        line = ser.readline()
        if line:
            try:
                decoded = line.decode('utf-8', errors='replace').strip()
                if decoded:
                    captured_lines.append(decoded)
                    print(f"  {decoded}")
                    if "TOUCH_VERIFICATION_SUMMARY:" in decoded:
                        collecting = False
            except Exception:
                pass

    print("\n>>> Querying live device state (GET_STATE)...")
    ser.write(b"GET_STATE\n")
    ser.flush()
    time.sleep(0.3)
    while ser.in_waiting:
        line = ser.readline().decode('utf-8', errors='replace').strip()
        if line:
            print(f"  {line}")

    ser.close()
    print("\n================================================================")
    print("Verification completed.")
    print("================================================================\n")

if __name__ == "__main__":
    run_touch_tests()
