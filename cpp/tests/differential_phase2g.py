#!/usr/bin/env python3
"""Differential harness for diting-probe-core (phase 2g).

Build the Rust reference cdylib from the pre-migration workspace:

    cargo build -p diting-probe-core

The C++ host library is built with:

    cmake --build cpp/build-host

Both libraries expose the ten ProbeNative JNI methods.  Each library runs in
its own JVM so the identically named JNI exports never collide.
"""

from __future__ import annotations

import base64
import random
import struct
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RUST_DIR = ROOT / "rust" / "target" / "debug"
CPP_DIR = ROOT / "cpp" / "build-host"
JAVA_DIR = ROOT / "cpp" / "tests" / "phase2g_diff"
FIXTURE_DIR = ROOT / "cpp" / "tests" / "fixtures"


def find_library(directory: Path, name: str, rust: bool) -> Path | None:
    if rust:
        candidates = [
            directory / f"{name}.dll",
            directory / f"lib{name}.so",
            directory / f"lib{name}.dylib",
        ]
    else:
        candidates = [
            directory / f"{name}.dll",
            directory / f"{name}.so",
            directory / f"lib{name}.so",
            directory / f"{name}.dylib",
            directory / f"lib{name}.dylib",
        ]
    return next((path for path in candidates if path.exists()), None)


def str_token(value: str | None) -> str:
    if value is None:
        return "null"
    return value.encode("utf-16-be", "surrogatepass").hex()


def bytes_token(value: bytes | None) -> str:
    if value is None:
        return "null"
    return base64.b64encode(value).decode("ascii")


def u16(value: int) -> bytes:
    return struct.pack(">H", value & 0xFFFF)


def u32(value: int) -> bytes:
    return struct.pack(">I", value & 0xFFFFFFFF)


def pack_raw_string(raw: bytes) -> bytes:
    return u32(len(raw)) + raw


def pack_string(value: str) -> bytes:
    return pack_raw_string(value.encode("utf-8"))


def pack_query(query_id: int, flag: int, domain: str | bytes) -> bytes:
    raw = domain if isinstance(domain, bytes) else domain.encode("utf-8")
    return u16(query_id) + bytes([flag & 0xFF]) + pack_raw_string(raw)


def pack_reply(flag: int, wire: bytes) -> bytes:
    return bytes([flag & 0xFF]) + u32(len(wire)) + wire


def pack_hop(resolved: str, text: str) -> bytes:
    return pack_string(resolved) + pack_string(text)


def pack_samples_bits(bits: list[int]) -> bytes:
    body = b"".join((value & 0xFFFFFFFFFFFFFFFF).to_bytes(8, "big") for value in bits)
    return u32(len(bits)) + body


def unescape_field(field: str) -> str:
    out: list[str] = []
    index = 0
    while index < len(field):
        char = field[index]
        if char != "\\":
            out.append(char)
            index += 1
            continue
        index += 1
        if index >= len(field):
            out.append("\\")
            break
        nxt = field[index]
        index += 1
        mapping = {"n": "\n", "r": "\r", "t": "\t", "\\": "\\"}
        out.append(mapping.get(nxt, "\\" + nxt))
    return "".join(out)


def fixture_rows(name: str) -> list[list[str]]:
    rows: list[list[str]] = []
    for line in (FIXTURE_DIR / name).read_text(encoding="utf-8").splitlines():
        if not line or line.startswith("#"):
            continue
        rows.append([unescape_field(field) for field in line.split("\t")])
    return rows


def dns_name(labels: list[bytes]) -> bytes:
    out = bytearray()
    for label in labels:
        out.append(len(label))
        out.extend(label)
    out.append(0)
    return bytes(out)


def dns_header(flags: int = 0x8180, qd: int = 0, an: int = 0, ns: int = 0, ar: int = 0) -> bytes:
    return b"\x12\x34" + struct.pack(">HHHHH", flags, qd, an, ns, ar)


def dns_question(name: bytes, qtype: int = 1, qclass: int = 1) -> bytes:
    return name + u16(qtype) + u16(qclass)


def dns_answer(name: bytes, rrtype: int, rclass: int, ttl: int, rdata: bytes) -> bytes:
    return name + u16(rrtype) + u16(rclass) + u32(ttl) + u16(len(rdata)) + rdata


def dns_pointer(offset: int) -> bytes:
    return bytes([0xC0 | ((offset >> 8) & 0x3F), offset & 0xFF])


