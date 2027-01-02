#!/usr/bin/env python3
"""Rule-core C ABI and JNI differential cases for phase 3."""

from __future__ import annotations

import ctypes
import random
import struct
from pathlib import Path

from phase3_diff_support import (
    FIXTURE_DIR,
    Differential,
    be_i64,
    be_opt,
    be_str,
    be_u8,
    be_u32,
    le_opt,
    le_text,
    le_u32,
    pack_allowlist,
    pack_dtri,
    pack_fingerprint,
    pack_rewrite,
    pack_snapshot,
    pack_trie,
    pack_validate,
    run_java_cases,
    tok_bytes,
)


def setup_library(lib: ctypes.CDLL) -> ctypes.CDLL:
    lib.diting_rule_core_abi_version.restype = ctypes.c_uint32
    lib.diting_rule_core_alloc.argtypes = [ctypes.c_size_t]
    lib.diting_rule_core_alloc.restype = ctypes.c_void_p
    lib.diting_rule_core_free.argtypes = [ctypes.c_void_p, ctypes.c_size_t]
    lib.diting_rule_core_parse.argtypes = [
        ctypes.c_void_p, ctypes.c_size_t, ctypes.POINTER(ctypes.c_size_t)
    ]
    lib.diting_rule_core_parse.restype = ctypes.c_void_p
    lib.diting_rule_core_stream_begin.argtypes = [
        ctypes.c_void_p, ctypes.c_size_t, ctypes.c_size_t
    ]
    lib.diting_rule_core_stream_begin.restype = ctypes.c_uint64
    lib.diting_rule_core_stream_next.argtypes = [
        ctypes.c_uint64, ctypes.POINTER(ctypes.c_size_t)
    ]
    lib.diting_rule_core_stream_next.restype = ctypes.c_void_p
    lib.diting_rule_core_stream_free.argtypes = [ctypes.c_uint64]
    lib.diting_rule_core_search_abi_version.restype = ctypes.c_uint32
    lib.diting_rule_core_search_build.argtypes = [ctypes.c_void_p, ctypes.c_size_t]
    lib.diting_rule_core_search_build.restype = ctypes.c_uint64
    lib.diting_rule_core_search_query.argtypes = [
        ctypes.c_uint64, ctypes.c_void_p, ctypes.c_size_t, ctypes.POINTER(ctypes.c_size_t)
    ]
    lib.diting_rule_core_search_query.restype = ctypes.c_void_p
    lib.diting_rule_core_search_free_index.argtypes = [ctypes.c_uint64]
    lib.diting_rule_core_search_free_index.restype = ctypes.c_uint32
    return lib


def call_parse(lib: ctypes.CDLL, data: bytes, null_ptr: bool = False):
    out = ctypes.c_size_t(999)
    if null_ptr or not data:
        ptr = lib.diting_rule_core_parse(None, len(data), ctypes.byref(out))
    else:
        buf = ctypes.create_string_buffer(data, len(data))
        ptr = lib.diting_rule_core_parse(buf, len(data), ctypes.byref(out))
    if not ptr:
        return (None, out.value)
    raw = ctypes.string_at(ptr, out.value)
    lib.diting_rule_core_free(ptr, out.value)
    return (raw, out.value)


def stream_all(lib: ctypes.CDLL, doc: bytes, chunk: int):
    buf = ctypes.create_string_buffer(doc, len(doc)) if doc else None
    handle = lib.diting_rule_core_stream_begin(buf, len(doc), chunk)
    if not handle:
        return None
    chunks = []
    while True:
        out = ctypes.c_size_t(999)
        ptr = lib.diting_rule_core_stream_next(handle, ctypes.byref(out))
        if not ptr:
            chunks.append((None, out.value))
            break
        chunks.append((ctypes.string_at(ptr, out.value), out.value))
        lib.diting_rule_core_free(ptr, out.value)
        if len(chunks) > 10000:
            break
    lib.diting_rule_core_stream_free(handle)
    return chunks


