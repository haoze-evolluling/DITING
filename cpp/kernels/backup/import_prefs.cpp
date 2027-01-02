#include "kernels/backup/import_prefs.hpp"

#include <algorithm>
#include <map>
#include <optional>
#include <string>
#include <utility>
#include <vector>

#include "common/unicode.hpp"
#include "kernels/backup/value.hpp"

namespace diting::backup::import_prefs {
namespace {

std::string name_of(const json::Value& provider) {
    const std::string raw = value::text(provider, "name").value_or("");
    return std::string(unicode::trim(raw));
}

json::Value with_id(const json::Value& provider, const std::string& name) {
    json::Value record = provider;
    bool present = false;
    if (const auto* id = value::get(record, "id"); id != nullptr && id->is_string()) {
        const std::string& text = id->get_ref<const std::string&>();
        present = !unicode::trim(text).empty();
    }
    if (!present) {
        record["id"] = "user_" + value::slug_of(name);
    }
    return record;
}

json::Value keep_id(json::Value incoming, const json::Value& current) {
    const auto* id = value::get(current, "id");
    if (id != nullptr && id->is_string()) {
        const std::string& text = id->get_ref<const std::string&>();
        if (!text.empty()) {
            incoming["id"] = text;
        }
    }
    return incoming;
}

std::vector<json::Value> decode_providers(const json::Value* raw) {
    std::vector<json::Value> empty;
    if (raw == nullptr || !raw->is_string()) {
        return empty;
    }
    const std::string& text = raw->get_ref<const std::string&>();
    if (unicode::trim(text).empty()) {
        return empty;
    }
    const auto parsed = json::parse(text);
    if (!parsed.has_value() || !parsed->is_array()) {
        return empty;
    }
    std::vector<json::Value> items;
    items.reserve(parsed->size());
    for (const auto& item : *parsed) {
        items.push_back(item);
    }
    return items;
}

json::Value encode_array(const std::vector<json::Value>& items) {
    json::Value array = json::Value::array();
    for (const auto& item : items) {
        array.push_back(item);
    }
    return array;
}

using ProviderIndex = std::map<std::string, std::string>;

void add_to_index(ProviderIndex& index, const json::Value& provider) {
    const auto id = value::text(provider, "id");
    if (!id.has_value()) {
        return;
    }
    index[*id] = *id;
    const auto name = value::text(provider, "name");
    if (name.has_value()) {
        const std::string protocol =
            unicode::to_upper(value::text(provider, "protocol").value_or(""));
        index[*name + std::string(1, '\0') + protocol] = *id;
    }
}

ProviderIndex provider_index(const json::Value& current,
                             const std::vector<json::Value>& merged) {
    ProviderIndex index;
    const json::Value presets = value::array(current, "presets");
    if (presets.is_array()) {
        for (const auto& preset : presets) {
            add_to_index(index, preset);
        }
    }
    for (const auto& provider : merged) {
        add_to_index(index, provider);
    }
    return index;
}

std::optional<std::string> resolve(const json::Value& reference, const ProviderIndex& index) {
    const auto id = value::text(reference, "id");
    if (id.has_value() && !id->empty()) {
        if (index.find(*id) != index.end()) {
            return *id;
        }
    }
    const auto name = value::text(reference, "name");
    if (name.has_value() && !name->empty()) {
        const auto* protocol_value = value::get(reference, "protocol");
        const std::string protocol =
            protocol_value != nullptr && protocol_value->is_string()
                ? unicode::to_upper(protocol_value->get_ref<const std::string&>())
                : std::string();
        const auto found = index.find(*name + std::string(1, '\0') + protocol);
        if (found != index.end()) {
            return found->second;
        }
        return std::nullopt;
    }
    if (id.has_value() && !id->empty()) {
        return *id;
    }
    return std::nullopt;
}

std::vector<std::string> ids_of(const json::Value* references, const ProviderIndex& index) {
    std::vector<std::string> ids;
    if (references == nullptr || !references->is_array()) {
        return ids;
    }
    for (const auto& item : *references) {
        if (!item.is_object()) {
            continue;
        }
        const auto id = resolve(item, index);
        if (!id.has_value()) {
            continue;
        }
        if (std::find(ids.begin(), ids.end(), *id) == ids.end()) {
            ids.push_back(*id);
        }
    }
    return ids;
}

json::Value id_array(const std::vector<std::string>& ids) {
    json::Value out = json::Value::array();
    for (const std::string& id : ids) {
        out.push_back(id);
    }
    return out;
}

void apply_selection(const json::Value& value,
                     const json::Value& current,
                     const std::vector<json::Value>& merged,
                     Plan& plan) {
    if (!value.is_object()) {
        return;
    }
    const ProviderIndex index = provider_index(current, merged);
    if (const auto* selected = value::get(value, "selectedProvider");
        selected != nullptr && selected->is_object()) {
        const auto id = resolve(*selected, index);
        if (id.has_value()) {
            plan.write("providers.selectedId", *id);
        }
    }
    if (const auto mode = value::text(value, "resolutionMode");
        mode.has_value() && !mode->empty()) {
        plan.write("providers.resolutionMode", *mode);
    }
    if (const auto domain = value::trimmed(value, "raceTestDomain"); domain.has_value()) {
        plan.write("providers.raceTestDomain", *domain);
    }
    const std::pair<const char*, const char*> ref_fields[] = {
        {"raceProviderRefs", "providers.race"},
        {"smartPredictionProviderRefs", "providers.smartPrediction"},
        {"parallelRaceProviderRefs", "providers.parallelRace"},
        {"primaryBackupProviderRefs", "providers.primaryBackup"},
        {"latencyTestProviderRefs", "providers.latencyTest"},
    };
    for (const auto& [key, field] : ref_fields) {
        const auto* references = value::get(value, key);
        if (references != nullptr && references->is_array()) {
            plan.write(field, id_array(ids_of(references, index)));
        }
    }
    if (const auto* visibility = value::get(value, "homeProviderVisibility");
        visibility != nullptr && visibility->is_object()) {
        const json::Value null_value(nullptr);
        const auto* visible_protocols_ptr = value::get(*visibility, "visibleProtocols");
        std::vector<std::string> protocols =
            string_set(visible_protocols_ptr == nullptr ? null_value : *visible_protocols_ptr);
        if (protocols.empty()) {
            const auto* current_protocols = value::get(current, "homeVisibleProtocols");
            protocols =
                string_set(current_protocols == nullptr ? null_value : *current_protocols);
        }
        plan.write(
            "providers.homeVisibility",
            json::Value{
                {"visibleProtocols", id_array(protocols)},
                {"hiddenProviderIds",
                 id_array(ids_of(value::get(*visibility, "hiddenProviderRefs"), index))},
                {"visibleProviderIds",
                 id_array(ids_of(value::get(*visibility, "visibleProviderRefs"), index))},
            });
    }
}

constexpr int64_t kCacheMinPercent = 10;
constexpr int64_t kCacheMaxPercent = 500;
constexpr int64_t kCacheStepPercent = 10;

int64_t cache_clamp_percent(int64_t percent) {
    const int64_t steps = value::f64_round_to_i64(static_cast<double>(percent) /
                                                  static_cast<double>(kCacheStepPercent));
    const int64_t rounded =
        static_cast<int64_t>(static_cast<uint64_t>(steps) *
                             static_cast<uint64_t>(kCacheStepPercent));
    if (rounded < kCacheMinPercent) {
        return kCacheMinPercent;
    }
    if (rounded > kCacheMaxPercent) {
        return kCacheMaxPercent;
    }
    return rounded;
}

std::optional<std::pair<const char*, int64_t>> cache_policy_of(const json::Value& value) {
    const auto raw_percent = value::integer(value, "ttlScalePercent");
    const std::optional<int64_t> percent =
        raw_percent.has_value() && *raw_percent > 0 ? raw_percent : std::nullopt;
    const std::string preset = value::text(value, "preset").value_or("");
    if (preset == "conservative") {
        return std::pair<const char*, int64_t>{"conservative", 50};
    }
    if (preset == "standard") {
        return std::pair<const char*, int64_t>{"standard", 100};
    }
    if (preset == "aggressive") {
        return std::pair<const char*, int64_t>{"aggressive", 200};
    }
    if (preset == "custom") {
        return std::pair<const char*, int64_t>{"custom",
                                               cache_clamp_percent(percent.value_or(100))};
    }
    if (!percent.has_value()) {
        return std::nullopt;
    }
    const int64_t clamped = cache_clamp_percent(*percent);
    if (clamped == 50) {
        return std::pair<const char*, int64_t>{"conservative", 50};
    }
    if (clamped == 100) {
        return std::pair<const char*, int64_t>{"standard", 100};
    }
    if (clamped == 200) {
        return std::pair<const char*, int64_t>{"aggressive", 200};
    }
    return std::pair<const char*, int64_t>{"custom", clamped};
}

}  // namespace

Outcome providers(const json::Value& value, const json::Value& current, Plan& plan) {
    std::vector<json::Value> incoming;
    if (value.is_array()) {
        incoming.assign(value.begin(), value.end());
    } else if (value.is_object()) {
        const auto* items = value::get(value, "items");
        if (items == nullptr || !items->is_array()) {
            return Outcome::failed(Group::Providers, "providersNotArray");
        }
        incoming.assign(items->begin(), items->end());
    } else {
        return Outcome::failed(Group::Providers, "providersNotArray");
    }

    std::vector<json::Value> existing = decode_providers(value::get(current, "itemsJson"));
    std::map<std::string, size_t> by_name;
    for (size_t index = 0; index < existing.size(); ++index) {
        by_name[name_of(existing[index])] = index;
    }

    Outcome outcome = Outcome::make(Group::Providers);
    for (const auto& item : incoming) {
        if (!item.is_object()) {
            outcome.skipped += 1;
            continue;
        }
        const std::string name = name_of(item);
        if (name.empty()) {
            outcome.skipped += 1;
            continue;
        }
        const json::Value normalized = with_id(item, name);
        const auto found = by_name.find(name);
        if (found == by_name.end()) {
            existing.push_back(normalized);
            by_name[name] = existing.size() - 1;
            outcome.added += 1;
        } else {
            const size_t index = found->second;
            if (value::config_signature(existing[index]) == value::config_signature(normalized)) {
                outcome.skipped += 1;
            } else {
                existing[index] = keep_id(normalized, existing[index]);
                outcome.updated += 1;
            }
        }
    }

    if (outcome.added > 0 || outcome.updated > 0) {
        plan.write("providers.items", json::dump(encode_array(existing)));
    }
    if (const auto* selection = value::get(value, "selection"); selection != nullptr) {
        apply_selection(*selection, current, existing, plan);
    }
    return outcome;
}

Outcome bootstrap(const json::Value& value, const json::Value& current, Plan& plan) {
    if (!value.is_object()) {
        return Outcome::failed(Group::Bootstrap, "bootstrapNotObject");
    }
    Outcome outcome = Outcome::make(Group::Bootstrap);
    if (const auto enabled = value::boolean(value, "enabled"); enabled.has_value()) {
        if (value::boolean(current, "enabled") == enabled) {
            outcome.skipped += 1;
        } else {
            plan.write("bootstrap.enabled", *enabled);
            outcome.added += 1;
        }
    } else {
        outcome.skipped += 1;
    }

    const auto* preset_ids = value::get(value, "presetIds");
    if (preset_ids != nullptr && preset_ids->is_array()) {
        const json::Value null_value(nullptr);
        const std::vector<std::string> incoming = string_set(*preset_ids);
        const auto* current_ids = value::get(current, "presetIds");
        const std::vector<std::string> local =
            string_set(current_ids == nullptr ? null_value : *current_ids);
        if (incoming == local) {
            outcome.skipped += 1;
        } else {
            json::Value array = json::Value::array();
            for (const std::string& item : incoming) {
                array.push_back(item);
            }
            plan.write("bootstrap.presetIds", std::move(array));
            outcome.added += 1;
        }
    } else {
        outcome.skipped += 1;
    }

    const auto* custom = value::get(value, "custom");
    if (custom != nullptr && !custom->is_null()) {
        const std::string encoded = json::dump(*custom);
        const auto current_custom = value::text(current, "customJson");
        if (current_custom.has_value() && *current_custom == encoded) {
            outcome.skipped += 1;
        } else {
            plan.write("bootstrap.customJson", encoded);
            outcome.added += 1;
        }
    } else {
        outcome.skipped += 1;
    }
    return outcome;
}

Outcome cache(const json::Value& value, const json::Value& current, Plan& plan) {
    if (!value.is_object()) {
        return Outcome::failed(Group::Cache, "cacheNotObject");
    }
    const auto local =
        cache_policy_of(current).value_or(std::pair<const char*, int64_t>{"standard", 100});
    const auto next_policy = cache_policy_of(value).value_or(local);
    const bool enabled = value::boolean(value, "enabled")
                             .value_or(value::boolean(current, "enabled").value_or(false));
    const json::Value next{
        {"enabled", enabled},
        {"preset", next_policy.first},
        {"ttlScalePercent", next_policy.second},
    };
    const json::Value local_value{
        {"enabled", value::boolean(current, "enabled").value_or(false)},
        {"preset", local.first},
        {"ttlScalePercent", local.second},
    };
    if (json::equal(next, local_value)) {
        Outcome outcome = Outcome::make(Group::Cache);
        outcome.skipped = 1;
        return outcome;
    }
    plan.write("cache.config", next);
    Outcome outcome = Outcome::make(Group::Cache);
    outcome.added = 1;
    return outcome;
}

Outcome outbound(const json::Value& value, const json::Value& current, Plan& plan) {
    if (!value.is_object()) {
        return Outcome::failed(Group::Outbound, "outboundNotObject");
    }
    Outcome outcome = Outcome::make(Group::Outbound);
    const std::pair<const char*, const char*> text_fields[] = {
        {"protocol", "outbound.protocol"},
        {"host", "outbound.host"},
        {"proxyAppPackage", "outbound.app"},
    };
    for (const auto& [key, field] : text_fields) {
        const auto raw = value::text(value, key);
        if (!raw.has_value() || raw->empty()) {
            continue;
        }
        const auto current_text = value::text(current, key);
        if (current_text.has_value() && *current_text == *raw) {
            outcome.skipped += 1;
            continue;
        }
        plan.write(field, *raw);
        outcome.added += 1;
    }
    if (const auto port = value::integer(value, "port"); port.has_value()) {
        if (value::integer(current, "port") == port) {
            outcome.skipped += 1;
        } else {
            plan.write("outbound.port", *port);
            outcome.added += 1;
        }
    }
    return outcome;
}

}  // namespace diting::backup::import_prefs
