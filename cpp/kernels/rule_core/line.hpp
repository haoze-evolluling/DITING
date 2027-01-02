#pragma once

#include <string_view>

#include "kernels/rule_core/models.hpp"

namespace diting::rule_core {

bool is_cosmetic_rule_line(std::string_view line);
CategorizedLine parse_line_without_state(std::string_view line, std::string_view original,
                                         bool allow);

}  // namespace diting::rule_core
