#include <doctest/doctest.h>

#include <bit>
#include <cmath>
#include <cstdint>
#include <fstream>
#include <iterator>
#include <limits>
#include <optional>
#include <string>
#include <string_view>
#include <tuple>
#include <vector>

#include "kernels/probe/patterns.hpp"
#include "kernels/probe/payload.hpp"
#include "kernels/probe/probe.hpp"

using namespace diting::probe;

namespace {

std::string fixture_path(const std::string& name) {
    return std::string(DITING_FIXTURE_DIR) + "/" + name;
}

std::string unescape_field(const std::string& field) {
    std::string out;
    out.reserve(field.size());
    for (size_t index = 0; index < field.size(); ++index) {
        const char byte = field[index];
        if (byte != '\\') {
            out.push_back(byte);
            continue;
        }
        if (++index >= field.size()) {
            out.push_back('\\');
            break;
        }
        const char next = field[index];
        if (next == 'n') {
            out.push_back('\n');
        } else if (next == 'r') {
            out.push_back('\r');
        } else if (next == 't') {
            out.push_back('\t');
        } else if (next == '\\') {
            out.push_back('\\');
        } else {
            out.push_back('\\');
            out.push_back(next);
        }
    }
    return out;
}

std::vector<std::vector<std::string>> read_fixture(const std::string& name) {
    std::ifstream stream(fixture_path(name), std::ios::binary);
    REQUIRE(stream.good());
    const std::string text((std::istreambuf_iterator<char>(stream)),
                           std::istreambuf_iterator<char>());
    std::vector<std::vector<std::string>> rows;
    size_t start = 0;
    while (start <= text.size()) {
        const size_t newline = text.find('\n', start);
        std::string line = newline == std::string::npos
                               ? text.substr(start)
                               : text.substr(start, newline - start);
        if (!line.empty() && line.back() == '\r') {
            line.pop_back();
        }
        if (!line.empty() && line.front() != '#') {
            std::vector<std::string> fields;
            size_t field_start = 0;
            while (true) {
                const size_t tab = line.find('\t', field_start);
                const std::string field =
                    tab == std::string::npos ? line.substr(field_start)
                                             : line.substr(field_start, tab - field_start);
                fields.push_back(unescape_field(field));
                if (tab == std::string::npos) {
                    break;
                }
                field_start = tab + 1;
            }
            rows.push_back(std::move(fields));
        }
        if (newline == std::string::npos) {
            break;
        }
        start = newline + 1;
    }
    REQUIRE(!rows.empty());
    return rows;
}

std::vector<uint8_t> from_hex(std::string_view hex) {
    REQUIRE(hex.size() % 2 == 0);
    std::vector<uint8_t> bytes;
    bytes.reserve(hex.size() / 2);
    for (size_t index = 0; index < hex.size(); index += 2) {
        auto nibble = [](char value) -> uint8_t {
            if (value >= '0' && value <= '9') {
                return static_cast<uint8_t>(value - '0');
            }
            if (value >= 'a' && value <= 'f') {
                return static_cast<uint8_t>(value - 'a' + 10);
            }
            if (value >= 'A' && value <= 'F') {
                return static_cast<uint8_t>(value - 'A' + 10);
            }
            return 0;
        };
        bytes.push_back(static_cast<uint8_t>((nibble(hex[index]) << 4) |
                                             nibble(hex[index + 1])));
    }
    return bytes;
}

std::string to_hex(const std::vector<uint8_t>& bytes) {
    static constexpr char kDigits[] = "0123456789abcdef";
    std::string out;
    out.reserve(bytes.size() * 2);
    for (const uint8_t byte : bytes) {
        out.push_back(kDigits[byte >> 4]);
        out.push_back(kDigits[byte & 0x0F]);
    }
    return out;
}

std::vector<uint8_t> text_payload(std::string_view text) {
    Writer writer;
    writer.string(text);
    return writer.take();
}

void push_u16(std::vector<uint8_t>& out, uint16_t value) {
    out.push_back(static_cast<uint8_t>(value >> 8));
    out.push_back(static_cast<uint8_t>(value & 0xFF));
}

void push_u32(std::vector<uint8_t>& out, uint32_t value) {
    out.push_back(static_cast<uint8_t>(value >> 24));
    out.push_back(static_cast<uint8_t>((value >> 16) & 0xFF));
    out.push_back(static_cast<uint8_t>((value >> 8) & 0xFF));
    out.push_back(static_cast<uint8_t>(value & 0xFF));
}

std::vector<uint8_t> build_reply(
    uint8_t rcode, const std::vector<std::tuple<uint16_t, uint16_t, uint32_t,
                                                std::vector<uint8_t>>>& answers) {
    std::vector<uint8_t> wire(12, 0);
    wire[0] = 0x81;
    wire[1] = 0x34;
    wire[2] = 0x81;
    wire[3] = static_cast<uint8_t>(0x80 | rcode);
    wire[5] = 1;
    wire[6] = static_cast<uint8_t>(answers.size() >> 8);
    wire[7] = static_cast<uint8_t>(answers.size() & 0xFF);
    const uint8_t question[] = {1, 'q', 7, 'e', 'x', 'a', 'm', 'p', 'l', 'e',
                                3, 'c', 'o', 'm', 0};
    wire.insert(wire.end(), std::begin(question), std::end(question));
    push_u16(wire, 1);
    push_u16(wire, 1);
    for (const auto& [rrtype, klass, ttl, rdata] : answers) {
        wire.push_back(0xC0);
        wire.push_back(0x0C);
        push_u16(wire, rrtype);
        push_u16(wire, klass);
        push_u32(wire, ttl);
        push_u16(wire, static_cast<uint16_t>(rdata.size()));
        wire.insert(wire.end(), rdata.begin(), rdata.end());
    }
    return wire;
}

std::vector<uint8_t> ipv6_bytes(const std::vector<uint16_t>& groups) {
    std::vector<uint8_t> bytes;
    bytes.reserve(16);
    for (const uint16_t group : groups) {
        push_u16(bytes, group);
    }
    return bytes;
}

}  // namespace

