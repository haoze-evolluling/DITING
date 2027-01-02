#!/usr/bin/env python3
"""Rule-import C ABI and JNI differential cases for phase 3."""

from __future__ import annotations

import ctypes
import json
import shutil
import sqlite3
import tempfile
from pathlib import Path

from phase3_diff_support import (
    FIXTURE_DIR,
    Differential,
    b64,
    run_java_lines,
)

SCHEMA = (Path(__file__).resolve().parent / "phase3_diff" / "schema.sql").read_text(
    encoding="utf-8"
)
BASIC = "||ads.example.com^\n@@||safe.example.com^\n||ads.example.com^$important\n"


def setup_library(lib: ctypes.CDLL) -> ctypes.CDLL:
    lib.diting_rule_import_core_abi_version.restype = ctypes.c_uint32
    lib.diting_rule_import_core_alloc.argtypes = [ctypes.c_size_t]
    lib.diting_rule_import_core_alloc.restype = ctypes.c_void_p
    lib.diting_rule_import_core_free.argtypes = [ctypes.c_void_p, ctypes.c_size_t]
    lib.diting_rule_import_core_call.argtypes = [
        ctypes.c_void_p, ctypes.c_size_t, ctypes.POINTER(ctypes.c_size_t)
    ]
    lib.diting_rule_import_core_call.restype = ctypes.c_void_p
    return lib


def call(lib: ctypes.CDLL, data: bytes | None):
    out = ctypes.c_size_t(999)
    if data is None:
        pointer = lib.diting_rule_import_core_call(None, 0, ctypes.byref(out))
    elif data:
        buf = ctypes.create_string_buffer(data, len(data))
        pointer = lib.diting_rule_import_core_call(buf, len(data), ctypes.byref(out))
    else:
        pointer = lib.diting_rule_import_core_call(None, 0, ctypes.byref(out))
    if not pointer:
        return (None, out.value)
    raw = ctypes.string_at(pointer, out.value)
    lib.diting_rule_import_core_free(pointer, out.value)
    return (raw, out.value)


def seed_sub(con: sqlite3.Connection) -> None:
    insert = (
        "INSERT INTO subscription (id, url, name, sourceType, kind, enabled, ruleCount, "
        "lastUpdated, addedAt, importState, lastAttemptAt, consecutiveFailureCount, "
        "mirrorFallback) VALUES (?, 'u', 'n', 's', 'domain', ?, ?, ?, 0, 'pending', 0, 0, 0)"
    )
    con.execute(insert, (7, 1, 0, 0))
    con.execute(insert, (8, 0, 5, 6))
    con.execute(
        "INSERT INTO block_rule (pattern, rawLine, addedAt, enabled, important, appInverted, "
        "isWildcard, isRegex) VALUES ('old.example.com', '||old.example.com^', 1, 1, 0, 0, 0, 0)"
    )
    con.execute("INSERT INTO block_rule_source (ruleId, source, enabled) VALUES (1, 'sub_7', 1)")
    con.execute(
        "INSERT INTO block_rule (pattern, rawLine, addedAt, enabled, important, appInverted, "
        "isWildcard, isRegex) VALUES ('orphan.example.com', '||orphan.example.com^', 1, 1, 0, 0, 0, 0)"
    )


def make_db(path: Path, schema: bool = True, seed=seed_sub) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    for suffix in ("", "-wal", "-shm", "-journal"):
        candidate = Path(str(path) + suffix)
        if candidate.exists():
            candidate.unlink()
    con = sqlite3.connect(path)
    if schema:
        con.executescript(SCHEMA)
    if seed is not None:
        seed(con)
    con.commit()
    con.close()


def snapshot_db(path: Path):
    if not path.exists():
        return None
    con = None
    try:
        con = sqlite3.connect(path)
        tables = [
            row[0]
            for row in con.execute(
                "SELECT name FROM sqlite_master WHERE type='table' ORDER BY name"
            )
        ]
    except sqlite3.DatabaseError:
        if con is not None:
            con.close()
        return {"__raw__": path.read_bytes()}
    out = {}
    for table in tables:
        columns = [row[1] for row in con.execute(f'PRAGMA table_info("{table}")')]
        rows = con.execute(f'SELECT * FROM "{table}" ORDER BY rowid').fetchall()
        out[table] = {"cols": columns, "rows": [list(row) for row in rows]}
    con.close()
    return out


