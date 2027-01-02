#include "kernels/event/event.hpp"

#include <algorithm>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <utility>

#include "common/json.hpp"

namespace diting::event {
namespace {

std::optional<std::string_view> validate_state_data(const json::Value& data) {
    const auto work_mode = json::as_str(json::member(data, "workMode"));
    if (!work_mode.has_value()) {
        return "missing data.workMode";
    }
    if (*work_mode != "normal" && *work_mode != "dns" && *work_mode != "express" &&
        *work_mode != "unknown") {
        return "invalid data.workMode";
    }
    for (const std::string_view flag : {"running", "reclaiming", "persisted"}) {
        if (!json::as_bool(json::member(data, flag)).has_value()) {
            return "missing boolean data flag";
        }
    }
    for (const std::string_view number : {"startedAt", "pausedUntil"}) {
        const auto value = json::as_i64(json::member(data, number));
        if (!value.has_value()) {
            return "missing numeric data field";
        }
        if (*value < 0) {
            return "negative numeric data field";
        }
    }
    const json::Value* error = json::member(data, "error");
    if (error == nullptr || (!error->is_null() && !error->is_string())) {
        return "invalid data.error";
    }
    return std::nullopt;
}

}  // namespace

std::string_view normalize_work_mode(std::string_view work_mode) {
    if (work_mode == "normal" || work_mode == "dns" || work_mode == "express") {
        return work_mode;
    }
    return "unknown";
}

json::Value state_changed(std::string_view work_mode, bool running, bool reclaiming,
                          bool persisted, int64_t started_at, int64_t paused_until,
                          std::optional<std::string_view> error, int64_t ts_ms) {
    json::Value data = json::Value::object();
    data["workMode"] = std::string(normalize_work_mode(work_mode));
    data["running"] = running;
    data["reclaiming"] = reclaiming;
    data["persisted"] = persisted;
    data["startedAt"] = std::max<int64_t>(started_at, 0);
    data["pausedUntil"] = std::max<int64_t>(paused_until, 0);
    if (error.has_value()) {
        data["error"] = std::string(*error);
    } else {
        data["error"] = nullptr;
    }
    json::Value document = json::Value::object();
    document["schema"] = std::string(kSchemaVersion);
    document["event"] = std::string(kEventStateChanged);
    document["ts"] = std::max<int64_t>(ts_ms, 0);
    document["source"] = "android";
    document["data"] = std::move(data);
    return document;
}

std::expected<void, std::string_view> validate(const json::Value& value) {
    if (!value.is_object()) {
        return std::unexpected("envelope is not an object");
    }
    const auto schema = json::as_str(json::member(value, "schema"));
    if (!schema.has_value() || *schema != kSchemaVersion) {
        return std::unexpected("unexpected schema version");
    }
    const auto event = json::as_str(json::member(value, "event"));
    if (!event.has_value()) {
        return std::unexpected("missing event name");
    }
    if (*event != kEventStateChanged) {
        return std::unexpected("unexpected event name");
    }
    const auto ts = json::as_i64(json::member(value, "ts"));
    if (!ts.has_value()) {
        return std::unexpected("missing ts");
    }
    if (*ts < 0) {
        return std::unexpected("negative ts");
    }
    if (!json::as_str(json::member(value, "source")).has_value()) {
        return std::unexpected("missing source");
    }
    const json::Value* data = json::member(value, "data");
    if (!json::is_object(data)) {
        return std::unexpected("missing data");
    }
    const auto data_error = validate_state_data(*data);
    if (data_error.has_value()) {
        return std::unexpected(*data_error);
    }
    return {};
}

}  // namespace diting::event
