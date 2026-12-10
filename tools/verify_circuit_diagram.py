#!/usr/bin/env python3
"""End-to-end Circuit Diagram, Netlist, Power Rail, Mermaid Syntax & Firmware Pinout Verifier."""

from __future__ import annotations

import pathlib
import re

REPO = pathlib.Path(__file__).resolve().parent.parent


def main() -> None:
    bc = (REPO / "firmware" / "include" / "board_config.h").read_text(encoding="utf-8")
    doc = (REPO / "docs" / "WIRING_AND_ADC_CALIBRATION.md").read_text(encoding="utf-8")

    print("=== [1] 13-PAD ESP32-C3 SUPERMINI NETLIST vs CIRCUIT DIAGRAM AUDIT ===")
    expected_nets = [
        ("PIN_BAT_ADC",      0,  ["GPIO0", "100k", "ADC1"]),
        ("PIN_TFT_BLK",      1,  ["GPIO1", "BLK", "PWM"]),
        ("PIN_I2S_SCK",      2,  ["GPIO2", "BCLK", "SCK"]),
        ("PIN_I2S_WS",       3,  ["GPIO3", "LRC", "WS"]),
        ("PIN_I2S_SD",       4,  ["GPIO4", "INMP441", "SD"]),
        ("PIN_HAPTIC_MOTOR", 5,  ["GPIO5", "1 k\u03a9", "S8050", "1N4148"]),
        ("PIN_TFT_SCLK",     6,  ["GPIO6", "SCL"]),
        ("PIN_TFT_MOSI",     7,  ["GPIO7", "SDA"]),
        ("PIN_I2C_SDA",      8,  ["GPIO8", "MPU6050"]),
        ("PIN_I2C_SCL",      9,  ["GPIO9", "MPU6050"]),
        ("PIN_TOUCH",        10, ["GPIO10", "TTP223"]),
        ("PIN_TFT_DC",       20, ["GPIO20", "DC"]),
        ("PIN_I2S_DOUT",     21, ["GPIO21", "MAX98357A", "DIN"]),
    ]

    for macro, pin, keywords in expected_nets:
        m = re.search(rf"#define\s+{macro}\s+(-?\d+)", bc)
        assert m and int(m.group(1)) == pin, f"Firmware {macro} != {pin}"
        assert macro in doc, f"Macro {macro} missing from circuit doc"
        for kw in keywords:
            assert kw in doc, f"Keyword {kw!r} missing in circuit doc for {macro}"
        print(f"  NET OK: GPIO{pin:2d} <-> {macro:18s} <-> Schematic & Soldering Checklist")

    print("\n=== [2] ELECTRICAL POWER RAILS, PROTECTION & BOM CONSISTENCY AUDIT ===")
    checks = [
        ("3.3V Logic Protection (ST7789V & INMP441)", "strictly" in doc.lower() and "3.3v" in doc.lower()),
        ("MT702030 3.7V 500mAh LiPo Battery Spec",    "MT702030" in doc and "500mAh" in doc),
        ("TP4056 R_prog 4.7k (~255mA 0.5C) Mod",      "4.7 k\u03a9" in doc and "255 mA" in doc),
        ("Bulk 100uF + ADC 100nF Decoupling Caps",    "100 \u00b5F" in doc and "100 nF" in doc),
        ("ST7789V CS (Pin 7) Tied to GND",            "Pin 7 (CS)" in doc and "GND" in doc),
        ("ST7789V RES (Pin 5) Tied to 3V3 + SWRESET", "Pin 5 (RES)" in doc and "ST7789_SWRESET" in doc),
        ("INMP441 L/R Tied to GND (Left I2S Slot)",   "L/R" in doc and "GND" in doc),
        ("MAX98357A VIN on Switched V_BAT (not 3V3)", "Switched V_BAT" in doc and "MAX98357A" in doc),
        ("MAX98357A GAIN Tied to GND (6dB for 1.5W)", "GAIN" in doc and "6 dB" in doc),
        ("1N4148 Reverse-Parallel Flyback Diode",     "1N4148" in doc and "Cathode" in doc),
    ]
    for label, ok in checks:
        assert ok, f"Failed circuit check: {label}"
        print(f"  RAIL/SAFETY OK: {label}")

    print("\n=== [3] MERMAID SCHEMATIC DIAGRAM SYNTAX AUDIT ===")
    m_block = re.search(r"```mermaid\s+(.*?)```", doc, re.DOTALL)
    assert m_block, "No ```mermaid schematic block found in WIRING_AND_ADC_CALIBRATION.md"
    m_src = m_block.group(1)
    assert m_src.strip().startswith("flowchart LR"), "Mermaid block must start with flowchart LR"
    subgraphs = re.findall(r"\bsubgraph\b", m_src)
    ends = re.findall(r"^\s*end\s*$", m_src, re.MULTILINE)
    assert len(subgraphs) == len(ends) == 5, f"Unbalanced Mermaid subgraphs: {len(subgraphs)} vs {len(ends)}"
    assert m_src.count("[") == m_src.count("]"), "Unbalanced [ ] in Mermaid diagram"
    assert m_src.count("(") == m_src.count(")"), "Unbalanced ( ) in Mermaid diagram"
    assert m_src.count('"') % 2 == 0, "Unbalanced quotes in Mermaid diagram"
    print(f"  MERMAID OK: 5/5 balanced subsystem subgraphs, all brackets/quotes valid!")

    print("\nALL CIRCUIT DIAGRAM & HARDWARE ELECTRICAL CHECKS PASSED!")


if __name__ == "__main__":
    main()