def base_request(path: Path | str, **overrides):
    request = {
        "dbPath": str(path),
        "text": BASIC,
        "source": "sub_7",
        "staging": "staging_7",
        "subscriptionId": 7,
        "nowMs": 123456,
    }
    request.update(overrides)
    return request


def custom_db(schema_sql: str, seed_sql: str | None = None):
    def setup(path: Path) -> None:
        make_db(path, schema=False, seed=None)
        con = sqlite3.connect(path)
        con.executescript(schema_sql)
        if seed_sql:
            con.executescript(seed_sql)
        con.commit()
        con.close()
    return setup


def trigger_setup(trigger_sql: str):
    def setup(case_dir: Path, db: Path | None = None) -> None:
        path = case_dir if db is None else db
        make_db(path)
        con = sqlite3.connect(path)
        con.executescript(trigger_sql)
        con.commit()
        con.close()
    return setup


def c_abi_cases():
    corpus = (FIXTURE_DIR / "basic.rules.txt").read_text(encoding="utf-8")
    sources = (FIXTURE_DIR / "sources.rules.txt").read_text(encoding="utf-8")
    unicode_text = (FIXTURE_DIR / "unicode.rules.txt").read_text(encoding="utf-8")
    cases = []

    def add(label, builder, setup=None):
        cases.append((label, builder, setup))

    add("basic", lambda path, case_dir: base_request(path))
    add("basic-disabled", lambda path, case_dir: base_request(path, enabled=False))
    add("basic-sub8-disabled", lambda path, case_dir: base_request(path, subscriptionId=8))
    add("basic-chunk1", lambda path, case_dir: base_request(path, chunkLines=1, chunkSize=1))
    add("basic-chunk0", lambda path, case_dir: base_request(path, chunkLines=0, chunkSize=0))
    add("basic-chunkneg", lambda path, case_dir: base_request(path, chunkLines=-5, chunkSize=-9))
    add("basic-kind-hosts", lambda path, case_dir: base_request(
        path, kind="hosts", text="||a.com^\n0.0.0.0 b.com\n"
    ))
    add("basic-kind-other", lambda path, case_dir: base_request(path, kind="", text=BASIC))
    add("fixture-basic", lambda path, case_dir: base_request(path, text=corpus))
    add("fixture-sources", lambda path, case_dir: base_request(path, text=sources))
    add("fixture-unicode", lambda path, case_dir: base_request(path, text=unicode_text))
    add("fixture-basic-chunk7", lambda path, case_dir: base_request(
        path, text=corpus, chunkLines=7, chunkSize=3
    ))
    for value in (0, -3, 1, 2, 3, 4):
        add(f"version-max{value}", lambda path, case_dir, value=value: base_request(
            path, maxVersionRules=value
        ))
    add("no-sub-id0", lambda path, case_dir: base_request(path, subscriptionId=0))
    add("missing-sub-99", lambda path, case_dir: base_request(path, subscriptionId=99))
    add("missing-sub-99-disabled", lambda path, case_dir: base_request(
        path, subscriptionId=99, enabled=False
    ))
    add("empty-text", lambda path, case_dir: base_request(path, text=""))
    add("only-comments", lambda path, case_dir: base_request(path, text="! Title: x\n# c\n"))
    add("bad-utf16-hash", lambda path, case_dir: base_request(path, text="||\U0001F600.example.com^\n"))
    add("missing-db", lambda path, case_dir: base_request(case_dir / "missing.db"))
    add("empty-db", lambda path, case_dir: base_request(path), custom_db("", None))
    add("missing-table", lambda path, case_dir: base_request(path), custom_db(
        "CREATE TABLE subscription (id INTEGER PRIMARY KEY, enabled INTEGER)", None
    ))
    add("no-sub-table", lambda path, case_dir: base_request(path), custom_db(
        "CREATE TABLE block_rule_source (ruleId INTEGER, source TEXT, enabled INTEGER)", None
    ))
    add("trigger-insert-block", lambda path, case_dir: base_request(path), trigger_setup(
        "CREATE TRIGGER boom BEFORE INSERT ON block_rule "
        "BEGIN SELECT RAISE(ABORT, 'boom'); END;"
    ))
    add("trigger-delete-orphan", lambda path, case_dir: base_request(path), trigger_setup(
        "CREATE TRIGGER boom BEFORE DELETE ON block_rule "
        "BEGIN SELECT RAISE(ABORT, 'boom'); END;"
    ))
    add("trigger-update-sub", lambda path, case_dir: base_request(path), trigger_setup(
        "CREATE TRIGGER boom BEFORE UPDATE ON subscription "
        "BEGIN SELECT RAISE(ABORT, 'nope'); END;"
    ))
    add("trigger-source-insert", lambda path, case_dir: base_request(path), trigger_setup(
        "CREATE TRIGGER boom BEFORE INSERT ON block_rule_source "
        "BEGIN SELECT RAISE(ABORT, 'srcfail'); END;"
    ))
    for kind, value in (("text", "'abc'"), ("real", "1.5"), ("blob", "X'0102'")):
        sql = (
            "CREATE TABLE block_rule_source (ruleId INTEGER, source TEXT, enabled INTEGER);"
            "CREATE TABLE subscription (id INTEGER PRIMARY KEY, enabled);"
            f"INSERT INTO subscription (id, enabled) VALUES (7, {value});"
        )
        add(f"lookup-type-{kind}", lambda path, case_dir: base_request(path), custom_db(sql))
    add("lookup-null", lambda path, case_dir: base_request(path), custom_db(
        "CREATE TABLE block_rule_source (ruleId INTEGER, source TEXT, enabled INTEGER);"
        "CREATE TABLE subscription (id INTEGER PRIMARY KEY, enabled);"
        "INSERT INTO subscription (id, enabled) VALUES (7, NULL);"
    ))

    def corrupt_setup(path: Path) -> None:
        make_db(path, schema=False, seed=None)
        path.write_bytes(b"not a database at all" * 10)

    add("corrupt-db", lambda path, case_dir: base_request(path), corrupt_setup)
    add("dbpath-dir", lambda path, case_dir: base_request(case_dir))
    add("dbpath-empty", lambda path, case_dir: base_request(""))
    add("dbpath-uri", lambda path, case_dir: base_request(
        "file:" + str(path).replace("\\", "/") + "?mode=ro"
    ))
    add("source-nul", lambda path, case_dir: base_request(
        path, source="s\u0000x", staging="st\u0000g"
    ))
    add("source-empty", lambda path, case_dir: base_request(path, source="", staging=""))
    add("unicode-source", lambda path, case_dir: base_request(
        path, source="订阅\u0000\U0001F600", staging="staging_中文"
    ))
    add("sub-neg", lambda path, case_dir: base_request(path, subscriptionId=-5))
    add("now-min", lambda path, case_dir: base_request(path, nowMs=-9223372036854775808))
    add("now-max", lambda path, case_dir: base_request(path, nowMs=9223372036854775807))
    add("chunk-huge", lambda path, case_dir: base_request(
        path, chunkLines=9223372036854775807, chunkSize=9223372036854775807,
        maxVersionRules=9223372036854775807
    ))
    add("types-float", lambda path, case_dir: base_request(
        path, chunkLines=1.5, chunkSize=2.5, subscriptionId=7.0, nowMs=1.0,
        maxVersionRules=3.5
    ))
    add("types-string", lambda path, case_dir: base_request(
        path, enabled="false", chunkLines="1", subscriptionId="8", nowMs="5"
    ))
    add("types-bool-num", lambda path, case_dir: base_request(
        path, enabled=0, subscriptionId=8
    ))
    add("types-bool-neg", lambda path, case_dir: base_request(path, enabled=-1))
    add("types-bool-u64", lambda path, case_dir: base_request(
        path, enabled=18446744073709551615
    ))
    add("types-i64max", lambda path, case_dir: base_request(path, enabled=9223372036854775807))
    add("types-neg-max", lambda path, case_dir: base_request(
        path, enabled=-9223372036854775808
    ))
    add("text-astral", lambda path, case_dir: base_request(
        path, text="||\U0001F600.example^\n||éxample.com^\n||中文.cn^\n"
    ))
    add("text-crlf", lambda path, case_dir: base_request(path, text="||a.com^\r\n||b.com^\r\n"))
    add("text-dup", lambda path, case_dir: base_request(
        path, text="||a.com^\n||a.com^\n||a.com^$badfilter\n||x.com^$badfilter\n"
    ))
    for index, raw in enumerate([
        b"", b"{", b"not json", b"{} x", b"[]", b"null", b"true", b'"x"',
        b'{"dbPath": 1}', b'{"dbPath":"x","text":1}', b'{"a":}', b'{"a":1,}', b"[1,]",
        b"[1 2]", b'{"a" 1}', b'{"a":1 "b":2}', b'{"a":01}', b'{"a":-}', b'{"a":1.}',
        b'{"a":1e}', b'{"a":1e999}', b'{"a":-0}', b'{"a":"\\q"}', b'{"a":"\\u12"}',
        b'{"a":"\\ud800"}', b'{"a":"\\ud800\\u0041"}', b'{"a":"\\udc00"}',
        b'{"a":"\x01"}', b'{"a":"\xff"}', b'{"a":"\\ud83d\\ude00"}',
        b'{"a":' + b"[" * 128 + b"]" * 128 + b"}",
        b'{"a":' + b"[" * 127 + b"]" * 127 + b"}",
        b'{"a":"x"} trailing', b'{"a":"x"}\n', b"\xef\xbb\xbf{}",
    ]):
        add(f"json-{index}", lambda path, case_dir, raw=raw: raw)
    return cases


