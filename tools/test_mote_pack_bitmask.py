#!/usr/bin/env python3
"""Phase 1 Verification Gate: MSB-first bitmask pack/unpack round-trip across pitch_px = 4..12."""
import base64
import math

W, H = 240, 280


def pack_msb_first(grid: list[list[int]], cols: int, rows: int) -> bytes:
    row_bytes = math.ceil(cols / 8)
    buf = bytearray(rows * row_bytes)
    for gy in range(rows):
        for gx in range(cols):
            if grid[gy][gx]:
                buf[gy * row_bytes + (gx >> 3)] |= (0x80 >> (gx & 7))
    return bytes(buf)


def unpack_msb_first(data: bytes, cols: int, rows: int) -> list[list[int]]:
    row_bytes = math.ceil(cols / 8)
    assert len(data) == rows * row_bytes
    out = [[0] * cols for _ in range(rows)]
    for gy in range(rows):
        for gx in range(cols):
            lit = (data[gy * row_bytes + (gx >> 3)] & (0x80 >> (gx & 7))) != 0
            out[gy][gx] = 1 if lit else 0
    return out


def main() -> None:
    for pitch in range(4, 13):
        cols = W // pitch
        rows = H // pitch
        row_bytes = math.ceil(cols / 8)
        # Checkerboard + boundary + 45-deg corner pattern
        grid = [[((gx * 7 + gy * 13) % 3 == 0 or gx == cols - 1 or gy == rows - 1) for gx in range(cols)] for gy in range(rows)]
        grid_int = [[1 if v else 0 for v in r] for r in grid]

        packed = pack_msb_first(grid_int, cols, rows)
        b64 = base64.b64encode(packed).decode("ascii")
        unpacked = unpack_msb_first(base64.b64decode(b64), cols, rows)
        assert unpacked == grid_int, f"Round-trip mismatch at pitch={pitch}"
        print(f"  pitch={pitch:2d}px -> cols={cols:2d}, rows={rows:2d}, row_bytes={row_bytes}, bytes={len(packed):4d}: PASS")
    print("PHASE 1 VERIFICATION GATE PASSED: 100% MSB-first round-trip across pitch 4..12!")


if __name__ == "__main__":
    main()