def build_search_payload(rows):
    out = bytearray(b"DRS1") + struct.pack("<II", 1, len(rows))
    for pattern, target in rows:
        pb = pattern.encode("utf-8") if isinstance(pattern, str) else pattern
        out += struct.pack("<I", len(pb)) + pb
        if target is None:
            out += struct.pack("<I", 0xFFFFFFFF)
        else:
            tb = target.encode("utf-8") if isinstance(target, str) else target
            out += struct.pack("<I", len(tb)) + tb
    return bytes(out)


CORPUS_LINES = [
    "! Title: test list", "# comment line", "[Adblock Plus 2.0]", "||example.com^",
    "||example.com^$important", "||ads.net^$app=com.app1|com.app2,important",
    "||tracker.com^$app=~com.android.chrome", "||*-analytics.google.com^$app=com.google.android.gms",
    "||safe.example.com^", "@@||safe.example.com^", "@@", "@@||a.com^$badfilter",
    "||a.com^$badfilter", "||example.com^$denyallow=a.com|b.com", "||example.com^$denyallow=",
    "||example.com^$~denyallow=a.com", "||example.com^$denyallow=||a.com^|b.com.",
    "||example.com^$dnstype=A|AAAA", "||example.com^$~dnstype=A", "||example.com^$dnstype=FOO",
    "||example.com^$dnstype=", "||example.com^$dnsrewrite=1.2.3.4",
    "||example.com^$dnsrewrite=2001:db8::1", "||example.com^$dnsrewrite=target.example.org",
    "||example.com^$dnsrewrite=NXDOMAIN", "||example.com^$dnsrewrite=nxdomain",
    "||example.com^$dnsrewrite=REFUSED", "||example.com^$dnsrewrite=SERVFAIL",
    "||example.com^$dnsrewrite=0.0.0.0", "||example.com^$dnsrewrite=::1",
    "||example.com^$dnsrewrite=REFUSED;8.8.8.8", "||example.com^$dnsrewrite=8.8.8.8;",
    "||example.com^$dnsrewrite=a.example.com;b.example.com", "||example.com^$dnsrewrite=",
    "||example.com^$badfilter,dnsrewrite=1.2.3.4", "||example.com^$image,third-party",
    "||example.com^$removeparam=utm_source", "||example.com/banner.js$script,badfilter",
    "||example.com^$all", "||example.com^$all,important", "||example.com^$foo=bar",
    "||example.com^$", "||example.com^$important,", "||example.com^$app=", "||example.com^$app=~",
    "||example.com^$important,important", "/^ad[0-9]+\\.example\\.com$/",
    "@@/^safe[0-9]+\\.blocked\\.com$/", "/^ad[0-9]+\\.example\\.com$/$important",
    "/invalid(regex/", "/(/", "/)/", "/a**/", "/a{2}/", "/a{2,}/", "/a{2,4}/", "/a??/",
    "/(?:a|b)+/", "/[/", "/a\\/", "//", "/a/", "/a/b", "|http://example.com^",
    "|https://example.com/ad^", "||example.com/path^", "||*/path^", "*/ad/path",
    "/ads/banner.js", "example.com##.ad-banner", "example.com#@#.ad", "example.com#?#.ad",
    "example.com#$#.ad { color: red }", "example.com#$@#.ad-banner", "##.generic-ad",
    "a.com,b.com##.ad", "example.com##",
    "0.0.0.0 ads.example.com tracker.example.com # hosts comment",
    "127.0.0.1 local.example.com", "::1 v6.example.com",
    "1.2.3.4 host1.example.com host2.example.com", "10.0.0.2 real.com",
    "10.0.0.2 bad_host.com", "address=/blocked.com/", "address=/sink.com/0.0.0.0",
    "address=/null.com/#", "server=/a.example.com/1.2.3.4", "address=/a.example.com/b.example.com",
    "address=/a.example.com/1.2.3.4.5", "address=/", "server=/",
    "address=/a.com/b.com/ # dnsmasq comment", "address=/a.com/b.com/\t# tab comment",
    "address=/a.com, b.com/1.2.3.4", "address=/a.com/#", "address=/*.wild.com/",
    "||example.com^ # trailing comment", "||example.com#comment", "||exa#mple.com^",
    "||example.com//#comment", "||example.com^ $important", "||example.com^$important # comment",
    "", "   ", "\ufeff||bom.example.com^", "||UPPER.Case.COM^", "||中文.cn^", "||éxample.com^",
    "||a.com#é", "||a.com?é", "||a_b.com^", "||*.wild.com^", "||*^", "||^", "||", "@@||",
    "example.com##+js(set-constant, foo, false)", "example.com#@#+js(noeval)",
    "example.org#%#//scriptlet('prevent-fetch', 'a,b')", "example.com##+js(a\\,b,\"c,d\")",
    "||a.test^$app=~COM.A|~com.b", "||a.test^$~app=com.a", "||a.test^$dnstype=~a|AAAA",
    "||a.test^$dnsrewrite=NXDOMAIN;8.8.8.8", "||a.test^$dnsrewrite=8.8.8.8;",
    "||a.test^$dnsrewrite=;", "||a.test^$removeparam", "@@||a.test^$removeparam=x",
    "||a.test^$removeparam=", "||a.test^$removeparam=x$", "||a.test^$removeparam=/^x/",
    "||a.test/path$removeparam=x", "||1.2.3.4^$removeparam=x", "2001:db8::/32",
    "::ffff:1.2.3.4/120", "::ffff:1.2.3.4", "192.0.2.1", "198.51.100.1", "203.0.113.1",
    "169.254.1.1", "172.16.0.1", "192.168.1.1", "224.0.0.1", "255.255.255.255", "100.64.0.1",
    "1.0.0.0/7", "fe80::1", "fc00::1", "ff02::1", "::", "::1", "2001:db8::1/15",
    "2001:db8::1/16", "||a.test^$domain=foo.com", "||a.test^$script", "@@||a.test^$script",
    "||a.test^$important,image,third-party", "||a.test^$csp=default-src", "||a.test^$header=x",
    "||a.test^$~header=x", "||a.test^$redirect=x", "||a.test^$badfilter",
    "||a.test^$badfilter,important", "||a.test^$app=com.a|com.a,denyallow=b.com,dnstype=A,important",
]


