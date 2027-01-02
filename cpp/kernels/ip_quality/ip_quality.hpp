#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

#include "common/json.hpp"

namespace diting::ip_quality {

enum class Source {
    IpApi,
    IpWhoIs,
    IpInfo,
};

bool is_ip_like(std::string_view value);
std::optional<std::string> parse_probe(std::string_view body);
std::optional<Source> parse_source(std::string_view value);
std::string classify(std::string_view text);
std::string asn_of(std::string_view text);
std::string org_name_of(std::string_view text);
json::Value source_result(Source source, int64_t http_status, std::string_view body);
json::Value summarize(std::string_view ip, const json::Value& sources);
std::optional<json::Value> handle_operation(const json::Value& request);

}  // namespace diting::ip_quality
