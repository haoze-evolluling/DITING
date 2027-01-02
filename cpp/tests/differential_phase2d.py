#!/usr/bin/env python3
"""Differential harness for diting-dns-config-core (phase 2d).

Compares the Rust reference cdylib and the C++ host library byte-for-byte over the
binary `DDC1` wire FFI.

    cargo build -p diting-dns-config-core
    cmake -S cpp -B cpp/build-host -G Ninja -DCMAKE_BUILD_TYPE=Release -DDITING_BUILD_TESTS=OFF
    cmake --build cpp/build-host
    python cpp/tests/differential_phase2d.py
"""

from __future__ import annotations

import random
import sys

from phase2d_diff_support import *


def tunnel_cases(compare: Differential) -> None:
    canonical = tunnel_payload()
    check_headers(compare, "tunnel-canonical", canonical, ("tunnel", "server", "providers", "upstreams"))
    for length in range(len(canonical)):
        compare.compare(f"tunnel-truncate-{length}", "tunnel", canonical[:length])
    compare.compare("tunnel-trailing", "tunnel", canonical + b"\x00\xffgarbage")

    for flags in (0, 1, 2, 0x10, 0x20, 0x40, 0x60, 0x80, 0xFF):
        for connection_flags in (0, 1, 2, 0xFF):
            compare.compare(
                f"tunnel-flags-{flags}-{connection_flags}",
                "tunnel",
                tunnel_payload(flags=flags, connection_flags=connection_flags),
            )

    for mode in ("single", "smart_prediction", "parallel_race", "primary_backup", "SINGLE", "", " turbo ", "模式"):
        compare.compare(f"tunnel-mode-{mode}", "tunnel", tunnel_payload(mode=mode))

    for ids in (
        (),
        ("preset_alidns_dns",),
        ("preset_cloudflare_doh",),
        ("preset_alidns_dns", "preset_dnspod_dns"),
        ("preset_dnspod_dns", "preset_dnspod_dns"),
        ("missing", "preset_cloudflare_doh", "missing"),
        ("preset_alidns_dns", "preset_alidns_dns", "preset_alidns_dns"),
    ):
        for mode in ("smart_prediction", "parallel_race", "primary_backup"):
            compare.compare(
                f"tunnel-race-{mode}-{len(ids)}-{ids[:1]}",
                "tunnel",
                tunnel_payload(mode=mode, smart=ids, parallel=ids, primary=ids),
            )

    for selected in (
        "preset_alidns_dns",
        "preset_dnspod_dns",
        "preset_cloudflare_doh",
        "gone",
        "",
        " user_1 ",
    ):
        compare.compare(f"tunnel-selected-{selected}", "tunnel", tunnel_payload(selected=selected))

    provider_json_cases: list[str | bytes | None] = [
        None,
        "",
        "not json",
        "{}",
        "[]",
        "[1,2]",
        '[{"id":"user_1","name":"自建 DoT","protocol":"DOT","url":"","host":"dot.example","port":853}]',
        '[{"id":"preset_alidns_dns","name":"覆盖","protocol":"DOT","url":"","host":"o.example","port":853}]',
        '[{"id":"a","name":"A","protocol":"DOH","url":"https://x/q","host":"h","port":443}]',
        '[{"id":"a","name":"A","protocol":"doh","url":"  https://x/q  ","host":"h","port":99999}]',
        '[{"id":"a","name":"A","protocol":"DOH","url":"HTTPS://x/q","port":4294967295}]',
        '[{"id":"a","name":"A","protocol":"DOH","url":"https://x/q","port":4294967299}]',
        '[{"id":"a","name":"A","protocol":"DOH","url":"http://x/q","port":443}]',
        '[{"id":"a","name":"A","protocol":"DOH","url":"https://x/q","port":9223372036854775808}]',
        '[{"id":"a","name":"A","protocol":"DOH","url":"https://x/q","port":853.0}]',
        '[{"id":"a","name":"A","protocol":"DOH","url":"https://x/q","port":"853"}]',
        '[{"id":"a","name":"A","protocol":"DOH","url":"https://x/q","port":true}]',
        '[{"id":"a","name":"A","protocol":"DOH","url":"https://x/q","port":null}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":0}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":-1}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":65535}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":65536}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":4294967295}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":4294967296}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"  h  ","port":53}]',
        '[{"id":" a ","name":" A ","protocol":"DOT","host":"h","port":53}]',
        '[{"id":"","name":"A","protocol":"DOT","host":"h","port":53}]',
        '[{"id":"a","name":"","protocol":"DOT","host":"h","port":53}]',
        '[{"id":1,"name":"A","protocol":"DOT","host":"h","port":53}]',
        '[{"id":"a","name":"A","protocol":"QUIC","host":"h","port":53}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"   ","port":53}]',
        '[{"id":"a","name":"A\\"b\\\\c\\n\\u0001中","protocol":"DOT","host":"h","port":53}]',
        '[{"id":"dup","name":"first","protocol":"DOT","host":"a","port":53},{"id":"dup","name":"second","protocol":"DOT","host":"b","port":853}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":53},{"id":"a","name":"A","protocol":"DOT","host":"h","port":53}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":53},1,null,"x"]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":1e999}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":01}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":53,}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":53,"port":853}]',
        '{"id":"a"}',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":53}] trailing',
        ' [ { "id" : "a" , "name" : "A" , "protocol" : "DOT" , "host" : "h" , "port" : 53 } ] ',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":53}]',
        b"\xff\xfe",
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":53}]'.encode("utf-16"),
    ]
    for index, raw in enumerate(provider_json_cases):
        for selected in ("preset_alidns_dns", "user_1", "a", "dup"):
            compare.compare(
                f"tunnel-user-providers-{index}-{selected}",
                "tunnel",
                tunnel_payload(selected=selected, user_providers=raw),
            )
    compare.compare(
        "tunnel-user-only-catalog",
        "tunnel",
        tunnel_payload(
            providers=[],
            selected="user_1",
            user_providers='[{"id":"user_1","name":"自建","protocol":"DOT","host":"dot.example","port":853}]',
        ),
    )
    compare.compare(
        "tunnel-no-catalog",
        "tunnel",
        tunnel_payload(providers=[], selected="gone"),
    )

    bootstrap_json_cases: list[str | bytes | None] = [
        None,
        "",
        "not json",
        "{}",
        "[]",
        '[{"id":"","name":"","ip":"9.9.9.9","enabled":true}]',
        '[{"id":"off","name":"关","ip":"1.2.3.4","enabled":false}]',
        '[{"id":"c1","name":"自建","ip":"5.6.7.8"}]',
        '[{"id":"c1","name":"自建","ip":" 5.6.7.8 ","enabled":"false"}]',
        '[{"id":"c1","name":"自建","ip":"5.6.7.8","enabled":0}]',
        '[{"id":"c1","name":"自建","ip":"5.6.7.8","enabled":null}]',
        '[{"id":"a","name":"A","ip":"   "},{"id":"b","name":"B"},1]',
        '[{"id":"","name":"","ip":" 9.9.9.9 "}]',
        '[{"id":"x","name":"X","ip":"1.1.1.1"},{"id":"x","name":"Y","ip":"2.2.2.2"}]',
        '[{"id":"x","name":"a\\"b\\\\c\\n\\u0001中","ip":"3.3.3.3"}]',
        '[{"ip":"1.1.1.1"}]',
        '[{"id":1,"name":2,"ip":"1.1.1.1"}]',
        '{"ip":"1.1.1.1"}',
        b"\xff",
    ]
    for index, raw in enumerate(bootstrap_json_cases):
        for enabled in (0, 1):
            for preset_ids in ((), ("preset_alidns",), ("preset_volcengine", "preset_alidns"), ("missing",)):
                compare.compare(
                    f"tunnel-bootstrap-{index}-{enabled}-{len(preset_ids)}",
                    "tunnel",
                    tunnel_payload(
                        flags=enabled | 0x12,
                        bootstrap_custom=raw,
                        bootstrap_preset_ids=preset_ids,
                    ),
                )

    for block in ("nxdomain", "nodata", "refused", "zero_address", "", "NODATA", "zero-address"):
        compare.compare(f"tunnel-block-{block}", "tunnel", tunnel_payload(block=block))

    for ttl in (-2147483648, 0, 1, 9, 10, 11, 499, 500, 501, 2147483647):
        compare.compare(f"tunnel-ttl-{ttl}", "tunnel", tunnel_payload(ttl=ttl))
    for threshold, window, nxdomain in (
        (-2147483648, -2147483648, -2147483648),
        (0, 0, 0),
        (1, 9, 59),
        (2, 10, 60),
        (3, 11, 61),
        (99, 299, 3599),
        (100, 300, 3600),
        (101, 301, 3601),
        (2147483647, 2147483647, 2147483647),
    ):
        compare.compare(
            f"tunnel-dynamic-{threshold}-{window}-{nxdomain}",
            "tunnel",
            tunnel_payload(threshold=threshold, window=window, nxdomain=nxdomain),
        )
    for conn_rate, conn_burst in (
        (-2147483648, -2147483648),
        (0, 0),
        (4, 9),
        (5, 10),
        (6, 11),
        (999, 1999),
        (1000, 2000),
        (1001, 2001),
        (2147483647, 2147483647),
    ):
        compare.compare(
            f"tunnel-connection-{conn_rate}-{conn_burst}",
            "tunnel",
            tunnel_payload(
                flags=0x13, connection_flags=1, conn_rate=conn_rate, conn_burst=conn_burst
            ),
        )

    for providers in (
        [],
        DEFAULT_PROVIDERS[:1],
        DEFAULT_PROVIDERS + DEFAULT_PROVIDERS[:1],
        [("p", "名\"\\\n\u0001中", "DOT", "", "h:853", 853)],
        [("preset_alidns_dns", "First", "DNS", "", "1.1.1.1", 53),
         ("preset_alidns_dns", "Last", "DNS", "", "2.2.2.2", 53)],
        [("preset_alidns_dns", "Only", "DOH", "https://x/q", "", 53)],
    ):
        for selected in ("preset_alidns_dns", "preset_cloudflare_doh", "p", "gone"):
            compare.compare(
                f"tunnel-preset-providers-{len(providers)}-{selected}",
                "tunnel",
                tunnel_payload(providers=providers, selected=selected),
            )

    for bootstrap in ([], DEFAULT_BOOTSTRAP, DEFAULT_BOOTSTRAP + DEFAULT_BOOTSTRAP[:1]):
        compare.compare(
            f"tunnel-preset-bootstrap-{len(bootstrap)}",
            "tunnel",
            tunnel_payload(bootstrap=bootstrap, bootstrap_preset_ids=("preset_alidns",)),
        )


