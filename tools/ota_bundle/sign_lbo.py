#!/usr/bin/env python3
"""Create and sign a Lil Bean v1 (.lbo) OTA release bundle using ECDSA P-256 + SHA-256.

Requires OpenSSL CLI (no external Python dependencies).
Private key MUST remain outside the repository, firmware, and Android APK.
"""

from __future__ import annotations

import argparse
import datetime
import hashlib
import json
import os
import shutil
import struct
import subprocess
import tempfile
from pathlib import Path

MAGIC = b"LBO1"
HEADER_VERSION = 1


def find_openssl() -> str:
    for candidate in (
        shutil.which("openssl"),
        r"C:\Program Files\Git\usr\bin\openssl.exe",
        r"C:\Program Files\OpenSSL-Win64\bin\openssl.exe",
    ):
        if candidate and Path(candidate).exists():
            return candidate
    raise FileNotFoundError("openssl executable not found on PATH or standard Windows locations")


def der_sig_to_raw_rs(der_bytes: bytes) -> bytes:
    """Convert ASN.1 DER ECDSA signature SEQUENCE { INTEGER r, INTEGER s } -> 64-byte (r||s)."""
    if len(der_bytes) < 8 or der_bytes[0] != 0x30:
        raise ValueError("Invalid DER ECDSA signature header")
    idx = 2
    if der_bytes[1] & 0x80:
        len_bytes = der_bytes[1] & 0x7F
        idx = 2 + len_bytes

    def read_int(pos: int) -> tuple[bytes, int]:
        if der_bytes[pos] != 0x02:
            raise ValueError(f"Expected INTEGER tag at {pos}")
        length = der_bytes[pos + 1]
        val = der_bytes[pos + 2 : pos + 2 + length]
        val = val.lstrip(b"\x00")
        if len(val) > 32:
            raise ValueError(f"ECDSA scalar too large: {len(val)} bytes")
        return val.rjust(32, b"\x00"), pos + 2 + length

    r, idx = read_int(idx)
    s, idx = read_int(idx)
    return r + s


def sign_bundle(
    firmware_bin: Path,
    private_key: Path,
    output_lbo: Path,
    version_str: str,
    version_code: int,
    hw_id: int,
    hw_model: str,
    release_notes: str,
) -> None:
    fw_bytes = firmware_bin.read_bytes()
    if not fw_bytes:
        raise ValueError("Firmware binary is empty")
    if fw_bytes[0] != 0xE9:
        raise ValueError(
            f"Firmware binary does not start with ESP32 image magic 0xE9 (got 0x{fw_bytes[0]:02X}). "
            "Pass app-only firmware.bin, NOT merged factory image!"
        )

    image_size = len(fw_bytes)
    image_sha256 = hashlib.sha256(fw_bytes).digest()

    # Canonical 46-byte signed record
    canonical = MAGIC + struct.pack("<HII", hw_id, version_code, image_size) + image_sha256
    assert len(canonical) == 46

    openssl = find_openssl()
    with tempfile.TemporaryDirectory() as tmpdir:
        tmp = Path(tmpdir)
        rec_path = tmp / "canonical.bin"
        sig_path = tmp / "sig.der"
        rec_path.write_bytes(canonical)
        subprocess.run(
            [openssl, "dgst", "-sha256", "-sign", str(private_key), "-out", str(sig_path), str(rec_path)],
            check=True,
        )
        raw_rs = der_sig_to_raw_rs(sig_path.read_bytes())

    metadata = {
        "version": version_str,
        "versionCode": version_code,
        "hwId": f"0x{hw_id:04X}",
        "hwModel": hw_model,
        "releaseNotes": release_notes,
        "builtAt": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "imageSha256": image_sha256.hex(),
        "imageSize": image_size,
    }
    meta_bytes = json.dumps(metadata, separators=(",", ":"), sort_keys=True).encode("utf-8")

    header = (
        MAGIC
        + struct.pack("<HHII", HEADER_VERSION, hw_id, version_code, image_size)
        + image_sha256
        + raw_rs
        + struct.pack("<I", len(meta_bytes))
    )
    assert len(header) == 116

    output_lbo.parent.mkdir(parents=True, exist_ok=True)
    output_lbo.write_bytes(header + meta_bytes + fw_bytes)
    bundle_sha = hashlib.sha256(output_lbo.read_bytes()).hexdigest()
    print(f"Created signed bundle: {output_lbo}")
    print(f"  Version:      {version_str} (code={version_code})")
    print(f"  HW ID:        0x{hw_id:04X} ({hw_model})")
    print(f"  App Size:     {image_size} bytes")
    print(f"  App SHA-256:  {image_sha256.hex()}")
    print(f"  Sig (r||s):   {raw_rs.hex()}")
    print(f"  Bundle SHA256:{bundle_sha}")


def main() -> None:
    p = argparse.ArgumentParser(description="Sign Lil Bean v1 (.lbo) OTA firmware bundle")
    p.add_argument("--bin", required=True, type=Path, help="Input app-only firmware.bin")
    p.add_argument("--key", required=True, type=Path, help="ECDSA P-256 private key PEM (outside repo)")
    p.add_argument("--out", required=True, type=Path, help="Output .lbo bundle path")
    p.add_argument("--version", required=True, help="Human-readable version string, e.g. 1.0.1")
    p.add_argument("--version-code", required=True, type=int, help="Numeric monotonic version code, e.g. 10001")
    p.add_argument("--hw-id", default="0x4C42", help="16-bit hardware ID (default 0x4C42)")
    p.add_argument("--hw-model", default="ESP32C3-ST7789", help="Hardware model string")
    p.add_argument("--notes", default="Signed Lil Bean OTA release", help="Release notes")
    args = p.parse_args()

    hw_id = int(args.hw_id, 0)
    sign_bundle(
        firmware_bin=args.bin,
        private_key=args.key,
        output_lbo=args.out,
        version_str=args.version,
        version_code=args.version_code,
        hw_id=hw_id,
        hw_model=args.hw_model,
        release_notes=args.notes,
    )


if __name__ == "__main__":
    main()
