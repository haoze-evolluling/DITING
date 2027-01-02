#include "kernels/rule_core/snapshot.hpp"

#include <algorithm>
#include <cstdint>
#include <filesystem>
#include <fstream>
#include <map>
#include <set>
#include <string_view>
#include <unordered_map>
#include <unordered_set>

#include "common/json.hpp"
#include "common/unicode.hpp"

namespace diting::rule_core {
namespace {

struct OrderedSet {
    std::vector<std::string_view> items;
    std::unordered_set<std::string_view> seen;

    void insert(std::string_view value) {
        if (seen.insert(value).second) {
            items.push_back(value);
        }
    }
    void extend(const std::vector<std::string_view>& values) {
        for (const auto value : values) {
            insert(value);
        }
    }
    bool is_empty() const {
        return items.empty();
    }
};

struct Bucket {
    OrderedSet exact;
    OrderedSet important_exact;
    std::vector<std::string_view> wildcards;
    std::vector<std::string_view> important_wildcards;
};

struct Buckets {
    std::vector<std::string> order;
    std::unordered_map<std::string, size_t> index;
    std::vector<Bucket> entries;

    Bucket& entry(const std::string& package) {
        const auto found = index.find(package);
        if (found != index.end()) {
            return entries[found->second];
        }
        const size_t position = entries.size();
        index.emplace(package, position);
        order.push_back(package);
        entries.emplace_back();
        return entries[position];
    }

