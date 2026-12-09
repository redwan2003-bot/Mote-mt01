#!/usr/bin/env python3
"""Verify a Lil Bean v1 (.lbo) signed OTA bundle against an ECDSA P-256 public key PEM."""

from __future__ import annotations

import argparse
import hashlib
import json
import shutil
import struct
import subprocess
import sys
import tempfile
from pathlib import Path

MAGIC = b"LBO1"


def find_openssl() -> str:
    for candidate in (
        shutil.which("openssl"),
        r"C:\Program Files\Git\usr\bin\openssl.exe",
        r"C:\Program Files\OpenSSL-Win64\bin\openssl.exe",
    ):
        if candidate and Path(candidate).exists():
            return candidate
    raise FileNotFoundError("openssl executable not found")


def raw_rs_to_der_sig(raw_rs: bytes) -> bytes:
    if len(raw_rs) != 64:
        raise ValueError("Expected 64-byte raw (r||s)")

    def encode_int(b: bytes) -> bytes:
        b = b.lstrip(b"\x00") or b"\x00"
        if b[0] & 0x80:
            b = b"\x00" + b
        return b"\x02" + bytes([len(b)]) + b

    r_enc = encode_int(raw_rs[:32])
    s_enc = encode_int(raw_rs[32:])
    seq = r_enc + s_enc
    return b"\x30" + bytes([len(seq)]) + seq


def verify_bundle(lbo_path: Path, public_key_pem: Path) -> bool:
    data = lbo_path.read_bytes()
    if len(data) < 116:
        print("FAIL: File shorter than 116-byte LBO1 header", file=sys.stderr)
        return False

    if data[:4] != MAGIC:
        print(f"FAIL: Bad magic {data[:4]!r}", file=sys.stderr)
        return False

    header_ver, hw_id, fw_ver_code, image_size = struct.unpack("<HHII", data[4:16])
    if header_ver != 1:
        print(f"FAIL: Unsupported header_version {header_ver}", file=sys.stderr)
        return False

    expected_sha256 = data[16:48]
    raw_rs = data[48:112]
    (meta_len,) = struct.unpack("<I", data[112:116])
    if len(data) != 116 + meta_len + image_size:
        print(
            f"FAIL: Length mismatch: file={len(data)}, expected={116 + meta_len + image_size}",
            file=sys.stderr,
        )
        return False

    meta_json = json.loads(data[116 : 116 + meta_len].decode("utf-8"))
    fw_bytes = data[116 + meta_len :]
    actual_sha256 = hashlib.sha256(fw_bytes).digest()
    if actual_sha256 != expected_sha256:
        print("FAIL: Firmware payload SHA-256 mismatch!", file=sys.stderr)
        return False

    canonical = MAGIC + struct.pack("<HII", hw_id, fw_ver_code, image_size) + expected_sha256
    der_sig = raw_rs_to_der_sig(raw_rs)
    openssl = find_openssl()
    with tempfile.TemporaryDirectory() as tmpdir:
        tmp = Path(tmpdir)
        rec_path = tmp / "canonical.bin"
        sig_path = tmp / "sig.der"
        rec_path.write_bytes(canonical)
        sig_path.write_bytes(der_sig)
        res = subprocess.run(
            [
                openssl,
                "dgst",
                "-sha256",
                "-verify",
                str(public_key_pem),
                "-signature",
                str(sig_path),
                str(rec_path),
            ],
            capture_output=True,
            text=True,
        )
        if res.returncode != 0:
            print(f"FAIL: ECDSA signature verification failed: {res.stderr.strip()}", file=sys.stderr)
            return False

    print(f"PASS: Verified {lbo_path.name}")
    print(f"  hw_id=0x{hw_id:04X}, fw_version_code={fw_ver_code}, version={meta_json.get('version')}")
    print(f"  image_size={image_size}, sha256={actual_sha256.hex()}")
    return True


def main() -> None:
    p = argparse.ArgumentParser(description="Verify Lil Bean v1 (.lbo) OTA bundle")
    p.add_argument("--lbo", required=True, type=Path)
    p.add_argument("--pub", required=True, type=Path)
    args = p.parse_args()
    sys.exit(0 if verify_bundle(args.lbo, args.pub) else 1)


if __name__ == "__main__":
    main()
