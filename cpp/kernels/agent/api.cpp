#include "kernels/agent/agent.hpp"

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <limits>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "common/json.hpp"
#include "common/unicode.hpp"

namespace diting::agent {
namespace {

constexpr const char* kChatSuffix = "/chat/completions";

std::string trim_end_slashes(std::string_view value) {
    size_t end = value.size();
    while (end > 0 && value[end - 1] == '/') {
        --end;
    }
    return std::string(value.substr(0, end));
}

bool ends_with(std::string_view text, std::string_view suffix) {
    return text.size() >= suffix.size() &&
           text.substr(text.size() - suffix.size()) == suffix;
}

uint32_t f64_to_u32(double value) {
    if (std::isnan(value) || value <= 0.0) {
        return 0;
    }
    if (value >= static_cast<double>(std::numeric_limits<uint32_t>::max())) {
        return std::numeric_limits<uint32_t>::max();
    }
    return static_cast<uint32_t>(value);
}

uint32_t usage_of(const json::Value* usage, std::string_view key) {
    if (usage == nullptr) {
        return 0;
    }
    const json::Value* field = json::member(usage, key);
    if (field == nullptr) {
        return 0;
    }
    const auto number = json::as_f64(field);
    if (!number.has_value()) {
        return 0;
    }
    return f64_to_u32(*number);
}

std::string truncate_detail(std::string_view message) {
    std::vector<char16_t> units;
    units.reserve(message.size());
    size_t pos = 0;
    while (pos < message.size()) {
        char32_t cp = 0;
        if (!unicode::decode_next(message, pos, cp)) {
            break;
        }
        if (cp <= 0xFFFF) {
            units.push_back(static_cast<char16_t>(cp));
        } else {
            const char32_t adjusted = cp - 0x10000;
            units.push_back(static_cast<char16_t>(0xD800 + (adjusted >> 10)));
            units.push_back(static_cast<char16_t>(0xDC00 + (adjusted & 0x3FF)));
        }
    }
    if (units.size() <= kServerDetailLimit) {
        return std::string(message);
    }
    std::string truncated;
    truncated.reserve(kServerDetailLimit * 3);
    const size_t limit = kServerDetailLimit;
    for (size_t index = 0; index < limit; ++index) {
        const char16_t unit = units[index];
        if (unit >= 0xD800 && unit <= 0xDBFF) {
            if (index + 1 < limit && units[index + 1] >= 0xDC00 && units[index + 1] <= 0xDFFF) {
                const char32_t cp = 0x10000 +
                                    ((static_cast<char32_t>(unit) - 0xD800) << 10) +
                                    (static_cast<char32_t>(units[index + 1]) - 0xDC00);
                unicode::append_utf8(truncated, cp);
                ++index;
            } else {
                unicode::append_utf8(truncated, 0xFFFD);
            }
        } else if (unit >= 0xDC00 && unit <= 0xDFFF) {
            unicode::append_utf8(truncated, 0xFFFD);
        } else {
            unicode::append_utf8(truncated, unit);
        }
    }
    unicode::append_utf8(truncated, 0x2026);
    return truncated;
}

}  // namespace

std::optional<std::string> chat_endpoint(std::string_view raw_base_url) {
    const std::string trimmed = trim_end_slashes(unicode::trim(raw_base_url));
    if (trimmed.empty()) {
        return std::nullopt;
    }
    if (ends_with(trimmed, "/chat/completions")) {
        return trimmed;
    }
    if (ends_with(trimmed, "/v1")) {
        return trimmed + "/chat/completions";
    }
    if (ends_with(trimmed, "/api")) {
        return trimmed + "/v1/chat/completions";
    }
    const std::string lower = unicode::to_lower(trimmed);
    if (lower == "https://api.openai.com" || lower == "https://api.deepseek.com") {
        return trimmed + "/v1/chat/completions";
    }
    return trimmed + "/chat/completions";
}

std::optional<std::string> models_endpoint(std::string_view raw_base_url) {
    const std::string trimmed = trim_end_slashes(unicode::trim(raw_base_url));
    if (trimmed.empty()) {
        return std::nullopt;
    }
    if (ends_with(trimmed, kChatSuffix)) {
        return trimmed.substr(0, trimmed.size() - std::string_view(kChatSuffix).size()) + "/models";
    }
    if (ends_with(trimmed, "/v1")) {
        return trimmed + "/models";
    }
    if (ends_with(trimmed, "/api")) {
        return trimmed + "/v1/models";
    }
    const std::string lower = unicode::to_lower(trimmed);
    if (lower == "https://api.openai.com" || lower == "https://api.deepseek.com") {
        return trimmed + "/v1/models";
    }
    return trimmed + "/models";
}

std::string chat_body(std::string_view model,
                      const std::vector<std::pair<std::string, std::string>>& messages,
                      double temperature) {
    const std::string trimmed = std::string(unicode::trim(model));
    const std::string effective = trimmed.empty() ? std::string("deepseek-flash") : trimmed;
    std::string body;
    body.append("{\"model\":");
    body.append(json::dump(json::Value(effective)));
    body.append(",\"messages\":[");
    for (size_t index = 0; index < messages.size(); ++index) {
        if (index > 0) {
            body.push_back(',');
        }
        body.append("{\"role\":");
        body.append(json::dump(json::Value(messages[index].first)));
        body.append(",\"content\":");
        body.append(json::dump(json::Value(messages[index].second)));
        body.push_back('}');
    }
    body.append("],\"temperature\":");
    body.append(json::dump(json::Value(temperature)));
    body.push_back('}');
    return body;
}

ParseChatResult parse_chat(std::string_view body, std::string_view fallback_model) {
    ParseChatResult result;
    const auto decoded = json::parse(body);
    if (!decoded.has_value()) {
        result.error = ParseError::InvalidJson;
        return result;
    }
    if (!decoded->is_object()) {
        result.error = ParseError::NotJsonObject;
        return result;
    }
    std::string content;
    if (const json::Value* choices = json::member(*decoded, "choices");
        choices != nullptr && choices->is_array() && !choices->empty()) {
        const json::Value& first = (*choices)[0];
        if (first.is_object()) {
            std::optional<std::string_view> message_content;
            const json::Value* message = json::member(first, "message");
            if (message != nullptr && message->is_object()) {
                message_content = json::as_str(json::member(*message, "content"));
            }
            if (message_content.has_value()) {
                content = std::string(unicode::trim(*message_content));
            } else {
                const auto text = json::as_str(json::member(first, "text"));
                if (text.has_value()) {
                    content = std::string(unicode::trim(*text));
                }
            }
        }
    }
    if (content.empty()) {
        result.error = ParseError::EmptyContent;
        return result;
    }
    const json::Value* usage = json::member(*decoded, "usage");
    std::string model;
    const json::Value* model_field = json::member(*decoded, "model");
    if (model_field != nullptr && model_field->is_string()) {
        const std::string& text = model_field->get_ref<const std::string&>();
        const std::string_view trimmed = unicode::trim(text);
        if (!trimmed.empty()) {
            model = std::string(trimmed);
        } else {
            model = std::string(fallback_model);
        }
    } else {
        model = std::string(fallback_model);
    }
    result.ok = true;
    result.reply.content = content;
    result.reply.model = model;
    result.reply.prompt_tokens = usage_of(usage, "prompt_tokens");
    result.reply.completion_tokens = usage_of(usage, "completion_tokens");
    result.reply.total_tokens = usage_of(usage, "total_tokens");
    return result;
}

ParseModelsResult parse_models(std::string_view body) {
    ParseModelsResult result;
    const auto decoded = json::parse(body);
    if (!decoded.has_value()) {
        result.error = ParseError::InvalidJson;
        return result;
    }
    if (!decoded->is_object()) {
        result.error = ParseError::NoModelListJson;
        return result;
    }
    const json::Value* array = nullptr;
    for (const char* key : {"data", "models", "result"}) {
        const json::Value* field = json::member(*decoded, key);
        if (field != nullptr && !field->is_null()) {
            array = field;
            break;
        }
    }
    if (array == nullptr || !array->is_array()) {
        result.error = ParseError::NoModelListData;
        return result;
    }
    std::vector<std::string> ids;
    for (const auto& item : *array) {
        std::optional<std::string> id;
        if (item.is_object()) {
            for (const char* key : {"id", "model_id", "name"}) {
                const json::Value* field = json::member(item, key);
                if (field != nullptr && field->is_string()) {
                    const std::string& text = field->get_ref<const std::string&>();
                    const std::string_view trimmed = unicode::trim(text);
                    if (!trimmed.empty()) {
                        id = std::string(trimmed);
                        break;
                    }
                }
            }
        } else if (item.is_string()) {
            const std::string& text = item.get_ref<const std::string&>();
            const std::string_view trimmed = unicode::trim(text);
            if (!trimmed.empty()) {
                id = std::string(trimmed);
            }
        }
        if (id.has_value() && std::find(ids.begin(), ids.end(), *id) == ids.end()) {
            ids.push_back(*id);
        }
    }
    if (ids.empty()) {
        result.error = ParseError::NoModels;
        return result;
    }
    std::stable_sort(ids.begin(), ids.end(), [](const std::string& left, const std::string& right) {
        return unicode::compare_utf16(left, right) < 0;
    });
    result.ok = true;
    result.models = std::move(ids);
    return result;
}

StatusResult describe_status(uint16_t status, std::string_view body) {
    std::string server_message;
    const auto decoded = json::parse(body);
    if (decoded.has_value() && decoded->is_object()) {
        std::optional<std::string_view> from_error;
        const json::Value* error_field = json::member(*decoded, "error");
        if (error_field != nullptr && error_field->is_object()) {
            from_error = json::as_str(json::member(*error_field, "message"));
        }
        if (from_error.has_value()) {
            server_message = std::string(unicode::trim(*from_error));
        } else {
            const auto text = json::as_str(json::member(*decoded, "message"));
            server_message = std::string(unicode::trim(text.value_or(std::string_view())));
        }
    }
    StatusResult result;
    switch (status) {
        case 401:
            result.kind = StatusKind::BadKey;
            break;
        case 403:
            result.kind = StatusKind::NoAccess;
            break;
        case 404:
            result.kind = StatusKind::ModelNotFound;
            break;
        case 429:
            result.kind = StatusKind::RateLimited;
            break;
        default:
            result.kind = status >= 500 ? StatusKind::Unavailable : StatusKind::RequestFailed;
            break;
    }
    if (!server_message.empty()) {
        result.detail = truncate_detail(server_message);
    }
    return result;
}

}  // namespace diting::agent