def server_cases(compare: Differential) -> None:
    canonical = server_payload()
    check_headers(compare, "server-canonical", canonical, ("tunnel", "server", "providers", "upstreams"))
    for length in range(len(canonical)):
        compare.compare(f"server-truncate-{length}", "server", canonical[:length])
    compare.compare("server-trailing", "server", canonical + b"\x00\xffgarbage")

    for flags in (0, 1, 2, 4, 8, 0x10, 0x20, 0x40, 0x7F, 0xFF):
        compare.compare(f"server-flags-{flags}", "server", server_payload(flags=flags))

    for mode in ("single", "smart_prediction", "parallel_race", "primary_backup", "SINGLE", "", "模式"):
        compare.compare(f"server-mode-{mode}", "server", server_payload(mode=mode))

    for ids in (
        (),
        ("preset_alidns_dns",),
        ("preset_cloudflare_doh",),
        ("preset_alidns_dns", "preset_dnspod_dns"),
        ("preset_dnspod_dns", "preset_dnspod_dns"),
        ("missing", "preset_cloudflare_doh", "missing"),
    ):
        for mode in ("smart_prediction", "parallel_race", "primary_backup"):
            compare.compare(
                f"server-race-{mode}-{len(ids)}-{ids[:1]}",
                "server",
                server_payload(mode=mode, smart=ids, parallel=ids, primary=ids),
            )

    for selected in (
        "preset_alidns_dns",
        "preset_cloudflare_doh",
        "gone",
        "",
        " custom_doh ",
    ):
        compare.compare(f"server-selected-{selected}", "server", server_payload(selected=selected))

    for port in (-2147483648, -1, 0, 53, 65535, 65536, 2147483647):
        compare.compare(f"server-port-{port}", "server", server_payload(port=port))

    for preset in ("", "conservative", "balanced", "high_hit_rate", "unknown", "BALANCED", " high_hit_rate "):
        compare.compare(f"server-cache-{preset}", "server", server_payload(cache_preset=preset))

    for block in ("nxdomain", "nodata", "refused", "zero_address", "", "NODATA"):
        compare.compare(f"server-block-{block}", "server", server_payload(block=block))

    for threshold, window, nxdomain in (
        (-2147483648, -2147483648, -2147483648),
        (1, 9, 59),
        (2, 10, 60),
        (100, 300, 3600),
        (101, 301, 3601),
        (2147483647, 2147483647, 2147483647),
    ):
        compare.compare(
            f"server-dynamic-{threshold}-{window}-{nxdomain}",
            "server",
            server_payload(threshold=threshold, window=window, nxdomain=nxdomain),
        )

    upstream_json_cases: list[str | bytes | None] = [
        None,
        "",
        "not json",
        "{}",
        "[]",
        '[{"id":"custom_doh","name":"自定义 DoH","address":"https://dns.example/dns-query","port":443,"protocol":"DOH"}]',
        '[{"id":"custom_bad","name":"坏","address":"http://x","port":443,"protocol":"DOH"}]',
        '[{"id":"custom_udp","name":"UDP","address":"9.9.9.9","port":5353,"protocol":"DNS"}]',
        '[{"id":"custom_unknown","name":"未知","address":"9.9.9.9","port":53,"protocol":"QUIC"}]',
        '[{"id":"custom_doh","name":"DOH","address":"HTTPS://x/q","protocol":"doh","port":99999}]',
        '[{"id":"custom_doh","name":"DOH","address":"https://x/q","protocol":"DOH","port":9223372036854775808}]',
        '[{"id":"custom_doh","name":"DOH","address":"https://x/q","protocol":"DOH","port":2147483648}]',
        '[{"id":"custom_doh","name":"DOH","address":"https://x/q","protocol":"DOH","port":-1}]',
        '[{"id":"custom_doh","name":"DOH","address":"  https://x/q  ","protocol":"DOH","port":443}]',
        '[{"id":"custom_dot","name":"DOT","address":" dot.example ","port":853,"protocol":"DOT"}]',
        '[{"id":"custom_plain","name":"Plain","address":"[2001:db8::1]","port":53}]',
        '[{"id":" a ","name":" N ","address":" h ","port":53,"protocol":"DNS"}]',
        '[{"id":"","name":"N","address":"h","port":53}]',
        '[{"id":"a","name":"","address":"h","port":53}]',
        '[{"id":"a","name":"N","address":"","port":53}]',
        '[{"id":"a","name":"N","address":"h","port":0}]',
        '[{"id":"a","name":"N","address":"h","port":-1}]',
        '[{"id":"a","name":"N","address":"h","port":65535}]',
        '[{"id":"a","name":"N","address":"h","port":65536}]',
        '[{"id":"a","name":"N","address":"h","port":4294967295}]',
        '[{"id":"a","name":"N","address":"h","port":4294967296}]',
        '[{"id":"a","name":"N","address":"h","port":1.5}]',
        '[{"id":"a","name":"N","address":"h","port":true}]',
        '[{"id":"a","name":"N","address":"h","port":null}]',
        '[{"id":"a","name":"N","address":"h","port":53,"port":853}]',
        '[{"id":"dup","name":"first","address":"a","port":53},{"id":"dup","name":"second","address":"b","port":853}]',
        '[{"id":"a","name":"a\\"b\\\\c\\n\\u0001中","address":"h","port":53}]',
        '[{"id":"a","name":"N","address":"h","port":53},1,null,"x"]',
        '[{"id":"a","name":"N","address":"h","port":1e999}]',
        '{"id":"a"}',
        b"\xff\xfe",
    ]
    for index, raw in enumerate(upstream_json_cases):
        for selected in ("preset_alidns_dns", "custom_doh", "custom_udp", "a", "dup"):
            compare.compare(
                f"server-custom-upstreams-{index}-{selected}",
                "server",
                server_payload(selected=selected, custom_upstreams=raw),
            )
    compare.compare(
        "server-no-catalog",
        "server",
        server_payload(upstreams=[]),
    )
    compare.compare(
        "server-preset-fallback-first",
        "server",
        server_payload(
            upstreams=[("other", "Other", "DNS", "9.9.9.9", 53), ("another", "A", "DNS", "1.1.1.1", 53)],
            selected="gone",
        ),
    )
    compare.compare(
        "server-custom-only-catalog",
        "server",
        server_payload(
            upstreams=[],
            selected="custom_only",
            custom_upstreams='[{"id":"custom_only","name":"C","address":"9.9.9.9","port":5353}]',
        ),
    )
    compare.compare(
        "server-custom-overrides-preset",
        "server",
        server_payload(
            selected="preset_alidns_dns",
            custom_upstreams='[{"id":"preset_alidns_dns","name":"Override","address":"9.9.9.9","port":5353,"protocol":"DOT"}]',
        ),
    )
    compare.compare(
        "server-duplicate-custom-reverse",
        "server",
        server_payload(
            selected="dup",
            custom_upstreams='[{"id":"dup","name":"first","address":"a","port":53},{"id":"dup","name":"second","address":"b","port":853}]',
        ),
    )

    for rate, burst, ipv4, ipv6, exempt in (
        (-2147483648, -2147483648, -2147483648, -2147483648, ""),
        (0, 0, 0, 0, "   "),
        (20, 40, 24, 56, "192.168.0.1,10.0.0.0/8"),
        (1, 1, 1, 1, " a , , b ,  c  "),
        (1, 1, 1, 1, ",,,"),
        (1, 1, 1, 1, " 中文 , \t, 1.1.1.1 "),
        (2147483647, 2147483647, 2147483647, 2147483647, "x"),
        (1, 1, 1, 1, "\u3000a\u3000,\u00a0b\u00a0"),
    ):
        compare.compare(
            f"server-rate-{rate}-{burst}-{ipv4}-{ipv6}",
            "server",
            server_payload(
                flags=0x7F,
                rate=rate,
                burst=burst,
                ipv4_prefix=ipv4,
                ipv6_prefix=ipv6,
                exempt=exempt,
            ),
        )
    compare.compare(
        "server-exempt-invalid-utf8",
        "server",
        server_payload(exempt=b"\xff\xfe"),
    )

    for upstreams in (
        [],
        DEFAULT_UPSTREAMS[:1],
        DEFAULT_UPSTREAMS + DEFAULT_UPSTREAMS[:1],
        [("u", "名\"\\\n\u0001中", "DOT", "dot.example", 853)],
        [("preset_alidns_dns", "First", "DNS", "1.1.1.1", 53),
         ("preset_alidns_dns", "Last", "DNS", "2.2.2.2", 53)],
    ):
        for selected in ("preset_alidns_dns", "preset_cloudflare_doh", "u", "gone"):
            compare.compare(
                f"server-preset-upstreams-{len(upstreams)}-{selected}",
                "server",
                server_payload(upstreams=upstreams, selected=selected),
            )


