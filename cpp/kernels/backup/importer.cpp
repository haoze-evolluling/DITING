#include "kernels/backup/importer.hpp"

#include <algorithm>
#include <utility>

#include "kernels/backup/exporter.hpp"
#include "kernels/backup/import_lists.hpp"
#include "kernels/backup/import_prefs.hpp"
#include "kernels/backup/import_rules.hpp"
#include "kernels/backup/import_settings.hpp"
#include "kernels/backup/value.hpp"

namespace diting::backup {

void Plan::write(std::string_view field, json::Value value) {
    writes.push_back(json::Value{{"field", std::string(field)}, {"value", std::move(value)}});
}

void Plan::op(json::Value value) {
    ops.push_back(std::move(value));
}

json::Value Outcome::to_value() const {
    json::Value error_value(nullptr);
    if (error.has_value()) {
        error_value = *error;
    }
    return json::Value{
        {"group", group_key(group)},
        {"added", added},
        {"skipped", skipped},
        {"updated", updated},
        {"error", std::move(error_value)},
    };
}

std::vector<std::string> string_set(const json::Value& value) {
    return value::string_set_keys(value);
}

std::vector<std::string> union_strings(const std::vector<std::string>& local,
                                       const std::vector<std::string>& incoming) {
    std::vector<std::string> merged = local;
    for (const std::string& item : incoming) {
        if (std::find(merged.begin(), merged.end(), item) == merged.end()) {
            merged.push_back(item);
        }
    }
    std::sort(merged.begin(), merged.end());
    return merged;
}

std::vector<std::string> strings(const json::Value& value) {
    std::vector<std::string> out;
    if (!value.is_array()) {
        return out;
    }
    for (const auto& item : value) {
        if (item.is_string()) {
            out.push_back(item.get_ref<const std::string&>());
        }
    }
    return out;
}

std::optional<std::string> text_field(const json::Value& value, std::string_view key) {
    return value::trimmed(value, key);
}

namespace {

std::expected<Outcome, const char*> apply(Group group,
                                         const json::Value& value,
                                         const json::Value& current,
                                         int64_t now,
                                         bool has_database,
                                         Plan& plan) {
    switch (group) {
        case Group::Providers:
            return import_prefs::providers(value, current, plan);
        case Group::Bootstrap:
            return import_prefs::bootstrap(value, current, plan);
        case Group::Cache:
            return import_prefs::cache(value, current, plan);
        case Group::Outbound:
            return import_prefs::outbound(value, current, plan);
        case Group::Subscriptions:
            return import_rules::subscriptions(value, current, now, has_database, plan);
        case Group::DomainRules:
            return import_rules::domain_rules(value, current, now, has_database, plan);
        case Group::RewriteDomain:
        case Group::RewriteCname:
            return import_rules::rewrite(group, value, current, now, has_database, plan);
        case Group::AddressRules:
            return import_rules::address_rules(value, current, now, has_database, plan);
        case Group::Excluded:
            return import_lists::excluded(value, current, plan);
        case Group::Blocked:
            return import_lists::blocked(value, current, plan);
        case Group::Allowlist:
            return import_lists::allowlist(value, current, plan);
        case Group::HttpInspection:
            return import_lists::http_inspection(value, current, plan);
        case Group::Appearance:
            return import_settings::appearance(value, current, plan);
        case Group::System:
            return import_settings::system(value, current, now, plan);
    }
    return std::unexpected("unknownGroup");
}

}  // namespace

namespace importer {

json::Value run(const json::Value& input) {
    const std::string content = value::text(input, "content").value_or("");
    const int64_t now = value::integer(input, "nowMs").value_or(0);
    const bool has_database = value::boolean(input, "hasDatabase").value_or(false);
    const json::Value null_value(nullptr);
    const auto* current_ptr = value::get(input, "current");
    const json::Value& current = current_ptr == nullptr ? null_value : *current_ptr;
    std::optional<std::vector<std::string>> only_groups;
    if (const auto* only = value::list(input, "onlyGroups"); only != nullptr) {
        std::vector<std::string> keys;
        for (const auto& key : *only) {
            if (key.is_string()) {
                keys.push_back(key.get_ref<const std::string&>());
            }
        }
        only_groups = std::move(keys);
    }

    EnvelopeCheck check = check_envelope_with_message(content);
    if (!check.ok()) {
        json::Value detail(nullptr);
        if (check.error.detail.has_value()) {
            detail = *check.error.detail;
        }
        json::Value fatal{
            {"kind", envelope_kind_name(check.error.kind)},
            {"detail", std::move(detail)},
        };
        if (check.message.has_value()) {
            fatal["message"] = *check.message;
        }
        return json::Value{{"fatal", std::move(fatal)}};
    }
    const json::Value& record = *check.record;

    json::Value exported_at(nullptr);
    if (const auto* exported = value::get(record, "exportedAt");
        exported != nullptr && exported->is_number()) {
        exported_at = json::as_i64(*exported).value_or(0);
    }
    const auto* data_ptr = value::get(record, "data");
    const json::Value data = (data_ptr != nullptr && data_ptr->is_object())
                                 ? *data_ptr
                                 : json::Value::object();

    Plan plan;
    json::Value outcomes = json::Value::array();
    uint64_t subscription_count = 0;

    for (const Group group : present_groups(data)) {
        if (only_groups.has_value()) {
            bool allowed = false;
            for (const std::string& key : *only_groups) {
                if (key == group_key(group)) {
                    allowed = true;
                    break;
                }
            }
            if (!allowed) {
                continue;
            }
        }
        const auto* value_ptr = value::get(data, group_key(group));
        const json::Value& group_value = value_ptr == nullptr ? null_value : *value_ptr;
        const auto* snapshot_ptr = value::get(current, group_key(group));
        const json::Value& snapshot = snapshot_ptr == nullptr ? null_value : *snapshot_ptr;
        const auto applied = apply(group, group_value, snapshot, now, has_database, plan);
        if (applied.has_value()) {
            if (group == Group::Subscriptions) {
                subscription_count = applied->added;
            }
            outcomes.push_back(applied->to_value());
        } else {
            outcomes.push_back(Outcome::failed(group, applied.error()).to_value());
        }
    }

    return json::Value{
        {"fatal", nullptr},
        {"exportedAt", std::move(exported_at)},
        {"outcomes", std::move(outcomes)},
        {"writes", std::move(plan.writes)},
        {"ops", std::move(plan.ops)},
        {"subscriptionCount", subscription_count},
    };
}

}  // namespace importer

}  // namespace diting::backup