def run_c_abi(diff: Differential, rust_artifact: Path, cpp_artifact: Path) -> None:
    ref = setup_library(ctypes.CDLL(str(rust_artifact)))
    cpp = setup_library(ctypes.CDLL(str(cpp_artifact)))
    diff.check("rule-core abi", ref.diting_rule_core_abi_version(), cpp.diting_rule_core_abi_version())
    diff.check(
        "rule-core search abi",
        ref.diting_rule_core_search_abi_version(),
        cpp.diting_rule_core_search_abi_version(),
    )
    docs = []
    for name in ("basic", "sources", "unicode"):
        docs.append((FIXTURE_DIR / f"{name}.rules.txt").read_bytes())
    docs.append(("\n".join(CORPUS_LINES)).encode("utf-8"))
    docs.append(("\n".join(CORPUS_LINES) + "\n").encode("utf-8"))
    docs.append(b"")
    docs.append(b"\xff\xfe")
    docs.append("||a.com^\n||b.com^\n".encode("utf-8"))
    for index, doc in enumerate(docs):
        diff.check(
            f"rule-core parse {index}",
            call_parse(ref, doc),
            call_parse(cpp, doc),
        )
    diff.check("rule-core parse null", call_parse(ref, b"", True), call_parse(cpp, b"", True))
    diff.check(
        "rule-core parse out null",
        ref.diting_rule_core_parse(None, 0, None),
        cpp.diting_rule_core_parse(None, 0, None),
    )
    for index, doc in enumerate(docs):
        for chunk in (1, 2, 3, 7, 1000, 0):
            diff.check(
                f"rule-core stream {index}/{chunk}",
                stream_all(ref, doc, chunk),
                stream_all(cpp, doc, chunk),
            )
    for forged in (0, 123456789, 2**64 - 1):
        out_a = ctypes.c_size_t(77)
        out_b = ctypes.c_size_t(77)
        pointer_a = ref.diting_rule_core_stream_next(forged, ctypes.byref(out_a))
        pointer_b = cpp.diting_rule_core_stream_next(forged, ctypes.byref(out_b))
        diff.check(
            f"rule-core forged stream {forged}",
            (pointer_a, out_a.value),
            (pointer_b, out_b.value),
        )

    search_rows = [
        ("||ads.example.com^", None),
        ("||tracker.example.net^", "0.0.0.1"),
        ("||safe.example.org^", "1.1.1.1"),
        ("||ÄPFEL.example.com^", None),
        ("||ähnlich.example.com^", "ÄPFEL"),
        ("İstanbul", "ẞ ǅ Ⅰ"),
        ("\U000104B0\u13A0", "ΑΣ"),
    ]
    needles = [
        "example", "EXAMPLE", "ads", "0.0.0.1", "nothing", "", "ÄPFEL", "äpfel", "ähn",
        "ÄHN", "istanbul", "İSTANBUL", "ß", "ǆ", "ⅰ", "Ⅰ", "\U000104B0", "\U000104B0".lower(),
        "ΑΣ", "ασ", "ας", "\U000104B0\u13A0",
    ]
    payload = build_search_payload(search_rows)
    handle_ref = ref.diting_rule_core_search_build(payload, len(payload))
    handle_cpp = cpp.diting_rule_core_search_build(payload, len(payload))
    diff.check("rule-core search build", handle_ref != 0, handle_cpp != 0)

    def query(lib, handle, needle):
        data = needle.encode("utf-8")
        out = ctypes.c_size_t(999)
        if data:
            buf = ctypes.create_string_buffer(data, len(data))
            pointer = lib.diting_rule_core_search_query(handle, buf, len(data), ctypes.byref(out))
        else:
            pointer = lib.diting_rule_core_search_query(handle, None, 0, ctypes.byref(out))
        if not pointer:
            return (None, out.value)
        raw = ctypes.string_at(pointer, out.value)
        lib.diting_rule_core_free(pointer, out.value)
        return (raw, out.value)

    for needle in needles:
        diff.check(
            f"rule-core search query {needle}",
            query(ref, handle_ref, needle),
            query(cpp, handle_cpp, needle),
        )
    bad_needle = ctypes.create_string_buffer(b"\xff", 1)
    out_a = ctypes.c_size_t(5)
    out_b = ctypes.c_size_t(5)
    diff.check(
        "rule-core search invalid utf8",
        (
            ref.diting_rule_core_search_query(handle_ref, bad_needle, 1, ctypes.byref(out_a)),
            out_a.value,
        ),
        (
            cpp.diting_rule_core_search_query(handle_cpp, bad_needle, 1, ctypes.byref(out_b)),
            out_b.value,
        ),
    )
    diff.check(
        "rule-core search free",
        ref.diting_rule_core_search_free_index(handle_ref),
        cpp.diting_rule_core_search_free_index(handle_cpp),
    )
    diff.check(
        "rule-core search free again",
        ref.diting_rule_core_search_free_index(handle_ref),
        cpp.diting_rule_core_search_free_index(handle_cpp),
    )
    diff.check(
        "rule-core search free forged",
        ref.diting_rule_core_search_free_index(0),
        cpp.diting_rule_core_search_free_index(0),
    )
    malformed = [
        b"", b"DRS", b"DRS1", b"DRS1" + struct.pack("<II", 1, 0),
        b"DRS1" + struct.pack("<II", 2, 0), b"DRS1" + struct.pack("<II", 1, 1),
        b"DRS1" + struct.pack("<II", 1, 0xFFFFFFFF),
        build_search_payload([("a", None)]) + b"trailing",
        build_search_payload([("a", None)])[:-1],
        build_search_payload([(b"\xff", None)]),
        build_search_payload([("a", b"\xff")]),
    ]
    for index, data in enumerate(malformed):
        def build(lib):
            if data:
                buf = ctypes.create_string_buffer(data, len(data))
                return lib.diting_rule_core_search_build(buf, len(data))
            return lib.diting_rule_core_search_build(None, 0)
        left = build(ref)
        right = build(cpp)
        diff.check(f"rule-core search malformed {index}", left == 0, right == 0)
        if left:
            ref.diting_rule_core_search_free_index(left)
        if right:
            cpp.diting_rule_core_search_free_index(right)


