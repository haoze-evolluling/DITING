#include "kernels/leak/leak.hpp"

#include <optional>
#include <string>
#include <string_view>

#include "common/unicode.hpp"

namespace diting::leak {
namespace {

std::optional<std::string> opt_string(const json::Value* value) {
    const auto text = json::as_str(value);
    if (!text.has_value()) {
        return std::nullopt;
    }
    const std::string_view trimmed = unicode::trim(*text);
    if (trimmed.empty()) {
        return std::nullopt;
    }
    return std::string(trimmed);
}

std::string normalize(std::string_view identity) {
    std::string_view trimmed = unicode::trim(identity);
    while (!trimmed.empty() && trimmed.back() == '.') {
        trimmed.remove_suffix(1);
    }
    return unicode::ascii_lower(trimmed);
}

Probe decode_probe(const json::Value& request) {
    const json::Value* source = json::member(request, "probe");
    if (source == nullptr) {
        source = &request;
    }
    Probe probe;
    probe.observed_exit_id = opt_string(json::member(*source, "observedExitId"));
    probe.expected_exit_id = opt_string(json::member(*source, "expectedExitId"));
    probe.plaintext_dns_seen =
        json::as_bool(json::member(*source, "plaintextDnsSeen")).value_or(false);
    probe.used_configured_upstream =
        json::as_bool(json::member(*source, "usedConfiguredUpstream"));
    return probe;
}

Verdict make_verdict(LeakStatus status, const char* reason) {
    return Verdict{status, reason};
}

}  // namespace

const char* leak_status_name(LeakStatus status) {
    switch (status) {
        case LeakStatus::Pass:
            return "pass";
        case LeakStatus::Leak:
            return "leak";
        case LeakStatus::Unknown:
            return "unknown";
    }
    return "unknown";
}

Verdict evaluate(const Probe& probe) {
    if (probe.plaintext_dns_seen) {
        return make_verdict(LeakStatus::Leak, "plaintext_dns_egress");
    }
    if (probe.used_configured_upstream.has_value() &&
        *probe.used_configured_upstream == false) {
        return make_verdict(LeakStatus::Leak, "bypass_upstream");
    }
    const bool has_observed = probe.observed_exit_id.has_value();
    const bool has_expected = probe.expected_exit_id.has_value();
    if (has_observed && has_expected) {
        if (normalize(*probe.observed_exit_id) == normalize(*probe.expected_exit_id)) {
            return make_verdict(LeakStatus::Pass, "matches_configured_upstream");
        }
        return make_verdict(LeakStatus::Leak, "exit_mismatch");
    }
    if (has_observed && !has_expected && probe.used_configured_upstream.has_value() &&
        *probe.used_configured_upstream == true) {
        return make_verdict(LeakStatus::Pass, "proxied_without_identity");
    }
    return make_verdict(LeakStatus::Unknown, "insufficient_data");
}

std::optional<json::Value> handle_operation(const json::Value& request) {
    const auto op = json::as_str(json::member(request, "op"));
    if (!op.has_value() || *op != "leak.evaluate") {
        return std::nullopt;
    }
    const Verdict verdict = evaluate(decode_probe(request));
    json::Value answer = json::Value::object();
    answer["status"] = leak_status_name(verdict.status);
    answer["reason"] = verdict.reason;
    return answer;
}

}  // namespace diting::leak
