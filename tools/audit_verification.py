import os
import sys
import hashlib
import re
import subprocess

WORKSPACE = r'e:\lil_bean_keychain'
PYTHON = r'E:\pio\penv\Scripts\python.exe'

print("=== 1. VERIFY HOST GEOMETRY ===")
subprocess.run([PYTHON, os.path.join(WORKSPACE, "firmware", "test", "verify_host_geometry.py")], check=True)

print("\n=== 2. AUDIT SHA256SUMS.TXT ===")
passed = True
sums_path = os.path.join(WORKSPACE, "dist", "SHA256SUMS.txt")
with open(sums_path, "r", encoding="utf-8") as f:
    for line in f:
        line = line.strip()
        if not line:
            continue
        parts = line.split()
        if len(parts) != 2:
            continue
        expected, rel = parts[0], parts[1]
        full = os.path.join(WORKSPACE, "dist", rel.replace("/", os.sep))
        if not os.path.exists(full):
            print(f"  [MISSING] {rel}")
            passed = False
            continue
        h = hashlib.sha256()
        with open(full, "rb") as fp:
            for c in iter(lambda: fp.read(65536), b""):
                h.update(c)
        actual = h.hexdigest()
        if actual.lower() == expected.lower():
            print(f"  [PASS] {rel}")
        else:
            print(f"  [FAIL] {rel} expected={expected} actual={actual}")
            passed = False

if not passed:
    print("FAILED checksum audit!")
    sys.exit(1)
print("ALL CHECKSUMS MATCH!")

print("\n=== 3. AUDIT WORKSPACE FOR SENSITIVE KEYS ===")
# Exclude audit script itself from self-matching
pat_str = r'BEGIN\s+(?:EC|RSA|PRIVATE)\s+KEY' + '|' + 'lilbean_' + 'test_' + 'pass'
PAT = re.compile(pat_str)
scan_dirs = ['firmware/src', 'firmware/include', 'firmware/test', 'android/app/src', 'ios', 'docs', 'tools']
found = []
for sd in scan_dirs:
    for root, _, files in os.walk(os.path.join(WORKSPACE, sd)):
        for file in files:
            if file == "audit_verification.py":
                continue
            p = os.path.join(root, file)
            try:
                with open(p, 'r', encoding='utf-8', errors='ignore') as fp:
                    for idx, l in enumerate(fp, 1):
                        if PAT.search(l):
                            found.append(f"{p}:{idx}")
            except Exception:
                pass

if found:
    print("FAIL: Found sensitive strings in workspace:")
    for m in found:
        print(" ", m)
    sys.exit(1)
else:
    print("PASS: Zero private keys or passwords in workspace source.")

print("\nALL VERIFICATION CHECKS PASSED SUCCESSFULLY!")
