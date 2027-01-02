#include "kernels/subscription/url.hpp"

#include <array>

#include "common/json_payload.hpp"
#include "common/unicode.hpp"

namespace diting::subscription {
namespace {

constexpr std::array<std::string_view, 6> kPlaceholders = {
    "{url}", "{urlEncoded}", "{scheme}", "{host}", "{path}", "{pathAndQuery}",
};

std::string replace_all(const std::string& input, std::string_view needle,
                        std::string_view replacement) {
    if (needle.empty()) {
        return input;
    }
    std::string out;
    size_t pos = 0;
    while (true) {
        const size_t found = input.find(needle, pos);
        if (found == std::string::npos) {
            out.append(input, pos, std::string::npos);
            break;
        }
        out.append(input, pos, found - pos);
        out.append(replacement);
        pos = found + needle.size();
    }
    return out;
}

bool starts_with(std::string_view text, std::string_view prefix) {
    return text.size() >= prefix.size() && text.substr(0, prefix.size()) == prefix;
}

}  // namespace

const char* to_string(UrlError error) noexcept {
    switch (error) {
        case UrlError::Empty:
            return "empty";
        case UrlError::BadFormat:
            return "badFormat";
        case UrlError::NotHttp:
            return "notHttp";
        case UrlError::NoHost:
            return "noHost";
    }
    return "empty";
}

const char* to_string(MirrorError error) noexcept {
    switch (error) {
        case MirrorError::Placeholder:
            return "placeholder";
        case MirrorError::Scheme:
            return "scheme";
    }
    return "placeholder";
}

UrlParts UrlParts::from(const json::Value& request) {
    const json::Value& parts = payload::child_object(request, "urlParts");
    UrlParts result;
    result.parsed = payload::flag(json::member(parts, "parsed")).value_or(false);
    result.has_scheme = payload::flag(json::member(parts, "hasScheme")).value_or(false);
    result.scheme = payload::text_or_empty(parts, "scheme");
    result.host = payload::text_or_empty(parts, "host");
    result.path = payload::text_or_empty(parts, "path");
    result.query = payload::text_or_empty(parts, "query");
    return result;
}

std::string UrlParts::path_and_query() const {
    if (query.empty()) {
        return path;
    }
    return path + "?" + query;
}

std::expected<void, UrlError> validate(std::string_view address, const UrlParts& parts) {
    if (unicode::trim(address).empty()) {
        return std::unexpected(UrlError::Empty);
    }
    if (!parts.parsed || !parts.has_scheme) {
        return std::unexpected(UrlError::BadFormat);
    }
    if (parts.scheme != "https" && parts.scheme != "http") {
        return std::unexpected(UrlError::NotHttp);
    }
    if (parts.host.empty()) {
        return std::unexpected(UrlError::NoHost);
    }
    return {};
}

std::string extract_name(std::string_view address, std::string_view path,
                         std::string_view host) {
    const size_t slash = path.rfind('/');
    const std::string_view file = slash == std::string_view::npos ? path : path.substr(slash + 1);
    if (!unicode::trim(file).empty()) {
        return std::string(file);
    }
    if (!host.empty()) {
        return std::string(host);
    }
    return std::string(address);
}

int64_t count_effective_lines(std::string_view content) {
    int64_t count = 0;
    size_t pos = 0;
    while (true) {
        const size_t newline = content.find('\n', pos);
        const std::string_view raw = newline == std::string_view::npos
                                         ? content.substr(pos)
                                         : content.substr(pos, newline - pos);
        const std::string_view line = unicode::trim(raw);
        if (!line.empty() && line.front() != '!' && line.front() != '#' &&
            !starts_with(line, "//")) {
            count += 1;
        }
        if (newline == std::string_view::npos) {
            break;
        }
        pos = newline + 1;
    }
    return count;
}

std::expected<std::optional<std::string>, MirrorError> normalize_template(
    std::optional<std::string_view> template_text) {
    if (!template_text.has_value()) {
        return std::optional<std::string>(std::nullopt);
    }
    const std::string_view trimmed = unicode::trim(*template_text);
    if (trimmed.empty()) {
        return std::optional<std::string>(std::nullopt);
    }
    bool has_placeholder = false;
    for (const std::string_view placeholder : kPlaceholders) {
        if (trimmed.find(placeholder) != std::string_view::npos) {
            has_placeholder = true;
            break;
        }
    }
    if (!has_placeholder) {
        return std::unexpected(MirrorError::Placeholder);
    }
    UrlParts example;
    example.parsed = true;
    example.has_scheme = true;
    example.scheme = "https";
    example.host = "example.com";
    example.path = "/rules.txt";
    const auto built = build_mirror(trimmed, "https://example.com/rules.txt", example);
    if (!built.has_value()) {
        return std::unexpected(built.error());
    }
    return std::optional<std::string>(std::string(trimmed));
}

std::expected<std::string, MirrorError> build_mirror(std::string_view template_text,
                                                     std::string_view original,
                                                     const UrlParts& parts) {
    const std::string path_and_query = parts.path_and_query();
    std::string result(template_text);
    result = replace_all(result, "{urlEncoded}", encode_java_url_encoder(original));
    result = replace_all(result, "{url}", original);
    result = replace_all(result, "{scheme}", parts.scheme);
    result = replace_all(result, "{host}", parts.host);
    result = replace_all(result, "{pathAndQuery}", path_and_query);
    result = replace_all(result, "{path}", parts.path);
    if (!starts_with(result, "https://") && !starts_with(result, "http://")) {
        return std::unexpected(MirrorError::Scheme);
    }
    return result;
}

std::optional<std::string> mirror_url_of(std::optional<std::string_view> template_text,
                                         std::string_view original, const UrlParts& parts) {
    if (!template_text.has_value()) {
        return std::nullopt;
    }
    const std::string_view trimmed = unicode::trim(*template_text);
    if (trimmed.empty() || !parts.parsed) {
        return std::nullopt;
    }
    const auto built = build_mirror(trimmed, original, parts);
    if (!built.has_value()) {
        return std::nullopt;
    }
    return *built;
}

std::string encode_java_url_encoder(std::string_view value) {
    static constexpr char kHex[] = "0123456789ABCDEF";
    std::string out;
    out.reserve(value.size());
    for (const char raw : value) {
        const unsigned char byte = static_cast<unsigned char>(raw);
        const bool plain = (byte >= 'a' && byte <= 'z') || (byte >= 'A' && byte <= 'Z') ||
                           (byte >= '0' && byte <= '9') || byte == '-' || byte == '_' ||
                           byte == '.' || byte == '*';
        if (plain) {
            out.push_back(raw);
        } else if (byte == ' ') {
            out.append("%20");
        } else {
            out.push_back('%');
            out.push_back(kHex[(byte >> 4) & 0xF]);
            out.push_back(kHex[byte & 0xF]);
        }
    }
    return out;
}

}  // namespace diting::subscription
