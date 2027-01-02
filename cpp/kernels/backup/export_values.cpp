#include "kernels/backup/export_values.hpp"

#include <map>
#include <optional>
#include <string>
#include <utility>
#include <vector>

#include "common/unicode.hpp"
#include "kernels/backup/value.hpp"

namespace diting::backup::export_values {

std::string normalize_kind(const json::Value* item) {
    const auto kind = json::as_str(item);
    if (kind.has_value() && unicode::to_lower(unicode::trim(*kind)) == "hosts") {
        return "hosts";
    }
    return "domain";
}

std::string normalize_source(const json::Value* item) {
    const auto source = json::as_str(item);
    if (source.has_value() && *source == "local") {
        return "local";
    }
    return "remote";
}

namespace {

using Catalog = std::map<std::string, std::pair<std::string, std::string>>;

bool flag(const json::Value& value, std::string_view key, bool default_value) {
    return value::truthy(value, key).value_or(default_value);
}

json::Value string_or_null(const std::optional<std::string>& value) {
    if (!value.has_value()) {
        return json::Value(nullptr);
    }
    return json::Value(*value);
}

json::Value provider_ref(const Catalog& catalog, const std::string& id) {
    std::string name = id;
    std::string protocol = "DOH";
    const auto found = catalog.find(id);
    if (found != catalog.end()) {
        name = found->second.first;
        protocol = found->second.second;
    }
    const bool is_preset = id.size() >= 7 && id.compare(0, 7, "preset_") == 0;
    return json::Value{
        {"id", id},
        {"name", name},
        {"protocol", protocol},
        {"isPreset", is_preset},
    };
}

Catalog provider_catalog(const json::Value& source) {
    Catalog catalog;
    const json::Value entries = value::array(source, "catalog");
    if (!entries.is_array()) {
        return catalog;
    }
    for (const auto& entry : entries) {
        const auto id = value::text(entry, "id");
        if (!id.has_value()) {
            continue;
        }
        const auto name = value::text(entry, "name").value_or(*id);
        const auto protocol = value::text(entry, "protocol").value_or(std::string("DOH"));
        catalog[*id] = {name, protocol};
    }
    return catalog;
}

json::Value provider_refs(const Catalog& catalog, const json::Value& source, std::string_view key) {
    json::Value refs = json::Value::array();
    const auto* items = value::list(source, key);
    if (items == nullptr) {
        return refs;
    }
    for (const auto& item : *items) {
        if (!item.is_string()) {
            continue;
        }
        refs.push_back(provider_ref(catalog, item.get_ref<const std::string&>()));
    }
    return refs;
}

json::Value selection(const json::Value& source) {
    const Catalog catalog = provider_catalog(source);
    const std::string selected = value::text(source, "selectedProviderId").value_or("");
    json::Value visible_protocols = value::sorted_strings(
        value::get(source, "homeVisibleProtocols") == nullptr
            ? json::Value(nullptr)
            : *value::get(source, "homeVisibleProtocols"));
    json::Value visibility{
        {"visibleProtocols", std::move(visible_protocols)},
        {"hiddenProviderRefs", provider_refs(catalog, source, "homeHiddenProviderIds")},
        {"visibleProviderRefs", provider_refs(catalog, source, "homeVisibleProviderIds")},
    };
    return json::Value{
        {"selectedProvider", provider_ref(catalog, selected)},
        {"resolutionMode", string_or_null(value::text(source, "resolutionMode"))},
        {"presetDnsService", string_or_null(value::text(source, "presetDnsService"))},
        {"raceTestDomain", string_or_null(value::text(source, "raceTestDomain"))},
        {"raceProviderRefs", provider_refs(catalog, source, "raceProviderIds")},
        {"smartPredictionProviderRefs",
         provider_refs(catalog, source, "smartPredictionProviderIds")},
        {"parallelRaceProviderRefs", provider_refs(catalog, source, "parallelRaceProviderIds")},
        {"primaryBackupProviderRefs", provider_refs(catalog, source, "primaryBackupProviderIds")},
        {"latencyTestProviderRefs", provider_refs(catalog, source, "latencyTestProviderIds")},
        {"homeProviderVisibility", std::move(visibility)},
    };
}

std::expected<json::Value, const char*> providers(const json::Value& source) {
    const std::string raw = value::text(source, "itemsJson").value_or("");
    json::Value items = json::Value::array();
    if (!unicode::trim(raw).empty()) {
        const auto decoded = json::parse(raw);
        if (!decoded.has_value()) {
            return std::unexpected("providersInvalidJson");
        }
        if (decoded->is_array()) {
            items = *decoded;
        }
    }
    return json::Value{{"items", std::move(items)}, {"selection", selection(source)}};
}

std::expected<json::Value, const char*> bootstrap(const json::Value& source) {
    const std::string custom = value::text(source, "customJson").value_or("");
    json::Value parsed(nullptr);
    if (!unicode::trim(custom).empty()) {
        const auto decoded = json::parse(custom);
        if (!decoded.has_value()) {
            return std::unexpected("bootstrapInvalidJson");
        }
        parsed = *decoded;
    }
    return json::Value{
        {"enabled", value::boolean(source, "enabled").value_or(false)},
        {"presetIds", value::array(source, "presetIds")},
        {"custom", std::move(parsed)},
    };
}

json::Value cache(const json::Value& source) {
    return json::Value{
        {"enabled", value::boolean(source, "enabled").value_or(false)},
        {"preset", string_or_null(value::text(source, "preset"))},
        {"ttlScalePercent", value::integer(source, "ttlScalePercent").has_value()
                                ? json::Value(*value::integer(source, "ttlScalePercent"))
                                : json::Value(nullptr)},
    };
}

json::Value outbound(const json::Value& source) {
    const auto* port = value::get(source, "port");
    return json::Value{
        {"enabled", value::boolean(source, "enabled").value_or(false)},
        {"protocol", string_or_null(value::text(source, "protocol"))},
        {"host", string_or_null(value::text(source, "host"))},
        {"port", port == nullptr ? json::Value(nullptr) : *port},
        {"proxyAppPackage", string_or_null(value::text(source, "proxyAppPackage"))},
        {"credentialsExcluded", true},
    };
}

std::optional<std::string> group_name_of(const json::Value& groups, std::optional<int64_t> group_id) {
    if (!group_id.has_value() || !groups.is_array()) {
        return std::nullopt;
    }
    for (const auto& group : groups) {
        if (value::integer(group, "id") == group_id) {
            return value::text(group, "name");
        }
    }
    return std::nullopt;
}

json::Value subscriptions(const json::Value& source) {
    const json::Value groups = value::array(source, "groups");
    json::Value items = json::Value::array();
    if (const auto* rows = value::list(source, "items"); rows != nullptr) {
        for (const auto& row : *rows) {
            items.push_back(json::Value{
                {"url", string_or_null(value::text(row, "url"))},
                {"name", string_or_null(value::text(row, "name"))},
                {"kind", normalize_kind(value::get(row, "kind"))},
                {"scope", "dns"},
                {"sourceType", normalize_source(value::get(row, "sourceType"))},
                {"enabled", flag(row, "enabled", true)},
                {"groupName", string_or_null(group_name_of(groups, value::integer(row, "groupId")))},
                {"mirrorTemplate", string_or_null(value::text(row, "mirrorTemplate"))},
                {"mirrorFallback", flag(row, "mirrorFallback", true)},
            });
        }
    }
    json::Value templates = json::Value::array();
    if (const auto* rows = value::list(source, "mirrorTemplates"); rows != nullptr) {
        for (const auto& row : *rows) {
            templates.push_back(json::Value{
                {"name", string_or_null(value::text(row, "name"))},
                {"template", string_or_null(value::text(row, "template"))},
            });
        }
    }
    return json::Value{
        {"groups", groups},
        {"mirrorTemplates", std::move(templates)},
        {"items", std::move(items)},
    };
}

json::Value domain_rules(const json::Value& source) {
    json::Value exported = json::Value::array();
    for (const char* key : {"block", "allow"}) {
        const char* kind = key;
        const auto* rows = value::list(source, key);
        if (rows == nullptr) {
            continue;
        }
        for (const auto& row : *rows) {
            exported.push_back(json::Value{
                {"pattern", string_or_null(value::text(row, "pattern"))},
                {"kind", kind},
                {"enabled", flag(row, "enabled", true)},
                {"important", flag(row, "important", false)},
                {"appScope", string_or_null(value::text(row, "appScope"))},
                {"appInverted", flag(row, "appInverted", false)},
                {"rawLine", string_or_null(value::text(row, "rawLine"))},
                {"group", string_or_null(value::text(row, "groupName"))},
            });
        }
    }
    return exported;
}

json::Value rewrite(Group group, const json::Value& source) {
    json::Value rows = json::Value::array();
    const auto* source_rows = value::list(source, "rows");
    if (source_rows == nullptr) {
        return rows;
    }
    for (const auto& row : *source_rows) {
        const auto target_type = value::text(row, "targetType");
        if (!target_type.has_value() || !target_type_allowed(group, *target_type)) {
            continue;
        }
        rows.push_back(json::Value{
            {"pattern", string_or_null(value::text(row, "pattern"))},
            {"targetType", *target_type},
            {"targetValue", string_or_null(value::text(row, "targetValue"))},
            {"rawLine", string_or_null(value::text(row, "rawLine"))},
            {"enabled", flag(row, "enabled", true)},
        });
    }
    return rows;
}

json::Value address_rules(const json::Value& source) {
    json::Value rows = json::Value::array();
    const auto* source_rows = value::list(source, "rows");
    if (source_rows == nullptr) {
        return rows;
    }
    for (const auto& row : *source_rows) {
        rows.push_back(json::Value{
            {"pattern", string_or_null(value::text(row, "pattern"))},
            {"kind", string_or_null(value::text(row, "kind"))},
            {"rawLine", string_or_null(value::text(row, "rawLine"))},
            {"enabled", flag(row, "enabled", true)},
        });
    }
    return rows;
}

json::Value allowlist(const json::Value& source) {
    json::Value rules = json::Value::object();
    const auto* record = value::get(source, "rules");
    if (record != nullptr && record->is_object()) {
        for (auto it = record->begin(); it != record->end(); ++it) {
            rules[it.key()] = value::sorted_strings(it.value());
        }
    }
    return json::Value{
        {"enabled", value::boolean(source, "enabled").value_or(false)},
        {"rules", std::move(rules)},
    };
}

json::Value appearance(const json::Value& source) {
    const auto component = json::as_f64(value::get(source, "componentOpacity"));
    const auto opacity = [&](const char* key) -> json::Value {
        const auto direct = json::as_f64(value::get(source, key));
        if (direct.has_value()) {
            return value::round_opacity(*direct);
        }
        if (component.has_value()) {
            return value::round_opacity(*component);
        }
        return json::Value(1.0);
    };
    return json::Value{
        {"themeMode", string_or_null(value::text(source, "themeMode"))},
        {"palette", string_or_null(value::text(source, "palette"))},
        {"liquidGlassMode", string_or_null(value::text(source, "liquidGlassMode"))},
        {"bottomBarStyle", string_or_null(value::text(source, "bottomBarStyle"))},
        {"tabTransition", string_or_null(value::text(source, "tabTransition"))},
        {"componentOpacity", opacity("componentOpacity")},
        {"hapticEnabled", value::boolean(source, "hapticEnabled").value_or(false)},
        {"bottomBarIds", value::array(source, "bottomBarIds")},
        {"customBackgroundEnabled", value::boolean(source, "customBackgroundEnabled").value_or(false)},
        {"homePowerButtonOpacity", opacity("homePowerButtonOpacity")},
        {"homeProviderSelectorOpacity", opacity("homeProviderSelectorOpacity")},
        {"homeModeButtonOpacity", opacity("homeModeButtonOpacity")},
        {"homePoemOpacity", opacity("homePoemOpacity")},
        {"homeDnsDetailOpacity", opacity("homeDnsDetailOpacity")},
        {"homeSentenceRunning", string_or_null(value::text(source, "homeSentenceRunning"))},
        {"homeSentenceStopped", string_or_null(value::text(source, "homeSentenceStopped"))},
        {"customBackgroundUri", string_or_null(value::text(source, "customBackgroundUri"))},
    };
}

json::Value system(const json::Value& source) {
    const json::Value null_value(nullptr);
    const auto* dynamic_ptr = value::get(source, "dynamicBlockResponse");
    const json::Value& dynamic = dynamic_ptr == nullptr ? null_value : *dynamic_ptr;
    const bool dynamic_flag = flag(dynamic, "enabled", false);
    const auto* panel_size = value::get(source, "floatingLogPanelSize");
    return json::Value{
        {"bypassLan", value::boolean(source, "bypassLan").value_or(false)},
        {"ipv6Mode", string_or_null(value::text(source, "ipv6Mode"))},
        {"routeAddress", value::sorted_strings(
                             value::get(source, "routeAddress") == nullptr
                                 ? null_value
                                 : *value::get(source, "routeAddress"))},
        {"routeExcludeAddress", value::sorted_strings(
                                    value::get(source, "routeExcludeAddress") == nullptr
                                        ? null_value
                                        : *value::get(source, "routeExcludeAddress"))},
        {"logRetentionDays", value::integer(source, "logRetentionDays").has_value()
                                 ? json::Value(*value::integer(source, "logRetentionDays"))
                                 : json::Value(nullptr)},
        {"autoCleanupPolicies", string_or_null(value::text(source, "autoCleanupPolicies"))},
        {"dnsLogMode", string_or_null(value::text(source, "dnsLogMode"))},
        {"hideFromRecents", value::boolean(source, "hideFromRecents").value_or(false)},
        {"floatingLogEnabled", value::boolean(source, "floatingLogEnabled").value_or(false)},
        {"floatingLogPanelSize", panel_size == nullptr ? null_value : *panel_size},
        {"disableStartupUpdateCheck",
         value::boolean(source, "disableStartupUpdateCheck").value_or(false)},
        {"appLanguageMode", string_or_null(value::text(source, "appLanguageMode"))},
        {"notificationPersistent", value::boolean(source, "notificationPersistent").value_or(false)},
        {"notificationSpeed", value::boolean(source, "notificationSpeed").value_or(false)},
        {"notificationStatsItems", value::array(source, "notificationStatsItems")},
        {"customRunningNotificationText",
         string_or_null(value::text(source, "customRunningNotificationText"))},
        {"customStoppedNotificationText",
         string_or_null(value::text(source, "customStoppedNotificationText"))},
        {"domainRulesEnabled", value::boolean(source, "domainRulesEnabled").value_or(false)},
        {"addressRulesEnabled", value::boolean(source, "addressRulesEnabled").value_or(false)},
        {"encryptedDnsBlockingEnabled",
         value::boolean(source, "encryptedDnsBlockingEnabled").value_or(false)},
        {"blockResponseMode", string_or_null(value::text(source, "blockResponseMode"))},
        {"allowEditDefaultWhitelist",
         value::boolean(source, "allowEditDefaultWhitelist").value_or(false)},
        {"dynamicBlockResponse",
         json::Value{
             {"enabled", dynamic_flag},
             {"requestThreshold", value::integer(dynamic, "requestThreshold").has_value()
                                      ? json::Value(*value::integer(dynamic, "requestThreshold"))
                                      : json::Value(nullptr)},
             {"windowSeconds", value::integer(dynamic, "windowSeconds").has_value()
                                   ? json::Value(*value::integer(dynamic, "windowSeconds"))
                                   : json::Value(nullptr)},
             {"nxDomainDurationSeconds",
              value::integer(dynamic, "nxDomainDurationSeconds").has_value()
                  ? json::Value(*value::integer(dynamic, "nxDomainDurationSeconds"))
                  : json::Value(nullptr)},
         }},
        {"appTrafficStatsEnabled", value::boolean(source, "appTrafficStatsEnabled").value_or(true)},
        {"trafficStatsRetentionDays",
         value::integer(source, "trafficStatsRetentionDays").value_or(30)},
        {"trafficStatsHideSystemApps",
         value::boolean(source, "trafficStatsHideSystemApps").value_or(false)},
        {"subscriptionAutoUpdateEnabled",
         value::boolean(source, "subscriptionAutoUpdateEnabled").value_or(false)},
        {"subscriptionAutoUpdateIntervalHours",
         value::integer(source, "subscriptionAutoUpdateIntervalHours").has_value()
             ? json::Value(*value::integer(source, "subscriptionAutoUpdateIntervalHours"))
             : json::Value(nullptr)},
        {"subscriptionAutoUpdateSchedule",
         string_or_null(value::text(source, "subscriptionAutoUpdateSchedule"))},
        {"subscriptionAutoUpdateTimeMinutes",
         value::integer(source, "subscriptionAutoUpdateTimeMinutes").has_value()
             ? json::Value(*value::integer(source, "subscriptionAutoUpdateTimeMinutes"))
             : json::Value(nullptr)},
    };
}

}  // namespace

std::expected<json::Value, const char*> build(Group group, const json::Value& source) {
    switch (group) {
        case Group::Providers:
            return providers(source);
        case Group::Bootstrap:
            return bootstrap(source);
        case Group::Cache:
            return cache(source);
        case Group::Outbound:
            return outbound(source);
        case Group::Subscriptions:
            return subscriptions(source);
        case Group::DomainRules:
            return domain_rules(source);
        case Group::RewriteDomain:
        case Group::RewriteCname:
            return rewrite(group, source);
        case Group::AddressRules:
            return address_rules(source);
        case Group::Excluded:
            return value::sorted_strings(value::get(source, "packages") == nullptr
                                             ? json::Value(nullptr)
                                             : *value::get(source, "packages"));
        case Group::Blocked:
            return json::Value{
                {"enabled", value::boolean(source, "enabled").value_or(false)},
                {"packages", value::sorted_strings(value::get(source, "packages") == nullptr
                                                       ? json::Value(nullptr)
                                                       : *value::get(source, "packages"))},
            };
        case Group::Allowlist:
            return allowlist(source);
        case Group::HttpInspection:
            return json::Value{
                {"enabled", value::boolean(source, "enabled").value_or(false)},
                {"http3Enabled", value::boolean(source, "http3Enabled").value_or(false)},
                {"packages", value::sorted_strings(value::get(source, "packages") == nullptr
                                                       ? json::Value(nullptr)
                                                       : *value::get(source, "packages"))},
            };
        case Group::Appearance:
            return appearance(source);
        case Group::System:
            return system(source);
    }
    return std::unexpected("unknownGroup");
}

}  // namespace diting::backup::export_values
