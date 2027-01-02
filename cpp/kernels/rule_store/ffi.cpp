#include <cstdint>
#include <optional>
#include <string>

#include "common/ffi_abi.hpp"
#include "common/json.hpp"
#include "kernels/rule_store/identity.hpp"
#include "kernels/rule_store/import.hpp"
#include "kernels/rule_store/probe.hpp"
#include "kernels/rule_store/rows.hpp"

namespace diting::rule_store {
namespace {

constexpr uint32_t kAbiVersion = 1;
const char kMagic[4] = {'D', 'R', 'S', '1'};

const json::Value& empty_array() {
    static const json::Value value = json::Value::array();
    return value;
}

std::optional<json::Value> rows_request(const json::Value& request) {
    const std::string kind = text(request, "kind").value_or("block");
    const SubscriptionMap names = subscriptions(request);
    const json::Value* joined = list(request, "joined");
    json::Value rules;
    if (joined != nullptr && !joined->empty()) {
        rules = rule_from_joined(kind, *joined, names);
    } else {
        const json::Value* rule_list = list(request, "rules");
        const json::Value* sources = list(request, "sources");
        rules = rule_from_sources(kind, rule_list == nullptr ? empty_array() : *rule_list,
                                  sources == nullptr ? empty_array() : *sources, names);
    }
    json::Value answer = json::Value::object();
    answer["rules"] = std::move(rules);
    return answer;
}

std::optional<json::Value> plan_request(const json::Value& request) {
    const std::string operation = text(request, "op").value_or(std::string());
    if (operation == "import") {
        const json::Value* parsed = get(request, "parsed");
        if (parsed == nullptr) {
            return std::nullopt;
        }
        const std::string source = text(request, "source").value_or(std::string());
        const std::string kind = text(request, "kind").value_or("domain");
        const bool enabled = flag(request, "enabled").value_or(true);
        int64_t chunk_size = integer(request, "chunkSize").value_or(1000);
        if (chunk_size < 1) {
            chunk_size = 1;
        }
        const int64_t now = integer(request, "nowMs").value_or(0);
        const ImportPlan plan =
            import_plan(*parsed, source, kind, enabled, static_cast<size_t>(chunk_size), now);
        json::Value answer = json::Value::object();
        json::Value batches = json::Value::array();
        for (auto& batch : batches_json(plan.batches)) {
            batches.push_back(std::move(batch));
        }
        answer["batches"] = batches;
        answer["summary"] = summary(plan);
        return answer;
    }
    if (operation == "removeSource") {
        const std::string source = text(request, "source").value_or(std::string());
        return plan_json(remove_source_plan(source));
    }
    if (operation == "commitSource") {
        const std::string staging = text(request, "staging").value_or(std::string());
        const std::string source = text(request, "source").value_or(std::string());
        const bool enabled = flag(request, "enabled").value_or(true);
        return plan_json(commit_source_plan(staging, source, enabled));
    }
    if (operation == "setSourceEnabled") {
        const std::string source = text(request, "source").value_or(std::string());
        const bool enabled = flag(request, "enabled").value_or(false);
        return plan_json(set_source_enabled_plan(source, enabled));
    }
    if (operation == "identity") {
        const json::Value* rule = get(request, "rule");
        if (rule == nullptr) {
            return std::nullopt;
        }
        const auto package = text(request, "package");
        const std::string kind = text(request, "kind").value_or("block");
        const Flavor flavor =
            parse_flavor(text(request, "flavor").value_or(std::string()));
        const int64_t now = integer(request, "nowMs").value_or(0);
        const std::optional<std::string_view> package_view =
            package.has_value() ? std::optional<std::string_view>(*package) : std::nullopt;
        const IdentityResult built = identity(kind, flavor, *rule, package_view, now);
        json::Value args = json::Value::array();
        for (const auto& arg : built.args) {
            args.push_back(arg);
        }
        json::Value answer = json::Value::object();
        answer["table"] = std::string(built.table);
        answer["sourceTable"] = std::string(built.source_table);
        answer["targetType"] = std::string(target_type_name(built.target_type));
        answer["where"] = built.where;
        answer["args"] = std::move(args);
        answer["row"] = built.row;
        return answer;
    }
    if (operation == "pageQuery") {
        return page_query(text(request, "kind").value_or("block"),
                          integer(request, "beforeId"), integer(request, "limit"));
    }
    if (operation == "predicate") {
        const Predicate built = predicate(text(request, "name").value_or(std::string()),
                                          text(request, "package").value_or(std::string()));
        json::Value args = json::Value::array();
        for (const auto& arg : built.args) {
            args.push_back(arg);
        }
        json::Value answer = json::Value::object();
        answer["where"] = built.where;
        answer["args"] = std::move(args);
        return answer;
    }
    if (operation == "tables") {
        return tables_plan();
    }
    if (operation == "targetType") {
        json::Value answer = json::Value::object();
        answer["type"] =
            std::string(target_type_name(rewrite_target_type(text(request, "target"))));
        return answer;
    }
    return std::nullopt;
}

std::optional<std::string> call_request(const uint8_t* text, size_t len,
                                        std::optional<json::Value> (*handler)(const json::Value&)) {
    const auto request = ffi::parse_request(text, len);
    if (!request.has_value()) {
        return std::nullopt;
    }
    const auto answer = handler(*request);
    if (!answer.has_value()) {
        return std::nullopt;
    }
    return ffi::make_payload(kMagic, kAbiVersion, *answer);
}

}  // namespace
}  // namespace diting::rule_store

extern "C" uint32_t diting_rule_store_core_abi_version() {
    return diting::rule_store::kAbiVersion;
}

extern "C" uint8_t* diting_rule_store_core_alloc(size_t size) {
    try {
        return diting::ffi::alloc_bytes(size);
    } catch (...) {
        return nullptr;
    }
}

extern "C" void diting_rule_store_core_free(uint8_t* pointer, size_t size) {
    try {
        diting::ffi::free_bytes(pointer, size);
    } catch (...) {
    }
}

extern "C" uint8_t* diting_rule_store_core_rows(const uint8_t* text, size_t len,
                                                size_t* out_len) {
    try {
        return diting::ffi::respond(
            diting::rule_store::call_request(text, len, diting::rule_store::rows_request),
            out_len);
    } catch (...) {
        return diting::ffi::respond(std::nullopt, out_len);
    }
}

extern "C" uint8_t* diting_rule_store_core_plan(const uint8_t* text, size_t len,
                                                size_t* out_len) {
    try {
        return diting::ffi::respond(
            diting::rule_store::call_request(text, len, diting::rule_store::plan_request),
            out_len);
    } catch (...) {
        return diting::ffi::respond(std::nullopt, out_len);
    }
}