def build_cases() -> list[tuple[str, str, list[str]]]:
    cases: list[tuple[str, str, list[str]]] = []

    def add(label: str, method: str, *tokens: str) -> None:
        cases.append((f"{method}-{len(cases)}-{label}", method, list(tokens)))

    def add_str(label: str, method: str, first: str | None, second: str | None = None) -> None:
        tokens = [str_token(first)]
        if second is not None or method == "dohEndpoint":
            tokens.append(str_token(second))
        add(label, method, *tokens)

    def add_bytes(label: str, method: str, payload: bytes | None) -> None:
        add(label, method, bytes_token(payload))

    rng = random.Random(0x2A2B)
    nul = chr(0)
    uni_ws = "".join(chr(c) for c in (0x85, 0xA0, 0x1680, 0x2000, 0x200A, 0x2028, 0x2029, 0x202F, 0x205F, 0x3000))
    ascii_ws = " \t\n\r\x0b\x0c"

    host_values: list[str | None] = [
        None, "", " ", "   \t\n", "dns.google", "dns.google:53", "dns.google:port",
        "dns.google:053", "dns.google:0", "dns.google:", ":53", ":0", ":", "::",
        "::1", "[::1]", "[::1]:53", "[::1", "[]", "[", "]", "[[::1]]", "user@host",
        "user:pw@host:53", "http://user@host/path", "https://host?x#y", "host/path?x#y",
        "http://host:80/", "HTTP://host", "host#frag", "host?q", "host@", "@host",
        "a@b@c", "1.2.3.4", "010.0.0.1", "255.255.255.255", "256.0.0.1",
        "0000.0.0.0", "1.2.3.", ".1.2.3", "1..2.3", "1.2.3.4.5", "::ffff:1.2.3.4",
        "2001:db8::1", "2001:db8::zz", "1:2", "1:2:3", "dns.google:53 ", " dns.google :53",
        uni_ws[0] + "dns.google" + uni_ws[0], uni_ws[9] + "dns.google" + uni_ws[9],
        chr(0x200B) + "dns.google", "a" + nul + "b", chr(0x4E2D) + chr(0x6587),
        chr(0xDC) + "nicode", chr(0xD800), chr(0xDC00), "a" + chr(0xD800) + "b",
        chr(0xD83D) + chr(0xDE00), "https://" + chr(0x4E2D) + "@[2001:db8::1]:443/x",
        "  https://user:pw@dns.google:8443/dns-query?x=1#f  ", "httpfoo", "http://",
        "://host", "a/b/c", "a?b#c", "a#b?c", "host:12a", "host:000", "host:+1",
        "host:-1", "host: 1", "[::1]x", "[::1]:53x", "a" + chr(0x3000) + "b",
    ]
    for value in host_values:
        add_str("sanitize", "sanitizeHost", value)
        add_str("literal", "isIpLiteral", value)
        add_str("line", "traceResponseLine", value)
    for row in fixture_rows("host.tsv"):
        add_str("fixture-sanitize", "sanitizeHost", row[0])
        add_str("fixture-literal", "isIpLiteral", row[0])

    line_values: list[str | None] = [
        None, "", "time=", "x time=1", "time= ", "Time=", "From ", "From", "From  ",
        "From\t", "from ", " From ", "abc\nFrom x", "time=12.3 ms",
        "From 1.2.3.4 icmp_seq=1", "xFrom ", "a" + nul + "time=", chr(0x4E2D) + " time=",
        chr(0xD800) + "time=", "From" + chr(0xD800) + " ",
    ]
    for value in line_values:
        add_str("response", "traceResponseLine", value)

    urls: list[str | None] = [
        None, "", " ", "\t\n", uni_ws[9], uni_ws[1], "https://x", "  x  ",
        "a" + nul + "b", chr(0xD800), "https://dns.google/dns-query", uni_ws[5],
    ]
    hosts: list[str | None] = [
        None, "", "dns.google", "http", "httpfoo", "https://cloudflare-dns.com/dns-query",
        "HTTP://x", "1.1.1.1", chr(0x4E2D) + chr(0x6587), "a" + nul + "b", chr(0xD800),
        " dns.google ",
    ]
    for url in urls:
        for host in hosts:
            add_str("doh", "dohEndpoint", url, host)

    alphabet = list("abcXYZ019 .:,-_/\\\"'" + ascii_ws + "@?#[]%" + uni_ws +
                    chr(0x4E2D) + chr(0x6587) + chr(0xDC) + chr(0x130) + chr(0x3A3) +
                    chr(0x212A) + chr(0xD800) + chr(0xDC00))
    for _ in range(260):
        value = "".join(rng.choice(alphabet) for _ in range(rng.randint(0, 24)))
        add_str("fuzz-sanitize", "sanitizeHost", value)
        add_str("fuzz-literal", "isIpLiteral", value)
        add_str("fuzz-line", "traceResponseLine", value)
    for _ in range(120):
        url = "".join(rng.choice(alphabet) for _ in range(rng.randint(0, 16)))
        host = "".join(rng.choice(alphabet) for _ in range(rng.randint(0, 16)))
        add_str("fuzz-doh", "dohEndpoint", url, host)

    malformed: list[bytes | None] = [
        None, b"", bytes([0]), bytes([0, 1]), bytes([0, 0, 0]), bytes(4), u32(1),
        bytes([255]) * 8, u32(2) + bytes(5),
    ]
    for length in range(0, 24):
        malformed.append(bytes(rng.randrange(256) for _ in range(length)))
    malformed.extend([
        pack_raw_string(bytes([255, 254])),
        pack_raw_string(b"a" + bytes([0]) + b"b"),
        pack_raw_string(b"") + bytes([0]),
        u32(0xFFFFFFFF) + b"x",
        u32(0x7FFFFFFF) + b"x" * 8,
        u16(1) + bytes([0]) + u32(10) + b"short",
        u16(1) + bytes([0]) + u32(2) + b"ab" + b"trailing",
    ])
    for method in (
        "buildDnsQuery", "dnsResponseSucceeded", "parseDnsServerReply",
        "pingSummary", "latencyStats", "traceHop",
    ):
        for payload in malformed:
            add_bytes("malformed", method, payload)

    query_domains: list[str | bytes] = [
        "", ".", "..", "...", "a", "a.", ".a", ".a.", "a.b", "a..b", "a.b.",
        "example.com", "EXAMPLE.COM", "a" * 63, "a" * 64, "a" * 63 + ".b",
        ("a" * 63 + ".") * 3, ("a" * 63 + ".") * 4, chr(0xFC) + ".com",
        chr(0x4E2D) + chr(0x6587) + ".com", chr(0x1F600) + ".com",
        "a" + nul + "b.com", " a.com", "a b.com", chr(0x3000) + ".com",
        bytes([255]) + b".com", b"a" + bytes([0xC3]) + b".com", "a" * 200,
        ".".join(["ab"] * 40),
    ]
    for domain in query_domains:
        for flag in (0, 1, 2, 255):
            add_bytes(f"domain-{flag}", "buildDnsQuery", pack_query(0xABCD, flag, domain))
    for query_id in (0, 1, 0x1234, 0xFFFF):
        for flag in (0, 1):
            add_bytes("id", "buildDnsQuery", pack_query(query_id, flag, "example.com"))
    for _ in range(220):
        query_id = rng.randrange(65536)
        flag = rng.choice([0, 1, 0, 1, 2, 255])
        length = rng.randint(0, 70)
        domain = "".join(rng.choice("abcXYZ019.-_ " + chr(0xFC) + chr(0x4E2D) + nul)
                         for _ in range(length))
        add_bytes("fuzz", "buildDnsQuery", pack_query(query_id, flag, domain))

    for flags in (0x8180, 0x0100, 0x8182, 0x8183, 0x818F, 0x0000, 0x7F80, 0xFF80, 0xFFFF):
        for rcode in (0, 1, 2, 3, 5, 15):
            header = dns_header(flags=flags, qd=1, an=1)
            header = header[:3] + bytes([(flags & 0xF0) | rcode]) + header[4:]
            wire = header + dns_question(dns_name([b"example", b"com"])) + dns_answer(
                dns_pointer(12), 1, 1, 300, bytes([1, 2, 3, 4]))
            add_bytes("header", "dnsResponseSucceeded", wire)
    for length in range(0, 20):
        add_bytes("short", "dnsResponseSucceeded",
                  bytes(rng.randrange(256) for _ in range(length)))
    for _ in range(160):
        length = rng.randint(0, 50)
        add_bytes("fuzz", "dnsResponseSucceeded",
                  bytes(rng.randrange(256) for _ in range(length)))

    for row in fixture_rows("dns_reply.tsv"):
        wire = bytes.fromhex(row[1])
        add_bytes("fixture-v4", "parseDnsServerReply", pack_reply(1, wire))
        add_bytes("fixture-v6", "parseDnsServerReply", pack_reply(0, wire))
    sample_wire = dns_header(0x8180, 1, 1) + dns_question(dns_name([b"a", b"b"])) + dns_answer(
        dns_pointer(12), 1, 1, 1, bytes([1, 2, 3, 4]))
    for flag in (0, 1, 2, 255):
        add_bytes("flag", "parseDnsServerReply", pack_reply(flag, sample_wire))
        add_bytes("bad-length", "parseDnsServerReply",
                  bytes([flag]) + u32(len(sample_wire) + 1) + sample_wire)
        add_bytes("short-length", "parseDnsServerReply",
                  bytes([flag]) + u32(max(0, len(sample_wire) - 1)) + sample_wire)
        add_bytes("trailing", "parseDnsServerReply",
                  pack_reply(flag, sample_wire) + bytes([0]))

    qname = dns_name([b"example", b"com"])
    question = dns_question(qname)
    base_wire = dns_header(0x8180, 1, 1) + question + dns_answer(
        dns_pointer(12), 1, 1, 300, bytes([1, 2, 3, 4]))
    structured: list[bytes] = [
        base_wire,
        dns_header(0x8180, 0, 0),
        dns_header(0x8180, 0, 0) + bytes([0]),
        dns_header(0x8180, 1, 0) + question,
        dns_header(0x8180, 1, 1) + question + dns_answer(dns_name([]), 1, 1, 1, b""),
        dns_header(0x8180, 1, 2) + question + dns_answer(
            dns_pointer(12), 1, 1, 1, bytes([1, 2, 3, 4])),
        dns_header(0x8180, 1, 1) + question + dns_answer(dns_pointer(12), 28, 1, 60, bytes(16)),
        dns_header(0x8180, 1, 1) + question + dns_answer(
            dns_pointer(12), 5, 1, 60, dns_pointer(12)),
        dns_header(0x8180, 1, 1) + question + dns_answer(
            dns_pointer(12), 1, 3, 60, bytes([5, 6, 7, 8])),
        dns_header(0x8180, 1, 1) + question + dns_answer(
            dns_pointer(12), 1, 1, 60, bytes([1, 2, 3])),
        dns_header(0x8180, 1, 1) + question + dns_answer(
            dns_pointer(12), 1, 1, 60, bytes(5)),
        dns_header(0x8180, 1, 1) + question + dns_answer(
            dns_pointer(12), 1, 1, 60, bytes([1, 2, 3, 4])) + b"extra",
        dns_header(0x8180, 1, 0) + question + bytes([0]),
        dns_header(0x8180, 1, 0) + bytes([0x40, 0]),
        dns_header(0x8180, 1, 0) + bytes([0x80, 0]),
        dns_header(0x8180, 1, 0) + bytes([0xC0]),
        dns_header(0x8180, 1, 0) + bytes([0xC0, 0x0C]),
        dns_header(0x8180, 1, 0) + dns_name([b"a" * 63]),
        dns_header(0x8180, 1, 0) + bytes([63]) + b"a" * 63 + bytes([63]) + b"b" * 63 +
        bytes([63]) + b"c" * 63 + bytes([63]) + b"d" * 63 + bytes([0]),
        dns_header(0x8180, 1, 0) + bytes([63]) + b"a" * 63 + bytes([63]) + b"b" * 63 +
        bytes([63]) + b"c" * 63 + bytes([62]) + b"d" * 62 + bytes([0]),
        dns_header(0x8180, 1, 0) + bytes([1, 97, 0]),
        dns_header(0x8180, 1, 0) + bytes([63]) + b"a" * 63 + bytes([0]),
        dns_header(0x8180, 1, 0) + bytes([63]) + b"a" * 62,
        dns_header(0x8180, 1, 0) + bytes([63]) + b"a" * 63,
        dns_header(0x8180, 1, 0) + bytes([0xC0, 0x0E, 0, 0]),
        dns_header(0x8180, 1, 0) + bytes([0xC0, 0xFF]),
    ]
    loop_wire = bytearray(dns_header(0x8180, 1, 0) + dns_question(dns_name([b"a"])) + bytes([0]))
    loop_offset = len(loop_wire) - 1
    loop_wire.extend(dns_pointer(loop_offset))
    structured.append(bytes(loop_wire))
    chain = bytearray(dns_header(0x8180, 1, 0) + dns_question(dns_name([b"a"])))
    for _ in range(8):
        chain.extend(dns_pointer(len(chain) - 2))
    structured.append(bytes(chain))
    for wire in structured:
        for flag in (0, 1):
            add_bytes("structured", "parseDnsServerReply", pack_reply(flag, wire))

    def mutate(data: bytes) -> bytes:
        out = bytearray(data)
        for _ in range(rng.randint(1, 4)):
            op = rng.randrange(4)
            if op == 0 and out:
                out[rng.randrange(len(out))] ^= 1 << rng.randrange(8)
            elif op == 1 and out:
                del out[rng.randrange(len(out)):]
            elif op == 2:
                out.insert(rng.randrange(len(out) + 1), rng.randrange(256))
            elif out:
                out[rng.randrange(len(out))] = rng.randrange(256)
        return bytes(out)

    for _ in range(500):
        wire = bytes(rng.randrange(256) for _ in range(rng.randint(0, 64)))
        add_bytes("fuzz-wire", "parseDnsServerReply", pack_reply(rng.choice([0, 1]), wire))
    for _ in range(500):
        base = rng.choice(structured + [base_wire])
        add_bytes("mutate-wire", "parseDnsServerReply",
                  pack_reply(rng.choice([0, 1]), mutate(base)))

    for row in fixture_rows("latency.tsv"):
        bits = [int(token, 16) for token in row[0].split(",") if token]
        add_bytes("fixture", "latencyStats", pack_samples_bits(bits))
    curated_bits: list[list[int]] = [
        [], [0x0000000000000000], [0x8000000000000000], [0x3FF0000000000000],
        [0x3FE0000000000000], [0x3FF8000000000000], [0x4004000000000000],
        [0xBFE0000000000000], [0xBFF8000000000000], [0xC004000000000000],
        [0x3FC999999999999A], [0x3FF0000000000000, 0x4000000000000000],
        [0x4024000000000000, 0x4034000000000000, 0x403E000000000000],
        [0x7FF0000000000000], [0xFFF0000000000000], [0x7FF8000000000000],
        [0x7FF0000000000001], [0xFFFFFFFFFFFFFFFF], [0x7FEFFFFFFFFFFFFF],
        [0x0000000000000001], [0x8000000000000001],
        [0x7FF0000000000000, 0xFFF0000000000000],
        [0x7FF8000000000000, 0x3FF0000000000000],
        [0x3FF0000000000000, 0x7FF8000000000000],
        [0x7FEFFFFFFFFFFFFF, 0x7FEFFFFFFFFFFFFF],
        [0x7FEFFFFFFFFFFFFF, 0xFFEFFFFFFFFFFFFF],
        [0x8000000000000000, 0x0000000000000000], [0x4340000000000000],
        [0x433FFFFFFFFFFFFF], [0xC340000000000000],
        [0x3FF0000000000000, 0x4000000000000000, 0x4008000000000000],
        [0x3FE0000000000000, 0x3FF0000000000000, 0x3FF8000000000000, 0x4000000000000000],
    ]
    for bits in curated_bits:
        add_bytes("curated", "latencyStats", pack_samples_bits(bits))
    for count in (0, 1, 2, 3, 100, 0xFFFFFFFF):
        for extra in (0, 8, 16, 24):
            add_bytes("count-edge", "latencyStats", u32(count) + bytes(extra))
    special_bits = [
        0, 1, 2, 0x8000000000000000, 0x7FF0000000000000, 0xFFF0000000000000,
        0x7FF8000000000000, 0x7FF0000000000001, 0x7FEFFFFFFFFFFFFF,
        0xFFEFFFFFFFFFFFFF, 0x3FF0000000000000, 0x3FE0000000000000,
        0x3FF8000000000000, 0x4004000000000000, 0xBFE0000000000000,
    ]
    for _ in range(700):
        count = rng.randint(0, 8)
        bits: list[int] = []
        for _ in range(count):
            kind = rng.randrange(6)
            if kind == 0:
                bits.append(rng.getrandbits(64))
            elif kind == 1:
                bits.append(rng.choice(special_bits))
            elif kind == 2:
                bits.append(struct.unpack(">Q", struct.pack(">d", rng.uniform(-1000, 1000)))[0])
            elif kind == 3:
                bits.append(struct.unpack(">Q", struct.pack(">d", rng.randint(-10, 10) + 0.5))[0])
            elif kind == 4:
                bits.append(rng.choice([0x3FE0000000000000, 0x3FF8000000000000,
                                        0x4004000000000000, 0xBFE0000000000000]))
            else:
                bits.append(struct.unpack(">Q", struct.pack(">d", rng.choice(
                    [0.0, -0.0, 0.2, 1.0, 2.0, 10.0, 20.0, 30.0])))[0])
        add_bytes("fuzz", "latencyStats", pack_samples_bits(bits))

    for row in fixture_rows("ping.tsv"):
        add_bytes("fixture", "pingSummary", pack_string(row[0]))

    long_nines = "9" * 400
    ping_curated: list[str] = [
        "", "ping: unknown host nope.invalid\n", "0% packet loss",
        "0% packet loss\n1 packets transmitted, 1 received", "1.% packet loss",
        ".% packet loss", ".5% packet loss",
        "1.2.3% packet loss\n2 packets transmitted, 1 received",
        long_nines + "% packet loss\n2 packets transmitted, 1 received",
        "1% packet loss 2% packet loss\n3 packets transmitted, 2 received",
        "64 bytes from 1.2.3.4: icmp_seq=1 ttl=57 time=12.3 ms\n"
        "3 packets transmitted, 2 received, 33.3333% packet loss\n"
        "rtt min/avg/max/mdev = 12.300/13.700/15.100/1.400 ms\n",
        "64 bytes from 1.2.3.4: icmp_seq=1 ttl=57 time=12.3 ms\n"
        "2 packet transmitted, 1 packet received, 50% packet loss\n",
        "64 bytes from 1.2.3.4: icmp_seq=1 ttl=57 time=12.3 ms\n"
        "2 packets transmitted, 1 packets received, 50% packet loss\n",
        "64 bytes from 1.2.3.4: icmp_seq=1 ttl=57 time=12.3 ms\n"
        "2 packets transmitted, 2 packets  received, 0% packet loss\n",
        "64 bytes from 1.2.3.4: icmp_seq=1 ttl=57 time=12.3 ms\n"
        "2 packets transmitted, 1 received, 50% packet loss\n",
        "64 bytes from 1.2.3.4: icmp_seq=1 ttl=57 time=12.3 ms\n"
        + long_nines + " packets transmitted, 1 received, 0% packet loss\n",
        "2 packets transmitted, 2 received, 0% packet loss\n",
        "2 packets transmitted, 2 received, 0% packet loss\n"
        "123 packet transmitted 5 packets transmitted 001 packets transmitted\n",
        "1 packets transmitted, 0 received, 100% packet loss\n",
        "0 packets transmitted, 0 received, 100% packet loss\n",
        "64 bytes from 1.2.3.4: icmp_seq=1 ttl=57 time=12.3 ms\n"
        "64 bytes from 1.2.3.4: icmp_seq=1 ttl=58 time=99.0 ms\n"
        "2 packets transmitted, 2 received, 0% packet loss\n",
        "64 bytes from 1.2.3.4: icmp_seq=0 ttl=57 time=12.3 ms\n"
        "64 bytes from 1.2.3.4: icmp_seq=1 ttl=57 time=15.1 ms\n"
        "2 packets transmitted, 2 received, 0% packet loss\n",
        "64 bytes from 1.2.3.4: icmp_seq=" + long_nines + " ttl=" + long_nines +
        " time=12.3 ms\n1 packets transmitted, 1 received, 0% packet loss\n",
        "64 bytes from 1.2.3.4: icmp_seq=1 ttl=57 time=12.3 ms\n"
        "64 bytes from 1.2.3.4: icmp_seq=2 ttl=57 time=15.1 ms\n"
        "3 packets transmitted, 2 received, 33.3% packet loss\n"
        "rtt min/avg/max/mdev = 12.300/13.700/15.100/1.400 ms\n",
        "from 1.2.3.4: icmp_seq=1 ttl=57 time=12.3 ms\n1% packet loss",
        "from 1.2.3.4: seq=1 time=12.3 ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 time=12.3 ms ttl=57\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 time=1.0 ms ttl=5 time=2.0 ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 ttl=5 time=1.0 ms ttl=6 time=2.0 ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 ttl=x time=1.0 ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 ttl=5x time=1.0 ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 ttl=5 foo ttl=6 time=2.0 ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 ttl=5 foo time=1.0 ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 ttl=5\n time=1.0 ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 time=1.0\nms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 time=1.0 \r\n ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 time=1.0" + chr(0x85) + "ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 time=1.0" + chr(0x2028) + "ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 time=1.0" + chr(0x2029) + "ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 time=12. ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 time=.5 ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 time=. ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 time=1.2.3 ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 time=" + long_nines + " ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 time=12.3 mss\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 time=12.3 x ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 time=12.3 ms extra\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 time=12.3 ms from 5.6.7.8: icmp_seq=2 time=4.5 ms\n1% packet loss",
        "from : icmp_seq=1 time=1 ms\n1% packet loss",
        "from :: icmp_seq=1 time=1 ms\n1% packet loss",
        "from  1.2.3.4:  icmp_seq=1  ttl=5  time=1.0  ms\n1% packet loss",
        "from 1.2.3.4:\nicmp_seq=1\ntime=1 ms\n1% packet loss",
        "from 1.2.3.4:\n\nicmp_seq=1 ttl=5 time=1 ms\n1% packet loss",
        "fromfrom 1.2.3.4: icmp_seq=1 time=1 ms\n1% packet loss",
        "xfrom 1.2.3.4: icmp_seq=1 time=1 ms\n1% packet loss",
        "FROM 1.2.3.4: icmp_seq=1 time=1 ms\n1% packet loss",
        "from from 1.2.3.4: icmp_seq=1 time=1 ms\n1% packet loss",
        "from 1.2.3.4: icmp_seq=1 time=1 ms\nfrom 1.2.3.4: icmp_seq=2 time=2 ms\n1% packet loss",
        "= 1./.5/1.2.3 ms\n1% packet loss",
        "= .5/1/2 ms\n1% packet loss",
        "= 1/2/3/4 ms\n1% packet loss",
        "= 1/2/3/ ms\n1% packet loss",
        "= 1/2/3/4. ms\n1% packet loss",
        "= 1/2/3/4 x ms\n1% packet loss",
        "=1/2/3ms\n1% packet loss",
        "x=1/2/3 ms\n1% packet loss",
        "= 1/2/3\nms\n1% packet loss",
        "= 1/2/3 mss\n1% packet loss",
        "= 1/2/3\n1% packet loss",
        "= " + long_nines + "/2/3 ms\n1% packet loss",
    ]
    for text in ping_curated:
        add_bytes("curated", "pingSummary", pack_string(text))
    ping_tokens = [
        "from", "from", "From", " ", "  ", "\t", "\n", "\r\n", "\x0b", "\x0c",
        "1.2.3.4", "2001:db8::1", ":", ": ", "icmp_seq=", "seq=", "ttl=", "time=",
        "0", "1", "2", "5", "12.3", ".5", "12.", ".", "1.2.3", "ms", " ms",
        "ttl=5 ", "time=1.5 ms", "1% packet loss", "% packet loss",
        "rtt min/avg/max/mdev = 1.0/2.0/3.0/0.5 ms", "unreachable", "x",
        chr(0x85), chr(0x2028), chr(0x4E2D),
    ]
    for _ in range(900):
        length = rng.randint(0, 18)
        text = "".join(rng.choice(ping_tokens) for _ in range(length))
        if rng.random() < 0.75 and "% packet loss" not in text:
            text += "\n" + str(rng.randint(0, 4)) + " packets transmitted, 1 received, 1% packet loss"
        add_bytes("fuzz", "pingSummary", pack_string(text))

    for row in fixture_rows("trace.tsv"):
        add_bytes("fixture", "traceHop", pack_hop(row[0], row[1]))

    trace_curated: list[tuple[str, str]] = [
        ("", "64 bytes from 1.1.1.1: icmp_seq=1 ttl=57 time=12.3 ms\n"),
        ("", "64 bytes from 2001:db8::1: icmp_seq=1 ttl=57 time=1.5 ms\n"),
        ("9.9.9.9", "64 bytes from : icmp_seq=1 time=1 ms\n"),
        ("9.9.9.9", "from 1.2.3.4: seq=1 time=12.3 ms\n"),
        ("9.9.9.9", "from 1.2.3.4: icmp_seq=1 time=12.3 ms ttl=5\n"),
        ("9.9.9.9", "from 1.2.3.4: icmp_seq=1 time=12.3 ms from 5.6.7.8: icmp_seq=2 time=4.5 ms\n"),
        ("", "From 192.168.1.1 icmp_seq=1 Time to live exceeded\n"),
        ("", "From 10.0.0.1: icmp_seq=1 Destination Net Unreachable\n"),
        ("", "From 2001:db8::1 icmp_seq=1 Time exceeded: Hop limit\n"),
        ("", "From 1.2.3.4 : icmp_seq=1 Time exceeded\n"),
        ("", "From 1.2.3.4  :  icmp_seq=1 Time exceeded\n"),
        ("", "From  1.2.3.4 icmp_seq=1 Time exceeded\n"),
        ("", "From  icmp_seq=1 x\n"),
        ("", "From \n icmp_seq=1 x\n"),
        ("", "From \n\nicmp_seq=1 x\n"),
        ("", "From 1.2.3.4 icmp_seq=1"),
        ("", "From 1.2.3.4 icmp_seq=1 "),
        ("", "From 1.2.3.4 icmp_seq=1\nfoo\n"),
        ("", "From 1.2.3.4 icmp_seq=1\nUNREACHABLE\n"),
        ("", "From 1.2.3.4 icmp_seq=1\n" + chr(0x85) + "unreach\n"),
        ("", "From 1.2.3.4 icmp_seq=1 Destination Net Unreachable\n"),
        ("", "From 1.2.3.4 icmp_seq=1 UNREACH\n"),
        ("", "From 1.2.3.4 icmp_seq=1 UnReAcH\n"),
        ("", "From 1.2.3.4 icmp_seq=1 " + chr(0xDC) + "NREACH\n"),
        ("", "From 1.2.3.4 icmp_seq=1: unreach\n"),
        ("", "From 1.2.3.4 icmp_seq=" + long_nines + " x\n"),
        ("", "Usage: ping\nFrom 1.2.3.4 icmp_seq=1 unreach\n"),
        ("", "From 1.2.3.4 icmp_seq=1 x\nping: invalid option -- t\n"),
        ("", "Usage: ping\n"),
        ("", "usage: ping\n"),
        ("", "ping: invalid option -- t\n"),
        ("", "INVALID OPTION\n"),
        ("", "connect: Network is unreachable\n"),
        ("", "NETWORK IS UNREACHABLE\n"),
        ("", "Network Is Unreachable\n"),
        ("", "unreachable\n"),
        ("", "unreach\n"),
        ("", "No route to host\n"),
        ("", ""),
        ("", "From 1.2.3.4 icmp_seq=1 x\n64 bytes from 5.6.7.8: icmp_seq=2 time=2 ms\n"),
        ("", "64 bytes from 5.6.7.8: icmp_seq=2 time=2 ms\nFrom 1.2.3.4 icmp_seq=1 x\n"),
        ("", "From 1.2.3.4 icmp_seq=1 time=2 ms\n"),
        ("", "From 1.2.3.4 icmp_seq=1 time=2 ms\nfrom 5.6.7.8: icmp_seq=2 time=3 ms\n"),
        ("", "from 1.2.3.4: icmp_seq=1 time=1.0\nms\n"),
        ("", "from 1.2.3.4: icmp_seq=1 time=1.0" + chr(0x2028) + "ms\n"),
        ("", "from 1.2.3.4: icmp_seq=1 time=1.2.3 ms\n"),
        ("", "from 1.2.3.4: icmp_seq=1 time=" + long_nines + " ms\n"),
        ("", "Fromfrom 1.2.3.4 icmp_seq=1 x\n"),
        ("", "xFrom 1.2.3.4 icmp_seq=1 x\n"),
        ("", "From 1.2.3.4 icmp_seq=1 unreach\nUsage: later\n"),
    ]
    for resolved, text in trace_curated:
        add_bytes("curated", "traceHop", pack_hop(resolved, text))
    trace_tokens = [
        "From", "from", "From ", "from ", " ", "  ", "\t", "\n", "\r\n", ":", ": ",
        "1.2.3.4", "2001:db8::1", "icmp_seq=", "seq=", "time=", "1", "2", "12.3",
        ".5", "1.2.3", "ms", " ms", "unreach", "UNREACH", "UnReAcH", "unreachable",
        "Usage:", "invalid option", "x", chr(0x85), chr(0x2028), chr(0x4E2D),
    ]
    for _ in range(900):
        resolved = rng.choice(["", "9.9.9.9", "1.2.3.4", "::1", chr(0x4E2D)])
        length = rng.randint(0, 16)
        text = "".join(rng.choice(trace_tokens) for _ in range(length))
        add_bytes("fuzz", "traceHop", pack_hop(resolved, text))

    def number_string(max_length: int = 30, dots: bool = True) -> str:
        alphabet = "0123456789" + ("." if dots else "")
        return "".join(rng.choice(alphabet) for _ in range(rng.randint(1, max_length)))

    for index in range(600):
        seq = number_string(12, False)
        ttl = number_string(12, False)
        value = number_string(rng.choice([1, 2, 5, 20, 80]))
        if index % 20 == 0:
            value = "9" * 350
        elif index % 20 == 1:
            value = "0." + "0" * 400 + "1"
        elif index % 20 == 2:
            value = "0." + "0" * 323 + "5"
        elif index % 20 == 3:
            value = "1" * 309
        loss_text = number_string(rng.choice([1, 3, 20]))
        text = (
            "from 1.2.3.4: icmp_seq=" + seq + " ttl=" + ttl + " time=" + value +
            " ms\n" + loss_text + "% packet loss\n"
        )
        if index % 3 == 0:
            text += (
                "rtt min/avg/max/mdev = " + number_string(10) + "/" +
                number_string(10) + "/" + number_string(10) +
                (("/" + number_string(10)) if index % 2 == 0 else "") + " ms\n"
            )
        add_bytes("numeric-fuzz", "pingSummary", pack_string(text))

    regex_tokens = [
        "from", "from", "from", " ", "  ", "\t", "\n", "\r", "\x0b", "\x0c",
        ":", ": ", "1.2.3.4", "::", "icmp_seq=", "seq=", "0", "1", "12", ".",
        "..", "1.", ".5", "1.2.3", "ttl=", "ttl=5 ", "time=", "time=1.5 ms",
        "ms", " ms", "mss", "x", chr(0x85), chr(0x2028), chr(0x2029),
    ]
    for _ in range(1200):
        text = "".join(rng.choice(regex_tokens) for _ in range(rng.randint(0, 24)))
        if rng.random() < 0.7:
            text += "\n" + str(rng.randint(0, 2)) + " packets transmitted, 1 received, 1% packet loss"
        add_bytes("regex-fuzz", "pingSummary", pack_string(text))

    trace_regex_tokens = [
        "From", "From", "from", "from", " ", "  ", "\t", "\n", "\r", "\x0b", "\x0c",
        ":", ": ", "::", "1.2.3.4", "icmp_seq=", "seq=", "time=", "ms", " ms",
        "0", "1", "12", ".", "1.", ".5", "1.2.3", "x", "unreach", "UNREACH",
        "UnReAcH", "Usage:", "invalid option", chr(0x85), chr(0x2028),
        chr(0x4E2D), chr(0xDC), chr(0x130), chr(0x3A3), chr(0x212A),
    ]
    for _ in range(1200):
        text = "".join(rng.choice(trace_regex_tokens) for _ in range(rng.randint(0, 22)))
        add_bytes("regex-fuzz", "traceHop", pack_hop("9.9.9.9", text))

    for char in (chr(0xDC), chr(0x130), chr(0x3A3), chr(0x212A), chr(0x1E9E), chr(0x131)):
        add_bytes("case-fuzz", "traceHop",
                  pack_hop("", "From 1.2.3.4 icmp_seq=1 " + char + "UNREACH\n"))
        add_bytes("case-fuzz", "traceHop",
                  pack_hop("", "From 1.2.3.4 icmp_seq=1 unreach" + char + "\n"))
        add_bytes("case-fuzz", "traceHop",
                  pack_hop("", "connect: " + char + "Network is unreachable\n"))

    extra_dns: list[bytes] = [
        dns_header(0x8180, 0, 1),
        dns_header(0x8180, 0, 1) + dns_answer(dns_name([]), 1, 1, 1, bytes(4)),
        dns_header(0x8180, 1, 0) + dns_name([b"a" * 63, b"b" * 63, b"c" * 63, b"d" * 61]) +
        u16(1) + u16(1),
        dns_header(0x8180, 1, 0) + dns_name([b"a" * 63, b"b" * 63, b"c" * 63, b"d" * 62]) +
        u16(1) + u16(1),
        dns_header(0x8180, 1, 0) + dns_name([b"a" * 63, b"b" * 63, b"c" * 63, b"d" * 63]) +
        u16(1) + u16(1),
        dns_header(0x8180, 1, 1) + dns_question(dns_name([b"q", b"example"])) +
        dns_answer(dns_pointer(12), 1, 1, 5, bytes([1, 1, 1, 1])),
        dns_header(0x8180, 1, 1) + dns_question(dns_pointer(12)) + dns_pointer(12) +
        u16(1) + u16(1) + dns_answer(dns_pointer(12), 1, 1, 5, bytes([1, 1, 1, 1])),
        dns_header(0x8180, 2, 0) + question + question,
        dns_header(0x8180, 1, 1) + question + dns_answer(
            dns_pointer(12), 1, 1, 5, bytes([1, 1, 1, 1])) + dns_pointer(12),
    ]
    root_offset = 12 + len(qname) - 1
    pointer_base = 12 + len(question)
    for count in (125, 126, 127, 128):
        target_wire = bytearray(dns_header(0x8180, 1, 1) + question)
        for index in range(count):
            target = root_offset if index == count - 1 else pointer_base + 2 * (index + 1)
            target_wire.extend(dns_pointer(target))
        target_wire.extend(u16(1) + u16(1) + u32(5) + u16(4) + bytes([1, 1, 1, 1]))
        extra_dns.append(bytes(target_wire))
    for wire in extra_dns:
        add_bytes("extra-dns", "parseDnsServerReply", pack_reply(0, wire))
        add_bytes("extra-dns-v4", "parseDnsServerReply", pack_reply(1, wire))
    return cases


