#include "kernels/recognition/recognition.hpp"

#include <optional>
#include <string>
#include <string_view>
#include <unordered_set>

#include "common/unicode.hpp"

namespace diting::recognition {
namespace {

constexpr const char* kPlanJson = R"JSON({
  "container": "recognition_members",
  "configKey": "config_json",
  "savedAtKey": "saved_at_ms",
  "etagKey": "etag",
  "membersUrl": "https://raw.githubusercontent.com/haoze-evolluling/DITING/main/recognition_members.json",
  "avatarBaseUrl": "https://raw.githubusercontent.com/haoze-evolluling/DITING/main/avatars/",
  "maxConfigBytes": 262144,
  "maxAvatarBytes": 1048576,
  "refreshAttempts": 3,
  "refreshDelayBaseMs": 400,
  "avatarAttempts": 3,
  "avatarDelayBaseMs": 300
})JSON";

const json::Value& plan_value() {
    static const json::Value value = [] {
        auto parsed = json::parse(kPlanJson);
        return parsed.has_value() ? *parsed : json::Value::object();
    }();
    return value;
}

json::Value failure(std::string message) {
    json::Value answer = json::Value::object();
    answer["ok"] = false;
    answer["error"] = std::move(message);
    return answer;
}

bool parse_field(const json::Value* raw, const std::string& field, json::Value& out,
                 std::string& error) {
    if (raw == nullptr || !raw->is_array()) {
        error = "名单配置缺少 " + field + " 数组";
        return false;
    }
    json::Value members = json::Value::array();
    std::unordered_set<std::string> names;
    std::unordered_set<std::string> avatar_names;
    for (const auto& item : *raw) {
        if (!item.is_object()) {
            error = field + " 中存在非对象元素";
            return false;
        }
        const auto raw_name = json::as_str(json::member(item, "name"));
        if (!raw_name.has_value()) {
            error = field + " 中存在空的成员名称";
            return false;
        }
        const std::string_view trimmed_name = unicode::trim(*raw_name);
        if (trimmed_name.empty()) {
            error = field + " 中存在空的成员名称";
            return false;
        }
        const std::string name(trimmed_name);
        if (!names.insert(name).second) {
            error = field + " 中存在重复成员：" + name;
            return false;
        }
        std::optional<std::string> avatar;
        const json::Value* avatar_value = json::member(item, "avatarFileName");
        if (avatar_value == nullptr || avatar_value->is_null()) {
            avatar = std::nullopt;
        } else if (avatar_value->is_string()) {
            const std::string_view trimmed_avatar =
                unicode::trim(avatar_value->get_ref<const std::string&>());
            if (!trimmed_avatar.empty()) {
                const std::string value(trimmed_avatar);
                if (!is_avatar_file_name(value)) {
                    error = field + " 中 " + name + " 的头像文件名无效：" + value;
                    return false;
                }
                if (!avatar_names.insert(value).second) {
                    error = field + " 中存在重复头像文件：" + value;
                    return false;
                }
                avatar = value;
            }
        } else {
            error = field + " 中 " + name + " 的头像文件名类型错误";
            return false;
        }
        std::optional<std::string> frame;
        const json::Value* frame_value = json::member(item, "frame");
        if (frame_value == nullptr || frame_value->is_null()) {
            frame = std::nullopt;
        } else if (frame_value->is_string()) {
            const std::string_view trimmed_frame =
                unicode::trim(frame_value->get_ref<const std::string&>());
            if (!trimmed_frame.empty()) {
                const std::string value(trimmed_frame);
                if (value != "rainbow") {
                    error = field + " 中 " + name + " 的头像框无效：" + value;
                    return false;
                }
                frame = value;
            }
        } else {
            error = field + " 中 " + name + " 的头像框类型错误";
            return false;
        }
        int64_t count = 1;
        const json::Value* count_value = json::member(item, "count");
        if (count_value != nullptr && !count_value->is_null()) {
            const auto parsed_count = json::as_i64(*count_value);
            if (!parsed_count.has_value() || *parsed_count < 1 ||
                *parsed_count > kMaxSponsorCount) {
                error = field + " 中 " + name + " 的赞助次数无效";
                return false;
            }
            count = *parsed_count;
        }
        json::Value member = json::Value::object();
        member["name"] = name;
        member["avatarFileName"] = avatar.has_value() ? json::Value(*avatar)
                                                       : json::Value(nullptr);
        member["count"] = count;
        member["frame"] = frame.has_value() ? json::Value(*frame) : json::Value(nullptr);
        members.push_back(std::move(member));
    }
    out = std::move(members);
    return true;
}

}  // namespace

json::Value plan() {
    return plan_value();
}

bool is_avatar_file_name(std::string_view name) {
    constexpr std::string_view kSuffix = "_avatar.jpg";
    if (!name.ends_with(kSuffix)) {
        return false;
    }
    const std::string_view stem = name.substr(0, name.size() - kSuffix.size());
    if (stem.empty()) {
        return false;
    }
    for (const char ch : stem) {
        const bool lower = ch >= 'a' && ch <= 'z';
        const bool digit = ch >= '0' && ch <= '9';
        if (!lower && !digit && ch != '_') {
            return false;
        }
    }
    return true;
}

json::Value parse_members(std::string_view raw) {
    const auto decoded = json::parse(raw);
    if (!decoded.has_value()) {
        return failure("名单配置不是合法 JSON：" + json::error_message(raw));
    }
    if (!decoded->is_object()) {
        return failure("名单配置根节点必须是对象");
    }
    const auto version = json::as_i64(json::member(*decoded, "version"));
    if (!version.has_value()) {
        return failure("名单配置缺少版本号");
    }
    json::Value sponsors;
    std::string error;
    if (!parse_field(json::member(*decoded, "sponsors"), "sponsors", sponsors, error)) {
        return failure(std::move(error));
    }
    json::Value answer = json::Value::object();
    answer["ok"] = true;
    answer["version"] = *version;
    answer["sponsors"] = std::move(sponsors);
    return answer;
}

std::optional<json::Value> handle_operation(const json::Value& request) {
    const auto op = json::as_str(json::member(request, "op"));
    if (!op.has_value()) {
        return std::nullopt;
    }
    if (*op == "plan") {
        return plan();
    }
    if (*op == "parse") {
        const auto raw = json::as_str(json::member(request, "raw"));
        if (!raw.has_value()) {
            return std::nullopt;
        }
        return parse_members(*raw);
    }
    if (*op == "avatarAccepted") {
        const auto size = json::as_i64(json::member(request, "size"));
        if (!size.has_value()) {
            return std::nullopt;
        }
        const auto max = json::as_i64(json::member(plan(), "maxAvatarBytes"));
        if (!max.has_value()) {
            return std::nullopt;
        }
        json::Value answer = json::Value::object();
        answer["value"] = *size > 0 && *size <= *max;
        return answer;
    }
    return std::nullopt;
}

}  // namespace diting::recognition
