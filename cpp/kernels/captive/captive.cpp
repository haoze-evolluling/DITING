#include "kernels/captive/captive.hpp"

#include <optional>
#include <string>
#include <string_view>

#include "common/unicode.hpp"

namespace diting::captive {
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

bool has_whitespace(std::string_view text) {
    size_t pos = 0;
    while (pos < text.size()) {
        char32_t cp = 0;
        if (!unicode::decode_next(text, pos, cp)) {
            break;
        }
        if (unicode::is_whitespace(cp)) {
            return true;
        }
    }
    return false;
}

Probe decode_probe(const json::Value& request) {
    const json::Value* source = json::member(request, "probe");
    if (source == nullptr) {
        source = &request;
    }
    Probe probe;
    if (const auto status = json::as_u64(json::member(*source, "statusCode"));
        status.has_value()) {
        probe.status_code = static_cast<uint16_t>(*status & 0xFFFF);
    }
    probe.redirect_url = opt_string(json::member(*source, "redirectUrl"));
    probe.body_matches_expected =
        json::as_bool(json::member(*source, "bodyMatchesExpected"));
    return probe;
}

}  // namespace

const char* portal_state_name(PortalState state) {
    switch (state) {
        case PortalState::Open:
            return "open";
        case PortalState::Portal:
            return "portal";
        case PortalState::Unknown:
            return "unknown";
    }
    return "unknown";
}

std::optional<std::string> parse_portal_url(std::string_view option) {
    const std::string_view value = unicode::trim(option);
    if (value.empty()) {
        return std::nullopt;
    }
    const std::string lower = unicode::ascii_lower(value);
    if (!std::string_view(lower).starts_with("http://") &&
        !std::string_view(lower).starts_with("https://")) {
        return std::nullopt;
    }
    if (value.size() < 8 || has_whitespace(value)) {
        return std::nullopt;
    }
    return std::string(value);
}

PortalVerdict evaluate(const Probe& probe) {
    const std::optional<std::string> portal_url =
        probe.redirect_url.has_value() ? parse_portal_url(*probe.redirect_url)
                                       : std::nullopt;
    if (probe.status_code.has_value() && *probe.status_code == 204 &&
        !(probe.body_matches_expected.has_value() &&
          *probe.body_matches_expected == false)) {
        return PortalVerdict{PortalState::Open, std::nullopt, false};
    }
    if (probe.status_code.has_value() &&
        (*probe.status_code == 204 ||
         (*probe.status_code >= 300 && *probe.status_code <= 399) ||
         *probe.status_code == 511)) {
        return PortalVerdict{PortalState::Portal, portal_url, true};
    }
    return PortalVerdict{PortalState::Unknown, portal_url, false};
}

GateDecision gate(bool network_validated, bool captive_capability,
                  const PortalVerdict& verdict) {
    if (verdict.state == PortalState::Portal || captive_capability) {
        return GateDecision{true, verdict.portal_url, "captive_portal"};
    }
    if (network_validated || verdict.state == PortalState::Open) {
        return GateDecision{false, std::nullopt, "validated_open"};
    }
    return GateDecision{false, std::nullopt, "unknown"};
}

std::optional<json::Value> handle_operation(const json::Value& request) {
    const auto op = json::as_str(json::member(request, "op"));
    if (!op.has_value() || *op != "captive.evaluate") {
        return std::nullopt;
    }
    const PortalVerdict verdict = evaluate(decode_probe(request));
    json::Value answer = json::Value::object();
    answer["state"] = portal_state_name(verdict.state);
    answer["portalUrl"] = verdict.portal_url.has_value()
                              ? json::Value(*verdict.portal_url)
                              : json::Value(nullptr);
    answer["suspendBlocking"] = verdict.suspend_blocking;
    return answer;
}

}  // namespace diting::captive