def run_jni(
    javac: str, java: str, artifact: Path, cases: list[tuple[str, str, list[str]]]
) -> str:
    with tempfile.TemporaryDirectory(prefix="diting-phase2g-") as temp:
        class_dir = Path(temp)
        sources = sorted(str(path) for path in JAVA_DIR.rglob("*.java"))
        compiled = subprocess.run(
            [javac, "-d", str(class_dir), *sources],
            capture_output=True, text=True, encoding="utf-8", errors="replace", check=False,
        )
        if compiled.returncode != 0:
            raise SystemExit(f"javac failed:\n{compiled.stdout}\n{compiled.stderr}")
        lines = [f"{label}\t{method}\t" + "\t".join(tokens) for label, method, tokens in cases]
        result = subprocess.run(
            [java, "--enable-native-access=ALL-UNNAMED", "-cp", str(class_dir),
             "com.haoze.diting.net.ProbeDiff", str(artifact)],
            input=("\n".join(lines) + "\n").encode("utf-8"),
            capture_output=True, check=False,
        )
        if result.returncode != 0:
            raise SystemExit(
                f"ProbeDiff failed for {artifact}:\n"
                f"{result.stdout.decode('utf-8', 'replace')}\n"
                f"{result.stderr.decode('utf-8', 'replace')}"
            )
        return result.stdout.decode("utf-8", "replace")