def run_c_abi(diff: Differential, rust_artifact: Path, cpp_artifact: Path) -> None:
    ref = setup_library(ctypes.CDLL(str(rust_artifact)))
    cpp = setup_library(ctypes.CDLL(str(cpp_artifact)))
    diff.check(
        "rule-import abi",
        ref.diting_rule_import_core_abi_version(),
        cpp.diting_rule_import_core_abi_version(),
    )
    with tempfile.TemporaryDirectory(prefix="diting-phase3-ri-") as temp:
        root = Path(temp)
        hash_dir = root / "hash"
        hash_dir.mkdir()
        hash_db = hash_dir / "test.db"
        make_db(hash_db)
        hash_req = json.dumps(base_request(hash_db), separators=(",", ":")).encode("utf-8")
        hash_raw = call(ref, hash_req)[0]
        known_hash = json.loads(hash_raw[8:])["hash"]

        cases = c_abi_cases()

        def run_case(lib: ctypes.CDLL, label, builder, setup, case_dir: Path):
            path = case_dir / "test.db"
            case_dir.mkdir(parents=True, exist_ok=True)
            if setup is None:
                make_db(path)
            else:
                setup(path)
            request = builder(path, case_dir)
            if isinstance(request, bytes):
                data = request
            else:
                data = json.dumps(request, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
            result = call(lib, data)
            return result, snapshot_db(path)

        for index, (label, builder, setup) in enumerate(cases):
            case_dir = root / f"case_{index:03d}"
            left = run_case(ref, label, builder, setup, case_dir)
            right = run_case(cpp, label, builder, setup, case_dir)
            diff.check(f"rule-import C ABI {label}", left, right)
        for label, overrides in [
            ("known-unchanged", {"knownHash": known_hash, "dbPath": "missing.db"}),
            ("known-unchanged-chunk1", {"knownHash": known_hash, "dbPath": "missing.db",
                                        "chunkLines": 1}),
            ("known-wrong", {"knownHash": "00000000"}),
        ]:
            case_dir = root / f"hash_{label}"
            case_dir.mkdir(parents=True, exist_ok=True)
            db = case_dir / "test.db"
            data = json.dumps(base_request(db, **overrides), separators=(",", ":")).encode("utf-8")
            make_db(db)
            left = call(ref, data)
            left_db = snapshot_db(db)
            make_db(db)
            right = call(cpp, data)
            right_db = snapshot_db(db)
            diff.check(f"rule-import C ABI {label}", (left, left_db), (right, right_db))

        # API edge cases: null pointer, alloc/free, null out_len.
        diff.check(
            "rule-import call out null",
            ref.diting_rule_import_core_call(None, 0, None),
            cpp.diting_rule_import_core_call(None, 0, None),
        )
        ref_zero = ref.diting_rule_import_core_alloc(0)
        cpp_zero = cpp.diting_rule_import_core_alloc(0)
        diff.check("rule-import alloc zero", bool(ref_zero), bool(cpp_zero))
        ref_buf = ref.diting_rule_import_core_alloc(16)
        cpp_buf = cpp.diting_rule_import_core_alloc(16)
        diff.check(
            "rule-import alloc zeroed",
            bool(ref_buf) and ctypes.string_at(ref_buf, 16),
            bool(cpp_buf) and ctypes.string_at(cpp_buf, 16),
        )
        if ref_buf:
            ref.diting_rule_import_core_free(ref_buf, 16)
        if cpp_buf:
            cpp.diting_rule_import_core_free(cpp_buf, 16)


def jni_specs():
    specs = []

    def add(name, request_fn, setup=None):
        specs.append((name, request_fn, setup))

    corpus = (FIXTURE_DIR / "basic.rules.txt").read_text(encoding="utf-8")

    def std_req(db: Path, **overrides):
        return base_request(db, **overrides)

    def write_doc(case_dir: Path, name: str, data: bytes) -> Path:
        path = case_dir / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
        return path

    add("basic", lambda c, d: std_req(d))
    add("basic-disabled", lambda c, d: std_req(d, enabled=False))
    add("basic-sub8", lambda c, d: std_req(d, subscriptionId=8))
    add("basic-corpus", lambda c, d: std_req(d, text=corpus, chunkLines=5, chunkSize=2))
    add("basic-chunk0", lambda c, d: std_req(d, chunkLines=0, chunkSize=0))
    add("basic-missing-sub", lambda c, d: std_req(d, subscriptionId=99))
    add("basic-kind-hosts", lambda c, d: std_req(d, kind="hosts", text="||a.com^\n0.0.0.0 b.com\n"))

    def doc_case(case_dir, db):
        doc = write_doc(case_dir, "doc.txt", BASIC.encode("utf-8"))
        request = std_req(db)
        del request["text"]
        request["documentPath"] = str(doc)
        return request

    add("doc-valid", doc_case)

    def doc_override(case_dir, db):
        doc = write_doc(case_dir, "doc.txt", "||doc.example.com^\n".encode("utf-8"))
        request = std_req(db, text="||ignored.example.com^\n")
        request["documentPath"] = str(doc)
        return request

    add("doc-override-text", doc_override)

    def doc_missing(case_dir, db):
        request = std_req(db)
        del request["text"]
        request["documentPath"] = str(case_dir / "missing.txt")
        return request

    add("doc-missing", doc_missing)

    def doc_missing_result(case_dir, db):
        request = doc_missing(case_dir, db)
        request["resultPath"] = str(case_dir / "out.json")
        return request

    add("doc-missing-result", doc_missing_result)

    def doc_dir(case_dir, db):
        sub = case_dir / "adir"
        sub.mkdir()
        request = std_req(db)
        del request["text"]
        request["documentPath"] = str(sub)
        return request

    add("doc-dir", doc_dir)

    def doc_bad_utf8(case_dir, db):
        doc = write_doc(case_dir, "bad.bin", b"\xff\xfe\x00")
        request = std_req(db)
        del request["text"]
        request["documentPath"] = str(doc)
        return request

    add("doc-bad-utf8", doc_bad_utf8)

    def doc_empty(case_dir, db):
        doc = write_doc(case_dir, "empty.txt", b"")
        request = std_req(db)
        del request["text"]
        request["documentPath"] = str(doc)
        return request

    add("doc-empty", doc_empty)

    def doc_bom(case_dir, db):
        doc = write_doc(case_dir, "bom.txt", b"\xef\xbb\xbf||bom.example.com^\n")
        request = std_req(db)
        del request["text"]
        request["documentPath"] = str(doc)
        return request

    add("doc-bom", doc_bom)

    def doc_unicode(case_dir, db):
        doc = write_doc(case_dir, "文档-中文.txt", "||中文.example.com^\n".encode("utf-8"))
        request = std_req(db)
        del request["text"]
        request["documentPath"] = str(doc)
        return request

    add("doc-unicode", doc_unicode)

    def doc_nul(case_dir, db):
        request = std_req(db)
        del request["text"]
        request["documentPath"] = str(case_dir / "a") + "\u0000b.txt"
        return request

    add("doc-nul-path", doc_nul)
    add("doc-nonstring", lambda c, d: dict(std_req(d), documentPath=123))
    add("doc-null", lambda c, d: dict(std_req(d), documentPath=None))

    def res_case(case_dir, db):
        return dict(std_req(db), resultPath=str(case_dir / "out.json"))

    add("res-valid", res_case)
    add("res-known-wrong", lambda c, d: dict(
        std_req(d, knownHash="00000000", dbPath=str(c / "nope.db")),
        resultPath=str(c / "out.json")
    ))
    add("res-error-answer", lambda c, d: {
        "dbPath": str(d), "resultPath": str(c / "out.json")
    })

    def res_dir(case_dir, db):
        sub = case_dir / "outdir"
        sub.mkdir()
        return dict(std_req(db), resultPath=str(sub))

    add("res-dir", res_dir)
    add("res-missing-parent", lambda c, d: dict(
        std_req(d), resultPath=str(c / "missing" / "out.json")
    ))
    add("res-bad-chars", lambda c, d: dict(
        std_req(d), resultPath=str(c / "bad<name>.json")
    ))
    add("res-empty-path", lambda c, d: dict(std_req(d), resultPath=""))
    add("res-nul-path", lambda c, d: dict(
        std_req(d), resultPath=str(c / "a") + "\u0000b.json"
    ))
    add("res-unicode", lambda c, d: dict(
        std_req(d), resultPath=str(c / "结果-中文.json")
    ))

    def res_same_doc(case_dir, db):
        doc = write_doc(case_dir, "same.txt", BASIC.encode("utf-8"))
        request = std_req(db)
        del request["text"]
        request["documentPath"] = str(doc)
        request["resultPath"] = str(doc)
        return request

    add("res-same-as-doc", res_same_doc)

    def res_both_valid(case_dir, db):
        doc = write_doc(case_dir, "doc.txt", "||both.example.com^\n".encode("utf-8"))
        request = std_req(db)
        del request["text"]
        request["documentPath"] = str(doc)
        request["resultPath"] = str(case_dir / "out.json")
        return request

    add("doc-res-valid", res_both_valid)
    add("res-nonstring", lambda c, d: dict(std_req(d), resultPath=123))
    add("res-relative", lambda c, d: dict(std_req(d), resultPath="rel-out.json"))

    add("missing-dbpath", lambda c, d: {"text": BASIC, "source": "s", "staging": "st"})
    add("missing-text", lambda c, d: {"dbPath": str(d), "source": "s", "staging": "st"})
    add("missing-db-file", lambda c, d: std_req(c / "missing.db"))
    add("dbpath-empty", lambda c, d: std_req(""))
    add("dbpath-dir", lambda c, d: std_req(c))

    def corrupt_setup(case_dir, db):
        make_db(db, schema=False, seed=None)
        db.write_bytes(b"not a database at all" * 10)

    add("corrupt-db", lambda c, d: std_req(d), corrupt_setup)
    add("no-schema", lambda c, d: std_req(d),
        lambda case_dir, db: make_db(db, schema=False, seed=None))
    add("trigger-insert", lambda c, d: std_req(d), trigger_setup(
        "CREATE TRIGGER boom BEFORE INSERT ON block_rule "
        "BEGIN SELECT RAISE(ABORT, 'boom'); END;"
    ))
    add("trigger-update", lambda c, d: std_req(d), trigger_setup(
        "CREATE TRIGGER boom BEFORE UPDATE ON subscription "
        "BEGIN SELECT RAISE(ABORT, 'nope'); END;"
    ))

    def lookup_text_setup(case_dir, db):
        make_db(db, schema=False, seed=None)
        con = sqlite3.connect(db)
        con.executescript(
            "CREATE TABLE block_rule_source (ruleId INTEGER, source TEXT, enabled INTEGER);"
            "CREATE TABLE subscription (id INTEGER PRIMARY KEY, enabled);"
            "INSERT INTO subscription (id, enabled) VALUES (7, 'abc');"
        )
        con.commit()
        con.close()

    add("lookup-text", lambda c, d: std_req(d), lookup_text_setup)
    for label, raw in [
        ("json-empty", b""), ("json-brace", b"{"), ("json-notjson", b"not json"),
        ("json-trailing", b"{} x"), ("json-array", b"[]"), ("json-null", b"null"),
        ("json-number", b"123"), ("json-string", b'"x"'),
        ("json-bad-escape", b'{"a":"\\q"}'),
        ("json-lone-surrogate", b'{"a":"\\ud800"}'),
        ("json-invalid-utf8", b'{"a":"\xff"}'), ("json-control", b'{"a":"\x01"}'),
        ("json-number-range", b'{"a":1e999}'),
        ("json-deep", b'{"a":' + b"[" * 128 + b"]" * 128 + b"}"),
    ]:
        add(label, lambda c, d, raw=raw: raw)
    add("null-request", lambda c, d: None)
    return specs


def run_jni(
    diff: Differential,
    class_dir: Path,
    rust_artifact: Path,
    cpp_artifact: Path,
) -> None:
    specs = jni_specs()
    with tempfile.TemporaryDirectory(prefix="diting-phase3-ri-jni-") as temp:
        root = Path(temp)
        prepared = []
        for index, (name, request_fn, setup) in enumerate(specs):
            case_dir = root / f"case_{index:03d}"
            case_dir.mkdir()
            db = case_dir / "test.db"
            if setup is None:
                make_db(db)
            else:
                setup(case_dir, db)
            request = request_fn(case_dir, db)
            if request is None:
                data = None
            elif isinstance(request, bytes):
                data = request
            else:
                data = json.dumps(request, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
            prepared.append((name, case_dir, db, setup, request_fn, data))

        def lines():
            result = []
            for index, (_name, _case_dir, _db, _setup, _request_fn, data) in enumerate(prepared):
                token = "null" if data is None else b64(data)
                result.append(f"case{index:03d}\truleImportCall\t{token}")
            return result

        def snapshot_all():
            snapshots = {}
            for index, (_name, case_dir, db, _setup, _request_fn, _data) in enumerate(prepared):
                files = {}
                for path in sorted(case_dir.rglob("*")):
                    if not path.is_file():
                        continue
                    relative = str(path.relative_to(case_dir)).replace("\\", "/")
                    if relative == "test.db" or relative.endswith(("-wal", "-shm", "-journal")):
                        continue
                    files[relative] = path.read_bytes()
                rel_out = root / "rel-out.json"
                snapshots[index] = {
                    "db": snapshot_db(db),
                    "files": files,
                    "rel": rel_out.read_bytes() if rel_out.exists() else None,
                }
            return snapshots

        def reset_all():
            rel_out = root / "rel-out.json"
            if rel_out.exists():
                rel_out.unlink()
            for _name, case_dir, db, setup, request_fn, _data in prepared:
                for path in list(case_dir.iterdir()):
                    if path.is_dir():
                        shutil.rmtree(path, ignore_errors=True)
                    else:
                        path.unlink()
                for suffix in ("-wal", "-shm", "-journal"):
                    candidate = Path(str(db) + suffix)
                    if candidate.exists():
                        candidate.unlink()
                if setup is None:
                    make_db(db)
                else:
                    setup(case_dir, db)
                request_fn(case_dir, db)

        rust_out = run_java_lines(class_dir, rust_artifact, lines(), cwd=root)
        rust_snap = snapshot_all()
        reset_all()
        cpp_out = run_java_lines(class_dir, cpp_artifact, lines(), cwd=root)
        cpp_snap = snapshot_all()
        diff.check("rule-import JNI line count", len(rust_out), len(cpp_out))
        for index in range(max(len(rust_out), len(cpp_out))):
            left = rust_out[index] if index < len(rust_out) else "<missing>"
            right = cpp_out[index] if index < len(cpp_out) else "<missing>"
            label = specs[index][0] if index < len(specs) else f"line {index}"
            diff.check(f"rule-import JNI response {label}", left, right)
            diff.check(
                f"rule-import JNI state {label}",
                rust_snap.get(index),
                cpp_snap.get(index),
            )