def provider_cases(compare: Differential) -> None:
    for protocol in ("DNS", "DOH", "DOT", "dns", "doh", "Dot", "QUIC", "", " DNS "):
        for address in (
            " https://dns.example/query ",
            "HTTPS://DNS.EXAMPLE/query",
            "dot.example.com:8853",
            "dns.example.com",
            "dot.example.com:abc",
            ":53",
            "::1",
            "[::1]:853",
            "host:0",
            "host:-1",
            "host:+53",
            "host:2147483647",
            "host:2147483648",
            "host: 53",
            "host:53 ",
            "host:",
            "host:53:54",
            "  ",
            "例子.测试:853",
            "host:00053",
        ):
            compare.compare(
                f"split-{protocol}-{address}",
                "providers",
                providers_payload(0, w_str(protocol) + w_str(address)),
            )
    for length in range(1, 20):
        full = providers_payload(0, w_str("DOT") + w_str("dot.example:8853"))
        compare.compare(f"split-truncate-{length}", "providers", full[:length])

    raw_cases: list[str | bytes | None] = [
        None,
        "",
        "not json",
        "{}",
        "[]",
        '[{"id":"a","name":"A","protocol":"DOT","url":"","host":"h","port":853}]',
        '[{"id":"a","name":"A","protocol":"DOH","url":"HTTPS://x.test/q","host":"","port":0}]',
        '[{"id":"a","name":"A","protocol":"DOH","url":"https://x.test/q","port":853}]',
        '[{"id":"a","name":"A","protocol":"DOH","url":"https://x.test/q"}]',
        '[{"id":"a","name":"A","protocol":"DOH","url":"http://x","port":853}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":853}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h"}]',
        '[{"id":"a","name":"A","protocol":"DNS","host":"h"}]',
        '[{"id":"a","name":"A","protocol":"dns","host":"h"}]',
        '[{"id":"a","name":"A","protocol":"QUIC","host":"h","port":53}]',
        '[{"id":"a","name":"A","host":"h","port":53}]',
        '[{"id":"","name":"A","protocol":"DOT","host":"h","port":53}]',
        '[{"id":"a","name":"","protocol":"DOT","host":"h","port":53}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"  h  ","port":53}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"","port":53}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":0}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":-1}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":65535}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":65536}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":4294967295}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":4294967299}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":9223372036854775808}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":1e3}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":"53"}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":true}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":null}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":53,"port":853}]',
        '[{"id":"a","name":"A\\"b\\\\c\\n\\u0001中","protocol":"DOT","host":"h","port":53}]',
        '[{"id":"dup","name":"first","protocol":"DOT","host":"a","port":53},{"id":"dup","name":"second","protocol":"DOT","host":"b","port":853}]',
        '[{"id":"a","name":"A","protocol":"DOT","host":"h","port":53},1,null,"x"]',
        b"\xff",
    ]
    for index, raw in enumerate(raw_cases):
        compare.compare(f"parse-providers-{index}", "providers", providers_payload(1, w_opt(raw)))

    for rows in (
        [],
        [("user_1", "自建 DoH", "DOH", "https://dns.example/query", "", 853)],
        [("user_1", "名\"\\\n\u0001中", "DOT", "", "dot.example", 853)],
        [("a", "", "DNS", "", "", 0)],
        [("a", "A", "QUIC", "", "", -2147483648)],
        [("a", "A", "DOH", "url", "host", 2147483647)],
        [("a", "A", "DNS", "u", "h", -1), ("a", "B", "DOT", "u2", "h2", 65536)],
    ):
        compare.compare(
            f"encode-providers-{len(rows)}",
            "providers",
            providers_payload(2, w_providers(rows)),
        )
    encode_canonical = providers_payload(2, w_providers([("user_1", "自建 DoH", "DOH", "https://dns.example/query", "", 853)]))
    for length in range(1, len(encode_canonical)):
        compare.compare(f"encode-providers-truncate-{length}", "providers", encode_canonical[:length])

    existing = [
        ("user_1", "旧名", "DOT", "", "old", 853),
        ("user_2", "保留", "DNS", "", "1.1.1.1", 53),
    ]
    for rows in ([], existing, [("dup", "first", "DNS", "", "a", 53), ("dup", "second", "DNS", "", "b", 53)]):
        for id_value, name, protocol, address in (
            ("user_1", " 新名 ", "DOT", "new.example:853"),
            ("user_3", "新增", "DOH", "https://x/q"),
            ("", "  ", "DNS", "h:53"),
            ("dup", " replaced ", "QUIC", " 1.1.1.1 "),
            ("user_1", "名", "DOH", "https://x/q"),
        ):
            compare.compare(
                f"upsert-{len(rows)}-{id_value}-{protocol}",
                "providers",
                providers_payload(
                    3,
                    w_providers(rows) + w_str(id_value) + w_str(name) + w_str(protocol) + w_str(address),
                ),
            )

    for host in ("1.1.1.1", "::1", "[::1]", "", "host:53", "例.子", "[::1"):
        for port in (-2147483648, -1, 0, 53, 853, 2147483647):
            compare.compare(
                f"join-{host}-{port}",
                "providers",
                providers_payload(4, w_str(host) + w_i32(port)),
            )

    bootstrap_raw_cases: list[str | bytes | None] = [
        None,
        "",
        "not json",
        "{}",
        "[]",
        '[{"id":"","name":"","ip":"9.9.9.9","enabled":true}]',
        '[{"id":"c1","name":"自建","ip":" 5.6.7.8 "}]',
        '[{"id":"off","name":"关","ip":"1.2.3.4","enabled":false}]',
        '[{"id":"c1","name":"自建","ip":"5.6.7.8","enabled":"false"}]',
        '[{"id":"c1","name":"自建","ip":"5.6.7.8","enabled":0}]',
        '[{"id":"a","name":"A","ip":"   "},{"id":"b","name":"B"},1]',
        '[{"id":"x","name":"X","ip":"1.1.1.1"},{"id":"x","name":"Y","ip":"2.2.2.2"}]',
        '[{"id":"x","name":"a\\"b\\\\c\\n\\u0001中","ip":"3.3.3.3"}]',
        '[{"ip":"1.1.1.1"}]',
        '[{"id":1,"name":2,"ip":"1.1.1.1"}]',
        '{"ip":"1.1.1.1"}',
        b"\xff",
    ]
    for index, raw in enumerate(bootstrap_raw_cases):
        compare.compare(f"parse-bootstrap-{index}", "providers", providers_payload(5, w_opt(raw)))

    for rows in (
        [],
        [("custom_9.9.9.9", "9.9.9.9", "9.9.9.9", 0)],
        [("custom_9.9.9.9", "9.9.9.9", "9.9.9.9", 1)],
        [("a", "A", "1.1.1.1", 2)],
        [("a", "A", "1.1.1.1", 255)],
        [("a", "名\"\\\n\u0001中", "1.1.1.1", 1)],
    ):
        compare.compare(
            f"encode-bootstrap-{rows[0][3] if rows else 'empty'}",
            "providers",
            providers_payload(6, w_bootstrap_rows(rows)),
        )

    for payload in (
        providers_payload(7),
        providers_payload(255),
        providers_payload(1),
        providers_payload(1, w_u32(NONE_LEN)),
        providers_payload(1, w_u32(5) + b"abc"),
        providers_payload(1, w_u32(5) + b"abcde\x00"),
        providers_payload(0),
        providers_payload(0, w_str("DOT")),
        providers_payload(2),
        providers_payload(3),
        providers_payload(4, w_str("h")),
        providers_payload(5),
        providers_payload(6),
        providers_payload(6, w_u32(0xFFFFFFFF)),
        providers_payload(6, w_u32(1) + w_str("a") + w_str("b") + w_str("c")),
    ):
        compare.compare(f"providers-malformed-{payload.hex()}", "providers", payload)


