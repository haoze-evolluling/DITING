#pragma once

#include <optional>
#include <string>
#include <string_view>

#include "kernels/rule_core/models.hpp"

namespace diting::rule_core {

const char* rewrite_type_for(std::string_view address);

struct IpCandidate {
    enum class Kind { NotIp, Ignored, Rule };
    Kind kind = Kind::NotIp;
    ParsedIpRule rule;

    static IpCandidate not_ip();
    static IpCandidate ignored();
    static IpCandidate from_rule(ParsedIpRule rule);
};

IpCandidate parse_ip_rule(std::string_view value, std::string_view original, bool is_allow);

}  // namespace diting::rule_core
