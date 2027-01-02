#include "common/unicode.hpp"

#include <algorithm>
#include <array>
#include <cstring>

namespace diting::unicode {
namespace {

#include "common/unicode_case_tables.inc"

constexpr char32_t kReplacement = 0xFFFD;

bool decode_one(std::string_view text, size_t& pos, char32_t& cp) noexcept {
    const auto byte = [&](size_t index) -> uint8_t {
        return static_cast<uint8_t>(text[index]);
    };
    const uint8_t first = byte(pos);
    if (first < 0x80) {
        cp = first;
        pos += 1;
        return true;
    }
    size_t extra = 0;
    uint32_t value = 0;
    uint32_t minimum = 0;
    if ((first & 0xE0) == 0xC0) {
        extra = 1;
        value = first & 0x1F;
        minimum = 0x80;
    } else if ((first & 0xF0) == 0xE0) {
        extra = 2;
        value = first & 0x0F;
        minimum = 0x800;
    } else if ((first & 0xF8) == 0xF0) {
        extra = 3;
        value = first & 0x07;
        minimum = 0x10000;
    } else {
        return false;
    }
    if (pos + extra >= text.size()) {
        return false;
    }
    for (size_t i = 1; i <= extra; ++i) {
        const uint8_t next = byte(pos + i);
        if ((next & 0xC0) != 0x80) {
            return false;
        }
        value = (value << 6) | (next & 0x3F);
    }
    if (value < minimum || value > 0x10FFFF || (value >= 0xD800 && value <= 0xDFFF)) {
        return false;
    }
    cp = static_cast<char32_t>(value);
    pos += extra + 1;
    return true;
}

const char* lookup(const CaseEntry* entries, size_t count, char32_t cp) noexcept {
    size_t low = 0;
    size_t high = count;
    while (low < high) {
        const size_t mid = low + (high - low) / 2;
        if (entries[mid].cp < cp) {
            low = mid + 1;
        } else {
            high = mid;
        }
    }
    if (low < count && entries[low].cp == cp) {
        return entries[low].mapped;
    }
    return nullptr;
}

char32_t lower_single(char32_t cp) {
    const char* mapped = lookup(kLowerEntries, kLowerCount, cp);
    if (mapped == nullptr) {
        return cp;
    }
    size_t pos = 0;
    char32_t result = cp;
    decode_one(std::string_view(mapped), pos, result);
    return result;
}

char32_t upper_single(char32_t cp) {
    const char* mapped = lookup(kUpperEntries, kUpperCount, cp);
    if (mapped == nullptr) {
        return cp;
    }
    size_t pos = 0;
    char32_t result = cp;
    decode_one(std::string_view(mapped), pos, result);
    return result;
}

bool is_cased(char32_t cp) {
    if ((cp >= 'A' && cp <= 'Z') || (cp >= 'a' && cp <= 'z')) {
        return true;
    }
    return lower_single(cp) != cp || upper_single(cp) != cp;
}

bool is_case_ignorable(char32_t cp) {
    size_t low = 0;
    size_t high = kCaseIgnorableCount;
    while (low < high) {
        const size_t mid = low + (high - low) / 2;
        if (kCaseIgnorableRanges[mid].last < cp) {
            low = mid + 1;
        } else {
            high = mid;
        }
    }
    return low < kCaseIgnorableCount && kCaseIgnorableRanges[low].first <= cp &&
           cp <= kCaseIgnorableRanges[low].last;
}

}  // namespace

bool decode_next(std::string_view text, size_t& pos, char32_t& cp) noexcept {
    if (pos >= text.size()) {
        return false;
    }
    if (decode_one(text, pos, cp)) {
        return true;
    }
    cp = kReplacement;
    pos += 1;
    return true;
}

void append_utf8(std::string& out, char32_t cp) {
    if (cp <= 0x7F) {
        out.push_back(static_cast<char>(cp));
    } else if (cp <= 0x7FF) {
        out.push_back(static_cast<char>(0xC0 | (cp >> 6)));
        out.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
    } else if (cp <= 0xFFFF) {
        out.push_back(static_cast<char>(0xE0 | (cp >> 12)));
        out.push_back(static_cast<char>(0x80 | ((cp >> 6) & 0x3F)));
        out.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
    } else {
        out.push_back(static_cast<char>(0xF0 | (cp >> 18)));
        out.push_back(static_cast<char>(0x80 | ((cp >> 12) & 0x3F)));
        out.push_back(static_cast<char>(0x80 | ((cp >> 6) & 0x3F)));
        out.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
    }
}

bool is_valid_utf8(std::string_view text) noexcept {
    size_t pos = 0;
    while (pos < text.size()) {
        size_t next = pos;
        char32_t cp = 0;
        if (!decode_one(text, next, cp)) {
            return false;
        }
        pos = next;
    }
    return true;
}

bool is_whitespace(char32_t cp) noexcept {
    if (cp == 0x09 || cp == 0x0A || cp == 0x0B || cp == 0x0C || cp == 0x0D || cp == 0x20) {
        return true;
    }
    if (cp < 0x85) {
        return false;
    }
    return cp == 0x85 || cp == 0xA0 || cp == 0x1680 || (cp >= 0x2000 && cp <= 0x200A) ||
           cp == 0x2028 || cp == 0x2029 || cp == 0x202F || cp == 0x205F || cp == 0x3000;
}

std::string_view trim(std::string_view text) noexcept {
    size_t first_keep = text.size();
    size_t last_keep_end = 0;
    size_t pos = 0;
    while (pos < text.size()) {
        const size_t start = pos;
        char32_t cp = 0;
        if (!decode_next(text, pos, cp)) {
            break;
        }
        if (!is_whitespace(cp)) {
            if (first_keep == text.size()) {
                first_keep = start;
            }
            last_keep_end = pos;
        }
    }
    if (first_keep == text.size()) {
        return {};
    }
    return text.substr(first_keep, last_keep_end - first_keep);
}

std::vector<std::string_view> split_whitespace(std::string_view text) {
    std::vector<std::string_view> parts;
    size_t pos = 0;
    while (pos < text.size()) {
        char32_t cp = 0;
        const size_t start = pos;
        decode_next(text, pos, cp);
        if (is_whitespace(cp)) {
            continue;
        }
        size_t end = pos;
        while (pos < text.size()) {
            const size_t before = pos;
            char32_t next_cp = 0;
            decode_next(text, pos, next_cp);
            if (is_whitespace(next_cp)) {
                break;
            }
            end = pos;
        }
        parts.push_back(text.substr(start, end - start));
    }
    return parts;
}

std::string to_lower(std::string_view text) {
    std::string out;
    out.reserve(text.size());
    std::vector<char32_t> cps;
    cps.reserve(text.size());
    size_t pos = 0;
    while (pos < text.size()) {
        char32_t cp = 0;
        decode_next(text, pos, cp);
        cps.push_back(cp);
    }
    for (size_t i = 0; i < cps.size(); ++i) {
        const char32_t cp = cps[i];
        if (cp == 0x03A3) {
            bool before_cased = false;
            for (size_t j = i; j > 0; --j) {
                const char32_t previous = cps[j - 1];
                if (is_cased(previous)) {
                    before_cased = true;
                    break;
                }
                if (!is_case_ignorable(previous)) {
                    break;
                }
            }
            bool after_cased = false;
            for (size_t j = i + 1; j < cps.size(); ++j) {
                const char32_t next = cps[j];
                if (is_cased(next)) {
                    after_cased = true;
                    break;
                }
                if (!is_case_ignorable(next)) {
                    break;
                }
            }
            append_utf8(out, (before_cased && !after_cased) ? 0x03C2 : 0x03C3);
            continue;
        }
        const char* mapped = lookup(kLowerEntries, kLowerCount, cp);
        if (mapped != nullptr) {
            out.append(mapped);
        } else {
            append_utf8(out, cp);
        }
    }
    return out;
}

std::string to_lower_char(char32_t cp) {
    std::string out;
    const char* mapped = lookup(kLowerEntries, kLowerCount, cp);
    if (mapped != nullptr) {
        out.append(mapped);
    } else {
        append_utf8(out, cp);
    }
    return out;
}

std::string to_upper(std::string_view text) {
    std::string out;
    out.reserve(text.size());
    size_t pos = 0;
    while (pos < text.size()) {
        char32_t cp = 0;
        decode_next(text, pos, cp);
        const char* mapped = lookup(kUpperEntries, kUpperCount, cp);
        if (mapped != nullptr) {
            out.append(mapped);
        } else {
            append_utf8(out, cp);
        }
    }
    return out;
}

std::string ascii_lower(std::string_view text) {
    std::string out(text);
    for (char& ch : out) {
        if (ch >= 'A' && ch <= 'Z') {
            ch = static_cast<char>(ch - 'A' + 'a');
        }
    }
    return out;
}

std::string ascii_upper(std::string_view text) {
    std::string out(text);
    for (char& ch : out) {
        if (ch >= 'a' && ch <= 'z') {
            ch = static_cast<char>(ch - 'a' + 'A');
        }
    }
    return out;
}

int compare_utf16(std::string_view left, std::string_view right) {
    const auto units_of = [](std::string_view text) {
        std::vector<char16_t> units;
        units.reserve(text.size());
        size_t pos = 0;
        while (pos < text.size()) {
            char32_t cp = 0;
            decode_next(text, pos, cp);
            if (cp <= 0xFFFF) {
                units.push_back(static_cast<char16_t>(cp));
            } else {
                const char32_t adjusted = cp - 0x10000;
                units.push_back(static_cast<char16_t>(0xD800 + (adjusted >> 10)));
                units.push_back(static_cast<char16_t>(0xDC00 + (adjusted & 0x3FF)));
            }
        }
        return units;
    };
    const auto left_units = units_of(left);
    const auto right_units = units_of(right);
    const size_t count = left_units.size() < right_units.size() ? left_units.size()
                                                                : right_units.size();
    for (size_t index = 0; index < count; ++index) {
        if (left_units[index] < right_units[index]) {
            return -1;
        }
        if (left_units[index] > right_units[index]) {
            return 1;
        }
    }
    if (left_units.size() < right_units.size()) {
        return -1;
    }
    if (left_units.size() > right_units.size()) {
        return 1;
    }
    return 0;
}

}  // namespace diting::unicode