TEST_CASE("probe host sanitize and literal shapes") {
    CHECK(sanitize_host("  https://user:pw@dns.google:8443/dns-query?x=1#f  ") ==
          "dns.google");
    CHECK(sanitize_host("dns.google") == "dns.google");
    CHECK(sanitize_host("dns.google:53") == "dns.google");
    CHECK(sanitize_host("dns.google:port") == "dns.google:port");
    CHECK(sanitize_host("example.com/path") == "example.com");
    CHECK(sanitize_host("") == "");
    CHECK(sanitize_host("   ") == "");
    CHECK(sanitize_host("2001:db8::1") == "2001:db8::1");
    CHECK(sanitize_host("[2001:db8::1]:53") == "2001:db8::1");
    CHECK(sanitize_host("[2001:db8::1]") == "2001:db8::1");
    CHECK(sanitize_host("[]") == "");
    CHECK(sanitize_host("[::1") == "[::1");
    CHECK(sanitize_host("1:2") == "1");
    CHECK(sanitize_host(":1") == "");
    CHECK(sanitize_host("\xE3\x80\x80""dns.google\xE3\x80\x80") == "dns.google");
    CHECK(sanitize_host("http://a@b@c:80/x") == "c");

    for (const std::string value :
         {"1.2.3.4", "010.0.0.1", "255.255.255.255", "[1.2.3.4]", "::", "::1",
          "2001:db8::1", "[2001:db8::1]", "2001:4860:4860::8888"}) {
        CHECK(is_ip_literal(value));
    }
    for (const std::string value :
         {"", "1.2.3", "1.2.3.4.5", "256.0.0.1", "1.2.3.04x", "1.2.3.",
          "dns.google", ":1", "1:2", "2001:db8::zz", "dns.google:53"}) {
        CHECK_FALSE(is_ip_literal(value));
    }
}

TEST_CASE("probe host fixtures match") {
    for (const auto& row : read_fixture("host.tsv")) {
        REQUIRE(row.size() >= 3);
        CHECK(sanitize_host(row[0]) == row[1]);
        CHECK(is_ip_literal(row[0]) == (row[2] == "1"));
    }
}

