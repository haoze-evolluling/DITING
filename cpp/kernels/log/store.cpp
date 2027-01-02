#include "kernels/log/store.hpp"

#include <algorithm>

#include "kernels/log/wrap.hpp"

namespace diting::log {
namespace {

constexpr std::string_view kLogSuffix = ".log";
constexpr std::string_view kRule =
    "================================================================================";
constexpr std::string_view kTitlePrefix = "                 DITING RUNTIME LOGS EXPORT (";
constexpr std::string_view kExportedLabel = "                 Exported: ";
constexpr std::string_view kCrashTitle = "---- 系统 crash 缓冲区 ----";

}  // namespace

StoreIndex index_store_entries(std::vector<StoreEntry> files) {
    files.erase(std::remove_if(files.begin(), files.end(),
                               [](const StoreEntry& entry) {
                                   return !entry.name.ends_with(kLogSuffix);
                               }),
                files.end());
    std::stable_sort(files.begin(), files.end(),
                     [](const StoreEntry& left, const StoreEntry& right) {
                         return left.last_modified > right.last_modified;
                     });
    const size_t keep = std::min(files.size(), kMaxFiles);
    return StoreIndex{std::move(files), keep};
}

int64_t total_bytes(const std::vector<StoreEntry>& files) noexcept {
    int64_t sum = 0;
    for (const StoreEntry& file : files) {
        sum = saturating_add(sum, file.length);
    }
    return sum;
}

std::optional<std::string> render_document(std::string_view prefix,
                                           const std::vector<StoreSection>& sections,
                                           std::string_view crash, std::string_view exported_at) {
    while (!crash.empty() && crash.back() == '\n') {
        crash.remove_suffix(1);
    }
    if (sections.empty() && crash.empty()) {
        return std::nullopt;
    }
    std::string text;
    text.reserve(prefix.size() + 256 + exported_at.size());
    text.append(prefix);
    text.append(kRule);
    text.push_back('\n');
    text.append(kTitlePrefix);
    text.append(std::to_string(sections.size()));
    text.append(" FILE(S))\n");
    text.append(kExportedLabel);
    text.append(exported_at);
    text.push_back('\n');
    text.append(kRule);
    text.append("\n\n");
    for (size_t index = 0; index < sections.size(); ++index) {
        if (index > 0) {
            text.append("\n\n");
        }
        const StoreSection& section = sections[index];
        text.append("---- ");
        text.append(section.name);
        text.append(" ----\n");
        if (section.content.has_value()) {
            text.append(*section.content);
        } else {
            text.append(kUnreadable);
        }
    }
    if (!crash.empty()) {
        if (!sections.empty()) {
            text.append("\n\n");
        }
        text.append(kCrashTitle);
        text.push_back('\n');
        text.append(crash);
    }
    return text;
}

std::optional<std::string> document(const std::vector<StoreSection>& sections,
                                    std::string_view crash, std::string_view exported_at) {
    return render_document("", sections, crash, exported_at);
}

}  // namespace diting::log
