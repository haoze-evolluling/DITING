#pragma once

#include <cstdint>
#include <expected>

#include "kernels/backup/importer.hpp"

namespace diting::backup::import_settings {

std::expected<Outcome, const char*> appearance(const json::Value& value,
                                              const json::Value& current,
                                              Plan& plan);
std::expected<Outcome, const char*> system(const json::Value& value,
                                           const json::Value& current,
                                           int64_t now,
                                           Plan& plan);

}  // namespace diting::backup::import_settings