def upstream_cases(compare: Differential) -> None:
    raw_cases: list[str | bytes | None] = [
        None,
        "",
        "not json",
        "{}",
        "[]",
        '[{"id":"custom_doh","name":"自定义 DoH","address":"https://dns.example/dns-query","port":443,"protocol":"DOH"}]',
        '[{"id":"custom_bad","name":"坏地址","address":"http://x","port":443,"protocol":"DOH"}]',
        '[{"id":"custom_udp","name":"自定义 UDP","address":"9.9.9.9","port":5353,"protocol":"DNS"}]',
        '[{"id":"custom_unknown","name":"未知协议","address":"9.9.9.9","port":53,"protocol":"QUIC"}]',
        '[{"id":"a","name":"A","address":"https://x/q","port":99999,"protocol":"doh"}]',
        '[{"id":"a","name":"A","address":"https://x/q","port":9223372036854775808,"protocol":"DOH"}]',
        '[{"id":"a","name":"A","address":"https://x/q","port":2147483648,"protocol":"DOH"}]',
        '[{"id":"a","name":"A","address":"https://x/q","port":-1,"protocol":"DOH"}]',
        '[{"id":"a","name":"A","address":"h","port":0}]',
        '[{"id":"a","name":"A","address":"h","port":-1}]',
        '[{"id":"a","name":"A","address":"h","port":65535}]',
        '[{"id":"a","name":"A","address":"h","port":65536}]',
        '[{"id":"a","name":"A","address":"h","port":4294967295}]',
        '[{"id":"a","name":"A","address":"h","port":4294967299}]',
        '[{"id":"a","name":"A","address":"h","port":1e3}]',
        '[{"id":"a","name":"A","address":"h","port":"53"}]',
        '[{"id":"a","name":"A","address":"h","port":true}]',
        '[{"id":"a","name":"A","address":"h","port":null}]',
        '[{"id":"a","name":"A","address":" h ","port":53}]',
        '[{"id":" a ","name":" N ","address":" h ","port":53}]',
        '[{"id":"","name":"N","address":"h","port":53}]',
        '[{"id":"a","name":"","address":"h","port":53}]',
        '[{"id":"a","name":"N","address":"","port":53}]',
        '[{"id":"a","name":"A","address":"h","port":53,"port":853}]',
        '[{"id":"a","name":"A\\"b\\\\c\\n\\u0001中","address":"h","port":53}]',
        '[{"id":"dup","name":"first","address":"a","port":53},{"id":"dup","name":"second","address":"b","port":853}]',
        '[{"id":"a","name":"A","address":"h","port":53},1,null,"x"]',
        b"\xff",
    ]
    for index, raw in enumerate(raw_cases):
        compare.compare(f"parse-upstreams-{index}", "upstreams", upstreams_payload(0, w_opt(raw)))

    for rows in (
        [],
        [("custom_x", "X", "DOT", "dot.example", 853)],
        [("a", "名\"\\\n\u0001中", "DOH", "https://x/q", 443)],
        [("a", "", "DNS", "", 0)],
        [("a", "A", "QUIC", "h", -2147483648)],
        [("a", "A", "DOT", "h", 2147483647)],
        [("a", "A", "DNS", "h", -1), ("a", "B", "DOT", "h2", 65536)],
    ):
        compare.compare(
            f"encode-upstreams-{len(rows)}",
            "upstreams",
            upstreams_payload(1, w_upstreams(rows)),
        )
    encode_canonical = upstreams_payload(1, w_upstreams([("custom_x", "X", "DOT", "dot.example", 853)]))
    for length in range(1, len(encode_canonical)):
        compare.compare(f"encode-upstreams-truncate-{length}", "upstreams", encode_canonical[:length])

    validate_cases: list[tuple[str, str, str, int]] = [
        ("", "DNS", "1.1.1.1", 53),
        ("   ", "DNS", "1.1.1.1", 53),
        ("x", "DNS", "  ", 53),
        ("x", "DNS", "1.1.1.1", 0),
        ("x", "DNS", "1.1.1.1", -1),
        ("x", "DNS", "1.1.1.1", 65535),
        ("x", "DNS", "1.1.1.1", 65536),
        ("x", "DOT", "dot.example.com", 853),
        ("x", "DOT", "  dot.example.com  ", 853),
        ("x", "DOT", "dot.example.com:853", 853),
        ("x", "DOT", "2001:db8::1", 853),
        ("x", "DOT", "[2001:db8::1]", 853),
        ("x", "DOT", "[2001:db8::1]:853", 853),
        ("x", "DOT", "::", 853),
        ("x", "DOT", "::1", 853),
        ("x", "DOT", "1::", 853),
        ("x", "DOT", "1:2:3:4:5:6:7:8", 853),
        ("x", "DOT", "1:2:3:4:5:6:7::", 853),
        ("x", "DOT", "::1:2:3:4:5:6:7", 853),
        ("x", "DOT", "1:2:3:4:5:6:7:8:9", 853),
        ("x", "DOT", "1::2::3", 853),
        ("x", "DOT", ":::", 853),
        ("x", "DOT", "1:::", 853),
        ("x", "DOT", ":::1", 853),
        ("x", "DOT", ":1:2:3:4:5:6:7", 853),
        ("x", "DOT", "1:2:3:4:5:6:7:", 853),
        ("x", "DOT", "::ffff:192.0.2.1", 853),
        ("x", "DOT", "::ffff:999.1.1.1", 853),
        ("x", "DOT", "::ffff:1.2.3", 853),
        ("x", "DOT", "::ffff:01.2.3.4", 853),
        ("x", "DOT", "::ffff:192.0.2.1:1", 853),
        ("x", "DOT", "1:2:3:4:5:6:192.0.2.1", 853),
        ("x", "DOT", "1:2:3:4:5:6:7:192.0.2.1", 853),
        ("x", "DOT", "1:2:3:4:5:192.0.2.1", 853),
        ("x", "DOT", "1::192.0.2.1", 853),
        ("x", "DOT", "::192.0.2.1", 853),
        ("x", "DOT", "192.0.2.1::", 853),
        ("x", "DOT", "2001:db8::1%eth0", 853),
        ("x", "DOT", "2001:db8::1 ", 853),
        ("x", "DOT", "0001::", 853),
        ("x", "DOT", "00001::", 853),
        ("x", "DOT", "ABCD::EF", 853),
        ("x", "DOT", "not:hextet:here", 853),
        ("x", "DOT", "1.2.3.4", 853),
        ("x", "DOT", "1.2.3.4:53", 853),
        ("x", "DOT", "host.example", 853),
        ("x", "DOH", "dns.example.com", 443),
        ("x", "DOH", "https://dns.example/q", 443),
        ("x", "DOH", "HTTPS://dns.example/q", 443),
        ("x", "DOH", "https://dns.example", 443),
        ("x", "DOH", "https://dns.example:443/q", 443),
        ("x", "DOH", "https://dns.example?x", 443),
        ("x", "DOH", "https://dns.example#x", 443),
        ("x", "DOH", "https://[2001:db8::1]/q", 443),
        ("x", "DOH", "https://[2001:db8::1]:443/q", 443),
        ("x", "DOH", "https://[2001:db8::1]:abc/q", 443),
        ("x", "DOH", "https://[2001:db8::1]extra/q", 443),
        ("x", "DOH", "https://[bad]/q", 443),
        ("x", "DOH", "https://[]/q", 443),
        ("x", "DOH", "https://", 443),
        ("x", "DOH", "https:///q", 443),
        ("x", "DOH", "https://?q", 443),
        ("x", "DOH", "https://#q", 443),
        ("x", "DOH", "https://a b/q", 443),
        ("x", "DOH", "https://\u3000/q", 443),
        ("x", "DOH", "https://user:pass@host/q", 443),
        ("x", "DOH", "https://user@/q", 443),
        ("x", "DOH", "https://@host/q", 443),
        ("x", "DOH", "https://host:abc/q", 443),
        ("x", "DOH", "https://host:/q", 443),
        ("x", "DOH", "https://:443/q", 443),
        ("x", "QUIC", "https://x/q", 443),
        ("x", "DNS", "1.1.1.1", 443),
        ("x", "DOT", "dot.example", 0),
    ]
    for name, protocol, address, port in validate_cases:
        compare.compare(
            f"validate-{name}-{protocol}-{address}-{port}",
            "upstreams",
            upstreams_payload(2, w_str(name) + w_str(protocol) + w_str(address) + w_i32(port)),
        )

    for protocol in ("DNS", "DOH", "DOT", "QUIC", ""):
        for address in (
            " [2001:db8::1] ",
            " https://x/q ",
            "2001:db8::1",
            "[::1",
            "::1]",
            "  ",
            "例子.测试",
        ):
            compare.compare(
                f"normalize-{protocol}-{address}",
                "upstreams",
                upstreams_payload(3, w_str(protocol) + w_str(address)),
            )
            compare.compare(
                f"host-port-{protocol}-{address}",
                "upstreams",
                upstreams_payload(4, w_str(address) + w_i32(53)),
            )

    for payload in (
        upstreams_payload(5),
        upstreams_payload(255),
        upstreams_payload(0),
        upstreams_payload(0, w_u32(NONE_LEN)),
        upstreams_payload(0, w_u32(5) + b"abc"),
        upstreams_payload(1),
        upstreams_payload(2),
        upstreams_payload(2, w_str("x") + w_str("DOH") + w_str("https://x/q")),
        upstreams_payload(3),
        upstreams_payload(4),
        upstreams_payload(4, w_str("h")),
        upstreams_payload(4, w_u32(1) + b"h"),
    ):
        compare.compare(f"upstreams-malformed-{payload.hex()}", "upstreams", payload)