    const Bucket* get(const std::string& package) const {
        const auto found = index.find(package);
        if (found == index.end()) {
            return nullptr;
        }
        return &entries[found->second];
    }
};

struct Inverted {
    std::string_view pattern;
    std::string_view source;
    bool important = false;
    std::vector<std::string> excluded;
};

struct Special {
    std::string_view pattern;
    std::string_view source;
    bool important = false;
    std::optional<std::string_view> app_scope;
    bool app_inverted = false;
    bool is_wildcard = false;
    std::optional<std::string_view> denyallow;
    bool is_regex = false;
    std::optional<std::string_view> dns_type;
};

struct Part {
    OrderedSet exact;
    OrderedSet important_exact;
    std::vector<std::string_view> wildcards;
    std::vector<std::string_view> important_wildcards;
    Buckets app_buckets;
    std::vector<Inverted> inverted;
    std::vector<Special> special;
};

struct Loaded {
    Part custom;
    Part subscription;
};

struct ExportedAppBlock {
    std::string package;
    std::vector<std::string_view> block;
    std::vector<std::string_view> important;
};

struct BlockExport {
    OrderedSet global_block;
    OrderedSet global_important;
    std::vector<ExportedAppBlock> app_rules;
    std::vector<Inverted> inverted;
    std::vector<Special> special;
};

struct AllowExport {
    OrderedSet global_allow;
    std::vector<std::pair<std::string, std::vector<std::string_view>>> app_rules;
    std::vector<Inverted> inverted;
    std::vector<Special> special;
};

struct AppRulesJson {
    std::vector<std::string_view> allow;
    std::vector<std::string_view> block;
    std::vector<std::string_view> important;
};

bool present(const std::optional<std::string>& value) {
    return value.has_value() && !value->empty();
}

std::optional<std::string_view> view_of(const std::optional<std::string>& value) {
    if (!value.has_value()) {
        return std::nullopt;
    }
    return std::string_view(*value);
}

std::vector<std::string> app_scope_packages(std::string_view scope) {
    std::vector<std::string> packages;
    size_t start = 0;
    while (true) {
        const size_t at = scope.find('|', start);
        const std::string_view part =
            at == std::string_view::npos ? scope.substr(start) : scope.substr(start, at - start);
        const std::string_view trimmed = unicode::trim(part);
        std::string lowered = unicode::to_lower(trimmed);
        if (!lowered.empty()) {
            packages.push_back(std::move(lowered));
        }
        if (at == std::string_view::npos) {
            break;
        }
        start = at + 1;
    }
    return packages;
}

std::vector<std::string> excluded_apps(const std::vector<std::string>& packages) {
    std::unordered_set<std::string_view> seen;
    std::vector<std::string> out;
    for (const auto& package : packages) {
        if (seen.insert(package).second) {
            out.push_back(package);
        }
    }
    return out;
}

Part classify(const std::vector<SnapshotRow>& rows,
              std::optional<std::pair<bool, bool>> plain_gate, bool is_block) {
    Part part;
    for (const auto& row : rows) {
        if (row.is_regex || present(row.denyallow) || present(row.dns_type)) {
            Special special;
            special.pattern = row.pattern;
            special.source = row.source;
            special.important = row.important;
            special.app_scope = view_of(row.app_scope);
            special.app_inverted = row.app_inverted;
            special.is_wildcard = row.is_wildcard ||
                                  row.pattern.find('*') != std::string::npos;
            special.denyallow = view_of(row.denyallow);
            special.is_regex = row.is_regex;
            special.dns_type = view_of(row.dns_type);
            part.special.push_back(special);
            continue;
        }
        const bool wildcard =
            row.is_wildcard || row.pattern.find('*') != std::string::npos;
        const bool has_scope = present(row.app_scope);
        if (has_scope) {
            const auto packages = app_scope_packages(row.app_scope.value_or(std::string()));
            if (row.app_inverted) {
                Inverted inverted;
                inverted.pattern = row.pattern;
                inverted.source = row.source;
                inverted.important = row.important;
                inverted.excluded = excluded_apps(packages);
                part.inverted.push_back(std::move(inverted));
                continue;
            }
            for (const auto& package : packages) {
                Bucket& bucket = part.app_buckets.entry(package);
                if (wildcard && row.important) {
                    bucket.important_wildcards.push_back(row.pattern);
                } else if (wildcard) {
                    bucket.wildcards.push_back(row.pattern);
                } else if (row.important) {
                    bucket.important_exact.insert(row.pattern);
                } else {
                    bucket.exact.insert(row.pattern);
                }
            }
            continue;
        }
        if (wildcard) {
            if (is_block && plain_gate.has_value()) {
                Special special;
                special.pattern = row.pattern;
                special.source = row.source;
                special.important = row.important;
                special.app_inverted = false;
                special.is_wildcard = true;
                special.is_regex = false;
                part.special.push_back(special);
            } else if (row.important) {
                part.important_wildcards.push_back(row.pattern);
            } else {
                part.wildcards.push_back(row.pattern);
            }
            continue;
        }
        const std::pair<bool, bool> gate = plain_gate.value_or(std::make_pair(false, false));
        if (row.important) {
            if (!gate.second) {
                part.important_exact.insert(row.pattern);
            }
        } else if (!gate.first) {
            part.exact.insert(row.pattern);
        }
    }
    return part;
}

Loaded load(const SnapshotLoadInput& input, bool is_block) {
    Loaded loaded;
    loaded.custom = classify(input.custom, std::nullopt, is_block);
    loaded.subscription = classify(input.subscription,
                                   std::make_pair(input.index_usable, input.important_usable),
                                   is_block);
    return loaded;
}

std::vector<std::string> package_order(const Part& custom, const Part& subscription) {
    std::vector<std::string> order;
    std::unordered_set<std::string> seen;
    for (const auto& package : custom.app_buckets.order) {
        if (seen.insert(package).second) {
            order.push_back(package);
        }
    }
    for (const auto& package : subscription.app_buckets.order) {
        if (seen.insert(package).second) {
            order.push_back(package);
        }
    }
    return order;
}

BlockExport block_export(Loaded loaded) {
    BlockExport out;
    for (const Part* part : {&loaded.custom, &loaded.subscription}) {
        out.global_block.extend(part->exact.items);
        out.global_block.extend(part->wildcards);
    }
    for (const Part* part : {&loaded.custom, &loaded.subscription}) {
        out.global_important.extend(part->important_exact.items);
        out.global_important.extend(part->important_wildcards);
    }
    for (const auto& package : package_order(loaded.custom, loaded.subscription)) {
        OrderedSet block;
        OrderedSet important;
        for (const Part* part : {&loaded.custom, &loaded.subscription}) {
            const Bucket* bucket = part->app_buckets.get(package);
            if (bucket == nullptr) {
                continue;
            }
            block.extend(bucket->exact.items);
            block.extend(bucket->wildcards);
            important.extend(bucket->important_exact.items);
            important.extend(bucket->important_wildcards);
        }
        if (!block.is_empty() || !important.is_empty()) {
            out.app_rules.push_back(ExportedAppBlock{package, block.items, important.items});
        }
    }
    out.inverted = loaded.custom.inverted;
    out.inverted.insert(out.inverted.end(), loaded.subscription.inverted.begin(),
                        loaded.subscription.inverted.end());
    out.special = loaded.custom.special;
    out.special.insert(out.special.end(), loaded.subscription.special.begin(),
                       loaded.subscription.special.end());
    return out;
}

AllowExport allow_export(Loaded loaded) {
    AllowExport out;
    for (const Part* part : {&loaded.custom, &loaded.subscription}) {
        out.global_allow.extend(part->exact.items);
        out.global_allow.extend(part->wildcards);
        out.global_allow.extend(part->important_exact.items);
        out.global_allow.extend(part->important_wildcards);
    }
    for (const auto& package : package_order(loaded.custom, loaded.subscription)) {
        OrderedSet all;
        for (const Part* part : {&loaded.custom, &loaded.subscription}) {
            const Bucket* bucket = part->app_buckets.get(package);
            if (bucket == nullptr) {
                continue;
            }
            all.extend(bucket->exact.items);
            all.extend(bucket->important_exact.items);
            all.extend(bucket->wildcards);
            all.extend(bucket->important_wildcards);
        }
        if (!all.is_empty()) {
            out.app_rules.emplace_back(package, all.items);
        }
    }
    out.inverted = loaded.custom.inverted;
    out.inverted.insert(out.inverted.end(), loaded.subscription.inverted.begin(),
                        loaded.subscription.inverted.end());
    out.special = loaded.custom.special;
    out.special.insert(out.special.end(), loaded.subscription.special.begin(),
                       loaded.subscription.special.end());
    return out;
}

std::map<std::string, AppRulesJson> build_app_rules(
    BlockExport& block, AllowExport& allow,
    const std::vector<std::pair<std::string, std::vector<std::string>>>& app_allowlist) {
    std::vector<std::string> order;
    std::unordered_set<std::string> seen;
    auto add_package = [&](const std::string& package) {
        if (seen.insert(package).second) {
            order.push_back(package);
        }
    };
    for (const auto& entry : allow.app_rules) {
        add_package(entry.first);
    }
    for (const auto& entry : block.app_rules) {
        add_package(entry.package);
    }
    for (const auto& entry : app_allowlist) {
        add_package(entry.first);
    }
    std::map<std::string, AppRulesJson> result;
    for (const auto& package : order) {
        OrderedSet allows;
        for (const auto& entry : allow.app_rules) {
            if (entry.first == package) {
                allows.extend(entry.second);
                break;
            }
        }
        for (const auto& entry : app_allowlist) {
            if (entry.first == package) {
                for (const auto& domain : entry.second) {
                    allows.insert(domain);
                }
                break;
            }
        }
        std::vector<std::string_view> block_rules;
        std::vector<std::string_view> important;
        for (auto& entry : block.app_rules) {
            if (entry.package == package) {
                block_rules = std::move(entry.block);
                important = std::move(entry.important);
                break;
            }
        }
        result.emplace(package, AppRulesJson{allows.items, std::move(block_rules),
                                             std::move(important)});
    }
    return result;
}

void append_string(std::string& out, std::string_view value) {
    out += json::dump(json::Value(std::string(value)));
}

void append_bool(std::string& out, bool value) {
    out += value ? "true" : "false";
}

void append_strings(std::string& out, const std::vector<std::string_view>& values) {
    out.push_back('[');
    for (size_t index = 0; index < values.size(); ++index) {
        if (index != 0) {
            out.push_back(',');
        }
        append_string(out, values[index]);
    }
    out.push_back(']');
}

void append_strings(std::string& out, const std::vector<std::string>& values) {
    out.push_back('[');
    for (size_t index = 0; index < values.size(); ++index) {
        if (index != 0) {
            out.push_back(',');
        }
        append_string(out, values[index]);
    }
    out.push_back(']');
}

void append_special(std::string& out, const Special& rule, bool with_source) {
    out.push_back('{');
    out += "\"pattern\":";
    append_string(out, rule.pattern);
    if (with_source) {
        out += ",\"source\":";
        append_string(out, rule.source);
    }
    out += ",\"important\":";
    append_bool(out, rule.important);
    if (rule.app_scope.has_value()) {
        out += ",\"appScope\":";
        append_string(out, *rule.app_scope);
    }
    out += ",\"appInverted\":";
    append_bool(out, rule.app_inverted);
    out += ",\"isWildcard\":";
    append_bool(out, rule.is_wildcard);
    if (rule.denyallow.has_value()) {
        out += ",\"denyallow\":";
        append_string(out, *rule.denyallow);
    }
    out += ",\"isRegex\":";
    append_bool(out, rule.is_regex);
    if (rule.dns_type.has_value()) {
        out += ",\"dnsType\":";
        append_string(out, *rule.dns_type);
    }
    out.push_back('}');
}

}  // namespace

std::string build_snapshot(const SnapshotInput& input) {
    BlockExport block = block_export(load(input.block, true));
    AllowExport allow = allow_export(load(input.allow, false));
    const auto app_rules = build_app_rules(block, allow, input.app_allowlist);

    std::string out;
    out.push_back('{');
    out += "\"filterEnabled\":";
    append_bool(out, input.filter_enabled);
    static constexpr const char* kPathKeys[4] = {"blockTriePath", "importantBlockTriePath",
                                                 "allowTriePath", "importantAllowTriePath"};
    for (size_t index = 0; index < 4; ++index) {
        if (input.trie_paths[index].has_value()) {
            out += ",\"";
            out += kPathKeys[index];
            out += "\":";
            append_string(out, *input.trie_paths[index]);
        }
    }
    out += ",\"globalAllow\":";
    append_strings(out, allow.global_allow.items);
    out += ",\"globalBlock\":";
    append_strings(out, block.global_block.items);
    out += ",\"globalImportant\":";
    append_strings(out, block.global_important.items);
    out += ",\"appRules\":{";
    bool first_app = true;
    for (const auto& [package, rules] : app_rules) {
        if (!first_app) {
            out.push_back(',');
        }
        first_app = false;
        append_string(out, package);
        out.push_back(':');
        out += "{\"allow\":";
        append_strings(out, rules.allow);
        out += ",\"block\":";
        append_strings(out, rules.block);
        out += ",\"important\":";
        append_strings(out, rules.important);
        out.push_back('}');
    }
    out.push_back('}');
    out += ",\"invertedBlock\":[";
    for (size_t index = 0; index < block.inverted.size(); ++index) {
        if (index != 0) {
            out.push_back(',');
        }
        const auto& rule = block.inverted[index];
        out += "{\"pattern\":";
        append_string(out, rule.pattern);
        out += ",\"source\":";
        append_string(out, rule.source);
        out += ",\"important\":";
        append_bool(out, rule.important);
        out += ",\"excludedApps\":";
        append_strings(out, rule.excluded);
        out.push_back('}');
    }
    out += "],\"invertedAllow\":[";
    for (size_t index = 0; index < allow.inverted.size(); ++index) {
        if (index != 0) {
            out.push_back(',');
        }
        const auto& rule = allow.inverted[index];
        out += "{\"pattern\":";
        append_string(out, rule.pattern);
        out += ",\"excludedApps\":";
        append_strings(out, rule.excluded);
        out.push_back('}');
    }
    out += "],\"disabledRules\":[],\"specialBlock\":[";
    for (size_t index = 0; index < block.special.size(); ++index) {
        if (index != 0) {
            out.push_back(',');
        }
        append_special(out, block.special[index], true);
    }
    out += "],\"specialAllow\":[";
    for (size_t index = 0; index < allow.special.size(); ++index) {
        if (index != 0) {
            out.push_back(',');
        }
        append_special(out, allow.special[index], false);
    }
    out += "]}";
    return out;
}

bool write_snapshot_file(const SnapshotInput& input, const std::string& path) {
    try {
        const std::string bytes = build_snapshot(input);
        std::ofstream stream;
        stream.open(std::filesystem::path(std::u8string(path.begin(), path.end())),
                    std::ios::binary | std::ios::trunc);
        if (!stream.is_open()) {
            return false;
        }
        stream.write(bytes.data(), static_cast<std::streamsize>(bytes.size()));
        stream.flush();
        return stream.good();
    } catch (...) {
        return false;
    }
}

}  // namespace diting::rule_core
