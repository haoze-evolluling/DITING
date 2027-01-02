#include "kernels/subscription/model.hpp"

#include "common/json_payload.hpp"
#include "common/unicode.hpp"
#include "kernels/subscription/url.hpp"

namespace diting::subscription {
namespace {

json::Value nullable_text(const json::Value* value) {
    if (value == nullptr || value->is_null()) {
        return nullptr;
    }
    return *value;
}

json::Value optional_integer(const json::Value& row, std::string_view key) {
    const auto value = payload::integer(row, key);
    if (!value.has_value()) {
        return nullptr;
    }
    return *value;
}

std::optional<std::string_view> optional_string(const json::Value& row, std::string_view key) {
    return json::as_str(json::member(row, key));
}

json::Value build_record(const json::Value& request, const std::string& url,
                         const std::optional<std::string>& name, const char* source,
                         const std::optional<std::string>& mirror_template) {
    json::Value record = json::Value::object();
    record["id"] = 0;
    record["url"] = url;
    record["name"] = name.has_value() ? json::Value(*name) : json::Value(nullptr);
    record["sourceType"] = source;
    record["kind"] = kind(optional_string(request, "kind"));
    record["enabled"] = true;
    record["ruleCount"] = 0;
    record["lastUpdated"] = 0;
    record["addedAt"] = payload::integer_or(request, "nowMs", 0);
    record["importState"] = "importing";
    record["importError"] = nullptr;
    record["httpEtag"] = nullptr;
    record["httpLastModified"] = nullptr;
    record["ruleSetHash"] = nullptr;
    record["lastAttemptAt"] = 0;
    record["consecutiveFailureCount"] = 0;
    record["mirrorTemplate"] =
        mirror_template.has_value() ? json::Value(*mirror_template) : json::Value(nullptr);
    record["mirrorFallback"] = payload::flag_or(request, "mirrorFallback", true);
    record["groupId"] = optional_integer(request, "groupId");
    return record;
}

std::string_view after_last_slash(std::string_view text) {
    const size_t slash = text.rfind('/');
    return slash == std::string_view::npos ? text : text.substr(slash + 1);
}

bool ends_with_txt_case_insensitive(std::string_view text) {
    const std::string lowered = unicode::to_lower(text);
    return lowered.size() >= 4 && lowered.compare(lowered.size() - 4, 4, ".txt") == 0;
}

}  // namespace

const char* source_type(std::optional<std::string_view> value) noexcept {
    return value.has_value() && *value == "local" ? "local" : "remote";
}

const char* kind(std::optional<std::string_view> value) {
    if (value.has_value() && unicode::to_lower(unicode::trim(*value)) == "hosts") {
        return "hosts";
    }
    return "domain";
}

const char* import_state(std::optional<std::string_view> value) noexcept {
    if (value.has_value() && *value == "importing") {
        return "importing";
    }
    if (value.has_value() && *value == "failed") {
        return "failed";
    }
    return "ready";
}

const char* auto_update_status(std::optional<std::string_view> value) noexcept {
    if (value.has_value() && *value == "success") {
        return "success";
    }
    if (value.has_value() && *value == "failed") {
        return "failed";
    }
    return "pending_retry";
}

json::Value record_from_row(const json::Value& row) {
    json::Value record = json::Value::object();
    record["id"] = payload::integer_or(row, "id", 0);
    record["url"] = payload::text_or_empty(row, "url");
    record["name"] = payload::text_or_empty(row, "name");
    record["sourceType"] = source_type(optional_string(row, "sourceType"));
    record["kind"] = kind(optional_string(row, "kind"));
    record["enabled"] = payload::flag_or(row, "enabled", true);
    record["ruleCount"] = payload::integer_or(row, "ruleCount", 0);
    record["lastUpdated"] = payload::integer_or(row, "lastUpdated", 0);
    record["addedAt"] = payload::integer_or(row, "addedAt", 0);
    record["importState"] = import_state(optional_string(row, "importState"));
    record["importError"] = nullable_text(json::member(row, "importError"));
    record["httpEtag"] = nullable_text(json::member(row, "httpEtag"));
    record["httpLastModified"] = nullable_text(json::member(row, "httpLastModified"));
    record["ruleSetHash"] = nullable_text(json::member(row, "ruleSetHash"));
    record["lastAttemptAt"] = payload::integer_or(row, "lastAttemptAt", 0);
    record["consecutiveFailureCount"] =
        payload::integer_or(row, "consecutiveFailureCount", 0);
    record["mirrorTemplate"] = nullable_text(json::member(row, "mirrorTemplate"));
    record["mirrorFallback"] = payload::flag_or(row, "mirrorFallback", true);
    record["groupId"] = optional_integer(row, "groupId");
    return record;
}

json::Value group_from_row(const json::Value& row) {
    json::Value record = json::Value::object();
    record["id"] = payload::integer_or(row, "id", 0);
    record["name"] = payload::text_or_empty(row, "name");
    record["autoUpdateEnabled"] = payload::flag_or(row, "autoUpdateEnabled", true);
    record["addedAt"] = payload::integer_or(row, "addedAt", 0);
    return record;
}

json::Value item_from_row(const json::Value& row) {
    json::Value record = json::Value::object();
    record["batchId"] = payload::text_or_empty(row, "batchId");
    record["subscriptionId"] = payload::integer_or(row, "subscriptionId", 0);
    record["status"] = auto_update_status(optional_string(row, "status"));
    record["changed"] = payload::integer(row, "changed") == std::optional<int64_t>(1);
    record["ruleCount"] = payload::integer_or(row, "ruleCount", 0);
    return record;
}

std::optional<std::string> local_name_of(std::string_view uri) {
    const std::string_view segment = after_last_slash(uri);
    std::string_view trimmed = segment;
    if (ends_with_txt_case_insensitive(segment)) {
        trimmed = segment.substr(0, segment.size() - 4);
    }
    if (trimmed.empty()) {
        return std::nullopt;
    }
    return std::string(trimmed);
}

json::Value prepare_add(const json::Value& request) {
    const std::string raw_url = payload::text_or_empty(request, "url");
    const char* source = source_type(optional_string(request, "sourceType"));
    const std::string provided_name = std::string(unicode::trim(payload::text_or_empty(request, "name")));
    const std::string trimmed_url = std::string(unicode::trim(raw_url));

    if (std::string_view(source) == "local") {
        if (trimmed_url.empty()) {
            json::Value error = json::Value::object();
            error["error"] = "pickFile";
            return error;
        }
        const std::string_view picked = after_last_slash(trimmed_url);
        if (!ends_with_txt_case_insensitive(picked)) {
            json::Value error = json::Value::object();
            error["error"] = "pickTxt";
            return error;
        }
        std::optional<std::string> name;
        if (!provided_name.empty()) {
            name = provided_name;
        } else {
            name = local_name_of(trimmed_url);
        }
        json::Value answer = json::Value::object();
        answer["record"] = build_record(request, trimmed_url, name, source, std::nullopt);
        return answer;
    }

    const UrlParts parts = UrlParts::from(request);
    if (const auto valid = validate(trimmed_url, parts); !valid.has_value()) {
        json::Value error = json::Value::object();
        error["error"] = to_string(valid.error());
        return error;
    }
    std::optional<std::string> normalized_mirror;
    const auto template_text = optional_string(request, "mirrorTemplate");
    const auto normalized = normalize_template(template_text);
    if (!normalized.has_value()) {
        json::Value error = json::Value::object();
        error["error"] = to_string(normalized.error());
        return error;
    }
    normalized_mirror = *normalized;
    std::optional<std::string> name;
    if (!provided_name.empty()) {
        name = provided_name;
    } else {
        name = extract_name(trimmed_url, parts.path, parts.host);
    }
    json::Value answer = json::Value::object();
    answer["record"] = build_record(request, trimmed_url, name, source, normalized_mirror);
    answer["needsReimport"] = true;
    return answer;
}

json::Value prepare_edit(const json::Value& request) {
    const json::Value existing = payload::child_object(request, "existing");
    const std::string existing_url = payload::text_or_empty(existing, "url");
    const std::string existing_name = payload::text_or_empty(existing, "name");
    const std::string existing_kind = payload::text_or_empty(existing, "kind");
    const char* source = source_type(optional_string(existing, "sourceType"));
    const bool local = std::string_view(source) == "local";

    const std::string new_url = payload::text_or_empty(request, "url");
    const std::string trimmed_url = local ? existing_url : std::string(unicode::trim(new_url));
    const UrlParts parts = UrlParts::from(request);
    if (!local) {
        if (const auto valid = validate(trimmed_url, parts); !valid.has_value()) {
            json::Value error = json::Value::object();
            error["error"] = to_string(valid.error());
            return error;
        }
    }
    std::optional<std::string> normalized_mirror;
    if (!local) {
        const auto template_text = optional_string(request, "mirrorTemplate");
        const auto normalized = normalize_template(template_text);
        if (!normalized.has_value()) {
            json::Value error = json::Value::object();
            error["error"] = to_string(normalized.error());
            return error;
        }
        normalized_mirror = *normalized;
    }
    const std::string provided_name = std::string(unicode::trim(payload::text_or_empty(request, "name")));
    std::string name;
    if (!provided_name.empty()) {
        name = provided_name;
    } else if (local) {
        name = existing_name;
    } else {
        name = extract_name(trimmed_url, parts.path, parts.host);
    }
    const char* normalized_kind = kind(optional_string(request, "kind"));
    const bool source_changed =
        trimmed_url != existing_url || normalized_kind != existing_kind;
    json::Value values = json::Value::object();
    values["name"] = name;
    values["url"] = trimmed_url;
    values["kind"] = normalized_kind;
    values["groupId"] = optional_integer(request, "groupId");
    values["mirrorTemplate"] =
        normalized_mirror.has_value() ? json::Value(*normalized_mirror) : json::Value(nullptr);
    values["mirrorFallback"] = payload::flag_or(request, "mirrorFallback", true);
    values["resetValidators"] = source_changed;
    json::Value answer = json::Value::object();
    answer["values"] = std::move(values);
    answer["needsReimport"] = source_changed;
    return answer;
}

json::Value prepare_mirror(const json::Value& request) {
    const std::string name = std::string(unicode::trim(payload::text_or_empty(request, "name")));
    const std::string template_text =
        std::string(unicode::trim(payload::text_or_empty(request, "template")));
    json::Value answer = json::Value::object();
    if (name.empty() || template_text.empty()) {
        answer["error"] = "empty";
        return answer;
    }
    answer["name"] = name;
    answer["template"] = template_text;
    return answer;
}

json::Value rows(const json::Value& request, std::string_view table) {
    json::Value items = json::Value::array();
    const json::Value* list = payload::list(request, "rows");
    if (list != nullptr) {
        for (const auto& row : *list) {
            if (table == "groups") {
                items.push_back(group_from_row(row));
            } else if (table == "items") {
                items.push_back(item_from_row(row));
            } else {
                items.push_back(record_from_row(row));
            }
        }
    }
    return items;
}

}  // namespace diting::subscription
