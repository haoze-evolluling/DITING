#pragma once

#include <cstdint>
#include <expected>

#include "kernels/backup/importer.hpp"

namespace diting::backup::import_rules {

std::expected<Outcome, const char*> subscriptions(const json::Value& value,
                                                  const json::Value& current,
                                                  int64_t now,
                                                  bool has_database,
                                                  Plan& plan);
std::expected<Outcome, const char*> domain_rules(const json::Value& value,
                                                 const json::Value& current,
                                                 int64_t now,
                                                 bool has_database,
                                                 Plan& plan);
std::expected<Outcome, const char*> rewrite(Group group,
                                            const json::Value& value,
                                            const json::Value& current,
                                            int64_t now,
                                            bool has_database,
                                            Plan& plan);
std::expected<Outcome, const char*> address_rules(const json::Value& value,
                                                  const json::Value& current,
                                                  int64_t now,
                                                  bool has_database,
                                                  Plan& plan);

}  // namespace diting::backup::import_rules
