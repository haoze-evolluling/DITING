#include "kernels/outbound_proxy/outbound_proxy.hpp"

#include <algorithm>
#include <cstddef>
#include <cstdint>
#include <limits>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "common/unicode.hpp"

namespace diting::outbound_proxy {
namespace {

char32_t go_lower_char(char32_t cp) {
    if (cp == 0x0130) {
        return U'i';
    }
    std::string single;
    unicode::append_utf8(single, cp);
    const std::string lowered = unicode::to_lower(single);
    size_t pos = 0;
    char32_t first = cp;
    if (!lowered.empty()) {
        unicode::decode_next(lowered, pos, first);
    }
    return first;
}

std::string go_lower(std::string_view text) {
    bool ascii = true;
    bool has_upper = false;
    for (const char ch : text) {
        const uint8_t byte = static_cast<uint8_t>(ch);
        if (byte >= 0x80) {
            ascii = false;
            break;
        }
        if (byte >= 'A' && byte <= 'Z') {
            has_upper = true;
        }
    }
    if (ascii) {
        return has_upper ? unicode::ascii_lower(text) : std::string(text);
    }
    std::string out;
    out.reserve(text.size());
    size_t pos = 0;
    while (pos < text.size()) {
        char32_t cp = 0;
        unicode::decode_next(text, pos, cp);
        unicode::append_utf8(out, go_lower_char(cp));
    }
    return out;
}

std::string escape_json_text(std::string_view value) {
    std::string out;
    out.reserve(value.size());
    for (const char ch : value) {
        if (ch == '\\') {
            out.append("\\\\");
        } else if (ch == '"') {
            out.append("\\\"");
        } else {
            out.push_back(ch);
        }
    }
    return out;
}

std::string text_like(const json::Value& value) {
    if (value.is_string()) {
        return value.get_ref<const std::string&>();
    }
    if (value.is_null()) {
        return {};
    }
    return json::dump(value);
}

std::optional<int64_t> parse_i64(std::string_view text) {
    if (text.empty()) {
        return std::nullopt;
    }
    size_t index = 0;
    bool negative = false;
    if (text[0] == '+' || text[0] == '-') {
        negative = text[0] == '-';
        index = 1;
        if (index == text.size()) {
            return std::nullopt;
        }
    }
    const uint64_t limit =
        negative ? (uint64_t{1} << 63) : static_cast<uint64_t>(std::numeric_limits<int64_t>::max());
    uint64_t value = 0;
    for (; index < text.size(); ++index) {
        const char ch = text[index];
        if (ch < '0' || ch > '9') {
            return std::nullopt;
        }
        const uint64_t digit = static_cast<uint64_t>(ch - '0');
        if (value > (limit - digit) / 10) {
            return std::nullopt;
        }
        value = value * 10 + digit;
    }
    if (negative) {
        if (value == (uint64_t{1} << 63)) {
            return std::numeric_limits<int64_t>::min();
        }
        return -static_cast<int64_t>(value);
    }
    return static_cast<int64_t>(value);
}

std::optional<AppConfig> config_of(const json::Value& request) {
    const auto* config = json::member(request, "config");
    if (config == nullptr) {
        return std::nullopt;
    }
    return AppConfig::from_value(*config);
}

std::optional<std::vector<std::string>> installed_packages_of(const json::Value& request) {
    const auto* installed = json::member(request, "installedPackages");
    if (installed == nullptr || !installed->is_array()) {
        return std::nullopt;
    }
    std::vector<std::string> packages;
    for (const auto& item : *installed) {
        if (const auto text = json::as_str(&item); text.has_value()) {
            packages.emplace_back(*text);
        }
    }
    return packages;
}

}  // namespace

std::string_view protocol_or_default(std::string_view value) {
    const std::string lowered = go_lower(unicode::trim(value));
    if (lowered == "socks5") {
        return "socks5";
    }
    if (lowered == "http") {
        return "http";
    }
    return "socks5";
}

std::string_view scope_or_default(std::string_view value) {
    const std::string lowered = go_lower(unicode::trim(value));
    return lowered == "apps" ? "apps" : "all";
}

std::optional<AppConfig> AppConfig::from_value(const json::Value& value) {
    if (!value.is_object()) {
        return std::nullopt;
    }
    const auto text = [&value](std::string_view key, std::string fallback) {
        const auto str = json::as_str(json::member(value, key));
        return str.has_value() ? std::string(*str) : fallback;
    };
    AppConfig config;
    config.enabled = json::as_bool(json::member(value, "enabled")).value_or(false);
    config.protocol = text("protocol", "socks5");
    config.host = text("host", "127.0.0.1");
    config.port = json::as_i64(json::member(value, "port")).value_or(7890);
    config.username = text("username", "");
    config.password = text("password", "");
    config.proxy_app_package = text("proxyAppPackage", "");
    config.scope = text("scope", "all");
    const auto* targets = json::member(value, "targetPackages");
    if (targets != nullptr && targets->is_array()) {
        for (const auto& item : *targets) {
            if (const auto package = json::as_str(&item); package.has_value()) {
                config.target_packages.emplace_back(*package);
            }
        }
    }
    return config;
}

std::vector<std::string> AppConfig::effective_targets() const {
    std::vector<std::string> targets;
    for (const auto& package : target_packages) {
        if (package.empty() || package == proxy_app_package ||
            std::find(targets.begin(), targets.end(), package) != targets.end()) {
            continue;
        }
        targets.push_back(package);
    }
    std::sort(targets.begin(), targets.end());
    return targets;
}

std::optional<std::string_view> AppConfig::validation_error(
    std::optional<std::string_view> self_package,
    const std::optional<std::vector<std::string>>& installed_packages) const {
    if (!normalize_host(host).has_value()) {
        return "host";
    }
    if (port < 1 || port > 65535) {
        return "port";
    }
    if (unicode::trim(proxy_app_package).empty()) {
        return "proxyAppRequired";
    }
    if (self_package.has_value() && *self_package == proxy_app_package) {
        return "proxyAppSelf";
    }
    if (installed_packages.has_value()) {
        const bool found =
            std::find(installed_packages->begin(), installed_packages->end(), proxy_app_package) !=
            installed_packages->end();
        if (!found) {
            return "proxyAppMissing";
        }
    }
    if (username.size() > 255 || password.size() > 255) {
        return "credentials";
    }
    if (scope_or_default(scope) == "apps" && effective_targets().empty()) {
        return "targets";
    }
    return std::nullopt;
}

std::string AppConfig::engine_json() const {
    const std::string_view protocol = protocol_or_default(this->protocol);
    std::string out;
    out.reserve(160);
    out.append("{\"enabled\":");
    out.append(enabled ? "true" : "false");
    out.append(",\"protocol\":\"");
    out.append(protocol);
    out.append("\",\"host\":\"");
    out.append(escape_json_text(host));
    out.append("\",\"port\":");
    out.append(std::to_string(port));
    out.append(",\"username\":\"");
    out.append(escape_json_text(username));
    out.append("\",\"password\":\"");
    out.append(escape_json_text(password));
    out.push_back('"');
    if (scope_or_default(scope) == "apps") {
        out.append(",\"scope\":\"apps\",\"packages\":[");
        const auto targets = effective_targets();
        for (size_t index = 0; index < targets.size(); ++index) {
            if (index > 0) {
                out.push_back(',');
            }
            out.push_back('"');
            out.append(escape_json_text(targets[index]));
            out.push_back('"');
        }
        out.push_back(']');
    }
    out.push_back('}');
    return out;
}

std::string filter_targets(std::string_view text) {
    std::vector<std::string_view> targets;
    size_t start = 0;
    while (true) {
        const size_t newline = text.find('\n', start);
        const std::string_view line =
            newline == std::string_view::npos ? text.substr(start)
                                              : text.substr(start, newline - start);
        if (!unicode::trim(line).empty() &&
            std::find(targets.begin(), targets.end(), line) == targets.end()) {
            targets.push_back(line);
        }
        if (newline == std::string_view::npos) {
            break;
        }
        start = newline + 1;
    }
    std::string out;
    for (size_t index = 0; index < targets.size(); ++index) {
        if (index > 0) {
            out.push_back('\n');
        }
        out.append(targets[index]);
    }
    return out;
}

std::optional<std::string> packages_of(std::string_view proxy_json) {
    const auto parsed = json::parse(proxy_json);
    if (!parsed.has_value() || !parsed->is_object()) {
        return std::nullopt;
    }
    const auto* packages = json::member(*parsed, "packages");
    if (packages == nullptr || !packages->is_array()) {
        return std::nullopt;
    }
    std::string out;
    for (size_t index = 0; index < packages->size(); ++index) {
        if (index > 0) {
            out.push_back('\n');
        }
        out.append(text_like((*packages)[index]));
    }
    return out;
}

std::optional<std::string> apply_uids(std::string_view proxy_json, std::string_view uids_csv) {
    auto parsed = json::parse(proxy_json);
    if (!parsed.has_value() || !parsed->is_object()) {
        return std::nullopt;
    }
    const auto* packages = json::member(*parsed, "packages");
    if (packages == nullptr || !packages->is_array()) {
        return std::nullopt;
    }
    parsed->erase("packages");
    std::vector<int64_t> uids;
    size_t start = 0;
    while (true) {
        const size_t comma = uids_csv.find(',', start);
        const std::string_view part =
            comma == std::string_view::npos ? uids_csv.substr(start)
                                            : uids_csv.substr(start, comma - start);
        const auto uid = parse_i64(unicode::trim(part));
        if (uid.has_value() && *uid > 0 &&
            std::find(uids.begin(), uids.end(), *uid) == uids.end()) {
            uids.push_back(*uid);
        }
        if (comma == std::string_view::npos) {
            break;
        }
        start = comma + 1;
    }
    json::Value array = json::Value::array();
    for (const int64_t uid : uids) {
        array.push_back(uid);
    }
    (*parsed)["uids"] = std::move(array);
    return json::dump(*parsed);
}

std::optional<json::Value> handle_operation(const json::Value& request) {
    const auto op = json::as_str(json::member(request, "op"));
    if (!op.has_value()) {
        return std::nullopt;
    }
    if (*op == "validate") {
        const auto config = config_of(request);
        if (!config.has_value()) {
            return std::nullopt;
        }
        const auto self_package = json::as_str(json::member(request, "selfPackage"));
        const auto installed = installed_packages_of(request);
        const auto error = config->validation_error(self_package, installed);
        json::Value answer = json::Value::object();
        answer["code"] = error.has_value() ? json::Value(std::string(*error))
                                           : json::Value(nullptr);
        return answer;
    }
    if (*op == "engineJson") {
        const auto config = config_of(request);
        if (!config.has_value()) {
            return std::nullopt;
        }
        json::Value answer = json::Value::object();
        answer["json"] = config->engine_json();
        return answer;
    }
    if (*op == "effectiveTargets") {
        const auto config = config_of(request);
        if (!config.has_value()) {
            return std::nullopt;
        }
        json::Value values = json::Value::array();
        for (auto& target : config->effective_targets()) {
            values.push_back(std::move(target));
        }
        json::Value answer = json::Value::object();
        answer["values"] = std::move(values);
        return answer;
    }
    if (*op == "normalizeProtocol") {
        const auto value = json::as_str(json::member(request, "value")).value_or("");
        json::Value answer = json::Value::object();
        answer["value"] = std::string(protocol_or_default(value));
        return answer;
    }
    if (*op == "normalizeScope") {
        const auto value = json::as_str(json::member(request, "value")).value_or("");
        json::Value answer = json::Value::object();
        answer["value"] = std::string(scope_or_default(value));
        return answer;
    }
    return std::nullopt;
}

}  // namespace diting::outbound_proxy
