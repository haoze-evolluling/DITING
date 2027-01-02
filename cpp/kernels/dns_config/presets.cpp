#include "kernels/dns_config/dns_config.hpp"

#include <cstdint>
#include <optional>
#include <string_view>
#include <utility>

namespace diting::dns_config {

std::optional<CachePreset> cache_preset_from_storage(std::string_view value) {
    if (value == "conservative") {
        return CachePreset::Conservative;
    }
    if (value == "balanced") {
        return CachePreset::Balanced;
    }
    if (value == "high_hit_rate") {
        return CachePreset::HighHitRate;
    }
    return std::nullopt;
}

CacheValues cache_preset_values(CachePreset preset) {
    switch (preset) {
        case CachePreset::Conservative:
            return CacheValues{"follow_dns_ttl", 3600, 3600, false, 60, false, 300};
        case CachePreset::HighHitRate:
            return CacheValues{"limit_max_ttl", 21600, 3600, true, 120, true, 900};
        case CachePreset::Balanced:
            break;
    }
    return CacheValues{"limit_max_ttl", 3600, 3600, true, 60, true, 300};
}

std::pair<CacheValues, int32_t> server_cache_document(std::string_view preset_raw) {
    const auto preset = cache_preset_from_storage(preset_raw);
    if (preset == CachePreset::Conservative) {
        return {cache_preset_values(CachePreset::Conservative), 15};
    }
    if (preset == CachePreset::HighHitRate) {
        return {cache_preset_values(CachePreset::HighHitRate), 60};
    }
    return {cache_preset_values(CachePreset::Balanced), 30};
}

}  // namespace diting::dns_config
