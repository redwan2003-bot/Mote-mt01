import os
import sys
import time
import subprocess
import serial

PORT = "COM5"
FACTORY_BIN = r"e:\lil_bean_keychain\dist\factory\lilbean_v1.0.0_factory.bin"
PYTHON = r"E:\pio\penv\Scripts\python.exe"

print(f"=== FLASHING ESP32-C3 SUPERMINI ON {PORT} ===")
flash_cmd = [
    PYTHON, "-m", "esptool",
    "--chip", "esp32c3",
    "--port", PORT,
    "--baud", "460800",
    "write-flash",
    "--flash-mode", "dio",
    "--flash-freq", "80m",
    "--flash-size", "4MB",
    "0x0", FACTORY_BIN
]

print("Command:", " ".join(flash_cmd))
res = subprocess.run(flash_cmd, capture_output=True, text=True)
print("\n--- ESPTOOL OUTPUT ---")
print(res.stdout)
if res.stderr:
    print("STDERR:\n", res.stderr)

if res.returncode != 0:
    print(f"FLASH FAILED with returncode {res.returncode}")
    sys.exit(1)

print("FLASH SUCCESSFUL! Now monitoring serial boot output...")
time.sleep(1.0)

# Connect to serial port to read bootloader & setup output
try:
    ser = serial.Serial(PORT, 115200, timeout=0.5)
    # Hardware reset toggle
    ser.dtr = False
    ser.rts = True
    time.sleep(0.1)
    ser.dtr = True
    ser.rts = False
    time.sleep(0.1)
    ser.dtr = False
    ser.rts = False

    boot_logs = []
    start_time = time.time()
    while time.time() - start_time < 6.0:
        line = ser.readline()
        if line:
            text = line.decode('utf-8', errors='replace').rstrip()
            if text:
                print(f"[ESP32] {text}")
                boot_logs.append(text)
    ser.close()
    print("\n=== SERIAL CAPTURE COMPLETE ===")
    print(f"Captured {len(boot_logs)} lines of serial output.")
except Exception as e:
    print("Serial monitor error:", e)