def jni_cases() -> list[tuple[str, str, list[str]]]:
    cases: list[tuple[str, str, list[str]]] = []

    def add(label: str, method: str, *tokens: str) -> None:
        cases.append((f"{method}-{len(cases)}-{label}", method, list(tokens)))

    for name in ("basic", "sources", "unicode"):
        payload = (FIXTURE_DIR / f"{name}.pack").read_bytes()
        add(f"fixture-{name}-raw", "ruleCompilerCompile", tok_bytes(payload), "0")
        add(f"fixture-{name}-dedupe", "ruleCompilerCompile", tok_bytes(payload), "1")
        add(f"fixture-{name}-file", "ruleCompilerCompileFile", tok_bytes(payload), "0", "file")
        add(f"fixture-{name}-file-dedupe", "ruleCompilerCompileFile", tok_bytes(payload), "1", "file")
    rules = [
        {"pattern": "||ads.example.com^", "source": "sub_1"},
        {"pattern": "ADS.Example.COM", "source": "sub_2"},
        {"pattern": "ads.example.com.", "source": "sub_3"},
        {"pattern": "||*.wild.com^", "source": "sub_1", "flags": 1},
        {"pattern": "||app.com^", "source": "sub_1", "flags": 2, "app_scope": "com.a"},
        {"pattern": "||deny.com^", "source": "sub_1", "denyallow": "safe.com"},
        {"pattern": "||dns.com^", "source": "sub_1", "dns_type": "A|AAAA"},
        {"pattern": "/^ad[0-9]+$/", "source": "sub_1", "flags": 4},
        {"pattern": "||unicode-中文.com^", "source": "sub_1"},
        {"pattern": "||\U0001F600.com^", "source": "sub_1"},
        {"pattern": "", "source": ""},
    ]
    packed = pack_dtri(rules)
    add("custom-raw", "ruleCompilerCompile", tok_bytes(packed), "0")
    add("custom-dedupe", "ruleCompilerCompile", tok_bytes(packed), "1")
    add("empty-raw", "ruleCompilerCompile", tok_bytes(pack_dtri([])), "0")
    add("empty-dedupe", "ruleCompilerCompile", tok_bytes(pack_dtri([])), "1")
    add("null", "ruleCompilerCompile", "null", "0")
    add("null-dedupe", "ruleCompilerCompile", "null", "1")
    rng = random.Random(0x3301)
    for index in range(60):
        data = bytes(rng.randrange(256) for _ in range(rng.randint(0, 40)))
        add(f"fuzz-{index}", "ruleCompilerCompile", tok_bytes(data), str(index & 1))
    for label, payload in [
        ("bad-utf8", pack_dtri([{"pattern": b"\xff\xfe", "source": "s"}])),
        ("bad-opt-utf8", pack_dtri([{"pattern": "a", "source": "s", "app_scope": b"\xff"}])),
        ("truncated", packed[:len(packed) - 3]),
        ("trailing", packed + b"x"),
        ("count-huge", be_u32(0xFFFFFFFF)),
        ("count-small", be_u32(5) + b"\x00\x00"),
    ]:
        add(label, "ruleCompilerCompile", tok_bytes(payload), "0")
        add(label + "-dedupe", "ruleCompilerCompile", tok_bytes(payload), "1")
    for label, inp, flag, mode in [
        ("missing", "missing", "0", "file"),
        ("null-input", "null", "0", "file"),
        ("null-output", tok_bytes(packed), "0", "null"),
        ("dir-output", tok_bytes(packed), "0", "dir"),
        ("missing-parent", tok_bytes(packed), "0", "missing-parent"),
        ("empty-input", tok_bytes(b""), "0", "file"),
        ("garbage", tok_bytes(b"garbage"), "1", "file"),
    ]:
        add(label, "ruleCompilerCompileFile", inp, flag, mode)

    rich_rows = [
        {"pattern": "||ads.example.com^", "source": "sub_1", "flags": 1, "app_scope": "com.a",
         "denyallow": "safe.com", "dns_type": "A"},
        {"pattern": "||*.wild.com^", "source": "sub_1", "flags": 4},
        {"pattern": "||regex.com^", "source": "sub_2", "flags": 8},
        {"pattern": "||inverted.com^", "source": "sub_2", "flags": 2, "app_scope": "com.b"},
        {"pattern": "||plain.com^", "source": "sub_1"},
        {"pattern": "||中文.com^", "source": "sub_1"},
    ]
    snap_cases = [
        ("empty", pack_snapshot(0, [None] * 4, [], [[], [], [], []])),
        ("flags", pack_snapshot(
            31,
            ["block.trie", "block.important.trie", "allow.trie", "allow.important.trie"],
            [("com.a", ["example.com", "test.com"]), ("com.b", [])],
            [rich_rows, [], [], []],
        )),
        ("block-sub", pack_snapshot(1 | 2, [None] * 4, [], [[], rich_rows, [], []])),
        ("allow-rows", pack_snapshot(4 | 8 | 16, [None] * 4, [("pkg", [""])],
                                     [[], [], rich_rows, rich_rows])),
        ("empty-strings", pack_snapshot(
            1, ["", None, "", None], [("", [""])],
            [[{"pattern": "", "source": "", "flags": 15, "app_scope": "", "denyallow": "",
               "dns_type": ""}], [], [], []],
        )),
        ("lossy-utf8", pack_snapshot(
            1, [b"\xff\xfe", None, None, None], [(b"pkg\xff", [b"dom\xff"])],
            [[{"pattern": b"a\xffb", "source": b"s\xfe", "app_scope": b"\xff"}], [], [], []],
        )),
        ("bad-version", pack_snapshot(0, [None] * 4, [], [[], [], [], []], version=2)),
        ("bad-version0", pack_snapshot(0, [None] * 4, [], [[], [], [], []], version=0)),
        ("truncated", pack_snapshot(31, ["block.trie", None, None, None], [],
                                    [rich_rows, [], [], []])[:20]),
        ("trailing", pack_snapshot(0, [None] * 4, [], [[], [], [], []]) + b"x"),
        ("empty", b""),
    ]
    for label, payload in snap_cases:
        add(label, "snapshotBuild", tok_bytes(payload))
        add(label + "-file", "snapshotBuildFile", tok_bytes(payload), "file")
    add("null", "snapshotBuild", "null")
    for label, inp, mode in [
        ("missing", "missing", "file"),
        ("null-input", "null", "file"),
        ("null-output", tok_bytes(pack_snapshot(0, [None] * 4, [], [[], [], [], []])), "null"),
        ("dir-output", tok_bytes(pack_snapshot(0, [None] * 4, [], [[], [], [], []])), "dir"),
        ("missing-parent", tok_bytes(pack_snapshot(0, [None] * 4, [], [[], [], [], []])),
         "missing-parent"),
        ("garbage", tok_bytes(b"garbage"), "file"),
    ]:
        add(label, "snapshotBuildFile", inp, mode)

    for tag in [-2147483648, -1, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 127, 128, 255, 256, 65535,
                2147483647]:
        add(f"tag-{tag}", "indexPaths", str(tag))

    for name in ("basic", "sources", "unicode"):
        image = (FIXTURE_DIR / f"{name}.dtri").read_bytes()
        header = image[:36]
        for length in [len(image), len(image) - 1, len(image) + 1, 0, 36, 37, -1,
                       -9223372036854775808, 9223372036854775807]:
            add(f"{name}-len-{length}", "indexDtriValidate",
                tok_bytes(pack_validate(header, length)))
        for label, mutated in [
            ("short-header", header[:35]), ("empty-header", b""),
            ("long-header", header + b"\x00"), ("bad-magic", b"XXXX" + header[4:]),
            ("bad-version", header[:4] + be_u32(99) + header[8:]),
            ("zero-counts", header[:8] + b"\x00" * 28),
            ("ff-counts", header[:8] + b"\xff" * 28),
        ]:
            add(label, "indexDtriValidate", tok_bytes(pack_validate(mutated, len(image))))
    for index in range(80):
        data = bytes(rng.randrange(256) for _ in range(rng.randint(0, 50)))
        add(f"fuzz-{index}", "indexDtriValidate", tok_bytes(data))
    add("null", "indexDtriValidate", "null")

    for a in range(4):
        for b in range(4):
            for c in range(4):
                for d in range(4):
                    add(f"tags-{a}{b}{c}{d}", "indexSnapshotPlan",
                        tok_bytes(bytes([a, b, c, d])))
    for label, payload in [
        ("empty", b""), ("one", b"\x01"), ("three", b"\x01\x01\x01"),
        ("five", b"\x01\x01\x01\x01\x01"), ("bad-tag", b"\x04\x00\x00\x00"),
        ("bad-tag2", b"\x00\x00\x00\xff"),
    ]:
        add(label, "indexSnapshotPlan", tok_bytes(payload))
    add("null", "indexSnapshotPlan", "null")

    trie_entries = [
        [("block.trie", 1, 100), ("block.important.trie", 1, 0), ("allow.trie", 0, 0),
         ("allow.important.trie", 1, 7)],
        [("", 0, 0), ("", 1, -1), ("中文.trie", 1, 9223372036854775807),
         ("x", 1, -9223372036854775808)],
        [("a", 2, 1), ("b", 0, 2), ("c", 1, 3), ("d", 0, 4)],
        [("x" * 1000, 1, 5), ("y", 1, 5), ("z", 0, 5), ("w", 1, 5)],
    ]
    for index, entries in enumerate(trie_entries):
        add(f"curated-{index}", "indexTriePaths", tok_bytes(pack_trie(1, entries)))
    for label, payload in [
        ("count3", be_u8(1) + be_u32(3)), ("count5", be_u8(1) + be_u32(5)),
        ("empty", b""), ("truncated", pack_trie(1, trie_entries[0])[:-2]),
        ("trailing", pack_trie(1, trie_entries[0]) + b"x"),
        ("huge-count", be_u8(1) + be_u32(0xFFFFFFFF)),
        ("bad-utf8", pack_trie(1, [(b"\xff", 1, 0), ("b", 1, 0), ("c", 1, 0), ("d", 1, 0)])),
    ]:
        add(label, "indexTriePaths", tok_bytes(payload))
    for index in range(50):
        data = bytes(rng.randrange(256) for _ in range(rng.randint(0, 60)))
        add(f"fuzz-{index}", "indexTriePaths", tok_bytes(data))
    add("null", "indexTriePaths", "null")

    allow_cases = [
        [("com.a", ["example.com", "test.com"]), ("com.b", [])],
        [],
        [("com.a", [" example.com ", "example.com", "   "]), ("com.b", [""]),
         ("com.a", ["dup.com"])],
        [("", [""]), ("pkg", ["a", "A", "a."]), ("中文", ["中文.com"])],
        [("com.a", [b"\xff"]), (b"pkg\xfe", [])],
    ]
    for index, packages in enumerate(allow_cases):
        add(f"curated-{index}", "indexAppAllowlist", tok_bytes(pack_allowlist(packages)))
    for label, payload in [
        ("empty", b""), ("truncated", pack_allowlist(allow_cases[0])[:-1]),
        ("trailing", pack_allowlist(allow_cases[0]) + b"x"),
        ("huge-count", be_u32(0xFFFFFFFF)),
        ("bad-utf8", be_u32(1) + be_str(b"\xff") + be_u32(0)),
    ]:
        add(label, "indexAppAllowlist", tok_bytes(payload))
    for index in range(50):
        data = bytes(rng.randrange(256) for _ in range(rng.randint(0, 60)))
        add(f"fuzz-{index}", "indexAppAllowlist", tok_bytes(data))
    add("null", "indexAppAllowlist", "null")

    fp_cases = [
        [("block_rule", (10, 55, 9)), ("gone", None)],
        [],
        [("block_rule", (0, 0, 0))],
        [("block_rule", (-1, -2, -3)),
         ("allow_rule", (9223372036854775807, -9223372036854775808, 5))],
        [("", (1, 2, 3)), ("中文", (4, 5, 6))],
        [(b"\xff", None)],
    ]
    for index, parts in enumerate(fp_cases):
        add(f"curated-{index}", "indexRuleFingerprint", tok_bytes(pack_fingerprint(parts)))
    for label, payload in [
        ("empty", b""), ("bad-tag", be_u32(1) + be_str("t") + be_u8(2)),
        ("truncated", pack_fingerprint(fp_cases[0])[:-1]),
        ("trailing", pack_fingerprint(fp_cases[0]) + b"x"),
        ("huge-count", be_u32(0xFFFFFFFF)),
    ]:
        add(label, "indexRuleFingerprint", tok_bytes(payload))
    for index in range(50):
        data = bytes(rng.randrange(256) for _ in range(rng.randint(0, 60)))
        add(f"fuzz-{index}", "indexRuleFingerprint", tok_bytes(data))
    add("null", "indexRuleFingerprint", "null")

    rw_cases = [
        [(" ads.example.com ", " 0.0.0.0 "), ("ads.example.com", "1.1.1.1"), ("", "0.0.0.0")],
        [],
        [("a.com", "1.1.1.1"), ("a.com", "1.1.1.1"), ("a.com", "2.2.2.2"), ("b.com", "1.1.1.1")],
        [("中文.com", "0.0.0.0"), ("", ""), ("   ", "  ")],
        [(b"\xff", "1.1.1.1")],
    ]
    for index, rows in enumerate(rw_cases):
        add(f"curated-{index}", "indexRewriteRules", tok_bytes(pack_rewrite(rows)))
    for label, payload in [
        ("empty", b""), ("truncated", pack_rewrite(rw_cases[0])[:-1]),
        ("trailing", pack_rewrite(rw_cases[0]) + b"x"),
        ("huge-count", be_u32(0xFFFFFFFF)),
    ]:
        add(label, "indexRewriteRules", tok_bytes(payload))
    for index in range(50):
        data = bytes(rng.randrange(256) for _ in range(rng.randint(0, 60)))
        add(f"fuzz-{index}", "indexRewriteRules", tok_bytes(data))
    add("null", "indexRewriteRules", "null")
    return cases


def run_jni(
    diff: Differential,
    class_dir: Path,
    rust_artifact: Path,
    cpp_artifact: Path,
) -> None:
    cases = jni_cases()
    rust_out = run_java_cases(class_dir, rust_artifact, cases)
    cpp_out = run_java_cases(class_dir, cpp_artifact, cases)
    diff.check("rule-core JNI line count", len(rust_out), len(cpp_out))
    for index in range(max(len(rust_out), len(cpp_out))):
        left = rust_out[index] if index < len(rust_out) else "<missing>"
        right = cpp_out[index] if index < len(cpp_out) else "<missing>"
        label = cases[index][0] if index < len(cases) else f"line {index}"
        diff.check(f"rule-core JNI {label}", left, right)
