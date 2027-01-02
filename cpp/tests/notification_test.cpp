#include <doctest/doctest.h>

#include <cstdint>
#include <limits>
#include <optional>
#include <string>
#include <vector>

#include "kernels/notification/notification.hpp"

using namespace diting::notification;

namespace {

Stats sample_stats() {
    return Stats{1234, 7, 3, 1, 2, 4};
}

}  // namespace

TEST_CASE("notification numbers use us grouping") {
    CHECK(format_number(0) == "0");
    CHECK(format_number(12) == "12");
    CHECK(format_number(123) == "123");
    CHECK(format_number(1000) == "1,000");
    CHECK(format_number(1234) == "1,234");
    CHECK(format_number(1234567) == "1,234,567");
    CHECK(format_number(-1234) == "-1,234");
    CHECK(format_number(std::numeric_limits<int64_t>::max()) ==
          "9,223,372,036,854,775,807");
    CHECK(format_number(std::numeric_limits<int64_t>::min()) ==
          "-9,223,372,036,854,775,808");
}

TEST_CASE("notification rates match the legacy units") {
    CHECK(format_rates(0, 1023) == "↑ 0 B/s  ↓ 1023 B/s");
    CHECK(format_rates(1024, 1536) == "↑ 1 KB/s  ↓ 2 KB/s");
    CHECK(format_rates(1572864, 524288) == "↑ 1.5 MB/s  ↓ 512 KB/s");
    CHECK(format_rates(1023, 1024) == "↑ 1023 B/s  ↓ 1 KB/s");
    CHECK(format_rates(1048575, 1048576) == "↑ 1024 KB/s  ↓ 1.0 MB/s");
    CHECK(format_rates(1310720, 0) == "↑ 1.3 MB/s  ↓ 0 B/s");
    CHECK(format_rates(-5, 1) == "↑ -5 B/s  ↓ 1 B/s");
    CHECK(format_rates(std::numeric_limits<int64_t>::max(), 0) ==
          "↑ 8796093022208.0 MB/s  ↓ 0 B/s");
}

TEST_CASE("notification labels prefer the localized map then the fallback") {
    const auto line = compose(
        "total\nfailure\nmissing\npassed",
        R"({"total":"Requests","passed":"  "})",
        sample_stats(),
        true,
        0,
        0);
    CHECK(line == std::optional<std::string>("Requests 1,234  ·  通过 7"));
}

TEST_CASE("notification speed is only rendered when the mode has a monitor") {
    const auto on = compose("speed\ntotal", "", sample_stats(), true, 1572864, 0);
    CHECK(on == std::optional<std::string>("↑ 1.5 MB/s  ↓ 0 B/s  ·  请求 1,234"));
    const auto off = compose("speed\ntotal", "", sample_stats(), false, 1572864, 0);
    CHECK(off == std::optional<std::string>("请求 1,234"));
}

TEST_CASE("notification empty or unknown items produce no line") {
    CHECK(!compose("", "", sample_stats(), true, 0, 0).has_value());
    CHECK(!compose("speed", "", sample_stats(), false, 1, 1).has_value());
    CHECK(!compose("unknown", "", sample_stats(), true, 0, 0).has_value());
    CHECK(!compose(" \n\t\n", "", sample_stats(), true, 0, 0).has_value());
}

TEST_CASE("notification malformed labels fall back to the built in text") {
    const auto line = compose("cached", "not json", sample_stats(), false, 0, 0);
    CHECK(line == std::optional<std::string>("缓存命中 2"));
}

TEST_CASE("notification labels accept non string values and keep whitespace") {
    const auto values = compose(
        "total\npassed\nfiltered\nfailed\ncached\nrewritten",
        R"({"total":123,"passed":true,"filtered":null,"failed":[1,"x"],"cached":{"b":2,"a":1},"rewritten":1.5})",
        sample_stats(),
        false,
        0,
        0);
    CHECK(values == std::optional<std::string>(
                         "123 1,234  ·  true 7  ·  过滤 3  ·  [1,\"x\"] 1  ·  "
                         "{\"a\":1,\"b\":2} 2  ·  1.5 4"));
    const auto spaced = compose("total", R"({"total":"  Req  "})", sample_stats(), false, 0, 0);
    CHECK(spaced == std::optional<std::string>("  Req   1,234"));
    const auto unicode_blank =
        compose("total\npassed", "{\"total\":\"\u3000\",\"passed\":\"\u00a0\"}", sample_stats(),
                false, 0, 0);
    CHECK(unicode_blank == std::optional<std::string>("请求 1,234  ·  通过 7"));
    const auto non_object = compose("total", R"(["Requests"])", sample_stats(), false, 0, 0);
    CHECK(non_object == std::optional<std::string>("请求 1,234"));
    const auto non_bmp = compose("total", R"({"total":"😀"})", sample_stats(), false, 0, 0);
    CHECK(non_bmp == std::optional<std::string>("\xF0\x9F\x98\x80 1,234"));
    const auto float_label = compose("total", R"({"total":1e20})", sample_stats(), false, 0, 0);
    CHECK(float_label == std::optional<std::string>("1e+20 1,234"));
}

TEST_CASE("notification items trim unicode whitespace and skip blanks") {
    const auto line =
        compose(" \u3000total\u00a0\r\n\t\npassed \t\nspeed ", "", sample_stats(), true, 1024,
                1024);
    CHECK(line == std::optional<std::string>("请求 1,234  ·  通过 7  ·  ↑ 1 KB/s  ↓ 1 KB/s"));
    const auto duplicate = compose("total\ntotal\nspeed\nspeed", "", sample_stats(), true, 0, 0);
    CHECK(duplicate == std::optional<std::string>(
                           "请求 1,234  ·  请求 1,234  ·  ↑ 0 B/s  ↓ 0 B/s  ·  ↑ 0 B/s  ↓ 0 B/s"));
}

TEST_CASE("notification settings missing items use the legacy speed switch") {
    CHECK(stats_items("", false, true) == std::vector<std::string>{"speed"});
    CHECK(stats_items("", false, false).empty());
}

TEST_CASE("notification settings present items are trimmed deduplicated and ordered") {
    CHECK(stats_items(" total, ,passed,total, speed ", true, true) ==
          std::vector<std::string>{"total", "passed", "speed"});
    CHECK(stats_items("", true, true).empty());
    CHECK(stats_items("\u3000total\u00a0, total, \tpassed\r\n", true, false) ==
          std::vector<std::string>{"total", "passed"});
    CHECK(stats_items("a,b,a,c,b", true, false) ==
          std::vector<std::string>{"a", "b", "c"});
}

TEST_CASE("notification settings running text prefers custom then mode then fallback") {
    CHECK(running_text("  custom  ", "mode", "fallback") == "  custom  ");
    CHECK(running_text("  ", "mode", "fallback") == "mode");
    CHECK(running_text("", " ", "fallback") == "fallback");
    CHECK(running_text("\u3000", "\u00a0", "fallback") == "fallback");
    CHECK(running_text("", "  mode  ", "fallback") == "  mode  ");
    CHECK(running_text("", "", "") == "");
}
