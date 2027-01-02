#include "kernels/subscription/subscription.hpp"

#include "common/json_payload.hpp"
#include "kernels/schedule/schedule.hpp"
#include "kernels/subscription/fetch.hpp"
#include "kernels/subscription/health.hpp"
#include "kernels/subscription/model.hpp"
#include "kernels/subscription/url.hpp"

namespace diting::subscription {
namespace {

std::optional<json::Value> schedule_evaluate(const json::Value& request) {
    const auto answer = diting::schedule::evaluate(request);
    if (!answer.has_value()) {
        return std::nullopt;
    }
    json::Value result = json::Value::object();
    const json::Value* due = json::member(*answer, "due");
    result["due"] = due != nullptr ? *due : json::Value::array();
    const json::Value* next_due = json::member(*answer, "nextDueAt");
    result["nextDueAt"] = next_due != nullptr ? *next_due : json::Value(nullptr);
    return result;
}

json::Value error_answer(const char* error) {
    json::Value answer = json::Value::object();
    answer["error"] = error;
    return answer;
}

}  // namespace

std::optional<json::Value> handle_operation(const json::Value& request) {
    const auto op = json::as_str(json::member(request, "op"));
    if (!op.has_value()) {
        return std::nullopt;
    }
    if (*op == "url.validate") {
        const std::string address = payload::text_or_empty(request, "url");
        const auto result = validate(address, UrlParts::from(request));
        json::Value answer = json::Value::object();
        if (result.has_value()) {
            answer["error"] = nullptr;
        } else {
            answer["error"] = to_string(result.error());
        }
        return answer;
    }
    if (*op == "url.name") {
        json::Value answer = json::Value::object();
        answer["name"] = extract_name(payload::text_or_empty(request, "url"),
                                      payload::text_or_empty(request, "path"),
                                      payload::text_or_empty(request, "host"));
        return answer;
    }
    if (*op == "url.lines") {
        json::Value answer = json::Value::object();
        answer["count"] = count_effective_lines(payload::text_or_empty(request, "content"));
        return answer;
    }
    if (*op == "url.build") {
        const UrlParts parts = UrlParts::from(request);
        if (!parts.parsed) {
            return error_answer("rawUrl");
        }
        const std::string template_text = payload::text_or_empty(request, "template");
        const std::string address = payload::text_or_empty(request, "url");
        const auto built = build_mirror(template_text, address, parts);
        if (!built.has_value()) {
            return error_answer(to_string(built.error()));
        }
        json::Value answer = json::Value::object();
        answer["url"] = *built;
        return answer;
    }
    if (*op == "url.normalize") {
        const auto template_text = json::as_str(json::member(request, "template"));
        const auto normalized = normalize_template(template_text);
        if (!normalized.has_value()) {
            return error_answer(to_string(normalized.error()));
        }
        json::Value answer = json::Value::object();
        answer["template"] = normalized->has_value() ? json::Value(**normalized)
                                                     : json::Value(nullptr);
        return answer;
    }
    if (*op == "model.records") {
        json::Value answer = json::Value::object();
        answer["items"] = rows(request, "records");
        return answer;
    }
    if (*op == "model.groups") {
        json::Value answer = json::Value::object();
        answer["items"] = rows(request, "groups");
        return answer;
    }
    if (*op == "model.items") {
        json::Value answer = json::Value::object();
        answer["items"] = rows(request, "items");
        return answer;
    }
    if (*op == "prepare.add") {
        return prepare_add(request);
    }
    if (*op == "prepare.edit") {
        return prepare_edit(request);
    }
    if (*op == "prepare.mirror") {
        return prepare_mirror(request);
    }
    if (*op == "fetch.targets") {
        return fetch_targets(request);
    }
    if (*op == "fetch.verdict") {
        return fetch_verdict(request);
    }
    if (*op == "fetch.headers") {
        return fetch_headers(request);
    }
    if (*op == "health.classify") {
        return health_classify_request(request);
    }
    if (*op == "health.summary") {
        return health_summary_request(request);
    }
    if (*op == "schedule.evaluate") {
        return schedule_evaluate(request);
    }
    return std::nullopt;
}

}  // namespace diting::subscription