TEST_CASE("probe DNS query layout and bad labels") {
    const auto query = build_query(0xABCD, QueryType::A, "example.com");
    REQUIRE(query.has_value());
    CHECK(to_hex(*query) ==
          "abcd01000001000000000000076578616d706c6503636f6d0000010001");
    const auto aaaa = build_query(0xABCD, QueryType::Aaaa, "example.com.");
    REQUIRE(aaaa.has_value());
    CHECK(to_hex(*aaaa) ==
          "abcd01000001000000000000076578616d706c6503636f6d00001c0001");
    const auto com = build_query(0, QueryType::A, ".com.");
    REQUIRE(com.has_value());
    CHECK(to_hex(*com) == "00000100000100000000000003636f6d0000010001");

    CHECK_FALSE(build_query(0, QueryType::A, ".").has_value());
    CHECK_FALSE(build_query(0, QueryType::A, "").has_value());
    CHECK_FALSE(build_query(0, QueryType::A, "a..b").has_value());
    CHECK_FALSE(build_query(0, QueryType::A, std::string(64, 'a')).has_value());
    CHECK(build_query(0, QueryType::A, std::string(63, 'a')).has_value());
    const auto unicode = build_query(0, QueryType::A, "\xC3\xBC.com");
    REQUIRE(unicode.has_value());
    CHECK((*unicode)[12] == 1);
    CHECK((*unicode)[13] == '?');
    const auto multi = build_query(0, QueryType::A, "\xE4\xB8\xAD\xE6\x96\x87.com");
    REQUIRE(multi.has_value());
    CHECK((*multi)[12] == 2);
    CHECK((*multi)[13] == '?');
    CHECK((*multi)[14] == '?');
}

TEST_CASE("probe DNS query fixtures match") {
    for (const auto& row : read_fixture("dns_query.tsv")) {
        REQUIRE(row.size() >= 4);
        Writer writer;
        writer.u16(static_cast<uint16_t>(std::stoul(row[0])));
        writer.u8(static_cast<uint8_t>(std::stoul(row[1])));
        writer.string(row[2]);
        const auto built = build_dns_query(writer.take());
        if (built.has_value()) {
            CHECK(to_hex(*built) == row[3]);
        } else {
            CHECK(row[3] == "-");
        }
    }
}

TEST_CASE("probe DNS success header and fixtures") {
    CHECK_FALSE(response_succeeded(std::vector<uint8_t>(11, 0)));
    auto wire = build_reply(0, {});
    CHECK(response_succeeded(wire));
    wire[3] = static_cast<uint8_t>(0x80 | 3);
    CHECK_FALSE(response_succeeded(wire));
    wire[2] = 0x01;
    wire[3] = 0x80;
    CHECK_FALSE(response_succeeded(wire));
    for (const auto& row : read_fixture("dns_success.tsv")) {
        REQUIRE(row.size() >= 2);
        CHECK(response_succeeded(from_hex(row[0])) == (row[1] == "1"));
    }
}

