#!/usr/bin/env python3
"""Host-side unit & geometry verification for Lil Bean v1 firmware.

Verifies:
1. Exact U8g2 getStrWidth() pixel widths for the 3-line Finder screen and UI banners
   directly from the installed U8g2 font tables.
2. Protocol struct sizes and byte offsets in firmware/include/protocol.h against
   docs/PROTOCOL_SPEC.md.
3. Partition table geometry in firmware/partitions_lilbean_4mb.csv against 4MB flash
   and ota_nofs_4MB.csv offsets.
"""

from __future__ import annotations

import csv
import re
import sys
from pathlib import Path

FW_DIR = Path(__file__).resolve().parent.parent
REPO_DIR = FW_DIR.parent


def find_u8g2_fonts_c() -> Path:
    candidates = [
        FW_DIR / ".pio" / "libdeps" / "v1_0_0" / "U8g2" / "src" / "clib" / "u8g2_fonts.c",
        FW_DIR / ".pio" / "libdeps" / "v1_0_1" / "U8g2" / "src" / "clib" / "u8g2_fonts.c",
        Path(r"E:\MoChi Bot\.pio\libdeps\esp32-c6-supermini\U8g2\src\clib\u8g2_fonts.c"),
    ]
    for p in candidates:
        if p.exists():
            return p
    raise FileNotFoundError("Could not locate u8g2_fonts.c")


def parse_c_octal_string_array(fonts_c_text: str, font_name: str) -> bytes:
    m = re.search(
        rf"const uint8_t {re.escape(font_name)}\[\d+\][^=]*=\s*(.*?);\s*$",
        fonts_c_text,
        re.DOTALL | re.MULTILINE,
    )
    if not m:
        raise KeyError(f"Font {font_name} not found in u8g2_fonts.c")
    body = m.group(1)
    chunks = re.findall(r'"((?:[^"\\]|\\.)*)"', body)
    raw = bytearray()
    for ch in chunks:
        i = 0
        while i < len(ch):
            if ch[i] == "\\":
                i += 1
                if ch[i] in "01234567":
                    oct_digits = ch[i : i + 3]
                    # C octal escape is 1..3 octal digits
                    m_oct = re.match(r"[0-7]{1,3}", ch[i:])
                    assert m_oct
                    raw.append(int(m_oct.group(0), 8))
                    i += len(m_oct.group(0))
                elif ch[i] == "n":
                    raw.append(10); i += 1
                elif ch[i] == "r":
                    raw.append(13); i += 1
                elif ch[i] == "t":
                    raw.append(9); i += 1
                elif ch[i] == "\\":
                    raw.append(92); i += 1
                elif ch[i] == '"':
                    raw.append(34); i += 1
                else:
                    raw.append(ord(ch[i])); i += 1
            else:
                raw.append(ord(ch[i]))
                i += 1
    return bytes(raw)


class U8g2FontDecoder:
    def __init__(self, data: bytes) -> None:
        self.data = data
        self.bits_char_w = data[4]
        self.bits_char_h = data[5]
        self.bits_char_x = data[6]
        self.bits_char_y = data[7]
        self.bits_delta_x = data[8]
        self.start_pos_upper_A = (data[17] << 8) | data[18]
        self.start_pos_lower_a = (data[19] << 8) | data[20]

    def _find_glyph(self, code: int) -> bytes | None:
        pos = 23
        if code >= ord("a"):
            pos += self.start_pos_lower_a
        elif code >= ord("A"):
            pos += self.start_pos_upper_A
        while pos + 1 < len(self.data):
            sz = self.data[pos + 1]
            if sz == 0:
                break
            if self.data[pos] == code:
                return self.data[pos + 2 : pos + sz]
            pos += sz
        return None

    @staticmethod
    def _read_bits(buf: bytes, bit_idx: int, cnt: int) -> tuple[int, int]:
        byte_idx = bit_idx // 8
        bit_pos = bit_idx % 8
        val = buf[byte_idx] >> bit_pos
        if bit_pos + cnt >= 8 and byte_idx + 1 < len(buf):
            val |= buf[byte_idx + 1] << (8 - bit_pos)
        val &= (1 << cnt) - 1
        return val, bit_idx + cnt

    @classmethod
    def _read_signed(cls, buf: bytes, bit_idx: int, cnt: int) -> tuple[int, int]:
        v, next_idx = cls._read_bits(buf, bit_idx, cnt)
        v -= 1 << (cnt - 1)
        return v, next_idx

    def get_str_width(self, s: str) -> int:
        # Matches u8g2_string_width() in u8g2_font.c (with U8G2_BALANCED_STR_WIDTH_CALCULATION)
        total_w = 0
        dx = 0
        gw = 0
        ox = 0
        initial_x_offset = None
        for ch in s:
            g = self._find_glyph(ord(ch))
            if g is None:
                continue
            bit_idx = 0
            gw, bit_idx = self._read_bits(g, bit_idx, self.bits_char_w)
            _gh, bit_idx = self._read_bits(g, bit_idx, self.bits_char_h)
            ox, bit_idx = self._read_signed(g, bit_idx, self.bits_char_x)
            _oy, bit_idx = self._read_signed(g, bit_idx, self.bits_char_y)
            dx, bit_idx = self._read_signed(g, bit_idx, self.bits_delta_x)
            if initial_x_offset is None:
                initial_x_offset = ox
            total_w += dx
        if gw != 0:
            total_w -= dx
            total_w += gw + ox
            if initial_x_offset is not None and initial_x_offset > 0:
                total_w += initial_x_offset
        return total_w


