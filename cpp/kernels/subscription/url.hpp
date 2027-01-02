#pragma once

#include <expected>
#include <optional>
#include <string>
#include <string_view>

#include "common/json.hpp"

namespace diting::subscription {

enum class UrlError { Empty, BadFormat, NotHttp, NoHost };
enum class MirrorError { Placeholder, Scheme };

const char* to_string(UrlError error) noexcept;
const char* to_string(MirrorError error) noexcept;

struct UrlParts {
    bool parsed = false;
    bool has_scheme = false;
    std::string scheme;
    std::string host;
    std::string path;
    std::string query;

    static UrlParts from(const json::Value& request);
    std::string path_and_query() const;
};

std::expected<void, UrlError> validate(std::string_view address, const UrlParts& parts);
std::string extract_name(std::string_view address, std::string_view path,
                         std::string_view host);
int64_t count_effective_lines(std::string_view content);
std::expected<std::optional<std::string>, MirrorError> normalize_template(
    std::optional<std::string_view> template_text);
std::expected<std::string, MirrorError> build_mirror(std::string_view template_text,
                                                     std::string_view original,
                                                     const UrlParts& parts);
std::optional<std::string> mirror_url_of(std::optional<std::string_view> template_text,
                                         std::string_view original, const UrlParts& parts);
std::string encode_java_url_encoder(std::string_view value);

}  // namespace diting::subscription