TEST_CASE("probe DNS reply families and failure kinds") {
    const auto reply = build_reply(
        0, {
               {1, 1, 300, {1, 2, 3, 4}},
               {28, 1, 60, ipv6_bytes({0, 0, 0, 0, 0, 0, 0, 1})},
               {5, 1, 60, {0xC0, 0x0C}},
               {1, 3, 60, {5, 6, 7, 8}},
               {1, 1, 60, {1, 2, 3}},
           });
    const Reply v4 = parse_server_reply(reply, true);
    REQUIRE(v4.kind == ReplyKind::Ok);
    REQUIRE(v4.answers.size() == 1);
    CHECK(v4.answers[0].ipv4);
    CHECK(v4.answers[0].ttl == 300);
    CHECK(v4.answers[0].value == "1.2.3.4");
    const Reply v6 = parse_server_reply(reply, false);
    REQUIRE(v6.kind == ReplyKind::Ok);
    REQUIRE(v6.answers.size() == 1);
    CHECK_FALSE(v6.answers[0].ipv4);
    CHECK(v6.answers[0].ttl == 60);
    CHECK(v6.answers[0].value == "::1");

    auto short_wire = build_reply(0, {});
    short_wire.resize(11);
    CHECK(parse_server_reply(short_wire, true).kind == ReplyKind::Invalid);
    auto no_qr = build_reply(0, {});
    no_qr[2] &= 0x7F;
    CHECK(parse_server_reply(no_qr, true).kind == ReplyKind::Invalid);
    auto low_id = build_reply(0, {});
    low_id[0] = 0x01;
    const Reply low = parse_server_reply(low_id, true);
    CHECK(low.kind == ReplyKind::Ok);
    CHECK(low.answers.empty());
    auto truncated = build_reply(0, {});
    truncated[2] |= 0x02;
    CHECK(parse_server_reply(truncated, true).kind == ReplyKind::Truncated);
    CHECK(parse_server_reply(build_reply(3, {}), true).rcode == 3);
    CHECK(parse_server_reply(build_reply(15, {}), true).rcode == 15);
    auto incomplete = build_reply(0, {{1, 1, 60, {1, 2, 3, 4}}});
    incomplete[7] = 2;
    CHECK(parse_server_reply(incomplete, true).kind == ReplyKind::Incomplete);
    auto cut = build_reply(0, {});
    cut.resize(15);
    CHECK(parse_server_reply(cut, true).kind == ReplyKind::Incomplete);

    auto check_v6 = [](const std::vector<uint16_t>& groups, const std::string& expected) {
        const auto bytes = ipv6_bytes(groups);
        CHECK(format_ipv6(bytes.data()) == expected);
    };
    check_v6({0, 0, 0, 0, 0, 0, 0, 0}, "::");
    check_v6({0, 0, 0, 0, 0, 0, 0, 1}, "::1");
    check_v6({0x2001, 0x0db8, 0, 0, 0, 0, 0, 1}, "2001:db8::1");
    check_v6({0x2001, 0x0db8, 0, 0, 1, 0, 0, 1}, "2001:db8::1:0:0:1");
    check_v6({1, 2, 3, 4, 5, 6, 7, 8}, "1:2:3:4:5:6:7:8");
    check_v6({0, 0, 1, 0, 0, 0, 0, 1}, "0:0:1::1");
    check_v6({1, 0, 0, 2, 0, 0, 3, 4}, "1::2:0:0:3:4");
    check_v6({0, 0, 0, 0, 0, 0xffff, 0x0102, 0x0304}, "::ffff:102:304");
    check_v6({0xfe80, 0, 0, 0, 0, 0, 0xabcd, 0xef01}, "fe80::abcd:ef01");

    for (const auto& row : read_fixture("dns_reply.tsv")) {
        REQUIRE(row.size() >= 3);
        const auto response = from_hex(row[1]);
        Writer writer;
        writer.u8(row[0] == "1" ? 1 : 0);
        writer.u32(static_cast<uint32_t>(response.size()));
        writer.bytes(response.data(), response.size());
        const auto payload = parse_dns_server_reply(writer.take());
        REQUIRE(payload.has_value());
        CHECK(to_hex(*payload) == row[2]);
    }
}

TEST_CASE("probe DoH endpoint") {
    CHECK(doh_endpoint("https://dns.google/dns-query", "ignored") ==
          "https://dns.google/dns-query");
    CHECK(doh_endpoint("", "https://cloudflare-dns.com/dns-query") ==
          "https://cloudflare-dns.com/dns-query");
    CHECK(doh_endpoint("  ", "1.1.1.1") == "https://1.1.1.1/dns-query");
    CHECK(doh_endpoint("", "dns.quad9.net") == "https://dns.quad9.net/dns-query");
    CHECK(doh_endpoint("   ", "") == "https:///dns-query");
    CHECK(doh_endpoint("\xE3\x80\x80", "dns.google") == "https://dns.google/dns-query");
    CHECK(doh_endpoint("", "httpfoo") == "httpfoo");
    CHECK(doh_endpoint("  x  ", "ignored") == "  x  ");
}

