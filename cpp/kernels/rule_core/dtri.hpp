#pragma once

#include <cstdint>
#include <optional>
#include <string_view>
#include <vector>

namespace diting::rule_core::dtri {

inline constexpr uint32_t kMagic = 0x44545249;
inline constexpr uint32_t kVersion = 1;
inline constexpr uint64_t kHeaderSize = 36;

struct Rule {
    std::string_view pattern;
    std::string_view source;
    std::optional<std::string_view> app_scope;
    bool app_inverted = false;
    bool is_wildcard = false;
    std::optional<std::string_view> denyallow;
    bool is_regex = false;
    std::optional<std::string_view> dns_type;
};

enum class ValidationKind { Ok, Header, Version, Counts, Sections };

struct Validation {
    ValidationKind kind = ValidationKind::Header;
    uint64_t expected = 0;
};

bool is_plain(const Rule& rule);
Validation validate_header(std::string_view header, uint64_t file_length);
std::vector<uint8_t> compile(const std::vector<Rule>& rules);
std::optional<std::vector<uint8_t>> compile_packed(std::string_view payload);
std::optional<std::vector<uint8_t>> compile_packed_deduped(std::string_view payload);

}  // namespace diting::rule_core::dtri