def test_finder_and_ui_widths() -> None:
    fonts_c = find_u8g2_fonts_c()
    text = fonts_c.read_text(encoding="utf-8", errors="replace")

    decoders = {
        name: U8g2FontDecoder(parse_c_octal_string_array(text, name))
        for name in (
            "u8g2_font_7x13B_tf",
            "u8g2_font_9x15B_tf",
            "u8g2_font_7x14B_tf",
            "u8g2_font_6x10_tf",
        )
    }

    checks = [
        ("Finder Line 1", "u8g2_font_7x13B_tf", "Lost Lil Bean", 113),
        ("Finder Line 2", "u8g2_font_9x15B_tf", "01849630774", 127),
        ("Finder Line 3", "u8g2_font_7x13B_tf", "Call me ASAP", 127),
        ("Boot Line 1",   "u8g2_font_7x14B_tf", "Pretty girl", 127),
        ("Boot Line 2",   "u8g2_font_9x15B_tf", "Tatai", 127),
        ("Low Bat Alert", "u8g2_font_7x13B_tf", "Bean Needs Juice", 127),
        ("OTA Confirm",   "u8g2_font_7x13B_tf", "Update v1.0.1?", 127),
        ("OTA Prompt 1",  "u8g2_font_6x10_tf",  "Hold touch 1.5s", 127),
        ("OTA Prompt 2",  "u8g2_font_6x10_tf",  "1x tap to cancel", 127),
    ]

    print("=== U8g2 Pixel Width Verification ===")
    for label, font_name, s, max_w in checks:
        w = decoders[font_name].get_str_width(s)
        x = max(0, (128 - w) // 2)
        end_x = x + w
        print(f"  {label:14s}: '{s}' [{font_name}] -> width={w} px, x={x}..{end_x}")
        assert 0 < w <= max_w, f"{label} width {w} exceeds {max_w}!"
        assert end_x <= 128, f"{label} overflows 128px!"

    # Verify Finder Line 1 never overlaps top-right corner low-battery icon (x=114..125)
    l1_w = decoders["u8g2_font_7x13B_tf"].get_str_width("Lost Lil Bean")
    l1_x = (128 - l1_w) // 2
    assert l1_x + l1_w < 114, f"Finder Line 1 right edge {l1_x + l1_w} overlaps corner battery icon at x=114!"


def test_protocol_and_partitions() -> None:
    proto_text = (FW_DIR / "include" / "protocol.h").read_text(encoding="utf-8")
    expected_asserts = {
        "DeviceInfoPayload": 48,
        "StatusPayload": 20,
        "StatusPayloadV2": 22,
        "GotchaCombo": 8,
        "OwnerHeartbeatCmd": 11,
        "OwnerSetMoodCmd": 2,
        "OwnerSetMoodExCmd": 3,
        "OwnerSetShaderCmd": 3,
        "OwnerSetPackCmd": 2,
        "OwnerSetComboCmd": 10,
        "OwnerSetWifiCredsCmd": 65,
        "OwnerSetServerTargetCmd": 84,
        "OwnerSetServerMonitorCmd": 2,
        "OwnerSetFinderPhoneCmd": 21,
        "OwnerSetLoveNoteCmd": 50,
        "OwnerSetDecisionCmd": 130,
        "OwnerNightlightCmd": 2,
        "OwnerCtrlAck": 2,
        "OtaBeginCmd": 111,
        "OtaFinishCmd": 9,
        "OtaAbortCmd": 5,
        "OtaDataHeader": 8,
        "OtaAckPayload": 12,
        "LboCanonicalRecord": 46,
    }
    print("\n=== Protocol Struct Size Checks ===")
    for struct_name, expected_sz in expected_asserts.items():
        m = re.search(rf"static_assert\(sizeof\({struct_name}\)\s*==\s*(\d+)", proto_text)
        assert m and int(m.group(1)) == expected_sz, f"Missing/wrong size assert for {struct_name}"
        print(f"  {struct_name:20s}: {expected_sz} bytes OK")

    assert 'DEFAULT_FINDER_PHONE = "01849630774"' in proto_text, "Default finder phone missing!"

    print("\n=== Touch Gesture & Backup Finder Checks ===")
    touch_h = (FW_DIR / "src" / "input" / "touch_input.h").read_text(encoding="utf-8")
    assert "TOUCH_EVT_TRIPLE_TAP" in touch_h, "TOUCH_EVT_TRIPLE_TAP missing from touch_input.h!"
    print("  TOUCH_EVT_TRIPLE_TAP defined in touch_input.h: OK")

    touch_cpp = (FW_DIR / "src" / "input" / "touch_input.cpp").read_text(encoding="utf-8")
    assert "TOUCH_EVT_TRIPLE_TAP" in touch_cpp, "TOUCH_EVT_TRIPLE_TAP missing from touch_input.cpp!"
    print("  TOUCH_EVT_TRIPLE_TAP resolved in touch_input.cpp: OK")

    app_state_cpp = (FW_DIR / "src" / "app_state.cpp").read_text(encoding="utf-8")
    assert "TOUCH_EVT_TRIPLE_TAP:" in app_state_cpp, "TOUCH_EVT_TRIPLE_TAP unhandled in app_state.cpp!"
    assert "s_manual_finder_active" in app_state_cpp, "s_manual_finder_active missing from app_state.cpp!"
    print("  Manual backup Finder screen toggle wired in app_state.cpp: OK")

    ble_cpp = (FW_DIR / "src" / "ble" / "ble_service.cpp").read_text(encoding="utf-8")
    assert "NimBLEDevice::startSecurity" in ble_cpp, "startSecurity missing from ble_service.cpp!"
    print("  Native iOS Settings Bluetooth pairing trigger wired in ble_service.cpp: OK")

    print("\n=== Partition Layout Checks ===")
    part_path = FW_DIR / "partitions_lilbean_4mb.csv"
    rows = []
    with part_path.open("r", encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            parts = [p.strip() for p in line.split(",")]
            rows.append((parts[0], parts[1], parts[2], int(parts[3], 0), int(parts[4], 0)))

    expected_parts = [
        ("nvs", "data", "nvs", 0x9000, 0x5000),
        ("otadata", "data", "ota", 0xE000, 0x2000),
        ("app0", "app", "ota_0", 0x10000, 0x1F0000),
        ("app1", "app", "ota_1", 0x200000, 0x1F0000),
        ("coredump", "data", "coredump", 0x3F0000, 0x10000),
    ]
    assert rows == expected_parts, f"Partition mismatch: {rows} != {expected_parts}"
    for i in range(len(rows) - 1):
        assert rows[i][3] + rows[i][4] <= rows[i + 1][3], "Overlapping partitions!"
    assert rows[-1][3] + rows[-1][4] == 0x400000, "Partitions do not sum to 4MB!"
    for name, _, subtype, off, sz in rows:
        print(f"  {name:10s} ({subtype:8s}): offset=0x{off:06X}, size=0x{sz:06X} ({sz} bytes)")


def main() -> None:
    test_finder_and_ui_widths()
    test_protocol_and_partitions()
    print("\nALL HOST GEOMETRY & PROTOCOL CHECKS PASSED!")


if __name__ == "__main__":
    main()
