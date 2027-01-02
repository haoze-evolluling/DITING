#include "kernels/ip_quality/ip_quality.hpp"

#include <cstdint>
#include <initializer_list>
#include <map>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "common/unicode.hpp"

namespace diting::ip_quality {
namespace {

bool is_ascii_digit(char ch) {
    return ch >= '0' && ch <= '9';
}

bool is_ascii_hex_digit(char ch) {
    return (ch >= '0' && ch <= '9') || (ch >= 'a' && ch <= 'f') ||
           (ch >= 'A' && ch <= 'F');
}

std::string text_like(const json::Value* value) {
    if (value == nullptr || value->is_null()) {
        return {};
    }
    if (value->is_string()) {
        return value->get<std::string>();
    }
    return json::dump(*value);
}

std::string text_member(const json::Value& object, std::string_view key) {
    const auto text = json::as_str(json::member(object, key));
    return text.has_value() ? std::string(*text) : std::string();
}

std::string first_present(const json::Value& object,
                          std::initializer_list<std::string_view> keys) {
    for (const auto key : keys) {
        const json::Value* value = json::member(object, key);
        if (value != nullptr && !value->is_null()) {
            return text_like(value);
        }
    }
    return {};
}

json::Value make_row(std::string_view status, const std::optional<std::string>& ip_type,
                     const std::optional<std::string>& organization,
                     const std::optional<std::string>& asn,
                     const std::optional<std::string>& detail) {
    json::Value row = json::Value::object();
    row["status"] = std::string(status);
    row["ipType"] = ip_type.has_value() ? json::Value(*ip_type) : json::Value(nullptr);
    row["organization"] =
        organization.has_value() ? json::Value(*organization) : json::Value(nullptr);
    row["asn"] = asn.has_value() ? json::Value(*asn) : json::Value(nullptr);
    row["detail"] = detail.has_value() ? json::Value(*detail) : json::Value(nullptr);
    return row;
}

json::Value failure(const std::optional<std::string>& detail) {
    return make_row("failed", std::nullopt, std::nullopt, std::nullopt, detail);
}

json::Value invalid_json() {
    return failure(std::string("invalidJson"));
}

std::string message_detail(const json::Value& object) {
    return text_like(json::member(object, "message"));
}

std::optional<json::Value> decode_object(std::string_view body, json::Value& error) {
    const auto parsed = json::parse(body);
    if (!parsed.has_value()) {
        error = invalid_json();
        return std::nullopt;
    }
    if (!parsed->is_object()) {
        error = failure(std::nullopt);
        return std::nullopt;
    }
    return parsed;
}

json::Value ip_api(std::string_view body) {
    json::Value error;
    const auto object = decode_object(body, error);
    if (!object.has_value()) {
        return error;
    }
    const auto status = json::as_str(json::member(*object, "status"));
    if (!status.has_value() || *status != "success") {
        return failure(message_detail(*object));
    }
    const std::string as_text = text_like(json::member(*object, "as"));
    const std::string isp = text_like(json::member(*object, "isp"));
    const std::string org = text_like(json::member(*object, "org"));
    return make_row("hit", classify(as_text + " " + isp + " " + org),
                    first_present(*object, {"isp", "org"}), asn_of(as_text), std::nullopt);
}

json::Value ip_who_is(std::string_view body) {
    json::Value error;
    const auto object = decode_object(body, error);
    if (!object.has_value()) {
        return error;
    }
    const auto success = json::as_bool(json::member(*object, "success"));
    if (success.has_value() && *success == false) {
        return failure(message_detail(*object));
    }
    const json::Value* connection = json::member(*object, "connection");
    if (connection != nullptr && !connection->is_object()) {
        connection = nullptr;
    }
    const auto field = [&](const char* name) -> std::string {
        return connection != nullptr ? text_like(json::member(*connection, name))
                                     : std::string();
    };
    const std::string isp = field("isp");
    const std::string org = field("org");
    const std::string domain = field("domain");
    const std::string asn_text = field("asn");
    const std::string organization =
        connection != nullptr ? first_present(*connection, {"isp", "org"}) : std::string();
    const std::string asn = asn_text.empty() ? std::string() : "AS" + asn_text;
    return make_row("hit", classify(isp + " " + org + " " + domain), organization, asn,
                    std::nullopt);
}

json::Value ip_info(std::string_view body) {
    json::Value error;
    const auto object = decode_object(body, error);
    if (!object.has_value()) {
        return error;
    }
    const json::Value* error_value = json::member(*object, "error");
    if (error_value != nullptr && !error_value->is_null()) {
        if (error_value->is_object()) {
            return make_row("rateLimited", std::nullopt, std::nullopt, std::nullopt,
                            message_detail(*error_value));
        }
        return make_row("rateLimited", std::nullopt, std::nullopt, std::nullopt,
                        std::nullopt);
    }
    const std::string org = text_like(json::member(*object, "org"));
    return make_row("hit", classify(org), org_name_of(org), asn_of(org), std::nullopt);
}

int32_t severity(const std::string& ip_type) {
    if (ip_type == "hosting") {
        return 3;
    }
    if (ip_type == "business") {
        return 2;
    }
    if (ip_type == "mobile") {
        return 1;
    }
    return 0;
}

}  // namespace

bool is_ip_like(std::string_view value) {
    if (value.empty() || value.size() > 45) {
        return false;
    }
    for (const char ch : value) {
        if (!is_ascii_hex_digit(ch) && ch != '.' && ch != ':') {
            return false;
        }
    }
    return true;
}

std::optional<std::string> parse_probe(std::string_view body) {
    const std::string_view raw = unicode::trim(body);
    if (!raw.empty() && raw.front() == '{') {
        const auto decoded = json::parse(raw);
        if (!decoded.has_value() || !decoded->is_object()) {
            return std::nullopt;
        }
        const auto ip = json::as_str(json::member(*decoded, "ip"));
        if (!ip.has_value()) {
            return std::nullopt;
        }
        const std::string_view trimmed_ip = unicode::trim(*ip);
        if (!is_ip_like(trimmed_ip)) {
            return std::nullopt;
        }
        return std::string(trimmed_ip);
    }
    if (!is_ip_like(raw)) {
        return std::nullopt;
    }
    return std::string(raw);
}

std::optional<Source> parse_source(std::string_view value) {
    if (value == "ipApi") {
        return Source::IpApi;
    }
    if (value == "ipWhoIs") {
        return Source::IpWhoIs;
    }
    if (value == "ipInfo") {
        return Source::IpInfo;
    }
    return std::nullopt;
}

std::string classify(std::string_view text) {
    const std::string lower = unicode::to_lower(text);
    static constexpr std::string_view kMobile[] = {
        "mobile", "wireless", "cellular", "china mobile", "中国移动",
        "china unicom", "中国联通", "china telecom", "中国电信", "4g", "5g"};
    static constexpr std::string_view kDatacenter[] = {
        "hosting", "datacenter", "data center", "cloud", "server", "vps",
        "amazon", "aws", "google", "microsoft", "azure", "digitalocean",
        "linode", "vultr", "ovh", "hetzner", "cloudflare", "alibaba",
        "tencent", "leaseweb", "contabo", "oracle"};
    for (const auto keyword : kMobile) {
        if (lower.find(keyword) != std::string::npos) {
            return "mobile";
        }
    }
    for (const auto keyword : kDatacenter) {
        if (lower.find(keyword) != std::string::npos) {
            return "hosting";
        }
    }
    return "business";
}

std::string asn_of(std::string_view text) {
    for (size_t index = 0; index + 1 < text.size(); ++index) {
        if (text[index] == 'A' && text[index + 1] == 'S') {
            size_t end = index + 2;
            while (end < text.size() && is_ascii_digit(text[end])) {
                ++end;
            }
            if (end > index + 2) {
                return std::string(text.substr(index, end - index));
            }
        }
    }
    return {};
}

std::string org_name_of(std::string_view text) {
    std::string_view rest = text;
    if (text.size() >= 3 && text[0] == 'A' && text[1] == 'S') {
        size_t end = 2;
        while (end < text.size() && is_ascii_digit(text[end])) {
            ++end;
        }
        if (end > 2) {
            rest = text.substr(end);
        }
    }
    return std::string(unicode::trim(rest));
}

json::Value source_result(Source source, int64_t http_status, std::string_view body) {
    if (http_status == 429) {
        return make_row("rateLimited", std::nullopt, std::nullopt, std::nullopt,
                        std::nullopt);
    }
    if (http_status != 200) {
        return failure(std::string("HTTP ") + std::to_string(http_status));
    }
    switch (source) {
        case Source::IpApi:
            return ip_api(body);
        case Source::IpWhoIs:
            return ip_who_is(body);
        case Source::IpInfo:
            return ip_info(body);
    }
    return failure(std::nullopt);
}

json::Value summarize(std::string_view ip, const json::Value& sources) {
    std::map<std::string, int32_t> counts;
    for (const auto& source : sources) {
        if (text_member(source, "status") != "hit") {
            continue;
        }
        const auto ip_type = json::as_str(json::member(source, "ipType"));
        if (!ip_type.has_value() || ip_type->empty()) {
            continue;
        }
        counts[std::string(*ip_type)] += 1;
    }
    std::string ip_type = "business";
    std::pair<int32_t, int32_t> best{-1, -1};
    for (const auto& [candidate, count] : counts) {
        const std::pair<int32_t, int32_t> key{count, severity(candidate)};
        if (key > best) {
            best = key;
            ip_type = candidate;
        }
    }
    const char* level = "normal";
    if (ip_type == "hosting") {
        level = "risky";
    } else if (ip_type == "mobile") {
        level = "good";
    }
    std::string organization;
    for (const auto& source : sources) {
        if (text_member(source, "status") != "hit") {
            continue;
        }
        const auto value = json::as_str(json::member(source, "organization"));
        if (value.has_value() && !value->empty()) {
            organization = std::string(*value);
            break;
        }
    }
    std::string asn;
    for (const auto& source : sources) {
        if (text_member(source, "status") != "hit") {
            continue;
        }
        const auto value = json::as_str(json::member(source, "asn"));
        if (value.has_value() && !value->empty()) {
            asn = std::string(*value);
            break;
        }
    }
    json::Value report = json::Value::object();
    report["ip"] = std::string(ip);
    report["ipType"] = ip_type;
    report["level"] = level;
    report["organization"] = organization;
    report["asn"] = asn;
    return report;
}

std::optional<json::Value> handle_operation(const json::Value& request) {
    const auto op = json::as_str(json::member(request, "op"));
    if (!op.has_value()) {
        return std::nullopt;
    }
    if (*op == "parseProbe") {
        const auto body = json::as_str(json::member(request, "body"));
        if (!body.has_value()) {
            return std::nullopt;
        }
        const auto parsed = parse_probe(*body);
        json::Value answer = json::Value::object();
        answer["ip"] = parsed.has_value() ? json::Value(*parsed) : json::Value(nullptr);
        return answer;
    }
    if (*op == "sourceResult") {
        const auto source_text = json::as_str(json::member(request, "source"));
        if (!source_text.has_value()) {
            return std::nullopt;
        }
        const auto source = parse_source(*source_text);
        if (!source.has_value()) {
            return std::nullopt;
        }
        const auto status = json::as_i64(json::member(request, "status"));
        if (!status.has_value()) {
            return std::nullopt;
        }
        const auto body = json::as_str(json::member(request, "body"));
        if (!body.has_value()) {
            return std::nullopt;
        }
        return source_result(*source, *status, *body);
    }
    if (*op == "summarize") {
        const auto ip = json::as_str(json::member(request, "ip"));
        if (!ip.has_value()) {
            return std::nullopt;
        }
        const json::Value* sources = json::member(request, "sources");
        if (sources == nullptr || !sources->is_array()) {
            return std::nullopt;
        }
        return summarize(*ip, *sources);
    }
    return std::nullopt;
}

}  // namespace diting::ip_quality
