#include "kernels/subscription/fetch.hpp"

#include <vector>

#include "common/json_payload.hpp"
#include "kernels/subscription/url.hpp"

namespace diting::subscription {
namespace {

json::Value attempts(const json::Value& request) {
    const json::Value record = payload::child_object(request, "record");
    const auto source = json::as_str(json::member(record, "sourceType"));
    const bool remote = !source.has_value() || *source != "local";
    const std::string url = payload::text_or_empty(record, "url");
    const UrlParts parts = UrlParts::from(request);
    const auto own =
        remote ? mirror_url_of(json::as_str(json::member(record, "mirrorTemplate")), url, parts)
               : std::nullopt;
    json::Value targets = json::Value::array();
    if (own.has_value()) {
        const bool fallback = payload::flag_or(record, "mirrorFallback", true);
        json::Value first = json::Value::object();
        first["url"] = *own;
        first["usedMirror"] = true;
        first["allowFallback"] = fallback;
        targets.push_back(std::move(first));
        if (fallback) {
            json::Value direct = json::Value::object();
            direct["url"] = url;
            direct["usedMirror"] = false;
            direct["allowFallback"] = false;
            targets.push_back(std::move(direct));
        }
        return targets;
    }
    const auto global =
        remote ? mirror_url_of(json::as_str(json::member(request, "globalTemplate")), url, parts)
               : std::nullopt;
    if (global.has_value()) {
        json::Value mirrored = json::Value::object();
        mirrored["url"] = *global;
        mirrored["usedMirror"] = true;
        mirrored["allowFallback"] = true;
        targets.push_back(std::move(mirrored));
    }
    json::Value direct = json::Value::object();
    direct["url"] = url;
    direct["usedMirror"] = false;
    direct["allowFallback"] = false;
    targets.push_back(std::move(direct));
    return targets;
}

}  // namespace

json::Value fetch_targets(const json::Value& request) {
    json::Value answer = json::Value::object();
    answer["targets"] = attempts(request);
    return answer;
}

json::Value fetch_verdict(const json::Value& request) {
    const auto status = payload::integer(request, "status");
    json::Value answer = json::Value::object();
    if (!status.has_value()) {
        answer["kind"] = "failed";
        answer["status"] = 0;
        return answer;
    }
    const bool use_validators = payload::flag_or(request, "useValidators", true);
    const char* kind = nullptr;
    if (*status == 412 && use_validators) {
        kind = "retry";
    } else if (*status == 304) {
        kind = "notModified";
    } else if (!(*status >= 200 && *status < 300)) {
        kind = "failed";
    } else {
        kind = "content";
    }
    answer["kind"] = kind;
    answer["status"] = *status;
    return answer;
}

json::Value fetch_headers(const json::Value& request) {
    json::Value answer = json::Value::object();
    if (!payload::flag_or(request, "useValidators", true)) {
        return answer;
    }
    const auto etag = payload::text(request, "etag");
    if (etag.has_value() && !etag->empty()) {
        answer["ifNoneMatch"] = *etag;
    }
    const auto modified = payload::text(request, "lastModified");
    if (modified.has_value() && !modified->empty()) {
        answer["ifModifiedSince"] = *modified;
    }
    return answer;
}

}  // namespace diting::subscription
