#pragma once

#include <optional>
#include <string_view>

#include "kernels/rule_core/models.hpp"

namespace diting::rule_core {

CategorizedLine parse_dnsmasq_line(std::string_view line, std::string_view original);
std::optional<CategorizedLine> parse_hosts_line_detailed(std::string_view line,
                                                         std::string_view original);

}  // namespace diting::rule_core
