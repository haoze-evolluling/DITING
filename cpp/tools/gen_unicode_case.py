#!/usr/bin/env python3
"""Generate the Unicode lower/upper case mapping tables used by cpp/common/unicode.cpp."""

from __future__ import annotations

import unicodedata
from pathlib import Path


def c_string_literal(data: bytes) -> str:
    return "".join("\\x%02x" % byte for byte in data)


CASE_IGNORABLE_PUNCTUATION = {
    0x27, 0x2E, 0x3A, 0xB7, 0x387, 0x55F, 0x5F4, 0x2027, 0xFE13, 0xFE55,
    0xFF1A, 0x2018, 0x2019, 0x2024, 0xFE52, 0xFF07, 0xFF0E,
}


def case_ignorable_ranges() -> list[tuple[int, int]]:
    ranges: list[tuple[int, int]] = []
    start: int | None = None
    previous = 0
    for cp in range(0x110000):
        if 0xD800 <= cp <= 0xDFFF:
            ignorable = False
        else:
            ch = chr(cp)
            ignorable = (
                unicodedata.category(ch) in ("Mn", "Me", "Cf", "Lm", "Sk")
                or cp in CASE_IGNORABLE_PUNCTUATION
            )
        if ignorable:
            if start is None:
                start = cp
            previous = cp
        elif start is not None:
            ranges.append((start, previous))
            start = None
    if start is not None:
        ranges.append((start, previous))
    return ranges


def main() -> None:
    lines = [
        "// Generated from Python unicodedata (Unicode %s); do not edit by hand." % unicodedata.unidata_version,
    ]
    lines.append("struct CaseEntry { char32_t cp; const char* mapped; };")
    for kind in ("lower", "upper"):
        entries = []
        for cp in range(0x110000):
            if 0xD800 <= cp <= 0xDFFF:
                continue
            ch = chr(cp)
            mapped = getattr(ch, kind)()
            if mapped != ch:
                entries.append((cp, mapped))
        name = kind.capitalize()
        lines.append(f"static const CaseEntry k{name}Entries[] = {{")
        for cp, mapped in entries:
            lines.append(f'    {{0x{cp:X}, "{c_string_literal(mapped.encode("utf-8"))}"}},')
        lines.append("};")
        lines.append(
            f"static const size_t k{name}Count = sizeof(k{name}Entries) / sizeof(k{name}Entries[0]);"
        )
    ranges = case_ignorable_ranges()
    lines.append("struct RangeEntry { char32_t first; char32_t last; };")
    lines.append("static const RangeEntry kCaseIgnorableRanges[] = {")
    for first, last in ranges:
        lines.append(f"    {{0x{first:X}, 0x{last:X}}},")
    lines.append("};")
    lines.append(
        "static const size_t kCaseIgnorableCount = "
        "sizeof(kCaseIgnorableRanges) / sizeof(kCaseIgnorableRanges[0]);"
    )
    target = Path(__file__).resolve().parent.parent / "common" / "unicode_case_tables.inc"
    target.write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")
    print(f"wrote {target} ({len(lines)} lines)")


if __name__ == "__main__":
    main()
