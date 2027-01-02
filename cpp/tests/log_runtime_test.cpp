#include <doctest/doctest.h>

#include <array>
#include <cstdint>
#include <limits>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "kernels/log/capture.hpp"
#include "kernels/log/mirror.hpp"
#include "kernels/log/runtime_event.hpp"
#include "kernels/log/store.hpp"

using namespace diting::log;

namespace {

Event make_event(Level level, std::string module, std::string code) {
    Event event;
    event.time_text = "2026-01-02 03:04:05.123";
    event.level = level;
    event.module = std::move(module);
    event.code = std::move(code);
    return event;
}

StoreEntry store_entry(std::string name, int64_t last_modified) {
    StoreEntry entry;
    entry.name = std::move(name);
    entry.last_modified = last_modified;
    entry.length = 100;
    return entry;
}

}  // namespace

TEST_CASE("log runtime levels round trip and order") {
    for (uint8_t tag = 0; tag <= 4; ++tag) {
        const auto level = level_from_tag(tag);
        REQUIRE(level.has_value());
        CHECK(level_tag(*level) == tag);
    }
    CHECK(!level_from_tag(5).has_value());
    CHECK(level_at_least(Level::Info, Level::Warn));
    CHECK(!level_at_least(Level::Warn, Level::Info));
}

TEST_CASE("log runtime a line carries time level module code and fields") {
    auto event = make_event(Level::Warn, "service", "engine.start");
    event.fields.emplace_back("mode", "normal");
    event.fields.emplace_back("error", "connect timeout");
    CHECK(format_event(event) ==
          "2026-01-02 03:04:05.123 WARN service engine.start mode=normal "
          "error=\"connect timeout\"");
}

TEST_CASE("log runtime a value with quotes equals or newlines is escaped on one line") {
    auto event = make_event(Level::Error, "db", "open.fail");
    event.fields.emplace_back("cause", "bad \"x\"=1\\2\nnext line");
    const auto line = format_event(event);
    CHECK(line.find('\n') == std::string::npos);
    CHECK(line.find("cause=\"bad \\\"x\\\"=1\\\\2 next line\"") != std::string::npos);
}

TEST_CASE("log runtime over long values are truncated with an ellipsis") {
    auto event = make_event(Level::Info, "x", "y");
    event.fields.emplace_back("big", std::string(kMaxFieldValueChars + 50, 'z'));
    const auto line = format_event(event);
    CHECK(line.ends_with("\xE2\x80\xA6"));
    CHECK(line.size() < kMaxFieldValueChars + 80);
}

TEST_CASE("log runtime time trims control whitespace and token sanitizes") {
    auto event = make_event(Level::Info, "a b=c\"d\\e", "code");
    event.time_text = "\u3000\t2026-01-02\x01 03:04\r\n";
    event.fields.emplace_back("key", "");
    event.fields.emplace_back("empty key", "v");
    const auto line = format_event(event);
    CHECK(line.starts_with("2026-01-02  03:04 INFO a_b_c_d_e code"));
    CHECK(line.find("key=\"\"") != std::string::npos);
    CHECK(line.find("empty_key=v") != std::string::npos);

    Event empty_tokens;
    empty_tokens.level = Level::Debug;
    CHECK(format_event(empty_tokens) == " DEBUG - -");
}

TEST_CASE("log runtime fields beyond twenty four are not rendered") {
    auto event = make_event(Level::Info, "m", "c");
    for (int index = 0; index < 30; ++index) {
        event.fields.emplace_back("k" + std::to_string(index), "v");
    }
    const auto line = format_event(event);
    CHECK(line.find("k23=v") != std::string::npos);
    CHECK(line.find("k24=") == std::string::npos);
}

