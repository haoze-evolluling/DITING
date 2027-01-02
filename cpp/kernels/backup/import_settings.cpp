#include "kernels/backup/import_settings.hpp"

#include <cmath>
#include <optional>
#include <string>
#include <utility>
#include <vector>

#include "common/unicode.hpp"
#include "kernels/backup/value.hpp"

namespace diting::backup::import_settings {
namespace {

constexpr size_t kBottomBarMin = 2;
constexpr double kOpacityTolerance = 0.001;

void apply_text(Outcome& outcome,
                Plan& plan,
                const char* field,
                const json::Value& value,
                std::string_view key,
                const json::Value& current) {
    const auto incoming = value::text(value, key);
    if (!incoming.has_value()) {
        return;
    }
    const auto local = value::text(current, key);
    if (local.has_value() && *local == *incoming) {
        outcome.skipped += 1;
    } else {
        plan.write(field, *incoming);
        outcome.added += 1;
    }
}

void apply_bool(Outcome& outcome,
                Plan& plan,
                const char* field,
                const json::Value& value,
                std::string_view key,
                const json::Value& current) {
    const auto incoming = value::boolean(value, key);
    if (!incoming.has_value()) {
        return;
    }
    if (value::boolean(current, key).value_or(false) == *incoming) {
        outcome.skipped += 1;
    } else {
        plan.write(field, *incoming);
        outcome.added += 1;
    }
}

void apply_strings(Outcome& outcome,
                   Plan& plan,
                   const char* field,
                   const json::Value& value,
                   std::string_view key,
                   const json::Value& current) {
    const auto* incoming = value::get(value, key);
    if (incoming == nullptr) {
        return;
    }
    if (!incoming->is_array() && !incoming->is_object()) {
        return;
    }
    const json::Value incoming_sorted = value::sorted_strings(*incoming);
    const json::Value null_value(nullptr);
    const auto* current_value = value::get(current, key);
    const json::Value current_sorted =
        value::sorted_strings(current_value == nullptr ? null_value : *current_value);
    if (json::equal(current_sorted, incoming_sorted)) {
        outcome.skipped += 1;
    } else {
        plan.write(field, incoming_sorted);
        outcome.added += 1;
    }
}

void apply_int(Outcome& outcome,
               Plan& plan,
               const char* field,
               const json::Value& value,
               std::string_view key,
               const json::Value& current) {
    const auto incoming = value::integer(value, key);
    if (!incoming.has_value()) {
        return;
    }
    if (value::integer(current, key) == incoming) {
        outcome.skipped += 1;
    } else {
        plan.write(field, *incoming);
        outcome.added += 1;
    }
}

void apply_raw(Outcome& outcome,
               Plan& plan,
               const json::Value& value,
               std::string_view key,
               const char* stored,
               const json::Value& current) {
    const auto* incoming = value::get(value, key);
    if (incoming == nullptr) {
        return;
    }
    if (!incoming->is_boolean() && !incoming->is_number()) {
        return;
    }
    const auto* existing = value::get(current, stored);
    if (existing != nullptr && json::equal(*existing, *incoming)) {
        outcome.skipped += 1;
        return;
    }
    plan.write("system.trafficStats",
               json::Value{{"key", stored}, {"value", *incoming}});
    outcome.added += 1;
}

int64_t clamp_field(const json::Value& policy,
                    const json::Value& local,
                    std::string_view key,
                    int64_t min,
                    int64_t max) {
    const auto numeric = value::number(policy, key);
    if (numeric.has_value()) {
        const int64_t truncated = value::f64_trunc_to_i64(*numeric);
        if (truncated < min) {
            return min;
        }
        if (truncated > max) {
            return max;
        }
        return truncated;
    }
    return value::integer(local, key).value_or(min);
}

json::Value string_array(const std::vector<std::string>& items) {
    json::Value out = json::Value::array();
    for (const std::string& item : items) {
        out.push_back(item);
    }
    return out;
}

}  // namespace

std::expected<Outcome, const char*> appearance(const json::Value& value,
                                              const json::Value& current,
                                              Plan& plan) {
    if (!value.is_object()) {
        return std::unexpected("appearanceNotObject");
    }
    Outcome outcome = Outcome::make(Group::Appearance);

    const std::pair<const char*, const char*> identity_fields[] = {
        {"themeMode", "appearance.themeMode"},
        {"palette", "appearance.palette"},
    };
    for (const auto& [key, field] : identity_fields) {
        const auto incoming = value::text(value, key);
        if (!incoming.has_value()) {
            continue;
        }
        const std::string local = value::text(current, key).value_or("");
        if (!local.empty()) {
            outcome.skipped += 1;
        } else {
            plan.write(field, *incoming);
            outcome.added += 1;
        }
    }

    if (const auto* bottom_bar = value::get(value, "bottomBarIds");
        bottom_bar != nullptr && bottom_bar->is_array()) {
        const std::vector<std::string> ids = strings(*bottom_bar);
        const json::Value null_value(nullptr);
        const auto* current_bar = value::get(current, "bottomBarIds");
        const std::vector<std::string> local =
            strings(current_bar == nullptr ? null_value : *current_bar);
        if (ids.size() < kBottomBarMin || ids == local) {
            outcome.skipped += 1;
        } else {
            plan.write("appearance.bottomBarIds", string_array(ids));
            outcome.added += 1;
        }
    }

    apply_text(outcome, plan, "appearance.liquidGlassMode", value, "liquidGlassMode", current);
    apply_bool(outcome, plan, "appearance.hapticEnabled", value, "hapticEnabled", current);

    const auto component = value::decimal(value, "componentOpacity");
    const char* opacity_keys[] = {
        "homePowerButtonOpacity",
        "homeProviderSelectorOpacity",
        "homeModeButtonOpacity",
        "homePoemOpacity",
        "homeDnsDetailOpacity",
    };
    for (const char* key : opacity_keys) {
        std::optional<double> opacity = value::decimal(value, key);
        if (!opacity.has_value()) {
            opacity = component;
        }
        if (!opacity.has_value()) {
            continue;
        }
        std::optional<double> local = value::number(current, key);
        if (!local.has_value()) {
            local = value::number(current, "componentOpacity");
        }
        const double local_value = local.value_or(1.0);
        if (std::fabs(local_value - *opacity) < kOpacityTolerance) {
            outcome.skipped += 1;
        } else {
            plan.write("appearance.homeOpacity",
                       json::Value{{"key", key}, {"value", *opacity}});
            outcome.added += 1;
        }
    }
    if (component.has_value()) {
        const double local_value = value::number(current, "componentOpacity").value_or(1.0);
        if (std::fabs(local_value - *component) < kOpacityTolerance) {
            outcome.skipped += 1;
        } else {
            plan.write("appearance.componentOpacity", *component);
            outcome.added += 1;
        }
    }

    const auto running = value::text(value, "homeSentenceRunning");
    const auto stopped = value::text(value, "homeSentenceStopped");
    if (running.has_value() || stopped.has_value()) {
        std::string next_running;
        if (running.has_value() && !running->empty()) {
            next_running = *running;
        } else {
            next_running = value::text(current, "homeSentenceRunning").value_or("");
        }
        std::string next_stopped;
        if (stopped.has_value() && !stopped->empty()) {
            next_stopped = *stopped;
        } else {
            next_stopped = value::text(current, "homeSentenceStopped").value_or("");
        }
        if (next_running == value::text(current, "homeSentenceRunning").value_or("") &&
            next_stopped == value::text(current, "homeSentenceStopped").value_or("")) {
            outcome.skipped += 1;
        } else {
            plan.write("appearance.homeSentences",
                       json::Value{{"running", next_running}, {"stopped", next_stopped}});
            outcome.added += 1;
        }
    }
    return outcome;
}

std::expected<Outcome, const char*> system(const json::Value& value,
                                           const json::Value& current,
                                           int64_t /*now*/,
                                           Plan& plan) {
    if (!value.is_object()) {
        return std::unexpected("systemNotObject");
    }
    Outcome outcome = Outcome::make(Group::System);

    const std::pair<const char*, const char*> bool_fields[] = {
        {"bypassLan", "system.bypassLan"},
        {"hideFromRecents", "system.hideFromRecents"},
        {"floatingLogEnabled", "system.floatingLogEnabled"},
        {"disableStartupUpdateCheck", "system.disableStartupUpdateCheck"},
        {"notificationPersistent", "system.notificationPersistent"},
        {"notificationSpeed", "system.notificationSpeed"},
        {"domainRulesEnabled", "system.domainRulesEnabled"},
    };
    for (const auto& [key, field] : bool_fields) {
        apply_bool(outcome, plan, field, value, key, current);
    }
    const std::pair<const char*, const char*> text_fields[] = {
        {"dnsLogMode", "system.dnsLogMode"},
        {"appLanguageMode", "system.appLanguageMode"},
        {"blockResponseMode", "system.blockResponseMode"},
    };
    for (const auto& [key, field] : text_fields) {
        apply_text(outcome, plan, field, value, key, current);
    }

    const auto raw_ipv6 = value::text(value, "ipv6Mode");
    std::optional<std::string> ipv6_mode;
    if (raw_ipv6.has_value()) {
        const std::string normalized = unicode::ascii_lower(unicode::trim(*raw_ipv6));
        if (normalized == "ipv4" || normalized == "auto" || normalized == "ipv6") {
            ipv6_mode = normalized;
        }
    }
    if (ipv6_mode.has_value()) {
        const auto current_mode = value::text(current, "ipv6Mode");
        if (current_mode.has_value() && *current_mode == *ipv6_mode) {
            outcome.skipped += 1;
        } else {
            plan.write("system.ipv6Mode", *ipv6_mode);
            outcome.added += 1;
        }
    }

    apply_strings(outcome, plan, "system.routeAddress", value, "routeAddress", current);
    apply_strings(outcome, plan, "system.routeExcludeAddress", value, "routeExcludeAddress",
                  current);
    apply_int(outcome, plan, "system.logRetentionDays", value, "logRetentionDays", current);
    apply_text(outcome, plan, "system.autoCleanupPolicies", value, "autoCleanupPolicies", current);

    if (const auto size = value::integer(value, "floatingLogPanelSize"); size.has_value()) {
        if (value::integer(current, "floating_log_panel_size") == size) {
            outcome.skipped += 1;
        } else {
            plan.write("system.floatingLogPanelSize", *size);
            outcome.added += 1;
        }
    }

    if (const auto* items = value::get(value, "notificationStatsItems");
        items != nullptr && items->is_array()) {
        const std::vector<std::string> ids = strings(*items);
        const json::Value null_value(nullptr);
        const auto* current_items = value::get(current, "notificationStatsItems");
        if (ids == strings(current_items == nullptr ? null_value : *current_items)) {
            outcome.skipped += 1;
        } else {
            plan.write("system.notificationStatsItems", string_array(ids));
            outcome.added += 1;
        }
    }

    const auto running = value::text(value, "customRunningNotificationText");
    const auto stopped = value::text(value, "customStoppedNotificationText");
    if (running.has_value() || stopped.has_value()) {
        const std::string next_running =
            running.value_or(value::text(current, "customRunningNotificationText").value_or(""));
        const std::string next_stopped =
            stopped.value_or(value::text(current, "customStoppedNotificationText").value_or(""));
        if (next_running ==
                value::text(current, "customRunningNotificationText").value_or("") &&
            next_stopped ==
                value::text(current, "customStoppedNotificationText").value_or("")) {
            outcome.skipped += 1;
        } else {
            plan.write("system.notificationTexts",
                       json::Value{{"running", next_running}, {"stopped", next_stopped}});
            outcome.added += 1;
        }
    }

    const auto address_rules = value::boolean(value, "addressRulesEnabled");
    const auto encrypted_dns = value::boolean(value, "encryptedDnsBlockingEnabled");
    const auto http3 = value::boolean(value, "http3Enabled");
    if (address_rules.has_value() || encrypted_dns.has_value() || http3.has_value()) {
        const bool next_address = address_rules.value_or(
            value::boolean(current, "addressRulesEnabled").value_or(false));
        const bool next_encrypted = encrypted_dns.value_or(
            value::boolean(current, "encryptedDnsBlockingEnabled").value_or(false));
        const bool next_http3 =
            http3.value_or(value::boolean(current, "http3Enabled").value_or(false));
        if (next_address == value::boolean(current, "addressRulesEnabled").value_or(false) &&
            next_encrypted ==
                value::boolean(current, "encryptedDnsBlockingEnabled").value_or(false) &&
            next_http3 == value::boolean(current, "http3Enabled").value_or(false)) {
            outcome.skipped += 1;
        } else {
            plan.write("system.httpInspectionToggles",
                       json::Value{{"http3", next_http3},
                                   {"encryptedDns", next_encrypted},
                                   {"addressRules", next_address}});
            outcome.added += 1;
        }
    }

    if (const auto allow = value::boolean(value, "allowEditDefaultWhitelist"); allow.has_value()) {
        const auto* existing = value::get(current, "allow_edit_default_whitelist");
        if (existing != nullptr && existing->is_boolean() && existing->get<bool>() == *allow) {
            outcome.skipped += 1;
        } else {
            plan.write("system.allowEditDefaultWhitelist", *allow);
            outcome.added += 1;
        }
    }

    if (const auto* policy = value::get(value, "dynamicBlockResponse");
        policy != nullptr && policy->is_object()) {
        const json::Value null_value(nullptr);
        const auto* local_ptr = value::get(current, "dynamicBlockResponse");
        const json::Value& local = local_ptr == nullptr ? null_value : *local_ptr;
        const bool enabled = value::boolean(*policy, "enabled").value_or(
            value::boolean(local, "enabled").value_or(false));
        const int64_t threshold = clamp_field(*policy, local, "requestThreshold", 2, 100);
        const int64_t window = clamp_field(*policy, local, "windowSeconds", 10, 300);
        const int64_t duration = clamp_field(*policy, local, "nxDomainDurationSeconds", 60, 3600);
        if (enabled == value::boolean(local, "enabled").value_or(false) &&
            threshold == value::integer(local, "requestThreshold").value_or(threshold) &&
            window == value::integer(local, "windowSeconds").value_or(window) &&
            duration ==
                value::integer(local, "nxDomainDurationSeconds").value_or(duration)) {
            outcome.skipped += 1;
        } else {
            plan.write("system.dynamicBlockPolicy",
                       json::Value{{"enabled", enabled},
                                   {"requestThreshold", threshold},
                                   {"windowSeconds", window},
                                   {"nxDomainDurationSeconds", duration}});
            outcome.added += 1;
        }
    }

    const std::pair<const char*, const char*> raw_fields[] = {
        {"appTrafficStatsEnabled", "app_traffic_stats_enabled"},
        {"trafficStatsRetentionDays", "traffic_stats_retention_days"},
        {"trafficStatsHideSystemApps", "traffic_stats_hide_system_apps"},
    };
    for (const auto& [key, stored] : raw_fields) {
        apply_raw(outcome, plan, value, key, stored, current);
    }

    apply_bool(outcome, plan, "system.subscriptionAutoUpdateEnabled", value,
               "subscriptionAutoUpdateEnabled", current);
    apply_int(outcome, plan, "system.subscriptionAutoUpdateIntervalHours", value,
              "subscriptionAutoUpdateIntervalHours", current);

    const auto schedule = value::text(value, "subscriptionAutoUpdateSchedule");
    const auto time_minutes = value::integer(value, "subscriptionAutoUpdateTimeMinutes");
    if (schedule.has_value() || time_minutes.has_value()) {
        const std::string next_schedule =
            schedule.value_or(value::text(current, "subscriptionAutoUpdateSchedule").value_or(""));
        const int64_t next_time = time_minutes.value_or(
            value::integer(current, "subscriptionAutoUpdateTimeMinutes").value_or(0));
        if (next_schedule ==
                value::text(current, "subscriptionAutoUpdateSchedule").value_or("") &&
            next_time ==
                value::integer(current, "subscriptionAutoUpdateTimeMinutes").value_or(0)) {
            outcome.skipped += 1;
        } else {
            plan.write("system.subscriptionAutoUpdateSchedule",
                       json::Value{{"schedule", next_schedule}, {"timeMinutes", next_time}});
            outcome.added += 1;
        }
    }

    if (outcome.skipped == 0 && outcome.added == 0) {
        outcome.skipped = 1;
    }
    return outcome;
}

}  // namespace diting::backup::import_settings