def mutation_cases(compare: Differential) -> None:
    rng = random.Random(0x2D2027)
    seeds = [
        tunnel_payload(),
        tunnel_payload(flags=0xFF, connection_flags=0xFF, mode="parallel_race"),
        server_payload(),
        server_payload(flags=0x7F, mode="primary_backup"),
        providers_payload(2, w_providers([("user_1", "自建 DoH", "DOH", "https://dns.example/query", "", 853)])),
        providers_payload(3, w_providers([("a", "A", "DOT", "", "h", 853)]) + w_str("a") + w_str("B") + w_str("DOT") + w_str("x:53")),
        upstreams_payload(1, w_upstreams([("custom_x", "X", "DOT", "dot.example", 853)])),
    ]
    for index in range(600):
        base = bytearray(rng.choice(seeds))
        for _ in range(rng.randint(1, 5)):
            action = rng.randrange(3)
            if action == 0 and base:
                base[rng.randrange(len(base))] ^= 1 << rng.randrange(8)
            elif action == 1 and base:
                del base[rng.randrange(len(base))]
            else:
                base.insert(rng.randrange(len(base) + 1), rng.randrange(256))
        entry = rng.choice(ENTRIES)
        compare.compare(f"mutate-{index}", entry, bytes(base))
    for index in range(200):
        payload = bytes(rng.randrange(256) for _ in range(rng.randint(0, 48)))
        compare.compare(f"random-{index}", rng.choice(ENTRIES), payload)


