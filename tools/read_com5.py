import serial
import time
import sys

port = "COM5"
try:
    ser = serial.Serial(port, 115200, timeout=0.2)
except Exception as e:
    print(f"Error opening {port}: {e}")
    sys.exit(1)

print(f"Listening on {port}...")
start = time.time()
while time.time() - start < 5.0:
    line = ser.readline()
    if line:
        try:
            text = line.decode('utf-8', errors='replace').rstrip()
            if text:
                print(f"[COM5] {text}")
        except Exception:
            pass

ser.close()
