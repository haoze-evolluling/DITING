#pragma once

#include <expected>

#include "kernels/backup/importer.hpp"

namespace diting::backup::import_lists {

Outcome excluded(const json::Value& value, const json::Value& current, Plan& plan);
std::expected<Outcome, const char*> blocked(const json::Value& value,
                                           const json::Value& current,
                                           Plan& plan);
std::expected<Outcome, const char*> allowlist(const json::Value& value,
                                             const json::Value& current,
                                             Plan& plan);
std::expected<Outcome, const char*> http_inspection(const json::Value& value,
                                                    const json::Value& current,
                                                    Plan& plan);

}  // namespace diting::backup::import_lists
