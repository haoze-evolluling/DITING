#pragma once

#include "kernels/backup/importer.hpp"

namespace diting::backup::import_prefs {

Outcome providers(const json::Value& value, const json::Value& current, Plan& plan);
Outcome bootstrap(const json::Value& value, const json::Value& current, Plan& plan);
Outcome cache(const json::Value& value, const json::Value& current, Plan& plan);
Outcome outbound(const json::Value& value, const json::Value& current, Plan& plan);

}  // namespace diting::backup::import_prefs
