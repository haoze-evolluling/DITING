#pragma once

#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

namespace diting::log {

inline constexpr int64_t kMaxFileBytes = 2 * 1024 * 1024;
inline constexpr size_t kMaxFiles = 3;
inline constexpr std::string_view kUnreadable = "(无法读取该文件)";

struct StoreEntry {
    std::string name;
    int64_t last_modified = 0;
    int64_t length = 0;
    bool operator==(const StoreEntry&) const = default;
};

struct StoreSection {
    std::string name;
    std::optional<std::string> content;
    bool operator==(const StoreSection&) const = default;
};

struct StoreIndex {
    std::vector<StoreEntry> files;
    size_t keep = 0;
    bool operator==(const StoreIndex&) const = default;
};

StoreIndex index_store_entries(std::vector<StoreEntry> files);
int64_t total_bytes(const std::vector<StoreEntry>& files) noexcept;
std::optional<std::string> render_document(std::string_view prefix,
                                           const std::vector<StoreSection>& sections,
                                           std::string_view crash, std::string_view exported_at);
std::optional<std::string> document(const std::vector<StoreSection>& sections,
                                    std::string_view crash, std::string_view exported_at);

}  // namespace diting::log
