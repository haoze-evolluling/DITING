#include "kernels/log/crash.hpp"

namespace diting::log {
namespace {

bool starts_block(std::string_view line) noexcept {
    return line.starts_with("--------- beginning of") || line.starts_with("*** *** ***");
}

}  // namespace

std::vector<std::string> select_crash_blocks(const std::vector<std::string>& lines,
                                             std::string_view package_name) {
    std::vector<std::vector<std::string_view>> blocks;
    for (const std::string& line : lines) {
        if (starts_block(line) || blocks.empty()) {
            blocks.push_back({std::string_view(line)});
        } else {
            blocks.back().push_back(line);
        }
    }
    std::vector<std::string> selected;
    for (const auto& block : blocks) {
        bool matches = false;
        for (const std::string_view line : block) {
            if (line.find(package_name) != std::string_view::npos) {
                matches = true;
                break;
            }
        }
        if (!matches) {
            continue;
        }
        for (const std::string_view line : block) {
            selected.emplace_back(line);
        }
    }
    return selected;
}

}  // namespace diting::log