TEST_CASE("probe API payload round trips") {
    Writer request;
    request.u16(0x1234);
    request.u8(1);
    request.string("example.com");
    const auto query = build_dns_query(request.take());
    REQUIRE(query.has_value());
    CHECK(query->size() == 12 + 1 + 7 + 1 + 3 + 1 + 4);
    CHECK((*query)[0] == 0x12);
    CHECK((*query)[1] == 0x34);

    Writer invalid_type;
    invalid_type.u16(0);
    invalid_type.u8(2);
    invalid_type.string("example.com");
    CHECK_FALSE(build_dns_query(invalid_type.take()).has_value());
    auto padded = text_payload("example.com");
    padded.insert(padded.begin(), 0);
    CHECK_FALSE(build_dns_query(padded).has_value());

    const std::string output =
        "64 bytes from 1.2.3.4: icmp_seq=1 ttl=57 time=12.5 ms\n"
        "2 packets transmitted, 1 received, 50% packet loss\n"
        "rtt min/avg/max/mdev = 12.500/12.500/12.500/0.000 ms\n";
    const auto summary_payload = ping_summary(text_payload(output));
    REQUIRE(summary_payload.has_value());
    Reader reader(*summary_payload);
    CHECK(reader.u8() == 0);
    CHECK(reader.i32() == 2);
    CHECK(reader.i32() == 1);
    CHECK(reader.f64() == 50.0);
    CHECK(reader.u8() == 0b1111);
    CHECK(reader.f64() == 12.5);
    CHECK(reader.f64() == 12.5);
    CHECK(reader.f64() == 12.5);
    CHECK(reader.f64() == 0.0);
    CHECK(reader.u32() == 2);
    CHECK(reader.i32() == 1);
    CHECK(reader.u8() == 0b11);
    CHECK(reader.f64() == 12.5);
    CHECK(reader.i32() == 57);
    CHECK(reader.u8() == 0);
    CHECK(reader.i32() == 2);
    CHECK(reader.u8() == 0b00);
    CHECK(reader.f64() == 0.0);
    CHECK(reader.i32() == 0);
    CHECK(reader.u8() == 1);
    CHECK(reader.finish());

    const auto status_one = ping_summary(text_payload("ping: unknown host\n"));
    REQUIRE(status_one.has_value());
    CHECK(*status_one == std::vector<uint8_t>{1});

    Writer samples;
    samples.u32(3);
    samples.f64(10.0);
    samples.f64(20.0);
    samples.f64(30.0);
    const auto stats_payload = latency_stats_payload(samples.take());
    REQUIRE(stats_payload.has_value());
    Reader stats_reader(*stats_payload);
    CHECK(stats_reader.u8() == 0b1111);
    CHECK(stats_reader.f64() == 10.0);
    CHECK(stats_reader.f64() == 20.0);
    CHECK(stats_reader.f64() == 30.0);
    CHECK(stats_reader.f64() == 20.0 / 3.0);
    CHECK(stats_reader.i64() == 20);
    CHECK(stats_reader.finish());

    Writer short_samples;
    short_samples.u32(2);
    short_samples.f64(1.0);
    CHECK_FALSE(latency_stats_payload(short_samples.take()).has_value());

    Writer hop;
    hop.string("9.9.9.9");
    hop.string("From 192.168.1.1 icmp_seq=1 Destination Host Unreachable\n");
    const auto hop_payload = trace_hop(hop.take());
    REQUIRE(hop_payload.has_value());
    Reader hop_reader(*hop_payload);
    CHECK(hop_reader.u8() == 1);
    CHECK(hop_reader.u8() == 0b101);
    CHECK(hop_reader.string() == "192.168.1.1");
    CHECK(hop_reader.finish());

    Writer no_match;
    no_match.string("");
    no_match.string("no output here\n");
    const auto no_match_payload = trace_hop(no_match.take());
    REQUIRE(no_match_payload.has_value());
    CHECK(*no_match_payload == std::vector<uint8_t>{3});
}

