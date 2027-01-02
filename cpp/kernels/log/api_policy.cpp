#include "kernels/log/api.hpp"

#include <algorithm>

#include "kernels/log/crash.hpp"
#include "kernels/log/payload.hpp"

namespace diting::log::api {
namespace {

std::optional<StoredDays> read_stored_days(Reader& reader) {
    const auto present = reader.u8();
    if (!present) return std::nullopt;
    if (*present > 1) return std::nullopt;
    const auto value = reader.i32();
    if (!value) return std::nullopt;
    if (*present == 1) {
        return StoredDays::with_value(*value);
    }
    return StoredDays::absent();
}

}  // namespace

std::optional<std::vector<uint8_t>> retention_plan(std::string_view payload) {
    Reader reader(payload);
    auto log_days = read_stored_days(reader);
    if (!log_days) return std::nullopt;
    auto traffic_days = read_stored_days(reader);
    if (!traffic_days) return std::nullopt;
    const auto now_ms = reader.i64();
    if (!now_ms || !reader.finish()) {
        return std::nullopt;
    }
    const RetentionPlan planned =
        ::diting::log::retention_plan(*log_days, *traffic_days, *now_ms);
    Writer writer;
    writer.i32(planned.log_days);
    writer.i64(planned.log_cutoff_ms);
    writer.i32(planned.traffic_days);
    writer.i64(planned.traffic_cutoff_ms);
    writer.u32(static_cast<uint32_t>(kPrunedTables.size()));
    for (const std::string_view table : kPrunedTables) {
        writer.string(table);
    }
    writer.string(kTrafficTable);
    writer.i64(kRetentionBatchRows);
    return std::move(writer).into_vec();
}

std::optional<std::vector<uint8_t>> crash_select(std::string_view payload) {
    Reader reader(payload);
    auto package_name = reader.string();
    if (!package_name) return std::nullopt;
    const auto count = reader.u32();
    if (!count) return std::nullopt;
    std::vector<std::string> lines;
    lines.reserve(std::min<size_t>(*count, 8192));
    for (uint32_t index = 0; index < *count; ++index) {
        auto line = reader.string();
        if (!line) return std::nullopt;
        lines.push_back(std::move(*line));
    }
    if (!reader.finish()) return std::nullopt;
    const auto selected = select_crash_blocks(lines, *package_name);
    Writer writer;
    writer.u32(static_cast<uint32_t>(selected.size()));
    for (const auto& line : selected) {
        writer.string(line);
    }
    return std::move(writer).into_vec();
}

}  // namespace diting::log::api