def main() -> int:
    rust_artifact = find_library(RUST_DIR, "diting_probe_core", rust=True)
    cpp_artifact = find_library(CPP_DIR, "diting_probe_core", rust=False)
    if rust_artifact is None:
        print(f"missing Rust reference library in {RUST_DIR}", file=sys.stderr)
        return 2
    if cpp_artifact is None:
        print(f"missing C++ library in {CPP_DIR}", file=sys.stderr)
        return 2
    javac = "javac"
    java = "java"
    cases = build_cases()
    rust_out = run_jni(javac, java, rust_artifact, cases).splitlines()
    cpp_out = run_jni(javac, java, cpp_artifact, cases).splitlines()
    failures: list[str] = []
    total = max(len(rust_out), len(cpp_out))
    if len(rust_out) != len(cpp_out):
        failures.append(f"line count rust={len(rust_out)} cpp={len(cpp_out)}")
    for index in range(total):
        rust_line = rust_out[index] if index < len(rust_out) else "<missing>"
        cpp_line = cpp_out[index] if index < len(cpp_out) else "<missing>"
        if rust_line != cpp_line:
            failures.append(
                f"case {index + 1}\n  rust: {rust_line}\n  cpp : {cpp_line}"
            )
    if failures:
        print(f"differential phase 2g: {len(failures)}/{total} failed", file=sys.stderr)
        for failure in failures[:40]:
            print(failure, file=sys.stderr)
        if len(failures) > 40:
            print(f"... {len(failures) - 40} more", file=sys.stderr)
        return 1
    print(f"differential phase 2g: {total}/{total} identical ({len(cases)} JNI)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
