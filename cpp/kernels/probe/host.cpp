#include "kernels/probe/probe.hpp"

#include <algorithm>
#include <string>

#include "common/unicode.hpp"

namespace diting::probe {
namespace {

bool is_ascii_digit_byte(char value) {
    return value >= '0' && value <= '9';
}

bool is_ascii_hex_byte(char value) {
    return is_ascii_digit_byte(value) || (value >= 'a' && value <= 'f') ||
           (value >= 'A' && value <= 'F');
}

bool valid_ipv4_part(std::string_view part) {
    if (part.empty() || part.size() > 3) {
        return false;
    }
    uint32_t value = 0;
    for (const char byte : part) {
        if (!is_ascii_digit_byte(byte)) {
            return false;
        }
        value = value * 10 + static_cast<uint32_t>(byte - '0');
    }
    return value <= 255;
}

}  // namespace

std::string sanitize_host(std::string_view input) {
    std::string_view value = diting::unicode::trim(input);
    if (value.empty()) {
        return {};
    }

    const size_t scheme = value.find("://");
    if (scheme != std::string_view::npos) {
        value = value.substr(scheme + 3);
    }
    const size_t delimiter = value.find_first_of("/?#");
    if (delimiter != std::string_view::npos) {
        value = value.substr(0, delimiter);
    }
    const size_t userinfo = value.rfind('@');
    if (userinfo != std::string_view::npos) {
        value = value.substr(userinfo + 1);
    }

    if (value.starts_with('[')) {
        const std::string_view rest = value.substr(1);
        const size_t close = rest.find(']');
        if (close != std::string_view::npos) {
            return std::string(rest.substr(0, close));
        }
        return std::string(value);
    }

    if (value.find("::") == std::string_view::npos &&
        std::count(value.begin(), value.end(), ':') == 1) {
        const size_t colon = value.find(':');
        const std::string_view host = value.substr(0, colon);
        const std::string_view port = value.substr(colon + 1);
        if (!port.empty() &&
            std::all_of(port.begin(), port.end(), is_ascii_digit_byte)) {
            return std::string(host);
        }
    }

    return std::string(value);
}

bool is_ip_literal(std::string_view value) {
    std::string_view text = value;
    if (text.starts_with('[')) {
        text.remove_prefix(1);
    }
    if (text.ends_with(']')) {
        text.remove_suffix(1);
    }
    if (text.empty()) {
        return false;
    }

    if (text.find(':') == std::string_view::npos) {
        size_t start = 0;
        size_t count = 0;
        while (true) {
            const size_t end = text.find('.', start);
            const std::string_view part =
                end == std::string_view::npos ? text.substr(start)
                                              : text.substr(start, end - start);
            ++count;
            if (count > 4 || !valid_ipv4_part(part)) {
                return false;
            }
            if (end == std::string_view::npos) {
                break;
            }
            start = end + 1;
        }
        return count == 4;
    }

    if (std::count(text.begin(), text.end(), ':') < 2) {
        return false;
    }
    return std::all_of(text.begin(), text.end(), [](char value) {
        return is_ascii_digit_byte(value) || is_ascii_hex_byte(value) ||
               value == ':' || value == '.';
    });
}

}  // namespace diting::probe
