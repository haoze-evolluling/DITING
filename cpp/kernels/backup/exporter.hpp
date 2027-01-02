#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"
#include "kernels/backup/groups.hpp"

namespace diting::backup {

inline constexpr char kBackupFormat[] = "diting-backup";
inline constexpr int64_t kBackupVersion = 3;

enum class EnvelopeKind : uint8_t {
    Empty,
    NotJson,
    RootNotObject,
    NotBackup,
    NoVersion,
    TooNew,
    NoData,
};

struct EnvelopeError {
    EnvelopeKind kind = EnvelopeKind::Empty;
    std::optional<int64_t> detail;
};

const char* envelope_kind_name(EnvelopeKind kind);

struct EnvelopeCheck {
    std::optional<json::Value> record;
    EnvelopeError error;
    std::optional<std::string> message;

    bool ok() const noexcept { return record.has_value(); }
};

EnvelopeCheck check_envelope_with_message(std::string_view text);
std::vector<Group> present_groups(const json::Value& data);
std::string serialize_document(const json::Value& document);

namespace exporter {

json::Value run(const json::Value& input);
json::Value run_to_file(const json::Value& input);

}  // namespace exporter

}  // namespace diting::backup
