#pragma once

#include <string>
#include <string_view>
#include <vector>

namespace diting::log {

std::vector<std::string> select_crash_blocks(const std::vector<std::string>& lines,
                                             std::string_view package_name);

}  // namespace diting::log