TEST_CASE("log runtime the minimum level filters before the dedup table") {
    Gate gate(Level::Warn, 5'000);
    CHECK(!gate.admit(make_event(Level::Info, "a", "b"), 0).has_value());
    CHECK(gate.admit(make_event(Level::Warn, "a", "b"), 0).has_value());
    CHECK(gate.dedup_size() == 1);
}

TEST_CASE("log runtime repeats inside the window are suppressed and resurface after it") {
    Gate gate(Level::Debug, 5'000);
    const auto event = make_event(Level::Info, "net", "dial.fail");
    CHECK(gate.admit(event, 1'000).has_value());
    CHECK(!gate.admit(event, 2'000).has_value());
    CHECK(!gate.admit(event, 5'999).has_value());
    CHECK(!gate.admit(event, 6'000).has_value());
    CHECK(gate.admit(event, 11'000).has_value());
}

TEST_CASE("log runtime a zero window disables dedup") {
    Gate gate(Level::Debug, 0);
    const auto event = make_event(Level::Info, "net", "dial.fail");
    CHECK(gate.admit(event, 1'000).has_value());
    CHECK(gate.admit(event, 1'000).has_value());
}

TEST_CASE("log runtime pruning tied timestamps evicts the first oldest entry") {
    Gate gate(Level::Info, 1'000);
    for (int index = 0; index <= static_cast<int>(kMaxDedupEntries); ++index) {
        auto event = make_event(Level::Info, "m", "c");
        event.fields.emplace_back("i", std::to_string(index));
        CHECK(gate.admit(event, index % 3).has_value());
    }
    CHECK(gate.dedup_size() == kMaxDedupEntries);
    auto first = make_event(Level::Info, "m", "c");
    first.fields.emplace_back("i", "0");
    CHECK(gate.admit(first, 5).has_value());
    CHECK(gate.dedup_size() == kMaxDedupEntries);
}

TEST_CASE("log runtime the dedup table is pruned to its bound") {
    Gate gate(Level::Debug, 1'000);
    for (int index = 0; index < static_cast<int>(kMaxDedupEntries + 200); ++index) {
        auto event = make_event(Level::Info, "m", "c");
        event.fields.emplace_back("i", std::to_string(index));
        CHECK(gate.admit(event, index).has_value());
    }
    CHECK(gate.dedup_size() <= kMaxDedupEntries);
}

TEST_CASE("log runtime dedup key includes fields past the render cap") {
    Gate gate(Level::Debug, 1'000);
    auto first = make_event(Level::Info, "m", "c");
    for (int index = 0; index < 25; ++index) {
        first.fields.emplace_back("k" + std::to_string(index), "a");
    }
    auto second = first;
    second.fields[24].second = "b";
    CHECK(gate.admit(first, 0).has_value());
    CHECK(gate.admit(second, 1).has_value());
}

TEST_CASE("log runtime redaction masks url userinfo and sensitive query values") {
    const std::string raw =
        "https://user:p@ssw0rd!@example.com/path?token=s3cr3t-abc&x=1";
    const auto masked = redact(raw);
    CHECK(masked.starts_with("https://***@example.com/path"));
    CHECK(masked.find("token=***") != std::string::npos);
    CHECK(masked.find("x=1") != std::string::npos);
    CHECK(masked.find("s3cr3t") == std::string::npos);
    CHECK(masked.find("p@ssw0rd") == std::string::npos);
}

TEST_CASE("log runtime redaction masks a bearer token and bare kv secrets") {
    CHECK(redact("Bearer abc.def-ghi") == "Bearer ***");
    CHECK(redact("password=hunter2 host=1.1.1.1") == "password=*** host=1.1.1.1");
    CHECK(redact("apikeyx=keep") == "apikeyx=keep");
    CHECK(redact("Access_Token=abc;session=def, sig=ghi") ==
          "Access_Token=***;session=***, sig=***");
    CHECK(redact("bearer   tok&x=1") == "bearer   ***&x=1");
    CHECK(redact("Bearer ") == "Bearer ***");
    CHECK(redact("mybearer token") == "mybearer token");
    CHECK(redact("authorization: basic") == "authorization: basic");
    CHECK(redact("authorization=basic") == "authorization=***");
}

TEST_CASE("log runtime redaction leaves ordinary text alone and is idempotent") {
    CHECK(redact("connect timeout after 3s") == "connect timeout after 3s");
    const auto once = redact("https://u:p@h/p?sub=xyz");
    CHECK(redact(once) == once);
    CHECK(once == "https://***@h/p?sub=xyz");
}

TEST_CASE("log runtime redaction is safe on unicode text") {
    CHECK(redact("中文消息") == "中文消息");
    CHECK(redact("密码token=abc") == "密码token=***");
    CHECK(redact("https://用户:密码@example.com/p?token=秘密") ==
          "https://***@example.com/p?token=***");
    auto event = make_event(Level::Warn, "m", "c");
    event.fields.emplace_back("msg", "中文消息");
    CHECK(format_event(event) == "2026-01-02 03:04:05.123 WARN m c msg=中文消息");
}

TEST_CASE("log runtime format event masks a secret field value") {
    auto event = make_event(Level::Warn, "sub", "refresh.fail");
    event.fields.emplace_back("url", "https://api.example.com/sub?token=abc123");
    const auto line = format_event(event);
    CHECK(line.find("token=***") != std::string::npos);
    CHECK(line.find("abc123") == std::string::npos);
}

TEST_CASE("log capture the uid filter comes first then the unfiltered fallback") {
    const auto attempts = capture_attempts(4242, 10123, false);
    REQUIRE(attempts.size() == 2);
    CHECK(attempts[0] ==
          std::vector<std::string>{"logcat", "-v", "time", "--uid", "10123"});
    CHECK(attempts[1] == std::vector<std::string>{"logcat", "-v", "time"});
}

TEST_CASE("log capture an unknown uid falls back to the pid and then unfiltered") {
    const auto got = capture_attempts(4242, 0, false);
    REQUIRE(got.size() == 2);
    CHECK(got[0] == std::vector<std::string>{"logcat", "-v", "time", "--pid", "4242"});
    CHECK(got[1] == std::vector<std::string>{"logcat", "-v", "time"});
    const auto none = capture_attempts(0, -1, false);
    REQUIRE(none.size() == 1);
    CHECK(none[0] == std::vector<std::string>{"logcat", "-v", "time"});
}

TEST_CASE("log capture detailed mode is a single all buffer reader") {
    const auto attempts = capture_attempts(4242, 10123, true);
    REQUIRE(attempts.size() == 1);
    CHECK(attempts[0] == std::vector<std::string>{"logcat", "-v", "time", "-b", "all"});
}

TEST_CASE("log capture every line costs its length plus the newline") {
    Session session;
    CHECK(session.on_line("hello") == LineCost{6, false});
    CHECK(session.on_line("") == LineCost{7, false});
    CHECK(session.on_line("\xF0\x9F\x8C\x90") == LineCost{10, false});
    CHECK(session.written() == 10);
}

TEST_CASE("log capture the file rotates once the budget is reached") {
    Session session;
    const std::string chunk(1'000'000, 'x');
    CHECK(!session.on_line(chunk).rotate);
    CHECK(!session.on_line(chunk).rotate);
    const std::string rest(97'148, 'y');
    auto cost = session.on_line(rest);
    CHECK(cost.written == kMaxFileBytes - 1);
    CHECK(!cost.rotate);
    cost = session.on_line("last");
    CHECK(cost.written == kMaxFileBytes + 4);
    CHECK(cost.rotate);
}

TEST_CASE("log mirror layout and project pin the defaults") {
    CHECK(mirror_layout() == MirrorLayout{200, 5'000, 10'000});
    MirrorEntry entry;
    entry.key = "key";
    entry.query_name = "example.com";
    entry.query_type = 1;
    entry.query_class = 1;
    entry.created_at = 1'000;
    entry.expires_at = 301'000;
    entry.last_hit_at = 2'000;
    entry.hit_count = 7;
    entry.original_ttl_seconds = 300;
    entry.response_size = 45;
    const auto row = project_mirror(entry);
    CHECK(row.entry.key == "key");
    CHECK(row.ttl_offsets.empty());
    CHECK(row.response.empty());
    CHECK(row.entry.response_size == 45);
}

TEST_CASE("log store only log files survive newest first") {
    const auto indexed = index_store_entries({
        store_entry("runtime-20260101-000000.log", 10),
        store_entry(".capture", 99),
        store_entry("runtime-20260103-000000.log", 30),
        store_entry("notes.txt", 50),
        store_entry("runtime-20260102-000000.log", 20),
    });
    REQUIRE(indexed.files.size() == 3);
    CHECK(indexed.files[0].name == "runtime-20260103-000000.log");
    CHECK(indexed.files[1].name == "runtime-20260102-000000.log");
    CHECK(indexed.files[2].name == "runtime-20260101-000000.log");
    CHECK(indexed.keep == 3);
    CHECK(total_bytes(indexed.files) == 300);
}

TEST_CASE("log store a trim keeps the newest three and deletes the rest") {
    std::vector<StoreEntry> listing;
    for (int index = 0; index < 5; ++index) {
        listing.push_back(store_entry("runtime-" + std::to_string(index) + ".log", index));
    }
    const auto indexed = index_store_entries(listing);
    CHECK(indexed.keep == kMaxFiles);
    CHECK(indexed.files.size() == 5);
    CHECK(indexed.files[3].name == "runtime-1.log");
    CHECK(indexed.files[4].name == "runtime-0.log");
}

TEST_CASE("log store equal stamps keep the listing order") {
    const auto indexed = index_store_entries(
        {store_entry("a.log", 7), store_entry("b.log", 7), store_entry("c.log", 7)});
    CHECK(indexed.files[0].name == "a.log");
    CHECK(indexed.files[1].name == "b.log");
    CHECK(indexed.files[2].name == "c.log");
}

TEST_CASE("log store nothing to export answers none") {
    CHECK(!document({}, "", "2026-01-01 00:00:00").has_value());
    CHECK(document({}, "*** *** ***\npid: 1", "2026-01-01 00:00:00").has_value());
    CHECK(document({}, "\n\n", "stamp").has_value() == false);
}

TEST_CASE("log store the document wraps the files and the crash buffer") {
    const std::vector<StoreSection> sections = {
        {"runtime-20260101-000000.log", std::string("first\nline")},
        {"runtime-20260102-000000.log", std::nullopt},
    };
    const std::string rule(80, '=');
    const std::string expected =
        rule + "\n" +
        "                 DITING RUNTIME LOGS EXPORT (2 FILE(S))\n" +
        "                 Exported: 2026-01-02 03:04:05\n" + rule +
        "\n\n---- runtime-20260101-000000.log ----\nfirst\nline\n\n"
        "---- runtime-20260102-000000.log ----\n(无法读取该文件)\n\n"
        "---- 系统 crash 缓冲区 ----\n*** *** ***\npid: 1";
    CHECK(document(sections, "*** *** ***\npid: 1\n", "2026-01-02 03:04:05") ==
          std::optional<std::string>(expected));
}

TEST_CASE("log store one file without a crash has no trailing section") {
    const std::vector<StoreSection> sections = {{"runtime.log", std::string("only")}};
    const auto text = document(sections, "", "stamp");
    REQUIRE(text.has_value());
    CHECK(text->ends_with("---- runtime.log ----\nonly"));
    CHECK(text->find("(1 FILE(S))") != std::string::npos);
    CHECK(text->find("---- 系统 crash 缓冲区 ----") == std::string::npos);
}

TEST_CASE("log store total bytes saturates and render handles empty content") {
    const std::vector<StoreEntry> files = {{"a.log", 1, std::numeric_limits<int64_t>::max()},
                                           {"b.log", 2, 1}};
    CHECK(total_bytes(files) == std::numeric_limits<int64_t>::max());
    const std::vector<StoreSection> sections = {{"a.log", std::string()}};
    const auto text = document(sections, "\n\n", "stamp");
    REQUIRE(text.has_value());
    CHECK(text->ends_with("---- a.log ----\n"));
}