TEST_CASE("probe ping parser and stats") {
    const std::string iputils =
        "PING example.com (93.184.216.34) 56(84) bytes of data.\n"
        "64 bytes from 93.184.216.34: icmp_seq=1 ttl=57 time=12.3 ms\n"
        "64 bytes from 93.184.216.34: icmp_seq=2 ttl=57 time=15.1 ms\n"
        "\n--- example.com ping statistics ---\n"
        "3 packets transmitted, 2 received, 33.3333% packet loss, time 2003ms\n"
        "rtt min/avg/max/mdev = 12.300/13.700/15.100/1.400 ms\n";
    const auto summary = parse_summary(iputils);
    REQUIRE(summary.has_value());
    CHECK(summary->transmitted == 3);
    CHECK(summary->received == 2);
    CHECK(summary->loss_percent == 33.3333);
    CHECK(summary->min_ms == 12.3);
    CHECK(summary->avg_ms == 13.7);
    CHECK(summary->max_ms == 15.1);
    CHECK(summary->jitter_ms == 1.4);
    REQUIRE(summary->replies.size() == 3);
    CHECK(summary->replies[0].sequence == 1);
    CHECK(summary->replies[0].elapsed_ms == 12.3);
    CHECK(summary->replies[0].ttl == 57);
    CHECK_FALSE(summary->replies[0].timeout);
    CHECK(summary->replies[1].sequence == 2);
    CHECK(summary->replies[1].elapsed_ms == 15.1);
    CHECK(summary->replies[2].sequence == 3);
    CHECK_FALSE(summary->replies[2].elapsed_ms.has_value());
    CHECK(summary->replies[2].timeout);

    const std::string no_rtt =
        "PING x (1.2.3.4)\n"
        "64 bytes from 1.2.3.4: icmp_seq=1 ttl=64 time=10.0 ms\n"
        "64 bytes from 1.2.3.4: icmp_seq=2 ttl=64 time=20.0 ms\n\n"
        "2 packets transmitted, 2 received, 0% packet loss\n";
    const auto measured = parse_summary(no_rtt);
    REQUIRE(measured.has_value());
    CHECK(measured->min_ms == 10.0);
    CHECK(measured->avg_ms == 15.0);
    CHECK(measured->max_ms == 20.0);
    CHECK(measured->jitter_ms == 5.0);

    const std::string busybox =
        "PING 1.1.1.1 (1.1.1.1): 56 data bytes\n"
        "64 bytes from 1.1.1.1: seq=0 ttl=57 time=8.664 ms\n"
        "64 bytes from 1.1.1.1: seq=1 ttl=57 time=9.100 ms\n\n"
        "--- 1.1.1.1 ping statistics ---\n"
        "2 packets transmitted, 2 packets received, 0% packet loss\n";
    const auto zero_based = parse_summary(busybox);
    REQUIRE(zero_based.has_value());
    CHECK(zero_based->transmitted == 2);
    CHECK(zero_based->received == 2);
    CHECK(zero_based->replies[0].sequence == 0);
    CHECK(zero_based->replies[1].sequence == 1);

    const std::string ping6 =
        "PING 2001:db8::1(2001:db8::1) 56 data bytes\n"
        "64 bytes from 2001:db8::1: icmp_seq=1 ttl=64 time=1.05 ms\n\n"
        "--- 2001:db8::1 ping statistics ---\n"
        "1 packets transmitted, 1 received, 0% packet loss, time 0ms\n"
        "rtt min/avg/max/mdev = 1.050/1.050/1.050/0.000 ms\n";
    const auto v6 = parse_summary(ping6);
    REQUIRE(v6.has_value());
    REQUIRE(v6->replies.size() == 1);
    CHECK(v6->replies[0].ttl == 64);
    CHECK(v6->jitter_ms == 0.0);

    CHECK_FALSE(parse_summary("ping: unknown host nope.invalid\n").has_value());
    CHECK_FALSE(parse_summary("").has_value());

    const std::string lost_first =
        "64 bytes from 1.2.3.4: icmp_seq=2 ttl=57 time=20.0 ms\n"
        "2 packets transmitted, 1 received, 1.2.3% packet loss\n";
    const auto lost = parse_summary(lost_first);
    REQUIRE(lost.has_value());
    CHECK(lost->transmitted == 2);
    CHECK(lost->received == 1);
    CHECK(lost->replies[0].timeout);
    CHECK(lost->replies[1].elapsed_ms == 20.0);
    CHECK(lost->loss_percent == 50.0);

    const std::string missing_received =
        "64 bytes from 1.2.3.4: icmp_seq=1 ttl=57 time=20.0 ms\n"
        "2 packets transmitted, 0% packet loss\n";
    const auto missing = parse_summary(missing_received);
    REQUIRE(missing.has_value());
    CHECK(missing->received == 1);
    CHECK(missing->loss_percent == 0.0);
    CHECK(missing->replies.size() == 2);

    const auto stats = latency_stats({10.0, 20.0, 30.0});
    CHECK(stats.min_ms == 10.0);
    CHECK(stats.avg_ms == 20.0);
    CHECK(stats.max_ms == 30.0);
    CHECK(stats.jitter_ms == 20.0 / 3.0);
    CHECK(stats.rounded_average_ms == 20);
    CHECK(latency_stats({1.0, 2.0}).rounded_average_ms == 2);
    CHECK(latency_stats({0.2}).rounded_average_ms == 1);
    CHECK(latency_stats({}).rounded_average_ms == 1);
    CHECK_FALSE(latency_stats({}).min_ms.has_value());
    CHECK_FALSE(latency_stats({7.0}).jitter_ms.has_value());
}

