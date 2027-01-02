#pragma once

#include <string_view>

#include "kernels/rule_core/models.hpp"

namespace diting::rule_core {

CategorizedLine parse_categorized_line(std::string_view original_line);
CategorizedRules parse_document(std::string_view text);

}  // namespace diting::rule_core
