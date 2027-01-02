#pragma once

#include <cstdint>
#include <string>
#include <vector>

namespace diting::log {

inline constexpr int64_t kMirrorMaxRows = 200;
inline constexpr int64_t kMirrorInitialDelayMs = 5'000;
inline constexpr int64_t kMirrorIntervalMs = 10'000;
inline constexpr const char* kMirrorEmptyTtlOffsets = "";

struct MirrorEntry {
    std::string key;
    std::string query_name;
    int32_t query_type = 0;
    int32_t query_class = 0;
    int64_t created_at = 0;
    int64_t expires_at = 0;
    int64_t last_hit_at = 0;
    int64_t hit_count = 0;
    int64_t original_ttl_seconds = 0;
    int32_t response_size = 0;
};

struct MirrorRow {
    MirrorEntry entry;
    std::string ttl_offsets;
    std::vector<uint8_t> response;
};

struct MirrorLayout {
    int64_t max_rows = kMirrorMaxRows;
    int64_t initial_delay_ms = kMirrorInitialDelayMs;
    int64_t interval_ms = kMirrorIntervalMs;
    bool operator==(const MirrorLayout&) const = default;
};

MirrorLayout mirror_layout() noexcept;
MirrorRow project_mirror(MirrorEntry entry);

}  // namespace diting::log