TEST_CASE("probe numeric parsing edges") {
    CHECK(parse_f64_text("1") == 1.0);
    CHECK(parse_f64_text("1.") == 1.0);
    CHECK(parse_f64_text(".5") == 0.5);
    CHECK(parse_f64_text("0001.500") == 1.5);
    CHECK_FALSE(parse_f64_text(".").has_value());
    CHECK_FALSE(parse_f64_text("..").has_value());
    CHECK_FALSE(parse_f64_text("1.2.3").has_value());
    CHECK_FALSE(parse_f64_text("1..").has_value());
    CHECK_FALSE(parse_f64_text("1.2.").has_value());
    const auto huge = parse_f64_text(std::string(400, '9'));
    REQUIRE(huge.has_value());
    CHECK(std::isinf(*huge));
    CHECK(*huge > 0.0);
    const std::string tiny = "0." + std::string(400, '0') + "1";
    CHECK(parse_f64_text(tiny) == 0.0);
    CHECK(parse_f64_text("0.1") == 0.1);
    CHECK(parse_f64_text("9007199254740993") == 9007199254740992.0);
    CHECK(parse_f64_text("9007199254740995") == 9007199254740996.0);
    const std::string half_min_subnormal = "0." + std::string(323, '0') + "1";
    CHECK(parse_f64_text(half_min_subnormal) == 0.0);
    const std::string two_min_subnormals = "0." + std::string(322, '0') + "1";
    CHECK(parse_f64_text(two_min_subnormals) ==
          2.0 * std::numeric_limits<double>::denorm_min());
    const std::string min_subnormal = "0." + std::string(323, '0') + "5";
    CHECK(parse_f64_text(min_subnormal) == std::numeric_limits<double>::denorm_min());
    const std::string long_fraction = "0.1" + std::string(1000, '0') + "1";
    CHECK(parse_f64_text(long_fraction) == 0.1);
    CHECK(parse_i32_text("0012") == 12);
    CHECK_FALSE(parse_i32_text("2147483648").has_value());
    CHECK(parse_i32_text("2147483647") == 2147483647);
}

TEST_CASE("probe latency stats special doubles") {
    const double nan = std::numeric_limits<double>::quiet_NaN();
    const double inf = std::numeric_limits<double>::infinity();
    CHECK(latency_stats({nan}).rounded_average_ms == 1);
    CHECK(std::isnan(*latency_stats({nan}).avg_ms));
    CHECK(latency_stats({inf}).rounded_average_ms == std::numeric_limits<int64_t>::max());
    CHECK(latency_stats({-inf}).rounded_average_ms == 1);
    CHECK(latency_stats({-5.0}).rounded_average_ms == 1);
    CHECK(latency_stats({0.5}).rounded_average_ms == 1);
    CHECK(latency_stats({1.5}).rounded_average_ms == 2);
    CHECK(latency_stats({2.5}).rounded_average_ms == 3);
    CHECK(latency_stats({-0.5}).rounded_average_ms == 1);
    CHECK(latency_stats({-2.5}).rounded_average_ms == 1);
    const auto finite = latency_stats({-0.0});
    CHECK(std::signbit(*finite.min_ms));
    CHECK(std::isnan(*latency_stats({nan, 1.0}).min_ms));
}

TEST_CASE("probe ping fixtures match") {
    for (const auto& row : read_fixture("ping.tsv")) {
        REQUIRE(row.size() >= 2);
        const auto payload = ping_summary(text_payload(row[0]));
        REQUIRE(payload.has_value());
        CHECK(to_hex(*payload) == row[1]);
    }
}

