#include "kernels/rule_store/identity.hpp"

#include "common/ip_address.hpp"
#include "kernels/rule_store/probe.hpp"

namespace diting::rule_store {
namespace {

std::string scope_clause(std::string_view column) {
    std::string out(column);
    return "(" + out + " = ? OR " + out + " LIKE ? OR " + out + " LIKE ? OR " + out +
           " LIKE ?)";
}

std::vector<json::Value> scope_args(std::string_view package) {
    const std::string value(package);
    return {json::Value(value), json::Value(value + "|%"),
            json::Value("%|" + value + "|%"), json::Value("%|" + value)};
}

std::optional<std::string> non_empty(std::optional<std::string> value) {
    if (!value.has_value() || value->empty()) {
        return std::nullopt;
    }
    return value;
}

json::Value optional_string(const std::optional<std::string>& value) {
    if (!value.has_value()) {
        return nullptr;
    }
    return *value;
}

json::Value rewrite_row(const json::Value& rule, TargetType target_type, int64_t now) {
    const std::string pattern = text(rule, "pattern").value_or(std::string());
    const std::string raw_line = text(rule, "rawLine").value_or(pattern);
    json::Value row = json::Value::object();
    row["pattern"] = pattern;
    row["targetType"] = std::string(target_type_name(target_type));
    row["targetValue"] = optional_string(text(rule, "target"));
    row["rawLine"] = raw_line;
    row["addedAt"] = now;
    row["enabled"] = 1;
    return row;
}

json::Value domain_row(const json::Value& rule, std::string_view pattern, int64_t now,
                       std::optional<std::string_view> package, Flavor flavor) {
    std::string raw_line;
    if (flavor == Flavor::FullBlock) {
        raw_line = "*$app=";
        if (package.has_value()) {
            raw_line.append(*package);
        }
    } else if (flavor == Flavor::Scoped) {
        raw_line = std::string(pattern);
    } else {
        raw_line = text(rule, "rawLine").value_or(std::string(pattern));
    }
    const auto pattern_text = std::string(pattern);
    json::Value row = json::Value::object();
    row["pattern"] = pattern_text;
    row["rawLine"] = raw_line;
    row["addedAt"] = now;
    row["enabled"] = 1;
    row["groupName"] = optional_string(text(rule, "group"));
    row["important"] = flag(rule, "important").value_or(false) ? 1 : 0;
    if (package.has_value()) {
        row["appScope"] = std::string(*package);
    } else {
        row["appScope"] = optional_string(text(rule, "appScope"));
    }
    row["appInverted"] = flag(rule, "appInverted").value_or(false) ? 1 : 0;
    row["isWildcard"] = pattern.find('*') != std::string_view::npos ? 1 : 0;
    row["denyallow"] = optional_string(non_empty(text(rule, "denyallow")));
    row["isRegex"] = flag(rule, "isRegex").value_or(false) ? 1 : 0;
    row["dnsType"] = optional_string(text(rule, "dnsType"));
    return row;
}

}  // namespace

std::string_view target_type_name(TargetType type) {
    switch (type) {
        case TargetType::Ipv4:
            return "IPv4";
        case TargetType::Ipv6:
            return "IPv6";
        case TargetType::Cname:
            return "CNAME";
    }
    return "CNAME";
}

TargetType rewrite_target_type(const std::optional<std::string>& target) {
    if (!target.has_value() || target->empty()) {
        return TargetType::Cname;
    }
    const auto parsed = ip::parse(*target);
    if (!parsed.has_value()) {
        return TargetType::Cname;
    }
    if (std::holds_alternative<ip::V4>(*parsed)) {
        return TargetType::Ipv4;
    }
    return TargetType::Ipv6;
}

std::pair<std::string_view, std::string_view> tables(std::string_view kind) {
    if (kind == "allow") {
        return {"allow_rule", "allow_rule_source"};
    }
    if (kind == "rewrite") {
        return {"rewrite_rule", "rewrite_rule_source"};
    }
    if (kind == "ip") {
        return {"ip_rule", "ip_rule_source"};
    }
    return {"block_rule", "block_rule_source"};
}

Predicate predicate(std::string_view name, std::string_view package) {
    const std::string scope = scope_clause("appScope");
    auto scope_values = scope_args(package);
    if (name == "loadForApp") {
        Predicate result;
        result.args = std::move(scope_values);
        result.args.emplace_back("*");
        result.where = scope + " AND appInverted = 0 AND pattern <> ?";
        return result;
    }
    if (name == "fullBlock") {
        Predicate result;
        result.args.emplace_back("*");
        result.args.insert(result.args.end(), scope_values.begin(), scope_values.end());
        result.where = "pattern = ? AND appInverted = 0 AND " + scope;
        return result;
    }
    if (name == "fullBlockEnabled") {
        Predicate result;
        result.args.emplace_back("*");
        result.args.insert(result.args.end(), scope_values.begin(), scope_values.end());
        result.where = "pattern = ? AND appInverted = 0 AND enabled = 1 AND " + scope;
        return result;
    }
    return Predicate{scope, std::move(scope_values)};
}

std::string domain_identity_sql(std::string_view left, std::string_view right) {
    struct Column {
        std::string_view name;
        bool nullable;
    };
    static constexpr Column kColumns[] = {
        {"pattern", false}, {"important", false}, {"appScope", true}, {"appInverted", false},
        {"denyallow", true}, {"dnsType", true},    {"isRegex", false},
    };
    std::string out;
    for (const auto& column : kColumns) {
        if (!out.empty()) {
            out += " AND ";
        }
        out.append(left);
        out.push_back('.');
        out.append(column.name);
        out += column.nullable ? " IS " : " = ";
        out.append(right);
        out.push_back('.');
        out.append(column.name);
    }
    return out;
}

Flavor parse_flavor(std::string_view value) {
    if (value == "scoped") {
        return Flavor::Scoped;
    }
    if (value == "fullBlock") {
        return Flavor::FullBlock;
    }
    return Flavor::Global;
}

IdentityResult identity(std::string_view kind, Flavor flavor, const json::Value& rule,
                        std::optional<std::string_view> package, int64_t now) {
    const auto [table, source_table] = tables(kind);
    if (kind == "rewrite") {
        const auto target = text(rule, "target");
        const TargetType target_type = rewrite_target_type(target);
        IdentityResult result;
        result.table = table;
        result.source_table = source_table;
        result.target_type = target_type;
        result.where = "pattern = ? AND targetType = ? AND targetValue = ?";
        const auto pattern = text(rule, "pattern");
        result.args.emplace_back(pattern.has_value() ? json::Value(*pattern) : json::Value(nullptr));
        result.args.emplace_back(std::string(target_type_name(target_type)));
        result.args.emplace_back(target.has_value() ? json::Value(*target) : json::Value(nullptr));
        result.row = rewrite_row(rule, target_type, now);
        return result;
    }

    const std::string pattern = text(rule, "pattern").value_or(std::string());
    const bool important = flag(rule, "important").value_or(false);
    const auto app_scope = text(rule, "appScope");
    const bool app_inverted = flag(rule, "appInverted").value_or(false);

    std::vector<std::string> where_parts;
    std::vector<json::Value> args;
    where_parts.emplace_back("pattern = ?");
    where_parts.emplace_back("important = ?");
    args.emplace_back(pattern);
    args.emplace_back(important ? 1 : 0);
    if (flavor == Flavor::FullBlock) {
        const auto built =
            predicate("fullBlock", package.has_value() ? *package : std::string_view());
        IdentityResult result;
        result.table = table;
        result.source_table = source_table;
        result.target_type = TargetType::Cname;
        result.where = built.where;
        result.args = built.args;
        result.row = domain_row(rule, pattern, now, package, flavor);
        return result;
    }
    std::optional<std::string_view> scope;
    if (package.has_value()) {
        scope = package;
    } else if (app_scope.has_value()) {
        scope = *app_scope;
    }
    if (scope.has_value()) {
        where_parts.emplace_back("appScope = ?");
        args.emplace_back(std::string(*scope));
    } else {
        where_parts.emplace_back("appScope IS NULL");
    }
    if (flavor == Flavor::Global) {
        where_parts.emplace_back("appInverted = ?");
        args.emplace_back(app_inverted ? 1 : 0);
        if (const auto denyallow = non_empty(text(rule, "denyallow")); denyallow.has_value()) {
            where_parts.emplace_back("denyallow = ?");
            args.emplace_back(*denyallow);
        } else {
            where_parts.emplace_back("denyallow IS NULL");
        }
        if (const auto dns_type = text(rule, "dnsType"); dns_type.has_value()) {
            where_parts.emplace_back("dnsType = ?");
            args.emplace_back(*dns_type);
        } else {
            where_parts.emplace_back("dnsType IS NULL");
        }
        where_parts.emplace_back("isRegex = ?");
        args.emplace_back(flag(rule, "isRegex").value_or(false) ? 1 : 0);
    } else if (flavor != Flavor::FullBlock) {
        where_parts.emplace_back("appInverted = 0");
    }
    std::string where;
    for (const auto& part : where_parts) {
        if (!where.empty()) {
            where += " AND ";
        }
        where += part;
    }
    IdentityResult result;
    result.table = table;
    result.source_table = source_table;
    result.target_type = TargetType::Cname;
    result.where = std::move(where);
    result.args = std::move(args);
    result.row = domain_row(rule, pattern, now, package, flavor);
    return result;
}

}  // namespace diting::rule_store
