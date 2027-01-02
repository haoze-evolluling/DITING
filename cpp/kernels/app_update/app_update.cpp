#include "kernels/app_update/app_update.hpp"

#include <algorithm>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/unicode.hpp"

namespace diting::app_update {
namespace {

std::string text_value(const json::Value* value) {
    if (value == nullptr || value->is_null()) {
        return {};
    }
    if (value->is_string()) {
        return value->get<std::string>();
    }
    return json::dump(*value);
}

bool parse_i64(std::string_view text, int64_t& out) {
    if (text.empty()) {
        return false;
    }
    size_t index = 0;
    bool negative = false;
    if (text[0] == '+' || text[0] == '-') {
        negative = text[0] == '-';
        index = 1;
        if (index == text.size()) {
            return false;
        }
    }
    const uint64_t limit = negative ? static_cast<uint64_t>(INT64_MAX) + 1
                                    : static_cast<uint64_t>(INT64_MAX);
    uint64_t value = 0;
    for (; index < text.size(); ++index) {
        const unsigned char ch = static_cast<unsigned char>(text[index]);
        if (ch < '0' || ch > '9') {
            return false;
        }
        const uint64_t digit = static_cast<uint64_t>(ch - '0');
        if (value > (limit - digit) / 10) {
            return false;
        }
        value = value * 10 + digit;
    }
    if (negative) {
        if (value == static_cast<uint64_t>(INT64_MAX) + 1) {
            out = INT64_MIN;
        } else {
            out = -static_cast<int64_t>(value);
        }
    } else {
        out = static_cast<int64_t>(value);
    }
    return true;
}

std::optional<std::vector<int64_t>> components(std::string_view value) {
    std::string_view normalized = unicode::trim(value);
    if (!normalized.empty() && normalized.front() == 'v') {
        normalized.remove_prefix(1);
    }
    const size_t dash = normalized.find('-');
    if (dash != std::string_view::npos) {
        normalized = normalized.substr(0, dash);
    }
    if (normalized.empty()) {
        return std::nullopt;
    }
    std::vector<int64_t> parts;
    size_t start = 0;
    while (true) {
        const size_t dot = normalized.find('.', start);
        const std::string_view part =
            normalized.substr(start, dot == std::string_view::npos ? std::string_view::npos
                                                                   : dot - start);
        int64_t parsed = 0;
        if (!parse_i64(part, parsed)) {
            return std::nullopt;
        }
        parts.push_back(parsed);
        if (dot == std::string_view::npos) {
            break;
        }
        start = dot + 1;
    }
    return parts;
}

bool is_apk(const json::Value& asset) {
    const std::string lower = unicode::to_lower(text_value(json::member(asset, "name")));
    return std::string_view(lower).ends_with(".apk");
}

const json::Value* pick_asset(const json::Value* assets) {
    if (assets == nullptr || !assets->is_array()) {
        return nullptr;
    }
    const json::Value* fallback = nullptr;
    for (const auto& asset : *assets) {
        if (!asset.is_object()) {
            continue;
        }
        if (!is_apk(asset)) {
            continue;
        }
        const std::string lower = unicode::to_lower(text_value(json::member(asset, "name")));
        if (lower.find("arm64-v8a") != std::string::npos) {
            return &asset;
        }
        if (fallback == nullptr) {
            fallback = &asset;
        }
    }
    return fallback;
}

json::Value error_value(const char* code) {
    json::Value answer = json::Value::object();
    answer["kind"] = "error";
    answer["code"] = code;
    return answer;
}

}  // namespace

bool is_newer_version(std::string_view remote, std::string_view current) {
    const auto remote_parts = components(remote);
    const auto current_parts = components(current);
    if (!remote_parts.has_value() || !current_parts.has_value()) {
        return false;
    }
    const size_t length = std::max(remote_parts->size(), current_parts->size());
    for (size_t index = 0; index < length; ++index) {
        const int64_t remote_value = index < remote_parts->size() ? (*remote_parts)[index] : 0;
        const int64_t current_value = index < current_parts->size() ? (*current_parts)[index] : 0;
        if (remote_value != current_value) {
            return remote_value > current_value;
        }
    }
    return false;
}

json::Value parse_latest_release(std::string_view payload, std::string_view current_version) {
    const auto decoded = json::parse(payload);
    if (!decoded.has_value()) {
        return error_value("responseNotJson");
    }
    if (!decoded->is_object()) {
        return error_value("unexpectedFormat");
    }
    const std::string raw_tag = text_value(json::member(*decoded, "tag_name"));
    const std::string remote_version(unicode::trim(raw_tag));
    if (remote_version.empty()) {
        return error_value("missingTag");
    }
    if (!is_newer_version(remote_version, current_version)) {
        json::Value answer = json::Value::object();
        answer["kind"] = "upToDate";
        answer["currentVersion"] = std::string(current_version);
        return answer;
    }
    const json::Value* asset = pick_asset(json::member(*decoded, "assets"));
    if (asset == nullptr) {
        return error_value("noApk");
    }
    const std::string raw_url = text_value(json::member(*asset, "browser_download_url"));
    const std::string download_url(unicode::trim(raw_url));
    if (download_url.empty()) {
        return error_value("badDownloadUrl");
    }
    const std::string raw_name = text_value(json::member(*asset, "name"));
    const std::string name(unicode::trim(raw_name));
    const std::string version = remote_version.starts_with('v')
                                    ? remote_version.substr(1)
                                    : remote_version;
    const std::string raw_notes = text_value(json::member(*decoded, "body"));
    json::Value answer = json::Value::object();
    answer["kind"] = "available";
    answer["currentVersion"] = std::string(current_version);
    answer["version"] = version;
    answer["downloadUrl"] = download_url;
    answer["fileName"] = name.empty() ? json::Value(nullptr) : json::Value(name);
    answer["releaseNotes"] = std::string(unicode::trim(raw_notes));
    return answer;
}

json::Value status_message(int64_t status, std::string_view body) {
    json::Value answer = json::Value::object();
    if (status == 403 && body.find("rate limit") != std::string_view::npos) {
        answer["kind"] = "rateLimited";
        answer["status"] = status;
        return answer;
    }
    const char* kind = "unexpectedStatus";
    if (status == 403) {
        kind = "forbidden";
    } else if (status == 404) {
        kind = "notFound";
    } else if (status >= 500) {
        kind = "serverError";
    }
    answer["kind"] = kind;
    answer["status"] = status;
    return answer;
}

std::optional<json::Value> handle_operation(const json::Value& request) {
    const auto op = json::as_str(json::member(request, "op"));
    if (!op.has_value()) {
        return std::nullopt;
    }
    if (*op == "parseLatestRelease") {
        const auto payload = json::as_str(json::member(request, "payload"));
        const auto current = json::as_str(json::member(request, "currentVersion"));
        if (!payload.has_value() || !current.has_value()) {
            return std::nullopt;
        }
        return parse_latest_release(*payload, *current);
    }
    if (*op == "isNewerVersion") {
        const auto remote = json::as_str(json::member(request, "remote"));
        const auto current = json::as_str(json::member(request, "current"));
        if (!remote.has_value() || !current.has_value()) {
            return std::nullopt;
        }
        json::Value answer = json::Value::object();
        answer["value"] = is_newer_version(*remote, *current);
        return answer;
    }
    if (*op == "statusMessage") {
        const auto status = json::as_i64(json::member(request, "status"));
        const auto body = json::as_str(json::member(request, "body"));
        if (!status.has_value() || !body.has_value()) {
            return std::nullopt;
        }
        return status_message(*status, *body);
    }
    return std::nullopt;
}

}  // namespace diting::app_update