def main() -> int:
    rust_path = find_library(RUST_DIR, "diting_dns_config_core", rust=True)
    cpp_path = find_library(CPP_DIR, "diting_dns_config_core", rust=False)
    if rust_path is None:
        raise SystemExit(f"missing Rust reference library: {RUST_DIR}/diting_dns_config_core.*")
    if cpp_path is None:
        raise SystemExit(f"missing C++ library: {CPP_DIR}/diting_dns_config_core.*")
    rust = Kernel(rust_path)
    cpp = Kernel(cpp_path)
    if rust.lib.diting_dns_config_core_abi_version() != 4:
        raise SystemExit("Rust reference abi_version is not 4")
    if cpp.lib.diting_dns_config_core_abi_version() != 4:
        raise SystemExit("C++ abi_version is not 4")
    if rust.lib.diting_dns_config_core_alloc(0) is not None:
        raise SystemExit("Rust alloc(0) should be null")
    if cpp.lib.diting_dns_config_core_alloc(0) is not None:
        raise SystemExit("C++ alloc(0) should be null")
    for kernel in (rust, cpp):
        pointer = kernel.lib.diting_dns_config_core_alloc(16)
        if not pointer:
            raise SystemExit("alloc(16) returned null")
        kernel.lib.diting_dns_config_core_free(pointer, 16)
        kernel.lib.diting_dns_config_core_free(None, 0)

    compare = Differential(rust, cpp)
    tunnel_cases(compare)
    server_cases(compare)
    provider_cases(compare)
    upstream_cases(compare)
    mutation_cases(compare)
    if compare.failures:
        print(f"differential phase 2d: {len(compare.failures)}/{compare.total} failed", file=sys.stderr)
        for failure in compare.failures[:40]:
            print(failure, file=sys.stderr)
        if len(compare.failures) > 40:
            print(f"... {len(compare.failures) - 40} more", file=sys.stderr)
        return 1
    print(f"differential phase 2d: {compare.total}/{compare.total} identical")
    return 0


if __name__ == "__main__":
    sys.exit(main())
