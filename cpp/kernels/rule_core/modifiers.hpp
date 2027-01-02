#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

namespace diting::rule_core {

struct ModifierState {
    bool important = false;
    std::optional<std::string> app_scope;
    bool app_inverted = false;
    std::optional<std::string> rewrite_type;
    std::optional<std::string> rewrite_value;
    bool rewrite_is_block = false;
    bool is_badfilter = false;
    std::optional<std::string> denyallow;
    std::optional<std::string> dns_type;
    std::optional<std::string> removeparam;
    bool demoted = false;
};

enum class ModifierRejection { Invalid, Unsupported, Ignored };

std::optional<ModifierRejection> apply_modifiers(std::string_view spec, ModifierState& state);
bool is_valid_regex(std::string_view pattern);

}  // namespace diting::rule_core
