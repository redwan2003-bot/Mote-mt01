import serial.tools.list_ports
import subprocess
import sys

print("=== SCANNING FOR SERIAL COM PORTS ===")
ports = list(serial.tools.list_ports.comports())
if not ports:
    print("NO COM PORTS DETECTED!")
    sys.exit(1)

for p in ports:
    print(f"Port: {p.device}")
    print(f"  Description: {p.description}")
    print(f"  Hardware ID: {p.hwid}")
    print(f"  VID:PID: {p.vid}:{p.pid}")
    print(f"  Manufacturer: {p.manufacturer}")

for p in ports:
    print(f"\nProbing {p.device} with esptool chip_id...")
    cmd = [
        r"E:\pio\penv\Scripts\python.exe",
        "-m", "esptool",
        "--port", p.device,
        "chip_id"
    ]
    res = subprocess.run(cmd, capture_output=True, text=True)
    print("STDOUT:\n", res.stdout)
    if res.stderr:
        print("STDERR:\n", res.stderr)
