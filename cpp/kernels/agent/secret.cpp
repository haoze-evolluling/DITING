#include "kernels/agent/agent.hpp"

#include <cstdint>
#include <string>
#include <string_view>

#include "common/unicode.hpp"

namespace diting::agent {
namespace {

constexpr uint8_t kA[8] = {0x4D, 0x1A, 0xC8, 0x37, 0x62, 0x9E, 0xFB, 0x54};
constexpr uint8_t kB[8] = {0x29, 0x6C, 0xD3, 0x8E, 0x71, 0x05, 0xBA, 0x4F};
constexpr uint8_t kC[8] = {0xBE, 0x34, 0x65, 0x8A, 0x71, 0x22, 0xD9, 0x46};
constexpr char kAlphabet[] =
    "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";

uint8_t mix(size_t index, uint8_t byte) {
    return static_cast<uint8_t>(byte ^ kA[index % 8] ^ kB[index % 8] ^ kC[index % 8]);
}

std::string encode_base64(std::string_view input) {
    std::string out;
    out.reserve(((input.size() + 2) / 3) * 4);
    size_t index = 0;
    while (index + 3 <= input.size()) {
        const uint32_t triple =
            (static_cast<uint32_t>(static_cast<uint8_t>(input[index])) << 16) |
            (static_cast<uint32_t>(static_cast<uint8_t>(input[index + 1])) << 8) |
            static_cast<uint32_t>(static_cast<uint8_t>(input[index + 2]));
        out.push_back(kAlphabet[(triple >> 18) & 0x3F]);
        out.push_back(kAlphabet[(triple >> 12) & 0x3F]);
        out.push_back(kAlphabet[(triple >> 6) & 0x3F]);
        out.push_back(kAlphabet[triple & 0x3F]);
        index += 3;
    }
    const size_t remaining = input.size() - index;
    if (remaining == 1) {
        const uint32_t value = static_cast<uint32_t>(static_cast<uint8_t>(input[index])) << 16;
        out.push_back(kAlphabet[(value >> 18) & 0x3F]);
        out.push_back(kAlphabet[(value >> 12) & 0x3F]);
        out.push_back('=');
        out.push_back('=');
    } else if (remaining == 2) {
        const uint32_t value =
            (static_cast<uint32_t>(static_cast<uint8_t>(input[index])) << 16) |
            (static_cast<uint32_t>(static_cast<uint8_t>(input[index + 1])) << 8);
        out.push_back(kAlphabet[(value >> 18) & 0x3F]);
        out.push_back(kAlphabet[(value >> 12) & 0x3F]);
        out.push_back(kAlphabet[(value >> 6) & 0x3F]);
        out.push_back('=');
    }
    return out;
}

int decode_symbol(char ch) {
    if (ch >= 'A' && ch <= 'Z') {
        return ch - 'A';
    }
    if (ch >= 'a' && ch <= 'z') {
        return ch - 'a' + 26;
    }
    if (ch >= '0' && ch <= '9') {
        return ch - '0' + 52;
    }
    if (ch == '+') {
        return 62;
    }
    if (ch == '/') {
        return 63;
    }
    return -1;
}

std::optional<std::string> decode_base64(std::string_view input) {
    if (input.size() % 4 != 0) {
        return std::nullopt;
    }
    std::string out;
    out.reserve((input.size() / 4) * 3);
    for (size_t index = 0; index < input.size(); index += 4) {
        const char c0 = input[index];
        const char c1 = input[index + 1];
        const char c2 = input[index + 2];
        const char c3 = input[index + 3];
        const int v0 = decode_symbol(c0);
        const int v1 = decode_symbol(c1);
        if (v0 < 0 || v1 < 0) {
            return std::nullopt;
        }
        const bool pad2 = c2 == '=';
        const bool pad3 = c3 == '=';
        if (pad2 && !pad3) {
            return std::nullopt;
        }
        if ((pad2 || pad3) && index + 4 != input.size()) {
            return std::nullopt;
        }
        if (pad2) {
            if ((v1 & 0x0F) != 0) {
                return std::nullopt;
            }
            out.push_back(static_cast<char>((v0 << 2) | (v1 >> 4)));
            continue;
        }
        const int v2 = decode_symbol(c2);
        if (v2 < 0) {
            return std::nullopt;
        }
        if (pad3) {
            if ((v2 & 0x03) != 0) {
                return std::nullopt;
            }
            out.push_back(static_cast<char>((v0 << 2) | (v1 >> 4)));
            out.push_back(static_cast<char>(((v1 & 0x0F) << 4) | (v2 >> 2)));
            continue;
        }
        const int v3 = decode_symbol(c3);
        if (v3 < 0) {
            return std::nullopt;
        }
        const uint32_t triple = (static_cast<uint32_t>(v0) << 18) |
                                (static_cast<uint32_t>(v1) << 12) |
                                (static_cast<uint32_t>(v2) << 6) | static_cast<uint32_t>(v3);
        out.push_back(static_cast<char>((triple >> 16) & 0xFF));
        out.push_back(static_cast<char>((triple >> 8) & 0xFF));
        out.push_back(static_cast<char>(triple & 0xFF));
    }
    return out;
}

}  // namespace

std::string seal(std::string_view plain) {
    if (unicode::trim(plain).empty()) {
        return std::string();
    }
    std::string mixed;
    mixed.reserve(plain.size());
    for (size_t index = 0; index < plain.size(); ++index) {
        mixed.push_back(static_cast<char>(
            mix(index, static_cast<uint8_t>(plain[index]))));
    }
    return encode_base64(mixed);
}

std::string open(std::string_view sealed) {
    if (unicode::trim(sealed).empty()) {
        return std::string();
    }
    std::string normalized(sealed);
    for (char& ch : normalized) {
        if (ch == '-') {
            ch = '+';
        } else if (ch == '_') {
            ch = '/';
        }
    }
    const auto decoded = decode_base64(normalized);
    if (!decoded.has_value()) {
        return std::string();
    }
    std::string plain;
    plain.reserve(decoded->size());
    for (size_t index = 0; index < decoded->size(); ++index) {
        plain.push_back(static_cast<char>(
            mix(index, static_cast<uint8_t>((*decoded)[index]))));
    }
    if (!unicode::is_valid_utf8(plain)) {
        return std::string();
    }
    return plain;
}

}  // namespace diting::agent
