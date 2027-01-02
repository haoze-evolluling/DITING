#include "kernels/cleanup/cleanup.hpp"

#include <optional>

namespace diting::cleanup {
namespace {

constexpr const char* kPlanJson = R"JSON({
  "actions": {
    "logs": { "exitsApp": false, "affectsEngine": false },
    "traffic": { "exitsApp": false, "affectsEngine": false },
    "crash": { "exitsApp": false, "affectsEngine": false },
    "dnsCache": { "exitsApp": false, "affectsEngine": false },
    "providerWeights": { "exitsApp": false, "affectsEngine": false },
    "bootstrapWeights": { "exitsApp": false, "affectsEngine": false },
    "domainRules": { "exitsApp": false, "affectsEngine": true },
    "addressRules": { "exitsApp": false, "affectsEngine": true },
    "subscriptions": { "exitsApp": false, "affectsEngine": true },
    "appRules": { "exitsApp": false, "affectsEngine": true },
    "outboundProxy": { "exitsApp": false, "affectsEngine": true },
    "caCertificate": { "exitsApp": false, "affectsEngine": false },
    "downloadCache": { "exitsApp": false, "affectsEngine": false },
    "customBackground": { "exitsApp": false, "affectsEngine": false },
    "runtimeLogs": { "exitsApp": false, "affectsEngine": false },
    "automationEvents": { "exitsApp": false, "affectsEngine": false },
    "ruleVersions": { "exitsApp": false, "affectsEngine": false },
    "mirrorTemplates": { "exitsApp": false, "affectsEngine": false },
    "recognitionMembers": { "exitsApp": false, "affectsEngine": false },
    "settingsGuides": { "exitsApp": true, "affectsEngine": false },
    "allData": { "exitsApp": true, "affectsEngine": false }
  },
  "logs": {
    "tables": ["dns_log", "http_request_log", "dns_race_log", "bootstrap_log"]
  },
  "traffic": { "tables": ["app_traffic_daily", "app_traffic_hourly"] },
  "dnsCache": { "table": "dns_cache" },
  "weights": {
    "containers": [
      "dns_vpn_prefs",
      "diting_express_prefs",
      "diting_server_prefs"
    ],
    "providerKey": "provider_health_json",
    "bootstrapKey": "bootstrap_health_json"
  },
  "domainRules": {
    "clearPairs": [
      { "table": "block_rule", "sourceTable": "block_rule_source" },
      { "table": "allow_rule", "sourceTable": "allow_rule_source" },
      { "table": "ip_rule", "sourceTable": "ip_rule_source" }
    ],
    "rewriteTable": "rewrite_rule",
    "rewriteSourceTable": "rewrite_rule_source",
    "rewriteWhere": "targetType IN ('IPv4','IPv6')",
    "cosmeticTables": [
      "cosmetic_rule_source",
      "cosmetic_rule",
      "scriptlet_rule_source",
      "scriptlet_rule"
    ],
    "subscriptionTable": "subscription",
    "subscriptionWhere": "kind = 'domain'",
    "subscriptionReset": {
      "table": "subscription",
      "values": {
        "ruleCount": 0,
        "lastUpdated": 0,
        "httpEtag": null,
        "httpLastModified": null,
        "ruleSetHash": null
      }
    },
    "autoUpdateOrphans": {
      "table": "subscription_auto_update_item",
      "where": "subscriptionId NOT IN (SELECT id FROM subscription)"
    },
    "seedPresetOnMain": true
  },
  "addressRules": {
    "clearPairs": [
      { "table": "go_url_rule", "sourceTable": "go_url_rule_source" },
      { "table": "remove_param_rule", "sourceTable": "remove_param_rule_source" }
    ],
    "rewriteTable": "rewrite_rule",
    "rewriteSourceTable": "rewrite_rule_source",
    "rewriteWhere": "targetType = 'CNAME'"
  },
  "subscriptions": {
    "tables": [
      "subscription",
      "subscription_group",
      "subscription_auto_update_item"
    ],
    "versionTable": "rule_version",
    "orphanVersions": {
      "table": "rule_version",
      "where": "group_id NOT IN (SELECT 'sub_' || id FROM subscription)"
    },
    "rulePairs": [
      { "table": "block_rule", "sourceTable": "block_rule_source" },
      { "table": "allow_rule", "sourceTable": "allow_rule_source" },
      { "table": "rewrite_rule", "sourceTable": "rewrite_rule_source" },
      { "table": "go_url_rule", "sourceTable": "go_url_rule_source" },
      { "table": "cosmetic_rule", "sourceTable": "cosmetic_rule_source" },
      { "table": "scriptlet_rule", "sourceTable": "scriptlet_rule_source" },
      { "table": "remove_param_rule", "sourceTable": "remove_param_rule_source" },
      { "table": "ip_rule", "sourceTable": "ip_rule_source" }
    ],
    "sourceWhere": "source GLOB 'sub_*' OR source GLOB 'staging_sub_*'"
  },
  "appRules": {
    "container": "dns_vpn_prefs",
    "keys": [
      "excluded_app_packages",
      "blocked_app_packages",
      "blocked_apps_enabled",
      "app_allowlist_rules_json",
      "app_allowlist_enabled",
      "http_inspection_app_packages",
      "http_inspection_enabled"
    ],
    "readyKey": "https_inspection_ready"
  },
  "customBackground": {
    "container": "dns_vpn_prefs",
    "keys": [
      "custom_background_enabled",
      "custom_background_uri",
      "custom_background_uris",
      "wallpaper_props",
      "wallpaper_legacy_migrated"
    ]
  },
  "runtimeLogs": {},
  "automationEvents": { "table": "automation_event" },
  "ruleVersions": { "table": "rule_version" },
  "mirrorTemplates": {
    "table": "mirror_template",
    "globalPrefs": [
      {
        "container": "dns_vpn_prefs",
        "keys": ["global_mirror_enabled", "global_mirror_template"]
      }
    ],
    "subscriptionTable": "subscription",
    "subscriptionMirrorColumn": "mirrorTemplate"
  },
  "recognitionMembers": {
    "container": "recognition_members",
    "keys": ["config_json", "saved_at_ms", "etag"]
  },
  "settingsGuides": {
    "container": "dns_vpn_prefs",
    "keys": [
      "settings_guide_acknowledged_ids",
      "initial_agreement_accepted"
    ],
    "dismissedContainer": "mode_permission_preferences",
    "dismissedPrefix": "recommendation_dismissed_"
  },
  "allData": {
    "order": [
      "logs",
      "runtimeLogs",
      "traffic",
      "crash",
      "dnsCache",
      "providerWeights",
      "bootstrapWeights",
      "domainRules",
      "addressRules",
      "subscriptions",
      "appRules",
      "ruleVersions",
      "mirrorTemplates",
      "outboundProxy",
      "caCertificate",
      "downloadCache",
      "customBackground",
      "recognitionMembers",
      "automationEvents",
      "settingsGuides"
    ],
    "tables": [],
    "prefs": []
  }
})JSON";

const json::Value& plan_value() {
    static const json::Value value = [] {
        auto parsed = json::parse(kPlanJson);
        return parsed.has_value() ? *parsed : json::Value::object();
    }();
    return value;
}

}  // namespace

json::Value plan() {
    return plan_value();
}

std::optional<json::Value> handle_operation(const json::Value& request) {
    const auto op = json::as_str(json::member(request, "op"));
    if (!op.has_value() || *op != "plan") {
        return std::nullopt;
    }
    return plan();
}

}  // namespace diting::cleanup
