#include "kernels/notification/notification.hpp"

#include <algorithm>
#include <string>
#include <string_view>
#include <vector>

#include "common/unicode.hpp"

namespace diting::notification {

std::vector<std::string> stats_items(std::string_view raw, bool has_raw, bool legacy_speed) {
    if (!has_raw) {
        if (legacy_speed) {
            return {"speed"};
        }
        return {};
    }
    std::vector<std::string> items;
    size_t start = 0;
    while (true) {
        const size_t pos = raw.find(',', start);
        const std::string_view part =
            pos == std::string_view::npos ? raw.substr(start) : raw.substr(start, pos - start);
        const std::string_view id = unicode::trim(part);
        if (!id.empty() &&
            std::none_of(items.begin(), items.end(), [id](const std::string& existing) {
                return std::string_view(existing) == id;
            })) {
            items.emplace_back(id);
        }
        if (pos == std::string_view::npos) {
            break;
        }
        start = pos + 1;
    }
    return items;
}

std::string running_text(std::string_view custom, std::string_view mode_default,
                         std::string_view fallback) {
    if (!unicode::trim(custom).empty()) {
        return std::string(custom);
    }
    if (!unicode::trim(mode_default).empty()) {
        return std::string(mode_default);
    }
    return std::string(fallback);
}

}  // namespace diting::notification