TEST_CASE("probe latency fixtures match") {
    for (const auto& row : read_fixture("latency.tsv")) {
        REQUIRE(row.size() >= 2);
        std::vector<double> samples;
        if (!row[0].empty()) {
            size_t start = 0;
            while (true) {
                const size_t comma = row[0].find(',', start);
                const std::string token =
                    comma == std::string::npos ? row[0].substr(start)
                                               : row[0].substr(start, comma - start);
                const uint64_t bits = std::stoull(token, nullptr, 16);
                samples.push_back(std::bit_cast<double>(bits));
                if (comma == std::string::npos) {
                    break;
                }
                start = comma + 1;
            }
        }
        Writer writer;
        writer.u32(static_cast<uint32_t>(samples.size()));
        for (const double sample : samples) {
            writer.f64(sample);
        }
        const auto payload = latency_stats_payload(writer.take());
        REQUIRE(payload.has_value());
        CHECK(to_hex(*payload) == row[1]);
    }
}

TEST_CASE("probe trace parser and response lines") {
    const std::string reply =
        "PING 1.1.1.1 (1.1.1.1) 56(84) bytes of data.\n"
        "64 bytes from 1.1.1.1: icmp_seq=1 ttl=57 time=12.3 ms\n"
        "\n--- 1.1.1.1 ping statistics ---\n"
        "1 packets transmitted, 1 received, 0% packet loss\n";
    const Hop reached = parse_hop(reply, "9.9.9.9");
    CHECK(reached.kind == HopKind::Reached);
    CHECK(reached.address == "1.1.1.1");
    CHECK(reached.elapsed_ms == 12.3);

    const Hop answered =
        parse_hop("From 192.168.1.1 icmp_seq=1 Time to live exceeded\n", "");
    CHECK(answered.kind == HopKind::Answered);
    CHECK(answered.address == "192.168.1.1");
    CHECK_FALSE(answered.unreachable);
    const Hop unreachable =
        parse_hop("From 10.0.0.1: icmp_seq=1 Destination Net Unreachable\n", "");
    CHECK(unreachable.kind == HopKind::Answered);
    CHECK(unreachable.address == "10.0.0.1");
    CHECK(unreachable.unreachable);
    const Hop v6 =
        parse_hop("From 2001:db8::1 icmp_seq=1 Time exceeded: Hop limit\n", "");
    CHECK(v6.kind == HopKind::Answered);
    CHECK(v6.address == "2001:db8::1");
    CHECK_FALSE(v6.unreachable);

    const std::string silent =
        "PING x (1.2.3.4) 56 data bytes\n\n--- 1.2.3.4 ping statistics ---\n"
        "1 packets transmitted, 0 received, 100% packet loss\n";
    CHECK(parse_hop(silent, "").kind == HopKind::NoMatch);
    CHECK(parse_hop("Usage: ping [-t ttl]\n", "").kind == HopKind::Unsupported);
    CHECK(parse_hop("ping: invalid option -- t\n", "").kind == HopKind::Unsupported);
    CHECK(parse_hop("connect: Network is unreachable\n", "").kind ==
          HopKind::NetUnreachable);

    CHECK(is_response_line(
        "64 bytes from 1.1.1.1: icmp_seq=1 ttl=57 time=12.3 ms"));
    CHECK(is_response_line("From 10.0.0.1 icmp_seq=1 Time to live exceeded"));
    CHECK_FALSE(is_response_line("PING 1.1.1.1 (1.1.1.1) 56(84) bytes of data."));
    CHECK_FALSE(is_response_line("--- 1.1.1.1 ping statistics ---"));
    CHECK_FALSE(is_response_line("From\t10.0.0.1"));
}

TEST_CASE("probe trace fixtures match") {
    for (const auto& row : read_fixture("trace.tsv")) {
        REQUIRE(row.size() >= 3);
        Writer writer;
        writer.string(row[0]);
        writer.string(row[1]);
        const auto payload = trace_hop(writer.take());
        REQUIRE(payload.has_value());
        CHECK(to_hex(*payload) == row[2]);
    }
}
