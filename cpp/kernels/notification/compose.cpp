#include "kernels/notification/notification.hpp"

#include <cmath>
#include <cstdint>
#include <map>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "common/json.hpp"
#include "common/unicode.hpp"

namespace diting::notification {
namespace {

constexpr std::string_view kSeparator = "  ·  ";

struct FallbackLabel {
    std::string_view id;
    std::string_view label;
};

constexpr FallbackLabel kFallbackLabels[] = {
    {"total", "请求"},
    {"passed", "通过"},
    {"filtered", "过滤"},
    {"failed", "失败"},
    {"cached", "缓存命中"},
    {"rewritten", "覆写"},
};

std::string_view fallback_label(std::string_view id) {
    for (const auto& entry : kFallbackLabels) {
        if (entry.id == id) {
            return entry.label;
        }
    }
    return {};
}

std::map<std::string, std::string> labels(std::string_view raw) {
    std::map<std::string, std::string> out;
    const auto parsed = json::parse(raw);
    if (!parsed.has_value() || !parsed->is_object()) {
        return out;
    }
    for (const auto& [key, value] : parsed->items()) {
        std::string text;
        if (value.is_string()) {
            text = value.get_ref<const std::string&>();
        } else if (!value.is_null()) {
            text = json::dump(value);
        }
        if (!unicode::trim(text).empty()) {
            out.emplace(key, std::move(text));
        }
    }
    return out;
}

std::optional<int64_t> stat_value(std::string_view id, const Stats& stats) {
    if (id == "total") {
        return stats.total;
    }
    if (id == "passed") {
        return stats.passed;
    }
    if (id == "filtered") {
        return stats.filtered;
    }
    if (id == "failed") {
        return stats.failed;
    }
    if (id == "cached") {
        return stats.cached;
    }
    if (id == "rewritten") {
        return stats.rewritten;
    }
    return std::nullopt;
}

std::string format_rate(int64_t bytes) {
    constexpr int64_t kKb = 1024;
    constexpr int64_t kMb = 1024 * 1024;
    if (bytes >= kMb) {
        const int64_t tenths = static_cast<int64_t>(
            std::round((static_cast<double>(bytes) / static_cast<double>(kMb)) * 10.0));
        return std::to_string(tenths / 10) + "." + std::to_string(tenths % 10) + " MB/s";
    }
    if (bytes >= kKb) {
        const int64_t whole = static_cast<int64_t>(
            std::round(static_cast<double>(bytes) / static_cast<double>(kKb)));
        return std::to_string(whole) + " KB/s";
    }
    return std::to_string(bytes) + " B/s";
}

}  // namespace

std::optional<std::string> compose(std::string_view items, std::string_view labels_json,
                                   const Stats& stats, bool with_speed, int64_t tx_bps,
                                   int64_t rx_bps) {
    const auto label_map = labels(labels_json);
    std::vector<std::string> parts;
    size_t start = 0;
    while (start <= items.size()) {
        const size_t pos = items.find('\n', start);
        const std::string_view raw =
            pos == std::string_view::npos ? items.substr(start) : items.substr(start, pos - start);
        const std::string_view id = unicode::trim(raw);
        if (!id.empty()) {
            if (id == "speed") {
                if (with_speed) {
                    parts.push_back(format_rates(tx_bps, rx_bps));
                }
            } else if (const auto value = stat_value(id, stats); value.has_value()) {
                std::string_view label;
                const auto it = label_map.find(std::string(id));
                if (it != label_map.end() && !unicode::trim(it->second).empty()) {
                    label = it->second;
                } else {
                    label = fallback_label(id);
                }
                if (label.empty()) {
                    label = id;
                }
                parts.push_back(std::string(label) + " " + format_number(*value));
            }
        }
        if (pos == std::string_view::npos) {
            break;
        }
        start = pos + 1;
    }
    if (parts.empty()) {
        return std::nullopt;
    }
    std::string out;
    for (size_t index = 0; index < parts.size(); ++index) {
        if (index > 0) {
            out.append(kSeparator);
        }
        out.append(parts[index]);
    }
    return out;
}

std::string format_number(int64_t value) {
    const uint64_t magnitude =
        value < 0 ? (uint64_t{0} - static_cast<uint64_t>(value)) : static_cast<uint64_t>(value);
    const std::string digits = std::to_string(magnitude);
    std::string out;
    out.reserve(digits.size() + digits.size() / 3 + (value < 0 ? 1 : 0));
    if (value < 0) {
        out.push_back('-');
    }
    for (size_t index = 0; index < digits.size(); ++index) {
        if (index > 0 && (digits.size() - index) % 3 == 0) {
            out.push_back(',');
        }
        out.push_back(digits[index]);
    }
    return out;
}

std::string format_rates(int64_t tx_bps, int64_t rx_bps) {
    return "↑ " + format_rate(tx_bps) + "  ↓ " + format_rate(rx_bps);
}

}  // namespace diting::notification
