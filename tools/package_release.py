import os
import subprocess
import hashlib
import shutil

WORKSPACE = r'e:\lil_bean_keychain'
_USER_PIO_PY = os.path.join(os.environ.get("USERPROFILE", ""), ".platformio", "penv", "Scripts", "python.exe")
PYTHON = _USER_PIO_PY if os.path.exists(_USER_PIO_PY) else r'E:\pio\penv\Scripts\python.exe'
BOOT_APP0 = r'E:\pio\packages\framework-arduinoespressif32\tools\partitions\boot_app0.bin'
KEY_PATH = r'C:\Users\Redwan Ahmmed\.gemini\antigravity\brain\ccc3ba88-4213-426a-895e-5d7d04f98592\scratch\keys\lilbean_test_ota_private.pem'

def run(cmd):
    print("Running:", " ".join(cmd) if isinstance(cmd, list) else cmd)
    res = subprocess.run(cmd, cwd=WORKSPACE, shell=False, check=True)

# 1. Merge standard factory bin
run([
    PYTHON, "-m", "esptool", "--chip", "esp32c3", "merge-bin",
    "-o", os.path.join(WORKSPACE, "dist", "factory", "lilbean_v1.0.0_factory.bin"),
    "--flash_mode", "dio", "--flash_freq", "80m", "--flash_size", "4MB",
    "0x0000", os.path.join(WORKSPACE, "firmware", ".pio", "build", "v1_0_0", "bootloader.bin"),
    "0x8000", os.path.join(WORKSPACE, "firmware", ".pio", "build", "v1_0_0", "partitions.bin"),
    "0xe000", BOOT_APP0,
    "0x10000", os.path.join(WORKSPACE, "firmware", ".pio", "build", "v1_0_0", "firmware.bin")
])

# 2. Merge nodivider factory bin
run([
    PYTHON, "-m", "esptool", "--chip", "esp32c3", "merge-bin",
    "-o", os.path.join(WORKSPACE, "dist", "factory", "lilbean_v1.0.0_nodivider_factory.bin"),
    "--flash_mode", "dio", "--flash_freq", "80m", "--flash_size", "4MB",
    "0x0000", os.path.join(WORKSPACE, "firmware", ".pio", "build", "nodivider", "bootloader.bin"),
    "0x8000", os.path.join(WORKSPACE, "firmware", ".pio", "build", "nodivider", "partitions.bin"),
    "0xe000", BOOT_APP0,
    "0x10000", os.path.join(WORKSPACE, "firmware", ".pio", "build", "nodivider", "firmware.bin")
])

# 3. Copy OTA binaries
shutil.copyfile(
    os.path.join(WORKSPACE, "firmware", ".pio", "build", "v1_0_0", "firmware.bin"),
    os.path.join(WORKSPACE, "dist", "ota", "lilbean_v1.0.0_app.bin")
)
shutil.copyfile(
    os.path.join(WORKSPACE, "firmware", ".pio", "build", "v1_0_1", "firmware.bin"),
    os.path.join(WORKSPACE, "dist", "ota", "lilbean_v1.0.1_app.bin")
)

# 4. Sign OTA bundle
run([
    PYTHON, os.path.join(WORKSPACE, "tools", "ota_bundle", "sign_lbo.py"),
    "--bin", os.path.join(WORKSPACE, "dist", "ota", "lilbean_v1.0.1_app.bin"),
    "--key", KEY_PATH,
    "--hw-id", "0x4C42",
    "--version", "1.0.1",
    "--version-code", "10001",
    "--notes", "Lil Bean v1.0.1 OTA update: Gotcha 20-Expression Engine, Shaders, Combo Sequencer, Haptics, Server Tracker IoT & Universal OLED Video Player",
    "--out", os.path.join(WORKSPACE, "dist", "ota", "lilbean_v1.0.1_signed.lbo")
])

PUB_KEY_PATH = r'C:\Users\Redwan Ahmmed\.gemini\antigravity\brain\ccc3ba88-4213-426a-895e-5d7d04f98592\scratch\keys\lilbean_test_ota_public.pem'

# 5. Verify OTA bundle
run([
    PYTHON, os.path.join(WORKSPACE, "tools", "ota_bundle", "verify_lbo.py"),
    "--lbo", os.path.join(WORKSPACE, "dist", "ota", "lilbean_v1.0.1_signed.lbo"),
    "--pub", PUB_KEY_PATH
])

# 6. Recalculate dist/SHA256SUMS.txt
tracked_files = [
    "android/LilBean-v1.0.0-test-release.apk",
    "factory/lilbean_v1.0.0_factory.bin",
    "factory/lilbean_v1.0.0_nodivider_factory.bin",
    "ota/lilbean_v1.0.0_app.bin",
    "ota/lilbean_v1.0.1_app.bin",
    "ota/lilbean_v1.0.1_signed.lbo"
]

sums_lines = []
for rel in tracked_files:
    p = os.path.join(WORKSPACE, "dist", rel)
    h = hashlib.sha256()
    with open(p, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    sums_lines.append(f"{h.hexdigest()}  {rel.replace(chr(92), '/')}")

with open(os.path.join(WORKSPACE, "dist", "SHA256SUMS.txt"), "w") as f:
    f.write("\n".join(sums_lines) + "\n")

print("Generated dist/SHA256SUMS.txt:")
for l in sums_lines:
    print(" ", l)
